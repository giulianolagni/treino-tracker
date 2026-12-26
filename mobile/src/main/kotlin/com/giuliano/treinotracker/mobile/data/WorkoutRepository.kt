package com.giuliano.treinotracker.mobile.data

import androidx.room.withTransaction
import com.giuliano.treinotracker.mobile.data.local.DatabaseSeeder
import com.giuliano.treinotracker.mobile.data.local.TreinoDatabase
import com.giuliano.treinotracker.mobile.data.local.entity.toEntity
import com.giuliano.treinotracker.mobile.data.local.entity.toModel
import com.giuliano.treinotracker.shared.BackupPayload
import com.giuliano.treinotracker.shared.BackupSerializer
import com.giuliano.treinotracker.shared.Exercise
import com.giuliano.treinotracker.shared.SetLog
import com.giuliano.treinotracker.shared.WorkoutDay
import com.giuliano.treinotracker.shared.WorkoutSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Fonte única dos dados do app. Tudo fica no banco local, sem depender de rede. */
class WorkoutRepository(
    private val database: TreinoDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dayDao = database.workoutDayDao()
    private val exerciseDao = database.exerciseDao()
    private val sessionDao = database.workoutSessionDao()
    private val setLogDao = database.setLogDao()

    /** Grava a rotina inicial se o banco estiver vazio. */
    suspend fun seedIfEmpty(): Boolean = DatabaseSeeder.seedIfEmpty(database)

    // Rotina

    fun observeWorkoutDays(): Flow<List<WorkoutDay>> =
        dayDao.observeAll().map { days -> days.map { it.toModel() } }.distinctUntilChanged()

    suspend fun getWorkoutDayForDayOfWeek(dayOfWeek: Int): WorkoutDay? =
        dayDao.getByDayOfWeek(dayOfWeek)?.toModel()

    fun observeExercises(
        workoutDayId: Long,
        includeArchived: Boolean = false,
    ): Flow<List<Exercise>> =
        exerciseDao.observeByWorkoutDay(workoutDayId, includeArchived)
            .map { exercises -> exercises.map { it.toModel() } }
            .distinctUntilChanged()

    // Sessões

    /** Treino em andamento, se houver. É o que permite retomá-lo ao reabrir o app. */
    fun observeActiveSession(): Flow<WorkoutSession?> =
        sessionDao.observeActiveSession().map { it?.toModel() }.distinctUntilChanged()

    suspend fun getActiveSession(): WorkoutSession? = sessionDao.getActiveSession()?.toModel()

    fun observeCompletedSessions(): Flow<List<WorkoutSession>> =
        sessionDao.observeCompletedSessions()
            .map { sessions -> sessions.map { it.toModel() } }
            .distinctUntilChanged()

    suspend fun getSession(sessionId: Long): WorkoutSession? =
        sessionDao.getById(sessionId)?.toModel()

    suspend fun getLastCompletedSessionForDay(workoutDayId: Long): WorkoutSession? =
        sessionDao.getLastCompletedSessionForDay(workoutDayId)?.toModel()

    /**
     * Inicia o treino do dia informado. Só existe um treino em andamento por vez: se já houver um,
     * ele é devolvido no lugar de um novo, mesmo que seja de outro dia.
     */
    suspend fun startSession(workoutDayId: Long): WorkoutSession = database.withTransaction {
        sessionDao.getActiveSession()?.toModel() ?: run {
            val day = requireNotNull(dayDao.getById(workoutDayId)) {
                "Dia de treino inexistente: $workoutDayId"
            }
            val session = WorkoutSession(
                workoutDayId = day.id,
                workoutDayName = day.name,
                startedAtEpochMs = clock(),
            )
            session.copy(id = sessionDao.insert(session.toEntity()))
        }
    }

    /**
     * Conclui o treino em andamento. Retorna `false` se a sessão não estiver em andamento. Com
     * [notes] nulo, as anotações já gravadas são mantidas.
     */
    suspend fun finishSession(sessionId: Long, notes: String? = null): Boolean =
        database.withTransaction {
            val session = sessionDao.getById(sessionId)
            if (session == null || session.finishedAtEpochMs != null) {
                false
            } else {
                val finished = session.copy(
                    finishedAtEpochMs = clock(),
                    notes = notes ?: session.notes,
                )
                sessionDao.update(finished) == 1
            }
        }

    /**
     * Descarta o treino em andamento e suas séries. Treinos concluídos não são afetados; nesse caso
     * o retorno é `false`.
     */
    suspend fun cancelSession(sessionId: Long): Boolean = database.withTransaction {
        val session = sessionDao.getById(sessionId)
        if (session == null || session.finishedAtEpochMs != null) {
            false
        } else {
            sessionDao.deleteById(sessionId) == 1
        }
    }

    // Séries

    fun observeSetsForSession(sessionId: Long): Flow<List<SetLog>> =
        setLogDao.observeSetsForSession(sessionId)
            .map { sets -> sets.map { it.toModel() } }
            .distinctUntilChanged()

    suspend fun getSetsForSession(sessionId: Long): List<SetLog> =
        setLogDao.getSetsForSession(sessionId).map { it.toModel() }

    /**
     * Registra ou atualiza uma série e devolve o que foi gravado. Uma série sem id é identificada
     * por sessão, exercício e número, então gravar a mesma posição duas vezes não duplica.
     */
    suspend fun saveSet(set: SetLog): SetLog = database.withTransaction {
        val existing = if (set.id != 0L) {
            requireNotNull(setLogDao.getById(set.id)) { "Série inexistente: ${set.id}" }
        } else {
            setLogDao.getBySlot(set.sessionId, set.exerciseId, set.setNumber)
        }
        val completedAt = if (set.isCompleted) {
            set.completedAtEpochMs ?: existing?.completedAtEpochMs ?: clock()
        } else {
            null
        }
        val toSave = set.copy(id = existing?.id ?: 0, completedAtEpochMs = completedAt)
        if (existing == null) {
            toSave.copy(id = setLogDao.insert(toSave.toEntity()))
        } else {
            setLogDao.update(toSave.toEntity())
            toSave
        }
    }

    /**
     * Grava como linhas não concluídas as séries planejadas dos exercícios que ainda não têm nenhuma
     * na sessão, preenchidas com a carga e as repetições da última execução. Pode ser chamada a cada
     * reabertura do treino: o que já existe não é alterado.
     */
    suspend fun ensureSetsForSession(sessionId: Long): Unit = database.withTransaction {
        val session = sessionDao.getById(sessionId)
        if (session != null && session.finishedAtEpochMs == null) {
            val started = setLogDao.getSetsForSession(sessionId).map { it.exerciseId }.toSet()
            exerciseDao.getByWorkoutDay(session.workoutDayId)
                .filter { it.id !in started }
                .forEach { exercise ->
                    val reference = getLastSessionSetsForExercise(exercise.id, sessionId)
                    for (number in 1..exercise.targetSets) {
                        val previous = reference.firstOrNull { it.setNumber == number }
                            ?: reference.lastOrNull()
                        saveSet(
                            SetLog(
                                sessionId = sessionId,
                                exerciseId = exercise.id,
                                exerciseName = exercise.name,
                                setNumber = number,
                                weightKg = previous?.weightKg ?: 0.0,
                                reps = previous?.reps ?: exercise.minReps,
                                restSeconds = exercise.defaultRestSeconds,
                            ),
                        )
                    }
                }
        }
    }

    /** Acrescenta uma série ao exercício, repetindo a carga e as repetições da última. */
    suspend fun addExtraSet(sessionId: Long, exerciseId: Long): SetLog? = database.withTransaction {
        val last = setLogDao.getSetsForSession(sessionId)
            .filter { it.exerciseId == exerciseId }
            .maxByOrNull { it.setNumber }
            ?.toModel()
        last?.let {
            saveSet(
                it.copy(
                    id = 0,
                    setNumber = it.setNumber + 1,
                    isCompleted = false,
                    completedAtEpochMs = null,
                ),
            )
        }
    }

    /**
     * Altera uma série a partir do valor gravado, em uma única transação, para que toques em
     * sequência não se sobrescrevam. Devolve `null` se a série não existir.
     */
    suspend fun updateSet(setId: Long, transform: (SetLog) -> SetLog): SetLog? =
        database.withTransaction {
            setLogDao.getById(setId)?.let { saveSet(transform(it.toModel())) }
        }

    suspend fun deleteSet(setId: Long): Boolean = setLogDao.deleteById(setId) == 1

    /**
     * Referência para o exercício: as séries concluídas da última sessão finalizada em que ele foi
     * executado. Vazia na primeira vez.
     */
    suspend fun getLastSessionSetsForExercise(
        exerciseId: Long,
        excludeSessionId: Long? = null,
    ): List<SetLog> =
        setLogDao.getLastCompletedSetsForExercise(exerciseId, excludeSessionId ?: 0)
            .map { it.toModel() }

    /** Histórico de séries concluídas do exercício, incluindo as do treino em andamento. */
    suspend fun getCompletedSetsForExercise(exerciseId: Long): List<SetLog> =
        setLogDao.getAllCompletedSetsForExercise(exerciseId).map { it.toModel() }

    // Backup

    /** Exporta todos os dados, inclusive arquivados, inativos e o treino em andamento. */
    suspend fun exportBackup(): String {
        // Uma única transação garante um retrato consistente das quatro tabelas.
        val payload = database.withTransaction {
            BackupPayload(
                exportedAtEpochMs = clock(),
                workoutDays = dayDao.getAll().map { it.toModel() },
                exercises = exerciseDao.getAll().map { it.toModel() },
                sessions = sessionDao.getAll().map { it.toModel() },
                setLogs = setLogDao.getAll().map { it.toModel() },
            )
        }
        return withContext(Dispatchers.Default) { BackupSerializer.encode(payload) }
    }

    /**
     * Substitui todos os dados pelos do backup. A troca é atômica: se o JSON for inválido ou violar
     * a integridade do banco, o retorno é uma falha e os dados atuais permanecem como estavam.
     */
    suspend fun importBackup(json: String): Result<Unit> {
        val payload = withContext(Dispatchers.Default) { BackupSerializer.decode(json) }
            .getOrElse { return Result.failure(it) }
        return try {
            database.withTransaction { replaceAll(payload) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun replaceAll(payload: BackupPayload) {
        // Apaga dos filhos para os pais e insere no sentido contrário, por causa das chaves.
        setLogDao.deleteAll()
        sessionDao.deleteAll()
        exerciseDao.deleteAll()
        dayDao.deleteAll()

        dayDao.insertAll(payload.workoutDays.map { it.toEntity() })
        exerciseDao.insertAll(payload.exercises.map { it.toEntity() })
        sessionDao.insertAll(payload.sessions.map { it.toEntity() })
        setLogDao.insertAll(payload.setLogs.map { it.toEntity() })
    }
}

package com.giuliano.treinotracker.mobile.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.giuliano.treinotracker.mobile.data.local.TreinoDatabase
import com.giuliano.treinotracker.shared.BackupSerializer
import com.giuliano.treinotracker.shared.Exercise
import com.giuliano.treinotracker.shared.SetLog
import com.giuliano.treinotracker.shared.WorkoutDay
import com.giuliano.treinotracker.shared.WorkoutSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Application padrão: o TreinoApplication abriria o banco em disco e rodaria o seed por conta própria.
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class WorkoutRepositoryTest {

    private lateinit var database: TreinoDatabase
    private lateinit var repository: WorkoutRepository
    private var now = 1_000L

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            TreinoDatabase::class.java,
        ).build()
        repository = WorkoutRepository(database, clock = { now++ })
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun seededDays(): List<WorkoutDay> {
        repository.seedIfEmpty()
        return repository.observeWorkoutDays().first()
    }

    private suspend fun exercisesOf(day: WorkoutDay, includeArchived: Boolean = false) =
        repository.observeExercises(day.id, includeArchived).first()

    private fun setFor(
        session: WorkoutSession,
        exercise: Exercise,
        number: Int,
        weightKg: Double = 60.0,
        reps: Int = 10,
        completed: Boolean = true,
    ) = SetLog(
        sessionId = session.id,
        exerciseId = exercise.id,
        exerciseName = exercise.name,
        setNumber = number,
        weightKg = weightKg,
        reps = reps,
        isCompleted = completed,
        restSeconds = exercise.defaultRestSeconds,
    )

    /** Deixa um treino concluído, outro em andamento e um exercício arquivado. */
    private suspend fun populate() {
        val day = seededDays().first()
        val exercises = exercisesOf(day)
        val finished = repository.startSession(day.id)
        repository.saveSet(setFor(finished, exercises[0], 1))
        repository.saveSet(setFor(finished, exercises[1], 1, weightKg = 22.5))
        repository.finishSession(finished.id, notes = "Ótimo")
        val active = repository.startSession(day.id)
        repository.saveSet(setFor(active, exercises[0], 1, completed = false))
        database.exerciseDao().archive(exercises[4].id)
    }

    private suspend fun snapshot() = BackupSerializer.decode(repository.exportBackup())
        .getOrThrow()
        .copy(exportedAtEpochMs = 0)

    private suspend fun clearDatabase() {
        database.setLogDao().deleteAll()
        database.workoutSessionDao().deleteAll()
        database.exerciseDao().deleteAll()
        database.workoutDayDao().deleteAll()
    }

    @Test
    fun `seed cria os cinco dias com exercicios`() = runTest {
        val days = seededDays()

        assertEquals(listOf(1, 2, 3, 4, 5), days.map { it.dayOfWeek })
        assertEquals(
            listOf(
                "Peito e Tríceps",
                "Costas e Bíceps",
                "Pernas",
                "Ombros e Trapézio",
                "Braços / Livre",
            ),
            days.map { it.name },
        )
        assertEquals(
            listOf(
                "Supino Reto",
                "Supino Inclinado com Halteres",
                "Crucifixo",
                "Tríceps Pulley",
                "Tríceps Testa",
            ),
            exercisesOf(days[0]).map { it.name },
        )
        days.forEach { day ->
            val exercises = exercisesOf(day)
            assertEquals(5, exercises.size)
            assertTrue(
                exercises.all {
                    it.targetSets in 3..4 &&
                        it.minReps < it.maxReps &&
                        it.defaultRestSeconds in listOf(90, 120) &&
                        it.weightIncrementKg == 2.5
                },
            )
        }
        assertEquals("Pernas", repository.getWorkoutDayForDayOfWeek(3)?.name)
        assertNull(repository.getWorkoutDayForDayOfWeek(7))
    }

    @Test
    fun `seed e idempotente`() = runTest {
        assertTrue(repository.seedIfEmpty())
        assertFalse(repository.seedIfEmpty())

        assertEquals(5, database.workoutDayDao().count())
        assertEquals(25, database.exerciseDao().getAll().size)
    }

    @Test
    fun `treino em andamento e retomado sem perder dados`() = runTest {
        val day = seededDays().first()
        val exercises = exercisesOf(day)
        val session = repository.startSession(day.id)
        val first = repository.saveSet(setFor(session, exercises[0], 1))
        val second = repository.saveSet(setFor(session, exercises[0], 2, completed = false))
        val third = repository.saveSet(setFor(session, exercises[1], 1, weightKg = 22.5))

        // "Reabertura": outro repositório lendo o mesmo banco, sem estado em memória.
        val reopened = WorkoutRepository(database)

        assertEquals(session, reopened.getActiveSession())
        assertEquals(session, reopened.observeActiveSession().first())
        assertEquals(listOf(first, second, third), reopened.observeSetsForSession(session.id).first())
        assertNotNull(first.completedAtEpochMs)
        assertNull(second.completedAtEpochMs)
        assertEquals(session, reopened.startSession(day.id))
    }

    @Test
    fun `gravar a mesma serie atualiza em vez de duplicar`() = runTest {
        val day = seededDays().first()
        val exercise = exercisesOf(day).first()
        val session = repository.startSession(day.id)

        val saved = repository.saveSet(setFor(session, exercise, 1))
        val bySlot = repository.saveSet(setFor(session, exercise, 1, weightKg = 62.5))
        val byId = repository.saveSet(bySlot.copy(reps = 8))

        assertEquals(saved.id, byId.id)
        assertEquals(saved.completedAtEpochMs, byId.completedAtEpochMs)
        assertEquals(listOf(byId), repository.getSetsForSession(session.id))
        assertTrue(repository.deleteSet(byId.id))
        assertTrue(repository.getSetsForSession(session.id).isEmpty())
    }

    @Test
    fun `referencia vem da ultima sessao concluida do exercicio`() = runTest {
        val day = seededDays().first()
        val exercise = exercisesOf(day).first()

        val first = repository.startSession(day.id)
        assertTrue(repository.getLastSessionSetsForExercise(exercise.id, first.id).isEmpty())
        repository.saveSet(setFor(first, exercise, 1, weightKg = 60.0))
        // Treino em andamento não serve de referência.
        assertTrue(repository.getLastSessionSetsForExercise(exercise.id).isEmpty())
        repository.finishSession(first.id)

        val second = repository.startSession(day.id)
        val reference = repository.getLastSessionSetsForExercise(exercise.id, second.id)
        assertEquals(listOf(60.0), reference.map { it.weightKg })
        repository.saveSet(setFor(second, exercise, 1, weightKg = 62.5))
        repository.saveSet(setFor(second, exercise, 2, weightKg = 65.0, completed = false))
        repository.finishSession(second.id)

        val latest = repository.getLastSessionSetsForExercise(exercise.id)
        assertEquals(listOf(62.5), latest.map { it.weightKg })
        val beforeSecond = repository.getLastSessionSetsForExercise(exercise.id, second.id)
        assertEquals(listOf(60.0), beforeSecond.map { it.weightKg })
        assertEquals(
            listOf(60.0, 62.5),
            repository.getCompletedSetsForExercise(exercise.id).map { it.weightKg },
        )
    }

    @Test
    fun `concluir preserva as series e cancelar as descarta`() = runTest {
        val day = seededDays().first()
        val exercise = exercisesOf(day).first()

        val finished = repository.startSession(day.id)
        repository.saveSet(setFor(finished, exercise, 1))
        assertTrue(repository.finishSession(finished.id, notes = "Ok"))
        assertFalse(repository.finishSession(finished.id))
        assertFalse(repository.cancelSession(finished.id))
        assertEquals(1, repository.getSetsForSession(finished.id).size)
        assertNull(repository.getActiveSession())

        val cancelled = repository.startSession(day.id)
        repository.saveSet(setFor(cancelled, exercise, 1))
        assertTrue(repository.cancelSession(cancelled.id))
        assertTrue(repository.getSetsForSession(cancelled.id).isEmpty())

        val history = repository.observeCompletedSessions().first()
        assertEquals(listOf(finished.id), history.map { it.id })
        assertEquals("Ok", history.single().notes)
        assertEquals(finished.id, repository.getLastCompletedSessionForDay(day.id)?.id)
    }

    @Test
    fun `concluir sem anotacoes mantem as existentes e as series`() = runTest {
        val day = seededDays().first()
        val session = repository.startSession(day.id)
        repository.saveSet(setFor(session, exercisesOf(day).first(), 1))
        val stored = database.workoutSessionDao().getById(session.id)
        database.workoutSessionDao().update(requireNotNull(stored).copy(notes = "Ombro dolorido"))

        assertTrue(repository.finishSession(session.id))

        val finished = repository.observeCompletedSessions().first().single()
        assertEquals("Ombro dolorido", finished.notes)
        assertEquals(1, repository.getSetsForSession(session.id).size)
    }

    @Test
    fun `export e import restauram todos os dados`() = runTest {
        populate()
        val before = snapshot()
        val json = repository.exportBackup()
        clearDatabase()
        assertTrue(repository.observeWorkoutDays().first().isEmpty())

        assertTrue(repository.importBackup(json).isSuccess)

        assertEquals(before, snapshot())
        assertEquals(5, before.workoutDays.size)
        assertEquals(25, before.exercises.size)
        assertEquals(2, before.sessions.size)
        assertEquals(3, before.setLogs.size)
        assertEquals(1, before.exercises.count { it.isArchived })
        assertNotNull(repository.getActiveSession())
    }

    @Test
    fun `import de JSON invalido nao altera o banco`() = runTest {
        populate()
        val before = snapshot()

        listOf("", "{}", "{corrompido", repository.exportBackup().dropLast(10)).forEach { json ->
            assertTrue(repository.importBackup(json).isFailure)
        }

        assertEquals(before, snapshot())
    }

    @Test
    fun `import que viola a integridade e desfeito por inteiro`() = runTest {
        populate()
        val before = snapshot()
        // Passa na leitura, mas a última série aponta para um exercício inexistente.
        val broken = before.copy(
            setLogs = before.setLogs.dropLast(1) + before.setLogs.last().copy(exerciseId = 9_999),
        )

        assertTrue(repository.importBackup(BackupSerializer.encode(broken)).isFailure)

        assertEquals(before, snapshot())
    }
}

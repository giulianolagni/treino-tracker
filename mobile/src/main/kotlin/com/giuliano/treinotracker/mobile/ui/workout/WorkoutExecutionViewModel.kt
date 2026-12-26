package com.giuliano.treinotracker.mobile.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.mobile.timer.RestTimer
import com.giuliano.treinotracker.mobile.timer.RestTimerState
import com.giuliano.treinotracker.shared.Exercise
import com.giuliano.treinotracker.shared.PersonalRecord
import com.giuliano.treinotracker.shared.ProgressionStatus
import com.giuliano.treinotracker.shared.SetLog
import com.giuliano.treinotracker.shared.WorkoutAnalytics
import com.giuliano.treinotracker.shared.WorkoutSession
import kotlin.math.roundToLong
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SetUiState(
    val set: SetLog,
    /** Série correspondente na última sessão; nula quando o exercício nunca foi feito. */
    val reference: SetLog?,
    val progression: ProgressionStatus,
)

data class ExerciseUiState(
    val exercise: Exercise,
    val sets: List<SetUiState>,
    val weightStepKg: Double,
    val stepOptionsKg: List<Double>,
)

data class WorkoutSummary(
    val workoutName: String,
    val durationMs: Long,
    val totalVolumeKg: Double,
    val completedSets: Int,
    /** Nulo quando não há sessão anterior com volume para comparar. */
    val volumeDeltaPercent: Double?,
    val personalRecords: List<PersonalRecord>,
)

data class WorkoutUiState(
    val isLoading: Boolean = true,
    val workoutName: String = "",
    val exercises: List<ExerciseUiState> = emptyList(),
    val summary: WorkoutSummary? = null,
    /** A tela deve ser fechada: resumo dispensado, treino descartado ou sessão indisponível. */
    val isClosed: Boolean = false,
) {
    val completedSets: Int get() = exercises.sumOf { e -> e.sets.count { it.set.isCompleted } }
    val totalSets: Int get() = exercises.sumOf { it.sets.size }
}

class WorkoutExecutionViewModel(
    private val repository: WorkoutRepository,
    private val sessionId: Long,
    private val timer: RestTimer,
) : ViewModel() {

    private val mutableState = MutableStateFlow(WorkoutUiState())
    val uiState: StateFlow<WorkoutUiState> = mutableState.asStateFlow()
    val timerState: StateFlow<RestTimerState> = timer.state

    /** Escolhas de passo feitas nesta tela; sem escolha, vale o incremento do exercício. */
    private val selectedSteps = MutableStateFlow<Map<Long, Double>>(emptyMap())

    /** Enfileira as escritas, na ordem dos toques. A finalização espera as pendentes. */
    private val writes = Mutex()

    /** Série que disparou o descanso atual. */
    private var timerSetId: Long? = null

    init {
        viewModelScope.launch { load() }
    }

    fun increaseWeight(setId: Long) = adjustWeight(setId, 1)

    fun decreaseWeight(setId: Long) = adjustWeight(setId, -1)

    fun adjustReps(setId: Long, delta: Int) = write {
        repository.updateSet(setId) { it.copy(reps = (it.reps + delta).coerceAtLeast(0)) }
    }

    fun selectWeightStep(exerciseId: Long, stepKg: Double) {
        selectedSteps.update { it + (exerciseId to stepKg) }
    }

    /** Conclui ou desmarca a série. Concluir inicia o descanso do exercício. */
    fun toggleCompleted(setId: Long) = write {
        val saved = repository.updateSet(setId) {
            it.copy(isCompleted = !it.isCompleted, completedAtEpochMs = null)
        } ?: return@write
        if (saved.isCompleted) {
            val rest = findExercise(saved.exerciseId)?.defaultRestSeconds ?: saved.restSeconds
            timerSetId = saved.id
            timer.start(rest, saved.exerciseName)
        } else if (timerSetId == saved.id) {
            timerSetId = null
            timer.skip()
        }
    }

    fun addSet(exerciseId: Long) = write { repository.addExtraSet(sessionId, exerciseId) }

    fun addRestTime(seconds: Int) = timer.addSeconds(seconds)

    fun subtractRestTime(seconds: Int) = timer.subtractSeconds(seconds)

    fun skipRest() = timer.skip()

    fun finishWorkout() = write {
        if (mutableState.value.summary != null) return@write
        val session = repository.getSession(sessionId) ?: return@write
        // Precisa ser lida antes de concluir, ou seria a própria sessão atual.
        val previous = repository.getLastCompletedSessionForDay(session.workoutDayId)
        if (!repository.finishSession(sessionId)) return@write
        timer.skip()
        val summary = summarize(session, previous)
        mutableState.update { it.copy(summary = summary) }
    }

    fun discardWorkout() = write {
        if (repository.cancelSession(sessionId)) {
            timer.skip()
            mutableState.update { it.copy(isClosed = true) }
        }
    }

    fun dismissSummary() {
        mutableState.update { it.copy(isClosed = true) }
    }

    private suspend fun load() {
        val session = repository.getSession(sessionId)
        if (session == null || session.finishedAtEpochMs != null) {
            mutableState.update { it.copy(isLoading = false, isClosed = true) }
            return
        }
        repository.ensureSetsForSession(sessionId)
        val allExercises = repository
            .observeExercises(session.workoutDayId, includeArchived = true)
            .first()
        val references = allExercises.associate {
            it.id to repository.getLastSessionSetsForExercise(it.id, sessionId)
        }

        combine(repository.observeSetsForSession(sessionId), selectedSteps) { sets, steps ->
            val byExercise = sets.groupBy { it.exerciseId }
            allExercises
                .filter { !it.isArchived || it.id in byExercise }
                .map { exercise ->
                    val reference = references[exercise.id].orEmpty()
                    ExerciseUiState(
                        exercise = exercise,
                        sets = byExercise[exercise.id].orEmpty().map { toUiState(it, reference) },
                        weightStepKg = steps[exercise.id] ?: exercise.weightIncrementKg,
                        stepOptionsKg = (DEFAULT_STEPS_KG + exercise.weightIncrementKg)
                            .distinct()
                            .sorted(),
                    )
                }
        }.collect { exercises ->
            mutableState.update {
                it.copy(
                    isLoading = false,
                    workoutName = session.workoutDayName,
                    exercises = exercises,
                )
            }
        }
    }

    private fun toUiState(set: SetLog, references: List<SetLog>): SetUiState {
        // Uma série extra se compara com a última da sessão anterior.
        val reference = references.firstOrNull { it.setNumber == set.setNumber }
            ?: references.lastOrNull()
        return SetUiState(
            set = set,
            reference = reference,
            progression = WorkoutAnalytics.compareSetProgression(
                currentWeight = set.weightKg,
                currentReps = set.reps,
                previousWeight = reference?.weightKg,
                previousReps = reference?.reps,
            ),
        )
    }

    private suspend fun summarize(session: WorkoutSession, previous: WorkoutSession?): WorkoutSummary {
        val current = repository.getSetsForSession(sessionId).filter { it.isCompleted }
        val previousSets = previous?.let { repository.getSetsForSession(it.id) }.orEmpty()
        val history = current.map { it.exerciseId }.distinct().flatMap { exerciseId ->
            repository.getCompletedSetsForExercise(exerciseId).filter { it.sessionId != sessionId }
        }
        val finishedAt = repository.getSession(sessionId)?.finishedAtEpochMs
            ?: session.startedAtEpochMs
        return WorkoutSummary(
            workoutName = session.workoutDayName,
            durationMs = finishedAt - session.startedAtEpochMs,
            totalVolumeKg = WorkoutAnalytics.calculateSessionVolume(current),
            completedSets = current.size,
            volumeDeltaPercent = WorkoutAnalytics.compareSessions(current, previousSets)
                .volumeDeltaPercent,
            // Recordes consideram todo o histórico, não só a sessão anterior.
            personalRecords = WorkoutAnalytics.detectPersonalRecords(current, history),
        )
    }

    private fun adjustWeight(setId: Long, direction: Int) = write {
        repository.updateSet(setId) { set ->
            val step = selectedSteps.value[set.exerciseId]
                ?: findExercise(set.exerciseId)?.weightIncrementKg
                ?: DEFAULT_STEP_KG
            val weight = (set.weightKg + direction * step).coerceAtLeast(0.0)
            set.copy(weightKg = (weight * 100).roundToLong() / 100.0)
        }
    }

    private fun findExercise(exerciseId: Long): Exercise? =
        mutableState.value.exercises.firstOrNull { it.exercise.id == exerciseId }?.exercise

    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch {
            // Uma alteração já tocada é gravada mesmo que a tela seja fechada em seguida.
            withContext(NonCancellable) { writes.withLock { block() } }
        }
    }

    private companion object {
        const val DEFAULT_STEP_KG = 2.5
        val DEFAULT_STEPS_KG = listOf(1.0, DEFAULT_STEP_KG, 5.0)
    }
}

package com.giuliano.treinotracker.mobile.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giuliano.treinotracker.mobile.data.ExerciseSessionStats
import com.giuliano.treinotracker.mobile.data.SessionHistory
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.mobile.data.statsForExercise
import com.giuliano.treinotracker.shared.SetLog
import com.giuliano.treinotracker.shared.WorkoutAnalytics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class ChartMetric { MAX_WEIGHT, ESTIMATED_1RM, VOLUME }

data class SessionItem(
    val id: Long,
    val workoutName: String,
    val startedAtEpochMs: Long,
    val durationMs: Long,
    val volumeKg: Double,
    val completedSets: Int,
)

data class SessionExercise(val name: String, val sets: List<SetLog>)

data class SessionDetail(
    val session: SessionItem,
    val notes: String,
    val exercises: List<SessionExercise>,
)

data class ExerciseOption(
    val id: Long,
    val name: String,
    val dayName: String,
    val isArchived: Boolean,
)

data class ChartPoint(val epochMs: Long, val value: Double)

data class HistoryUiState(
    val isLoading: Boolean = true,
    val sessions: List<SessionItem> = emptyList(),
    val detail: SessionDetail? = null,
    val exercises: List<ExerciseOption> = emptyList(),
    val selectedExercise: ExerciseOption? = null,
    val metric: ChartMetric = ChartMetric.MAX_WEIGHT,
    val points: List<ChartPoint> = emptyList(),
) {
    /** Primeira vez em que o maior valor foi atingido; nulo se não houver valor acima de zero. */
    val recordIndex: Int?
        get() = points.indices.maxByOrNull { points[it].value }?.takeIf { points[it].value > 0.0 }
}

class HistoryViewModel(repository: WorkoutRepository) : ViewModel() {

    private data class Selection(
        val sessionId: Long? = null,
        val exerciseId: Long? = null,
        val metric: ChartMetric = ChartMetric.MAX_WEIGHT,
    )

    private val selection = MutableStateFlow(Selection())

    private val exerciseOptions = combine(
        repository.observeWorkoutDays(),
        repository.observeAllExercises(),
    ) { days, exercises ->
        val byDay = exercises.groupBy { it.workoutDayId }
        days.flatMap { day ->
            byDay[day.id].orEmpty().map {
                ExerciseOption(it.id, it.name, day.name, it.isArchived)
            }
        }
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.observeSessionHistory(),
        exerciseOptions,
        selection,
    ) { history, options, selected ->
        // Sem escolha (ou com um exercício que sumiu num import), abre o treinado mais recentemente.
        val exercise = options.firstOrNull { it.id == selected.exerciseId }
            ?: history.firstNotNullOfOrNull { entry ->
                entry.sets.firstNotNullOfOrNull { set -> options.find { it.id == set.exerciseId } }
            }
            ?: options.firstOrNull()
        HistoryUiState(
            isLoading = false,
            sessions = history.map { it.toItem() },
            detail = history.firstOrNull { it.session.id == selected.sessionId }?.toDetail(),
            exercises = options,
            selectedExercise = exercise,
            metric = selected.metric,
            points = exercise?.let { option ->
                history.statsForExercise(option.id).map {
                    ChartPoint(it.startedAtEpochMs, it.value(selected.metric))
                }
            }.orEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun openSession(sessionId: Long) {
        selection.update { it.copy(sessionId = sessionId) }
    }

    fun closeSession() {
        selection.update { it.copy(sessionId = null) }
    }

    fun selectExercise(exerciseId: Long) {
        selection.update { it.copy(exerciseId = exerciseId) }
    }

    fun selectMetric(metric: ChartMetric) {
        selection.update { it.copy(metric = metric) }
    }

    private fun ExerciseSessionStats.value(metric: ChartMetric): Double = when (metric) {
        ChartMetric.MAX_WEIGHT -> maxWeightKg
        ChartMetric.ESTIMATED_1RM -> estimated1RmKg
        ChartMetric.VOLUME -> volumeKg
    }

    private fun SessionHistory.toItem() = SessionItem(
        id = session.id,
        workoutName = session.workoutDayName,
        startedAtEpochMs = session.startedAtEpochMs,
        durationMs = (session.finishedAtEpochMs ?: session.startedAtEpochMs) -
            session.startedAtEpochMs,
        volumeKg = WorkoutAnalytics.calculateSessionVolume(sets),
        completedSets = sets.size,
    )

    private fun SessionHistory.toDetail() = SessionDetail(
        session = toItem(),
        notes = session.notes,
        exercises = sets.groupBy { it.exerciseId }.values.map {
            SessionExercise(it.first().exerciseName, it)
        },
    )
}

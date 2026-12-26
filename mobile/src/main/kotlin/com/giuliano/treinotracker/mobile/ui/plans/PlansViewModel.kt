package com.giuliano.treinotracker.mobile.ui.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giuliano.treinotracker.mobile.data.DayDraft
import com.giuliano.treinotracker.mobile.data.ExerciseDraft
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.shared.Exercise
import com.giuliano.treinotracker.shared.WorkoutDay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlanDay(
    val day: WorkoutDay,
    val exercises: List<Exercise>,
    val archived: List<Exercise>,
)

data class PlansUiState(
    val isLoading: Boolean = true,
    val days: List<PlanDay> = emptyList(),
    val expandedDayId: Long? = null,
    val showArchived: Boolean = false,
)

enum class DayError { NAME_REQUIRED }

enum class ExerciseError { NAME_REQUIRED, GROUP_REQUIRED, INVALID_SETS, INVALID_REPS, INVALID_REST }

class PlansViewModel(private val repository: WorkoutRepository) : ViewModel() {

    private data class Selection(val dayId: Long? = null, val showArchived: Boolean = false)

    private val selection = MutableStateFlow(Selection())

    val uiState: StateFlow<PlansUiState> = combine(
        repository.observeWorkoutDays(),
        repository.observeAllExercises(),
        selection,
    ) { days, exercises, selected ->
        val byDay = exercises.groupBy { it.workoutDayId }
        PlansUiState(
            isLoading = false,
            days = days.map { day ->
                val (archived, active) = byDay[day.id].orEmpty().partition { it.isArchived }
                PlanDay(day, active, archived)
            },
            expandedDayId = selected.dayId,
            showArchived = selected.showArchived,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlansUiState())

    fun toggleDay(dayId: Long) {
        selection.update { Selection(dayId = dayId.takeIf { id -> id != it.dayId }) }
    }

    fun toggleArchived() {
        selection.update { it.copy(showArchived = !it.showArchived) }
    }

    /** Cria ([dayId] nulo) ou altera a ficha. Devolve o problema que impediu a gravação. */
    fun saveDay(dayId: Long?, draft: DayDraft): DayError? {
        if (draft.name.isBlank()) return DayError.NAME_REQUIRED
        write {
            if (dayId == null) {
                val created = repository.createDay(draft)
                selection.value = Selection(dayId = created)
            } else {
                repository.updateDay(dayId, draft)
            }
        }
        return null
    }

    fun setDayActive(dayId: Long, isActive: Boolean) = write {
        repository.setDayActive(dayId, isActive)
    }

    fun moveDay(dayId: Long, offset: Int) = write { repository.moveDay(dayId, offset) }

    /** Cria ([exerciseId] nulo) ou altera o exercício. Devolve o problema que impediu a gravação. */
    fun saveExercise(dayId: Long, exerciseId: Long?, draft: ExerciseDraft): ExerciseError? {
        validate(draft)?.let { return it }
        write {
            if (exerciseId == null) {
                repository.createExercise(dayId, draft)
            } else {
                repository.updateExercise(exerciseId, draft)
            }
        }
        return null
    }

    fun setExerciseArchived(exerciseId: Long, isArchived: Boolean) = write {
        repository.setExerciseArchived(exerciseId, isArchived)
    }

    fun moveExercise(exerciseId: Long, offset: Int) = write {
        repository.moveExercise(exerciseId, offset)
    }

    private fun validate(draft: ExerciseDraft): ExerciseError? = when {
        draft.name.isBlank() -> ExerciseError.NAME_REQUIRED
        draft.muscleGroup.isBlank() -> ExerciseError.GROUP_REQUIRED
        draft.targetSets !in 1..MAX_SETS -> ExerciseError.INVALID_SETS
        draft.minReps < 1 || draft.maxReps < draft.minReps -> ExerciseError.INVALID_REPS
        draft.restSeconds !in 0..MAX_REST_SECONDS -> ExerciseError.INVALID_REST
        else -> null
    }

    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private companion object {
        const val MAX_SETS = 20
        const val MAX_REST_SECONDS = 3_600
    }
}

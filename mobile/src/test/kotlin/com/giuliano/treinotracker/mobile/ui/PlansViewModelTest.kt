package com.giuliano.treinotracker.mobile.ui

import com.giuliano.treinotracker.mobile.data.DayDraft
import com.giuliano.treinotracker.mobile.data.ExerciseDraft
import com.giuliano.treinotracker.mobile.ui.plans.DayError
import com.giuliano.treinotracker.mobile.ui.plans.ExerciseError
import com.giuliano.treinotracker.mobile.ui.plans.PlanDay
import com.giuliano.treinotracker.mobile.ui.plans.PlansUiState
import com.giuliano.treinotracker.mobile.ui.plans.PlansViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlansViewModelTest : ViewModelTestBase() {

    private val draft = ExerciseDraft("Flexão", "Peito", 3, 8, 12, 60, 1.0)

    private suspend fun viewModel(): PlansViewModel {
        repository.seedIfEmpty()
        return tracked { PlansViewModel(repository) }
    }

    private suspend fun PlansViewModel.awaitState(predicate: (PlansUiState) -> Boolean = { true }) =
        uiState.first { !it.isLoading && predicate(it) }

    private fun PlansUiState.day(id: Long): PlanDay = days.first { it.day.id == id }

    @Test
    fun `cria ficha no fim da lista e ja a abre`() = runTest {
        val viewModel = viewModel()

        assertNull(viewModel.saveDay(null, DayDraft(" Cardio ", "Esteira", 6)))
        val state = viewModel.awaitState { it.days.size == 6 && it.expandedDayId != null }

        val created = state.days.last().day
        assertEquals("Cardio", created.name)
        assertEquals(6, created.dayOfWeek)
        assertEquals(created.id, state.expandedDayId)
    }

    @Test
    fun `edita ficha preservando posicao e situacao`() = runTest {
        val viewModel = viewModel()
        val day = viewModel.awaitState().days[2].day
        viewModel.setDayActive(day.id, false)
        viewModel.awaitState { !it.day(day.id).day.isActive }

        viewModel.saveDay(day.id, DayDraft("Pernas B", "", 7))
        val edited = viewModel.awaitState { it.day(day.id).day.name == "Pernas B" }.day(day.id).day

        assertEquals(day.copy(name = "Pernas B", description = "", dayOfWeek = 7, isActive = false), edited)
    }

    @Test
    fun `nao grava ficha sem nome`() = runTest {
        assertEquals(DayError.NAME_REQUIRED, viewModel().saveDay(null, DayDraft("  ", "", 1)))
    }

    @Test
    fun `reordena fichas sem passar das pontas`() = runTest {
        val viewModel = viewModel()
        val ids = viewModel.awaitState().days.map { it.day.id }

        viewModel.moveDay(ids[0], -1)
        viewModel.moveDay(ids[1], -1)
        val state = viewModel.awaitState { it.days.first().day.id == ids[1] }

        assertEquals(listOf(ids[1], ids[0]) + ids.drop(2), state.days.map { it.day.id })
    }

    @Test
    fun `cria e edita exercicio preservando a ordem`() = runTest {
        val viewModel = viewModel()
        val dayId = viewModel.awaitState().days.first().day.id

        assertNull(viewModel.saveExercise(dayId, null, draft))
        val created = viewModel.awaitState { it.day(dayId).exercises.size == 6 }
            .day(dayId).exercises.last()
        assertEquals("Flexão", created.name)
        assertEquals(1.0, created.weightIncrementKg, 0.0)

        viewModel.saveExercise(dayId, created.id, draft.copy(name = "Flexão Diamante", maxReps = 20))
        val edited = viewModel.awaitState { s ->
            s.day(dayId).exercises.any { it.name == "Flexão Diamante" }
        }.day(dayId).exercises.last()

        assertEquals(created.copy(name = "Flexão Diamante", maxReps = 20), edited)
    }

    @Test
    fun `valida os campos do exercicio`() = runTest {
        val viewModel = viewModel()
        fun error(value: ExerciseDraft) = viewModel.saveExercise(1, null, value)

        assertEquals(ExerciseError.NAME_REQUIRED, error(draft.copy(name = "")))
        assertEquals(ExerciseError.GROUP_REQUIRED, error(draft.copy(muscleGroup = " ")))
        assertEquals(ExerciseError.INVALID_SETS, error(draft.copy(targetSets = 0)))
        assertEquals(ExerciseError.INVALID_REPS, error(draft.copy(minReps = 10, maxReps = 8)))
        assertEquals(ExerciseError.INVALID_REST, error(draft.copy(restSeconds = -1)))
    }

    @Test
    fun `mover pula o exercicio arquivado e restaurar o leva para o fim`() = runTest {
        val viewModel = viewModel()
        val day = viewModel.awaitState().days.first()
        val dayId = day.day.id
        val ids = day.exercises.map { it.id }

        viewModel.setExerciseArchived(ids[1], true)
        val archived = viewModel.awaitState { it.day(dayId).archived.isNotEmpty() }.day(dayId)
        assertEquals(listOf(ids[1]), archived.archived.map { it.id })

        viewModel.moveExercise(ids[2], -1)
        val moved = viewModel.awaitState { it.day(dayId).exercises.first().id == ids[2] }
        assertEquals(listOf(ids[2], ids[0], ids[3], ids[4]), moved.day(dayId).exercises.map { it.id })

        viewModel.setExerciseArchived(ids[1], false)
        val restored = viewModel.awaitState { it.day(dayId).archived.isEmpty() }
        assertEquals(
            listOf(ids[2], ids[0], ids[3], ids[4], ids[1]),
            restored.day(dayId).exercises.map { it.id },
        )
    }

    @Test
    fun `arquivar preserva o historico`() = runTest {
        val viewModel = viewModel()
        val dayId = viewModel.awaitState().days.first().day.id
        val session = repository.startSession(dayId)
        repository.ensureSetsForSession(session.id)
        val set = repository.getSetsForSession(session.id).first()
        repository.updateSet(set.id) { it.copy(isCompleted = true) }
        repository.finishSession(session.id)

        viewModel.setExerciseArchived(set.exerciseId, true)
        viewModel.awaitState { it.day(dayId).archived.isNotEmpty() }

        val history = repository.observeSessionHistory().first().single()
        assertEquals(listOf(set.exerciseId), history.sets.map { it.exerciseId })
    }
}

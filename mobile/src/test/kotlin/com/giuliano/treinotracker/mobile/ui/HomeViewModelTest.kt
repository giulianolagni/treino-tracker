package com.giuliano.treinotracker.mobile.ui

import com.giuliano.treinotracker.mobile.ui.home.HomeUiState
import com.giuliano.treinotracker.mobile.ui.home.HomeViewModel
import com.giuliano.treinotracker.mobile.ui.home.LastSessionSummary
import com.giuliano.treinotracker.shared.SetLog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeViewModelTest : ViewModelTestBase() {

    private var today = 3

    private suspend fun viewModel(): HomeViewModel {
        repository.seedIfEmpty()
        return tracked { HomeViewModel(repository, currentDayOfWeek = { today }) }
    }

    private suspend fun HomeViewModel.awaitState(predicate: (HomeUiState) -> Boolean = { true }) =
        uiState.first { !it.isLoading && predicate(it) }

    private suspend fun days() = repository.observeWorkoutDays().first()

    @Test
    fun `destaca o treino do dia atual e lista os demais`() = runTest {
        val state = viewModel().awaitState()

        assertEquals("Pernas", state.featuredDay?.name)
        assertTrue(state.isFeaturedToday)
        assertEquals(listOf(1, 2, 4, 5), state.otherDays.map { it.dayOfWeek })
        assertNull(state.activeSession)
        assertNull(state.lastSession)
    }

    @Test
    fun `no fim de semana sugere o proximo treino`() = runTest {
        today = 6
        val viewModel = viewModel()

        val state = viewModel.awaitState()
        assertEquals(1, state.featuredDay?.dayOfWeek)
        assertFalse(state.isFeaturedToday)

        today = 2
        viewModel.refreshToday()
        assertEquals(2, viewModel.awaitState { it.isFeaturedToday }.featuredDay?.dayOfWeek)
    }

    @Test
    fun `detecta treino em andamento e o retoma`() = runTest {
        val viewModel = viewModel()
        val session = repository.startSession(days().first().id)

        viewModel.awaitState { it.activeSession != null }
        viewModel.resumeWorkout()

        assertEquals(session.id, viewModel.openWorkout.first())
    }

    @Test
    fun `resume a ultima sessao concluida`() = runTest {
        val viewModel = viewModel()
        val day = days().first()
        val exercise = repository.observeExercises(day.id).first().first()
        now = 10_000L
        val session = repository.startSession(day.id)
        repository.saveSet(
            SetLog(
                sessionId = session.id,
                exerciseId = exercise.id,
                exerciseName = exercise.name,
                setNumber = 1,
                weightKg = 50.0,
                reps = 10,
                isCompleted = true,
                restSeconds = 90,
            ),
        )
        now = 3_610_000L
        repository.finishSession(session.id)

        val summary = viewModel.awaitState { it.lastSession != null }.lastSession

        assertEquals(LastSessionSummary(day.name, 10_000L, 3_600_000L, 500.0), summary)
    }

    @Test
    fun `ficha com todos os exercicios arquivados continua destacada e pode ser iniciada`() =
        runTest {
            val viewModel = viewModel()
            val day = days().first { it.dayOfWeek == today }
            repository.observeExercises(day.id).first()
                .forEach { repository.setExerciseArchived(it.id, true) }

            assertEquals(day.id, viewModel.awaitState().featuredDay?.id)
            viewModel.startWorkout(day.id)
            val sessionId = viewModel.openWorkout.first()

            val state = viewModel.awaitState { it.activeSession != null }
            assertEquals(sessionId, state.activeSession?.id)
            assertTrue(repository.getSetsForSession(sessionId).isEmpty())
        }

    @Test
    fun `iniciar treino cria a sessao e pede para abri-la`() = runTest {
        val viewModel = viewModel()
        val day = days()[1]

        viewModel.startWorkout(day.id)
        val sessionId = viewModel.openWorkout.first()

        assertEquals(day.id, repository.getActiveSession()?.workoutDayId)
        assertEquals(sessionId, repository.getActiveSession()?.id)
    }
}

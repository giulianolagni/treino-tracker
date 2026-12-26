package com.giuliano.treinotracker.mobile.ui

import com.giuliano.treinotracker.mobile.ui.history.ChartMetric
import com.giuliano.treinotracker.mobile.ui.history.HistoryUiState
import com.giuliano.treinotracker.mobile.ui.history.HistoryViewModel
import com.giuliano.treinotracker.mobile.ui.history.chartRange
import com.giuliano.treinotracker.mobile.ui.history.dateLabelIndices
import com.giuliano.treinotracker.shared.Exercise
import com.giuliano.treinotracker.shared.SetLog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryViewModelTest : ViewModelTestBase() {

    private suspend fun viewModel(): HistoryViewModel {
        repository.seedIfEmpty()
        return tracked { HistoryViewModel(repository) }
    }

    private suspend fun HistoryViewModel.awaitState(
        predicate: (HistoryUiState) -> Boolean = { true },
    ) = uiState.first { !it.isLoading && predicate(it) }

    private suspend fun exercises(): List<Exercise> {
        val day = repository.observeWorkoutDays().first().first()
        return repository.observeExercises(day.id).first()
    }

    /** Treino com as séries (carga, reps) do exercício; um minuto de duração. */
    private suspend fun workout(
        startedAt: Long,
        exercise: Exercise,
        vararg sets: Pair<Double, Int>,
        finish: Boolean = true,
    ): Long {
        now = startedAt
        val session = repository.startSession(exercise.workoutDayId)
        sets.forEachIndexed { index, (weight, reps) ->
            repository.saveSet(
                SetLog(
                    sessionId = session.id,
                    exerciseId = exercise.id,
                    exerciseName = exercise.name,
                    setNumber = index + 1,
                    weightKg = weight,
                    reps = reps,
                    isCompleted = true,
                    restSeconds = 90,
                ),
            )
        }
        now = startedAt + 60_000
        if (finish) repository.finishSession(session.id)
        return session.id
    }

    @Test
    fun `lista as sessoes da mais recente para a mais antiga`() = runTest {
        val viewModel = viewModel()
        val exercise = exercises().first()
        val older = workout(1_000, exercise, 40.0 to 10)
        val newer = workout(100_000, exercise, 50.0 to 8, 50.0 to 6)

        val sessions = viewModel.awaitState { it.sessions.size == 2 && it.sessions[0].completedSets == 2 }
            .sessions

        assertEquals(listOf(newer, older), sessions.map { it.id })
        assertEquals(700.0, sessions.first().volumeKg, 0.0)
        assertEquals(60_000L, sessions.first().durationMs)
    }

    @Test
    fun `abre e fecha o detalhe da sessao com series por exercicio`() = runTest {
        val viewModel = viewModel()
        val (first, second) = exercises()
        val id = workout(1_000, first, 40.0 to 10, 45.0 to 8, finish = false)
        repository.saveSet(
            SetLog(
                sessionId = id,
                exerciseId = second.id,
                exerciseName = second.name,
                setNumber = 1,
                weightKg = 20.0,
                reps = 12,
                isCompleted = true,
                restSeconds = 90,
            ),
        )
        repository.finishSession(id)

        viewModel.openSession(id)
        val detail = viewModel.awaitState { it.detail?.exercises?.size == 2 }.detail!!

        assertEquals(listOf(first.name, second.name), detail.exercises.map { it.name })
        assertEquals(listOf(1, 2), detail.exercises.first().sets.map { it.setNumber })
        viewModel.closeSession()
        assertNull(viewModel.awaitState { it.detail == null }.detail)
    }

    @Test
    fun `calcula os pontos de cada metrica ignorando o treino em andamento`() = runTest {
        val viewModel = viewModel()
        val exercise = exercises()[1]
        workout(1_000, exercise, 60.0 to 6, 50.0 to 12)
        workout(100_000, exercise, 55.0 to 6)
        workout(200_000, exercise, 100.0 to 1, finish = false)

        val state = viewModel.awaitState { it.points.size == 2 }
        // Sem escolha, mostra o exercício treinado.
        assertEquals(exercise.id, state.selectedExercise?.id)
        assertEquals(listOf(60.0, 55.0), state.points.map { it.value })
        assertEquals(listOf(1_000L, 100_000L), state.points.map { it.epochMs })
        assertEquals(0, state.recordIndex)

        viewModel.selectMetric(ChartMetric.ESTIMATED_1RM)
        val oneRm = viewModel.awaitState { it.metric == ChartMetric.ESTIMATED_1RM }.points
        assertEquals(72.0, oneRm[0].value, 1e-9)
        assertEquals(66.0, oneRm[1].value, 1e-9)

        viewModel.selectMetric(ChartMetric.VOLUME)
        val volume = viewModel.awaitState { it.metric == ChartMetric.VOLUME }.points
        assertEquals(listOf(960.0, 330.0), volume.map { it.value })
    }

    @Test
    fun `exercicio sem treinos fica sem pontos`() = runTest {
        val viewModel = viewModel()
        val (first, second) = exercises()
        workout(1_000, first, 40.0 to 10)

        viewModel.selectExercise(second.id)
        val state = viewModel.awaitState { it.selectedExercise?.id == second.id }

        assertTrue(state.points.isEmpty())
        assertNull(state.recordIndex)
    }

    @Test
    fun `eixos do grafico aceitam valores iguais e limitam as datas`() {
        assertEquals(0.0..1.0, chartRange(listOf(0.0, 0.0)))
        assertEquals(90.0..110.0, chartRange(listOf(100.0, 100.0)))
        assertEquals(listOf(0, 1, 2), dateLabelIndices(3))
        assertEquals(listOf(0, 3, 6, 9), dateLabelIndices(10))
    }
}

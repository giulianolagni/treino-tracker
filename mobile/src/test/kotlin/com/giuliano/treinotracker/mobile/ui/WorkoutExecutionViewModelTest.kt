package com.giuliano.treinotracker.mobile.ui

import com.giuliano.treinotracker.mobile.timer.RestTimerController
import com.giuliano.treinotracker.mobile.timer.RestTimerState
import com.giuliano.treinotracker.mobile.ui.workout.SetUiState
import com.giuliano.treinotracker.mobile.ui.workout.WorkoutExecutionViewModel
import com.giuliano.treinotracker.mobile.ui.workout.WorkoutUiState
import com.giuliano.treinotracker.shared.PersonalRecordType
import com.giuliano.treinotracker.shared.ProgressionStatus
import com.giuliano.treinotracker.shared.SetLog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutExecutionViewModelTest : ViewModelTestBase() {

    private val timer = RestTimerController(clock = { now })

    private suspend fun dayId(): Long {
        repository.seedIfEmpty()
        return repository.observeWorkoutDays().first().first().id
    }

    /** Sessão concluída com uma série do primeiro exercício (Supino Reto). */
    private suspend fun pastSession(weightKg: Double, reps: Int) {
        val dayId = dayId()
        val exercise = repository.observeExercises(dayId).first().first()
        now += 1_000
        val session = repository.startSession(dayId)
        repository.saveSet(
            SetLog(
                sessionId = session.id,
                exerciseId = exercise.id,
                exerciseName = exercise.name,
                setNumber = 1,
                weightKg = weightKg,
                reps = reps,
                isCompleted = true,
                restSeconds = 120,
            ),
        )
        repository.finishSession(session.id)
        now += 1_000
    }

    private fun viewModelFor(sessionId: Long) =
        tracked { WorkoutExecutionViewModel(repository, sessionId, timer) }

    private suspend fun open(): Pair<WorkoutExecutionViewModel, Long> {
        val sessionId = repository.startSession(dayId()).id
        val viewModel = viewModelFor(sessionId)
        viewModel.await { !it.isLoading }
        return viewModel to sessionId
    }

    private suspend fun WorkoutExecutionViewModel.await(
        predicate: (WorkoutUiState) -> Boolean,
    ): WorkoutUiState = uiState.first(predicate)

    private fun WorkoutUiState.firstSet(): SetUiState = exercises.first().sets.first()

    private suspend fun WorkoutExecutionViewModel.awaitFirstSet(
        predicate: (SetUiState) -> Boolean,
    ) = await { !it.isLoading && predicate(it.firstSet()) }.firstSet()

    @Test
    fun `abre com as series planejadas e marca primeira vez`() = runTest {
        val (viewModel, sessionId) = open()

        val state = viewModel.uiState.value
        assertEquals(5, state.exercises.size)
        assertEquals(4, state.exercises.first().sets.size)
        assertNull(state.firstSet().reference)
        assertEquals(ProgressionStatus.FIRST_TIME, state.firstSet().progression)
        assertEquals(state.totalSets, repository.getSetsForSession(sessionId).size)
    }

    @Test
    fun `ajusta carga e repeticoes com o passo escolhido sem perder toques`() = runTest {
        val (viewModel, _) = open()
        val set = viewModel.uiState.value.firstSet().set
        val exerciseId = set.exerciseId
        assertEquals(2.5, viewModel.uiState.value.exercises.first().weightStepKg, 0.0)

        repeat(4) { viewModel.increaseWeight(set.id) }
        viewModel.awaitFirstSet { it.set.weightKg == 10.0 }

        viewModel.selectWeightStep(exerciseId, 5.0)
        viewModel.increaseWeight(set.id)
        viewModel.awaitFirstSet { it.set.weightKg == 15.0 }

        viewModel.selectWeightStep(exerciseId, 1.0)
        viewModel.decreaseWeight(set.id)
        viewModel.awaitFirstSet { it.set.weightKg == 14.0 }

        repeat(3) { viewModel.adjustReps(set.id, 1) }
        viewModel.adjustReps(set.id, -1)
        viewModel.awaitFirstSet { it.set.reps == set.reps + 2 }
    }

    @Test
    fun `carga e repeticoes nao ficam negativas`() = runTest {
        val (viewModel, _) = open()
        val set = viewModel.uiState.value.firstSet().set

        viewModel.decreaseWeight(set.id)
        viewModel.adjustReps(set.id, -100)

        assertEquals(0.0, viewModel.awaitFirstSet { it.set.reps == 0 }.set.weightKg, 0.0)
    }

    @Test
    fun `concluir serie inicia o descanso e desmarcar o cancela`() = runTest {
        val (viewModel, sessionId) = open()
        val set = viewModel.uiState.value.firstSet().set

        viewModel.toggleCompleted(set.id)
        val running = timer.state.first { it is RestTimerState.Running }
        assertEquals(
            RestTimerState.Running(120, 120, now + 120_000, "Supino Reto"),
            running,
        )
        viewModel.awaitFirstSet { it.set.isCompleted }
        assertNotNull(repository.getSetsForSession(sessionId).first().completedAtEpochMs)

        viewModel.toggleCompleted(set.id)
        timer.state.first { it == RestTimerState.Idle }
        viewModel.awaitFirstSet { !it.set.isCompleted }
        assertNull(repository.getSetsForSession(sessionId).first().completedAtEpochMs)
    }

    @Test
    fun `mostra a referencia da ultima sessao e indica superacao`() = runTest {
        pastSession(weightKg = 32.5, reps = 10)
        val (viewModel, _) = open()

        val initial = viewModel.uiState.value.firstSet()
        assertEquals(32.5, initial.reference?.weightKg)
        assertEquals(10, initial.reference?.reps)
        assertEquals(32.5, initial.set.weightKg, 0.0)
        assertEquals(ProgressionStatus.MAINTAINED, initial.progression)

        viewModel.increaseWeight(initial.set.id)
        viewModel.awaitFirstSet { it.progression == ProgressionStatus.IMPROVED }
    }

    @Test
    fun `serie extra e alteracoes sobrevivem a reabertura`() = runTest {
        val (viewModel, sessionId) = open()
        val exerciseId = viewModel.uiState.value.firstSet().set.exerciseId

        viewModel.addSet(exerciseId)
        viewModel.increaseWeight(viewModel.uiState.value.firstSet().set.id)
        val before = viewModel.await {
            it.exercises.first().sets.size == 5 && it.firstSet().set.weightKg == 2.5
        }

        val reopened = viewModelFor(sessionId).await { !it.isLoading }

        assertEquals(before.exercises, reopened.exercises)
    }

    @Test
    fun `finalizar gera resumo com volume comparativo e recordes do historico`() = runTest {
        pastSession(weightKg = 100.0, reps = 5) // Melhor marca, mais antiga.
        pastSession(weightKg = 60.0, reps = 10) // Sessão anterior: 600 kg.
        val (viewModel, sessionId) = open()
        val set = viewModel.uiState.value.firstSet().set

        viewModel.selectWeightStep(set.exerciseId, 5.0)
        repeat(3) { viewModel.increaseWeight(set.id) } // 75 kg × 10
        viewModel.toggleCompleted(set.id)
        now += 1_800_000
        viewModel.finishWorkout()

        val summary = requireNotNull(viewModel.await { it.summary != null }.summary)
        assertEquals(750.0, summary.totalVolumeKg, 0.0)
        assertEquals(1, summary.completedSets)
        assertEquals(1_800_000, summary.durationMs)
        assertEquals(25.0, summary.volumeDeltaPercent!!, 0.001)
        // Supera a sessão anterior, mas não a mais antiga: nem 100 kg de carga, nem 116,7 kg de 1RM.
        assertEquals(emptyList<PersonalRecordType>(), summary.personalRecords.map { it.type })
        assertNull(repository.getActiveSession())
        assertNotNull(repository.getSession(sessionId)?.finishedAtEpochMs)
        assertEquals(RestTimerState.Idle, timer.state.value)
        assertEquals(false, viewModel.uiState.value.isClosed)

        viewModel.dismissSummary()
        viewModel.await { it.isClosed }
    }

    @Test
    fun `recorde batido aparece no resumo`() = runTest {
        pastSession(weightKg = 60.0, reps = 10)
        val (viewModel, _) = open()
        val set = viewModel.uiState.value.firstSet().set

        viewModel.increaseWeight(set.id)
        viewModel.toggleCompleted(set.id)
        viewModel.finishWorkout()

        val records = viewModel.await { it.summary != null }.summary!!.personalRecords
        assertEquals(
            listOf(PersonalRecordType.MAX_WEIGHT, PersonalRecordType.ESTIMATED_1RM),
            records.map { it.type },
        )
        assertEquals(62.5, records.first().value, 0.0)
        assertEquals(60.0, records.first().previousValue, 0.0)
    }

    @Test
    fun `carga decimal com passos de 2,5 e 1,0 permanece exata`() = runTest {
        pastSession(weightKg = 12.5, reps = 10)
        val (viewModel, sessionId) = open()
        val set = viewModel.uiState.value.firstSet().set

        viewModel.increaseWeight(set.id)
        viewModel.awaitFirstSet { it.set.weightKg == 15.0 }
        viewModel.selectWeightStep(set.exerciseId, 1.0)
        viewModel.increaseWeight(set.id)
        viewModel.awaitFirstSet { it.set.weightKg == 16.0 }
        viewModel.selectWeightStep(set.exerciseId, 2.5)
        viewModel.decreaseWeight(set.id)
        viewModel.awaitFirstSet { it.set.weightKg == 13.5 }

        assertEquals(13.5, repository.getSetsForSession(sessionId).first().weightKg, 0.0)
    }

    @Test
    fun `ficha com todos os exercicios arquivados abre vazia e pode ser descartada`() = runTest {
        val dayId = dayId()
        repository.observeExercises(dayId).first()
            .forEach { repository.setExerciseArchived(it.id, true) }
        val (viewModel, sessionId) = open()

        val state = viewModel.uiState.value
        assertEquals(emptyList<Any>(), state.exercises)
        assertEquals(0, state.totalSets)
        assertEquals(0, state.completedSets)

        viewModel.discardWorkout()
        viewModel.await { it.isClosed }
        assertNull(repository.getSession(sessionId))
    }

    @Test
    fun `arquivar tudo com o treino em andamento mantem as series na tela`() = runTest {
        val (viewModel, sessionId) = open()
        val totalSets = viewModel.uiState.value.totalSets
        repository.observeExercises(dayId()).first()
            .forEach { repository.setExerciseArchived(it.id, true) }

        val reopened = viewModelFor(sessionId).await { !it.isLoading }

        assertEquals(totalSets, reopened.totalSets)
    }

    @Test
    fun `descartar treino apaga a sessao e fecha a tela`() = runTest {
        val (viewModel, sessionId) = open()

        viewModel.discardWorkout()
        viewModel.await { it.isClosed }

        assertNull(repository.getSession(sessionId))
    }
}

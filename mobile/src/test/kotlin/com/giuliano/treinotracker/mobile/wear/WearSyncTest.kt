package com.giuliano.treinotracker.mobile.wear

import com.giuliano.treinotracker.mobile.timer.RestTimerController
import com.giuliano.treinotracker.mobile.timer.RestTimerState
import com.giuliano.treinotracker.mobile.ui.ViewModelTestBase
import com.giuliano.treinotracker.mobile.ui.workout.WorkoutExecutionViewModel
import com.giuliano.treinotracker.shared.SetLog
import com.giuliano.treinotracker.shared.WearProtocolConstants
import com.giuliano.treinotracker.shared.wear.WearActiveSessionState
import com.giuliano.treinotracker.shared.wear.WearCommand
import com.giuliano.treinotracker.shared.wear.WearProtocolSerializer
import com.giuliano.treinotracker.shared.wear.WearTimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearSyncTest : ViewModelTestBase() {

    private val timer = RestTimerController(clock = { now })
    private val published = mutableMapOf<String, ByteArray>()
    private var publishFails = false
    private val syncScope = CoroutineScope(Dispatchers.Unconfined)

    /** Roda antes de o banco ser fechado, para não sobrar coleta aberta. */
    @After
    fun stopSync() = syncScope.cancel()

    private fun handler() = WearCommandHandler(
        repository = repository,
        timer = timer,
        currentDayOfWeek = { 1 },
        timerContext = Dispatchers.Unconfined,
    )

    private fun manager() = MobileWearSyncManager(
        repository = repository,
        timer = timer,
        publisher = { path, data ->
            check(!publishFails) { "Relógio indisponível" }
            published[path] = data
        },
        scope = syncScope,
        clock = { now },
        currentDayOfWeek = { 1 },
    )

    private fun session(): WearActiveSessionState = requireNotNull(
        WearProtocolSerializer.decodeSession(
            published.getValue(WearProtocolConstants.PATH_ACTIVE_SESSION),
        ),
    )

    private fun wearTimer(): WearTimerState? =
        published[WearProtocolConstants.PATH_TIMER_STATE]
            ?.let(WearProtocolSerializer::decodeTimer)

    @Test
    fun `comandos iniciam o treino, concluem a serie e controlam o descanso`() = runTest {
        val handler = handler()
        val manager = manager()
        repository.seedIfEmpty()

        manager.publishSnapshot()
        assertEquals(false, session().hasActiveSession)
        assertTrue(session().todaySuggestedDayName.isNotEmpty())
        // Sem descanso neste processo, nada é publicado sobre o cronômetro.
        assertNull(wearTimer())

        handler.handle(WearCommand.StartTodayWorkout)
        manager.publishSnapshot()
        val first = session()
        val setId = requireNotNull(first.currentSetId)
        assertEquals(1, first.currentSetNumber)
        assertTrue(first.totalSetsCount > 0)

        handler.handle(WearCommand.AdjustWeight(setId, 2.5))
        handler.handle(WearCommand.AdjustReps(setId, 1))
        manager.publishSnapshot()
        assertEquals(first.weightKg + 2.5, session().weightKg, 0.0)
        assertEquals(first.reps + 1, session().reps)

        handler.handle(WearCommand.CompleteCurrentSet(setId, 40.0, 8))
        manager.publishSnapshot()
        assertEquals(1, session().completedSetsCount)
        assertEquals(2, session().currentSetNumber)
        val rest = requireNotNull(wearTimer())
        assertTrue(rest.isRunning)

        // Repetir o comando não reinicia o descanso.
        now += 5_000
        handler.handle(WearCommand.CompleteCurrentSet(setId, 40.0, 8))
        assertEquals(rest.endTimeEpochMs, running().endTimeEpochMs)

        handler.handle(WearCommand.TimerAddSeconds(15))
        assertEquals(rest.endTimeEpochMs + 15_000, running().endTimeEpochMs)

        handler.handle(WearCommand.TimerSkip)
        manager.publishSnapshot()
        assertEquals(false, wearTimer()?.isRunning)
        assertEquals(0L, wearTimer()?.endTimeEpochMs)
    }

    @Test
    fun `descanso que termina sozinho mantem o instante de termino`() = runTest {
        val manager = manager()
        manager.start()

        timer.start(60, "Supino Reto")
        val endTime = running().endTimeEpochMs
        now = endTime
        timer.tick()
        manager.publishSnapshot()

        assertEquals(false, wearTimer()?.isRunning)
        assertEquals(endTime, wearTimer()?.endTimeEpochMs)
    }

    @Test
    fun `comando nao altera serie de treino ja concluido`() = runTest {
        val handler = handler()
        handler.handle(WearCommand.StartTodayWorkout)
        val sessionId = requireNotNull(repository.getActiveSession()).id
        val set = repository.getSetsForSession(sessionId).first()
        repository.finishSession(sessionId)

        handler.handle(WearCommand.CompleteCurrentSet(set.id, 99.0, 9))
        handler.handle(WearCommand.AdjustWeight(set.id, 5.0))

        assertEquals(set, repository.getSetsForSession(sessionId).first())
        assertEquals(RestTimerState.Idle, timer.state.value)
    }

    private fun executionScreen(sessionId: Long) =
        tracked { WorkoutExecutionViewModel(repository, sessionId, timer) }

    private suspend fun WorkoutExecutionViewModel.awaitSet(
        setId: Long,
        predicate: (SetLog) -> Boolean,
    ) {
        uiState.first { state ->
            state.exercises.flatMap { it.sets }.any { it.set.id == setId && predicate(it.set) }
        }
    }

    @Test
    fun `desmarcar no celular a serie concluida pelo relogio cancela o descanso`() = runTest {
        val handler = handler()
        handler.handle(WearCommand.StartTodayWorkout)
        val sessionId = requireNotNull(repository.getActiveSession()).id
        val setId = repository.getSetsForSession(sessionId).first().id
        val screen = executionScreen(sessionId)
        screen.awaitSet(setId) { !it.isCompleted }

        handler.handle(WearCommand.CompleteCurrentSet(setId, 40.0, 8))
        running()
        screen.awaitSet(setId) { it.isCompleted }
        screen.toggleCompleted(setId)

        timer.state.first { it == RestTimerState.Idle }
        screen.awaitSet(setId) { !it.isCompleted }
    }

    @Test
    fun `desmarcar outra serie mantem o descanso iniciado pelo relogio`() = runTest {
        val handler = handler()
        handler.handle(WearCommand.StartTodayWorkout)
        val sessionId = requireNotNull(repository.getActiveSession()).id
        val (first, second) = repository.getSetsForSession(sessionId).map { it.id }
        val screen = executionScreen(sessionId)
        screen.awaitSet(first) { !it.isCompleted }

        screen.toggleCompleted(first)
        screen.awaitSet(first) { it.isCompleted }
        timer.state.first { it is RestTimerState.Running }
        screen.skipRest()
        handler.handle(WearCommand.CompleteCurrentSet(second, 40.0, 8))
        val rest = running()

        screen.toggleCompleted(first)
        // As escritas são enfileiradas: quando esta aparecer, o desmarcar já terminou.
        screen.adjustReps(second, 1)
        screen.awaitSet(second) { it.reps == 9 }

        assertEquals(rest, running())
    }

    @Test
    fun `carga decimal ajustada pelo relogio nao acumula erro`() = runTest {
        val handler = handler()
        handler.handle(WearCommand.StartTodayWorkout)
        val sessionId = requireNotNull(repository.getActiveSession()).id
        val setId = repository.getSetsForSession(sessionId).first().id
        suspend fun weight() = repository.getSetsForSession(sessionId).first().weightKg
        suspend fun adjust(deltaKg: Double) =
            handler.handle(WearCommand.AdjustWeight(setId, deltaKg))

        adjust(12.5)
        adjust(2.5)
        adjust(1.0)
        assertEquals(16.0, weight(), 0.0)
        repeat(3) { adjust(0.1) }
        assertEquals(16.3, weight(), 0.0)

        handler.handle(WearCommand.CompleteCurrentSet(setId, 12.5000000001, 8))
        assertEquals(12.5, weight(), 0.0)
    }

    @Test
    fun `ficha com todos os exercicios arquivados publica treino sem series`() = runTest {
        repository.seedIfEmpty()
        val day = repository.observeWorkoutDays().first().first { it.dayOfWeek == 1 }
        repository.observeExercises(day.id).first()
            .forEach { repository.setExerciseArchived(it.id, true) }
        val manager = manager()
        manager.start()

        handler().handle(WearCommand.StartTodayWorkout)
        manager.publishSnapshot()

        val state = session()
        assertTrue(state.hasActiveSession)
        assertEquals(day.name, state.workoutDayName)
        assertNull(state.currentSetId)
        assertEquals(0, state.totalSetsCount)
        assertEquals(0, state.completedSetsCount)
    }

    @Test
    fun `relogio indisponivel nao gera excecao`() = runTest {
        repository.seedIfEmpty()
        publishFails = true
        val manager = manager()

        manager.start()
        manager.publishSnapshot()

        assertTrue(published.isEmpty())
    }

    private fun running() = timer.state.value as RestTimerState.Running
}

package com.giuliano.treinotracker.wear

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.giuliano.treinotracker.shared.wear.WearActiveSessionState
import com.giuliano.treinotracker.shared.wear.WearCommand
import com.giuliano.treinotracker.shared.wear.WearTimerState
import com.giuliano.treinotracker.wear.data.WearSyncClient
import com.giuliano.treinotracker.wear.device.RestAlert
import com.giuliano.treinotracker.wear.device.WakeGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val START = 1_000_000L

private class FakeClient : WearSyncClient {
    override val session = MutableStateFlow<WearActiveSessionState?>(null)
    override val timer = MutableStateFlow<WearTimerState?>(null)
    override val isPhoneConnected = MutableStateFlow(false)
    val sent = mutableListOf<WearCommand>()
    var delivers = true
    var refreshes = 0

    override suspend fun refresh() {
        refreshes++
    }

    override suspend fun send(command: WearCommand): Boolean {
        sent += command
        return delivers
    }
}

private class FakeWakeGuard : WakeGuard {
    var timeoutMs: Long? = null

    override fun acquire(timeoutMs: Long) {
        this.timeoutMs = timeoutMs
    }

    override fun release() {
        timeoutMs = null
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WearWorkoutViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val client = FakeClient()
    private val wakeGuard = FakeWakeGuard()
    private var vibrations = 0

    private val now: Long get() = START + dispatcher.scheduler.currentTime

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(): WearWorkoutViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = WearWorkoutViewModel(
                client = client,
                alert = RestAlert { vibrations++ },
                wakeGuard = wakeGuard,
                clock = { now },
            ) as T
        }
        val viewModel = ViewModelProvider(store, factory)[WearWorkoutViewModel::class.java]
        runCurrent()
        return viewModel
    }

    private fun activeSet(weightKg: Double = 30.0, reps: Int = 10, setId: Long = 11) =
        WearActiveSessionState(
            hasActiveSession = true,
            sessionId = 3,
            currentSetId = setId,
            currentSetNumber = 1,
            totalSetsForExercise = 4,
            weightKg = weightKg,
            weightIncrementKg = 2.5,
            reps = reps,
            totalSetsCount = 4,
            updatedAtEpochMs = now,
        )

    private fun running(seconds: Int) = WearTimerState(
        isRunning = true,
        endTimeEpochMs = now + seconds * 1_000L,
        totalSeconds = seconds,
        exerciseName = "Supino Reto",
        updatedAtEpochMs = now,
    )

    private fun stopped(endTimeEpochMs: Long) = WearTimerState(
        isRunning = false,
        endTimeEpochMs = endTimeEpochMs,
        updatedAtEpochMs = now,
    )

    @Test
    fun `vai da tela ociosa a serie ativa, descanso e aviso haptico ao zerar`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            assertEquals(WearScreen.IDLE, viewModel.uiState.value.screen)

            client.session.value = activeSet()
            runCurrent()
            assertEquals(WearScreen.WORKOUT, viewModel.uiState.value.screen)

            client.timer.value = running(90)
            runCurrent()
            assertEquals(WearScreen.REST, viewModel.uiState.value.screen)
            assertEquals(90, viewModel.uiState.value.rest?.remainingSeconds)
            assertEquals(93_000L, wakeGuard.timeoutMs)

            advanceTimeBy(30_000)
            runCurrent()
            assertEquals(60, viewModel.uiState.value.rest?.remainingSeconds)
            assertEquals(0, vibrations)

            advanceTimeBy(60_000)
            runCurrent()
            assertEquals(1, vibrations)
            assertNull(wakeGuard.timeoutMs)
            assertEquals(WearScreen.WORKOUT, viewModel.uiState.value.screen)
        }

    @Test
    fun `fim avisado pelo celular antes da contagem local vibra uma unica vez`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val timer = running(60)
            client.timer.value = timer
            advanceTimeBy(59_900)

            client.timer.value = stopped(timer.endTimeEpochMs)
            runCurrent()
            advanceTimeBy(5_000)
            runCurrent()

            assertEquals(1, vibrations)
            assertNull(viewModel.uiState.value.rest)
        }

    @Test
    fun `pular no celular ou no relogio nao vibra`() = runTest(dispatcher) {
        val viewModel = viewModel()
        client.timer.value = running(60)
        runCurrent()
        client.timer.value = stopped(0)
        runCurrent()
        assertNull(viewModel.uiState.value.rest)

        advanceTimeBy(1_000)
        val timer = running(60)
        client.timer.value = timer
        runCurrent()
        viewModel.skipRest()
        runCurrent()
        // Uma reentrega do mesmo descanso não o reabre.
        client.timer.value = timer.copy(updatedAtEpochMs = now + 1)
        advanceTimeBy(120_000)
        runCurrent()

        assertEquals(listOf<WearCommand>(WearCommand.TimerSkip), client.sent)
        assertNull(viewModel.uiState.value.rest)
        assertNull(wakeGuard.timeoutMs)
        assertEquals(0, vibrations)
    }

    @Test
    fun `descanso ja vencido ao abrir o app e ignorado`() = runTest(dispatcher) {
        client.timer.value = running(60).copy(endTimeEpochMs = START - 1)

        val viewModel = viewModel()

        assertNull(viewModel.uiState.value.rest)
        assertEquals(0, vibrations)
    }

    @Test
    fun `mais 15 segundos adia o aviso`() = runTest(dispatcher) {
        val viewModel = viewModel()
        val timer = running(30)
        client.timer.value = timer
        runCurrent()

        viewModel.addRestTime()
        client.timer.value = timer.copy(endTimeEpochMs = timer.endTimeEpochMs + 15_000)
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(0, vibrations)
        assertEquals(15, viewModel.uiState.value.rest?.remainingSeconds)

        advanceTimeBy(15_000)
        runCurrent()
        assertEquals(1, vibrations)
        assertEquals(listOf<WearCommand>(WearCommand.TimerAddSeconds(15)), client.sent)
    }

    @Test
    fun `envia os comandos com os valores mostrados na tela`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.startTodayWorkout()
        client.session.value = activeSet()
        runCurrent()

        viewModel.adjustWeight(1)
        viewModel.adjustWeight(1)
        viewModel.adjustReps(-1)
        viewModel.completeSet()
        runCurrent()

        assertEquals(
            listOf(
                WearCommand.StartTodayWorkout,
                WearCommand.AdjustWeight(11, 2.5),
                WearCommand.AdjustWeight(11, 2.5),
                WearCommand.AdjustReps(11, -1),
                WearCommand.CompleteCurrentSet(11, 35.0, 9),
            ),
            client.sent,
        )
        assertEquals(35.0, viewModel.uiState.value.session!!.weightKg, 0.0)

        // Uma confirmação intermediária não desfaz o que já foi tocado.
        client.session.value = activeSet(weightKg = 32.5)
        runCurrent()
        assertEquals(35.0, viewModel.uiState.value.session!!.weightKg, 0.0)

        // A série seguinte mostra os próprios valores.
        client.session.value = activeSet(weightKg = 20.0, reps = 8, setId = 12)
        runCurrent()
        assertEquals(20.0, viewModel.uiState.value.session!!.weightKg, 0.0)
    }

    @Test
    fun `falha de envio e sinalizada e desfaz o ajuste`() = runTest(dispatcher) {
        val viewModel = viewModel()
        client.session.value = activeSet()
        runCurrent()
        client.delivers = false

        viewModel.adjustWeight(1)
        runCurrent()

        assertTrue(viewModel.uiState.value.sendFailed)
        assertEquals(30.0, viewModel.uiState.value.session!!.weightKg, 0.0)
    }

    @Test
    fun `abrir o app e reconectar pedem sincronizacao`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onAppOpened()
        runCurrent()
        client.isPhoneConnected.value = true
        runCurrent()

        assertEquals(1, client.refreshes)
        assertEquals(listOf(WearCommand.RequestSync, WearCommand.RequestSync), client.sent)
        assertTrue(viewModel.uiState.value.isPhoneConnected)
    }
}

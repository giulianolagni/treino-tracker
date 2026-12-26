package com.giuliano.treinotracker.wear

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giuliano.treinotracker.shared.WorkoutAnalytics
import com.giuliano.treinotracker.shared.wear.WearActiveSessionState
import com.giuliano.treinotracker.shared.wear.WearCommand
import com.giuliano.treinotracker.shared.wear.WearTimerState
import com.giuliano.treinotracker.wear.data.WearSyncClient
import com.giuliano.treinotracker.wear.device.RestAlert
import com.giuliano.treinotracker.wear.device.WakeGuard
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class WearScreen { IDLE, WORKOUT, REST }

data class RestUiState(
    val remainingSeconds: Int,
    val totalSeconds: Int,
    val exerciseName: String,
) {
    /** Fração do descanso que ainda falta. */
    val progress: Float
        get() = if (totalSeconds > 0) {
            (remainingSeconds.toFloat() / totalSeconds).coerceIn(0f, 1f)
        } else {
            0f
        }
}

data class WearUiState(
    val isPhoneConnected: Boolean = false,
    val session: WearActiveSessionState? = null,
    val rest: RestUiState? = null,
    val sendFailed: Boolean = false,
) {
    val screen: WearScreen
        get() = when {
            rest != null -> WearScreen.REST
            session?.hasActiveSession == true -> WearScreen.WORKOUT
            else -> WearScreen.IDLE
        }
}

class WearWorkoutViewModel(
    private val client: WearSyncClient,
    private val alert: RestAlert,
    private val wakeGuard: WakeGuard,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    /** Carga e repetições já tocadas no relógio e ainda não confirmadas pelo celular. */
    private data class SetEdit(val setId: Long, val weightKg: Double, val reps: Int)

    private val edit = MutableStateFlow<SetEdit?>(null)
    private val rest = MutableStateFlow<RestUiState?>(null)
    private val sendFailed = MutableStateFlow(false)

    /** Mantém os comandos na ordem dos toques. */
    private val sending = Mutex()

    private var editExpiry: Job? = null
    private var countdown: Job? = null

    /** Término do descanso em contagem. */
    private var countingEndTime: Long? = null

    /** Término já avisado ou pulado, para não repetir o aviso. */
    private var handledEndTime: Long? = null

    val uiState: StateFlow<WearUiState> = combine(
        client.isPhoneConnected,
        client.session,
        edit,
        rest,
        sendFailed,
    ) { connected, session, pending, currentRest, failed ->
        WearUiState(
            isPhoneConnected = connected,
            session = session?.applying(pending),
            rest = currentRest,
            sendFailed = failed,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, WearUiState())

    init {
        // Coletas presas ao ViewModel: a contagem continua com a tela apagada.
        viewModelScope.launch { client.timer.collect(::onTimer) }
        viewModelScope.launch { client.session.collect(::onSession) }
        viewModelScope.launch {
            client.isPhoneConnected.drop(1).filter { it }.collect {
                client.send(WearCommand.RequestSync)
            }
        }
    }

    /** Pede um estado fresco sempre que o app é aberto. */
    fun onAppOpened() {
        viewModelScope.launch {
            client.refresh()
            client.send(WearCommand.RequestSync)
        }
    }

    fun startTodayWorkout() = send(WearCommand.StartTodayWorkout)

    /** [direction] é -1 ou 1, em passos do incremento do exercício. */
    fun adjustWeight(direction: Int) {
        val session = uiState.value.session ?: return
        val setId = session.currentSetId ?: return
        val delta = direction * session.weightIncrementKg
        val weight = WorkoutAnalytics.adjustWeight(currentEdit(session).weightKg, delta)
        hold(currentEdit(session).copy(weightKg = weight))
        send(WearCommand.AdjustWeight(setId, delta))
    }

    fun adjustReps(delta: Int) {
        val session = uiState.value.session ?: return
        val setId = session.currentSetId ?: return
        val reps = (currentEdit(session).reps + delta).coerceAtLeast(0)
        hold(currentEdit(session).copy(reps = reps))
        send(WearCommand.AdjustReps(setId, delta))
    }

    fun completeSet() {
        val session = uiState.value.session ?: return
        val setId = session.currentSetId ?: return
        val values = currentEdit(session)
        send(WearCommand.CompleteCurrentSet(setId, values.weightKg, values.reps))
    }

    fun addRestTime() = send(WearCommand.TimerAddSeconds(REST_STEP_SECONDS))

    fun skipRest() {
        handledEndTime = countingEndTime
        stopCountdown()
        send(WearCommand.TimerSkip)
    }

    override fun onCleared() {
        wakeGuard.release()
    }

    /** Lê a edição direto da fonte, pois o [uiState] pode ainda não refletir o último toque. */
    private fun currentEdit(session: WearActiveSessionState): SetEdit {
        val setId = requireNotNull(session.currentSetId)
        return edit.value?.takeIf { it.setId == setId }
            ?: SetEdit(setId, session.weightKg, session.reps)
    }

    private fun WearActiveSessionState.applying(pending: SetEdit?): WearActiveSessionState =
        if (pending != null && pending.setId == currentSetId) {
            copy(weightKg = pending.weightKg, reps = pending.reps)
        } else {
            this
        }

    private fun hold(value: SetEdit) {
        edit.value = value
        editExpiry?.cancel()
        // Sem confirmação, volta a valer o que o celular informou.
        editExpiry = viewModelScope.launch {
            delay(EDIT_TIMEOUT_MS)
            edit.value = null
        }
    }

    private fun onSession(session: WearActiveSessionState?) {
        sendFailed.value = false
        edit.update { pending ->
            pending?.takeUnless {
                session?.currentSetId != it.setId ||
                    (session.weightKg == it.weightKg && session.reps == it.reps)
            }
        }
    }

    private fun send(command: WearCommand) {
        viewModelScope.launch {
            val delivered = sending.withLock { client.send(command) }
            sendFailed.value = !delivered
            if (!delivered) edit.value = null
        }
    }

    private fun onTimer(timer: WearTimerState?) {
        if (timer == null) return
        if (!timer.isRunning) {
            // O celular mantém o término quando o descanso acaba sozinho.
            if (timer.endTimeEpochMs == countingEndTime) finishCountdown() else stopCountdown()
            return
        }
        if (timer.endTimeEpochMs == handledEndTime) return
        if (timer.remainingSeconds(clock()) == 0) {
            // Um descanso que já chegou vencido, sem ter sido contado aqui, não avisa.
            if (countingEndTime != null) finishCountdown()
            return
        }
        countdown?.cancel()
        countingEndTime = timer.endTimeEpochMs
        wakeGuard.acquire(timer.endTimeEpochMs - clock() + WAKE_MARGIN_MS)
        countdown = viewModelScope.launch {
            var remaining = timer.remainingSeconds(clock())
            while (remaining > 0) {
                rest.value = RestUiState(remaining, timer.totalSeconds, timer.exerciseName)
                // Dorme até a virada do próximo segundo.
                delay(timer.endTimeEpochMs - clock() - (remaining - 1) * 1_000L)
                remaining = timer.remainingSeconds(clock())
            }
            finishCountdown()
        }
    }

    private fun finishCountdown() {
        if (countingEndTime == null) return
        handledEndTime = countingEndTime
        alert.vibrate()
        stopCountdown()
    }

    private fun stopCountdown() {
        countdown?.cancel()
        countdown = null
        countingEndTime = null
        rest.value = null
        wakeGuard.release()
    }

    companion object {
        const val REST_STEP_SECONDS = 15
        private const val WAKE_MARGIN_MS = 3_000L
        private const val EDIT_TIMEOUT_MS = 4_000L
    }
}

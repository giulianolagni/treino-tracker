package com.giuliano.treinotracker.mobile.wear

import android.util.Log
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.mobile.timer.RestTimer
import com.giuliano.treinotracker.mobile.timer.RestTimerState
import com.giuliano.treinotracker.shared.WearProtocolConstants
import com.giuliano.treinotracker.shared.suggestedFor
import com.giuliano.treinotracker.shared.wear.WearActiveSessionState
import com.giuliano.treinotracker.shared.wear.WearProtocolSerializer
import com.giuliano.treinotracker.shared.wear.WearTimerState
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Espelha no relógio o treino em andamento e o descanso. Falhas de envio (relógio ausente, Play
 * Services sem suporte) são apenas registradas em log. [scope] deve usar a thread principal.
 */
class MobileWearSyncManager(
    private val repository: WorkoutRepository,
    private val timer: RestTimer,
    private val publisher: WearDataPublisher,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val currentDayOfWeek: () -> Int = { LocalDate.now().dayOfWeek.value },
) {
    private val today = MutableStateFlow(currentDayOfWeek())
    private val publishing = Mutex()

    /** Término do último descanso visto; zero enquanto este processo não teve nenhum. */
    private var lastEndTimeEpochMs = 0L

    /** Publica cada mudança enquanto o processo do app estiver vivo. */
    fun start() {
        scope.launch { sessionStates().distinctUntilChanged().collect(::publishSession) }
        scope.launch {
            timer.state.map(::toWearTimer).distinctUntilChanged().collect(::publishTimer)
        }
    }

    /** Reenvia o estado atual mesmo sem mudanças, em resposta a um comando do relógio. */
    suspend fun publishSnapshot() {
        withContext(scope.coroutineContext.minusKey(Job)) {
            today.value = currentDayOfWeek()
            publishSession(sessionStates().first())
            publishTimer(toWearTimer(timer.state.value))
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun sessionStates(): Flow<WearActiveSessionState> = combine(
        repository.observeActiveSession(),
        repository.observeWorkoutDays(),
        repository.observeAllExercises(),
        today,
    ) { session, days, exercises, dayOfWeek ->
        Triple(session, days.suggestedFor(dayOfWeek)?.name.orEmpty(), exercises)
    }.flatMapLatest { (session, suggested, exercises) ->
        if (session == null) {
            flowOf(
                WearActiveSessionState(
                    hasActiveSession = false,
                    todaySuggestedDayName = suggested,
                    updatedAtEpochMs = 0,
                ),
            )
        } else {
            repository.observeSetsForSession(session.id).map { sets ->
                val exerciseId = currentSet(sets)?.exerciseId
                activeSessionState(
                    session = session,
                    suggestedDayName = suggested,
                    sets = sets,
                    weightIncrementKg = exercises.firstOrNull { it.id == exerciseId }
                        ?.weightIncrementKg,
                    references = exerciseId
                        ?.let { repository.getLastSessionSetsForExercise(it, session.id) }
                        .orEmpty(),
                )
            }
        }
    }

    /** Ignora os segundos restantes: o relógio faz a própria contagem a partir do término. */
    private fun toWearTimer(state: RestTimerState): WearTimerState = when (state) {
        is RestTimerState.Running -> {
            lastEndTimeEpochMs = state.endTimeEpochMs
            WearTimerState(
                isRunning = true,
                endTimeEpochMs = state.endTimeEpochMs,
                totalSeconds = state.totalSeconds,
                exerciseName = state.exerciseName,
                updatedAtEpochMs = 0,
            )
        }
        is RestTimerState.Finished -> WearTimerState(
            isRunning = false,
            endTimeEpochMs = lastEndTimeEpochMs,
            exerciseName = state.exerciseName,
            updatedAtEpochMs = 0,
        )
        RestTimerState.Idle ->
            WearTimerState(isRunning = false, endTimeEpochMs = 0, updatedAtEpochMs = 0)
    }

    private suspend fun publishSession(state: WearActiveSessionState) = publish(
        WearProtocolConstants.PATH_ACTIVE_SESSION,
    ) { WearProtocolSerializer.encode(state.copy(updatedAtEpochMs = clock())) }

    private suspend fun publishTimer(state: WearTimerState) {
        // Um processo recém-criado não pode cancelar um descanso que o relógio ainda conta.
        if (lastEndTimeEpochMs == 0L) return
        publish(WearProtocolConstants.PATH_TIMER_STATE) {
            WearProtocolSerializer.encode(state.copy(updatedAtEpochMs = clock()))
        }
    }

    private suspend fun publish(path: String, data: () -> ByteArray) {
        try {
            publishing.withLock {
                withTimeout(PUBLISH_TIMEOUT_MS) { publisher.publish(path, data()) }
            }
        } catch (e: Exception) {
            // O estouro do tempo limite é só mais uma falha de envio; o cancelamento real segue.
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            Log.w(TAG, "Não foi possível sincronizar $path com o relógio", e)
        }
    }

    private companion object {
        const val TAG = "MobileWearSync"
        const val PUBLISH_TIMEOUT_MS = 10_000L
    }
}

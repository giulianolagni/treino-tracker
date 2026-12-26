package com.giuliano.treinotracker.mobile.timer

sealed interface RestTimerState {

    data object Idle : RestTimerState

    /** [endTimeEpochMs] é a referência; [remainingSeconds] é derivado dele a cada atualização. */
    data class Running(
        val remainingSeconds: Int,
        val totalSeconds: Int,
        val endTimeEpochMs: Long,
        val exerciseName: String,
    ) : RestTimerState

    data class Finished(val exerciseName: String) : RestTimerState
}

/**
 * Cronômetro de descanso sem dependências do Android. Como se baseia no instante de término, não
 * acumula atraso quando as atualizações falham ou chegam tarde.
 */
class RestTimerStateMachine(private val clock: () -> Long = System::currentTimeMillis) {

    var state: RestTimerState = RestTimerState.Idle
        private set

    fun start(durationSeconds: Int, exerciseName: String): RestTimerState {
        state = if (durationSeconds <= 0) {
            RestTimerState.Idle
        } else {
            RestTimerState.Running(
                remainingSeconds = durationSeconds,
                totalSeconds = durationSeconds,
                endTimeEpochMs = clock() + durationSeconds * 1_000L,
                exerciseName = exerciseName,
            )
        }
        return state
    }

    fun addSeconds(seconds: Int): RestTimerState = shift(seconds)

    fun subtractSeconds(seconds: Int): RestTimerState = shift(-seconds)

    /** Encerra o descanso, ou dispensa o aviso de descanso concluído. */
    fun skip(): RestTimerState {
        state = RestTimerState.Idle
        return state
    }

    fun tick(nowEpochMs: Long = clock()): RestTimerState {
        val running = state as? RestTimerState.Running ?: return state
        state = running.at(nowEpochMs)
        return state
    }

    private fun shift(seconds: Int): RestTimerState {
        val now = clock()
        val running = tick(now) as? RestTimerState.Running ?: return state
        val moved = running.copy(
            totalSeconds = running.totalSeconds + seconds.coerceAtLeast(0),
            endTimeEpochMs = running.endTimeEpochMs + seconds * 1_000L,
        )
        state = moved.at(now)
        return state
    }

    private fun RestTimerState.Running.at(nowEpochMs: Long): RestTimerState {
        val remainingMs = endTimeEpochMs - nowEpochMs
        if (remainingMs <= 0) return RestTimerState.Finished(exerciseName)
        // Arredonda para cima: só mostra zero quando o descanso de fato termina.
        return copy(remainingSeconds = ((remainingMs + 999) / 1_000).toInt())
    }
}

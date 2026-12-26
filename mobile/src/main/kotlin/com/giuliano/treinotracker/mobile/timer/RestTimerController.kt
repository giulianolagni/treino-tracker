package com.giuliano.treinotracker.mobile.timer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Cronômetro de descanso compartilhado entre telas, serviço e notificação. */
interface RestTimer {
    val state: StateFlow<RestTimerState>

    fun start(durationSeconds: Int, exerciseName: String)

    fun addSeconds(seconds: Int)

    fun subtractSeconds(seconds: Int)

    fun skip()
}

/**
 * Publica o estado da [RestTimerStateMachine] como fluxo. Deve ser usado somente na thread
 * principal. [onStarted] é chamado quando um descanso começa, para subir o serviço.
 */
class RestTimerController(
    clock: () -> Long = System::currentTimeMillis,
    private val onStarted: () -> Unit = {},
) : RestTimer {

    private val machine = RestTimerStateMachine(clock)
    private val mutableState = MutableStateFlow(machine.state)
    override val state: StateFlow<RestTimerState> = mutableState.asStateFlow()

    override fun start(durationSeconds: Int, exerciseName: String) {
        mutableState.value = machine.start(durationSeconds, exerciseName)
        if (mutableState.value is RestTimerState.Running) onStarted()
    }

    override fun addSeconds(seconds: Int) {
        mutableState.value = machine.addSeconds(seconds)
    }

    override fun subtractSeconds(seconds: Int) {
        mutableState.value = machine.subtractSeconds(seconds)
    }

    override fun skip() {
        mutableState.value = machine.skip()
    }

    fun tick() {
        mutableState.value = machine.tick()
    }
}

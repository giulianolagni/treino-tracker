package com.giuliano.treinotracker.mobile.timer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Cronômetro de descanso compartilhado entre telas, serviço e notificação. */
interface RestTimer {
    val state: StateFlow<RestTimerState>

    /** [triggerSetId] é a série cuja conclusão pediu o descanso, no celular ou no relógio. */
    fun start(durationSeconds: Int, exerciseName: String, triggerSetId: Long? = null)

    fun addSeconds(seconds: Int)

    fun subtractSeconds(seconds: Int)

    fun skip()

    /** Encerra o descanso somente se ele foi iniciado pela série [setId]. */
    fun cancelForSet(setId: Long)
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

    /** Série que disparou o descanso atual, mantida até ele ser encerrado ou substituído. */
    private var triggerSetId: Long? = null

    override fun start(durationSeconds: Int, exerciseName: String, triggerSetId: Long?) {
        this.triggerSetId = triggerSetId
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
        triggerSetId = null
        mutableState.value = machine.skip()
    }

    override fun cancelForSet(setId: Long) {
        if (triggerSetId == setId) skip()
    }

    fun tick() {
        mutableState.value = machine.tick()
    }
}

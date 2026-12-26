package com.giuliano.treinotracker.wear.device

/** Aviso no pulso de que o descanso terminou. */
fun interface RestAlert {
    fun vibrate()
}

/** Mantém o processador ativo durante a contagem regressiva. */
interface WakeGuard {
    fun acquire(timeoutMs: Long)

    fun release()
}

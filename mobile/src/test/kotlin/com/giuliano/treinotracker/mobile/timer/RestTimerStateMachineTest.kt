package com.giuliano.treinotracker.mobile.timer

import org.junit.Assert.assertEquals
import org.junit.Test

class RestTimerStateMachineTest {

    private var now = 10_000L
    private val machine = RestTimerStateMachine(clock = { now })

    private fun running() = machine.state as RestTimerState.Running

    @Test
    fun `inicio guarda o instante de termino`() {
        machine.start(90, "Supino Reto")

        assertEquals(RestTimerState.Running(90, 90, 100_000L, "Supino Reto"), machine.state)
    }

    @Test
    fun `contagem segue o relogio e arredonda para cima`() {
        machine.start(90, "Supino Reto")

        machine.tick(10_001L)
        assertEquals(90, running().remainingSeconds)
        // Um salto grande, como após o app ficar parado, não acumula atraso.
        machine.tick(70_000L)
        assertEquals(30, running().remainingSeconds)
        machine.tick(99_999L)
        assertEquals(1, running().remainingSeconds)
    }

    @Test
    fun `somar 15 segundos adia o termino sem passar do total`() {
        machine.start(90, "Supino Reto")

        machine.addSeconds(15)

        assertEquals(RestTimerState.Running(105, 105, 115_000L, "Supino Reto"), machine.state)
    }

    @Test
    fun `subtrair 15 segundos antecipa o termino`() {
        machine.start(90, "Supino Reto")

        machine.subtractSeconds(15)

        assertEquals(RestTimerState.Running(75, 90, 85_000L, "Supino Reto"), machine.state)
    }

    @Test
    fun `subtrair alem do restante conclui em vez de ficar negativo`() {
        machine.start(10, "Supino Reto")

        machine.subtractSeconds(15)

        assertEquals(RestTimerState.Finished("Supino Reto"), machine.state)
    }

    @Test
    fun `pular volta ao repouso`() {
        machine.start(90, "Supino Reto")

        assertEquals(RestTimerState.Idle, machine.skip())
        assertEquals(RestTimerState.Idle, machine.tick(500_000L))
    }

    @Test
    fun `zerar leva a concluido e ajustes posteriores sao ignorados`() {
        machine.start(90, "Supino Reto")

        now = 100_000L
        assertEquals(RestTimerState.Finished("Supino Reto"), machine.tick())
        assertEquals(RestTimerState.Finished("Supino Reto"), machine.addSeconds(15))
    }

    @Test
    fun `somar depois do termino ainda nao processado nao ressuscita o descanso`() {
        machine.start(30, "Supino Reto")

        now = 60_000L

        assertEquals(RestTimerState.Finished("Supino Reto"), machine.addSeconds(15))
    }
}

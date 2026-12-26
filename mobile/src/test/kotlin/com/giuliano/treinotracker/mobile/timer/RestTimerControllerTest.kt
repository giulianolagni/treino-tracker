package com.giuliano.treinotracker.mobile.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RestTimerControllerTest {

    private var now = 1_000L
    private val timer = RestTimerController(clock = { now })

    private fun isRunning() = timer.state.value is RestTimerState.Running

    @Test
    fun `so a serie que iniciou o descanso o cancela`() {
        timer.start(60, "Supino Reto", triggerSetId = 1)

        timer.cancelForSet(2)
        assertTrue(isRunning())

        timer.cancelForSet(1)
        assertEquals(RestTimerState.Idle, timer.state.value)
    }

    @Test
    fun `um novo descanso substitui a serie anterior`() {
        timer.start(60, "Supino Reto", triggerSetId = 1)
        timer.start(60, "Supino Reto", triggerSetId = 2)

        timer.cancelForSet(1)

        assertTrue(isRunning())
    }

    @Test
    fun `descanso pulado esquece a serie`() {
        timer.start(60, "Supino Reto", triggerSetId = 1)
        timer.skip()
        timer.start(60, "Supino Reto")

        timer.cancelForSet(1)

        assertTrue(isRunning())
    }

    @Test
    fun `desmarcar depois do fim dispensa o aviso`() {
        timer.start(60, "Supino Reto", triggerSetId = 1)
        now += 60_000
        timer.tick()

        timer.cancelForSet(1)

        assertEquals(RestTimerState.Idle, timer.state.value)
    }
}

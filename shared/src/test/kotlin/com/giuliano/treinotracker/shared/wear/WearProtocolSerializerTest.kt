package com.giuliano.treinotracker.shared.wear

import com.giuliano.treinotracker.shared.SharedConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearProtocolSerializerTest {

    private val session = WearActiveSessionState(
        hasActiveSession = true,
        sessionId = 3,
        workoutDayName = "Peito e Tríceps",
        todaySuggestedDayName = "Costas e Bíceps",
        currentExerciseId = 7,
        currentExerciseName = "Supino Reto",
        currentSetId = 11,
        currentSetNumber = 2,
        totalSetsForExercise = 4,
        weightKg = 32.5,
        weightIncrementKg = 2.5,
        reps = 10,
        previousWeightKg = 30.0,
        previousReps = 12,
        completedSetsCount = 1,
        totalSetsCount = 18,
        updatedAtEpochMs = 123,
    )

    private val timer = WearTimerState(
        isRunning = true,
        endTimeEpochMs = 100_000,
        totalSeconds = 90,
        exerciseName = "Supino Reto",
        updatedAtEpochMs = 10_000,
    )

    private val commands = listOf(
        WearCommand.StartTodayWorkout,
        WearCommand.CompleteCurrentSet(setId = 11, weightKg = 32.5, reps = 10),
        WearCommand.AdjustWeight(setId = 11, deltaKg = -2.5),
        WearCommand.AdjustReps(setId = 11, deltaReps = 1),
        WearCommand.TimerAddSeconds(deltaSeconds = 15),
        WearCommand.TimerSkip,
        WearCommand.RequestSync,
    )

    @Test
    fun `estado da sessao sobrevive a ida e volta`() {
        val decoded = WearProtocolSerializer.decodeSession(WearProtocolSerializer.encode(session))
        assertEquals(session, decoded)

        val idle = WearActiveSessionState(hasActiveSession = false, updatedAtEpochMs = 1)
        assertEquals(
            idle,
            WearProtocolSerializer.decodeSession(WearProtocolSerializer.encode(idle)),
        )
    }

    @Test
    fun `estado do cronometro sobrevive a ida e volta`() {
        val decoded = WearProtocolSerializer.decodeTimer(WearProtocolSerializer.encode(timer))
        assertEquals(timer, decoded)
    }

    @Test
    fun `todos os comandos sobrevivem a ida e volta com caminhos distintos`() {
        commands.forEach { command ->
            val bytes = WearProtocolSerializer.encode(command)
            assertEquals(command, WearProtocolSerializer.decodeCommand(bytes))
            assertTrue(command.path.startsWith("/treino/cmd/"))
        }
        assertEquals(commands.size, commands.map { it.path }.toSet().size)
    }

    @Test
    fun `mensagens carregam a versao do protocolo`() {
        val json = WearProtocolSerializer.encode(WearCommand.TimerSkip).decodeToString()
        assertTrue("\"protocolVersion\":${SharedConstants.PROTOCOL_VERSION}" in json)
    }

    @Test
    fun `payloads invalidos sao recusados sem excecao`() {
        val otherVersion = WearProtocolSerializer.encode(timer.copy(protocolVersion = 99))
        val invalid = listOf(
            byteArrayOf(),
            byteArrayOf(0, -1, 17),
            "não é json".encodeToByteArray(),
            "[1,2]".encodeToByteArray(),
            "{}".encodeToByteArray(),
            """{"protocolVersion":1}""".encodeToByteArray(),
            otherVersion,
        )
        invalid.forEach {
            assertNull(WearProtocolSerializer.decodeSession(it))
            assertNull(WearProtocolSerializer.decodeTimer(it))
            assertNull(WearProtocolSerializer.decodeCommand(it))
        }
        val unknown = """{"protocolVersion":1,"command":{"type":"desconhecido"}}"""
        assertNull(WearProtocolSerializer.decodeCommand(unknown.encodeToByteArray()))
    }

    @Test
    fun `tempo restante vem do instante de termino e nunca e negativo`() {
        assertEquals(90, timer.remainingSeconds(10_000))
        assertEquals(90, timer.remainingSeconds(10_001))
        assertEquals(89, timer.remainingSeconds(11_000))
        // Uma leitura atrasada não acumula diferença.
        assertEquals(15, timer.remainingSeconds(85_000))
        assertEquals(1, timer.remainingSeconds(99_999))
        assertEquals(0, timer.remainingSeconds(100_000))
        assertEquals(0, timer.remainingSeconds(500_000))
        assertEquals(0, timer.copy(isRunning = false).remainingSeconds(10_000))
    }
}

package com.giuliano.treinotracker.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSerializerTest {

    private val payload = BackupPayload(
        exportedAtEpochMs = 1_700_000_000_000,
        workoutDays = listOf(WorkoutDay(id = 1, dayOfWeek = 1, name = "Peito e Tríceps")),
        exercises = listOf(
            Exercise(
                id = 1,
                workoutDayId = 1,
                name = "Supino Reto",
                muscleGroup = "Peito",
                targetSets = 4,
                minReps = 8,
                maxReps = 12,
                defaultRestSeconds = 120,
                isArchived = true,
            ),
        ),
        sessions = listOf(
            WorkoutSession(
                id = 1,
                workoutDayId = 1,
                workoutDayName = "Peito e Tríceps",
                startedAtEpochMs = 1_000,
                finishedAtEpochMs = 2_000,
                notes = "Bom treino",
            ),
            WorkoutSession(id = 2, workoutDayId = 1, workoutDayName = "Peito", startedAtEpochMs = 3_000),
        ),
        setLogs = listOf(
            SetLog(
                id = 1,
                sessionId = 1,
                exerciseId = 1,
                exerciseName = "Supino Reto",
                setNumber = 1,
                weightKg = 62.5,
                reps = 10,
                isCompleted = true,
                completedAtEpochMs = 1_500,
                restSeconds = 120,
            ),
        ),
    )

    private fun assertInvalid(json: String) {
        val result = BackupSerializer.decode(json)
        assertTrue("Deveria falhar: $json", result.exceptionOrNull() is InvalidBackupException)
    }

    @Test
    fun `round-trip preserva todos os dados`() {
        val json = BackupSerializer.encode(payload)

        assertEquals(payload, BackupSerializer.decode(json).getOrThrow())
    }

    @Test
    fun `encode formata o JSON e inclui valores padrao`() {
        val json = BackupSerializer.encode(payload)

        assertTrue(json.contains("\n"))
        assertTrue(json.contains("\"schemaVersion\": 1"))
        assertTrue(json.contains("\"weightIncrementKg\": 2.5"))
        assertTrue(json.contains("\"finishedAtEpochMs\": null"))
    }

    @Test
    fun `JSON vazio e rejeitado`() {
        assertInvalid("")
        assertInvalid("   ")
        assertInvalid("{}")
        assertInvalid("[]")
        assertInvalid("null")
    }

    @Test
    fun `JSON corrompido e rejeitado`() {
        val json = BackupSerializer.encode(payload)

        assertInvalid(json.dropLast(20))
        assertInvalid("isto não é JSON")
        assertInvalid(json.replace("\"reps\": 10", "\"reps\": \"dez\""))
        assertInvalid(json.replace("\"dayOfWeek\": 1", "\"dayOfWeek\": 9"))
    }

    @Test
    fun `backup sem as listas e rejeitado`() {
        assertInvalid("""{"schemaVersion": 1, "exportedAtEpochMs": 0}""")
    }

    @Test
    fun `versao de schema invalida ou ausente e rejeitada`() {
        val json = BackupSerializer.encode(payload)

        assertInvalid(json.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"))
        assertInvalid(json.replace("\"schemaVersion\": 1", "\"schemaVersion\": \"1\""))
        assertInvalid(json.replace("\"schemaVersion\": 1,", ""))
    }

    @Test
    fun `ids repetidos e dois treinos em andamento sao rejeitados`() {
        val repeated = payload.copy(workoutDays = payload.workoutDays + payload.workoutDays)
        val twoActive = payload.copy(
            sessions = payload.sessions.map { it.copy(finishedAtEpochMs = null) },
        )

        assertInvalid(BackupSerializer.encode(repeated))
        assertInvalid(BackupSerializer.encode(twoActive))
    }
}

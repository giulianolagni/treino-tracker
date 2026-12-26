package com.giuliano.treinotracker.shared

import com.giuliano.treinotracker.shared.WorkoutAnalytics.calculateSessionVolume
import com.giuliano.treinotracker.shared.WorkoutAnalytics.calculateSetVolume
import com.giuliano.treinotracker.shared.WorkoutAnalytics.compareSessions
import com.giuliano.treinotracker.shared.WorkoutAnalytics.compareSetProgression
import com.giuliano.treinotracker.shared.WorkoutAnalytics.detectPersonalRecords
import com.giuliano.treinotracker.shared.WorkoutAnalytics.estimate1RM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutAnalyticsTest {

    private fun set(
        weightKg: Double,
        reps: Int,
        exerciseId: Long = 1,
        sessionId: Long = 1,
        completed: Boolean = true,
    ) = SetLog(
        sessionId = sessionId,
        exerciseId = exerciseId,
        exerciseName = "Exercício $exerciseId",
        setNumber = 1,
        weightKg = weightKg,
        reps = reps,
        isCompleted = completed,
        restSeconds = 90,
    )

    private fun assertKg(expected: Double, actual: Double) = assertEquals(expected, actual, 1e-9)

    @Test
    fun `1RM segue a formula de Epley`() {
        assertKg(133.33333333333334, estimate1RM(100.0, 10))
    }

    @Test
    fun `1RM com uma repeticao e a propria carga`() {
        assertKg(100.0, estimate1RM(100.0, 1))
    }

    @Test
    fun `1RM sem repeticoes ou sem carga e zero`() {
        assertKg(0.0, estimate1RM(100.0, 0))
        assertKg(0.0, estimate1RM(100.0, -1))
        assertKg(0.0, estimate1RM(0.0, 10))
        assertKg(0.0, estimate1RM(-5.0, 10))
    }

    @Test
    fun `volume ignora series nao concluidas`() {
        assertKg(500.0, calculateSetVolume(50.0, 10))
        assertKg(0.0, calculateSetVolume(50.0, -1))
        val sets = listOf(set(50.0, 10), set(60.0, 8), set(100.0, 10, completed = false))
        assertKg(980.0, calculateSessionVolume(sets))
        assertKg(0.0, calculateSessionVolume(emptyList()))
    }

    @Test
    fun `progressao sem referencia e primeira vez`() {
        assertEquals(ProgressionStatus.FIRST_TIME, compareSetProgression(50.0, 10, null, null))
        assertEquals(ProgressionStatus.FIRST_TIME, compareSetProgression(50.0, 10, 50.0, null))
    }

    @Test
    fun `progressao melhorou`() {
        val improved = ProgressionStatus.IMPROVED
        assertEquals(improved, compareSetProgression(52.5, 8, 50.0, 10))
        assertEquals(improved, compareSetProgression(50.0, 11, 50.0, 10))
        // Menos carga, mas 1RM estimado maior.
        assertEquals(improved, compareSetProgression(90.0, 12, 100.0, 3))
        // Sem carga externa, decidem as repetições.
        assertEquals(improved, compareSetProgression(0.0, 12, 0.0, 10))
    }

    @Test
    fun `progressao manteve`() {
        assertEquals(ProgressionStatus.MAINTAINED, compareSetProgression(50.0, 10, 50.0, 10))
    }

    @Test
    fun `progressao regrediu`() {
        val regressed = ProgressionStatus.REGRESSED
        assertEquals(regressed, compareSetProgression(50.0, 9, 50.0, 10))
        assertEquals(regressed, compareSetProgression(45.0, 10, 50.0, 10))
        assertEquals(regressed, compareSetProgression(0.0, 8, 0.0, 10))
        // Carga maior com queda brusca de repetições e sem ganho de 1RM ou volume.
        assertEquals(regressed, compareSetProgression(55.0, 2, 50.0, 10))
    }

    @Test
    fun `comparativo calcula volumes, delta, progressao e recordes`() {
        val previous = listOf(set(50.0, 10), set(50.0, 10))
        val current = listOf(set(55.0, 10, sessionId = 2), set(55.0, 10, sessionId = 2))

        val comparison = compareSessions(current, previous)

        assertKg(1100.0, comparison.currentVolumeKg)
        assertKg(1000.0, comparison.previousVolumeKg)
        assertEquals(10.0, comparison.volumeDeltaPercent ?: Double.NaN, 1e-9)
        assertEquals(ProgressionStatus.IMPROVED, comparison.exercises.single().status)
        assertEquals(
            setOf(PersonalRecordType.MAX_WEIGHT, PersonalRecordType.ESTIMATED_1RM),
            comparison.personalRecords.map { it.type }.toSet(),
        )
    }

    @Test
    fun `comparativo da primeira sessao nao tem delta nem recordes`() {
        val comparison = compareSessions(listOf(set(50.0, 10)), emptyList())

        assertKg(500.0, comparison.currentVolumeKg)
        assertKg(0.0, comparison.previousVolumeKg)
        assertNull(comparison.volumeDeltaPercent)
        assertEquals(ProgressionStatus.FIRST_TIME, comparison.exercises.single().status)
        assertTrue(comparison.personalRecords.isEmpty())
    }

    @Test
    fun `detecta recorde de carga e de 1RM separadamente por exercicio`() {
        val history = listOf(set(100.0, 5, exerciseId = 1), set(40.0, 10, exerciseId = 2))
        val current = listOf(
            set(105.0, 1, exerciseId = 1, sessionId = 2),
            set(40.0, 12, exerciseId = 2, sessionId = 2),
        )

        val records = detectPersonalRecords(current, history).associateBy { it.exerciseId }

        assertEquals(2, records.size)
        assertEquals(PersonalRecordType.MAX_WEIGHT, records.getValue(1).type)
        assertKg(105.0, records.getValue(1).value)
        assertKg(100.0, records.getValue(1).previousValue)
        assertEquals(PersonalRecordType.ESTIMATED_1RM, records.getValue(2).type)
        assertKg(56.0, records.getValue(2).value)
    }

    @Test
    fun `igualar a marca ou nao concluir a serie nao e recorde`() {
        val history = listOf(set(100.0, 5))
        val current = listOf(
            set(100.0, 5, sessionId = 2),
            set(150.0, 5, sessionId = 2, completed = false),
        )

        assertTrue(detectPersonalRecords(current, history).isEmpty())
    }

    @Test
    fun `ajuste de carga decimal nao acumula erro de ponto flutuante`() {
        assertEquals(15.0, WorkoutAnalytics.adjustWeight(12.5, 2.5), 0.0)
        assertEquals(10.0, WorkoutAnalytics.adjustWeight(12.5, -2.5), 0.0)
        assertEquals(13.5, WorkoutAnalytics.adjustWeight(12.5, 1.0), 0.0)
        assertEquals(11.5, WorkoutAnalytics.adjustWeight(12.5, -1.0), 0.0)
        assertEquals(12.5, WorkoutAnalytics.adjustWeight(12.5000000001, 0.0), 0.0)
        // Somados diretamente, dez passos de 0,1 kg dariam 13.499999999999996.
        val stepped = (1..10).fold(12.5) { weight, _ -> WorkoutAnalytics.adjustWeight(weight, 0.1) }
        assertEquals(13.5, stepped, 0.0)
    }
}

package com.giuliano.treinotracker.shared.wear

import com.giuliano.treinotracker.shared.SharedConstants
import kotlinx.serialization.Serializable

/**
 * Retrato do treino publicado pelo celular. Sem sessão em andamento, só a sugestão do dia é
 * relevante. [currentSetId] nulo com sessão ativa indica que não há série pendente.
 */
@Serializable
data class WearActiveSessionState(
    val hasActiveSession: Boolean,
    val sessionId: Long? = null,
    val workoutDayName: String = "",
    val todaySuggestedDayName: String = "",
    val currentExerciseId: Long? = null,
    val currentExerciseName: String = "",
    val currentSetId: Long? = null,
    val currentSetNumber: Int = 0,
    val totalSetsForExercise: Int = 0,
    val weightKg: Double = 0.0,
    val weightIncrementKg: Double = 2.5,
    val reps: Int = 0,
    val previousWeightKg: Double? = null,
    val previousReps: Int? = null,
    val completedSetsCount: Int = 0,
    val totalSetsCount: Int = 0,
    val updatedAtEpochMs: Long,
    val protocolVersion: Int = SharedConstants.PROTOCOL_VERSION,
)

/**
 * Descanso publicado pelo celular. [endTimeEpochMs] é um instante absoluto, então celular e relógio
 * contam sem acumular atraso. Parado, um [endTimeEpochMs] diferente de zero indica que o descanso
 * terminou sozinho; zero indica que foi pulado ou cancelado.
 */
@Serializable
data class WearTimerState(
    val isRunning: Boolean,
    val endTimeEpochMs: Long,
    val totalSeconds: Int = 0,
    val exerciseName: String = "",
    val updatedAtEpochMs: Long,
    val protocolVersion: Int = SharedConstants.PROTOCOL_VERSION,
) {
    /** Arredonda para cima, como o cronômetro do celular, e nunca é negativo. */
    fun remainingSeconds(nowEpochMs: Long): Int {
        if (!isRunning) return 0
        val remainingMs = (endTimeEpochMs - nowEpochMs).coerceAtLeast(0)
        return ((remainingMs + 999) / 1_000).toInt()
    }
}

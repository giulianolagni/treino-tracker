package com.giuliano.treinotracker.shared

import kotlinx.serialization.Serializable

/** Dia da rotina. [dayOfWeek] vai de 1 (segunda-feira) a 7 (domingo). */
@Serializable
data class WorkoutDay(
    val id: Long = 0,
    val dayOfWeek: Int,
    val name: String,
    val description: String = "",
    val orderIndex: Int = 0,
    val isActive: Boolean = true,
) {
    init {
        require(dayOfWeek in 1..7) { "dayOfWeek deve estar entre 1 e 7: $dayOfWeek" }
    }
}

@Serializable
data class Exercise(
    val id: Long = 0,
    val workoutDayId: Long,
    val name: String,
    val muscleGroup: String,
    val targetSets: Int,
    val minReps: Int,
    val maxReps: Int,
    val defaultRestSeconds: Int,
    val weightIncrementKg: Double = 2.5,
    val orderIndex: Int = 0,
    val isArchived: Boolean = false,
)

/** Execução de um dia de treino. Enquanto [finishedAtEpochMs] é nulo, o treino está em andamento. */
@Serializable
data class WorkoutSession(
    val id: Long = 0,
    val workoutDayId: Long,
    val workoutDayName: String,
    val startedAtEpochMs: Long,
    val finishedAtEpochMs: Long? = null,
    val notes: String = "",
)

@Serializable
data class SetLog(
    val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val setNumber: Int,
    val weightKg: Double,
    val reps: Int,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val restSeconds: Int,
)

@Serializable
enum class ProgressionStatus {
    IMPROVED,
    MAINTAINED,
    REGRESSED,
    FIRST_TIME,
}

@Serializable
enum class PersonalRecordType {
    MAX_WEIGHT,
    ESTIMATED_1RM,
}

/**
 * Recorde batido em um exercício. [value] e [previousValue] são em kg, na métrica indicada por
 * [type]; [weightKg] e [reps] descrevem a série que gerou o recorde.
 */
@Serializable
data class PersonalRecord(
    val exerciseId: Long,
    val exerciseName: String,
    val type: PersonalRecordType,
    val value: Double,
    val previousValue: Double,
    val weightKg: Double,
    val reps: Int,
)

/** Desempenho de um exercício em uma sessão, comparado com a sessão de referência. */
@Serializable
data class ExerciseProgressSummary(
    val exerciseId: Long,
    val exerciseName: String,
    val currentVolumeKg: Double,
    val previousVolumeKg: Double,
    val bestWeightKg: Double,
    val bestEstimated1RmKg: Double,
    val status: ProgressionStatus,
)

/** [volumeDeltaPercent] é nulo quando não há volume anterior para servir de base. */
@Serializable
data class SessionComparison(
    val currentVolumeKg: Double,
    val previousVolumeKg: Double,
    val volumeDeltaPercent: Double?,
    val exercises: List<ExerciseProgressSummary>,
    val personalRecords: List<PersonalRecord>,
)

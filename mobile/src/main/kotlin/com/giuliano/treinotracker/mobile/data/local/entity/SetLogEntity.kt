package com.giuliano.treinotracker.mobile.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.giuliano.treinotracker.shared.SetLog

/**
 * Série registrada. Some junto com a sessão, mas impede a exclusão do exercício (RESTRICT) para
 * preservar o histórico.
 */
@Entity(
    tableName = "set_logs",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["sessionId", "exerciseId", "setNumber"], unique = true),
        Index("exerciseId"),
    ],
)
data class SetLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val sessionId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val setNumber: Int,
    val weightKg: Double,
    val reps: Int,
    val isCompleted: Boolean,
    val completedAtEpochMs: Long?,
    val restSeconds: Int,
)

fun SetLogEntity.toModel() = SetLog(
    id = id,
    sessionId = sessionId,
    exerciseId = exerciseId,
    exerciseName = exerciseName,
    setNumber = setNumber,
    weightKg = weightKg,
    reps = reps,
    isCompleted = isCompleted,
    completedAtEpochMs = completedAtEpochMs,
    restSeconds = restSeconds,
)

fun SetLog.toEntity() = SetLogEntity(
    id = id,
    sessionId = sessionId,
    exerciseId = exerciseId,
    exerciseName = exerciseName,
    setNumber = setNumber,
    weightKg = weightKg,
    reps = reps,
    isCompleted = isCompleted,
    completedAtEpochMs = completedAtEpochMs,
    restSeconds = restSeconds,
)

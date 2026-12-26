package com.giuliano.treinotracker.mobile.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.giuliano.treinotracker.shared.Exercise

@Entity(
    tableName = "exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutDayId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("workoutDayId")],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val workoutDayId: Long,
    val name: String,
    val muscleGroup: String,
    val targetSets: Int,
    val minReps: Int,
    val maxReps: Int,
    val defaultRestSeconds: Int,
    val weightIncrementKg: Double,
    val orderIndex: Int,
    val isArchived: Boolean,
)

fun ExerciseEntity.toModel() = Exercise(
    id = id,
    workoutDayId = workoutDayId,
    name = name,
    muscleGroup = muscleGroup,
    targetSets = targetSets,
    minReps = minReps,
    maxReps = maxReps,
    defaultRestSeconds = defaultRestSeconds,
    weightIncrementKg = weightIncrementKg,
    orderIndex = orderIndex,
    isArchived = isArchived,
)

fun Exercise.toEntity() = ExerciseEntity(
    id = id,
    workoutDayId = workoutDayId,
    name = name,
    muscleGroup = muscleGroup,
    targetSets = targetSets,
    minReps = minReps,
    maxReps = maxReps,
    defaultRestSeconds = defaultRestSeconds,
    weightIncrementKg = weightIncrementKg,
    orderIndex = orderIndex,
    isArchived = isArchived,
)

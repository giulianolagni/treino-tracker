package com.giuliano.treinotracker.mobile.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.giuliano.treinotracker.shared.WorkoutSession

/** A exclusão de um dia com histórico é barrada pelo banco (RESTRICT). */
@Entity(
    tableName = "workout_sessions",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutDayId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("workoutDayId"), Index("finishedAtEpochMs")],
)
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val workoutDayId: Long,
    val workoutDayName: String,
    val startedAtEpochMs: Long,
    val finishedAtEpochMs: Long?,
    val notes: String,
)

fun WorkoutSessionEntity.toModel() = WorkoutSession(
    id = id,
    workoutDayId = workoutDayId,
    workoutDayName = workoutDayName,
    startedAtEpochMs = startedAtEpochMs,
    finishedAtEpochMs = finishedAtEpochMs,
    notes = notes,
)

fun WorkoutSession.toEntity() = WorkoutSessionEntity(
    id = id,
    workoutDayId = workoutDayId,
    workoutDayName = workoutDayName,
    startedAtEpochMs = startedAtEpochMs,
    finishedAtEpochMs = finishedAtEpochMs,
    notes = notes,
)

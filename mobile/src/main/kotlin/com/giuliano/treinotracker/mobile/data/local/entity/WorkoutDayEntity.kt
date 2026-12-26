package com.giuliano.treinotracker.mobile.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.giuliano.treinotracker.shared.WorkoutDay

@Entity(tableName = "workout_days", indices = [Index("dayOfWeek")])
data class WorkoutDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val dayOfWeek: Int,
    val name: String,
    val description: String,
    val orderIndex: Int,
    val isActive: Boolean,
)

fun WorkoutDayEntity.toModel() = WorkoutDay(
    id = id,
    dayOfWeek = dayOfWeek,
    name = name,
    description = description,
    orderIndex = orderIndex,
    isActive = isActive,
)

fun WorkoutDay.toEntity() = WorkoutDayEntity(
    id = id,
    dayOfWeek = dayOfWeek,
    name = name,
    description = description,
    orderIndex = orderIndex,
    isActive = isActive,
)

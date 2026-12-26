package com.giuliano.treinotracker.mobile.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.giuliano.treinotracker.mobile.data.local.entity.WorkoutSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutSessionDao {

    @Insert
    suspend fun insert(session: WorkoutSessionEntity): Long

    @Insert
    suspend fun insertAll(sessions: List<WorkoutSessionEntity>)

    @Update
    suspend fun update(session: WorkoutSessionEntity): Int

    @Query(
        "SELECT * FROM workout_sessions WHERE finishedAtEpochMs IS NULL " +
            "ORDER BY startedAtEpochMs DESC, id DESC LIMIT 1",
    )
    fun observeActiveSession(): Flow<WorkoutSessionEntity?>

    @Query(
        "SELECT * FROM workout_sessions WHERE finishedAtEpochMs IS NULL " +
            "ORDER BY startedAtEpochMs DESC, id DESC LIMIT 1",
    )
    suspend fun getActiveSession(): WorkoutSessionEntity?

    @Query(
        "SELECT * FROM workout_sessions WHERE finishedAtEpochMs IS NOT NULL " +
            "ORDER BY startedAtEpochMs DESC, id DESC",
    )
    fun observeCompletedSessions(): Flow<List<WorkoutSessionEntity>>

    @Query(
        "SELECT * FROM workout_sessions WHERE workoutDayId = :workoutDayId " +
            "AND finishedAtEpochMs IS NOT NULL ORDER BY startedAtEpochMs DESC, id DESC LIMIT 1",
    )
    suspend fun getLastCompletedSessionForDay(workoutDayId: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    suspend fun getById(id: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions ORDER BY startedAtEpochMs, id")
    suspend fun getAll(): List<WorkoutSessionEntity>

    @Query("DELETE FROM workout_sessions WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM workout_sessions")
    suspend fun deleteAll()
}

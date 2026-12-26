package com.giuliano.treinotracker.mobile.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.giuliano.treinotracker.mobile.data.local.entity.ExerciseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {

    @Query(
        "SELECT * FROM exercises WHERE workoutDayId = :workoutDayId " +
            "AND (:includeArchived OR isArchived = 0) ORDER BY orderIndex, id",
    )
    fun observeByWorkoutDay(
        workoutDayId: Long,
        includeArchived: Boolean = false,
    ): Flow<List<ExerciseEntity>>

    @Query(
        "SELECT * FROM exercises WHERE workoutDayId = :workoutDayId " +
            "AND (:includeArchived OR isArchived = 0) ORDER BY orderIndex, id",
    )
    suspend fun getByWorkoutDay(
        workoutDayId: Long,
        includeArchived: Boolean = false,
    ): List<ExerciseEntity>

    @Query("SELECT * FROM exercises ORDER BY workoutDayId, orderIndex, id")
    suspend fun getAll(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises ORDER BY workoutDayId, orderIndex, id")
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getById(id: Long): ExerciseEntity?

    @Insert
    suspend fun insert(exercise: ExerciseEntity): Long

    @Insert
    suspend fun insertAll(exercises: List<ExerciseEntity>)

    @Update
    suspend fun update(exercise: ExerciseEntity): Int

    @Query("DELETE FROM exercises WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM exercises")
    suspend fun deleteAll()

    @Query("UPDATE exercises SET isArchived = 1 WHERE id = :id")
    suspend fun archive(id: Long)

    @Query("UPDATE exercises SET isArchived = 0 WHERE id = :id")
    suspend fun unarchive(id: Long)

    @Query("UPDATE exercises SET orderIndex = :orderIndex WHERE id = :id")
    suspend fun updateOrderIndex(id: Long, orderIndex: Int)

    /** Grava a nova ordem: a posição de cada id na lista passa a ser o seu `orderIndex`. */
    @Transaction
    suspend fun reorder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id -> updateOrderIndex(id, index) }
    }
}

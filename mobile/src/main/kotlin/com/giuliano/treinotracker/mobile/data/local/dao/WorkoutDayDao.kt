package com.giuliano.treinotracker.mobile.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.giuliano.treinotracker.mobile.data.local.entity.WorkoutDayEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDayDao {

    @Query("SELECT * FROM workout_days ORDER BY orderIndex, dayOfWeek, id")
    fun observeAll(): Flow<List<WorkoutDayEntity>>

    @Query("SELECT * FROM workout_days ORDER BY orderIndex, dayOfWeek, id")
    suspend fun getAll(): List<WorkoutDayEntity>

    @Query("SELECT * FROM workout_days WHERE id = :id")
    suspend fun getById(id: Long): WorkoutDayEntity?

    @Query(
        "SELECT * FROM workout_days WHERE dayOfWeek = :dayOfWeek AND isActive = 1 " +
            "ORDER BY orderIndex, id LIMIT 1",
    )
    suspend fun getByDayOfWeek(dayOfWeek: Int): WorkoutDayEntity?

    @Query("SELECT COUNT(*) FROM workout_days")
    suspend fun count(): Int

    @Insert
    suspend fun insert(day: WorkoutDayEntity): Long

    @Insert
    suspend fun insertAll(days: List<WorkoutDayEntity>)

    @Update
    suspend fun update(day: WorkoutDayEntity): Int

    @Query("DELETE FROM workout_days WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM workout_days")
    suspend fun deleteAll()

    @Query("UPDATE workout_days SET orderIndex = :orderIndex WHERE id = :id")
    suspend fun updateOrderIndex(id: Long, orderIndex: Int)

    /** Grava a nova ordem: a posição de cada id na lista passa a ser o seu `orderIndex`. */
    @Transaction
    suspend fun reorder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id -> updateOrderIndex(id, index) }
    }
}

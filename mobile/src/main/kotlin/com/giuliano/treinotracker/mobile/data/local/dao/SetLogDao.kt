package com.giuliano.treinotracker.mobile.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.giuliano.treinotracker.mobile.data.local.entity.SetLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SetLogDao {

    @Insert
    suspend fun insert(set: SetLogEntity): Long

    @Insert
    suspend fun insertAll(sets: List<SetLogEntity>)

    @Update
    suspend fun update(set: SetLogEntity): Int

    @Delete
    suspend fun delete(set: SetLogEntity): Int

    @Query("DELETE FROM set_logs WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM set_logs")
    suspend fun deleteAll()

    @Query(
        "SELECT set_logs.* FROM set_logs " +
            "INNER JOIN exercises ON exercises.id = set_logs.exerciseId " +
            "WHERE set_logs.sessionId = :sessionId " +
            "ORDER BY exercises.orderIndex, exercises.id, set_logs.setNumber",
    )
    fun observeSetsForSession(sessionId: Long): Flow<List<SetLogEntity>>

    @Query(
        "SELECT set_logs.* FROM set_logs " +
            "INNER JOIN exercises ON exercises.id = set_logs.exerciseId " +
            "WHERE set_logs.sessionId = :sessionId " +
            "ORDER BY exercises.orderIndex, exercises.id, set_logs.setNumber",
    )
    suspend fun getSetsForSession(sessionId: Long): List<SetLogEntity>

    @Query("SELECT * FROM set_logs WHERE id = :id")
    suspend fun getById(id: Long): SetLogEntity?

    @Query(
        "SELECT * FROM set_logs WHERE sessionId = :sessionId " +
            "AND exerciseId = :exerciseId AND setNumber = :setNumber",
    )
    suspend fun getBySlot(sessionId: Long, exerciseId: Long, setNumber: Int): SetLogEntity?

    /**
     * Séries concluídas do exercício na sessão finalizada mais recente em que ele foi executado,
     * ignorando [excludeSessionId].
     */
    @Query(
        """
        SELECT * FROM set_logs
        WHERE exerciseId = :exerciseId AND isCompleted = 1 AND sessionId = (
            SELECT workout_sessions.id FROM workout_sessions
            INNER JOIN set_logs AS done ON done.sessionId = workout_sessions.id
            WHERE done.exerciseId = :exerciseId AND done.isCompleted = 1
                AND workout_sessions.finishedAtEpochMs IS NOT NULL
                AND workout_sessions.id != :excludeSessionId
            ORDER BY workout_sessions.startedAtEpochMs DESC, workout_sessions.id DESC
            LIMIT 1
        )
        ORDER BY setNumber
        """,
    )
    suspend fun getLastCompletedSetsForExercise(
        exerciseId: Long,
        excludeSessionId: Long,
    ): List<SetLogEntity>

    /**
     * Todas as séries concluídas do exercício, da mais antiga para a mais recente, incluindo as do
     * treino em andamento.
     */
    @Query(
        "SELECT set_logs.* FROM set_logs " +
            "INNER JOIN workout_sessions ON workout_sessions.id = set_logs.sessionId " +
            "WHERE set_logs.exerciseId = :exerciseId AND set_logs.isCompleted = 1 " +
            "ORDER BY workout_sessions.startedAtEpochMs, workout_sessions.id, set_logs.setNumber",
    )
    suspend fun getAllCompletedSetsForExercise(exerciseId: Long): List<SetLogEntity>

    /** Séries concluídas de todos os treinos finalizados, na ordem em que aparecem na ficha. */
    @Query(
        "SELECT set_logs.* FROM set_logs " +
            "INNER JOIN workout_sessions ON workout_sessions.id = set_logs.sessionId " +
            "INNER JOIN exercises ON exercises.id = set_logs.exerciseId " +
            "WHERE set_logs.isCompleted = 1 AND workout_sessions.finishedAtEpochMs IS NOT NULL " +
            "ORDER BY set_logs.sessionId, exercises.orderIndex, exercises.id, set_logs.setNumber",
    )
    fun observeFinishedSets(): Flow<List<SetLogEntity>>

    @Query("SELECT * FROM set_logs ORDER BY sessionId, exerciseId, setNumber")
    suspend fun getAll(): List<SetLogEntity>
}

package com.giuliano.treinotracker.mobile.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.giuliano.treinotracker.mobile.data.local.dao.ExerciseDao
import com.giuliano.treinotracker.mobile.data.local.dao.SetLogDao
import com.giuliano.treinotracker.mobile.data.local.dao.WorkoutDayDao
import com.giuliano.treinotracker.mobile.data.local.dao.WorkoutSessionDao
import com.giuliano.treinotracker.mobile.data.local.entity.ExerciseEntity
import com.giuliano.treinotracker.mobile.data.local.entity.SetLogEntity
import com.giuliano.treinotracker.mobile.data.local.entity.WorkoutDayEntity
import com.giuliano.treinotracker.mobile.data.local.entity.WorkoutSessionEntity

@Database(
    entities = [
        WorkoutDayEntity::class,
        ExerciseEntity::class,
        WorkoutSessionEntity::class,
        SetLogEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class TreinoDatabase : RoomDatabase() {

    abstract fun workoutDayDao(): WorkoutDayDao

    abstract fun exerciseDao(): ExerciseDao

    abstract fun workoutSessionDao(): WorkoutSessionDao

    abstract fun setLogDao(): SetLogDao

    companion object {
        private const val NAME = "treino-tracker.db"

        /** Cada chamada abre uma nova instância; o app mantém uma só, em `TreinoApplication`. */
        fun build(context: Context): TreinoDatabase =
            Room.databaseBuilder(context.applicationContext, TreinoDatabase::class.java, NAME)
                .build()
    }
}

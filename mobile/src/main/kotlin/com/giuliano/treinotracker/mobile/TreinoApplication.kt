package com.giuliano.treinotracker.mobile

import android.app.Application
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.mobile.data.local.TreinoDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TreinoApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val repository: WorkoutRepository by lazy { WorkoutRepository(TreinoDatabase.build(this)) }

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch { repository.seedIfEmpty() }
    }
}

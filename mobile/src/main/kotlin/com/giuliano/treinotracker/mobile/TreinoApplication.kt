package com.giuliano.treinotracker.mobile

import android.app.Application
import com.giuliano.treinotracker.mobile.backup.ContentResolverBackupDocuments
import com.giuliano.treinotracker.mobile.backup.PreferencesBackupSettings
import com.giuliano.treinotracker.mobile.backup.UrlConnectionBackupClient
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.mobile.data.local.TreinoDatabase
import com.giuliano.treinotracker.mobile.timer.RestTimerController
import com.giuliano.treinotracker.mobile.timer.RestTimerService
import com.giuliano.treinotracker.mobile.ui.backup.BackupViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TreinoApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val repository: WorkoutRepository by lazy { WorkoutRepository(TreinoDatabase.build(this)) }

    val restTimer: RestTimerController by lazy {
        RestTimerController(onStarted = { RestTimerService.start(this) })
    }

    fun createBackupViewModel() = BackupViewModel(
        repository = repository,
        settings = PreferencesBackupSettings(this),
        documents = ContentResolverBackupDocuments(contentResolver),
        http = UrlConnectionBackupClient(),
        timer = restTimer,
    )

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch { repository.seedIfEmpty() }
    }
}

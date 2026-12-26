package com.giuliano.treinotracker.mobile

import android.app.Application
import android.util.Log
import com.giuliano.treinotracker.mobile.backup.ContentResolverBackupDocuments
import com.giuliano.treinotracker.mobile.backup.PreferencesBackupSettings
import com.giuliano.treinotracker.mobile.backup.UrlConnectionBackupClient
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.mobile.data.local.TreinoDatabase
import com.giuliano.treinotracker.mobile.timer.RestTimerController
import com.giuliano.treinotracker.mobile.timer.RestTimerService
import com.giuliano.treinotracker.mobile.timer.RestTimerState
import com.giuliano.treinotracker.mobile.ui.backup.BackupViewModel
import com.giuliano.treinotracker.mobile.wear.DataClientPublisher
import com.giuliano.treinotracker.mobile.wear.MobileWearSyncManager
import com.giuliano.treinotracker.mobile.wear.WearCommandHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class TreinoApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val repository: WorkoutRepository by lazy { WorkoutRepository(TreinoDatabase.build(this)) }

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var fallbackTicker: Job? = null

    val restTimer: RestTimerController by lazy { RestTimerController(onStarted = ::runRestTimer) }

    val wearSync: MobileWearSyncManager by lazy {
        MobileWearSyncManager(repository, restTimer, DataClientPublisher(this), mainScope)
    }

    val wearCommandHandler: WearCommandHandler by lazy { WearCommandHandler(repository, restTimer) }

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
        wearSync.start()
    }

    /**
     * A partir do Android 12, o serviço pode ser recusado quando o descanso começa por um comando do
     * relógio com o app em segundo plano. Nesse caso o próprio processo atualiza o cronômetro.
     */
    private fun runRestTimer() {
        try {
            RestTimerService.start(this)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Serviço do cronômetro indisponível em segundo plano", e)
            fallbackTicker?.cancel()
            fallbackTicker = mainScope.launch {
                do {
                    delay(FALLBACK_TICK_MS)
                    restTimer.tick()
                } while (restTimer.state.value is RestTimerState.Running)
            }
        }
    }

    private companion object {
        const val TAG = "TreinoApplication"
        const val FALLBACK_TICK_MS = 200L
    }
}

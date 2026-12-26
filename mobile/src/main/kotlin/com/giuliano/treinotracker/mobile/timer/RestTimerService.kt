package com.giuliano.treinotracker.mobile.timer

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.giuliano.treinotracker.mobile.MainActivity
import com.giuliano.treinotracker.mobile.R
import com.giuliano.treinotracker.mobile.TreinoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Mantém o descanso correndo com o app em segundo plano ou a tela apagada. O estado vive no
 * [RestTimerController]; o serviço o atualiza, mostra a notificação e avisa quando zera.
 */
class RestTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller by lazy { (application as TreinoApplication).restTimer }
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TreinoTracker:descanso")
            .apply { setReferenceCounted(false) }
    }

    private var observer: Job? = null
    private var ticker: Job? = null
    private var shutdown: Job? = null
    private var shownEndTime: Long? = null
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        // Todo startForegroundService exige um startForeground, mesmo que o descanso já tenha saído.
        startInForeground(countdownNotification(controller.state.value))
        when (intent?.action) {
            ACTION_ADD -> controller.addSeconds(STEP_SECONDS)
            ACTION_SKIP -> controller.skip()
        }
        shownEndTime = null
        render(controller.state.value)
        if (observer == null) {
            observer = scope.launch { controller.state.collect(::render) }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun render(state: RestTimerState) {
        when (state) {
            is RestTimerState.Running -> onRunning(state)
            is RestTimerState.Finished -> onFinished(state)
            RestTimerState.Idle -> stop()
        }
    }

    private fun onRunning(state: RestTimerState.Running) {
        shutdown?.cancel()
        shutdown = null
        if (state.endTimeEpochMs != shownEndTime) {
            shownEndTime = state.endTimeEpochMs
            notificationManager.cancel(FINISHED_ID)
            // O cronômetro da própria notificação faz a contagem; só republica se o término mudar.
            notifyIfAllowed(COUNTDOWN_ID, countdownNotification(state))
            val remainingMs = state.endTimeEpochMs - System.currentTimeMillis()
            wakeLock.acquire(remainingMs.coerceAtLeast(0) + WAKE_LOCK_MARGIN_MS)
        }
        if (ticker?.isActive != true) {
            ticker = scope.launch {
                while (true) {
                    delay(TICK_MS)
                    controller.tick()
                }
            }
        }
    }

    /** Só é alcançado uma vez por descanso, pois o StateFlow não repete o mesmo estado. */
    private fun onFinished(state: RestTimerState.Finished) {
        if (shutdown != null) return
        ticker?.cancel()
        vibrate()
        notifyIfAllowed(FINISHED_ID, finishedNotification(state))
        // Espera a vibração terminar antes de encerrar o serviço.
        shutdown = scope.launch {
            delay(VIBRATION.sum())
            stop()
        }
    }

    private fun stop() {
        ticker?.cancel()
        releaseWakeLock()
        shownEndTime = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId)
    }

    private fun releaseWakeLock() {
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun startInForeground(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, COUNTDOWN_ID, notification, type)
    }

    private fun createChannels() {
        val countdown = NotificationChannel(
            COUNTDOWN_CHANNEL,
            getString(R.string.timer_channel_countdown),
            NotificationManager.IMPORTANCE_LOW,
        )
        val finished = NotificationChannel(
            FINISHED_CHANNEL,
            getString(R.string.timer_channel_finished),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            // A vibração é feita pelo serviço, que funciona mesmo sem permissão de notificação.
            enableVibration(false)
        }
        notificationManager.createNotificationChannels(listOf(countdown, finished))
    }

    private fun countdownNotification(state: RestTimerState): Notification {
        val running = state as? RestTimerState.Running
        val builder = NotificationCompat.Builder(this, COUNTDOWN_CHANNEL)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(getString(R.string.timer_notification_title))
            .setContentText(running?.exerciseName)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (running != null) {
            builder
                .setWhen(running.endTimeEpochMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .addAction(0, getString(R.string.timer_add_15), serviceIntent(ACTION_ADD))
                .addAction(0, getString(R.string.timer_skip), serviceIntent(ACTION_SKIP))
        }
        return builder.build()
    }

    private fun finishedNotification(state: RestTimerState.Finished): Notification =
        NotificationCompat.Builder(this, FINISHED_CHANNEL)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(getString(R.string.timer_finished_title))
            .setContentText(getString(R.string.timer_finished_text, state.exerciseName))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

    @SuppressLint("MissingPermission")
    private fun notifyIfAllowed(id: Int, notification: Notification) {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (allowed) notificationManager.notify(id, notification)
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun serviceIntent(action: String): PendingIntent = PendingIntent.getService(
        this,
        0,
        Intent(this, RestTimerService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @Suppress("DEPRECATION")
    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            getSystemService(Vibrator::class.java)
        }
        val effect = VibrationEffect.createWaveform(VIBRATION, -1)
        // Uso de alarme: vibra também com o app em segundo plano.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(
                effect,
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
            )
        } else {
            vibrator.vibrate(
                effect,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
        }
    }

    companion object {
        const val STEP_SECONDS = 15

        private const val ACTION_ADD = "com.giuliano.treinotracker.action.TIMER_ADD"
        private const val ACTION_SKIP = "com.giuliano.treinotracker.action.TIMER_SKIP"
        private const val COUNTDOWN_CHANNEL = "descanso_contagem"
        private const val FINISHED_CHANNEL = "descanso_concluido"
        private const val COUNTDOWN_ID = 1
        private const val FINISHED_ID = 2
        private const val TICK_MS = 200L
        private const val WAKE_LOCK_MARGIN_MS = 10_000L
        private val VIBRATION = longArrayOf(0, 500, 200, 500, 200, 800)

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, RestTimerService::class.java),
            )
        }
    }
}

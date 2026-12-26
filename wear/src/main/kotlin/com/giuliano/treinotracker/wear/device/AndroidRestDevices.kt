package com.giuliano.treinotracker.wear.device

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class VibratorRestAlert(private val context: Context) : RestAlert {

    @Suppress("DEPRECATION")
    override fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }
        val effect = VibrationEffect.createWaveform(TIMINGS, AMPLITUDES, -1)
        // Uso de alarme: vibra também com a tela apagada ou o app fora da frente.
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

    private companion object {
        /** Três pulsos fortes, o último mais longo. */
        val TIMINGS = longArrayOf(0, 400, 150, 400, 150, 800)
        val AMPLITUDES = intArrayOf(0, 255, 0, 255, 0, 255)
    }
}

class PartialWakeGuard(context: Context) : WakeGuard {

    private val wakeLock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TreinoTracker:descanso")
        .apply { setReferenceCounted(false) }

    override fun acquire(timeoutMs: Long) = wakeLock.acquire(timeoutMs)

    override fun release() {
        if (wakeLock.isHeld) wakeLock.release()
    }
}

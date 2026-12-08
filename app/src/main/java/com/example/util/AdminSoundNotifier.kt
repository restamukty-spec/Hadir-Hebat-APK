package com.example.util

import android.content.Context
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays short system notification chimes for Admin biometric attendance and face enrollment actions.
 * Gracefully ignores missing audio hardware, muted states, or headless test environments.
 */
object AdminSoundNotifier {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var activeRingtone: Ringtone? = null

    fun playAttendanceSuccessSound(context: Context) {
        playNotificationChime(context, fallbackTone = ToneGenerator.TONE_PROP_ACK, durationMs = 180)
    }

    fun playFaceEnrollSuccessSound(context: Context) {
        playNotificationChime(context, fallbackTone = ToneGenerator.TONE_PROP_BEEP2, durationMs = 220)
    }

    private fun playNotificationChime(context: Context, fallbackTone: Int, durationMs: Int) {
        val appContext = context.applicationContext ?: return
        val playedRingtone = runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: return@runCatching false
            val ringtone = RingtoneManager.getRingtone(appContext, uri) ?: return@runCatching false
            runCatching { activeRingtone?.stop() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.isLooping = false
            }
            activeRingtone = ringtone
            ringtone.play()
            true
        }.getOrDefault(false)

        if (!playedRingtone) {
            scope.launch {
                runCatching {
                    val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
                    tg.startTone(fallbackTone, durationMs)
                    delay(durationMs + 80L)
                    tg.release()
                }
            }
        }
    }
}

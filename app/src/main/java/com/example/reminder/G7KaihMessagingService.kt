package com.example.reminder

import com.example.util.TimeAndPrayerUtils
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class G7KaihMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        serviceScope.launch {
            G7KaihPushManager.refreshTokenIfRegistered(applicationContext, token)
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val staffEnabled = G7KaihReminderPrefs.isManagedNotificationsEnabled(applicationContext)
        if (!staffEnabled) return
        G7KaihReminderScheduler.ensureNotificationChannels(applicationContext)

        val isStudentDevice = G7KaihReminderPrefs.isStudentSessionActive(applicationContext)
        val data = remoteMessage.data
        val habitKey = (data["habitKey"] ?: data["habit_key"] ?: "").trim()
        val dateKey = (data["dateKey"] ?: "").ifBlank { TimeAndPrayerUtils.todayDateKeyWib() }
        val completedToday = G7KaihReminderPrefs.getCompletedToday(applicationContext, dateKey)

        if (isStudentDevice && !G7KaihPushManager.shouldShowHabitReminder(completedToday, habitKey, staffEnabled)) {
            return
        }

        val title = (data["title"] ?: remoteMessage.notification?.title)
            ?.takeIf { it.isNotBlank() }
            ?: "Pengingat Jadwal G7KAIH"
        val rawBody = (data["body"] ?: remoteMessage.notification?.body)
            ?.takeIf { it.isNotBlank() }
            ?: "Waktunya mencatat kegiatan G7KAIH hari ini sesuai jadwal yang ditentukan."

        val studentName = G7KaihReminderPrefs.getStudentName(applicationContext)
        val finalBody = if (isStudentDevice && studentName.isNotBlank() && !rawBody.startsWith(studentName, ignoreCase = true)) {
            "$studentName, $rawBody"
        } else {
            rawBody
        }

        val notifId = data["notifId"]?.toIntOrNull()
            ?: ((habitKey.ifBlank { title }.hashCode() and 0x0FFF) + 8000)

        val messageType = (data["type"] ?: "").trim()
        val triggerStudentAlarm = isStudentDevice && !messageType.equals("message", ignoreCase = true)

        if (triggerStudentAlarm) {
            G7KaihReminderScheduler.postStudentAlarmNotification(
                context = applicationContext,
                title = title,
                message = finalBody,
                habitKey = habitKey,
                notificationId = notifId
            )
        } else {
            // Staff accounts (Admin, Wali Kelas, Guru BK) and chat messages only receive notifications without alarm
            G7KaihReminderScheduler.postStaffNotification(
                context = applicationContext,
                title = title,
                message = finalBody,
                notificationId = notifId
            )
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}

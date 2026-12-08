package com.example.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.G7KaihLog
import com.example.data.model.SchoolConfig
import com.example.data.model.UserRole
import com.example.util.TimeAndPrayerUtils
import java.util.Calendar
import java.util.TimeZone

object G7KaihReminderPrefs {
    private const val PREF_NAME = "g7kaih_reminder_prefs"
    private const val KEY_ENABLED = "reminders_enabled"
    private const val KEY_DATE = "synced_date_key"
    private const val KEY_COMPLETED = "completed_habit_keys"
    private const val KEY_STUDENT_NAME = "student_name"
    private const val KEY_STAFF_NOTIF_SIG = "staff_notif_signature"
    private const val KEY_STUDENT_OVERDUE_SIG = "student_overdue_signature"
    private const val KEY_FCM_TOKEN = "fcm_registration_token"
    private const val KEY_FCM_TOPICS = "fcm_subscribed_topics"
    private const val KEY_SEEN_MSG_IDS = "seen_g7_message_ids"
    private const val KEY_MANAGED_NOTIF_ENABLED = "managed_g7_notifications_enabled"
    private const val KEY_ACTIVE_USER_ROLE = "active_user_role"
    private const val KEY_RELIGION = "student_religion"
    private const val KEY_SUBUH = "sched_subuh"
    private const val KEY_DZUHUR = "sched_dzuhur"
    private const val KEY_ASHAR = "sched_ashar"
    private const val KEY_MAGHRIB = "sched_maghrib"
    private const val KEY_ISYA = "sched_isya"
    private const val KEY_WAKE_START = "sched_wake_start"
    private const val KEY_WAKE_END = "sched_wake_end"
    private const val KEY_BF_START = "sched_bf_start"
    private const val KEY_BF_END = "sched_bf_end"
    private const val KEY_LUNCH_START = "sched_lunch_start"
    private const val KEY_LUNCH_END = "sched_lunch_end"
    private const val KEY_DINNER_START = "sched_dinner_start"
    private const val KEY_DINNER_END = "sched_dinner_end"
    private const val KEY_STUDY_START = "sched_study_start"
    private const val KEY_STUDY_END = "sched_study_end"
    private const val KEY_SLEEP_START = "sched_sleep_start"
    private const val KEY_SLEEP_END = "sched_sleep_end"

    fun setActiveUserRole(context: Context, roleName: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_USER_ROLE, roleName)
            .apply()
    }

    fun getActiveUserRole(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ACTIVE_USER_ROLE, "") ?: ""
    }

    fun isStudentSessionActive(context: Context): Boolean =
        getActiveUserRole(context).equals(UserRole.SISWA.name, ignoreCase = true)

    fun saveScheduleSnapshot(context: Context, schoolConfig: SchoolConfig?, religion: String) {
        val cfg = schoolConfig ?: SchoolConfig()
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RELIGION, religion.ifBlank { "Islam" })
            .putString(KEY_SUBUH, cfg.subuhTime)
            .putString(KEY_DZUHUR, cfg.dzuhurTime)
            .putString(KEY_ASHAR, cfg.asharTime)
            .putString(KEY_MAGHRIB, cfg.maghribTime)
            .putString(KEY_ISYA, cfg.isyaTime)
            .putString(KEY_WAKE_START, cfg.wakeUpStartTime)
            .putString(KEY_WAKE_END, cfg.wakeUpEndTime)
            .putString(KEY_BF_START, cfg.breakfastStartTime)
            .putString(KEY_BF_END, cfg.breakfastEndTime)
            .putString(KEY_LUNCH_START, cfg.lunchStartTime)
            .putString(KEY_LUNCH_END, cfg.lunchEndTime)
            .putString(KEY_DINNER_START, cfg.dinnerStartTime)
            .putString(KEY_DINNER_END, cfg.dinnerEndTime)
            .putString(KEY_STUDY_START, cfg.studyStartTime)
            .putString(KEY_STUDY_END, cfg.studyEndTime)
            .putString(KEY_SLEEP_START, cfg.sleepStartTime)
            .putString(KEY_SLEEP_END, cfg.sleepEndTime)
            .apply()
    }

    fun loadScheduleSnapshot(context: Context): Pair<SchoolConfig, String> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val defaults = SchoolConfig()
        val cfg = SchoolConfig(
            subuhTime = prefs.getString(KEY_SUBUH, defaults.subuhTime) ?: defaults.subuhTime,
            dzuhurTime = prefs.getString(KEY_DZUHUR, defaults.dzuhurTime) ?: defaults.dzuhurTime,
            asharTime = prefs.getString(KEY_ASHAR, defaults.asharTime) ?: defaults.asharTime,
            maghribTime = prefs.getString(KEY_MAGHRIB, defaults.maghribTime) ?: defaults.maghribTime,
            isyaTime = prefs.getString(KEY_ISYA, defaults.isyaTime) ?: defaults.isyaTime,
            wakeUpStartTime = prefs.getString(KEY_WAKE_START, defaults.wakeUpStartTime) ?: defaults.wakeUpStartTime,
            wakeUpEndTime = prefs.getString(KEY_WAKE_END, defaults.wakeUpEndTime) ?: defaults.wakeUpEndTime,
            breakfastStartTime = prefs.getString(KEY_BF_START, defaults.breakfastStartTime) ?: defaults.breakfastStartTime,
            breakfastEndTime = prefs.getString(KEY_BF_END, defaults.breakfastEndTime) ?: defaults.breakfastEndTime,
            lunchStartTime = prefs.getString(KEY_LUNCH_START, defaults.lunchStartTime) ?: defaults.lunchStartTime,
            lunchEndTime = prefs.getString(KEY_LUNCH_END, defaults.lunchEndTime) ?: defaults.lunchEndTime,
            dinnerStartTime = prefs.getString(KEY_DINNER_START, defaults.dinnerStartTime) ?: defaults.dinnerStartTime,
            dinnerEndTime = prefs.getString(KEY_DINNER_END, defaults.dinnerEndTime) ?: defaults.dinnerEndTime,
            studyStartTime = prefs.getString(KEY_STUDY_START, defaults.studyStartTime) ?: defaults.studyStartTime,
            studyEndTime = prefs.getString(KEY_STUDY_END, defaults.studyEndTime) ?: defaults.studyEndTime,
            sleepStartTime = prefs.getString(KEY_SLEEP_START, defaults.sleepStartTime) ?: defaults.sleepStartTime,
            sleepEndTime = prefs.getString(KEY_SLEEP_END, defaults.sleepEndTime) ?: defaults.sleepEndTime
        )
        val religion = prefs.getString(KEY_RELIGION, "Islam") ?: "Islam"
        return cfg to religion
    }

    fun isManagedNotificationsEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_MANAGED_NOTIF_ENABLED, true)
    }

    fun setManagedNotificationsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MANAGED_NOTIF_ENABLED, enabled)
            .apply()
    }

    fun isEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, false) && isManagedNotificationsEnabled(context)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun syncTodayProgress(context: Context, studentName: String, log: G7KaihLog) {
        val completed = mutableSetOf<String>()
        if (log.wakeUpDone) completed.add("wake")
        if (log.worshipDone) completed.add("worship")
        if (log.worshipSubuhTime.isNotBlank()) completed.add("prayer_subuh")
        if (log.worshipDzuhurTime.isNotBlank()) completed.add("prayer_dzuhur")
        if (log.worshipAsharTime.isNotBlank()) completed.add("prayer_ashar")
        if (log.worshipMaghribTime.isNotBlank()) completed.add("prayer_maghrib")
        if (log.worshipIsyaTime.isNotBlank()) completed.add("prayer_isya")
        if (log.exerciseDone) completed.add("exercise")
        if (log.mealBreakfastDone) completed.add("meal_breakfast")
        if (log.mealLunchDone) completed.add("meal_lunch")
        if (log.mealDinnerDone) completed.add("meal_dinner")
        if (log.mealBreakfastDone && log.mealLunchDone && log.mealDinnerDone) completed.add("meals")
        if (log.studyDone) completed.add("study")
        if (log.communityDone) completed.add("community")
        if (log.sleepDone) completed.add("sleep")
        if (log.completedCount >= 7L) completed.add("daily_all_done")

        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DATE, log.dateKey)
            .putStringSet(KEY_COMPLETED, completed)
            .putString(KEY_STUDENT_NAME, studentName)
            .apply()
    }

    fun getCompletedToday(context: Context, todayKey: String): Set<String> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_DATE, "") != todayKey) return emptySet()
        return prefs.getStringSet(KEY_COMPLETED, emptySet()) ?: emptySet()
    }

    fun getStudentName(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_STUDENT_NAME, "") ?: ""
    }

    fun setFcmToken(context: Context, token: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FCM_TOKEN, token)
            .apply()
    }

    fun getFcmToken(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_FCM_TOKEN, "") ?: ""
    }

    fun setSubscribedTopics(context: Context, topics: Set<String>) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_FCM_TOPICS, topics)
            .apply()
    }

    fun getSubscribedTopics(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_FCM_TOPICS, emptySet())?.toSet() ?: emptySet()
    }

    fun markAndCheckStaffAlert(context: Context, roleKey: String, dateKey: String, signature: String): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val fullSig = "${roleKey}_${dateKey}_$signature"
        if (prefs.getString(KEY_STAFF_NOTIF_SIG, "") == fullSig) return false
        prefs.edit().putString(KEY_STAFF_NOTIF_SIG, fullSig).apply()
        return true
    }

    fun markAndCheckStudentOverdue(context: Context, studentKey: String, dateKey: String, signature: String): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val fullSig = "${studentKey}_${dateKey}_$signature"
        if (prefs.getString(KEY_STUDENT_OVERDUE_SIG, "") == fullSig) return false
        prefs.edit().putString(KEY_STUDENT_OVERDUE_SIG, fullSig).apply()
        return true
    }

    fun markAndCheckMessageNotif(context: Context, messageId: String): Boolean {
        if (messageId.isBlank()) return false
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY_SEEN_MSG_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (messageId in seen) return false
        seen.add(messageId)
        val bounded = if (seen.size > 120) seen.toList().takeLast(80).toSet() else seen
        prefs.edit().putStringSet(KEY_SEEN_MSG_IDS, bounded).apply()
        return true
    }
}

data class G7ReminderSlot(
    val requestCode: Int,
    val habitKey: String,
    val timeWib: String,
    val title: String,
    val message: String
)

object G7KaihReminderScheduler {
    const val CHANNEL_ID = "g7kaih_student_alarm_v2"
    const val LEGACY_ALARM_CHANNEL_ID = "g7kaih_alarm_channel"
    const val STAFF_CHANNEL_ID = "g7kaih_staff_notif_channel"

    const val EXTRA_HABIT_KEY = "extra_habit_key"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_MESSAGE = "extra_message"
    const val EXTRA_NOTIF_ID = "extra_notif_id"
    const val EXTRA_TIME_WIB = "extra_time_wib"

    fun shouldUseAlarmForRole(roleName: String?): Boolean =
        roleName?.trim().equals(UserRole.SISWA.name, ignoreCase = true)

    fun buildSlots(schoolConfig: SchoolConfig?, religion: String): List<G7ReminderSlot> {
        val wakeRange = "${schoolConfig?.wakeUpStartTime ?: "04:00"}–${schoolConfig?.wakeUpEndTime ?: "05:30"}"
        val bfRange = "${schoolConfig?.breakfastStartTime ?: "06:00"}–${schoolConfig?.breakfastEndTime ?: "10:00"}"
        val lunchRange = "${schoolConfig?.lunchStartTime ?: "11:00"}–${schoolConfig?.lunchEndTime ?: "15:00"}"
        val dinnerRange = "${schoolConfig?.dinnerStartTime ?: "17:00"}–${schoolConfig?.dinnerEndTime ?: "19:00"}"
        val studyRange = "${schoolConfig?.studyStartTime ?: "19:00"}–${schoolConfig?.studyEndTime ?: "21:00"}"
        val sleepRange = "${schoolConfig?.sleepStartTime ?: "20:00"}–${schoolConfig?.sleepEndTime ?: "22:00"}"
        val sleepEnd = schoolConfig?.sleepEndTime ?: "22:00"

        val slots = mutableListOf(
            G7ReminderSlot(
                requestCode = 7001,
                habitKey = "wake",
                timeWib = "04:45",
                title = "Alarm G7KAIH: Bangun Pagi",
                message = "Jadwal Bangun Pagi ($wakeRange WIB) sedang berlangsung. Catat segera!"
            ),
            G7ReminderSlot(
                requestCode = 7002,
                habitKey = "meal_breakfast",
                timeWib = "09:15",
                title = "Alarm G7KAIH: Sarapan Pagi",
                message = "Waktu sarapan sehat berlangsung pukul $bfRange WIB. Jangan lewatkan pencatatan!"
            ),
            G7ReminderSlot(
                requestCode = 7006,
                habitKey = "meal_lunch",
                timeWib = "14:15",
                title = "Alarm G7KAIH: Makan Siang",
                message = "Waktu makan siang berlangsung pukul $lunchRange WIB. Segera catat!"
            ),
            G7ReminderSlot(
                requestCode = 7007,
                habitKey = "meal_dinner",
                timeWib = "18:15",
                title = "Alarm G7KAIH: Makan Malam",
                message = "Waktu makan malam berlangsung pukul $dinnerRange WIB. Segera catat!"
            ),
            G7ReminderSlot(
                requestCode = 7003,
                habitKey = "study",
                timeWib = "19:30",
                title = "Alarm G7KAIH: Belajar & Aktivitas",
                message = "Jadwal Gemar Belajar ($studyRange WIB), olahraga, dan bermasyarakat hari ini. Pastikan sudah tercatat!"
            ),
            G7ReminderSlot(
                requestCode = 7004,
                habitKey = "sleep",
                timeWib = "20:30",
                title = "Alarm Tidur Cepat G7KAIH",
                message = "Jadwal Tidur Cepat ($sleepRange WIB) sedang berlangsung. Catat sebelum pukul $sleepEnd WIB!"
            ),
            G7ReminderSlot(
                requestCode = 7005,
                habitKey = "daily_recap",
                timeWib = "21:45",
                title = "Peringatan G7KAIH Belum Lengkap",
                message = "Sebentar lagi pukul $sleepEnd WIB. Lengkapi kegiatan G7KAIH yang masih terbuka hari ini!"
            )
        )

        if (religion.equals("Islam", ignoreCase = true)) {
            val subuh = schoolConfig?.subuhTime ?: "04:05"
            val dzuhur = schoolConfig?.dzuhurTime ?: "11:32"
            val ashar = schoolConfig?.asharTime ?: "14:54"
            val maghrib = schoolConfig?.maghribTime ?: "17:38"
            val isya = schoolConfig?.isyaTime ?: "18:50"
            slots += listOf(
                G7ReminderSlot(7101, "prayer_subuh", subuh, "Alarm Shalat Subuh ($subuh WIB)", "Sudah masuk waktu Subuh. Catat ibadah shalatmu di G7KAIH."),
                G7ReminderSlot(7102, "prayer_dzuhur", dzuhur, "Alarm Shalat Dzuhur ($dzuhur WIB)", "Sudah masuk waktu Dzuhur. Jangan lupa catat shalat di G7KAIH."),
                G7ReminderSlot(7103, "prayer_ashar", ashar, "Alarm Shalat Ashar ($ashar WIB)", "Sudah masuk waktu Ashar. Catat shalat Ashar tepat waktu."),
                G7ReminderSlot(7104, "prayer_maghrib", maghrib, "Alarm Shalat Maghrib ($maghrib WIB)", "Sudah masuk waktu Maghrib. Catat shalat Maghrib di G7KAIH."),
                G7ReminderSlot(7105, "prayer_isya", isya, "Alarm Shalat Isya ($isya WIB)", "Sudah masuk waktu Isya. Lengkapi catatan shalatmu hari ini.")
            )
        }
        return slots
    }

    fun ensureNotificationChannel(context: Context) {
        ensureNotificationChannels(context)
    }

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val studentAlarmChannel = NotificationChannel(
                    CHANNEL_ID,
                    "Alarm & Pengingat G7KAIH (Siswa)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alarm layar penuh & notifikasi pengingat kegiatan G7KAIH untuk akun siswa."
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 500)
                    enableLights(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(alarmSound, audioAttrs)
                }
                manager.createNotificationChannel(studentAlarmChannel)
            }

            if (manager.getNotificationChannel(STAFF_CHANNEL_ID) == null) {
                val notifSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val staffChannel = NotificationChannel(
                    STAFF_CHANNEL_ID,
                    "Notifikasi G7KAIH (Tanpa Alarm)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifikasi monitoring & pesan G7KAIH tanpa alarm untuk Admin, Wali Kelas, Guru BK, dan pesan siswa."
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 220, 140, 220)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(notifSound, audioAttrs)
                }
                manager.createNotificationChannel(staffChannel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
                .onFailure { runCatching { context.startActivity(fallback) } }
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
                .onFailure { runCatching { context.startActivity(fallback) } }
        }
    }

    fun scheduleAllReminders(context: Context, schoolConfig: SchoolConfig?, religion: String) {
        if (!G7KaihReminderPrefs.isStudentSessionActive(context) ||
            !G7KaihReminderPrefs.isManagedNotificationsEnabled(context) ||
            !hasNotificationPermission(context)
        ) {
            cancelAllReminders(context)
            return
        }
        G7KaihReminderPrefs.saveScheduleSnapshot(context, schoolConfig, religion)
        ensureNotificationChannels(context)
        val slots = buildSlots(schoolConfig, religion)
        slots.forEach { slot ->
            scheduleSlotOccurrence(context, slot, forceNextDay = false)
        }
    }

    fun scheduleSlotOccurrence(context: Context, slot: G7ReminderSlot, forceNextDay: Boolean) {
        if (!G7KaihReminderPrefs.isStudentSessionActive(context) ||
            !G7KaihReminderPrefs.isManagedNotificationsEnabled(context) ||
            !hasNotificationPermission(context)
        ) {
            return
        }
        val parts = slot.timeWib.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: return
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: return

        val wibZone = TimeZone.getTimeZone("Asia/Jakarta")
        val cal = Calendar.getInstance(wibZone).apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (forceNextDay || timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, G7KaihAlarmReceiver::class.java).apply {
            putExtra(EXTRA_HABIT_KEY, slot.habitKey)
            putExtra(EXTRA_TITLE, slot.title)
            putExtra(EXTRA_MESSAGE, slot.message)
            putExtra(EXTRA_NOTIF_ID, slot.requestCode)
            putExtra(EXTRA_TIME_WIB, slot.timeWib)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            slot.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val showPi = PendingIntent.getActivity(
            context,
            slot.requestCode + 500,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (canScheduleExactAlarms(context)) {
            val info = AlarmManager.AlarmClockInfo(cal.timeInMillis, showPi)
            runCatching { alarmManager.setAlarmClock(info, pi) }
                .onFailure {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }

    fun cancelAllReminders(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val allCodes = listOf(7001, 7002, 7003, 7004, 7005, 7006, 7007, 7101, 7102, 7103, 7104, 7105)
        allCodes.forEach { code ->
            val intent = Intent(context, G7KaihAlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
    }

    /**
     * Posts a high-priority G7KAIH alarm & heads-up/full-screen notification ONLY for student devices.
     * If invoked while not logged in as a student, safely falls back to a silent-alarm staff notification.
     */
    fun postStudentAlarmNotification(
        context: Context,
        title: String,
        message: String,
        habitKey: String = "",
        notificationId: Int
    ) {
        if (!G7KaihReminderPrefs.isStudentSessionActive(context)) {
            postStaffNotification(context, title, message, notificationId)
            return
        }
        if (!hasNotificationPermission(context)) return
        ensureNotificationChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fullScreenIntent = Intent(context, G7KaihAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MESSAGE, message)
            putExtra(EXTRA_HABIT_KEY, habitKey)
            putExtra(EXTRA_NOTIF_ID, notificationId)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            notificationId + 2000,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(alarmSound, AudioManager.STREAM_ALARM)
            .setVibrate(longArrayOf(0, 500, 250, 500, 250, 500))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(0, "Buka & Catat", contentIntent)

        notifySafely(context, notificationId, builder.build())
    }

    /**
     * Posts a standard heads-up notification WITHOUT alarm sound or full-screen popup
     * for Admin, Wali Kelas, Guru BK, and non-alarm student inbox alerts.
     */
    fun postStaffNotification(
        context: Context,
        title: String,
        message: String,
        notificationId: Int
    ) {
        if (!hasNotificationPermission(context)) return
        ensureNotificationChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notifSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val builder = NotificationCompat.Builder(context, STAFF_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(notifSound)
            .setVibrate(longArrayOf(0, 220, 140, 220))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        notifySafely(context, notificationId, builder.build())
    }

    fun postReminderNotification(
        context: Context,
        title: String,
        message: String,
        notificationId: Int,
        asStudentAlarm: Boolean = false
    ) {
        if (asStudentAlarm && G7KaihReminderPrefs.isStudentSessionActive(context)) {
            postStudentAlarmNotification(
                context = context,
                title = title,
                message = message,
                notificationId = notificationId
            )
        } else {
            postStaffNotification(
                context = context,
                title = title,
                message = message,
                notificationId = notificationId
            )
        }
    }

    private fun notifySafely(context: Context, notificationId: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Ignored if notification permission was revoked at runtime
        }
    }
}

class G7KaihAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!G7KaihReminderPrefs.isStudentSessionActive(context)) {
            G7KaihReminderScheduler.cancelAllReminders(context)
            return
        }
        if (!G7KaihReminderPrefs.isManagedNotificationsEnabled(context)) return
        if (!G7KaihReminderPrefs.isEnabled(context)) return
        if (!G7KaihReminderScheduler.hasNotificationPermission(context)) return

        val habitKey = intent.getStringExtra(G7KaihReminderScheduler.EXTRA_HABIT_KEY) ?: "daily_recap"
        val title = intent.getStringExtra(G7KaihReminderScheduler.EXTRA_TITLE)
            ?: "Alarm Pengingat G7KAIH"
        val message = intent.getStringExtra(G7KaihReminderScheduler.EXTRA_MESSAGE)
            ?: "Ada kegiatan G7KAIH hari ini yang belum dilaksanakan."
        val notifId = intent.getIntExtra(G7KaihReminderScheduler.EXTRA_NOTIF_ID, 7099)
        val timeWib = intent.getStringExtra(G7KaihReminderScheduler.EXTRA_TIME_WIB).orEmpty()

        // Reschedule tomorrow's exact alarm even when the app remains closed
        if (timeWib.isNotBlank()) {
            G7KaihReminderScheduler.scheduleSlotOccurrence(
                context = context,
                slot = G7ReminderSlot(
                    requestCode = notifId,
                    habitKey = habitKey,
                    timeWib = timeWib,
                    title = title,
                    message = message
                ),
                forceNextDay = true
            )
        }

        val today = TimeAndPrayerUtils.todayDateKeyWib()
        val completed = G7KaihReminderPrefs.getCompletedToday(context, today)

        val shouldSkip = when (habitKey) {
            "daily_recap" -> "daily_all_done" in completed
            else -> habitKey in completed
        }
        if (shouldSkip) return

        val studentName = G7KaihReminderPrefs.getStudentName(context)
        val finalMessage = if (studentName.isNotBlank()) {
            "$studentName, $message"
        } else {
            message
        }
        G7KaihReminderScheduler.postStudentAlarmNotification(
            context = context,
            title = title,
            message = finalMessage,
            habitKey = habitKey,
            notificationId = notifId
        )
    }
}

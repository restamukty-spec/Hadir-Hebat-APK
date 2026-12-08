package com.example.reminder

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class G7KaihBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val relevant = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        if (!relevant) return

        if (G7KaihReminderPrefs.isStudentSessionActive(context) &&
            G7KaihReminderPrefs.isManagedNotificationsEnabled(context) &&
            G7KaihReminderPrefs.isEnabled(context) &&
            G7KaihReminderScheduler.hasNotificationPermission(context)
        ) {
            val (config, religion) = G7KaihReminderPrefs.loadScheduleSnapshot(context)
            G7KaihReminderScheduler.scheduleAllReminders(context, config, religion)
        } else {
            G7KaihReminderScheduler.cancelAllReminders(context)
        }
    }
}

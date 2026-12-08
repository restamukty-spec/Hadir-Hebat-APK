package com.example

import com.example.reminder.G7KaihPushManager
import com.example.reminder.G7KaihReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class G7KaihPushManagerTest {

    @Test
    fun `buildTopicsForStudent subscribes islam and sanitized class topic`() {
        val topics = G7KaihPushManager.buildTopicsForStudent(
            className = " 7A / Unggulan ",
            religion = "Islam"
        )
        assertEquals(
            listOf("g7kaih_siswa_all", "g7kaih_islam", "g7kaih_kelas_7aunggulan"),
            topics
        )
    }

    @Test
    fun `buildTopicsForStudent subscribes non-islam topic when not muslim`() {
        val topics = G7KaihPushManager.buildTopicsForStudent(
            className = "8B",
            religion = "Kristen"
        )
        assertEquals(
            listOf("g7kaih_siswa_all", "g7kaih_non_islam", "g7kaih_kelas_8b"),
            topics
        )
    }

    @Test
    fun `shouldShowHabitReminder skips already completed habits and shows pending ones`() {
        val completed = setOf("wake", "meal_breakfast", "prayer_subuh")
        assertFalse(G7KaihPushManager.shouldShowHabitReminder(completed, "wake"))
        assertFalse(G7KaihPushManager.shouldShowHabitReminder(completed, "meal_breakfast"))
        assertFalse(G7KaihPushManager.shouldShowHabitReminder(completed, "prayer_subuh"))

        assertTrue(G7KaihPushManager.shouldShowHabitReminder(completed, "meal_lunch"))
        assertTrue(G7KaihPushManager.shouldShowHabitReminder(completed, "sleep"))
        assertTrue(G7KaihPushManager.shouldShowHabitReminder(completed, "daily_recap"))
        assertTrue(G7KaihPushManager.shouldShowHabitReminder(completed, ""))

        assertFalse(G7KaihPushManager.shouldShowHabitReminder(setOf("daily_all_done"), "daily_recap"))
    }

    @Test
    fun `shouldShowHabitReminder and shouldEnableStudentNotifications respect staff toggle`() {
        assertFalse(
            G7KaihPushManager.shouldShowHabitReminder(
                completedToday = emptySet(),
                habitKey = "wake",
                notificationsEnabledByStaff = false
            )
        )
        assertTrue(G7KaihPushManager.shouldEnableStudentNotifications(adminEnabled = true, hasOsPermission = true))
        assertFalse(G7KaihPushManager.shouldEnableStudentNotifications(adminEnabled = false, hasOsPermission = true))
        assertFalse(G7KaihPushManager.shouldEnableStudentNotifications(adminEnabled = true, hasOsPermission = false))
    }

    @Test
    fun `shouldUseAlarmForRole enables alarm only for SISWA and disables for staff`() {
        assertTrue(G7KaihReminderScheduler.shouldUseAlarmForRole("SISWA"))
        assertTrue(G7KaihReminderScheduler.shouldUseAlarmForRole("siswa"))
        assertFalse(G7KaihReminderScheduler.shouldUseAlarmForRole("ADMIN"))
        assertFalse(G7KaihReminderScheduler.shouldUseAlarmForRole("WALI_KELAS"))
        assertFalse(G7KaihReminderScheduler.shouldUseAlarmForRole("GURU_BK"))
        assertFalse(G7KaihReminderScheduler.shouldUseAlarmForRole(""))
        assertFalse(G7KaihReminderScheduler.shouldUseAlarmForRole(null))
    }
}

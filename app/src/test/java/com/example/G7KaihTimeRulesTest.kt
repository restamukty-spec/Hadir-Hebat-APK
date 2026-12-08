package com.example

import com.example.data.model.AttendanceDirection
import com.example.data.model.G7KaihLog
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.util.TimeAndPrayerUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class G7KaihTimeRulesTest {

    @Test
    fun `wake up window is strictly 04_00 to 05_30 WIB`() {
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN, TimeAndPrayerUtils.wakeUpWindowStatus("03:59"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.wakeUpWindowStatus("04:00"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.wakeUpWindowStatus("05:30"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.EXPIRED, TimeAndPrayerUtils.wakeUpWindowStatus("05:31"))
    }

    @Test
    fun `meal windows match 06_00-10_00, 11_00-15_00, and 17_00-19_00 WIB`() {
        // Sarapan 06:00 - 10:00
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.BREAKFAST, "05:59"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.BREAKFAST, "06:00"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.BREAKFAST, "10:00"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.EXPIRED, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.BREAKFAST, "10:01"))

        // Makan Siang 11:00 - 15:00
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.LUNCH, "10:59"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.LUNCH, "11:00"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.LUNCH, "15:00"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.EXPIRED, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.LUNCH, "15:01"))

        // Makan Malam 17:00 - 19:00
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.DINNER, "16:59"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.DINNER, "17:00"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.DINNER, "19:00"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.EXPIRED, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.DINNER, "19:01"))
    }

    @Test
    fun `study time is flexible with no 20_00 cap and sleep window is 20_00 to 22_00`() {
        assertTrue(TimeAndPrayerUtils.isStudyOnSchedule("10:00"))
        assertTrue(TimeAndPrayerUtils.isStudyOnSchedule("21:15"))
        assertTrue(TimeAndPrayerUtils.isStudyOnSchedule("23:30"))

        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN, TimeAndPrayerUtils.sleepWindowStatus("19:59"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.sleepWindowStatus("20:00"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.sleepWindowStatus("22:00"))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.EXPIRED, TimeAndPrayerUtils.sleepWindowStatus("22:01"))
    }

    @Test
    fun `staff overdue alerts notify for missed habits after cutoffs`() {
        val studentA = UserAccount(id = "s1", fullName = "Ani", email = "ani@sch.id", role = UserRole.SISWA.name, className = "7A", active = true)
        val studentB = UserAccount(id = "s2", fullName = "Budi", email = "budi@sch.id", role = UserRole.SISWA.name, className = "7A", active = true)
        val today = TimeAndPrayerUtils.todayDateKeyWib()
        val logAni = G7KaihLog(
            studentAccountId = "s1",
            studentEmail = "ani@sch.id",
            dateKey = today,
            wakeUpDone = true,
            wakeUpTimeWib = "04:45",
            mealBreakfastDone = true
        )

        val alerts = TimeAndPrayerUtils.computeStaffG7OverdueAlerts(
            students = listOf(studentA, studentB),
            logs = listOf(logAni),
            config = SchoolConfig(),
            dateKey = today,
            nowWib = "10:15"
        )

        // Ani completed wakeUp and breakfast, so neither habit 1 nor breakfast is overdue at 10:15
        val aniAlert = alerts.firstOrNull { it.student.id == "s1" }
        if (aniAlert != null) {
            assertFalse(aniAlert.overdueWarnings.any { it.habitNumber == 1 })
            assertFalse(aniAlert.overdueWarnings.any { it.title.contains("Sarapan") })
        }

        // Budi missed wakeUp (>05:30) and breakfast (>10:00)
        val budiAlert = alerts.first { it.student.id == "s2" }
        assertTrue(budiAlert.overdueWarnings.any { it.habitNumber == 1 && it.isOverdue })
        assertTrue(budiAlert.overdueWarnings.any { it.title.contains("Sarapan") && it.isOverdue })
    }

    @Test
    fun `admin g7kaih settings override locks and schedules dynamically`() {
        val customConfig = SchoolConfig(
            wakeUpTimeLocked = false,
            exerciseFreeTime = false,
            exerciseStartTime = "06:00",
            exerciseEndTime = "07:00",
            mealTimeLocked = false,
            studyTimeLocked = true,
            studyStartTime = "18:30",
            studyEndTime = "20:30",
            communityPhotoRequired = false,
            sleepTimeLocked = false
        )

        // Unlocked wakeUp, meal, sleep remain OPEN even late in the day
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.wakeUpWindowStatus("12:00", customConfig))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.BREAKFAST, "16:00", customConfig))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.sleepWindowStatus("23:30", customConfig))

        // Scheduled exercise enforces 06:00 - 07:00
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.OPEN, TimeAndPrayerUtils.exerciseWindowStatus("06:30", customConfig))
        assertEquals(TimeAndPrayerUtils.TimeWindowStatus.EXPIRED, TimeAndPrayerUtils.exerciseWindowStatus("07:05", customConfig))

        // Locked study enforces 18:30 - 20:30
        assertTrue(TimeAndPrayerUtils.isStudyOnSchedule("19:00", customConfig))
        assertFalse(TimeAndPrayerUtils.isStudyOnSchedule("21:00", customConfig))
    }

    @Test
    fun `attendance check-in and check-out windows evaluate punctuality and locks accurately`() {
        val flexibleConfig = SchoolConfig(
            attendanceCheckInStartTime = "06:00",
            attendanceCheckInEndTime = "07:15",
            attendanceCheckOutStartTime = "13:30",
            attendanceCheckOutEndTime = "16:30",
            attendanceTimeLocked = false
        )

        assertEquals(AttendanceDirection.DATANG, TimeAndPrayerUtils.suggestedAttendanceDirection("06:45", flexibleConfig))
        assertEquals(AttendanceDirection.PULANG, TimeAndPrayerUtils.suggestedAttendanceDirection("13:35", flexibleConfig))

        val onTimeDatang = TimeAndPrayerUtils.evaluateAttendanceWindow(AttendanceDirection.DATANG, "07:00", flexibleConfig)
        assertTrue(onTimeDatang.allowedToScan)
        assertEquals("Tepat Waktu", onTimeDatang.punctualityLabel)

        val lateFlexibleDatang = TimeAndPrayerUtils.evaluateAttendanceWindow(AttendanceDirection.DATANG, "07:30", flexibleConfig)
        assertTrue(lateFlexibleDatang.allowedToScan)
        assertEquals("Terlambat", lateFlexibleDatang.punctualityLabel)

        val validPulang = TimeAndPrayerUtils.evaluateAttendanceWindow(AttendanceDirection.PULANG, "14:00", flexibleConfig)
        assertTrue(validPulang.allowedToScan)
        assertEquals("Sesuai Jadwal", validPulang.punctualityLabel)

        val earlyPulang = TimeAndPrayerUtils.evaluateAttendanceWindow(AttendanceDirection.PULANG, "12:00", flexibleConfig)
        assertTrue(earlyPulang.allowedToScan)
        assertEquals("Pulang Cepat", earlyPulang.punctualityLabel)

        val lockedConfig = flexibleConfig.copy(attendanceTimeLocked = true)
        val lockedLateDatang = TimeAndPrayerUtils.evaluateAttendanceWindow(AttendanceDirection.DATANG, "07:30", lockedConfig)
        assertFalse(lockedLateDatang.allowedToScan)
        assertEquals("Ditutup", lockedLateDatang.punctualityLabel)

        val lockedEarlyPulang = TimeAndPrayerUtils.evaluateAttendanceWindow(AttendanceDirection.PULANG, "12:00", lockedConfig)
        assertFalse(lockedEarlyPulang.allowedToScan)
        assertEquals("Belum Dibuka", lockedEarlyPulang.punctualityLabel)
    }

    @Test
    fun `check-in and check-out punctuality evaluation flags Terlambat and Pulang Cepat`() {
        val cfg = SchoolConfig(
            attendanceCheckInStartTime = "06:00",
            attendanceCheckInEndTime = "07:15",
            attendanceCheckOutStartTime = "13:30",
            attendanceCheckOutEndTime = "16:30"
        )

        val inOnTime = TimeAndPrayerUtils.evaluateCheckInPunctuality("07:05", cfg)!!
        assertEquals("Tepat Waktu", inOnTime.label)
        assertFalse(inOnTime.isIssue)

        val inLate = TimeAndPrayerUtils.evaluateCheckInPunctuality("07:25", cfg)!!
        assertEquals("Terlambat", inLate.label)
        assertTrue(inLate.isIssue)

        val outEarly = TimeAndPrayerUtils.evaluateCheckOutPunctuality("12:15", cfg)!!
        assertEquals("Pulang Cepat", outEarly.label)
        assertTrue(outEarly.isIssue)

        val outOnTime = TimeAndPrayerUtils.evaluateCheckOutPunctuality("14:00", cfg)!!
        assertEquals("Tepat Waktu", outOnTime.label)
        assertFalse(outOnTime.isIssue)

        val lateAndEarlyRec = com.example.data.model.AttendanceRecord(
            status = com.example.data.model.AttendanceStatus.HADIR.name,
            checkInTimeWib = "07:40",
            checkOutTimeWib = "12:10"
        )
        assertEquals("Terlambat • Pulang Cepat", TimeAndPrayerUtils.attendanceRemarkSummary(lateAndEarlyRec, cfg))
    }

    @Test
    fun `dzuhur attendance rules enforce Mon-Fri auto sync when enabled and Sat-Sun or disabled manual`() {
        // 2026-11-30 = Monday, 2026-12-04 = Friday, 2026-12-05 = Saturday, 2026-12-06 = Sunday
        assertTrue(TimeAndPrayerUtils.isSchoolDzuhurDayWib("2026-11-30"))
        assertTrue(TimeAndPrayerUtils.isSchoolDzuhurDayWib("2026-12-04"))
        assertFalse(TimeAndPrayerUtils.isSchoolDzuhurDayWib("2026-12-05"))
        assertFalse(TimeAndPrayerUtils.isSchoolDzuhurDayWib("2026-12-06"))

        val enabledCfg = SchoolConfig(dzuhurTime = "11:32", dzuhurAttendanceEnabled = true)
        assertTrue(TimeAndPrayerUtils.isDzuhurAutoAttendanceActive("2026-12-04", enabledCfg))
        assertFalse(TimeAndPrayerUtils.isStudentManualDzuhurAllowed("2026-12-04", enabledCfg))

        assertFalse(TimeAndPrayerUtils.isDzuhurAutoAttendanceActive("2026-12-05", enabledCfg))
        assertTrue(TimeAndPrayerUtils.isStudentManualDzuhurAllowed("2026-12-05", enabledCfg))
        assertFalse(TimeAndPrayerUtils.isDzuhurAutoAttendanceActive("2026-12-06", enabledCfg))
        assertTrue(TimeAndPrayerUtils.isStudentManualDzuhurAllowed("2026-12-06", enabledCfg))

        val disabledCfg = SchoolConfig(dzuhurTime = "11:32", dzuhurAttendanceEnabled = false)
        assertFalse(TimeAndPrayerUtils.isDzuhurAutoAttendanceActive("2026-12-04", disabledCfg))
        assertTrue(TimeAndPrayerUtils.isStudentManualDzuhurAllowed("2026-12-04", disabledCfg))

        val disabledEval = TimeAndPrayerUtils.evaluateDzuhurAttendanceWindow(
            nowWib = "11:40",
            config = disabledCfg,
            dateKey = "2026-12-04"
        )
        assertFalse(disabledEval.allowedToScan)
        assertEquals("Fitur Nonaktif", disabledEval.punctualityLabel)

        val weekendEval = TimeAndPrayerUtils.evaluateDzuhurAttendanceWindow(
            nowWib = "11:40",
            config = enabledCfg,
            dateKey = "2026-12-06"
        )
        assertFalse(weekendEval.allowedToScan)
        assertEquals("Akhir Pekan", weekendEval.punctualityLabel)

        val weekdayOnTime = TimeAndPrayerUtils.evaluateDzuhurAttendanceWindow(
            nowWib = "11:45",
            config = enabledCfg,
            dateKey = "2026-12-04"
        )
        assertTrue(weekdayOnTime.allowedToScan)
        assertTrue(weekdayOnTime.onTime)
        assertEquals("Tepat Waktu", weekdayOnTime.punctualityLabel)

        val weekdayEarly = TimeAndPrayerUtils.evaluateDzuhurAttendanceWindow(
            nowWib = "11:10",
            config = enabledCfg,
            dateKey = "2026-12-04"
        )
        assertTrue(weekdayEarly.allowedToScan)
        assertFalse(weekdayEarly.onTime)
        assertEquals("Sebelum Waktu Dzuhur", weekdayEarly.punctualityLabel)

        val weekdayLate = TimeAndPrayerUtils.evaluateDzuhurAttendanceWindow(
            nowWib = "13:15",
            config = enabledCfg,
            dateKey = "2026-12-04"
        )
        assertTrue(weekdayLate.allowedToScan)
        assertFalse(weekdayLate.onTime)
        assertEquals("Terlambat", weekdayLate.punctualityLabel)

        val dzuhurRec = com.example.data.model.AttendanceRecord(
            status = com.example.data.model.AttendanceStatus.HADIR.name,
            checkInTimeWib = "06:45",
            dzuhurTimeWib = "11:40",
            dzuhurOnTime = true
        )
        assertTrue(TimeAndPrayerUtils.attendanceRemarkSummary(dzuhurRec, enabledCfg).contains("Dzuhur Tepat Waktu"))
    }

    @Test
    fun `healthy meal menu catalog resolves presets and Lainnya custom input cleanly`() {
        assertTrue(TimeAndPrayerUtils.HEALTHY_MEAL_MENU_OPTIONS.isNotEmpty())
        val samplePreset = TimeAndPrayerUtils.HEALTHY_MEAL_MENU_OPTIONS.first()

        val emptyState = TimeAndPrayerUtils.parseHealthyMenuNote("")
        assertEquals("", emptyState.selectedOption)
        assertEquals("", emptyState.customText)

        val presetState = TimeAndPrayerUtils.parseHealthyMenuNote(samplePreset.lowercase())
        assertEquals(samplePreset, presetState.selectedOption)
        assertEquals("", presetState.customText)
        assertEquals(samplePreset, TimeAndPrayerUtils.resolveHealthyMenuNote(presetState.selectedOption, ""))

        val customState = TimeAndPrayerUtils.parseHealthyMenuNote("Nasi Merah, Pepes Ikan, Sayur Bayam & Jeruk")
        assertEquals(TimeAndPrayerUtils.HEALTHY_MENU_OTHER_OPTION, customState.selectedOption)
        assertEquals("Nasi Merah, Pepes Ikan, Sayur Bayam & Jeruk", customState.customText)
        assertEquals(
            "Nasi Merah, Pepes Ikan, Sayur Bayam & Jeruk",
            TimeAndPrayerUtils.resolveHealthyMenuNote(TimeAndPrayerUtils.HEALTHY_MENU_OTHER_OPTION, "  Nasi Merah, Pepes Ikan, Sayur Bayam & Jeruk  ")
        )

        val defaultCfg = SchoolConfig(healthyMealMenuOptions = emptyList())
        assertEquals(TimeAndPrayerUtils.HEALTHY_MEAL_MENU_OPTIONS, TimeAndPrayerUtils.effectiveHealthyMealMenus(defaultCfg))

        val adminCfg = SchoolConfig(
            healthyMenuSelectionEnabled = true,
            healthyMealMenuOptions = listOf("  Nasi + Pecel Lele + Lalapan  ", "Nasi + Ikan + Sup Sayur", "nasi + pecel lele + lalapan")
        )
        val effectiveAdminMenus = TimeAndPrayerUtils.effectiveHealthyMealMenus(adminCfg)
        assertEquals(listOf("Nasi + Pecel Lele + Lalapan", "Nasi + Ikan + Sup Sayur"), effectiveAdminMenus)

        val matchedAdminMenu = TimeAndPrayerUtils.parseHealthyMenuNote("Nasi + Pecel Lele + Lalapan", effectiveAdminMenus)
        assertEquals("Nasi + Pecel Lele + Lalapan", matchedAdminMenu.selectedOption)
        assertEquals("", matchedAdminMenu.customText)
    }

    @Test
    fun `recentMonthKeysWib returns consecutive descending yyyy-MM month keys starting from current month`() {
        val months = TimeAndPrayerUtils.recentMonthKeysWib(6)
        assertEquals(6, months.size)
        assertEquals(TimeAndPrayerUtils.currentMonthKeyWib(), months.first())
        assertEquals(months.distinct(), months)
        assertEquals(months.sortedDescending(), months)
        assertTrue(months.all { it.matches(Regex("\\d{4}-\\d{2}")) })
    }
}

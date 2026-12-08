package com.example

import com.example.data.model.G7KaihLog
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.util.G7KaihMonitoringHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class G7KaihMonitoringHelperTest {

    private fun student(
        id: String,
        name: String,
        cls: String,
        nisn: String,
        active: Boolean = true
    ) = UserAccount(
        id = id,
        fullName = name,
        email = "${id}@sch.id",
        role = UserRole.SISWA.name,
        className = cls,
        identityNumber = nisn,
        religion = "Islam",
        active = active
    )

    @Test
    fun `daily summary separates full, partial, and unexecuted students accurately`() {
        val ani = student("s1", "Ani Putri", "7A", "001")
        val budi = student("s2", "Budi Santoso", "7A", "002")
        val citra = student("s3", "Citra Dewi", "7A", "003")
        val inactive = student("s4", "Dedi Lama", "7A", "004", active = false)

        val date = "2026-12-01"
        val logAniFull = G7KaihLog(
            id = "l1",
            studentAccountId = "s1",
            studentName = "Ani Putri",
            studentEmail = "s1@sch.id",
            className = "7A",
            dateKey = date,
            monthKey = "2026-12",
            wakeUpDone = true,
            worshipDone = true,
            exerciseDone = true,
            mealBreakfastDone = true,
            mealLunchDone = true,
            mealDinnerDone = true,
            studyDone = true,
            communityDone = true,
            sleepDone = true,
            completedCount = 7L
        )
        // Budi only logged Shalat Subuh & Sarapan (completedCount == 0, yet has partial activity)
        val logBudiPartial = G7KaihLog(
            id = "l2",
            studentAccountId = "s2",
            studentName = "Budi Santoso",
            studentEmail = "s2@sch.id",
            className = "7A",
            dateKey = date,
            monthKey = "2026-12",
            worshipSubuhTime = "04:20",
            mealBreakfastDone = true,
            completedCount = 0L
        )

        val summary = G7KaihMonitoringHelper.computeMonitoringSummary(
            students = listOf(ani, budi, citra, inactive),
            logs = listOf(logAniFull, logBudiPartial),
            config = SchoolConfig(),
            selectedDate = date,
            selectedMonth = "",
            selectedClass = "",
            assignedClassFilter = null,
            searchQuery = "",
            todayDateKey = date,
            nowWib = "11:00"
        )

        assertEquals(3, summary.totalStudents)
        assertEquals(2, summary.executedRosterCount)
        assertEquals(1, summary.completeRosterCount)
        assertEquals(1, summary.partialRosterCount)
        assertEquals(1, summary.notExecutedRosterCount)

        assertEquals(listOf("Ani Putri", "Budi Santoso"), summary.doneEntries.map { it.studentName })
        assertEquals(listOf("Citra Dewi"), summary.notDoneEntries.map { it.studentName })

        val budiEntry = summary.doneEntries.first { it.studentName == "Budi Santoso" }
        assertTrue(budiEntry.hasExecuted)
        assertFalse(budiEntry.isCompleteAll7)
        assertTrue(budiEntry.breakdown.doneHabits.any { it.startsWith("Beribadah (1/5)") })
        assertTrue(budiEntry.breakdown.doneHabits.any { it.startsWith("Makan Sehat (1/3)") })

        val citraEntry = summary.notDoneEntries.first()
        assertFalse(citraEntry.hasExecuted)
        assertEquals(7, citraEntry.breakdown.missingHabits.size)
        assertTrue(citraEntry.overdueTitles.isNotEmpty())
    }

    @Test
    fun `assignedClassFilter scopes monitoring strictly for Wali Kelas while Guru BK can filter all classes`() {
        val ani7A = student("s1", "Ani", "7A", "001")
        val riko7B = student("s2", "Riko", "7B", "002")
        val date = "2026-12-01"
        val logAni = G7KaihLog(
            id = "l1",
            studentAccountId = "s1",
            studentName = "Ani",
            studentEmail = "s1@sch.id",
            className = "7A",
            dateKey = date,
            monthKey = "2026-12",
            wakeUpDone = true,
            completedCount = 1L
        )

        val waliSummary = G7KaihMonitoringHelper.computeMonitoringSummary(
            students = listOf(ani7A, riko7B),
            logs = listOf(logAni),
            config = SchoolConfig(),
            selectedDate = date,
            selectedMonth = "",
            selectedClass = "",
            assignedClassFilter = "7A",
            todayDateKey = date,
            nowWib = "08:00"
        )
        assertEquals(1, waliSummary.totalStudents)
        assertEquals(1, waliSummary.executedRosterCount)
        assertEquals(0, waliSummary.notExecutedRosterCount)

        val bkSummaryAll = G7KaihMonitoringHelper.computeMonitoringSummary(
            students = listOf(ani7A, riko7B),
            logs = listOf(logAni),
            config = SchoolConfig(),
            selectedDate = date,
            selectedMonth = "",
            selectedClass = "",
            assignedClassFilter = null,
            todayDateKey = date,
            nowWib = "08:00"
        )
        assertEquals(2, bkSummaryAll.totalStudents)
        assertEquals(1, bkSummaryAll.executedRosterCount)
        assertEquals(1, bkSummaryAll.notExecutedRosterCount)
        assertEquals("Riko", bkSummaryAll.notDoneEntries.first().studentName)
    }

    @Test
    fun `monthly and search filters track executed vs not executed students cleanly`() {
        val ani = student("s1", "Ani Putri", "8A", "12345")
        val riko = student("s2", "Riko Pratama", "8A", "67890")
        val decLog = G7KaihLog(
            id = "l1",
            studentAccountId = "s1",
            studentName = "Ani Putri",
            studentEmail = "s1@sch.id",
            className = "8A",
            dateKey = "2026-12-01",
            monthKey = "2026-12",
            exerciseDone = true,
            completedCount = 1L
        )
        val novLog = G7KaihLog(
            id = "l2",
            studentAccountId = "s2",
            studentName = "Riko Pratama",
            studentEmail = "s2@sch.id",
            className = "8A",
            dateKey = "2026-11-28",
            monthKey = "2026-11",
            exerciseDone = true,
            completedCount = 1L
        )

        val decSummary = G7KaihMonitoringHelper.computeMonitoringSummary(
            students = listOf(ani, riko),
            logs = listOf(decLog, novLog),
            config = SchoolConfig(),
            selectedDate = "",
            selectedMonth = "2026-12",
            selectedClass = "",
            todayDateKey = "2026-12-01",
            nowWib = "09:00"
        )
        assertEquals(2, decSummary.totalStudents)
        assertEquals(1, decSummary.executedRosterCount)
        assertEquals(1, decSummary.notExecutedRosterCount)
        assertEquals("Riko Pratama", decSummary.notDoneEntries.first().studentName)
        assertEquals(1, decSummary.periodHistoryLogs.size)

        val nisnSearch = G7KaihMonitoringHelper.computeMonitoringSummary(
            students = listOf(ani, riko),
            logs = listOf(decLog, novLog),
            config = SchoolConfig(),
            selectedDate = "",
            selectedMonth = "2026-12",
            selectedClass = "",
            searchQuery = "67890",
            todayDateKey = "2026-12-01",
            nowWib = "09:00"
        )
        assertEquals(1, nisnSearch.totalStudents)
        assertEquals(0, nisnSearch.executedRosterCount)
        assertEquals(1, nisnSearch.notExecutedRosterCount)
        assertEquals("Riko Pratama", nisnSearch.notDoneEntries.first().studentName)
    }
}

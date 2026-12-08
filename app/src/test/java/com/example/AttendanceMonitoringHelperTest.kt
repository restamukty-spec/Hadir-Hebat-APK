package com.example

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.util.AttendanceMonitoringHelper
import com.example.util.AttendanceStatusFilterOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceMonitoringHelperTest {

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
        active = active
    )

    private fun record(
        id: String,
        stu: UserAccount,
        date: String,
        status: AttendanceStatus,
        checkIn: String = "",
        checkOut: String = ""
    ) = AttendanceRecord(
        id = id,
        studentAccountId = stu.id,
        studentName = stu.fullName,
        studentEmail = stu.email,
        studentNisn = stu.identityNumber,
        className = stu.className,
        dateKey = date,
        monthKey = date.take(7),
        status = status.name,
        checkInTimeWib = checkIn,
        checkOutTimeWib = checkOut
    )

    @Test
    fun `daily and current-month summary identifies hadir, tidak hadir, and belum presensi students`() {
        val ani = student("s1", "Ani", "7A", "1001")
        val budi = student("s2", "Budi", "7A", "1002")
        val citra = student("s3", "Citra", "7A", "1003")
        val dodi = student("s4", "Dodi", "7B", "1004")
        val inactive = student("s5", "Nonaktif", "7A", "1005", active = false)

        val today = "2026-12-01"
        val recAni = record("r1", ani, today, AttendanceStatus.HADIR, checkIn = "06:45")
        val recBudi = record("r2", budi, today, AttendanceStatus.SAKIT)
        val recDodi = record("r3", dodi, today, AttendanceStatus.IZIN)

        val allRecords = listOf(recAni, recBudi, recDodi)

        // Admin / Guru BK across all classes on current month (checks today)
        val summaryAll = AttendanceMonitoringHelper.computeSummary(
            students = listOf(ani, budi, citra, dodi, inactive),
            scopedRecords = allRecords,
            periodClassFiltered = allRecords,
            selectedDate = "",
            selectedMonth = "2026-12",
            selectedClass = "",
            assignedClassFilter = null,
            todayDateKey = today
        )

        assertEquals(4, summaryAll.totalRosterStudents)
        assertEquals(1, summaryAll.presentStudentsCount)
        assertEquals(2, summaryAll.absentRosterCount)
        assertEquals(2, summaryAll.absentRecordsCount)
        assertEquals(listOf("Citra"), summaryAll.notScannedStudents.map { it.fullName })
        assertEquals(today, summaryAll.targetCheckDateKey)

        // Wali Kelas 7A strictly sees class 7A
        val records7A = allRecords.filter { it.className == "7A" }
        val summaryWali7A = AttendanceMonitoringHelper.computeSummary(
            students = listOf(ani, budi, citra, dodi, inactive),
            scopedRecords = records7A,
            periodClassFiltered = records7A,
            selectedDate = today,
            selectedMonth = "",
            selectedClass = "7A",
            assignedClassFilter = "7A",
            todayDateKey = today
        )
        assertEquals(3, summaryWali7A.totalRosterStudents)
        assertEquals(1, summaryWali7A.presentStudentsCount)
        assertEquals(1, summaryWali7A.absentRecordsCount)
        assertEquals(listOf("Citra"), summaryWali7A.notScannedStudents.map { it.fullName })
    }

    @Test
    fun `past month check finds students with zero records in that month and status filter matches absent types`() {
        val ani = student("s1", "Ani", "8A", "2001")
        val budi = student("s2", "Budi", "8A", "2002")

        val novHadir = record("r1", ani, "2026-11-12", AttendanceStatus.HADIR, checkIn = "06:50")
        val decAbsent = record("r2", budi, "2026-12-01", AttendanceStatus.ALPHA)

        val novSummary = AttendanceMonitoringHelper.computeSummary(
            students = listOf(ani, budi),
            scopedRecords = listOf(novHadir, decAbsent),
            periodClassFiltered = listOf(novHadir),
            selectedDate = "",
            selectedMonth = "2026-11",
            selectedClass = "",
            assignedClassFilter = null,
            todayDateKey = "2026-12-01"
        )

        assertEquals("", novSummary.targetCheckDateKey)
        assertEquals("2026-11", novSummary.checkingWholeMonthKey)
        assertEquals(listOf("Budi"), novSummary.notScannedStudents.map { it.fullName })

        assertFalse(AttendanceMonitoringHelper.matchesStatusFilter(novHadir, AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED))
        assertTrue(AttendanceMonitoringHelper.matchesStatusFilter(decAbsent, AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED))
        assertTrue(AttendanceMonitoringHelper.matchesStatusFilter(decAbsent, AttendanceStatusFilterOption.ABSENT_RECORDS_ONLY))
        assertFalse(AttendanceMonitoringHelper.matchesStatusFilter(decAbsent, AttendanceStatusFilterOption.NOT_SCANNED_ONLY))
        assertTrue(AttendanceMonitoringHelper.matchesStatusFilter(novHadir, AttendanceStatusFilterOption.HADIR))
    }

    @Test
    fun `record with dzuhurTimeWib counts as recorded presence`() {
        val ani = student("s1", "Ani", "7A", "1001")
        val budi = student("s2", "Budi", "7A", "1002")
        val today = "2026-12-04"
        val dzuhurOnlyRec = AttendanceRecord(
            id = "att_s1_2026-12-04",
            studentAccountId = ani.id,
            studentName = ani.fullName,
            studentEmail = ani.email,
            studentNisn = ani.identityNumber,
            className = ani.className,
            dateKey = today,
            monthKey = "2026-12",
            status = AttendanceStatus.HADIR.name,
            dzuhurTimeWib = "11:42",
            dzuhurOnTime = true
        )

        val summary = AttendanceMonitoringHelper.computeSummary(
            students = listOf(ani, budi),
            scopedRecords = listOf(dzuhurOnlyRec),
            periodClassFiltered = listOf(dzuhurOnlyRec),
            selectedDate = today,
            selectedMonth = "",
            selectedClass = "",
            assignedClassFilter = null,
            todayDateKey = today
        )

        assertEquals(1, summary.presentStudentsCount)
        assertEquals(listOf("Budi"), summary.notScannedStudents.map { it.fullName })
    }
}

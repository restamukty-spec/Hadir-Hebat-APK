package com.example.util

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.UserAccount
import com.example.data.model.UserRole

enum class AttendanceStatusFilterOption(val label: String) {
    ALL("Semua Status"),
    ABSENT_OR_NOT_SCANNED("Tidak Hadir & Belum Presensi"),
    NOT_SCANNED_ONLY("Belum Presensi"),
    ABSENT_RECORDS_ONLY("Tidak Hadir (Izin/Sakit/Alpha)"),
    HADIR("Hadir"),
    IZIN("Izin"),
    SAKIT("Sakit"),
    ALPHA("Alpha")
}

enum class AttendancePunctualityFilter(val label: String) {
    TERLAMBAT("Terlambat"),
    PULANG_CEPAT("Pulang Cepat"),
    BELUM_PULANG("Belum Presensi Pulang")
}

data class AttendanceMonitoringSummary(
    val totalRosterStudents: Int,
    val presentStudentsCount: Int,
    val absentRosterCount: Int,
    val notScannedStudents: List<UserAccount>,
    val absentRecordsCount: Int,
    val targetCheckDateKey: String,
    val checkingWholeMonthKey: String
)

object AttendanceMonitoringHelper {

    private fun matchesStudent(rec: AttendanceRecord, student: UserAccount): Boolean {
        val byId = rec.studentAccountId.isNotBlank() &&
            student.id.isNotBlank() &&
            rec.studentAccountId == student.id
        val byEmail = rec.studentEmail.isNotBlank() &&
            student.email.isNotBlank() &&
            rec.studentEmail.equals(student.email, ignoreCase = true)
        val byNisn = rec.studentNisn.isNotBlank() &&
            student.identityNumber.isNotBlank() &&
            rec.studentNisn == student.identityNumber
        return byId || byEmail || byNisn
    }

    private fun isRecordedPresence(rec: AttendanceRecord): Boolean {
        return rec.statusEnum() != AttendanceStatus.HADIR ||
            rec.checkInTimeWib.isNotBlank() ||
            rec.checkOutTimeWib.isNotBlank() ||
            rec.dzuhurTimeWib.isNotBlank()
    }

    fun computeSummary(
        students: List<UserAccount>,
        scopedRecords: List<AttendanceRecord>,
        periodClassFiltered: List<AttendanceRecord>,
        selectedDate: String,
        selectedMonth: String,
        selectedClass: String,
        assignedClassFilter: String? = null,
        todayDateKey: String = TimeAndPrayerUtils.todayDateKeyWib()
    ): AttendanceMonitoringSummary {
        val effectiveClassFilter = assignedClassFilter?.takeIf { it.isNotBlank() } ?: selectedClass
        val currentMonthKey = todayDateKey.take(7)

        val rosterStudents = students
            .filter { it.role == UserRole.SISWA.name && it.active }
            .filter { effectiveClassFilter.isBlank() || it.className.equals(effectiveClassFilter, ignoreCase = true) }
            .sortedWith(compareBy<UserAccount> { it.className.uppercase() }.thenBy { it.fullName.lowercase() })

        val targetCheckDateKey: String
        val checkingWholeMonthKey: String
        val recordsForCheck: List<AttendanceRecord>

        when {
            selectedDate.isNotBlank() -> {
                targetCheckDateKey = selectedDate
                checkingWholeMonthKey = ""
                recordsForCheck = scopedRecords.filter { rec ->
                    rec.dateKey == selectedDate &&
                        (effectiveClassFilter.isBlank() || rec.className.equals(effectiveClassFilter, ignoreCase = true))
                }
            }
            selectedMonth.isBlank() || selectedMonth == currentMonthKey -> {
                targetCheckDateKey = todayDateKey
                checkingWholeMonthKey = ""
                recordsForCheck = scopedRecords.filter { rec ->
                    rec.dateKey == todayDateKey &&
                        (effectiveClassFilter.isBlank() || rec.className.equals(effectiveClassFilter, ignoreCase = true))
                }
            }
            else -> {
                targetCheckDateKey = ""
                checkingWholeMonthKey = selectedMonth
                recordsForCheck = scopedRecords.filter { rec ->
                    rec.monthKey == selectedMonth &&
                        (effectiveClassFilter.isBlank() || rec.className.equals(effectiveClassFilter, ignoreCase = true))
                }
            }
        }

        val activeCheckRecords = recordsForCheck.filter { isRecordedPresence(it) }

        var presentCount = 0
        var absentRosterCount = 0
        val notScanned = mutableListOf<UserAccount>()

        rosterStudents.forEach { stu ->
            val stuRecords = activeCheckRecords.filter { matchesStudent(it, stu) }
            when {
                stuRecords.isEmpty() -> notScanned += stu
                stuRecords.any { it.statusEnum() == AttendanceStatus.HADIR } -> presentCount++
                else -> absentRosterCount++
            }
        }

        val absentRecordsCount = periodClassFiltered.count { it.statusEnum() != AttendanceStatus.HADIR }

        return AttendanceMonitoringSummary(
            totalRosterStudents = rosterStudents.size,
            presentStudentsCount = presentCount,
            absentRosterCount = absentRosterCount,
            notScannedStudents = notScanned,
            absentRecordsCount = absentRecordsCount,
            targetCheckDateKey = targetCheckDateKey,
            checkingWholeMonthKey = checkingWholeMonthKey
        )
    }

    fun matchesStatusFilter(
        rec: AttendanceRecord,
        filter: AttendanceStatusFilterOption
    ): Boolean {
        return when (filter) {
            AttendanceStatusFilterOption.ALL -> true
            AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED,
            AttendanceStatusFilterOption.ABSENT_RECORDS_ONLY -> rec.statusEnum() != AttendanceStatus.HADIR
            AttendanceStatusFilterOption.NOT_SCANNED_ONLY -> false
            AttendanceStatusFilterOption.HADIR -> rec.statusEnum() == AttendanceStatus.HADIR
            AttendanceStatusFilterOption.IZIN -> rec.statusEnum() == AttendanceStatus.IZIN
            AttendanceStatusFilterOption.SAKIT -> rec.statusEnum() == AttendanceStatus.SAKIT
            AttendanceStatusFilterOption.ALPHA -> rec.statusEnum() == AttendanceStatus.ALPHA
        }
    }
}

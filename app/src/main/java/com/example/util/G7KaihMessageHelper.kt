package com.example.util

import com.example.data.model.G7KaihLog
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole

data class StudentG7PendingSummary(
    val student: UserAccount,
    val todayLog: G7KaihLog?,
    val completedCount: Int,
    val missingHabitNames: List<String>,
    val overdueHabitNames: List<String>
) {
    val needsReminder: Boolean get() = completedCount < 7 || overdueHabitNames.isNotEmpty()
    val hasNotLoggedAny: Boolean get() = todayLog == null || completedCount == 0
}

object G7KaihMessageHelper {

    fun computeIncompleteStudents(
        students: List<UserAccount>,
        logs: List<G7KaihLog>,
        config: SchoolConfig?,
        dateKey: String = TimeAndPrayerUtils.todayDateKeyWib(),
        nowWib: String = TimeAndPrayerUtils.currentTimeWib(),
        classFilter: String = ""
    ): List<StudentG7PendingSummary> {
        val activeStudents = students
            .filter { it.role == UserRole.SISWA.name && it.active }
            .filter { classFilter.isBlank() || it.className.equals(classFilter, ignoreCase = true) }

        val logsByEmail = logs
            .filter { it.dateKey == dateKey }
            .associateBy { it.studentEmail.trim().lowercase() }

        return activeStudents.map { stu ->
            val log = logsByEmail[stu.email.trim().lowercase()]
            val missing = mutableListOf<String>()
            val overdue = mutableListOf<String>()

            if (log == null) {
                missing += listOf(
                    "Bangun Pagi",
                    "Beribadah",
                    "Berolahraga",
                    "Makan Sehat",
                    "Gemar Belajar",
                    "Bermasyarakat",
                    "Tidur Cepat"
                )
                val dummyLog = G7KaihLog(
                    studentAccountId = stu.id,
                    studentName = stu.fullName,
                    studentEmail = stu.email,
                    className = stu.className,
                    religion = stu.religion,
                    dateKey = dateKey
                )
                overdue += TimeAndPrayerUtils.computePendingG7Warnings(dummyLog, config, nowWib)
                    .filter { it.isOverdue }
                    .map { it.title }
            } else {
                if (!log.wakeUpDone) missing += "Bangun Pagi"
                if (!log.worshipDone) missing += "Beribadah"
                if (!log.exerciseDone) missing += "Berolahraga"
                if (!(log.mealBreakfastDone && log.mealLunchDone && log.mealDinnerDone)) {
                    missing += "Makan Sehat"
                }
                if (!log.studyDone) missing += "Gemar Belajar"
                if (!log.communityDone) missing += "Bermasyarakat"
                if (!log.sleepDone) missing += "Tidur Cepat"
                overdue += TimeAndPrayerUtils.computePendingG7Warnings(log, config, nowWib)
                    .filter { it.isOverdue }
                    .map { it.title }
            }

            StudentG7PendingSummary(
                student = stu,
                todayLog = log,
                completedCount = (log?.completedCount ?: 0L).toInt().coerceIn(0, 7),
                missingHabitNames = missing,
                overdueHabitNames = overdue.distinct()
            )
        }
            .filter { it.needsReminder }
            .sortedWith(
                compareBy<StudentG7PendingSummary> { it.completedCount }
                    .thenByDescending { it.overdueHabitNames.size }
                    .thenBy { it.student.className }
                    .thenBy { it.student.fullName }
            )
    }

    fun buildDefaultReminderTitle(isBroadcast: Boolean): String =
        if (isBroadcast) "Pengingat Harian G7KAIH"
        else "Pengingat Kegiatan G7KAIH Hari Ini"

    fun buildDefaultReminderBody(summary: StudentG7PendingSummary): String {
        val listText = summary.missingHabitNames.take(5).joinToString(", ")
        return if (summary.todayLog == null || summary.completedCount == 0) {
            "Halo ${summary.student.fullName}, kamu belum mengisi kegiatan G7KAIH hari ini. Segera catat kebiasaan baikmu ($listText) sebelum batas waktu berakhir."
        } else {
            "Halo ${summary.student.fullName}, progres G7KAIH hari ini baru ${summary.completedCount}/7. Kegiatan yang belum lengkap: $listText. Yuk segera dilengkapi!"
        }
    }

    fun buildDefaultBroadcastBody(): String =
        "Mohon segera mengisi dan melengkapi pencatatan kegiatan G7KAIH hari ini sesuai jadwal yang telah ditentukan."
}

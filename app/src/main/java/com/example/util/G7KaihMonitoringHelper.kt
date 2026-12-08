package com.example.util

import com.example.data.model.G7KaihLog
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole

enum class G7ExecutionFilter(val label: String) {
    SEMUA("Semua"),
    SUDAH("Sudah Melaksanakan"),
    BELUM("Belum Melaksanakan")
}

data class G7LogHabitBreakdown(
    val doneHabits: List<String>,
    val missingHabits: List<String>,
    val completedCount: Int,
    val hasAnyActivity: Boolean
)

data class G7StudentExecutionEntry(
    val student: UserAccount?,
    val studentName: String,
    val className: String,
    val nisn: String,
    val log: G7KaihLog?,
    val breakdown: G7LogHabitBreakdown,
    val overdueTitles: List<String>,
    val periodLogCount: Int = if (log != null) 1 else 0
) {
    val hasExecuted: Boolean get() = breakdown.hasAnyActivity
    val isCompleteAll7: Boolean get() = breakdown.completedCount >= 7
    val stableKey: String
        get() = student?.id?.takeIf { it.isNotBlank() }
            ?: log?.id?.takeIf { it.isNotBlank() }
            ?: "${className}_${studentName}_${nisn}"
}

data class G7MonitoringSummary(
    val totalStudents: Int,
    val executedRosterCount: Int,
    val completeRosterCount: Int,
    val partialRosterCount: Int,
    val notExecutedRosterCount: Int,
    val doneEntries: List<G7StudentExecutionEntry>,
    val notDoneEntries: List<G7StudentExecutionEntry>,
    val periodHistoryLogs: List<G7KaihLog>
)

object G7KaihMonitoringHelper {

    val ALL_HABIT_NAMES: List<String> = listOf(
        "Bangun Pagi",
        "Beribadah",
        "Berolahraga",
        "Makan Sehat",
        "Gemar Belajar",
        "Bermasyarakat",
        "Tidur Cepat"
    )

    fun analyzeLog(log: G7KaihLog): G7LogHabitBreakdown {
        val done = mutableListOf<String>()
        val missing = mutableListOf<String>()

        if (log.wakeUpDone) {
            done += "Bangun Pagi"
        } else {
            missing += "Bangun Pagi"
        }

        val prayersDoneCount = listOf(
            log.worshipSubuhTime,
            log.worshipDzuhurTime,
            log.worshipAsharTime,
            log.worshipMaghribTime,
            log.worshipIsyaTime
        ).count { it.isNotBlank() }
        val isIslam = log.religion.equals("Islam", ignoreCase = true)
        if (log.worshipDone) {
            done += "Beribadah"
        } else if (isIslam && prayersDoneCount > 0) {
            done += "Beribadah ($prayersDoneCount/5)"
            missing += "Beribadah (${5 - prayersDoneCount} shalat lagi)"
        } else {
            missing += "Beribadah"
        }

        if (log.exerciseDone) {
            done += "Berolahraga"
        } else {
            missing += "Berolahraga"
        }

        val mealsDoneCount = listOf(
            log.mealBreakfastDone,
            log.mealLunchDone,
            log.mealDinnerDone
        ).count { it }
        when {
            mealsDoneCount >= 3 -> done += "Makan Sehat"
            mealsDoneCount > 0 -> {
                done += "Makan Sehat ($mealsDoneCount/3)"
                missing += "Makan Sehat (${3 - mealsDoneCount}x lagi)"
            }
            else -> missing += "Makan Sehat"
        }

        if (log.studyDone) {
            done += "Gemar Belajar"
        } else {
            missing += "Gemar Belajar"
        }

        if (log.communityDone) {
            done += "Bermasyarakat"
        } else {
            missing += "Bermasyarakat"
        }

        if (log.sleepDone) {
            done += "Tidur Cepat"
        } else {
            missing += "Tidur Cepat"
        }

        val computed = TimeAndPrayerUtils.computeG7CompletedCount(
            wakeUpDone = log.wakeUpDone,
            worshipDone = log.worshipDone,
            exerciseDone = log.exerciseDone,
            mealBreakfastDone = log.mealBreakfastDone,
            mealLunchDone = log.mealLunchDone,
            mealDinnerDone = log.mealDinnerDone,
            studyDone = log.studyDone,
            communityDone = log.communityDone,
            sleepDone = log.sleepDone
        ).toInt()
        val completedCount = maxOf(log.completedCount.toInt(), computed).coerceIn(0, 7)

        val hasAny = completedCount > 0 ||
            log.wakeUpDone ||
            log.worshipDone ||
            log.exerciseDone ||
            mealsDoneCount > 0 ||
            log.studyDone ||
            log.communityDone ||
            log.sleepDone ||
            prayersDoneCount > 0 ||
            log.worshipGeneralTime.isNotBlank()

        return G7LogHabitBreakdown(
            doneHabits = done,
            missingHabits = missing,
            completedCount = completedCount,
            hasAnyActivity = hasAny
        )
    }

    private fun emptyBreakdown(): G7LogHabitBreakdown = G7LogHabitBreakdown(
        doneHabits = emptyList(),
        missingHabits = ALL_HABIT_NAMES,
        completedCount = 0,
        hasAnyActivity = false
    )

    private fun matchesStudent(log: G7KaihLog, student: UserAccount): Boolean {
        val byId = log.studentAccountId.isNotBlank() &&
            student.id.isNotBlank() &&
            log.studentAccountId == student.id
        val byEmail = log.studentEmail.isNotBlank() &&
            student.email.isNotBlank() &&
            log.studentEmail.equals(student.email, ignoreCase = true)
        return byId || byEmail
    }

    fun computeMonitoringSummary(
        students: List<UserAccount>,
        logs: List<G7KaihLog>,
        config: SchoolConfig?,
        selectedDate: String,
        selectedMonth: String,
        selectedClass: String,
        assignedClassFilter: String? = null,
        searchQuery: String = "",
        todayDateKey: String = TimeAndPrayerUtils.todayDateKeyWib(),
        nowWib: String = TimeAndPrayerUtils.currentTimeWib()
    ): G7MonitoringSummary {
        val query = searchQuery.trim()
        val effectiveClassFilter = assignedClassFilter?.takeIf { it.isNotBlank() } ?: selectedClass

        val matchingStudents = students
            .filter { it.role == UserRole.SISWA.name && it.active }
            .filter { effectiveClassFilter.isBlank() || it.className.equals(effectiveClassFilter, ignoreCase = true) }
            .filter { stu ->
                query.isBlank() ||
                    stu.fullName.contains(query, ignoreCase = true) ||
                    stu.className.contains(query, ignoreCase = true) ||
                    stu.identityNumber.contains(query, ignoreCase = true)
            }

        val matchingLogs = logs.filter { log ->
            (assignedClassFilter.isNullOrBlank() || log.className.equals(assignedClassFilter, ignoreCase = true)) &&
                (selectedDate.isBlank() || log.dateKey == selectedDate) &&
                (selectedMonth.isBlank() || log.monthKey == selectedMonth) &&
                (effectiveClassFilter.isBlank() || log.className.equals(effectiveClassFilter, ignoreCase = true)) &&
                (query.isBlank() ||
                    log.studentName.contains(query, ignoreCase = true) ||
                    log.className.contains(query, ignoreCase = true))
        }

        val doneRoster = mutableListOf<G7StudentExecutionEntry>()
        val notDoneRoster = mutableListOf<G7StudentExecutionEntry>()
        val matchedLogIds = mutableSetOf<String>()

        if (selectedDate.isNotBlank()) {
            val isPastDate = selectedDate < todayDateKey
            matchingStudents.forEach { stu ->
                val studentLogs = matchingLogs.filter { matchesStudent(it, stu) }
                studentLogs.forEach { if (it.id.isNotBlank()) matchedLogIds += it.id }

                val bestLog = studentLogs.maxWithOrNull(
                    compareBy<G7KaihLog> { analyzeLog(it).completedCount }
                        .thenBy { analyzeLog(it).doneHabits.size }
                )
                val breakdown = bestLog?.let { analyzeLog(it) } ?: emptyBreakdown()
                val targetLogForWarnings = bestLog ?: G7KaihLog(
                    studentAccountId = stu.id,
                    studentName = stu.fullName,
                    studentEmail = stu.email.lowercase(),
                    className = stu.className,
                    religion = stu.religion.ifBlank { "Islam" },
                    dateKey = selectedDate,
                    monthKey = selectedDate.take(7)
                )
                val overdue = TimeAndPrayerUtils.computePendingG7Warnings(
                    log = targetLogForWarnings,
                    config = config,
                    nowWib = nowWib,
                    isPastDate = isPastDate
                ).filter { it.isOverdue }.map { it.title }.distinct()

                val entry = G7StudentExecutionEntry(
                    student = stu,
                    studentName = stu.fullName,
                    className = stu.className,
                    nisn = stu.identityNumber,
                    log = bestLog,
                    breakdown = breakdown,
                    overdueTitles = overdue,
                    periodLogCount = if (breakdown.hasAnyActivity) 1 else 0
                )
                if (entry.hasExecuted) {
                    doneRoster += entry
                } else {
                    notDoneRoster += entry
                }
            }
        } else {
            val checkOverdueToday = selectedMonth.isBlank() || selectedMonth == todayDateKey.take(7)
            matchingStudents.forEach { stu ->
                val studentLogs = matchingLogs.filter { matchesStudent(it, stu) }
                studentLogs.forEach { if (it.id.isNotBlank()) matchedLogIds += it.id }
                val activeLogs = studentLogs
                    .filter { analyzeLog(it).hasAnyActivity }
                    .sortedWith(
                        compareByDescending<G7KaihLog> { it.dateKey }
                            .thenByDescending { analyzeLog(it).completedCount }
                    )
                val latestLog = activeLogs.firstOrNull()
                val breakdown = latestLog?.let { analyzeLog(it) } ?: emptyBreakdown()
                val overdue = if (!checkOverdueToday) {
                    emptyList()
                } else {
                    val todayLog = studentLogs.firstOrNull { it.dateKey == todayDateKey } ?: G7KaihLog(
                        studentAccountId = stu.id,
                        studentName = stu.fullName,
                        studentEmail = stu.email.lowercase(),
                        className = stu.className,
                        religion = stu.religion.ifBlank { "Islam" },
                        dateKey = todayDateKey,
                        monthKey = todayDateKey.take(7)
                    )
                    TimeAndPrayerUtils.computePendingG7Warnings(
                        log = todayLog,
                        config = config,
                        nowWib = nowWib,
                        isPastDate = false
                    ).filter { it.isOverdue }.map { it.title }.distinct()
                }

                val entry = G7StudentExecutionEntry(
                    student = stu,
                    studentName = stu.fullName,
                    className = stu.className,
                    nisn = stu.identityNumber,
                    log = latestLog,
                    breakdown = breakdown,
                    overdueTitles = overdue,
                    periodLogCount = activeLogs.size
                )
                if (entry.hasExecuted) {
                    doneRoster += entry
                } else {
                    notDoneRoster += entry
                }
            }
        }

        // Preserve any historical/active logs whose student account isn't in active roster
        val orphanDoneEntries = if (selectedDate.isNotBlank()) {
            matchingLogs
                .filter { log ->
                    (log.id.isBlank() || log.id !in matchedLogIds) &&
                        matchingStudents.none { matchesStudent(log, it) }
                }
                .mapNotNull { log ->
                    val breakdown = analyzeLog(log)
                    if (!breakdown.hasAnyActivity) null
                    else {
                        G7StudentExecutionEntry(
                            student = null,
                            studentName = log.studentName,
                            className = log.className,
                            nisn = "",
                            log = log,
                            breakdown = breakdown,
                            overdueTitles = emptyList(),
                            periodLogCount = 1
                        )
                    }
                }
        } else {
            emptyList()
        }

        val sortedDone = (doneRoster + orphanDoneEntries).sortedWith(
            compareByDescending<G7StudentExecutionEntry> { it.breakdown.completedCount }
                .thenByDescending { it.breakdown.doneHabits.size }
                .thenBy { it.className }
                .thenBy { it.studentName }
        )

        val sortedNotDone = notDoneRoster.sortedWith(
            compareByDescending<G7StudentExecutionEntry> { it.overdueTitles.size }
                .thenBy { it.className }
                .thenBy { it.studentName }
        )

        val activeHistoryLogs = matchingLogs
            .filter { analyzeLog(it).hasAnyActivity }
            .sortedWith(
                compareByDescending<G7KaihLog> { it.dateKey }
                    .thenByDescending { analyzeLog(it).completedCount }
                    .thenBy { it.className }
                    .thenBy { it.studentName }
            )

        val completeCount = doneRoster.count { it.isCompleteAll7 }
        val executedRosterCount = doneRoster.size

        return G7MonitoringSummary(
            totalStudents = matchingStudents.size,
            executedRosterCount = executedRosterCount,
            completeRosterCount = completeCount,
            partialRosterCount = (executedRosterCount - completeCount).coerceAtLeast(0),
            notExecutedRosterCount = notDoneRoster.size,
            doneEntries = sortedDone,
            notDoneEntries = sortedNotDone,
            periodHistoryLogs = activeHistoryLogs
        )
    }
}

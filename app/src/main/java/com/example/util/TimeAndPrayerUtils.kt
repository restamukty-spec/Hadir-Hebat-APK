package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object TimeAndPrayerUtils {
    private val wibZone: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    private val localeId = Locale("id", "ID")

    fun todayDateKeyWib(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = wibZone
        return fmt.format(Date())
    }

    fun currentMonthKeyWib(): String {
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
        fmt.timeZone = wibZone
        return fmt.format(Date())
    }

    fun recentMonthKeysWib(count: Int = 6): List<String> {
        val safeCount = count.coerceIn(1, 24)
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = wibZone }
        val cal = java.util.Calendar.getInstance(wibZone)
        return (0 until safeCount).map {
            val key = fmt.format(cal.time)
            cal.add(java.util.Calendar.MONTH, -1)
            key
        }
    }

    fun currentTimeWib(): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        fmt.timeZone = wibZone
        return fmt.format(Date())
    }

    fun formatReadableDate(dateKey: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(dateKey) ?: return dateKey
            val out = SimpleDateFormat("EEEE, d MMM yyyy", localeId)
            out.format(date)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun formatReadableMonth(monthKey: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(monthKey) ?: return monthKey
            val out = SimpleDateFormat("MMMM yyyy", localeId)
            out.format(date)
        } catch (_: Exception) {
            monthKey
        }
    }

    fun toMinutesOfDay(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun normalizeTimeHhMm(raw: String): String? {
        val cleaned = raw.trim().replace('.', ':')
        val parts = cleaned.split(":")
        if (parts.size != 2) return null
        val h = parts[0].trim().toIntOrNull() ?: return null
        val m = parts[1].trim().toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return "%02d:%02d".format(Locale.US, h, m)
    }

    // G7KAIH Time Constants (in minutes of day WIB)
    const val WAKEUP_START_MINS = 4 * 60          // 04:00
    const val WAKEUP_END_MINS = 5 * 60 + 30       // 05:30
    const val BREAKFAST_START_MINS = 6 * 60       // 06:00
    const val BREAKFAST_END_MINS = 10 * 60        // 10:00
    const val LUNCH_START_MINS = 11 * 60          // 11:00
    const val LUNCH_END_MINS = 15 * 60            // 15:00
    const val DINNER_START_MINS = 17 * 60         // 17:00
    const val DINNER_END_MINS = 19 * 60           // 19:00
    const val SLEEP_START_MINS = 20 * 60          // 20:00
    const val SLEEP_END_MINS = 22 * 60            // 22:00

    // Presensi Kehadiran Datang & Pulang Constants (in minutes of day WIB)
    const val ATTENDANCE_CHECKIN_START_MINS = 6 * 60         // 06:00
    const val ATTENDANCE_CHECKIN_END_MINS = 7 * 60 + 15      // 07:15
    const val ATTENDANCE_CHECKOUT_START_MINS = 13 * 60 + 30  // 13:30
    const val ATTENDANCE_CHECKOUT_END_MINS = 16 * 60 + 30    // 16:30

    enum class MealSlot(val label: String, val startMins: Int, val endMins: Int, val windowLabel: String) {
        BREAKFAST("Sarapan Pagi", BREAKFAST_START_MINS, BREAKFAST_END_MINS, "06:00–10:00 WIB"),
        LUNCH("Makan Siang", LUNCH_START_MINS, LUNCH_END_MINS, "11:00–15:00 WIB"),
        DINNER("Makan Malam", DINNER_START_MINS, DINNER_END_MINS, "17:00–19:00 WIB")
    }

    enum class TimeWindowStatus {
        NOT_YET_OPEN,
        OPEN,
        EXPIRED
    }

    fun windowStatus(nowWib: String, startMins: Int, endMins: Int): TimeWindowStatus {
        val mins = toMinutesOfDay(nowWib) ?: return TimeWindowStatus.OPEN
        return when {
            mins < startMins -> TimeWindowStatus.NOT_YET_OPEN
            mins > endMins -> TimeWindowStatus.EXPIRED
            else -> TimeWindowStatus.OPEN
        }
    }

    fun wakeUpRange(config: com.example.data.model.SchoolConfig?): Pair<Int, Int> {
        val start = config?.wakeUpStartTime?.let { toMinutesOfDay(it) } ?: WAKEUP_START_MINS
        val end = config?.wakeUpEndTime?.let { toMinutesOfDay(it) } ?: WAKEUP_END_MINS
        return if (end >= start) start to end else start to WAKEUP_END_MINS
    }

    fun exerciseRange(config: com.example.data.model.SchoolConfig?): Pair<Int, Int> {
        val start = config?.exerciseStartTime?.let { toMinutesOfDay(it) } ?: (5 * 60 + 30)
        val end = config?.exerciseEndTime?.let { toMinutesOfDay(it) } ?: (7 * 60)
        return if (end >= start) start to end else start to (22 * 60)
    }

    fun mealRange(slot: MealSlot, config: com.example.data.model.SchoolConfig?): Pair<Int, Int> {
        val (rawStart, rawEnd) = when (slot) {
            MealSlot.BREAKFAST -> (config?.breakfastStartTime to config?.breakfastEndTime)
            MealSlot.LUNCH -> (config?.lunchStartTime to config?.lunchEndTime)
            MealSlot.DINNER -> (config?.dinnerStartTime to config?.dinnerEndTime)
        }
        val start = rawStart?.let { toMinutesOfDay(it) } ?: slot.startMins
        val end = rawEnd?.let { toMinutesOfDay(it) } ?: slot.endMins
        return if (end >= start) start to end else start to slot.endMins
    }

    fun studyRange(config: com.example.data.model.SchoolConfig?): Pair<Int, Int> {
        val start = config?.studyStartTime?.let { toMinutesOfDay(it) } ?: (19 * 60)
        val end = config?.studyEndTime?.let { toMinutesOfDay(it) } ?: (21 * 60)
        return if (end >= start) start to end else start to (22 * 60)
    }

    fun sleepRange(config: com.example.data.model.SchoolConfig?): Pair<Int, Int> {
        val start = config?.sleepStartTime?.let { toMinutesOfDay(it) } ?: SLEEP_START_MINS
        val end = config?.sleepEndTime?.let { toMinutesOfDay(it) } ?: SLEEP_END_MINS
        return if (end >= start) start to end else start to SLEEP_END_MINS
    }

    fun attendanceCheckInRange(config: com.example.data.model.SchoolConfig?): Pair<Int, Int> {
        val start = config?.attendanceCheckInStartTime?.let { toMinutesOfDay(it) } ?: ATTENDANCE_CHECKIN_START_MINS
        val end = config?.attendanceCheckInEndTime?.let { toMinutesOfDay(it) } ?: ATTENDANCE_CHECKIN_END_MINS
        return if (end >= start) start to end else start to ATTENDANCE_CHECKIN_END_MINS
    }

    fun attendanceCheckOutRange(config: com.example.data.model.SchoolConfig?): Pair<Int, Int> {
        val start = config?.attendanceCheckOutStartTime?.let { toMinutesOfDay(it) } ?: ATTENDANCE_CHECKOUT_START_MINS
        val end = config?.attendanceCheckOutEndTime?.let { toMinutesOfDay(it) } ?: ATTENDANCE_CHECKOUT_END_MINS
        return if (end >= start) start to end else start to ATTENDANCE_CHECKOUT_END_MINS
    }

    fun formatMinutesHhMm(minutes: Int): String {
        val safe = minutes.coerceIn(0, 23 * 60 + 59)
        return "%02d:%02d".format(Locale.US, safe / 60, safe % 60)
    }

    fun formatRangeLabel(startMins: Int, endMins: Int): String =
        "%02d:%02d–%02d:%02d WIB".format(Locale.US, startMins / 60, startMins % 60, endMins / 60, endMins % 60)

    fun suggestedAttendanceDirection(
        nowWib: String = currentTimeWib(),
        config: com.example.data.model.SchoolConfig? = null
    ): com.example.data.model.AttendanceDirection {
        val nowMins = toMinutesOfDay(nowWib) ?: return com.example.data.model.AttendanceDirection.DATANG
        val (outStart, _) = attendanceCheckOutRange(config)
        return if (nowMins >= outStart) {
            com.example.data.model.AttendanceDirection.PULANG
        } else {
            com.example.data.model.AttendanceDirection.DATANG
        }
    }

    data class AttendanceWindowEvaluation(
        val direction: com.example.data.model.AttendanceDirection,
        val status: TimeWindowStatus,
        val allowedToScan: Boolean,
        val punctualityLabel: String,
        val rangeLabel: String,
        val detailMessage: String
    )

    fun evaluateAttendanceWindow(
        direction: com.example.data.model.AttendanceDirection,
        nowWib: String = currentTimeWib(),
        config: com.example.data.model.SchoolConfig? = null
    ): AttendanceWindowEvaluation {
        val (start, end) = when (direction) {
            com.example.data.model.AttendanceDirection.DATANG -> attendanceCheckInRange(config)
            com.example.data.model.AttendanceDirection.PULANG -> attendanceCheckOutRange(config)
        }
        val rangeLabel = formatRangeLabel(start, end)
        val status = windowStatus(nowWib, start, end)
        val locked = config?.attendanceTimeLocked ?: false
        return when (direction) {
            com.example.data.model.AttendanceDirection.DATANG -> when (status) {
                TimeWindowStatus.OPEN -> AttendanceWindowEvaluation(
                    direction = direction,
                    status = status,
                    allowedToScan = true,
                    punctualityLabel = "Tepat Waktu",
                    rangeLabel = rangeLabel,
                    detailMessage = "Jam presensi datang sedang berlangsung ($rangeLabel)."
                )
                TimeWindowStatus.NOT_YET_OPEN -> if (locked) {
                    AttendanceWindowEvaluation(
                        direction = direction,
                        status = status,
                        allowedToScan = false,
                        punctualityLabel = "Belum Dibuka",
                        rangeLabel = rangeLabel,
                        detailMessage = "Presensi datang terkunci dan baru dibuka pukul ${formatMinutesHhMm(start)} WIB."
                    )
                } else {
                    AttendanceWindowEvaluation(
                        direction = direction,
                        status = status,
                        allowedToScan = true,
                        punctualityLabel = "Lebih Awal",
                        rangeLabel = rangeLabel,
                        detailMessage = "Presensi datang lebih awal (jadwal normal $rangeLabel)."
                    )
                }
                TimeWindowStatus.EXPIRED -> if (locked) {
                    AttendanceWindowEvaluation(
                        direction = direction,
                        status = status,
                        allowedToScan = false,
                        punctualityLabel = "Ditutup",
                        rangeLabel = rangeLabel,
                        detailMessage = "Jam presensi datang ($rangeLabel) sudah ditutup oleh penguncian waktu."
                    )
                } else {
                    AttendanceWindowEvaluation(
                        direction = direction,
                        status = status,
                        allowedToScan = true,
                        punctualityLabel = "Terlambat",
                        rangeLabel = rangeLabel,
                        detailMessage = "Melewati batas $rangeLabel — dicatat sebagai Datang Terlambat."
                    )
                }
            }
            com.example.data.model.AttendanceDirection.PULANG -> when (status) {
                TimeWindowStatus.OPEN -> AttendanceWindowEvaluation(
                    direction = direction,
                    status = status,
                    allowedToScan = true,
                    punctualityLabel = "Sesuai Jadwal",
                    rangeLabel = rangeLabel,
                    detailMessage = "Jam presensi pulang sedang berlangsung ($rangeLabel)."
                )
                TimeWindowStatus.NOT_YET_OPEN -> if (locked) {
                    AttendanceWindowEvaluation(
                        direction = direction,
                        status = status,
                        allowedToScan = false,
                        punctualityLabel = "Belum Dibuka",
                        rangeLabel = rangeLabel,
                        detailMessage = "Presensi pulang terkunci dan baru dibuka pukul ${formatMinutesHhMm(start)} WIB."
                    )
                } else {
                    AttendanceWindowEvaluation(
                        direction = direction,
                        status = status,
                        allowedToScan = true,
                        punctualityLabel = "Pulang Cepat",
                        rangeLabel = rangeLabel,
                        detailMessage = "Pulang sebelum jadwal ($rangeLabel) — dicatat sebagai Pulang Cepat."
                    )
                }
                TimeWindowStatus.EXPIRED -> if (locked) {
                    AttendanceWindowEvaluation(
                        direction = direction,
                        status = status,
                        allowedToScan = false,
                        punctualityLabel = "Ditutup",
                        rangeLabel = rangeLabel,
                        detailMessage = "Jam presensi pulang ($rangeLabel) sudah ditutup oleh penguncian waktu."
                    )
                } else {
                    AttendanceWindowEvaluation(
                        direction = direction,
                        status = status,
                        allowedToScan = true,
                        punctualityLabel = "Di Luar Jam",
                        rangeLabel = rangeLabel,
                        detailMessage = "Melewati jadwal pulang ($rangeLabel) — tetap dicatat."
                    )
                }
            }
        }
    }

    fun isSchoolDzuhurDayWib(dateKey: String = todayDateKeyWib()): Boolean {
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = wibZone }
            val parsed = fmt.parse(dateKey.trim()) ?: return true
            val cal = java.util.Calendar.getInstance(wibZone).apply { time = parsed }
            val day = cal.get(java.util.Calendar.DAY_OF_WEEK)
            day in java.util.Calendar.MONDAY..java.util.Calendar.FRIDAY
        } catch (_: Exception) {
            true
        }
    }

    fun isDzuhurAutoAttendanceActive(
        dateKey: String = todayDateKeyWib(),
        config: com.example.data.model.SchoolConfig? = null
    ): Boolean {
        val enabled = config?.dzuhurAttendanceEnabled ?: true
        return enabled && isSchoolDzuhurDayWib(dateKey)
    }

    fun isStudentManualDzuhurAllowed(
        dateKey: String = todayDateKeyWib(),
        config: com.example.data.model.SchoolConfig? = null
    ): Boolean = !isDzuhurAutoAttendanceActive(dateKey, config)

    data class DzuhurWindowEvaluation(
        val featureEnabled: Boolean,
        val isSchoolDay: Boolean,
        val allowedToScan: Boolean,
        val scheduledTimeWib: String,
        val onTime: Boolean,
        val punctualityLabel: String,
        val detailMessage: String
    )

    fun evaluateDzuhurAttendanceWindow(
        nowWib: String = currentTimeWib(),
        config: com.example.data.model.SchoolConfig? = null,
        dateKey: String = todayDateKeyWib()
    ): DzuhurWindowEvaluation {
        val featureEnabled = config?.dzuhurAttendanceEnabled ?: true
        val isSchoolDay = isSchoolDzuhurDayWib(dateKey)
        val sched = config?.dzuhurTime?.ifBlank { "11:32" } ?: "11:32"
        val schedMins = toMinutesOfDay(sched) ?: (11 * 60 + 32)
        val nowMins = toMinutesOfDay(nowWib) ?: schedMins
        val onTime = isPrayerOnTime(nowWib, sched)

        if (!featureEnabled) {
            return DzuhurWindowEvaluation(
                featureEnabled = false,
                isSchoolDay = isSchoolDay,
                allowedToScan = false,
                scheduledTimeWib = sched,
                onTime = false,
                punctualityLabel = "Fitur Nonaktif",
                detailMessage = "Presensi Shalat Dzuhur di sekolah dinonaktifkan Admin. Siswa mencatat Shalat Dzuhur secara manual di G7KAIH."
            )
        }
        if (!isSchoolDay) {
            return DzuhurWindowEvaluation(
                featureEnabled = true,
                isSchoolDay = false,
                allowedToScan = false,
                scheduledTimeWib = sched,
                onTime = false,
                punctualityLabel = "Akhir Pekan",
                detailMessage = "Hari Sabtu & Minggu tidak ada presensi Shalat Dzuhur di sekolah — siswa mencatat langsung secara manual di G7KAIH."
            )
        }

        val label = when {
            onTime -> "Tepat Waktu"
            nowMins < schedMins - 5 -> "Sebelum Waktu Dzuhur"
            else -> "Terlambat"
        }
        val detail = "Jadwal Dzuhur $sched WIB (Senin–Jumat). Hasil pindai otomatis mengisi kegiatan G7KAIH Beribadah siswa."
        return DzuhurWindowEvaluation(
            featureEnabled = true,
            isSchoolDay = true,
            allowedToScan = true,
            scheduledTimeWib = sched,
            onTime = onTime,
            punctualityLabel = label,
            detailMessage = detail
        )
    }

    data class AttendancePunctualityResult(
        val label: String,
        val isIssue: Boolean,
        val detail: String
    )

    fun evaluateCheckInPunctuality(
        checkInTimeWib: String,
        config: com.example.data.model.SchoolConfig? = null
    ): AttendancePunctualityResult? {
        val mins = toMinutesOfDay(checkInTimeWib) ?: return null
        val (start, end) = attendanceCheckInRange(config)
        val rangeLabel = formatRangeLabel(start, end)
        return when {
            mins > end -> AttendancePunctualityResult(
                label = "Terlambat",
                isIssue = true,
                detail = "Datang pukul ${checkInTimeWib.trim()} WIB (batas ${formatMinutesHhMm(end)} WIB)"
            )
            mins < start -> AttendancePunctualityResult(
                label = "Lebih Awal",
                isIssue = false,
                detail = "Datang lebih awal dari jadwal ($rangeLabel)"
            )
            else -> AttendancePunctualityResult(
                label = "Tepat Waktu",
                isIssue = false,
                detail = "Datang sesuai jadwal ($rangeLabel)"
            )
        }
    }

    fun evaluateCheckOutPunctuality(
        checkOutTimeWib: String,
        config: com.example.data.model.SchoolConfig? = null
    ): AttendancePunctualityResult? {
        val mins = toMinutesOfDay(checkOutTimeWib) ?: return null
        val (start, end) = attendanceCheckOutRange(config)
        val rangeLabel = formatRangeLabel(start, end)
        return when {
            mins < start -> AttendancePunctualityResult(
                label = "Pulang Cepat",
                isIssue = true,
                detail = "Pulang pukul ${checkOutTimeWib.trim()} WIB (jadwal ${formatMinutesHhMm(start)} WIB)"
            )
            mins > end -> AttendancePunctualityResult(
                label = "Melewati Jadwal",
                isIssue = false,
                detail = "Pulang melewati batas jadwal ($rangeLabel)"
            )
            else -> AttendancePunctualityResult(
                label = "Tepat Waktu",
                isIssue = false,
                detail = "Pulang sesuai jadwal ($rangeLabel)"
            )
        }
    }

    fun attendanceRemarkSummary(
        record: com.example.data.model.AttendanceRecord,
        config: com.example.data.model.SchoolConfig? = null
    ): String {
        if (record.statusEnum() != com.example.data.model.AttendanceStatus.HADIR) {
            return record.statusEnum().label
        }
        val inEval = evaluateCheckInPunctuality(record.checkInTimeWib, config)
        val outEval = evaluateCheckOutPunctuality(record.checkOutTimeWib, config)
        val parts = buildList {
            if (inEval != null) {
                add(if (inEval.isIssue) inEval.label else "Datang ${inEval.label}")
            }
            if (outEval != null) {
                add(if (outEval.isIssue) outEval.label else "Pulang ${outEval.label}")
            }
            if (record.dzuhurTimeWib.isNotBlank()) {
                add(if (record.dzuhurOnTime) "Dzuhur Tepat Waktu" else "Dzuhur Terlambat")
            }
        }
        return if (parts.isEmpty()) "Tercatat" else parts.joinToString(" • ")
    }

    fun wakeUpWindowStatus(
        nowWib: String = currentTimeWib(),
        config: com.example.data.model.SchoolConfig? = null
    ): TimeWindowStatus {
        if (config != null && !config.wakeUpTimeLocked) return TimeWindowStatus.OPEN
        val (start, end) = wakeUpRange(config)
        return windowStatus(nowWib, start, end)
    }

    fun exerciseWindowStatus(
        nowWib: String = currentTimeWib(),
        config: com.example.data.model.SchoolConfig? = null
    ): TimeWindowStatus {
        if (config == null || config.exerciseFreeTime) return TimeWindowStatus.OPEN
        val (start, end) = exerciseRange(config)
        return windowStatus(nowWib, start, end)
    }

    fun mealWindowStatus(
        slot: MealSlot,
        nowWib: String = currentTimeWib(),
        config: com.example.data.model.SchoolConfig? = null
    ): TimeWindowStatus {
        if (config != null && !config.mealTimeLocked) return TimeWindowStatus.OPEN
        val (start, end) = mealRange(slot, config)
        return windowStatus(nowWib, start, end)
    }

    fun studyWindowStatus(
        nowWib: String = currentTimeWib(),
        config: com.example.data.model.SchoolConfig? = null
    ): TimeWindowStatus {
        if (config == null || !config.studyTimeLocked) return TimeWindowStatus.OPEN
        val (start, end) = studyRange(config)
        return windowStatus(nowWib, start, end)
    }

    fun sleepWindowStatus(
        nowWib: String = currentTimeWib(),
        config: com.example.data.model.SchoolConfig? = null
    ): TimeWindowStatus {
        if (config != null && !config.sleepTimeLocked) return TimeWindowStatus.OPEN
        val (start, end) = sleepRange(config)
        return windowStatus(nowWib, start, end)
    }

    /**
     * Bangun pagi sesuai jadwal Admin (default 04:00 - 05:30 WIB).
     */
    fun isWakeUpValidStart(
        timeWib: String,
        config: com.example.data.model.SchoolConfig? = null
    ): Boolean {
        val mins = toMinutesOfDay(timeWib) ?: return false
        if (config != null && !config.wakeUpTimeLocked) return true
        val (start, _) = wakeUpRange(config)
        return mins >= start
    }

    fun isWakeUpOnTime(
        timeWib: String,
        config: com.example.data.model.SchoolConfig? = null
    ): Boolean {
        val mins = toMinutesOfDay(timeWib) ?: return false
        val (start, end) = wakeUpRange(config)
        return mins in start..end
    }

    fun isExerciseOnSchedule(
        timeWib: String,
        config: com.example.data.model.SchoolConfig? = null
    ): Boolean {
        val mins = toMinutesOfDay(timeWib) ?: return false
        if (config == null || config.exerciseFreeTime) return true
        val (start, end) = exerciseRange(config)
        return mins in start..end
    }

    /**
     * Gemar belajar bebas waktu kecuali jika dikunci oleh Admin.
     */
    fun isStudyOnSchedule(
        timeWib: String,
        config: com.example.data.model.SchoolConfig? = null
    ): Boolean {
        val mins = toMinutesOfDay(timeWib) ?: return false
        if (config == null || !config.studyTimeLocked) return true
        val (start, end) = studyRange(config)
        return mins in start..end
    }

    /**
     * Tidur cepat sesuai jadwal Admin (default 20:00 - 22:00 WIB).
     */
    fun isSleepOnTime(
        timeWib: String,
        config: com.example.data.model.SchoolConfig? = null
    ): Boolean {
        val mins = toMinutesOfDay(timeWib) ?: return false
        val (start, end) = sleepRange(config)
        return mins in start..end
    }

    /**
     * Evaluates if a logged Islamic prayer time is within the on-time window
     * [scheduledTime - 5 mins, scheduledTime + 60 mins].
     */
    fun isPrayerOnTime(loggedWib: String, scheduledWib: String): Boolean {
        val logged = toMinutesOfDay(loggedWib) ?: return false
        val sched = toMinutesOfDay(scheduledWib) ?: return false
        return logged in (sched - 5)..(sched + 60)
    }

    fun computeG7CompletedCount(
        wakeUpDone: Boolean,
        worshipDone: Boolean,
        exerciseDone: Boolean,
        mealBreakfastDone: Boolean,
        mealLunchDone: Boolean,
        mealDinnerDone: Boolean,
        studyDone: Boolean,
        communityDone: Boolean,
        sleepDone: Boolean
    ): Long {
        var count = 0L
        if (wakeUpDone) count++
        if (worshipDone) count++
        if (exerciseDone) count++
        if (mealBreakfastDone && mealLunchDone && mealDinnerDone) count++
        if (studyDone) count++
        if (communityDone) count++
        if (sleepDone) count++
        return count
    }

    fun expandDateRange(startDate: String, endDate: String, maxDays: Int = 7): List<String> {
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = wibZone }
            val start = fmt.parse(startDate) ?: return listOf(startDate)
            val end = fmt.parse(endDate) ?: return listOf(startDate)
            if (end.before(start)) return listOf(startDate)

            val cal = java.util.Calendar.getInstance(wibZone).apply { time = start }
            val result = mutableListOf<String>()
            while (!cal.time.after(end) && result.size < maxDays) {
                result.add(fmt.format(cal.time))
                cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
            }
            result.ifEmpty { listOf(startDate) }
        } catch (_: Exception) {
            listOf(startDate)
        }
    }

    data class G7HabitWarning(
        val habitNumber: Int,
        val title: String,
        val detail: String,
        val isOverdue: Boolean
    )

    data class StudentG7Alert(
        val student: com.example.data.model.UserAccount,
        val dateKey: String,
        val overdueWarnings: List<G7HabitWarning>
    )

    fun computePendingG7Warnings(
        log: com.example.data.model.G7KaihLog,
        config: com.example.data.model.SchoolConfig?,
        nowWib: String = currentTimeWib(),
        isPastDate: Boolean = false
    ): List<G7HabitWarning> {
        val nowMins = toMinutesOfDay(nowWib) ?: (12 * 60)
        val warnings = mutableListOf<G7HabitWarning>()

        // 1. Bangun Pagi
        val (wakeStart, wakeEnd) = wakeUpRange(config)
        val wakeLocked = config?.wakeUpTimeLocked ?: true
        val wakeLabel = formatRangeLabel(wakeStart, wakeEnd)
        if (!log.wakeUpDone && (isPastDate || nowMins >= wakeStart)) {
            val expired = isPastDate || (wakeLocked && nowMins > wakeEnd)
            warnings += G7HabitWarning(
                habitNumber = 1,
                title = if (expired) "Bangun Pagi Terlewat ($wakeLabel)" else "Bangun Pagi Belum Dicatat",
                detail = if (expired) {
                    "Melewati batas waktu $wakeLabel. Tidak bisa dicatat lagi hari ini, lanjutkan besok hari."
                } else if (wakeLocked) {
                    "Segera catat pada rentang $wakeLabel."
                } else {
                    "Penguncian waktu tidak aktif — segera catat bangun pagi hari ini."
                },
                isOverdue = expired
            )
        }

        // 2. Beribadah
        if (log.religion.equals("Islam", ignoreCase = true)) {
            val prayers = listOf(
                Triple("Subuh", config?.subuhTime ?: "04:05", log.worshipSubuhTime),
                Triple("Dzuhur", config?.dzuhurTime ?: "11:32", log.worshipDzuhurTime),
                Triple("Ashar", config?.asharTime ?: "14:54", log.worshipAsharTime),
                Triple("Maghrib", config?.maghribTime ?: "17:38", log.worshipMaghribTime),
                Triple("Isya", config?.isyaTime ?: "18:50", log.worshipIsyaTime)
            )
            val missingPrayers = prayers.filter { (_, sched, logged) ->
                val schedMins = toMinutesOfDay(sched) ?: 0
                logged.isBlank() && (isPastDate || nowMins >= schedMins)
            }
            if (missingPrayers.isNotEmpty()) {
                val anyOverdue = isPastDate || missingPrayers.any { (_, sched, _) ->
                    val schedMins = toMinutesOfDay(sched) ?: 0
                    nowMins > (schedMins + 60)
                }
                val autoDzuhur = isDzuhurAutoAttendanceActive(log.dateKey, config)
                val names = missingPrayers.joinToString(", ") { (name, sched, _) ->
                    if (name == "Dzuhur" && autoDzuhur) "$name ($sched • Presensi Sekolah)"
                    else "$name ($sched)"
                }
                warnings += G7HabitWarning(
                    habitNumber = 2,
                    title = "Shalat Wajib Belum Dicatat",
                    detail = "Waktu shalat sudah masuk: $names.",
                    isOverdue = anyOverdue
                )
            }
        } else if (!log.worshipDone && (isPastDate || nowMins >= 18 * 60)) {
            warnings += G7HabitWarning(
                habitNumber = 2,
                title = "Beribadah Belum Dicatat",
                detail = "Catat ibadah harian sesuai keyakinan hari ini.",
                isOverdue = isPastDate || nowMins >= SLEEP_END_MINS
            )
        }

        // 3. Berolahraga
        val exerciseFree = config?.exerciseFreeTime ?: true
        val (exStart, exEnd) = exerciseRange(config)
        val exLabel = formatRangeLabel(exStart, exEnd)
        if (!log.exerciseDone && (isPastDate || (!exerciseFree && nowMins >= exStart) || (exerciseFree && nowMins >= SLEEP_START_MINS))) {
            val expired = isPastDate || (!exerciseFree && nowMins > exEnd) || (exerciseFree && nowMins > SLEEP_END_MINS)
            warnings += G7HabitWarning(
                habitNumber = 3,
                title = if (!exerciseFree && expired) "Berolahraga Terlewat ($exLabel)" else "Berolahraga Belum Dicatat",
                detail = if (exerciseFree) {
                    "Waktu olahraga bebas — segera tandai sebelum hari berakhir."
                } else if (expired) {
                    "Melewati jadwal olahraga $exLabel."
                } else {
                    "Jadwal olahraga berlangsung pada $exLabel."
                },
                isOverdue = expired
            )
        }

        // 4. Makan Sehat & Bergizi
        val mealLocked = config?.mealTimeLocked ?: true
        MealSlot.entries.forEach { slot ->
            val done = when (slot) {
                MealSlot.BREAKFAST -> log.mealBreakfastDone
                MealSlot.LUNCH -> log.mealLunchDone
                MealSlot.DINNER -> log.mealDinnerDone
            }
            val (slotStart, slotEnd) = mealRange(slot, config)
            val slotLabel = formatRangeLabel(slotStart, slotEnd)
            if (!done && (isPastDate || nowMins >= slotStart)) {
                val expired = isPastDate || (mealLocked && nowMins > slotEnd)
                warnings += G7HabitWarning(
                    habitNumber = 4,
                    title = if (expired) "${slot.label} Terlewat ($slotLabel)" else "${slot.label} Belum Dicatat",
                    detail = if (expired) {
                        "Melewati batas $slotLabel. Tidak dapat dicatat lagi hari ini, lanjutkan besok hari."
                    } else if (mealLocked) {
                        "Jadwal ${slot.label.lowercase()} sedang berlangsung ($slotLabel)."
                    } else {
                        "Penguncian waktu tidak aktif — segera catat ${slot.label.lowercase()} hari ini."
                    },
                    isOverdue = expired
                )
            }
        }

        // 5. Gemar Belajar
        val studyLocked = config?.studyTimeLocked ?: false
        val (studyStart, studyEnd) = studyRange(config)
        val studyLabel = formatRangeLabel(studyStart, studyEnd)
        if (!log.studyDone && (isPastDate || (studyLocked && nowMins >= studyStart) || (!studyLocked && nowMins >= SLEEP_START_MINS))) {
            val expired = isPastDate || (studyLocked && nowMins > studyEnd) || (!studyLocked && nowMins > SLEEP_END_MINS)
            warnings += G7HabitWarning(
                habitNumber = 5,
                title = if (studyLocked && expired) "Gemar Belajar Terlewat ($studyLabel)" else "Gemar Belajar Belum Dicatat",
                detail = if (studyLocked) {
                    if (expired) "Melewati jadwal belajar $studyLabel." else "Jadwal belajar berlangsung pada $studyLabel."
                } else {
                    "Waktu belajar bebas — catat aktivitas belajarmu hari ini."
                },
                isOverdue = expired
            )
        }

        // 6. Bermasyarakat
        val photoRequired = config?.communityPhotoRequired ?: true
        if (!log.communityDone && (isPastDate || nowMins >= SLEEP_START_MINS)) {
            warnings += G7HabitWarning(
                habitNumber = 6,
                title = if (photoRequired) "Bermasyarakat Belum Diunggah" else "Bermasyarakat Belum Dicatat",
                detail = if (photoRequired) {
                    "Waktu bebas — unggah foto kegiatan bermasyarakat hari ini."
                } else {
                    "Catat kegiatan bermasyarakat hari ini (foto bersifat opsional)."
                },
                isOverdue = isPastDate || nowMins > SLEEP_END_MINS
            )
        }

        // 7. Tidur Cepat
        val (sleepStart, sleepEnd) = sleepRange(config)
        val sleepLocked = config?.sleepTimeLocked ?: true
        val sleepLabel = formatRangeLabel(sleepStart, sleepEnd)
        if (!log.sleepDone && (isPastDate || nowMins >= sleepStart)) {
            val expired = isPastDate || (sleepLocked && nowMins > sleepEnd)
            warnings += G7HabitWarning(
                habitNumber = 7,
                title = if (expired) "Tidur Cepat Terlewat ($sleepLabel)" else "Jadwal Tidur Cepat ($sleepLabel)",
                detail = if (expired) {
                    "Melewati batas $sleepLabel. Pencatatan hari ini ditutup, lanjutkan besok hari."
                } else if (sleepLocked) {
                    "Catat jam tidur cepat pada rentang $sleepLabel."
                } else {
                    "Penguncian waktu tidak aktif — catat jam tidur hari ini."
                },
                isOverdue = expired
            )
        }

        return warnings
    }

    fun computeStaffG7OverdueAlerts(
        students: List<com.example.data.model.UserAccount>,
        logs: List<com.example.data.model.G7KaihLog>,
        config: com.example.data.model.SchoolConfig?,
        dateKey: String = todayDateKeyWib(),
        nowWib: String = currentTimeWib()
    ): List<StudentG7Alert> {
        val today = todayDateKeyWib()
        val isPastDate = dateKey < today
        val dayLogs = logs.filter { it.dateKey == dateKey }
        return students
            .filter { it.role == com.example.data.model.UserRole.SISWA.name && it.active }
            .mapNotNull { stu ->
                val log = dayLogs.firstOrNull {
                    it.studentAccountId == stu.id || it.studentEmail.equals(stu.email, ignoreCase = true)
                } ?: com.example.data.model.G7KaihLog(
                    studentAccountId = stu.id,
                    studentName = stu.fullName,
                    studentEmail = stu.email.lowercase(),
                    className = stu.className,
                    religion = stu.religion.ifBlank { "Islam" },
                    dateKey = dateKey,
                    monthKey = dateKey.take(7)
                )
                val overdue = computePendingG7Warnings(
                    log = log,
                    config = config,
                    nowWib = nowWib,
                    isPastDate = isPastDate
                ).filter { it.isOverdue }
                if (overdue.isEmpty()) null
                else StudentG7Alert(student = stu, dateKey = dateKey, overdueWarnings = overdue)
            }
            .sortedBy { "${it.student.className}_${it.student.fullName}" }
    }

    const val HEALTHY_MENU_OTHER_OPTION = "__LAINNYA__"

    val HEALTHY_MEAL_MENU_OPTIONS: List<String> = listOf(
        "Nasi + Telur + Sayur Bayam + Buah",
        "Nasi + Ayam + Tumis Sayur + Buah",
        "Nasi + Ikan + Sayur Sop + Buah",
        "Nasi + Tempe/Tahu + Sayur Asem + Buah",
        "Nasi + Daging + Sayur + Susu",
        "Nasi Uduk + Telur + Timun + Susu",
        "Bubur Ayam + Telur + Buah",
        "Roti Gandum + Telur/Keju + Susu + Buah",
        "Oatmeal / Sereal + Susu + Buah",
        "Gado-Gado / Pecel Sayur + Telur + Buah",
        "Soto Ayam + Nasi + Jeruk",
        "Sayur Bening + Ikan + Tempe + Buah"
    )

    data class HealthyMenuSelectionState(
        val selectedOption: String,
        val customText: String
    )

    fun effectiveHealthyMealMenus(config: com.example.data.model.SchoolConfig?): List<String> {
        val custom = config?.healthyMealMenuOptions
            ?.map { it.trim().take(120) }
            ?.filter { it.isNotBlank() }
            ?.distinctBy { it.lowercase() }
            .orEmpty()
        return if (custom.isNotEmpty()) custom else HEALTHY_MEAL_MENU_OPTIONS
    }

    fun parseHealthyMenuNote(
        savedNote: String,
        availableMenus: List<String> = HEALTHY_MEAL_MENU_OPTIONS
    ): HealthyMenuSelectionState {
        val trimmed = savedNote.trim()
        if (trimmed.isEmpty()) {
            return HealthyMenuSelectionState(selectedOption = "", customText = "")
        }
        val matchedPreset = availableMenus.firstOrNull {
            it.equals(trimmed, ignoreCase = true)
        }
        return if (matchedPreset != null) {
            HealthyMenuSelectionState(selectedOption = matchedPreset, customText = "")
        } else {
            HealthyMenuSelectionState(selectedOption = HEALTHY_MENU_OTHER_OPTION, customText = trimmed.take(150))
        }
    }

    fun resolveHealthyMenuNote(selectedOption: String, customText: String): String {
        return when {
            selectedOption == HEALTHY_MENU_OTHER_OPTION -> customText.trim().take(150)
            selectedOption.isNotBlank() -> selectedOption.trim().take(150)
            else -> ""
        }
    }
}

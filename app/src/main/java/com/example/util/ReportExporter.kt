package com.example.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.G7KaihLog
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class AttendanceReportStats(
    val total: Int,
    val hadir: Int,
    val izin: Int,
    val sakit: Int,
    val alpha: Int,
    val lateCount: Int = 0,
    val earlyOutCount: Int = 0
)

data class StudentAttendanceRecap(
    val studentName: String,
    val nisn: String,
    val className: String,
    val hadir: Int,
    val izin: Int,
    val sakit: Int,
    val alpha: Int
) {
    val total: Int get() = hadir + izin + sakit + alpha
    val attendancePercent: Int get() = if (total == 0) 0 else ((hadir * 100.0) / total).toInt()
}

object ReportExporter {
    private const val PDF_WIDTH = 842
    private const val PDF_HEIGHT = 595
    private const val PDF_MARGIN = 28f
    private const val PDF_CONTENT_WIDTH = PDF_WIDTH - (PDF_MARGIN * 2f)
    private const val PDF_FOOTER_SPACE = 24f

    fun computeAttendanceStats(
        records: List<AttendanceRecord>,
        schoolConfig: SchoolConfig? = null
    ): AttendanceReportStats =
        AttendanceReportStats(
            total = records.size,
            hadir = records.count { it.statusEnum() == AttendanceStatus.HADIR },
            izin = records.count { it.statusEnum() == AttendanceStatus.IZIN },
            sakit = records.count { it.statusEnum() == AttendanceStatus.SAKIT },
            alpha = records.count { it.statusEnum() == AttendanceStatus.ALPHA },
            lateCount = records.count {
                it.statusEnum() == AttendanceStatus.HADIR &&
                    TimeAndPrayerUtils.evaluateCheckInPunctuality(it.checkInTimeWib, schoolConfig)?.isIssue == true
            },
            earlyOutCount = records.count {
                it.statusEnum() == AttendanceStatus.HADIR &&
                    TimeAndPrayerUtils.evaluateCheckOutPunctuality(it.checkOutTimeWib, schoolConfig)?.isIssue == true
            }
        )

    fun computeStudentRecaps(
        records: List<AttendanceRecord>,
        students: List<UserAccount> = emptyList()
    ): List<StudentAttendanceRecap> {
        data class MutableAcc(
            var studentName: String,
            var nisn: String,
            var className: String,
            var hadir: Int = 0,
            var izin: Int = 0,
            var sakit: Int = 0,
            var alpha: Int = 0
        )

        val map = linkedMapOf<String, MutableAcc>()
        fun keyFor(accountId: String, email: String, name: String, cls: String): String = when {
            accountId.isNotBlank() -> "id:$accountId"
            email.isNotBlank() -> "em:${email.trim().lowercase()}"
            else -> "nm:${name.trim().lowercase()}|${cls.trim().uppercase()}"
        }

        students.filter { it.role == "SISWA" && it.active }.forEach { stu ->
            val key = keyFor(stu.id, stu.email, stu.fullName, stu.className)
            map[key] = MutableAcc(
                studentName = stu.fullName,
                nisn = stu.identityNumber,
                className = stu.className
            )
        }

        records.forEach { rec ->
            val keyById = if (rec.studentAccountId.isNotBlank()) "id:${rec.studentAccountId}" else null
            val keyByEmail = if (rec.studentEmail.isNotBlank()) "em:${rec.studentEmail.trim().lowercase()}" else null
            val existingKey = when {
                keyById != null && map.containsKey(keyById) -> keyById
                keyByEmail != null && map.containsKey(keyByEmail) -> keyByEmail
                else -> keyFor(rec.studentAccountId, rec.studentEmail, rec.studentName, rec.className)
            }
            val acc = map.getOrPut(existingKey) {
                MutableAcc(
                    studentName = rec.studentName,
                    nisn = rec.studentNisn,
                    className = rec.className
                )
            }
            if (acc.nisn.isBlank() && rec.studentNisn.isNotBlank()) acc.nisn = rec.studentNisn
            if (acc.className.isBlank() && rec.className.isNotBlank()) acc.className = rec.className
            when (rec.statusEnum()) {
                AttendanceStatus.HADIR -> acc.hadir++
                AttendanceStatus.IZIN -> acc.izin++
                AttendanceStatus.SAKIT -> acc.sakit++
                AttendanceStatus.ALPHA -> acc.alpha++
            }
        }

        return map.values
            .map {
                StudentAttendanceRecap(
                    studentName = it.studentName,
                    nisn = it.nisn,
                    className = it.className,
                    hadir = it.hadir,
                    izin = it.izin,
                    sakit = it.sakit,
                    alpha = it.alpha
                )
            }
            .sortedWith(compareBy<StudentAttendanceRecap> { it.className.uppercase() }.thenBy { it.studentName.lowercase() })
    }

    fun formatG7WakeUp(log: G7KaihLog): String =
        if (log.wakeUpDone) "${log.wakeUpTimeWib} WIB (${if (log.wakeUpOnTime) "Tepat" else "Terlambat"})" else "Belum"

    fun formatG7Worship(log: G7KaihLog): String =
        if (log.religion.equals("Islam", ignoreCase = true)) {
            val prayers = listOfNotNull(
                log.worshipSubuhTime.takeIf { it.isNotBlank() }?.let { "Subuh $it" },
                log.worshipDzuhurTime.takeIf { it.isNotBlank() }?.let {
                    "Dzuhur $it${if (log.worshipDzuhurSource == "PRESENSI_SEKOLAH") " (Sekolah)" else ""}"
                },
                log.worshipAsharTime.takeIf { it.isNotBlank() }?.let { "Ashar $it" },
                log.worshipMaghribTime.takeIf { it.isNotBlank() }?.let { "Maghrib $it" },
                log.worshipIsyaTime.takeIf { it.isNotBlank() }?.let { "Isya $it" }
            )
            if (prayers.isEmpty()) "Belum" else prayers.joinToString(", ")
        } else {
            if (log.worshipDone) {
                listOf(log.worshipGeneralTime.takeIf { it.isNotBlank() }?.let { "$it WIB" }, log.worshipGeneralNote.takeIf { it.isNotBlank() })
                    .filterNotNull()
                    .joinToString(" • ")
                    .ifBlank { "Sudah" }
            } else {
                "Belum"
            }
        }

    fun formatG7Exercise(log: G7KaihLog): String =
        if (log.exerciseDone) {
            "${log.exerciseType.ifBlank { "Olahraga" }} (${log.exerciseTimeWib.ifBlank { "-" }} WIB)"
        } else "Belum"

    fun formatG7Meals(log: G7KaihLog): String {
        val parts = listOfNotNull(
            if (log.mealBreakfastDone) "Pagi" else null,
            if (log.mealLunchDone) "Siang" else null,
            if (log.mealDinnerDone) "Malam" else null
        )
        val base = if (parts.isEmpty()) "Belum (0/3)" else "${parts.joinToString(", ")} (${parts.size}/3)"
        val menu = log.mealMenuNote.trim()
        return if (menu.isNotBlank()) "$base • $menu" else base
    }

    fun formatG7Study(log: G7KaihLog): String =
        if (log.studyDone) {
            val extras = listOfNotNull(
                log.libraryBorrowedBookTitle.takeIf { it.isNotBlank() }?.let {
                    "Pinjam: $it${if (log.libraryBorrowedTimeWib.isNotBlank()) " (${log.libraryBorrowedTimeWib})" else ""}"
                },
                if (log.libraryVisitDone) {
                    "Kunjungan Perpus${if (log.libraryVisitTimeWib.isNotBlank()) " (${log.libraryVisitTimeWib})" else ""}"
                } else null
            )
            buildString {
                append("${log.studyTimeWib.ifBlank { "-" }} WIB • ${log.studySubject.ifBlank { "Belajar" }}")
                if (extras.isNotEmpty()) append(" • ${extras.joinToString(" • ")}")
            }
        } else "Belum"

    fun formatG7Community(log: G7KaihLog): String =
        if (log.communityDone) {
            "${log.communityTimeWib.ifBlank { "-" }} WIB • ${log.communityActivity.ifBlank { "Kegiatan" }}"
        } else "Belum"

    fun formatG7Sleep(log: G7KaihLog): String =
        if (log.sleepDone) {
            "${log.sleepTimeWib} WIB (${if (log.sleepOnTime) "Tepat" else "Di luar jadwal"})"
        } else "Belum"

    // =========================================================================
    // EXCEL (.xlsx) EXPORTS
    // =========================================================================

    fun exportAttendanceExcel(
        outputStream: OutputStream,
        schoolName: String,
        filterLabel: String,
        exportedByLabel: String,
        records: List<AttendanceRecord>,
        students: List<UserAccount> = emptyList(),
        schoolConfig: SchoolConfig? = null
    ) {
        val stats = computeAttendanceStats(records, schoolConfig)
        val recaps = computeStudentRecaps(records, students)
        val printedAt = "${TimeAndPrayerUtils.formatReadableDate(TimeAndPrayerUtils.todayDateKeyWib())} ${TimeAndPrayerUtils.currentTimeWib()} WIB"

        val metaRows = listOf(
            StyledRow(listOf("LAPORAN RIWAYAT KEHADIRAN SISWA — ${schoolName.uppercase()}"), styleId = 2),
            StyledRow(listOf("Filter: $filterLabel  |  Diekspor oleh: $exportedByLabel  |  Dicetak: $printedAt"), styleId = 3),
            StyledRow(listOf("Ringkasan: Total ${stats.total} catatan  •  Hadir: ${stats.hadir}  •  Izin: ${stats.izin}  •  Sakit: ${stats.sakit}  •  Alpha: ${stats.alpha}  •  Terlambat: ${stats.lateCount}  •  Pulang Cepat: ${stats.earlyOutCount}"), styleId = 3),
            StyledRow(emptyList(), styleId = 0),
            StyledRow(
                listOf(
                    "No", "Tanggal", "Bulan", "Nama Siswa", "NISN", "Kelas",
                    "Status", "Jam Datang (WIB)", "Jam Pulang (WIB)", "Keterangan Waktu",
                    "Skor Wajah (%)", "Status Lokasi", "Jarak (m)", "Dicatat Oleh", "Catatan"
                ),
                styleId = 1
            )
        )

        val dataRows = records.mapIndexed { idx, rec ->
            val timeRemark = TimeAndPrayerUtils.attendanceRemarkSummary(rec, schoolConfig)
            val facePct = if (rec.faceMatchScore > 0.0) "${(rec.faceMatchScore * 100).toInt()}%" else "-"
            val locStatus = if (rec.faceMatchScore > 0.0) {
                if (rec.withinRadius) "Dalam Radius" else "Luar Radius"
            } else "-"
            val distStr = if (rec.faceMatchScore > 0.0) "${rec.distanceMeters.toInt()}" else "-"
            StyledRow(
                cells = listOf(
                    "${idx + 1}",
                    rec.dateKey,
                    rec.monthKey,
                    rec.studentName,
                    rec.studentNisn.ifBlank { "-" },
                    rec.className,
                    rec.statusEnum().label,
                    rec.checkInTimeWib.ifBlank { "-" },
                    rec.checkOutTimeWib.ifBlank { "-" },
                    timeRemark,
                    facePct,
                    locStatus,
                    distStr,
                    rec.recordedByName.ifBlank { "-" },
                    rec.notes.ifBlank { "-" }
                ),
                styleId = 0
            )
        }

        val recapHeaderRows = listOf(
            StyledRow(listOf("REKAPITULASI KEHADIRAN BULANAN PER SISWA — ${schoolName.uppercase()}"), styleId = 2),
            StyledRow(listOf("Filter: $filterLabel  |  Diekspor oleh: $exportedByLabel  |  Dicetak: $printedAt"), styleId = 3),
            StyledRow(listOf("Total Siswa: ${recaps.size}  •  Hadir: ${stats.hadir}  •  Izin: ${stats.izin}  •  Sakit: ${stats.sakit}  •  Alpha: ${stats.alpha}"), styleId = 3),
            StyledRow(emptyList(), styleId = 0),
            StyledRow(
                listOf(
                    "No", "Nama Siswa", "NISN", "Kelas",
                    "Hadir", "Izin", "Sakit", "Alpha", "Total Catatan", "Persentase Hadir"
                ),
                styleId = 1
            )
        )
        val recapDataRows = recaps.mapIndexed { idx, r ->
            StyledRow(
                cells = listOf(
                    "${idx + 1}",
                    r.studentName,
                    r.nisn.ifBlank { "-" },
                    r.className,
                    "${r.hadir}",
                    "${r.izin}",
                    "${r.sakit}",
                    "${r.alpha}",
                    "${r.total}",
                    "${r.attendancePercent}%"
                ),
                styleId = 0
            )
        } + listOf(
            StyledRow(
                cells = listOf(
                    "", "TOTAL KESELURUHAN", "", "",
                    "${stats.hadir}", "${stats.izin}", "${stats.sakit}", "${stats.alpha}",
                    "${stats.total}",
                    if (stats.total == 0) "0%" else "${((stats.hadir * 100.0) / stats.total).toInt()}%"
                ),
                styleId = 1
            )
        )

        writeXlsxPackageMulti(
            outputStream = outputStream,
            sheets = listOf(
                ExcelSheetSpec(
                    name = "Riwayat Kehadiran",
                    colWidths = listOf(6, 13, 10, 24, 15, 9, 10, 15, 15, 24, 14, 15, 10, 20, 28),
                    rows = metaRows + dataRows
                ),
                ExcelSheetSpec(
                    name = "Rekap Bulanan",
                    colWidths = listOf(6, 26, 15, 10, 10, 10, 10, 10, 14, 16),
                    rows = recapHeaderRows + recapDataRows
                )
            )
        )
    }

    fun exportG7KaihExcel(
        outputStream: OutputStream,
        schoolName: String,
        filterLabel: String,
        exportedByLabel: String,
        logs: List<G7KaihLog>,
        missingStudents: List<UserAccount> = emptyList()
    ) {
        val avgScore = if (logs.isEmpty()) 0.0 else logs.map { it.completedCount.toDouble() }.average()
        val printedAt = "${TimeAndPrayerUtils.formatReadableDate(TimeAndPrayerUtils.todayDateKeyWib())} ${TimeAndPrayerUtils.currentTimeWib()} WIB"

        val rows = mutableListOf(
            StyledRow(listOf("LAPORAN MONITORING G7KAIH — ${schoolName.uppercase()}"), styleId = 2),
            StyledRow(listOf("Filter: $filterLabel  |  Diekspor oleh: $exportedByLabel  |  Dicetak: $printedAt"), styleId = 3),
            StyledRow(
                listOf(
                    "Ringkasan: ${logs.size} laporan G7KAIH  •  Rata-rata ketercapaian: ${"%.1f".format(avgScore)}/7 kebiasaan" +
                        if (missingStudents.isNotEmpty()) "  •  Belum mengisi: ${missingStudents.size} siswa" else ""
                ),
                styleId = 3
            ),
            StyledRow(emptyList(), styleId = 0),
            StyledRow(
                listOf(
                    "No", "Tanggal", "Nama Siswa", "Kelas", "Agama", "Skor (/7)",
                    "1. Bangun Pagi", "2. Beribadah", "3. Berolahraga",
                    "4. Makan Sehat", "5. Gemar Belajar", "6. Bermasyarakat", "7. Tidur Cepat"
                ),
                styleId = 1
            )
        )

        logs.forEachIndexed { idx, log ->
            rows += StyledRow(
                cells = listOf(
                    "${idx + 1}",
                    log.dateKey,
                    log.studentName,
                    log.className,
                    log.religion,
                    "${log.completedCount}/7",
                    formatG7WakeUp(log),
                    formatG7Worship(log),
                    formatG7Exercise(log),
                    formatG7Meals(log),
                    formatG7Study(log),
                    formatG7Community(log),
                    formatG7Sleep(log)
                ),
                styleId = 0
            )
        }

        if (missingStudents.isNotEmpty()) {
            rows += StyledRow(emptyList(), styleId = 0)
            rows += StyledRow(listOf("DAFTAR SISWA BELUM MENGISI G7KAIH (${missingStudents.size} Siswa)"), styleId = 2)
            rows += StyledRow(listOf("No", "Nama Siswa", "Kelas", "NISN", "Email Google"), styleId = 1)
            missingStudents.forEachIndexed { idx, stu ->
                rows += StyledRow(
                    listOf(
                        "${idx + 1}",
                        stu.fullName,
                        stu.className,
                        stu.identityNumber.ifBlank { "-" },
                        stu.email
                    ),
                    styleId = 0
                )
            }
        }

        val colWidths = listOf(6, 13, 22, 9, 11, 10, 20, 26, 20, 20, 24, 24, 20)
        writeXlsxPackage(
            outputStream = outputStream,
            sheetName = "Monitoring G7KAIH",
            colWidths = colWidths,
            rows = rows
        )
    }

    // =========================================================================
    // PDF EXPORTS (A4 Landscape, multi-page with auto-wrapping table rows)
    // =========================================================================

    fun exportAttendancePdf(
        outputStream: OutputStream,
        schoolName: String,
        filterLabel: String,
        exportedByLabel: String,
        records: List<AttendanceRecord>,
        students: List<UserAccount> = emptyList(),
        schoolConfig: SchoolConfig? = null
    ) {
        val stats = computeAttendanceStats(records, schoolConfig)
        val recaps = computeStudentRecaps(records, students)

        val recapHeaders = listOf("No", "Nama Siswa", "NISN", "Kelas", "Hadir", "Izin", "Sakit", "Alpha", "Total", "% Hadir")
        val recapWidths = listOf(28f, 200f, 92f, 52f, 58f, 58f, 58f, 58f, 62f, 120f)
        val recapRows = recaps.mapIndexed { idx, r ->
            listOf(
                "${idx + 1}",
                r.studentName,
                r.nisn.ifBlank { "-" },
                r.className,
                "${r.hadir}",
                "${r.izin}",
                "${r.sakit}",
                "${r.alpha}",
                "${r.total}",
                "${r.attendancePercent}%"
            )
        }

        val detailHeaders = listOf("No", "Tanggal", "Nama Siswa", "Kls", "Status", "Datang", "Pulang", "Ket. Waktu", "Wajah / Lokasi", "Dicatat & Catatan")
        val detailWidths = listOf(22f, 60f, 112f, 34f, 44f, 42f, 42f, 108f, 114f, 208f)
        val detailRows = records.mapIndexed { idx, rec ->
            val timeRemark = TimeAndPrayerUtils.attendanceRemarkSummary(rec, schoolConfig)
            val locInfo = if (rec.faceMatchScore > 0.0) {
                "Wajah ${(rec.faceMatchScore * 100).toInt()}% • ${if (rec.withinRadius) "Dalam" else "Luar"} (${rec.distanceMeters.toInt()}m)"
            } else {
                "Non-kamera"
            }
            val noteCombined = buildString {
                if (rec.recordedByName.isNotBlank()) append("Oleh ${rec.recordedByName}")
                if (rec.notes.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(rec.notes)
                }
                if (isEmpty()) append("-")
            }
            listOf(
                "${idx + 1}",
                rec.dateKey,
                rec.studentName,
                rec.className,
                rec.statusEnum().label,
                rec.checkInTimeWib.ifBlank { "-" },
                rec.checkOutTimeWib.ifBlank { "-" },
                timeRemark,
                locInfo,
                noteCombined
            )
        }

        val sections = buildList {
            if (recapRows.isNotEmpty()) {
                add(
                    PdfTableSection(
                        sectionTitle = "A. Rekapitulasi Kehadiran Per Siswa (${recaps.size} Siswa)",
                        headers = recapHeaders,
                        colWidths = recapWidths,
                        rows = recapRows
                    )
                )
            }
            if (detailRows.isNotEmpty() || recapRows.isEmpty()) {
                add(
                    PdfTableSection(
                        sectionTitle = if (recapRows.isNotEmpty()) "B. Detail Riwayat Kehadiran Harian (${records.size} Catatan)" else "Detail Riwayat Kehadiran Harian",
                        headers = detailHeaders,
                        colWidths = detailWidths,
                        rows = detailRows
                    )
                )
            }
        }

        writeMultiSectionPdf(
            outputStream = outputStream,
            schoolName = schoolName,
            reportTitle = "Laporan Kehadiran Siswa",
            filterLabel = filterLabel,
            exportedByLabel = exportedByLabel,
            summaryLine = "Total: ${stats.total} catatan   •   Hadir: ${stats.hadir}   •   Izin: ${stats.izin}   •   Sakit: ${stats.sakit}   •   Alpha: ${stats.alpha}   •   Terlambat: ${stats.lateCount}   •   Pulang Cepat: ${stats.earlyOutCount}",
            sections = sections
        )
    }

    fun exportG7KaihPdf(
        outputStream: OutputStream,
        schoolName: String,
        filterLabel: String,
        exportedByLabel: String,
        logs: List<G7KaihLog>,
        missingStudents: List<UserAccount> = emptyList()
    ) {
        val avgScore = if (logs.isEmpty()) 0.0 else logs.map { it.completedCount.toDouble() }.average()
        val headers = listOf(
            "No", "Tanggal", "Nama Siswa", "Kls", "Skor",
            "Bangun", "Beribadah", "Olahraga", "Makan", "Belajar", "Masyarakat", "Tidur"
        )
        val colWidths = listOf(22f, 56f, 92f, 32f, 34f, 64f, 108f, 70f, 68f, 80f, 90f, 70f)
        val rows = logs.mapIndexed { idx, log ->
            listOf(
                "${idx + 1}",
                log.dateKey,
                log.studentName,
                log.className,
                "${log.completedCount}/7",
                formatG7WakeUp(log),
                formatG7Worship(log),
                formatG7Exercise(log),
                formatG7Meals(log),
                formatG7Study(log),
                formatG7Community(log),
                formatG7Sleep(log)
            )
        }

        val summary = buildString {
            append("Total Laporan: ${logs.size}   •   Rata-rata: ${"%.1f".format(avgScore)}/7 kebiasaan")
            if (missingStudents.isNotEmpty()) {
                append("   •   Belum mengisi: ${missingStudents.size} siswa")
            }
        }

        writeTabularPdf(
            outputStream = outputStream,
            schoolName = schoolName,
            reportTitle = "Laporan Monitoring G7KAIH Siswa",
            filterLabel = filterLabel,
            exportedByLabel = exportedByLabel,
            summaryLine = summary,
            headers = headers,
            colWidths = colWidths,
            rows = rows,
            missingStudentsNote = if (missingStudents.isNotEmpty()) {
                missingStudents.joinToString(", ") { "${it.fullName} (${it.className})" }
            } else null
        )
    }

    private data class PdfTableSection(
        val sectionTitle: String?,
        val headers: List<String>,
        val colWidths: List<Float>,
        val rows: List<List<String>>
    )

    private fun writeTabularPdf(
        outputStream: OutputStream,
        schoolName: String,
        reportTitle: String,
        filterLabel: String,
        exportedByLabel: String,
        summaryLine: String,
        headers: List<String>,
        colWidths: List<Float>,
        rows: List<List<String>>,
        missingStudentsNote: String? = null
    ) {
        writeMultiSectionPdf(
            outputStream = outputStream,
            schoolName = schoolName,
            reportTitle = reportTitle,
            filterLabel = filterLabel,
            exportedByLabel = exportedByLabel,
            summaryLine = summaryLine,
            sections = listOf(PdfTableSection(null, headers, colWidths, rows)),
            missingStudentsNote = missingStudentsNote
        )
    }

    private fun writeMultiSectionPdf(
        outputStream: OutputStream,
        schoolName: String,
        reportTitle: String,
        filterLabel: String,
        exportedByLabel: String,
        summaryLine: String,
        sections: List<PdfTableSection>,
        missingStudentsNote: String? = null
    ) {
        val document = PdfDocument()
        try {
            val printedAt = "${TimeAndPrayerUtils.formatReadableDate(TimeAndPrayerUtils.todayDateKeyWib())} ${TimeAndPrayerUtils.currentTimeWib()} WIB"

            val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 76, 67) }
            val thBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(217, 240, 236) }
            val altRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(246, 250, 250) }
            val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(203, 213, 225)
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val warnBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(254, 242, 242) }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(220, 242, 238)
                textSize = 8.5f
            }
            val summaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 76, 67)
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val sectionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 76, 67)
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val thTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 76, 67)
                textSize = 8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 7.5f
            }
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 116, 139)
                textSize = 8f
            }
            val warnPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(153, 27, 27)
                textSize = 8f
            }

            var pageNum = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PDF_WIDTH, PDF_HEIGHT, pageNum).create())
            var canvas = page.canvas

            fun drawPageHeader(isFirstPage: Boolean): Float {
                var y = PDF_MARGIN
                if (isFirstPage) {
                    val headerRect = RectF(PDF_MARGIN, y, PDF_WIDTH - PDF_MARGIN, y + 46f)
                    canvas.drawRoundRect(headerRect, 8f, 8f, bandPaint)
                    canvas.drawText("${schoolName.uppercase()}  —  $reportTitle", PDF_MARGIN + 12f, y + 19f, titlePaint)
                    canvas.drawText("Filter: $filterLabel  |  Oleh: $exportedByLabel  |  Dicetak: $printedAt", PDF_MARGIN + 12f, y + 35f, subHeaderPaint)
                    y += 54f
                    canvas.drawText(summaryLine, PDF_MARGIN, y + 10f, summaryPaint)
                    y += 20f
                } else {
                    canvas.drawText("$schoolName — $reportTitle (Lanjutan)", PDF_MARGIN, y + 11f, summaryPaint)
                    y += 20f
                }
                return y
            }

            fun drawFooter(c: Canvas, pNum: Int) {
                val fy = PDF_HEIGHT - 14f
                c.drawText("Hadir Hebat • Dokumen Ekspor Resmi Sekolah", PDF_MARGIN, fy, footerPaint)
                val pageLabel = "Halaman $pNum"
                val w = footerPaint.measureText(pageLabel)
                c.drawText(pageLabel, PDF_WIDTH - PDF_MARGIN - w, fy, footerPaint)
            }

            fun drawRow(yStart: Float, colWidths: List<Float>, cells: List<String>, isHeader: Boolean, isAlt: Boolean): Float {
                val padX = 4f
                val padY = 4f
                val paintToUse = if (isHeader) thTextPaint else cellTextPaint
                val layouts = cells.mapIndexed { idx, txt ->
                    val widthPx = (colWidths[idx] - padX * 2).toInt().coerceAtLeast(10)
                    StaticLayout.Builder.obtain(txt, 0, txt.length, paintToUse, widthPx)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(1.5f, 1f)
                        .setIncludePad(false)
                        .build()
                }
                val contentH = layouts.maxOfOrNull { it.height } ?: 12
                val rowH = contentH + padY * 2f

                val bg = when {
                    isHeader -> thBgPaint
                    isAlt -> altRowPaint
                    else -> whitePaint
                }
                canvas.drawRect(PDF_MARGIN, yStart, PDF_WIDTH - PDF_MARGIN, yStart + rowH, bg)
                canvas.drawRect(PDF_MARGIN, yStart, PDF_WIDTH - PDF_MARGIN, yStart + rowH, borderPaint)

                var x = PDF_MARGIN
                layouts.forEachIndexed { idx, layout ->
                    canvas.save()
                    canvas.translate(x + padX, yStart + padY)
                    layout.draw(canvas)
                    canvas.restore()
                    if (idx > 0) {
                        canvas.drawLine(x, yStart, x, yStart + rowH, borderPaint)
                    }
                    x += colWidths[idx]
                }
                return yStart + rowH
            }

            fun measureRowHeight(colWidths: List<Float>, cells: List<String>, isHeader: Boolean): Float {
                val padX = 4f
                val padY = 4f
                val paintToUse = if (isHeader) thTextPaint else cellTextPaint
                val maxH = cells.mapIndexed { idx, txt ->
                    val widthPx = (colWidths[idx] - padX * 2).toInt().coerceAtLeast(10)
                    StaticLayout.Builder.obtain(txt, 0, txt.length, paintToUse, widthPx)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(1.5f, 1f)
                        .setIncludePad(false)
                        .build()
                        .height
                }.maxOrNull() ?: 12
                return maxH + padY * 2f
            }

            var currentY = drawPageHeader(isFirstPage = true)
            val maxContentY = PDF_HEIGHT - PDF_MARGIN - PDF_FOOTER_SPACE

            fun startNextPage() {
                drawFooter(canvas, pageNum)
                document.finishPage(page)
                pageNum++
                page = document.startPage(PdfDocument.PageInfo.Builder(PDF_WIDTH, PDF_HEIGHT, pageNum).create())
                canvas = page.canvas
                currentY = drawPageHeader(isFirstPage = false)
            }

            sections.forEachIndexed { secIdx, section ->
                if (secIdx > 0) {
                    currentY += 14f
                }
                val headerH = measureRowHeight(section.colWidths, section.headers, isHeader = true)
                val titleNeeded = if (!section.sectionTitle.isNullOrBlank()) 18f else 0f
                if (currentY + titleNeeded + headerH + 18f > maxContentY) {
                    startNextPage()
                }
                if (!section.sectionTitle.isNullOrBlank()) {
                    canvas.drawText(section.sectionTitle, PDF_MARGIN, currentY + 11f, sectionTitlePaint)
                    currentY += 16f
                }
                currentY = drawRow(currentY, section.colWidths, section.headers, isHeader = true, isAlt = false)

                section.rows.forEachIndexed { idx, row ->
                    val rowH = measureRowHeight(section.colWidths, row, isHeader = false)
                    if (currentY + rowH > maxContentY) {
                        startNextPage()
                        currentY = drawRow(currentY, section.colWidths, section.headers, isHeader = true, isAlt = false)
                    }
                    currentY = drawRow(currentY, section.colWidths, row, isHeader = false, isAlt = idx % 2 == 1)
                }
            }

            if (!missingStudentsNote.isNullOrBlank()) {
                val warnTitle = "Siswa Belum Mengisi G7KAIH: $missingStudentsNote"
                val warnLayout = StaticLayout.Builder.obtain(
                    warnTitle,
                    0,
                    warnTitle.length,
                    warnPaint,
                    (PDF_CONTENT_WIDTH - 16f).toInt().coerceAtLeast(100)
                ).build()
                val boxH = warnLayout.height + 14f
                if (currentY + 10f + boxH > maxContentY) {
                    startNextPage()
                }
                currentY += 10f
                val boxRect = RectF(PDF_MARGIN, currentY, PDF_WIDTH - PDF_MARGIN, currentY + boxH)
                canvas.drawRoundRect(boxRect, 6f, 6f, warnBgPaint)
                canvas.save()
                canvas.translate(PDF_MARGIN + 8f, currentY + 7f)
                warnLayout.draw(canvas)
                canvas.restore()
            }

            drawFooter(canvas, pageNum)
            document.finishPage(page)
            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    // =========================================================================
    // OpenXML (.xlsx) PACKAGE WRITER
    // =========================================================================

    private data class StyledRow(
        val cells: List<String>,
        val styleId: Int
    )

    private data class ExcelSheetSpec(
        val name: String,
        val colWidths: List<Int>,
        val rows: List<StyledRow>
    )

    private fun writeXlsxPackage(
        outputStream: OutputStream,
        sheetName: String,
        colWidths: List<Int>,
        rows: List<StyledRow>
    ) {
        writeXlsxPackageMulti(
            outputStream = outputStream,
            sheets = listOf(ExcelSheetSpec(sheetName, colWidths, rows))
        )
    }

    private fun writeXlsxPackageMulti(
        outputStream: OutputStream,
        sheets: List<ExcelSheetSpec>
    ) {
        ZipOutputStream(outputStream).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", buildContentTypesXml(sheets.size))
            writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zip, "xl/workbook.xml", buildWorkbookXmlMulti(sheets))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sheets.size))
            writeZipEntry(zip, "xl/styles.xml", STYLES_XML)
            sheets.forEachIndexed { idx, sheet ->
                writeZipEntry(
                    zip,
                    "xl/worksheets/sheet${idx + 1}.xml",
                    buildSheetXml(sheet.colWidths, sheet.rows)
                )
            }
        }
    }

    private fun buildSheetXml(colWidths: List<Int>, rows: List<StyledRow>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<cols>""")
        colWidths.forEachIndexed { idx, width ->
            val col = idx + 1
            sb.append("""<col min="$col" max="$col" width="$width" customWidth="1"/>""")
        }
        sb.append("""</cols><sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            sb.append("""<row r="$rowNum">""")
            row.cells.forEachIndexed { cIdx, value ->
                val ref = "${indexToColRef(cIdx)}$rowNum"
                val styleAttr = if (row.styleId > 0) """ s="${row.styleId}"""" else ""
                sb.append("""<c r="$ref" t="inlineStr"$styleAttr><is><t xml:space="preserve">${escapeXml(value)}</t></is></c>""")
            }
            sb.append("""</row>""")
        }
        sb.append("""</sheetData></worksheet>""")
        return sb.toString()
    }

    private fun indexToColRef(colIndex: Int): String {
        var n = colIndex + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildWorkbookXmlMulti(sheets: List<ExcelSheetSpec>): String {
        val sheetNodes = sheets.mapIndexed { idx, s ->
            """    <sheet name="${escapeXml(s.name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>"""
        }.joinToString("\n")
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
$sheetNodes
  </sheets>
</workbook>"""
    }

    private fun buildContentTypesXml(sheetCount: Int): String {
        val overrides = (1..sheetCount).joinToString("\n") { i ->
            """  <Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-package.spreadsheetml.worksheet+xml"/>"""
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
$overrides
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
    }

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun buildWorkbookRelsXml(sheetCount: Int): String {
        val sheetRels = (1..sheetCount).joinToString("\n") { i ->
            """  <Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>"""
        }
        val styleRelId = sheetCount + 1
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$sheetRels
  <Relationship Id="rId$styleRelId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
    }

    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="4">
    <font><sz val="10"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF0F4C43"/><name val="Calibri"/></font>
    <font><b/><sz val="13"/><color rgb="FF0F4C43"/><name val="Calibri"/></font>
    <font><sz val="10"/><color rgb="FF475569"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD9F0EC"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border/>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="4">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="3" fillId="0" borderId="0" xfId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""
}

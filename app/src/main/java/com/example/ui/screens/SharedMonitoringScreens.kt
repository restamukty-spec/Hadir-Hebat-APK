package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.G7KaihLog
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.ui.components.BadgeTone
import com.example.ui.components.Base64PhotoCard
import com.example.ui.components.ClassFilterBar
import com.example.ui.components.CollapsibleFilterSection
import com.example.ui.components.DateMonthFilterBar
import com.example.ui.components.DropdownOption
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterDropdownField
import com.example.ui.components.StatusBadge
import com.example.util.AttendanceMonitoringHelper
import com.example.util.AttendanceMonitoringSummary
import com.example.util.AttendancePunctualityFilter
import com.example.util.AttendanceStatusFilterOption
import com.example.util.G7ExecutionFilter
import com.example.util.G7KaihMonitoringHelper
import com.example.util.G7MonitoringSummary
import com.example.util.G7StudentExecutionEntry
import com.example.util.ReportExporter
import com.example.util.TimeAndPrayerUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceHistoryScreen(
    role: UserRole,
    records: List<AttendanceRecord>,
    students: List<UserAccount> = emptyList(),
    schoolConfig: SchoolConfig? = null,
    assignedClassFilter: String? = null,
    schoolName: String = "SMP Negeri 3 Ponggok",
    exportedByName: String = "",
    onMessage: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
    onPeriodScopeChanged: (dateKey: String, monthKey: String) -> Unit = { _, _ -> },
    onDisposeResetScope: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val effectiveConfig = schoolConfig ?: SchoolConfig()
    val todayKey = remember { TimeAndPrayerUtils.todayDateKeyWib() }
    var selectedDate by remember { mutableStateOf("") }
    var selectedMonth by remember { mutableStateOf(TimeAndPrayerUtils.currentMonthKeyWib()) }
    var selectedClass by remember(assignedClassFilter) { mutableStateOf(assignedClassFilter ?: "") }
    var selectedStatusFilter by remember { mutableStateOf(AttendanceStatusFilterOption.ALL) }
    var selectedPunctuality by remember { mutableStateOf<AttendancePunctualityFilter?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    LaunchedEffect(selectedDate, selectedMonth) {
        onPeriodScopeChanged(selectedDate, selectedMonth)
    }
    DisposableEffect(Unit) {
        onDispose { onDisposeResetScope() }
    }

    val scopedRecords = remember(records, assignedClassFilter) {
        if (!assignedClassFilter.isNullOrBlank()) {
            records.filter { it.className.equals(assignedClassFilter, ignoreCase = true) }
        } else {
            records
        }
    }

    val availableClasses = remember(scopedRecords, students, assignedClassFilter) {
        val fromRecords = scopedRecords.map { it.className }
        val fromStudents = students.filter {
            (it.role == UserRole.SISWA.name || it.role == UserRole.WALI_KELAS.name) &&
                (assignedClassFilter.isNullOrBlank() || it.className.equals(assignedClassFilter, ignoreCase = true))
        }.map { it.className }
        (fromRecords + fromStudents)
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val availableDates = remember(scopedRecords) {
        scopedRecords.map { it.dateKey }.distinct().sortedDescending()
    }
    val availableMonths = remember(scopedRecords) {
        scopedRecords.map { it.monthKey }.distinct().sortedDescending()
    }

    val currentMonthKey = remember { TimeAndPrayerUtils.currentMonthKeyWib() }
    val scopedStudentsForExport = remember(students, assignedClassFilter, selectedClass) {
        students.filter { it.role == UserRole.SISWA.name && it.active }
            .filter { assignedClassFilter.isNullOrBlank() || it.className.equals(assignedClassFilter, ignoreCase = true) }
            .filter { selectedClass.isBlank() || it.className.equals(selectedClass, ignoreCase = true) }
    }
    val periodClassFiltered = remember(scopedRecords, selectedDate, selectedMonth, selectedClass) {
        scopedRecords.filter { rec ->
            (selectedDate.isBlank() || rec.dateKey == selectedDate) &&
                (selectedMonth.isBlank() || rec.monthKey == selectedMonth) &&
                (selectedClass.isBlank() || rec.className.equals(selectedClass, ignoreCase = true))
        }
    }
    val monitoringSummary = remember(
        students,
        scopedRecords,
        periodClassFiltered,
        selectedDate,
        selectedMonth,
        selectedClass,
        assignedClassFilter,
        todayKey
    ) {
        AttendanceMonitoringHelper.computeSummary(
            students = students,
            scopedRecords = scopedRecords,
            periodClassFiltered = periodClassFiltered,
            selectedDate = selectedDate,
            selectedMonth = selectedMonth,
            selectedClass = selectedClass,
            assignedClassFilter = assignedClassFilter,
            todayDateKey = todayKey
        )
    }
    val lateTotalCount = remember(periodClassFiltered, effectiveConfig) {
        periodClassFiltered.count { rec ->
            rec.statusEnum() == AttendanceStatus.HADIR &&
                TimeAndPrayerUtils.evaluateCheckInPunctuality(rec.checkInTimeWib, effectiveConfig)?.isIssue == true
        }
    }
    val earlyOutTotalCount = remember(periodClassFiltered, effectiveConfig) {
        periodClassFiltered.count { rec ->
            rec.statusEnum() == AttendanceStatus.HADIR &&
                TimeAndPrayerUtils.evaluateCheckOutPunctuality(rec.checkOutTimeWib, effectiveConfig)?.isIssue == true
        }
    }
    val noCheckOutCount = remember(periodClassFiltered) {
        periodClassFiltered.count { rec ->
            rec.statusEnum() == AttendanceStatus.HADIR &&
                rec.checkInTimeWib.isNotBlank() &&
                rec.checkOutTimeWib.isBlank()
        }
    }
    val filtered = remember(periodClassFiltered, selectedStatusFilter, selectedPunctuality, effectiveConfig) {
        periodClassFiltered.filter { rec ->
            val statusMatches = AttendanceMonitoringHelper.matchesStatusFilter(rec, selectedStatusFilter)
            val punctualityMatches = when (selectedPunctuality) {
                null -> true
                AttendancePunctualityFilter.TERLAMBAT -> rec.statusEnum() == AttendanceStatus.HADIR &&
                    TimeAndPrayerUtils.evaluateCheckInPunctuality(rec.checkInTimeWib, effectiveConfig)?.isIssue == true
                AttendancePunctualityFilter.PULANG_CEPAT -> rec.statusEnum() == AttendanceStatus.HADIR &&
                    TimeAndPrayerUtils.evaluateCheckOutPunctuality(rec.checkOutTimeWib, effectiveConfig)?.isIssue == true
                AttendancePunctualityFilter.BELUM_PULANG -> rec.statusEnum() == AttendanceStatus.HADIR &&
                    rec.checkInTimeWib.isNotBlank() &&
                    rec.checkOutTimeWib.isBlank()
            }
            statusMatches && punctualityMatches
        }.sortedByDescending { "${it.dateKey}_${maxOf(it.checkOutTimeWib, it.dzuhurTimeWib, it.checkInTimeWib)}" }
    }
    val hasAttendanceExportData = filtered.isNotEmpty() || (scopedStudentsForExport.isNotEmpty() && selectedMonth.isNotBlank())

    val filterSummary = remember(selectedDate, selectedMonth, selectedClass, selectedStatusFilter, selectedPunctuality) {
        val period = when {
            selectedDate.isNotBlank() -> TimeAndPrayerUtils.formatReadableDate(selectedDate)
            selectedMonth.isNotBlank() -> TimeAndPrayerUtils.formatReadableMonth(selectedMonth)
            else -> "Semua Tanggal"
        }
        val cls = if (selectedClass.isBlank()) "Semua Kelas" else "Kelas $selectedClass"
        val st = selectedStatusFilter.label
        val punc = selectedPunctuality?.let { " • ${it.label}" }.orEmpty()
        "$period • $cls • $st$punc"
    }
    val fileSlug = remember(selectedDate, selectedMonth, selectedClass) {
        val cls = selectedClass.ifBlank { "semua" }.lowercase()
        val per = selectedDate.ifBlank { selectedMonth.ifBlank { "semua_waktu" } }
        "${cls}_$per"
    }
    val exporterLabel = exportedByName.ifBlank { role.label }

    val excelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExporting = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ReportExporter.exportAttendanceExcel(
                            outputStream = out,
                            schoolName = schoolName,
                            filterLabel = filterSummary,
                            exportedByLabel = exporterLabel,
                            records = filtered,
                            students = scopedStudentsForExport,
                            schoolConfig = effectiveConfig
                        )
                    } ?: error("Tidak dapat membuka file tujuan.")
                }
            }
            isExporting = false
            res.onSuccess {
                onMessage("Laporan Excel kehadiran (${filtered.size} data) berhasil disimpan.")
            }.onFailure {
                onMessage(it.localizedMessage ?: "Gagal mengekspor Excel kehadiran.")
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExporting = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ReportExporter.exportAttendancePdf(
                            outputStream = out,
                            schoolName = schoolName,
                            filterLabel = filterSummary,
                            exportedByLabel = exporterLabel,
                            records = filtered,
                            students = scopedStudentsForExport,
                            schoolConfig = effectiveConfig
                        )
                    } ?: error("Tidak dapat membuka file PDF tujuan.")
                }
            }
            isExporting = false
            res.onSuccess {
                onMessage("Laporan PDF kehadiran (${filtered.size} data) berhasil disimpan.")
            }.onFailure {
                onMessage(it.localizedMessage ?: "Gagal mengekspor PDF kehadiran.")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali")
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (role) {
                        UserRole.SISWA -> "Riwayat Kehadiran Saya"
                        UserRole.WALI_KELAS -> "Kehadiran Kelas ${assignedClassFilter ?: ""}"
                        UserRole.GURU_BK -> "Riwayat Kehadiran Semua Kelas"
                        UserRole.ADMIN, UserRole.PERPUSTAKAAN -> "Riwayat Kehadiran Siswa"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
                val headerSubtitle = if (role == UserRole.SISWA) {
                    "${filtered.size} catatan • Datang ${effectiveConfig.attendanceCheckInStartTime}–${effectiveConfig.attendanceCheckInEndTime} • Pulang ${effectiveConfig.attendanceCheckOutStartTime}–${effectiveConfig.attendanceCheckOutEndTime} WIB"
                } else {
                    "${monitoringSummary.presentStudentsCount} hadir • ${monitoringSummary.absentRecordsCount} tidak hadir • ${monitoringSummary.notScannedStudents.size} belum presensi"
                }
                Text(
                    text = headerSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val activeAttendanceFilterCount = listOf(
            selectedDate.isNotBlank(),
            selectedMonth.isNotBlank() && selectedMonth != currentMonthKey,
            assignedClassFilter.isNullOrBlank() && selectedClass.isNotBlank(),
            selectedStatusFilter != AttendanceStatusFilterOption.ALL,
            selectedPunctuality != null
        ).count { it }

        CollapsibleFilterSection(
            title = "Filter Kehadiran",
            activeSummary = filterSummary,
            activeCount = activeAttendanceFilterCount,
            onReset = {
                selectedDate = ""
                selectedMonth = currentMonthKey
                if (assignedClassFilter.isNullOrBlank()) selectedClass = ""
                selectedStatusFilter = AttendanceStatusFilterOption.ALL
                selectedPunctuality = null
            },
            testTag = "attendance_filter_toggle"
        ) {
            DateMonthFilterBar(
                selectedDate = selectedDate,
                selectedMonth = selectedMonth,
                availableDates = availableDates,
                availableMonths = availableMonths,
                onDateSelected = {
                    selectedDate = it
                    if (it.isNotBlank()) selectedMonth = ""
                },
                onMonthSelected = {
                    selectedMonth = it
                    if (it.isNotBlank()) selectedDate = ""
                },
                onClearAll = {
                    selectedDate = ""
                    selectedMonth = ""
                }
            )

            if (assignedClassFilter.isNullOrBlank() && role != UserRole.SISWA && availableClasses.isNotEmpty()) {
                ClassFilterBar(
                    selectedClass = selectedClass,
                    availableClasses = availableClasses,
                    onClassSelected = { selectedClass = it },
                    testTagPrefix = "attendance_class"
                )
            }

            val statusOptions = remember(
                role,
                monitoringSummary.absentRecordsCount,
                monitoringSummary.notScannedStudents.size
            ) {
                if (role == UserRole.SISWA) {
                    listOf(
                        DropdownOption(AttendanceStatusFilterOption.ALL, "Semua Status"),
                        DropdownOption(AttendanceStatusFilterOption.HADIR, "Hadir"),
                        DropdownOption(AttendanceStatusFilterOption.IZIN, "Izin"),
                        DropdownOption(AttendanceStatusFilterOption.SAKIT, "Sakit"),
                        DropdownOption(AttendanceStatusFilterOption.ALPHA, "Alpha")
                    )
                } else {
                    val combinedCount = monitoringSummary.absentRecordsCount + monitoringSummary.notScannedStudents.size
                    listOf(
                        DropdownOption(AttendanceStatusFilterOption.ALL, "Semua Status"),
                        DropdownOption(
                            AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED,
                            "Tidak Hadir & Belum Presensi ($combinedCount)"
                        ),
                        DropdownOption(
                            AttendanceStatusFilterOption.NOT_SCANNED_ONLY,
                            "Belum Presensi (${monitoringSummary.notScannedStudents.size})"
                        ),
                        DropdownOption(
                            AttendanceStatusFilterOption.ABSENT_RECORDS_ONLY,
                            "Tidak Hadir / Izin-Sakit-Alpha (${monitoringSummary.absentRecordsCount})"
                        ),
                        DropdownOption(AttendanceStatusFilterOption.HADIR, "Hadir"),
                        DropdownOption(AttendanceStatusFilterOption.IZIN, "Izin"),
                        DropdownOption(AttendanceStatusFilterOption.SAKIT, "Sakit"),
                        DropdownOption(AttendanceStatusFilterOption.ALPHA, "Alpha")
                    )
                }
            }
            val selectedStatusLabel = when (selectedStatusFilter) {
                AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED ->
                    "Tidak Hadir & Belum (${monitoringSummary.absentRecordsCount + monitoringSummary.notScannedStudents.size})"
                AttendanceStatusFilterOption.NOT_SCANNED_ONLY ->
                    "Belum Presensi (${monitoringSummary.notScannedStudents.size})"
                AttendanceStatusFilterOption.ABSENT_RECORDS_ONLY ->
                    "Tidak Hadir (${monitoringSummary.absentRecordsCount})"
                else -> selectedStatusFilter.label
            }
            val punctualityOptions = remember(lateTotalCount, earlyOutTotalCount, noCheckOutCount) {
                listOf(
                    DropdownOption<AttendancePunctualityFilter?>(null, "Semua Waktu"),
                    DropdownOption<AttendancePunctualityFilter?>(
                        AttendancePunctualityFilter.TERLAMBAT,
                        "Terlambat ($lateTotalCount)"
                    ),
                    DropdownOption<AttendancePunctualityFilter?>(
                        AttendancePunctualityFilter.PULANG_CEPAT,
                        "Pulang Cepat ($earlyOutTotalCount)"
                    ),
                    DropdownOption<AttendancePunctualityFilter?>(
                        AttendancePunctualityFilter.BELUM_PULANG,
                        "Belum Pulang ($noCheckOutCount)"
                    )
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterDropdownField(
                    label = "Status Kehadiran",
                    selectedLabel = selectedStatusLabel,
                    options = statusOptions,
                    selectedValue = selectedStatusFilter,
                    onOptionSelected = { next ->
                        selectedStatusFilter = next
                        if (next == AttendanceStatusFilterOption.NOT_SCANNED_ONLY ||
                            next == AttendanceStatusFilterOption.ABSENT_RECORDS_ONLY ||
                            next == AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED
                        ) {
                            selectedPunctuality = null
                        }
                    },
                    leadingIcon = Icons.Rounded.FilterList,
                    fieldTestTag = "attendance_status_dropdown",
                    modifier = Modifier.weight(1f)
                )
                FilterDropdownField(
                    label = "Keterangan Waktu",
                    selectedLabel = when (selectedPunctuality) {
                        null -> "Semua Waktu"
                        AttendancePunctualityFilter.TERLAMBAT -> "Terlambat ($lateTotalCount)"
                        AttendancePunctualityFilter.PULANG_CEPAT -> "Pulang Cepat ($earlyOutTotalCount)"
                        AttendancePunctualityFilter.BELUM_PULANG -> "Belum Pulang ($noCheckOutCount)"
                    },
                    options = punctualityOptions,
                    selectedValue = selectedPunctuality,
                    onOptionSelected = { next ->
                        selectedPunctuality = next
                        if (next != null && (
                                selectedStatusFilter == AttendanceStatusFilterOption.NOT_SCANNED_ONLY ||
                                selectedStatusFilter == AttendanceStatusFilterOption.ABSENT_RECORDS_ONLY ||
                                selectedStatusFilter == AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED
                            )
                        ) {
                            selectedStatusFilter = AttendanceStatusFilterOption.HADIR
                        }
                    },
                    leadingIcon = Icons.Rounded.AccessTime,
                    fieldTestTag = "attendance_punctuality_dropdown",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val checkScopeLabel = remember(monitoringSummary.targetCheckDateKey, monitoringSummary.checkingWholeMonthKey, todayKey) {
            when {
                monitoringSummary.targetCheckDateKey == todayKey ->
                    "Hari Ini (${TimeAndPrayerUtils.formatReadableDate(todayKey)})"
                monitoringSummary.targetCheckDateKey.isNotBlank() ->
                    TimeAndPrayerUtils.formatReadableDate(monitoringSummary.targetCheckDateKey)
                monitoringSummary.checkingWholeMonthKey.isNotBlank() ->
                    "Bulan ${TimeAndPrayerUtils.formatReadableMonth(monitoringSummary.checkingWholeMonthKey)}"
                else -> "Periode Terpilih"
            }
        }

        val showNotScannedSection = role != UserRole.SISWA && (
            selectedStatusFilter == AttendanceStatusFilterOption.NOT_SCANNED_ONLY ||
                selectedStatusFilter == AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED
            )
        val showRecordsSection = selectedStatusFilter != AttendanceStatusFilterOption.NOT_SCANNED_ONLY

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (role != UserRole.SISWA) {
                item(key = "attendance_export_bar") {
                    ExportReportBar(
                        hasData = hasAttendanceExportData,
                        isExporting = isExporting,
                        excelTag = "export_attendance_excel_button",
                        pdfTag = "export_attendance_pdf_button",
                        title = "Unduh Laporan Kehadiran Bulanan",
                        subtitle = "$filterSummary • Termasuk rekap & keterangan Terlambat/Pulang Cepat",
                        showThisMonthShortcut = selectedMonth != currentMonthKey || selectedDate.isNotBlank(),
                        onSelectThisMonth = {
                            selectedDate = ""
                            selectedMonth = currentMonthKey
                        },
                        onExportExcel = { excelLauncher.launch("laporan_kehadiran_${fileSlug}.xlsx") },
                        onExportPdf = { pdfLauncher.launch("laporan_kehadiran_${fileSlug}.pdf") }
                    )
                }
            }

            if (showNotScannedSection) {
                if (monitoringSummary.notScannedStudents.isNotEmpty()) {
                    item(key = "attendance_not_scanned_header") {
                        G7ExecutionSectionHeader(
                            title = "Belum Melaksanakan Presensi • $checkScopeLabel (${monitoringSummary.notScannedStudents.size} siswa)",
                            icon = Icons.Rounded.HourglassTop,
                            isPendingSection = true
                        )
                    }
                    items(
                        items = monitoringSummary.notScannedStudents,
                        key = { "not_scanned_${it.id.ifBlank { it.email }}_${it.identityNumber}" }
                    ) { student ->
                        AttendanceNotScannedStudentCard(
                            student = student,
                            scopeLabel = checkScopeLabel
                        )
                    }
                } else if (selectedStatusFilter == AttendanceStatusFilterOption.NOT_SCANNED_ONLY) {
                    item(key = "attendance_all_scanned_empty") {
                        EmptyStateCard(
                            title = "Semua Siswa Sudah Presensi",
                            description = "Seluruh siswa pada filter ini sudah tercatat kehadirannya pada $checkScopeLabel.",
                            icon = Icons.Rounded.CheckCircle
                        )
                    }
                }
            }

            if (showRecordsSection) {
                if (filtered.isEmpty()) {
                    if (!showNotScannedSection || monitoringSummary.notScannedStudents.isEmpty()) {
                        item(key = "attendance_records_empty") {
                            EmptyStateCard(
                                title = when (selectedStatusFilter) {
                                    AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED,
                                    AttendanceStatusFilterOption.ABSENT_RECORDS_ONLY -> "Tidak Ada Siswa Tidak Hadir"
                                    else -> "Belum Ada Riwayat Kehadiran"
                                },
                                description = when {
                                    role == UserRole.SISWA ->
                                        "Kehadiran datang dan pulang dicatat melalui pemindaian wajah atau QR/Kode Balok di akun Admin dan tampil otomatis secara realtime."
                                    selectedStatusFilter == AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED ||
                                        selectedStatusFilter == AttendanceStatusFilterOption.ABSENT_RECORDS_ONLY ->
                                        "Tidak ada siswa dengan status Izin, Sakit, Alpha, atau belum presensi pada filter ini."
                                    else -> "Belum ada data kehadiran yang sesuai dengan filter saat ini."
                                },
                                icon = if (selectedStatusFilter == AttendanceStatusFilterOption.ABSENT_OR_NOT_SCANNED ||
                                    selectedStatusFilter == AttendanceStatusFilterOption.ABSENT_RECORDS_ONLY
                                ) Icons.Rounded.CheckCircle else Icons.Rounded.History
                            )
                        }
                    }
                } else {
                    if (showNotScannedSection) {
                        item(key = "attendance_absent_records_header") {
                            G7ExecutionSectionHeader(
                                title = "Tercatat Tidak Hadir / Izin / Sakit / Alpha (${filtered.size} catatan)",
                                icon = Icons.Rounded.WarningAmber,
                                isPendingSection = true
                            )
                        }
                    }
                    items(filtered, key = { it.id }) { rec ->
                        val tone = when (rec.statusEnum()) {
                            AttendanceStatus.HADIR -> BadgeTone.SUCCESS
                            AttendanceStatus.IZIN -> BadgeTone.PRIMARY
                            AttendanceStatus.SAKIT -> BadgeTone.WARNING
                            AttendanceStatus.ALPHA -> BadgeTone.DANGER
                        }
                        val isHadir = rec.statusEnum() == AttendanceStatus.HADIR
                        val checkInEval = if (isHadir) {
                            TimeAndPrayerUtils.evaluateCheckInPunctuality(rec.checkInTimeWib, effectiveConfig)
                        } else null
                        val checkOutEval = if (isHadir) {
                            TimeAndPrayerUtils.evaluateCheckOutPunctuality(rec.checkOutTimeWib, effectiveConfig)
                        } else null

                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().testTag("attendance_history_card_${rec.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rec.studentName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Kelas ${rec.className} • ${TimeAndPrayerUtils.formatReadableDate(rec.dateKey)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        StatusBadge(rec.statusEnum().label, tone)
                                        if (rec.dzuhurTimeWib.isNotBlank()) {
                                            StatusBadge(
                                                text = if (rec.dzuhurOnTime) "Dzuhur ${rec.dzuhurTimeWib}" else "Dzuhur ${rec.dzuhurTimeWib} (Terlambat)",
                                                tone = if (rec.dzuhurOnTime) BadgeTone.SUCCESS else BadgeTone.WARNING
                                            )
                                        }
                                        if (checkInEval?.isIssue == true) {
                                            StatusBadge(checkInEval.label, BadgeTone.DANGER)
                                        }
                                        if (checkOutEval?.isIssue == true) {
                                            StatusBadge(checkOutEval.label, BadgeTone.WARNING)
                                        }
                                    }
                                }
                                if (isHadir) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val inLabel = buildString {
                                            append("Datang: ")
                                            append(if (rec.checkInTimeWib.isBlank()) "-" else "${rec.checkInTimeWib} WIB")
                                            if (checkInEval != null) append(" (${checkInEval.label})")
                                        }
                                        val outLabel = buildString {
                                            append("Pulang: ")
                                            append(if (rec.checkOutTimeWib.isBlank()) "-" else "${rec.checkOutTimeWib} WIB")
                                            if (checkOutEval != null) append(" (${checkOutEval.label})")
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = inLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (checkInEval?.isIssue == true) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = outLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (checkOutEval?.isIssue == true) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                fontWeight = FontWeight.Medium
                                            )
                                            if (rec.dzuhurTimeWib.isNotBlank()) {
                                                Text(
                                                    text = "Shalat Dzuhur: ${rec.dzuhurTimeWib} WIB (${if (rec.dzuhurOnTime) "Tepat Waktu" else "Terlambat"}) • Tersinkron ke G7KAIH",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Text(
                                        text = buildString {
                                            append("Datang: ${rec.checkInTimeWib.ifBlank { "-" }}  •  Pulang: ${rec.checkOutTimeWib.ifBlank { "-" }}")
                                            if (rec.dzuhurTimeWib.isNotBlank()) append("  •  Dzuhur: ${rec.dzuhurTimeWib} WIB")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (rec.faceMatchScore > 0.0) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (rec.faceMatchScore >= 0.999 && rec.notes.contains("QR", ignoreCase = true)) {
                                                "QR / Kode Balok"
                                            } else {
                                                "Wajah ${(rec.faceMatchScore * 100).toInt()}%"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.LocationOn, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(Modifier.width(2.dp))
                                            Text(
                                                text = if (rec.withinRadius) "Dalam Area (${rec.distanceMeters.toInt()} m)" else "Luar Area (${rec.distanceMeters.toInt()} m)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (rec.notes.isNotBlank()) {
                                    Text(
                                        text = rec.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceNotScannedStudentCard(
    student: UserAccount,
    scopeLabel: String
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.24f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_not_scanned_card_${student.id.ifBlank { student.email }}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(student.fullName, style = MaterialTheme.typography.titleSmall)
                    val subtitle = buildString {
                        append("Kelas ${student.className}")
                        if (student.identityNumber.isNotBlank()) append(" • NISN ${student.identityNumber}")
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusBadge(
                    text = "Belum Presensi",
                    tone = BadgeTone.DANGER
                )
            }
            Text(
                text = "Belum melaksanakan presensi wajah atau QR/Kode Balok pada $scopeLabel.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun G7KaihMonitoringScreen(
    role: UserRole,
    logs: List<G7KaihLog>,
    students: List<UserAccount> = emptyList(),
    schoolConfig: SchoolConfig? = null,
    assignedClassFilter: String? = null,
    schoolName: String = "SMP Negeri 3 Ponggok",
    exportedByName: String = "",
    onMessage: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
    onPeriodScopeChanged: (dateKey: String, monthKey: String) -> Unit = { _, _ -> },
    onDisposeResetScope: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val todayKey = remember { TimeAndPrayerUtils.todayDateKeyWib() }
    var selectedDate by remember { mutableStateOf(todayKey) }
    var selectedMonth by remember { mutableStateOf("") }
    var selectedClass by remember(assignedClassFilter) { mutableStateOf(assignedClassFilter ?: "") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedExecutionFilter by remember { mutableStateOf(G7ExecutionFilter.SEMUA) }
    var showMissingExpanded by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    LaunchedEffect(selectedDate, selectedMonth) {
        onPeriodScopeChanged(selectedDate, selectedMonth)
    }
    DisposableEffect(Unit) {
        onDispose { onDisposeResetScope() }
    }

    val scopedLogs = remember(logs, assignedClassFilter) {
        if (!assignedClassFilter.isNullOrBlank()) {
            logs.filter { it.className.equals(assignedClassFilter, ignoreCase = true) }
        } else {
            logs
        }
    }

    val scopedStudents = remember(students, assignedClassFilter, selectedClass) {
        students.filter { it.role == UserRole.SISWA.name && it.active }
            .filter { assignedClassFilter.isNullOrBlank() || it.className.equals(assignedClassFilter, ignoreCase = true) }
            .filter { selectedClass.isBlank() || it.className.equals(selectedClass, ignoreCase = true) }
    }

    val availableClasses = remember(scopedLogs, students, assignedClassFilter) {
        val fromLogs = scopedLogs.map { it.className }
        val fromStudents = students.filter {
            (it.role == UserRole.SISWA.name || it.role == UserRole.WALI_KELAS.name) &&
                (assignedClassFilter.isNullOrBlank() || it.className.equals(assignedClassFilter, ignoreCase = true))
        }.map { it.className }
        (fromLogs + fromStudents)
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val availableDates = remember(scopedLogs) {
        scopedLogs.map { it.dateKey }.distinct().sortedDescending()
    }
    val availableMonths = remember(scopedLogs) {
        scopedLogs.map { it.monthKey }.distinct().sortedDescending()
    }

    val filtered = remember(scopedLogs, selectedDate, selectedMonth, selectedClass, searchQuery) {
        val q = searchQuery.trim()
        scopedLogs.filter { log ->
            (selectedDate.isBlank() || log.dateKey == selectedDate) &&
                (selectedMonth.isBlank() || log.monthKey == selectedMonth) &&
                (selectedClass.isBlank() || log.className.equals(selectedClass, ignoreCase = true)) &&
                (q.isBlank() || log.studentName.contains(q, ignoreCase = true) || log.className.contains(q, ignoreCase = true))
        }.sortedByDescending { "${it.dateKey}_${it.completedCount}" }
    }

    val alertDate = remember(selectedDate) {
        selectedDate.ifBlank { TimeAndPrayerUtils.todayDateKeyWib() }
    }
    val nowWib = remember(alertDate, logs.size) { TimeAndPrayerUtils.currentTimeWib() }

    val monitoringSummary = remember(
        students,
        logs,
        schoolConfig,
        selectedDate,
        selectedMonth,
        selectedClass,
        assignedClassFilter,
        searchQuery,
        todayKey,
        nowWib
    ) {
        G7KaihMonitoringHelper.computeMonitoringSummary(
            students = students,
            logs = logs,
            config = schoolConfig,
            selectedDate = selectedDate,
            selectedMonth = selectedMonth,
            selectedClass = selectedClass,
            assignedClassFilter = assignedClassFilter,
            searchQuery = searchQuery,
            todayDateKey = todayKey,
            nowWib = nowWib
        )
    }

    val missingG7Students = remember(monitoringSummary, selectedDate) {
        if (selectedDate.isBlank()) emptyList()
        else monitoringSummary.notDoneEntries.mapNotNull { it.student }
    }

    val overdueAlerts = remember(scopedStudents, scopedLogs, schoolConfig, alertDate, nowWib) {
        TimeAndPrayerUtils.computeStaffG7OverdueAlerts(
            students = scopedStudents,
            logs = scopedLogs,
            config = schoolConfig,
            dateKey = alertDate,
            nowWib = nowWib
        )
    }

    val filterSummary = remember(selectedDate, selectedMonth, selectedClass) {
        val period = when {
            selectedDate.isNotBlank() -> TimeAndPrayerUtils.formatReadableDate(selectedDate)
            selectedMonth.isNotBlank() -> TimeAndPrayerUtils.formatReadableMonth(selectedMonth)
            else -> "Semua Tanggal"
        }
        val cls = if (selectedClass.isBlank()) "Semua Kelas" else "Kelas $selectedClass"
        "$period • $cls"
    }
    val periodLabel = remember(selectedDate, selectedMonth, todayKey) {
        when {
            selectedDate == todayKey && selectedMonth.isBlank() -> "Hari Ini (${TimeAndPrayerUtils.formatReadableDate(todayKey)})"
            selectedDate.isNotBlank() -> TimeAndPrayerUtils.formatReadableDate(selectedDate)
            selectedMonth.isNotBlank() -> TimeAndPrayerUtils.formatReadableMonth(selectedMonth)
            else -> "Keseluruhan Riwayat"
        }
    }
    val fileSlug = remember(selectedDate, selectedMonth, selectedClass) {
        val cls = selectedClass.ifBlank { "semua" }.lowercase()
        val per = selectedDate.ifBlank { selectedMonth.ifBlank { "semua_waktu" } }
        "${cls}_$per"
    }
    val exporterLabel = exportedByName.ifBlank { role.label }

    val excelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExporting = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ReportExporter.exportG7KaihExcel(
                            outputStream = out,
                            schoolName = schoolName,
                            filterLabel = filterSummary,
                            exportedByLabel = exporterLabel,
                            logs = filtered,
                            missingStudents = missingG7Students
                        )
                    } ?: error("Tidak dapat membuka file Excel tujuan.")
                }
            }
            isExporting = false
            res.onSuccess {
                onMessage("Laporan Excel G7KAIH (${filtered.size} laporan) berhasil disimpan.")
            }.onFailure {
                onMessage(it.localizedMessage ?: "Gagal mengekspor Excel G7KAIH.")
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExporting = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ReportExporter.exportG7KaihPdf(
                            outputStream = out,
                            schoolName = schoolName,
                            filterLabel = filterSummary,
                            exportedByLabel = exporterLabel,
                            logs = filtered,
                            missingStudents = missingG7Students
                        )
                    } ?: error("Tidak dapat membuka file PDF tujuan.")
                }
            }
            isExporting = false
            res.onSuccess {
                onMessage("Laporan PDF G7KAIH (${filtered.size} laporan) berhasil disimpan.")
            }.onFailure {
                onMessage(it.localizedMessage ?: "Gagal mengekspor PDF G7KAIH.")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali")
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (role) {
                        UserRole.WALI_KELAS -> "Pantau & Riwayat G7KAIH Kelas ${assignedClassFilter ?: ""}"
                        UserRole.GURU_BK -> "Pantau & Riwayat G7KAIH Semua Kelas"
                        else -> "Pantau & Riwayat G7KAIH"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "${monitoringSummary.executedRosterCount}/${monitoringSummary.totalStudents} siswa sudah melaksanakan • ${monitoringSummary.notExecutedRosterCount} belum",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val activeG7FilterCount = listOf(
            searchQuery.isNotBlank(),
            selectedDate != todayKey || selectedMonth.isNotBlank(),
            assignedClassFilter.isNullOrBlank() && selectedClass.isNotBlank(),
            selectedExecutionFilter != G7ExecutionFilter.SEMUA
        ).count { it }

        CollapsibleFilterSection(
            title = "Filter & Pencarian G7KAIH",
            activeSummary = "$filterSummary • ${selectedExecutionFilter.label}",
            activeCount = activeG7FilterCount,
            onReset = {
                searchQuery = ""
                selectedDate = todayKey
                selectedMonth = ""
                if (assignedClassFilter.isNullOrBlank()) selectedClass = ""
                selectedExecutionFilter = G7ExecutionFilter.SEMUA
            },
            testTag = "g7_monitoring_filter_toggle"
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Cari nama siswa, NISN, atau kelas") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("g7_search_student_input")
            )

            val periodModeLabel = when {
                selectedDate == todayKey && selectedMonth.isBlank() -> "Hari Ini"
                selectedDate.isBlank() && selectedMonth.isBlank() -> "Riwayat Semua (${scopedLogs.size})"
                selectedDate.isNotBlank() -> TimeAndPrayerUtils.formatReadableDate(selectedDate)
                else -> TimeAndPrayerUtils.formatReadableMonth(selectedMonth)
            }
            val periodOptions = remember(scopedLogs.size) {
                listOf(
                    DropdownOption("TODAY", "Hari Ini"),
                    DropdownOption("ALL", "Riwayat Semua (${scopedLogs.size})")
                )
            }
            val activePeriodValue = when {
                selectedDate == todayKey && selectedMonth.isBlank() -> "TODAY"
                selectedDate.isBlank() && selectedMonth.isBlank() -> "ALL"
                else -> "CUSTOM"
            }
            FilterDropdownField(
                label = "Mode Tampilan Periode",
                selectedLabel = periodModeLabel,
                options = periodOptions,
                selectedValue = activePeriodValue,
                onOptionSelected = { mode ->
                    if (mode == "TODAY") {
                        selectedDate = todayKey
                        selectedMonth = ""
                    } else {
                        selectedDate = ""
                        selectedMonth = ""
                    }
                },
                leadingIcon = Icons.Rounded.WbSunny,
                fieldTestTag = "g7_view_mode_dropdown",
                modifier = Modifier.fillMaxWidth()
            )

            DateMonthFilterBar(
                selectedDate = selectedDate,
                selectedMonth = selectedMonth,
                availableDates = availableDates,
                availableMonths = availableMonths,
                onDateSelected = {
                    selectedDate = it
                    if (it.isNotBlank()) selectedMonth = ""
                },
                onMonthSelected = {
                    selectedMonth = it
                    if (it.isNotBlank()) selectedDate = ""
                },
                onClearAll = {
                    selectedDate = ""
                    selectedMonth = ""
                }
            )

            if (assignedClassFilter.isNullOrBlank() && availableClasses.isNotEmpty()) {
                ClassFilterBar(
                    selectedClass = selectedClass,
                    availableClasses = availableClasses,
                    onClassSelected = { selectedClass = it },
                    testTagPrefix = "g7_class"
                )
            }

            val sudahLabelCount = if (selectedDate.isNotBlank()) {
                monitoringSummary.doneEntries.size
            } else {
                monitoringSummary.executedRosterCount
            }
            val execOptions = listOf(
                DropdownOption(G7ExecutionFilter.SEMUA, "Semua (${monitoringSummary.totalStudents})"),
                DropdownOption(G7ExecutionFilter.SUDAH, "Sudah Melaksanakan ($sudahLabelCount)"),
                DropdownOption(G7ExecutionFilter.BELUM, "Belum Melaksanakan (${monitoringSummary.notDoneEntries.size})")
            )
            val selectedExecLabel = when (selectedExecutionFilter) {
                G7ExecutionFilter.SEMUA -> "Semua (${monitoringSummary.totalStudents})"
                G7ExecutionFilter.SUDAH -> "Sudah Melaksanakan ($sudahLabelCount)"
                G7ExecutionFilter.BELUM -> "Belum Melaksanakan (${monitoringSummary.notDoneEntries.size})"
            }
            FilterDropdownField(
                label = "Filter Pelaksanaan G7KAIH",
                selectedLabel = selectedExecLabel,
                options = execOptions,
                selectedValue = selectedExecutionFilter,
                onOptionSelected = { selectedExecutionFilter = it },
                leadingIcon = Icons.Rounded.Groups,
                fieldTestTag = "g7_exec_filter_dropdown",
                modifier = Modifier.fillMaxWidth()
            )
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {

            if (role != UserRole.SISWA) {
                item(key = "g7_export_bar") {
                    ExportReportBar(
                        hasData = filtered.isNotEmpty() || missingG7Students.isNotEmpty(),
                        isExporting = isExporting,
                        excelTag = "export_g7_excel_button",
                        pdfTag = "export_g7_pdf_button",
                        onExportExcel = { excelLauncher.launch("monitoring_g7kaih_${fileSlug}.xlsx") },
                        onExportPdf = { pdfLauncher.launch("monitoring_g7kaih_${fileSlug}.pdf") }
                    )
                }
            }

            if (overdueAlerts.isNotEmpty()) {
                item(key = "g7_overdue_alerts_card") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showMissingExpanded = !showMissingExpanded }
                            .testTag("monitoring_missing_g7_card")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.WarningAmber, null, tint = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Notifikasi G7KAIH: ${overdueAlerts.size} Siswa Melewati Batas Waktu",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Text(
                                            text = "${TimeAndPrayerUtils.formatReadableDate(alertDate)} • Pukul $nowWib WIB (ketuk untuk rincian)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (showMissingExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "Lihat daftar siswa terlewat G7KAIH",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            AnimatedVisibility(visible = showMissingExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    overdueAlerts.take(25).forEach { alert ->
                                        val missedSummary = alert.overdueWarnings.joinToString(", ") { it.title }
                                        Text(
                                            text = "• ${alert.student.fullName} (Kelas ${alert.student.className}): $missedSummary",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    if (overdueAlerts.size > 25) {
                                        Text(
                                            text = "... dan ${overdueAlerts.size - 25} siswa lainnya",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (selectedDate.isNotBlank()) {
                val showDone = selectedExecutionFilter == G7ExecutionFilter.SEMUA ||
                    selectedExecutionFilter == G7ExecutionFilter.SUDAH
                val showPending = selectedExecutionFilter == G7ExecutionFilter.SEMUA ||
                    selectedExecutionFilter == G7ExecutionFilter.BELUM

                if (showDone) {
                    if (monitoringSummary.doneEntries.isNotEmpty()) {
                        item(key = "g7_section_done_header") {
                            G7ExecutionSectionHeader(
                                title = "Sudah Melaksanakan (${monitoringSummary.doneEntries.size})",
                                icon = Icons.Rounded.CheckCircle,
                                isPendingSection = false
                            )
                        }
                        items(
                            items = monitoringSummary.doneEntries,
                            key = { "done_${it.stableKey}_${it.log?.id ?: ""}" }
                        ) { entry ->
                            entry.log?.let { log ->
                                G7MonitoringStudentCard(log = log, studentEntry = entry)
                            }
                        }
                    } else if (selectedExecutionFilter == G7ExecutionFilter.SUDAH) {
                        item(key = "g7_empty_done_state") {
                            EmptyStateCard(
                                title = "Belum Ada Siswa yang Melaksanakan",
                                description = "Belum ada siswa pada filter ini yang mencatat aktivitas G7KAIH pada ${TimeAndPrayerUtils.formatReadableDate(selectedDate)}.",
                                icon = Icons.Rounded.WbSunny
                            )
                        }
                    }
                }

                if (showPending) {
                    if (monitoringSummary.notDoneEntries.isNotEmpty()) {
                        item(key = "g7_section_pending_header") {
                            G7ExecutionSectionHeader(
                                title = "Belum Melaksanakan (${monitoringSummary.notDoneEntries.size})",
                                icon = Icons.Rounded.HourglassTop,
                                isPendingSection = true
                            )
                        }
                        items(
                            items = monitoringSummary.notDoneEntries,
                            key = { "pending_${it.stableKey}" }
                        ) { entry ->
                            G7NotExecutedStudentCard(
                                entry = entry,
                                periodLabel = TimeAndPrayerUtils.formatReadableDate(selectedDate)
                            )
                        }
                    } else if (selectedExecutionFilter == G7ExecutionFilter.BELUM) {
                        item(key = "g7_empty_pending_state") {
                            EmptyStateCard(
                                title = "Semua Siswa Sudah Melaksanakan",
                                description = "Seluruh siswa pada filter ini sudah melaksanakan minimal satu kegiatan G7KAIH pada ${TimeAndPrayerUtils.formatReadableDate(selectedDate)}.",
                                icon = Icons.Rounded.CheckCircle
                            )
                        }
                    }
                }

                if (selectedExecutionFilter == G7ExecutionFilter.SEMUA &&
                    monitoringSummary.doneEntries.isEmpty() &&
                    monitoringSummary.notDoneEntries.isEmpty()
                ) {
                    item(key = "g7_empty_all_state") {
                        EmptyStateCard(
                            title = "Belum Ada Data Siswa atau G7KAIH",
                            description = "Tidak ditemukan siswa aktif maupun catatan 7 kebiasaan pada tanggal atau filter terpilih.",
                            icon = Icons.Rounded.WbSunny
                        )
                    }
                }
            } else {
                val periodTargetText = if (selectedMonth.isNotBlank()) {
                    TimeAndPrayerUtils.formatReadableMonth(selectedMonth)
                } else {
                    "keseluruhan riwayat"
                }
                val showDone = selectedExecutionFilter == G7ExecutionFilter.SEMUA ||
                    selectedExecutionFilter == G7ExecutionFilter.SUDAH
                val showPending = selectedExecutionFilter == G7ExecutionFilter.SEMUA ||
                    selectedExecutionFilter == G7ExecutionFilter.BELUM

                if (showPending) {
                    if (monitoringSummary.notDoneEntries.isNotEmpty()) {
                        item(key = "g7_section_hist_pending_header") {
                            G7ExecutionSectionHeader(
                                title = "Belum Melaksanakan pada $periodTargetText (${monitoringSummary.notDoneEntries.size} siswa)",
                                icon = Icons.Rounded.HourglassTop,
                                isPendingSection = true
                            )
                        }
                        items(
                            items = monitoringSummary.notDoneEntries,
                            key = { "hist_pending_${it.stableKey}" }
                        ) { entry ->
                            G7NotExecutedStudentCard(
                                entry = entry,
                                periodLabel = periodTargetText
                            )
                        }
                    } else if (selectedExecutionFilter == G7ExecutionFilter.BELUM) {
                        item(key = "g7_empty_hist_pending") {
                            EmptyStateCard(
                                title = "Semua Siswa Sudah Mengisi",
                                description = "Seluruh siswa pada filter ini sudah memiliki catatan G7KAIH pada $periodTargetText.",
                                icon = Icons.Rounded.CheckCircle
                            )
                        }
                    }
                }

                if (showDone) {
                    if (monitoringSummary.periodHistoryLogs.isNotEmpty()) {
                        item(key = "g7_section_hist_done_header") {
                            G7ExecutionSectionHeader(
                                title = "Sudah Melaksanakan (${monitoringSummary.executedRosterCount} siswa • ${monitoringSummary.periodHistoryLogs.size} catatan)",
                                icon = Icons.Rounded.CheckCircle,
                                isPendingSection = false
                            )
                        }
                        items(
                            items = monitoringSummary.periodHistoryLogs,
                            key = { "hist_log_${it.id}_${it.dateKey}_${it.studentAccountId}" }
                        ) { log ->
                            G7MonitoringStudentCard(log = log, studentEntry = null)
                        }
                    } else if (selectedExecutionFilter == G7ExecutionFilter.SUDAH) {
                        item(key = "g7_empty_hist_done") {
                            EmptyStateCard(
                                title = "Belum Ada Aktivitas G7KAIH",
                                description = "Belum ada siswa yang melaporkan 7 kebiasaan pada $periodTargetText atau filter terpilih.",
                                icon = Icons.Rounded.WbSunny
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun G7ExecutionSectionHeader(
    title: String,
    icon: ImageVector,
    isPendingSection: Boolean
) {
    val tint = if (isPendingSection) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint
        )
    }
}

@Composable
private fun G7NotExecutedStudentCard(
    entry: G7StudentExecutionEntry,
    periodLabel: String
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.24f)
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("g7_pending_student_card_${entry.stableKey}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.studentName, style = MaterialTheme.typography.titleSmall)
                    val identitySubtitle = buildString {
                        append("Kelas ${entry.className}")
                        if (entry.nisn.isNotBlank()) append(" • NISN ${entry.nisn}")
                    }
                    Text(
                        text = identitySubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusBadge(
                    text = "Belum Melaksanakan",
                    tone = BadgeTone.DANGER
                )
            }

            Text(
                text = "Belum ada kegiatan G7KAIH yang dicatat pada $periodLabel.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (entry.overdueTitles.isNotEmpty()) {
                Text(
                    text = "Terlewat batas waktu: ${entry.overdueTitles.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Text(
                text = "Belum dikerjakan: ${entry.breakdown.missingHabits.joinToString(", ")}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun G7MonitoringStudentCard(
    log: G7KaihLog,
    studentEntry: G7StudentExecutionEntry? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val breakdown = remember(log, studentEntry) {
        studentEntry?.breakdown ?: G7KaihMonitoringHelper.analyzeLog(log)
    }
    val progress = (breakdown.completedCount.toFloat() / 7f).coerceIn(0f, 1f)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag("g7_done_student_card_${log.id.ifBlank { log.studentAccountId }}_${log.dateKey}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(log.studentName, style = MaterialTheme.typography.titleSmall)
                    val sub = buildString {
                        append("Kelas ${log.className}")
                        if (studentEntry?.nisn?.isNotBlank() == true) append(" • NISN ${studentEntry.nisn}")
                        append(" • ${TimeAndPrayerUtils.formatReadableDate(log.dateKey)}")
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(
                    text = if (breakdown.completedCount >= 7) {
                        "Lengkap 7/7"
                    } else {
                        "${breakdown.completedCount}/7 Kebiasaan"
                    },
                    tone = if (breakdown.completedCount >= 6) BadgeTone.SUCCESS else if (breakdown.completedCount >= 3) BadgeTone.PRIMARY else BadgeTone.WARNING
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Tutup detail" else "Lihat detail"
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(7.dp)
            )

            if (breakdown.doneHabits.isNotEmpty()) {
                Text(
                    text = "Sudah: ${breakdown.doneHabits.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
            if (breakdown.missingHabits.isNotEmpty()) {
                Text(
                    text = "Belum: ${breakdown.missingHabits.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    HabitSummaryLine(
                        "1. Bangun Pagi",
                        if (log.wakeUpDone) "${log.wakeUpTimeWib} WIB (${if (log.wakeUpOnTime) "Tepat Waktu" else "Terlambat"})" else "Belum"
                    )
                    HabitSummaryLine(
                        "2. Beribadah (${log.religion})",
                        if (log.religion.equals("Islam", true)) {
                            val prayers = listOfNotNull(
                                if (log.worshipSubuhTime.isNotBlank()) "Subuh ${log.worshipSubuhTime}" else null,
                                if (log.worshipDzuhurTime.isNotBlank()) {
                                    "Dzuhur ${log.worshipDzuhurTime}${if (log.worshipDzuhurSource == "PRESENSI_SEKOLAH") " (Presensi Sekolah)" else ""}"
                                } else null,
                                if (log.worshipAsharTime.isNotBlank()) "Ashar ${log.worshipAsharTime}" else null,
                                if (log.worshipMaghribTime.isNotBlank()) "Maghrib ${log.worshipMaghribTime}" else null,
                                if (log.worshipIsyaTime.isNotBlank()) "Isya ${log.worshipIsyaTime}" else null
                            )
                            if (prayers.isEmpty()) "Belum diisi" else prayers.joinToString(", ")
                        } else {
                            if (log.worshipDone) "${log.worshipGeneralTime} WIB - ${log.worshipGeneralNote}" else "Belum"
                        }
                    )
                    HabitSummaryLine(
                        "3. Berolahraga",
                        if (log.exerciseDone) "${log.exerciseType.ifBlank { "Olahraga Pagi" }} (${log.exerciseTimeWib} WIB)" else "Belum"
                    )
                    val meals = listOfNotNull(
                        if (log.mealBreakfastDone) "Pagi" else null,
                        if (log.mealLunchDone) "Siang" else null,
                        if (log.mealDinnerDone) "Malam" else null
                    )
                    HabitSummaryLine(
                        "4. Makan Sehat (${meals.size}/3)",
                        if (meals.isEmpty()) "Belum diisi" else "${meals.joinToString(", ")} ${if (log.mealMenuNote.isNotBlank()) "• ${log.mealMenuNote}" else ""}"
                    )
                    val studyExtras = listOfNotNull(
                        if (log.libraryBorrowedBookTitle.isNotBlank()) {
                            "Pinjam Buku: ${log.libraryBorrowedBookTitle}${if (log.libraryBorrowedTimeWib.isNotBlank()) " (${log.libraryBorrowedTimeWib} WIB)" else ""}"
                        } else null,
                        if (log.libraryVisitDone) {
                            "Kunjungan Perpus${if (log.libraryVisitTimeWib.isNotBlank()) " (${log.libraryVisitTimeWib} WIB)" else ""}"
                        } else null
                    )
                    HabitSummaryLine(
                        "5. Gemar Belajar",
                        if (log.studyDone) {
                            buildString {
                                append("${log.studyTimeWib.ifBlank { "-" }} WIB • ${log.studySubject.ifBlank { "Belajar Mandiri" }}")
                                if (studyExtras.isNotEmpty()) append(" • ${studyExtras.joinToString(" • ")}")
                            }
                        } else "Belum"
                    )
                    HabitSummaryLine(
                        "6. Bermasyarakat",
                        if (log.communityDone) "${log.communityTimeWib} WIB • ${log.communityActivity}" else "Belum"
                    )
                    if (log.communityPhotoBase64.isNotBlank()) {
                        Base64PhotoCard(
                            base64 = log.communityPhotoBase64,
                            contentDescription = "Foto Bermasyarakat ${log.studentName}",
                            height = 170.dp
                        )
                    }
                    HabitSummaryLine(
                        "7. Tidur Cepat (20:00-22:00)",
                        if (log.sleepDone) "${log.sleepTimeWib} WIB (${if (log.sleepOnTime) "Tepat Waktu" else "Di luar jadwal"})" else "Belum"
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitSummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(0.44f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.56f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeaveApprovalScreen(
    role: UserRole,
    requests: List<LeaveRequest>,
    students: List<UserAccount> = emptyList(),
    assignedClassFilter: String? = null,
    isBusy: Boolean,
    onReview: (LeaveRequest, LeaveStatus, String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    var reviewing by remember { mutableStateOf<Pair<LeaveRequest, LeaveStatus>?>(null) }
    var reviewNote by remember { mutableStateOf("") }
    var selectedClass by remember(assignedClassFilter) { mutableStateOf(assignedClassFilter ?: "") }
    var selectedStatus by remember { mutableStateOf<LeaveStatus?>(null) }

    val availableClasses = remember(requests, students, assignedClassFilter) {
        val fromReqs = requests.map { it.className }
        val fromStudents = students.filter {
            (it.role == UserRole.SISWA.name || it.role == UserRole.WALI_KELAS.name) &&
                (assignedClassFilter.isNullOrBlank() || it.className.equals(assignedClassFilter, ignoreCase = true))
        }.map { it.className }
        (fromReqs + fromStudents)
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val scoped = remember(requests, assignedClassFilter, selectedClass, selectedStatus) {
        val classFilter = assignedClassFilter?.takeIf { it.isNotBlank() } ?: selectedClass
        requests.filter { req ->
            (classFilter.isBlank() || req.className.equals(classFilter, ignoreCase = true)) &&
                (selectedStatus == null || req.status == selectedStatus!!.name)
        }.sortedByDescending { it.startDate }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali")
                }
            }
            Column {
                Text(
                    text = if (role == UserRole.WALI_KELAS) "Verifikasi Izin Kelas ${assignedClassFilter ?: ""}"
                    else "Verifikasi Izin & Sakit Siswa",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Verifikator: ${role.label} • ${scoped.count { it.status == LeaveStatus.MENUNGGU.name }} menunggu persetujuan",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val activeLeaveFilterCount = listOf(
            assignedClassFilter.isNullOrBlank() && selectedClass.isNotBlank(),
            selectedStatus != null
        ).count { it }
        val leaveFilterSummary = listOfNotNull(
            if (assignedClassFilter.isNullOrBlank() && selectedClass.isNotBlank()) "Kelas $selectedClass" else null,
            selectedStatus?.label
        ).ifEmpty { listOf("Semua Kelas • Semua Status") }.joinToString(" • ")

        CollapsibleFilterSection(
            title = "Filter Izin & Sakit",
            activeSummary = leaveFilterSummary,
            activeCount = activeLeaveFilterCount,
            onReset = {
                if (assignedClassFilter.isNullOrBlank()) selectedClass = ""
                selectedStatus = null
            },
            testTag = "leave_approval_filter_toggle"
        ) {
            if (assignedClassFilter.isNullOrBlank() && availableClasses.isNotEmpty()) {
                ClassFilterBar(
                    selectedClass = selectedClass,
                    availableClasses = availableClasses,
                    onClassSelected = { selectedClass = it },
                    testTagPrefix = "leave_class"
                )
            }

            val leaveStatusOptions = remember {
                listOf(DropdownOption<LeaveStatus?>(null, "Semua Status")) +
                    LeaveStatus.entries.map { DropdownOption<LeaveStatus?>(it, it.label) }
            }
            FilterDropdownField(
                label = "Filter Status Izin",
                selectedLabel = selectedStatus?.label ?: "Semua Status",
                options = leaveStatusOptions,
                selectedValue = selectedStatus,
                onOptionSelected = { selectedStatus = it },
                leadingIcon = Icons.Rounded.FilterList,
                fieldTestTag = "leave_status_dropdown",
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (scoped.isEmpty()) {
            EmptyStateCard(
                title = "Belum Ada Pengajuan Izin",
                description = "Pengajuan izin atau sakit yang dikirim siswa akan tampil di sini.",
                icon = Icons.Rounded.NoteAlt
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(scoped, key = { it.id }) { req ->
                    val tone = when (req.statusEnum()) {
                        LeaveStatus.MENUNGGU -> BadgeTone.WARNING
                        LeaveStatus.DISETUJUI -> BadgeTone.SUCCESS
                        LeaveStatus.DITOLAK -> BadgeTone.DANGER
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${req.studentName} (${req.className})", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${req.typeEnum().label} • ${req.startDate} s.d. ${req.endDate}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                StatusBadge(req.statusEnum().label, tone)
                            }
                            Text(req.reason, style = MaterialTheme.typography.bodyMedium)

                            if (req.attachmentBase64.isNotBlank()) {
                                Base64PhotoCard(
                                    base64 = req.attachmentBase64,
                                    contentDescription = "Lampiran Izin ${req.studentName}",
                                    height = 150.dp
                                )
                            }

                            if (req.statusEnum() == LeaveStatus.MENUNGGU) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            reviewNote = ""
                                            reviewing = req to LeaveStatus.DITOLAK
                                        },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("reject_leave_button_${req.id}")
                                    ) {
                                        Icon(Icons.Rounded.Close, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Tolak")
                                    }
                                    Button(
                                        onClick = {
                                            reviewNote = ""
                                            reviewing = req to LeaveStatus.DISETUJUI
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("approve_leave_button_${req.id}")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Setujui")
                                    }
                                }
                            } else {
                                val verifier = req.reviewedByName.ifBlank { "Petugas Sekolah" }
                                Surface(
                                    color = if (req.statusEnum() == LeaveStatus.DISETUJUI) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Keterangan: ${req.statusEnum().label} oleh $verifier",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (req.statusEnum() == LeaveStatus.DISETUJUI) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            }
                                        )
                                        if (req.reviewNote.isNotBlank()) {
                                            Text(
                                                text = "Catatan: ${req.reviewNote}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (role == UserRole.ADMIN) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (req.statusEnum() != LeaveStatus.DISETUJUI) {
                                            TextButton(
                                                onClick = {
                                                    reviewNote = req.reviewNote
                                                    reviewing = req to LeaveStatus.DISETUJUI
                                                },
                                                enabled = !isBusy,
                                                modifier = Modifier.testTag("approve_leave_button_${req.id}")
                                            ) {
                                                Text("Ubah ke Setujui")
                                            }
                                        }
                                        if (req.statusEnum() != LeaveStatus.DITOLAK) {
                                            TextButton(
                                                onClick = {
                                                    reviewNote = req.reviewNote
                                                    reviewing = req to LeaveStatus.DITOLAK
                                                },
                                                enabled = !isBusy,
                                                colors = ButtonDefaults.textButtonColors(
                                                    contentColor = MaterialTheme.colorScheme.error
                                                ),
                                                modifier = Modifier.testTag("reject_leave_button_${req.id}")
                                            ) {
                                                Text("Ubah ke Tolak")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (reviewing != null) {
        val (req, targetStatus) = reviewing!!
        AlertDialog(
            onDismissRequest = { reviewing = null },
            title = { Text("${targetStatus.label} Pengajuan ${req.studentName}") },
            text = {
                OutlinedTextField(
                    value = reviewNote,
                    onValueChange = { reviewNote = it },
                    label = { Text("Catatan Tinjauan (opsional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReview(req, targetStatus, reviewNote)
                        reviewing = null
                    },
                    colors = if (targetStatus == LeaveStatus.DITOLAK) {
                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    } else {
                        ButtonDefaults.buttonColors()
                    }
                ) {
                    Text("Konfirmasi")
                }
            },
            dismissButton = {
                TextButton(onClick = { reviewing = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun ExportReportBar(
    hasData: Boolean,
    isExporting: Boolean,
    excelTag: String,
    pdfTag: String,
    title: String? = null,
    subtitle: String? = null,
    showThisMonthShortcut: Boolean = false,
    onSelectThisMonth: (() -> Unit)? = null,
    onExportExcel: () -> Unit,
    onExportPdf: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!title.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (showThisMonthShortcut && onSelectThisMonth != null) {
                        TextButton(onClick = onSelectThisMonth) {
                            Text("Bulan Ini")
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onExportExcel,
                    enabled = hasData && !isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(excelTag)
                ) {
                    Icon(Icons.Rounded.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isExporting) "Memproses..." else "Ekspor Excel")
                }
                FilledTonalButton(
                    onClick = onExportPdf,
                    enabled = hasData && !isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(pdfTag)
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isExporting) "Memproses..." else "Ekspor PDF")
                }
            }
        }
    }
}

package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import com.google.firebase.FirebaseApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.AppConstants
import com.example.data.model.AttendanceRecord
import com.example.data.model.G7KaihLog
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.location.LocationHelper
import com.example.ui.components.AttendanceBarChartCard
import com.example.ui.components.BadgeTone
import com.example.ui.components.ClassFilterBar
import com.example.ui.components.CollapsibleFilterSection
import com.example.ui.components.StatTile
import com.example.ui.components.StatusBadge
import com.example.util.ReportExporter
import com.example.util.TimeAndPrayerUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminHomeDashboard(
    schoolConfig: SchoolConfig?,
    accounts: List<UserAccount>,
    attendance: List<AttendanceRecord>,
    leaveRequests: List<LeaveRequest>,
    g7Logs: List<G7KaihLog>,
    pendingNameCorrectionsCount: Int = 0,
    connectedDeviceCount: Int = 0,
    previewRole: UserRole?,
    onSelectPreviewRole: (UserRole?) -> Unit,
    onNavigateMenu: (AdminMenuDest) -> Unit,
    onUpdateSchoolConfig: (SchoolConfig) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { TimeAndPrayerUtils.todayDateKeyWib() }
    val currentMonth = remember { TimeAndPrayerUtils.currentMonthKeyWib() }
    var selectedClass by remember { mutableStateOf("") }
    var isExportingReport by remember { mutableStateOf(false) }
    val allStudents = remember(accounts) { accounts.filter { it.role == UserRole.SISWA.name } }
    val availableClasses = remember(allStudents, attendance, g7Logs) {
        (allStudents.map { it.className } +
            attendance.map { it.className } +
            g7Logs.map { it.className })
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val students = remember(allStudents, selectedClass) {
        if (selectedClass.isBlank()) allStudents
        else allStudents.filter { it.className.equals(selectedClass, ignoreCase = true) }
    }
    val enrolledCount = remember(students) { students.count { it.faceEnrolled } }
    val todayPresent = remember(attendance, today, selectedClass) {
        attendance.count {
            it.dateKey == today &&
                it.status == "HADIR" &&
                (selectedClass.isBlank() || it.className.equals(selectedClass, ignoreCase = true))
        }
    }
    val todayG7 = remember(g7Logs, today, selectedClass) {
        g7Logs.count {
            it.dateKey == today &&
                it.completedCount > 0 &&
                (selectedClass.isBlank() || it.className.equals(selectedClass, ignoreCase = true))
        }
    }
    val pendingLeaves = remember(leaveRequests, selectedClass) {
        leaveRequests.count {
            it.status == LeaveStatus.MENUNGGU.name &&
                (selectedClass.isBlank() || it.className.equals(selectedClass, ignoreCase = true))
        }
    }

    var showConfigDialog by remember { mutableStateOf(false) }
    val effectiveConfig = schoolConfig ?: SchoolConfig()

    val monthlyRecordsForExport = remember(attendance, currentMonth, selectedClass) {
        attendance.filter { rec ->
            rec.monthKey == currentMonth &&
                (selectedClass.isBlank() || rec.className.equals(selectedClass, ignoreCase = true))
        }.sortedByDescending { "${it.dateKey}_${it.checkOutTimeWib.ifBlank { it.checkInTimeWib }}" }
    }
    val activeStudentsForExport = remember(students) { students.filter { it.active } }
    val exportClassLabel = if (selectedClass.isBlank()) "Semua Kelas" else "Kelas $selectedClass"
    val exportFilterSummary = remember(currentMonth, exportClassLabel) {
        "${TimeAndPrayerUtils.formatReadableMonth(currentMonth)} • $exportClassLabel"
    }
    val exportSlug = remember(selectedClass, currentMonth) {
        val cls = selectedClass.ifBlank { "semua" }.lowercase()
        "${cls}_$currentMonth"
    }
    val hasMonthlyExportData = monthlyRecordsForExport.isNotEmpty() || activeStudentsForExport.isNotEmpty()

    val adminMonthlyExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExportingReport = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ReportExporter.exportAttendanceExcel(
                            outputStream = out,
                            schoolName = effectiveConfig.schoolName,
                            filterLabel = exportFilterSummary,
                            exportedByLabel = UserRole.ADMIN.label,
                            records = monthlyRecordsForExport,
                            students = activeStudentsForExport,
                            schoolConfig = effectiveConfig
                        )
                    } ?: error("Tidak dapat membuka file tujuan.")
                }
            }
            isExportingReport = false
            res.onSuccess {
                onMessage("Laporan Excel bulanan (${monthlyRecordsForExport.size} data) berhasil disimpan.")
            }.onFailure {
                onMessage(it.localizedMessage ?: "Gagal mengekspor laporan Excel.")
            }
        }
    }

    val adminMonthlyPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExportingReport = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ReportExporter.exportAttendancePdf(
                            outputStream = out,
                            schoolName = effectiveConfig.schoolName,
                            filterLabel = exportFilterSummary,
                            exportedByLabel = UserRole.ADMIN.label,
                            records = monthlyRecordsForExport,
                            students = activeStudentsForExport,
                            schoolConfig = effectiveConfig
                        )
                    } ?: error("Tidak dapat membuka file PDF tujuan.")
                }
            }
            isExportingReport = false
            res.onSuccess {
                onMessage("Laporan PDF bulanan (${monthlyRecordsForExport.size} data) berhasil disimpan.")
            }.onFailure {
                onMessage(it.localizedMessage ?: "Gagal mengekspor laporan PDF.")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Banner Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Box(modifier = Modifier.fillMaxWidth().height(125.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_g7kaih),
                        contentDescription = "Banner Sekolah Hadir Hebat",
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(12.dp).align(Alignment.TopStart)
                    ) {
                        Text(
                            text = "PANEL ADMIN SEKOLAH",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = schoolConfig?.schoolName ?: "Hadir Hebat",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${TimeAndPrayerUtils.formatReadableDate(today)} • Jadwal ${schoolConfig?.regionName ?: "Kab. Blitar"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        if (availableClasses.isNotEmpty()) {
            CollapsibleFilterSection(
                title = "Filter Kelas Dashboard",
                activeSummary = if (selectedClass.isBlank()) "Semua Kelas" else "Kelas $selectedClass",
                activeCount = if (selectedClass.isBlank()) 0 else 1,
                onReset = { selectedClass = "" },
                testTag = "dashboard_class_filter_toggle"
            ) {
                ClassFilterBar(
                    selectedClass = selectedClass,
                    availableClasses = availableClasses,
                    onClassSelected = { selectedClass = it },
                    testTagPrefix = "dashboard_class"
                )
            }
        }

        val nowWib = remember(today, g7Logs.size) { TimeAndPrayerUtils.currentTimeWib() }
        val overdueAlerts = remember(students, g7Logs, schoolConfig, today, nowWib) {
            TimeAndPrayerUtils.computeStaffG7OverdueAlerts(
                students = students,
                logs = g7Logs,
                config = schoolConfig,
                dateKey = today,
                nowWib = nowWib
            )
        }
        if (overdueAlerts.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_g7_overdue_alert_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Notifikasi G7KAIH (${overdueAlerts.size} Siswa Terlewat)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Row {
                            TextButton(
                                onClick = { onNavigateMenu(AdminMenuDest.G7KAIH_MESSAGES) },
                                modifier = Modifier.testTag("admin_overdue_remind_button")
                            ) {
                                Text("Ingatkan")
                            }
                            TextButton(onClick = { onNavigateMenu(AdminMenuDest.G7KAIH_MONITOR) }) {
                                Text("Lihat")
                            }
                        }
                    }
                    overdueAlerts.take(3).forEach { alert ->
                        Text(
                            text = "• ${alert.student.fullName} (${alert.student.className}): ${alert.overdueWarnings.joinToString(", ") { it.title }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    if (overdueAlerts.size > 3) {
                        Text(
                            text = "... dan ${overdueAlerts.size - 3} siswa lainnya belum melaksanakan kegiatan sesuai batas jam hari ini.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // KPI Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatTile(
                title = "Total Siswa",
                value = "${students.size}",
                icon = Icons.Rounded.School,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                title = "Wajah Terekam",
                value = "$enrolledCount",
                icon = Icons.Rounded.FaceRetouchingNatural,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatTile(
                title = "Hadir Hari Ini",
                value = "$todayPresent",
                icon = Icons.Rounded.CheckCircle,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                title = "G7KAIH Aktif",
                value = "$todayG7",
                icon = Icons.Rounded.WbSunny,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }

        val scopedAttendanceForChart = remember(attendance, selectedClass) {
            if (selectedClass.isBlank()) attendance
            else attendance.filter { it.className.equals(selectedClass, ignoreCase = true) }
        }
        AttendanceBarChartCard(
            records = scopedAttendanceForChart,
            role = UserRole.ADMIN,
            classLabel = exportClassLabel
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Unduh Laporan Bulanan (${TimeAndPrayerUtils.formatReadableMonth(currentMonth)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Rekap per siswa & detail harian ($exportClassLabel)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onNavigateMenu(AdminMenuDest.ATTENDANCE_HISTORY) }) {
                        Text("Filter Lain")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { adminMonthlyExcelLauncher.launch("laporan_kehadiran_${exportSlug}.xlsx") },
                        enabled = !isExportingReport && hasMonthlyExportData,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_dashboard_export_excel_button")
                    ) {
                        Icon(Icons.Rounded.TableView, contentDescription = "Unduh Excel", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unduh Excel")
                    }
                    Button(
                        onClick = { adminMonthlyPdfLauncher.launch("laporan_kehadiran_${exportSlug}.pdf") },
                        enabled = !isExportingReport && hasMonthlyExportData,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_dashboard_export_pdf_button")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Unduh PDF", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unduh PDF")
                    }
                }
            }
        }

        // Menu Utama Admin
        Text(
            text = "Menu Utama Admin",
            style = MaterialTheme.typography.titleMedium
        )

        val pendingG7Count = (students.count { it.active } - todayG7).coerceAtLeast(0)
        val adminCount = remember(accounts, effectiveConfig) {
            val fromAccounts = accounts
                .filter { it.role == UserRole.ADMIN.name && it.active }
                .map { it.email.trim().lowercase() }
            (fromAccounts + effectiveConfig.adminEmails.map { it.trim().lowercase() } + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                .filter { it.isNotBlank() }
                .distinct()
                .size
        }
        val libraryCount = remember(accounts, effectiveConfig) {
            val fromAccounts = accounts
                .filter { it.role == UserRole.PERPUSTAKAAN.name && it.active }
                .map { it.email.trim().lowercase() }
            (fromAccounts + effectiveConfig.libraryEmails.map { it.trim().lowercase() })
                .filter { it.isNotBlank() }
                .distinct()
                .size
        }
        val menuItems = listOf(
            AdminMenuCardData("6. Presensi Wajah Otomatis", "Scan wajah, QR & Shalat Dzuhur", Icons.Rounded.CameraAlt, AdminMenuDest.ATTENDANCE_CAMERA, true),
            AdminMenuCardData("1. Kelola Wajah Biometrik", "Rekam wajah anti-tertukar", Icons.Rounded.FaceRetouchingNatural, AdminMenuDest.FACE_MANAGE, false),
            AdminMenuCardData("2. Riwayat Kehadiran", "Filter bulanan & unduh PDF / Excel", Icons.Rounded.History, AdminMenuDest.ATTENDANCE_HISTORY, false),
            AdminMenuCardData("3. Akun Siswa", "Buat & kelola akun siswa", Icons.Rounded.People, AdminMenuDest.ACCOUNT_SISWA, false),
            AdminMenuCardData("4. Akun Guru Wali", "Kelola akun wali kelas", Icons.Rounded.Badge, AdminMenuDest.ACCOUNT_WALI, false),
            AdminMenuCardData("5. Akun Guru BK", "Kelola akun konseling BK", Icons.Rounded.Psychology, AdminMenuDest.ACCOUNT_BK, false),
            AdminMenuCardData(
                "Akun Perpustakaan",
                "$libraryCount petugas aktif • Kelola akun perpus",
                Icons.Rounded.LocalLibrary,
                AdminMenuDest.ACCOUNT_PERPUSTAKAAN,
                false
            ),
            AdminMenuCardData(
                "Akun Admin",
                "$adminCount admin aktif • Tambah & kelola admin",
                Icons.Rounded.AdminPanelSettings,
                AdminMenuDest.ACCOUNT_ADMIN,
                false
            ),
            AdminMenuCardData("7. Pantau & Riwayat G7KAIH", if (pendingG7Count > 0) "$pendingG7Count siswa belum isi hari ini" else "Semua siswa aktif sudah mengisi", Icons.Rounded.WbSunny, AdminMenuDest.G7KAIH_MONITOR, false),
            AdminMenuCardData(
                "8. Pesan Pengingat G7KAIH",
                if (pendingG7Count > 0) "Ingatkan $pendingG7Count siswa belum isi" else "Riwayat pesan & pengingat siswa",
                Icons.Rounded.Mail,
                AdminMenuDest.G7KAIH_MESSAGES,
                false
            ),
            AdminMenuCardData(
                "Profil & Pengaturan Admin",
                "Profil, Jam Datang/Pulang, G7KAIH, Koordinat & Shalat",
                Icons.Rounded.Person,
                AdminMenuDest.ADMIN_PROFILE,
                false
            ),
            AdminMenuCardData(
                "Perbaikan Nama Siswa",
                if (pendingNameCorrectionsCount > 0) "$pendingNameCorrectionsCount pengajuan menunggu KK / Akte" else "Verifikasi pembetulan nama KK / Akte",
                Icons.Rounded.EditNote,
                AdminMenuDest.NAME_CORRECTIONS,
                false
            ),
            AdminMenuCardData("Verifikasi Izin & Sakit", "$pendingLeaves menunggu persetujuan", Icons.Rounded.AdminPanelSettings, AdminMenuDest.LEAVE_APPROVAL, false),
            AdminMenuCardData(
                "Alat Face Recognition",
                if (connectedDeviceCount > 0) "$connectedDeviceCount jalur alat aktif real-time" else "Hubungkan mesin face recognition LAN / USB",
                Icons.Rounded.Sensors,
                AdminMenuDest.FACE_DEVICES,
                false
            ),
            AdminMenuCardData(
                "Koordinat & Jadwal Shalat",
                if (effectiveConfig.geofenceEnabled) "${effectiveConfig.regionName} • Radius ${effectiveConfig.radiusMeters} m" else "${effectiveConfig.regionName} • Lokasi bebas",
                Icons.Rounded.MyLocation,
                AdminMenuDest.SCHOOL_COORDINATES,
                false
            )
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            menuItems.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { item ->
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (item.dest == AdminMenuDest.SCHOOL_COORDINATES) {
                                        showConfigDialog = true
                                    } else {
                                        onNavigateMenu(item.dest)
                                    }
                                }
                                .testTag("admin_menu_${item.dest.name.lowercase()}"),
                            colors = CardDefaults.cardColors(
                                containerColor = if (item.highlighted) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surface
                            ),
                            shape = RoundedCornerShape(18.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.title,
                                    tint = if (item.highlighted) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (item.highlighted) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.highlighted) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Pengaturan Koordinat Sekolah & Jadwal Shalat
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocationOn, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Koordinat & Jadwal Shalat", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusBadge(
                        text = if (effectiveConfig.geofenceEnabled) "Koordinat Aktif" else "Koordinat Nonaktif",
                        tone = if (effectiveConfig.geofenceEnabled) BadgeTone.SUCCESS else BadgeTone.WARNING
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Aktifkan Pembatasan Koordinat Presensi",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (effectiveConfig.geofenceEnabled) {
                                "Presensi wajah hanya diterima dalam radius ${effectiveConfig.radiusMeters} m dari titik sekolah."
                            } else {
                                "Pembatasan lokasi dimatikan — presensi diterima dari mana saja."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = effectiveConfig.geofenceEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSchoolConfig(effectiveConfig.copy(geofenceEnabled = enabled))
                        },
                        modifier = Modifier.testTag("toggle_geofence_switch")
                    )
                }
                Text(
                    text = "Titik Sekolah: ${"%.5f".format(effectiveConfig.latitude)}, ${"%.5f".format(effectiveConfig.longitude)} (Radius ${effectiveConfig.radiusMeters} m)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Mosque, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${effectiveConfig.regionName} • Subuh ${effectiveConfig.subuhTime}, Dzuhur ${effectiveConfig.dzuhurTime}, Ashar ${effectiveConfig.asharTime}, Maghrib ${effectiveConfig.maghribTime}, Isya ${effectiveConfig.isyaTime}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { showConfigDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("edit_school_config_button")
                ) {
                    Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Ubah Koordinat & Jadwal Shalat")
                }
            }
        }

        // Pratinjau Peran (khusus Admin untuk memeriksa tampilan role lain)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Pratinjau Tampilan Peran (Admin)",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Lihat tampilan dashboard Wali Kelas, Guru BK, Perpustakaan, atau Siswa langsung dari akun Admin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UserRole.entries.forEach { role ->
                        val active = (previewRole ?: UserRole.ADMIN) == role
                        FilterChip(
                            selected = active,
                            onClick = { onSelectPreviewRole(if (role == UserRole.ADMIN) null else role) },
                            label = { Text(role.label) },
                            modifier = Modifier.testTag("preview_role_${role.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Kesiapan Koneksi Aplikasi Web (Firestore Shared Backend)
        val context = LocalContext.current
        val firebaseProjectId = remember {
            try {
                FirebaseApp.getInstance().options.projectId ?: "-"
            } catch (_: Exception) {
                "-"
            }
        }
        val firestoreDatabaseId = remember(context) {
            context.getString(R.string.firestore_database_id)
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudDone, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Kesiapan Koneksi Web (Firestore)", style = MaterialTheme.typography.titleSmall)
                    }
                    StatusBadge("Siap Sinkron", BadgeTone.SUCCESS)
                }
                Text(
                    text = "Gunakan ID proyek & database berikut saat membangun aplikasi Web Hadir Hebat agar terhubung real-time dengan aplikasi Android ini:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Project ID: $firebaseProjectId",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Database ID: $firestoreDatabaseId",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showConfigDialog) {
        SchoolConfigDialog(
            initial = effectiveConfig,
            onDismiss = { showConfigDialog = false },
            onSave = { updated ->
                onUpdateSchoolConfig(updated)
                showConfigDialog = false
            },
            onMessage = onMessage
        )
    }
}

enum class AdminMenuDest {
    ATTENDANCE_CAMERA,
    FACE_MANAGE,
    ATTENDANCE_HISTORY,
    ACCOUNT_SISWA,
    ACCOUNT_WALI,
    ACCOUNT_BK,
    ACCOUNT_PERPUSTAKAAN,
    ACCOUNT_ADMIN,
    G7KAIH_MONITOR,
    G7KAIH_MESSAGES,
    LEAVE_APPROVAL,
    SCHOOL_COORDINATES,
    ADMIN_PROFILE,
    NAME_CORRECTIONS,
    FACE_DEVICES
}

private data class AdminMenuCardData(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val dest: AdminMenuDest,
    val highlighted: Boolean
)

private enum class PrayerTimeField(val label: String) {
    SUBUH("Subuh"),
    DZUHUR("Dzuhur"),
    ASHAR("Ashar"),
    MAGHRIB("Maghrib"),
    ISYA("Isya")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolConfigDialog(
    initial: SchoolConfig,
    onDismiss: () -> Unit,
    onSave: (SchoolConfig) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var schoolName by remember { mutableStateOf(initial.schoolName) }
    var latText by remember { mutableStateOf(initial.latitude.toString()) }
    var lonText by remember { mutableStateOf(initial.longitude.toString()) }
    var radiusText by remember { mutableStateOf(initial.radiusMeters.toString()) }
    var geofenceEnabled by remember { mutableStateOf(initial.geofenceEnabled) }
    var dzuhurAttendanceEnabled by remember { mutableStateOf(initial.dzuhurAttendanceEnabled) }
    var regionName by remember { mutableStateOf(initial.regionName) }
    var subuh by remember { mutableStateOf(initial.subuhTime) }
    var dzuhur by remember { mutableStateOf(initial.dzuhurTime) }
    var ashar by remember { mutableStateOf(initial.asharTime) }
    var maghrib by remember { mutableStateOf(initial.maghribTime) }
    var isya by remember { mutableStateOf(initial.isyaTime) }
    var showPresetMenu by remember { mutableStateOf(false) }
    var isFetchingGps by remember { mutableStateOf(false) }
    var gpsAccuracyInfo by remember { mutableStateOf<String?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var activePickerField by remember { mutableStateOf<PrayerTimeField?>(null) }

    fun fetchGpsNow() {
        scope.launch {
            isFetchingGps = true
            validationError = null
            val loc = LocationHelper.fetchCurrentLocation(context)
            isFetchingGps = false
            if (loc != null) {
                latText = "%.6f".format(java.util.Locale.US, loc.latitude)
                lonText = "%.6f".format(java.util.Locale.US, loc.longitude)
                gpsAccuracyInfo = "Titik GPS terbaca (akurasi ±${loc.accuracyMeters.toInt()} m)"
                onMessage("Titik koordinat GPS perangkat berhasil diambil.")
            } else {
                onMessage("GPS belum mendapatkan posisi. Pastikan lokasi/GPS perangkat aktif.")
            }
        }
    }

    val locLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val ok = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            fetchGpsNow()
        } else {
            onMessage("Izin lokasi diperlukan untuk mengambil koordinat GPS otomatis.")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Koordinat & Jadwal Shalat") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "1. Koordinat & Radius Sekolah",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = schoolName,
                    onValueChange = { schoolName = it; validationError = null },
                    label = { Text("Nama Sekolah") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wajib Dalam Radius Sekolah", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (geofenceEnabled) "Aktif — cek jarak GPS saat presensi" else "Nonaktif — presensi bebas lokasi",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = geofenceEnabled,
                        onCheckedChange = { geofenceEnabled = it },
                        modifier = Modifier.testTag("dialog_geofence_switch")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it; validationError = null },
                        label = { Text("Latitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("school_latitude_input")
                    )
                    OutlinedTextField(
                        value = lonText,
                        onValueChange = { lonText = it; validationError = null },
                        label = { Text("Longitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("school_longitude_input")
                    )
                }
                OutlinedButton(
                    onClick = {
                        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (fine || coarse) {
                            fetchGpsNow()
                        } else {
                            locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    },
                    enabled = !isFetchingGps,
                    modifier = Modifier.fillMaxWidth().testTag("fetch_school_gps_button")
                ) {
                    Icon(Icons.Rounded.MyLocation, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isFetchingGps) "Mengambil Titik GPS..." else "Ambil Titik GPS Saat Ini")
                }
                if (gpsAccuracyInfo != null) {
                    Text(
                        text = gpsAccuracyInfo!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = radiusText,
                    onValueChange = { radiusText = it; validationError = null },
                    label = { Text("Radius Maksimal (meter, 20-5000)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("school_radius_input")
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = "2. Pengaturan Jadwal Shalat (Ubah Sewaktu-waktu)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Bisa diubah kapan saja sesuai daerah atau penyesuaian bulan/musim. Perubahan langsung memperbarui pengingat & ketepatan ibadah siswa.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Box {
                    OutlinedButton(
                        onClick = { showPresetMenu = true },
                        modifier = Modifier.fillMaxWidth().testTag("prayer_preset_button")
                    ) {
                        Icon(Icons.Rounded.Mosque, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pilih Preset Daerah (${AppConstants.PRAYER_PRESETS.size} Kota)")
                    }
                    DropdownMenu(expanded = showPresetMenu, onDismissRequest = { showPresetMenu = false }) {
                        AppConstants.PRAYER_PRESETS.forEach { preset ->
                            DropdownMenuItem(
                                text = { Text("${preset.regionName} (Subuh ${preset.subuh})") },
                                onClick = {
                                    regionName = preset.regionName
                                    subuh = preset.subuh
                                    dzuhur = preset.dzuhur
                                    ashar = preset.ashar
                                    maghrib = preset.maghrib
                                    isya = preset.isya
                                    validationError = null
                                    showPresetMenu = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = regionName,
                    onValueChange = { regionName = it; validationError = null },
                    label = { Text("Nama Daerah / Keterangan Jadwal") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("prayer_region_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrayerTimeInputField(
                        label = "Subuh",
                        value = subuh,
                        onValueChange = { subuh = it; validationError = null },
                        onOpenPicker = { activePickerField = PrayerTimeField.SUBUH },
                        modifier = Modifier.weight(1f),
                        tag = "prayer_subuh_input"
                    )
                    PrayerTimeInputField(
                        label = "Dzuhur",
                        value = dzuhur,
                        onValueChange = { dzuhur = it; validationError = null },
                        onOpenPicker = { activePickerField = PrayerTimeField.DZUHUR },
                        modifier = Modifier.weight(1f),
                        tag = "prayer_dzuhur_input"
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrayerTimeInputField(
                        label = "Ashar",
                        value = ashar,
                        onValueChange = { ashar = it; validationError = null },
                        onOpenPicker = { activePickerField = PrayerTimeField.ASHAR },
                        modifier = Modifier.weight(1f),
                        tag = "prayer_ashar_input"
                    )
                    PrayerTimeInputField(
                        label = "Maghrib",
                        value = maghrib,
                        onValueChange = { maghrib = it; validationError = null },
                        onOpenPicker = { activePickerField = PrayerTimeField.MAGHRIB },
                        modifier = Modifier.weight(1f),
                        tag = "prayer_maghrib_input"
                    )
                }
                PrayerTimeInputField(
                    label = "Isya",
                    value = isya,
                    onValueChange = { isya = it; validationError = null },
                    onOpenPicker = { activePickerField = PrayerTimeField.ISYA },
                    modifier = Modifier.fillMaxWidth(0.5f),
                    tag = "prayer_isya_input"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Presensi Shalat Dzuhur (Senin–Jumat)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (dzuhurAttendanceEnabled) {
                                "Aktif — scan Dzuhur sekolah otomatis masuk G7KAIH Beribadah (Sabtu–Minggu manual)"
                            } else {
                                "Nonaktif — siswa mencatat Dzuhur secara manual setiap hari"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = dzuhurAttendanceEnabled,
                        onCheckedChange = { dzuhurAttendanceEnabled = it },
                        modifier = Modifier.testTag("dialog_dzuhur_attendance_switch")
                    )
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lat = latText.trim().replace(',', '.').toDoubleOrNull()
                    val lon = lonText.trim().replace(',', '.').toDoubleOrNull()
                    val rad = radiusText.trim().toLongOrNull()
                    val normSubuh = TimeAndPrayerUtils.normalizeTimeHhMm(subuh)
                    val normDzuhur = TimeAndPrayerUtils.normalizeTimeHhMm(dzuhur)
                    val normAshar = TimeAndPrayerUtils.normalizeTimeHhMm(ashar)
                    val normMaghrib = TimeAndPrayerUtils.normalizeTimeHhMm(maghrib)
                    val normIsya = TimeAndPrayerUtils.normalizeTimeHhMm(isya)
                    when {
                        schoolName.trim().length < 2 -> {
                            validationError = "Nama sekolah minimal 2 karakter."
                        }
                        lat == null || lat !in -90.0..90.0 -> {
                            validationError = "Latitude tidak valid (rentang -90.0 sampai 90.0, contoh: -8.0219)."
                        }
                        lon == null || lon !in -180.0..180.0 -> {
                            validationError = "Longitude tidak valid (rentang -180.0 sampai 180.0, contoh: 112.1489)."
                        }
                        rad == null || rad !in 20L..5000L -> {
                            validationError = "Radius harus angka antara 20 hingga 5000 meter."
                        }
                        regionName.trim().length < 2 -> {
                            validationError = "Nama daerah jadwal shalat minimal 2 karakter."
                        }
                        normSubuh == null -> {
                            validationError = "Format jam Subuh harus JJ:MM (contoh 04:05)."
                        }
                        normDzuhur == null -> {
                            validationError = "Format jam Dzuhur harus JJ:MM (contoh 11:32)."
                        }
                        normAshar == null -> {
                            validationError = "Format jam Ashar harus JJ:MM (contoh 14:54)."
                        }
                        normMaghrib == null -> {
                            validationError = "Format jam Maghrib harus JJ:MM (contoh 17:38)."
                        }
                        normIsya == null -> {
                            validationError = "Format jam Isya harus JJ:MM (contoh 18:50)."
                        }
                        else -> {
                            onSave(
                                initial.copy(
                                    schoolName = schoolName.trim(),
                                    latitude = lat,
                                    longitude = lon,
                                    radiusMeters = rad,
                                    geofenceEnabled = geofenceEnabled,
                                    dzuhurAttendanceEnabled = dzuhurAttendanceEnabled,
                                    regionName = regionName.trim().take(80),
                                    subuhTime = normSubuh,
                                    dzuhurTime = normDzuhur,
                                    asharTime = normAshar,
                                    maghribTime = normMaghrib,
                                    isyaTime = normIsya
                                )
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("save_school_config_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    val pickerField = activePickerField
    if (pickerField != null) {
        val currentRaw = when (pickerField) {
            PrayerTimeField.SUBUH -> subuh
            PrayerTimeField.DZUHUR -> dzuhur
            PrayerTimeField.ASHAR -> ashar
            PrayerTimeField.MAGHRIB -> maghrib
            PrayerTimeField.ISYA -> isya
        }
        val initialMins = TimeAndPrayerUtils.toMinutesOfDay(
            TimeAndPrayerUtils.normalizeTimeHhMm(currentRaw) ?: "04:05"
        ) ?: (4 * 60 + 5)
        val pickerState = rememberTimePickerState(
            initialHour = initialMins / 60,
            initialMinute = initialMins % 60,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { activePickerField = null },
            title = { Text("Atur Waktu ${pickerField.label} (WIB)") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(
                    onClick = {
                        val formatted = "%02d:%02d".format(java.util.Locale.US, pickerState.hour, pickerState.minute)
                        when (pickerField) {
                            PrayerTimeField.SUBUH -> subuh = formatted
                            PrayerTimeField.DZUHUR -> dzuhur = formatted
                            PrayerTimeField.ASHAR -> ashar = formatted
                            PrayerTimeField.MAGHRIB -> maghrib = formatted
                            PrayerTimeField.ISYA -> isya = formatted
                        }
                        validationError = null
                        activePickerField = null
                    },
                    modifier = Modifier.testTag("confirm_prayer_time_picker")
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { activePickerField = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun PrayerTimeInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text("JJ:MM") },
        singleLine = true,
        trailingIcon = {
            IconButton(onClick = onOpenPicker) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = "Pilih jam $label"
                )
            }
        },
        modifier = modifier.testTag(tag)
    )
}


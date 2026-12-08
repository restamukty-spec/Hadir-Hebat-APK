package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.biometric.FaceBiometricEngine
import com.example.biometric.FaceExtractionResult
import com.example.data.model.AttendanceDirection
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.G7KaihLog
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.location.DeviceLocationResult
import com.example.location.LocationHelper
import com.example.ui.components.AutoFaceScanCard
import com.example.ui.components.BadgeTone
import com.example.ui.components.BarcodeScanCard
import com.example.ui.components.Base64Avatar
import com.example.ui.components.ClassFilterBar
import com.example.ui.components.CollapsibleFilterSection
import com.example.ui.components.FaceScannerTone
import com.example.ui.components.StatusBadge
import com.example.util.AdminSoundNotifier
import com.example.util.TimeAndPrayerUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class AttendanceScanMode { FACE, BARCODE_OR_QR }

private enum class CameraScanModePurpose(val label: String) {
    DATANG("Datang"),
    PULANG("Pulang"),
    SHALAT_DZUHUR("Shalat Dzuhur")
}

private data class AutoAttendanceFeedback(
    val student: UserAccount,
    val scorePct: Int,
    val methodLabel: String,
    val modeLabel: String,
    val punctualityLabel: String,
    val timeWib: String,
    val alreadyRecordedToday: Boolean,
    val isDzuhurG7Synced: Boolean = false,
    val recordedAtElapsed: Long
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAttendanceCameraScreen(
    schoolConfig: SchoolConfig?,
    accounts: List<UserAccount>,
    attendanceRecords: List<AttendanceRecord>,
    isBusy: Boolean,
    onRecordAttendance: (
        student: UserAccount,
        dateKey: String,
        monthKey: String,
        checkInTimeWib: String,
        faceMatchScore: Double,
        lat: Double,
        lon: Double,
        dist: Double,
        withinRadius: Boolean,
        notes: String,
        status: AttendanceStatus,
        direction: AttendanceDirection,
        onDone: () -> Unit
    ) -> Unit,
    g7Logs: List<G7KaihLog> = emptyList(),
    onRecordDzuhurAttendance: ((
        student: UserAccount,
        dateKey: String,
        monthKey: String,
        prayerTimeWib: String,
        faceMatchScore: Double,
        lat: Double,
        lon: Double,
        dist: Double,
        withinRadius: Boolean,
        methodNote: String,
        onDone: () -> Unit
    ) -> Unit)? = null,
    connectedDeviceCount: Int = 0,
    onOpenFaceDevices: (() -> Unit)? = null,
    onUpdateSchoolConfig: ((SchoolConfig) -> Unit)? = null,
    onMessage: (String) -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val todayKey = remember { TimeAndPrayerUtils.todayDateKeyWib() }
    var selectedClass by remember { mutableStateOf("") }

    val enrolledStudents = remember(accounts) {
        accounts.filter { it.role == UserRole.SISWA.name && it.faceEnrolled && it.faceEmbedding.isNotEmpty() }
    }
    val availableClasses = remember(accounts, attendanceRecords, todayKey) {
        (accounts.filter { it.role == UserRole.SISWA.name }.map { it.className } +
            attendanceRecords.filter { it.dateKey == todayKey }.map { it.className })
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val allTodayRecords = remember(attendanceRecords, todayKey) {
        attendanceRecords.filter { it.dateKey == todayKey }
    }
    val allTodayG7Logs = remember(g7Logs, todayKey) {
        g7Logs.filter { it.dateKey == todayKey }
    }
    val todayRecords = remember(allTodayRecords, selectedClass) {
        allTodayRecords.filter {
            selectedClass.isBlank() || it.className.equals(selectedClass, ignoreCase = true)
        }.sortedByDescending { maxOf(it.checkOutTimeWib, it.dzuhurTimeWib, it.checkInTimeWib) }
    }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    var deviceLocation by remember { mutableStateOf<DeviceLocationResult?>(null) }
    var isLocLoading by remember { mutableStateOf(false) }

    fun refreshLocation() {
        scope.launch {
            isLocLoading = true
            deviceLocation = LocationHelper.fetchCurrentLocation(context)
            isLocLoading = false
        }
    }

    val locPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) refreshLocation()
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission && deviceLocation == null) {
            refreshLocation()
        }
    }

    val schoolLat = schoolConfig?.latitude ?: -8.0219
    val schoolLon = schoolConfig?.longitude ?: 112.1489
    val maxRadius = (schoolConfig?.radiusMeters ?: 150L).toDouble()
    val geofenceEnabled = schoolConfig?.geofenceEnabled ?: true

    val distanceMeters = remember(deviceLocation, schoolLat, schoolLon) {
        deviceLocation?.let {
            LocationHelper.haversineDistanceMeters(it.latitude, it.longitude, schoolLat, schoolLon)
        }
    }
    val withinRadius = remember(distanceMeters, maxRadius, geofenceEnabled) {
        if (!geofenceEnabled) true
        else (distanceMeters != null && distanceMeters <= maxRadius)
    }

    val effectiveConfig = schoolConfig ?: SchoolConfig()
    val dzuhurFeatureAvailable = effectiveConfig.dzuhurAttendanceEnabled && onRecordDzuhurAttendance != null

    var scanMode by remember { mutableStateOf(AttendanceScanMode.FACE) }
    var scanPurpose by remember {
        mutableStateOf(
            if (TimeAndPrayerUtils.suggestedAttendanceDirection(config = schoolConfig) == AttendanceDirection.DATANG) {
                CameraScanModePurpose.DATANG
            } else {
                CameraScanModePurpose.PULANG
            }
        )
    }
    var userPickedDirection by remember { mutableStateOf(false) }
    LaunchedEffect(schoolConfig, dzuhurFeatureAvailable) {
        if (!dzuhurFeatureAvailable && scanPurpose == CameraScanModePurpose.SHALAT_DZUHUR) {
            scanPurpose = if (TimeAndPrayerUtils.suggestedAttendanceDirection(config = schoolConfig) == AttendanceDirection.DATANG) {
                CameraScanModePurpose.DATANG
            } else {
                CameraScanModePurpose.PULANG
            }
        } else if (!userPickedDirection) {
            scanPurpose = if (TimeAndPrayerUtils.suggestedAttendanceDirection(config = schoolConfig) == AttendanceDirection.DATANG) {
                CameraScanModePurpose.DATANG
            } else {
                CameraScanModePurpose.PULANG
            }
        }
    }

    var isScanningEnabled by remember { mutableStateOf(true) }
    var isBarcodeScanningEnabled by remember { mutableStateOf(true) }
    var scannerStatusText by remember {
        mutableStateOf("Arahkan wajah siswa ke bingkai — otomatis teridentifikasi")
    }
    var barcodeStatusText by remember {
        mutableStateOf("Arahkan QR Code atau Kode Balok NISN Kartu Siswa ke kotak pemindai")
    }
    var scannerTone by remember { mutableStateOf(FaceScannerTone.SCANNING) }
    var barcodeTone by remember { mutableStateOf(FaceScannerTone.SCANNING) }
    var autoFeedback by remember { mutableStateOf<AutoAttendanceFeedback?>(null) }
    var rejectionReason by remember { mutableStateOf<String?>(null) }
    var showCoordinateDialog by remember { mutableStateOf(false) }
    var showAttendanceTimeDialog by remember { mutableStateOf(false) }
    val recentStudentScans = remember { mutableStateMapOf<String, Long>() }

    val nowWibHeader = TimeAndPrayerUtils.currentTimeWib()
    val dzuhurWindowEval = TimeAndPrayerUtils.evaluateDzuhurAttendanceWindow(
        dateKey = todayKey,
        nowWib = nowWibHeader,
        config = effectiveConfig
    )
    val standardDirection = if (scanPurpose == CameraScanModePurpose.PULANG) {
        AttendanceDirection.PULANG
    } else {
        AttendanceDirection.DATANG
    }
    val standardWindowEval = TimeAndPrayerUtils.evaluateAttendanceWindow(
        direction = standardDirection,
        nowWib = nowWibHeader,
        config = effectiveConfig
    )
    val activeWindowAllowed = if (scanPurpose == CameraScanModePurpose.SHALAT_DZUHUR) {
        dzuhurWindowEval.allowedToScan
    } else {
        standardWindowEval.allowedToScan
    }
    val activeWindowStatus = if (scanPurpose == CameraScanModePurpose.SHALAT_DZUHUR) {
        when {
            !dzuhurWindowEval.allowedToScan -> TimeAndPrayerUtils.TimeWindowStatus.EXPIRED
            dzuhurWindowEval.onTime -> TimeAndPrayerUtils.TimeWindowStatus.OPEN
            else -> TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN
        }
    } else {
        standardWindowEval.status
    }
    val activeWindowPunctualityLabel = if (scanPurpose == CameraScanModePurpose.SHALAT_DZUHUR) {
        dzuhurWindowEval.punctualityLabel
    } else {
        standardWindowEval.punctualityLabel
    }
    val activeWindowDetail = if (scanPurpose == CameraScanModePurpose.SHALAT_DZUHUR) {
        dzuhurWindowEval.detailMessage
    } else {
        standardWindowEval.detailMessage
    }

    // Always read latest state from CameraX analyzer callbacks
    val latestAllStudents by rememberUpdatedState(
        accounts.filter { it.role == UserRole.SISWA.name && it.active }
    )
    val latestEnrolled by rememberUpdatedState(enrolledStudents)
    val latestTodayRecords by rememberUpdatedState(allTodayRecords)
    val latestTodayG7Logs by rememberUpdatedState(allTodayG7Logs)
    val latestGeofenceEnabled by rememberUpdatedState(geofenceEnabled)
    val latestWithinRadius by rememberUpdatedState(withinRadius)
    val latestDeviceLocation by rememberUpdatedState(deviceLocation)
    val latestDistanceMeters by rememberUpdatedState(distanceMeters)
    val latestMaxRadius by rememberUpdatedState(maxRadius)
    val latestIsBusy by rememberUpdatedState(isBusy)
    val latestScanPurpose by rememberUpdatedState(scanPurpose)
    val latestSchoolConfig by rememberUpdatedState(effectiveConfig)
    val latestOnRecordAttendance by rememberUpdatedState(onRecordAttendance)
    val latestOnRecordDzuhur by rememberUpdatedState(onRecordDzuhurAttendance)

    LaunchedEffect(autoFeedback?.recordedAtElapsed) {
        if (autoFeedback != null) {
            delay(5500L)
            autoFeedback = null
        }
    }

    LaunchedEffect(rejectionReason) {
        if (rejectionReason != null) {
            delay(3500L)
            rejectionReason = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Presensi Wajah Otomatis (Admin)", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Begitu wajah muncul di kamera, sistem otomatis mengidentifikasi ke database wajah & mencatat kehadiran.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (onOpenFaceDevices != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Sensors, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Alat Face Recognition Eksternal", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (connectedDeviceCount > 0) {
                                    "$connectedDeviceCount jalur alat aktif menerima presensi real-time."
                                } else {
                                    "Hubungkan mesin absensi wajah LAN / USB agar scan masuk otomatis."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onOpenFaceDevices,
                        modifier = Modifier.testTag("camera_open_face_devices_button")
                    ) {
                        Text(if (connectedDeviceCount > 0) "Kelola ($connectedDeviceCount)" else "Hubungkan")
                    }
                }
            }
        }

        // Location Geofence Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocationOn, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text("Verifikasi Lokasi Sekolah", style = MaterialTheme.typography.titleSmall)
                    }
                    StatusBadge(
                        text = when {
                            !geofenceEnabled -> "Lokasi Bebas"
                            !hasLocationPermission -> "Izin Lokasi Mati"
                            deviceLocation == null -> "Mencari GPS..."
                            withinRadius -> "Dalam Area (${distanceMeters?.roundToInt() ?: 0} m)"
                            else -> "Di Luar Area (${distanceMeters?.roundToInt() ?: 0} m)"
                        },
                        tone = when {
                            !geofenceEnabled -> BadgeTone.SUCCESS
                            !hasLocationPermission || deviceLocation == null -> BadgeTone.WARNING
                            withinRadius -> BadgeTone.SUCCESS
                            else -> BadgeTone.DANGER
                        }
                    )
                }

                if (!hasLocationPermission) {
                    Button(
                        onClick = {
                            locPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("grant_location_button")
                    ) {
                        Text("Aktifkan Izin Lokasi GPS")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (!geofenceEnabled) {
                                "Pembatasan lokasi nonaktif • Titik: ${"%.5f".format(schoolLat)}, ${"%.5f".format(schoolLon)}"
                            } else {
                                deviceLocation?.let {
                                    "GPS: ${"%.5f".format(it.latitude)}, ${"%.5f".format(it.longitude)} (Batas ${maxRadius.toInt()} m)"
                                } ?: "Menunggu sinyal GPS perangkat..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { refreshLocation() },
                            enabled = !isLocLoading
                        ) {
                            Icon(Icons.Rounded.MyLocation, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isLocLoading) "..." else "Segarkan")
                        }
                    }
                }
                if (onUpdateSchoolConfig != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showCoordinateDialog = true },
                            modifier = Modifier.weight(1f).testTag("camera_edit_coordinates_button")
                        ) {
                            Icon(Icons.Rounded.Settings, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Koordinat & Shalat")
                        }
                        OutlinedButton(
                            onClick = { showAttendanceTimeDialog = true },
                            modifier = Modifier.weight(1f).testTag("camera_edit_attendance_time_button")
                        ) {
                            Icon(Icons.Rounded.Schedule, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Jam Datang/Pulang")
                        }
                    }
                }
            }
        }

        // Mode Presensi Datang / Pulang / Shalat Dzuhur Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().testTag("attendance_direction_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when (scanPurpose) {
                                CameraScanModePurpose.DATANG -> Icons.Rounded.Login
                                CameraScanModePurpose.PULANG -> Icons.Rounded.Logout
                                CameraScanModePurpose.SHALAT_DZUHUR -> Icons.Rounded.Mosque
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Jenis Presensi Kehadiran", style = MaterialTheme.typography.titleSmall)
                    }
                    StatusBadge(
                        text = if (scanPurpose == CameraScanModePurpose.SHALAT_DZUHUR) {
                            "G7KAIH Beribadah • $activeWindowPunctualityLabel"
                        } else if (effectiveConfig.attendanceTimeLocked) {
                            "Jadwal Terkunci • $activeWindowPunctualityLabel"
                        } else {
                            activeWindowPunctualityLabel
                        },
                        tone = when {
                            !activeWindowAllowed -> BadgeTone.DANGER
                            activeWindowStatus == TimeAndPrayerUtils.TimeWindowStatus.OPEN -> BadgeTone.SUCCESS
                            else -> BadgeTone.WARNING
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = scanPurpose == CameraScanModePurpose.DATANG,
                        onClick = {
                            scanPurpose = CameraScanModePurpose.DATANG
                            userPickedDirection = true
                            rejectionReason = null
                            scannerTone = FaceScannerTone.SCANNING
                            barcodeTone = FaceScannerTone.SCANNING
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Login, null, Modifier.size(18.dp))
                        },
                        label = {
                            Text("Datang (${effectiveConfig.attendanceCheckInStartTime}–${effectiveConfig.attendanceCheckInEndTime})")
                        },
                        modifier = Modifier.weight(1f).testTag("attendance_mode_datang_chip")
                    )
                    FilterChip(
                        selected = scanPurpose == CameraScanModePurpose.PULANG,
                        onClick = {
                            scanPurpose = CameraScanModePurpose.PULANG
                            userPickedDirection = true
                            rejectionReason = null
                            scannerTone = FaceScannerTone.SCANNING
                            barcodeTone = FaceScannerTone.SCANNING
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Logout, null, Modifier.size(18.dp))
                        },
                        label = {
                            Text("Pulang (${effectiveConfig.attendanceCheckOutStartTime}–${effectiveConfig.attendanceCheckOutEndTime})")
                        },
                        modifier = Modifier.weight(1f).testTag("attendance_mode_pulang_chip")
                    )
                }

                if (dzuhurFeatureAvailable) {
                    FilterChip(
                        selected = scanPurpose == CameraScanModePurpose.SHALAT_DZUHUR,
                        onClick = {
                            scanPurpose = CameraScanModePurpose.SHALAT_DZUHUR
                            userPickedDirection = true
                            rejectionReason = null
                            scannerTone = FaceScannerTone.SCANNING
                            barcodeTone = FaceScannerTone.SCANNING
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Mosque, null, Modifier.size(18.dp))
                        },
                        label = {
                            Text("Shalat Dzuhur (${effectiveConfig.dzuhurTime} WIB • Senin–Jumat → G7KAIH)")
                        },
                        modifier = Modifier.fillMaxWidth().testTag("attendance_mode_dzuhur_chip")
                    )
                } else {
                    Text(
                        text = "Presensi Shalat Dzuhur otomatis sedang dinonaktifkan di Pengaturan Admin.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = activeWindowDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (activeWindowAllowed) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        }

        // Real-time Automatic Face Scanner OR QR/Barcode Scanner Card (mutual CameraX exclusion)
        if (scanMode == AttendanceScanMode.FACE) {
            AutoFaceScanCard(
                title = "Pemindai Otomatis (${enrolledStudents.size} Wajah)",
                statusText = if (!isScanningEnabled) {
                    "Pemindaian dijeda — ketuk tombol Dijeda untuk mengaktifkan kembali"
                } else {
                    scannerStatusText
                },
                tone = if (!isScanningEnabled) FaceScannerTone.PAUSED else scannerTone,
                isScanningEnabled = isScanningEnabled,
                onToggleScanning = {
                    isScanningEnabled = !isScanningEnabled
                    if (isScanningEnabled) {
                        scannerStatusText = "Arahkan wajah siswa ke bingkai — otomatis teridentifikasi"
                        scannerTone = FaceScannerTone.SCANNING
                    }
                },
                defaultFrontCamera = false,
                onFrameAvailable = { bitmap, onComplete ->
                    scope.launch {
                        var nextDelayMs = 450L
                        try {
                            val students = latestEnrolled
                            if (students.isEmpty()) {
                                scannerTone = FaceScannerTone.WARNING
                                scannerStatusText = "Belum ada wajah siswa yang terekam di menu Kelola Wajah."
                                nextDelayMs = 1200L
                                return@launch
                            }

                            if (latestGeofenceEnabled && !latestWithinRadius) {
                                val msg = if (latestDeviceLocation == null) {
                                    "Menunggu sinyal GPS sekolah sebelum presensi otomatis..."
                                } else {
                                    "Di luar radius sekolah (${latestDistanceMeters?.roundToInt() ?: "?"} m > ${latestMaxRadius.toInt()} m)."
                                }
                                scannerTone = FaceScannerTone.WARNING
                                scannerStatusText = msg
                                rejectionReason = if (latestDeviceLocation != null) "Presensi ditolak: $msg" else null
                                nextDelayMs = 1000L
                                return@launch
                            }

                            val purpose = latestScanPurpose
                            val dateKeyNow = TimeAndPrayerUtils.todayDateKeyWib()
                            val nowWibCheck = TimeAndPrayerUtils.currentTimeWib()
                            val dzuhurEvalCheck = if (purpose == CameraScanModePurpose.SHALAT_DZUHUR) {
                                TimeAndPrayerUtils.evaluateDzuhurAttendanceWindow(
                                    nowWib = nowWibCheck,
                                    config = latestSchoolConfig,
                                    dateKey = dateKeyNow
                                )
                            } else null
                            val dir = if (purpose == CameraScanModePurpose.PULANG) {
                                AttendanceDirection.PULANG
                            } else {
                                AttendanceDirection.DATANG
                            }
                            val evalCheck = if (purpose != CameraScanModePurpose.SHALAT_DZUHUR) {
                                TimeAndPrayerUtils.evaluateAttendanceWindow(dir, nowWibCheck, latestSchoolConfig)
                            } else null

                            if (dzuhurEvalCheck != null && !dzuhurEvalCheck.allowedToScan) {
                                scannerTone = FaceScannerTone.WARNING
                                scannerStatusText = dzuhurEvalCheck.detailMessage
                                rejectionReason = "Presensi Shalat Dzuhur ditolak: ${dzuhurEvalCheck.detailMessage}"
                                nextDelayMs = 1200L
                                return@launch
                            }
                            if (evalCheck != null && !evalCheck.allowedToScan) {
                                scannerTone = FaceScannerTone.WARNING
                                scannerStatusText = evalCheck.detailMessage
                                rejectionReason = "Presensi ${dir.label} ditolak: ${evalCheck.detailMessage}"
                                nextDelayMs = 1200L
                                return@launch
                            }

                            val (extracted, matchRes) = withContext(Dispatchers.Default) {
                                val ext = FaceBiometricEngine.extractBiometricProfile(bitmap, includeThumbnail = false)
                                val match = if (ext is FaceExtractionResult.Success) {
                                    FaceBiometricEngine.findBestMatch(ext.embedding, students)
                                } else {
                                    null
                                }
                                ext to match
                            }

                            when (extracted) {
                                is FaceExtractionResult.Rejected -> {
                                    if (extracted.noFaceDetected) {
                                        scannerTone = FaceScannerTone.SCANNING
                                        scannerStatusText = "Arahkan wajah siswa ke bingkai — Presensi ${purpose.label} otomatis"
                                        nextDelayMs = 450L
                                    } else {
                                        scannerTone = FaceScannerTone.WARNING
                                        scannerStatusText = extracted.reason
                                        nextDelayMs = 550L
                                    }
                                }
                                is FaceExtractionResult.Success -> {
                                    val result = matchRes!!
                                    val matched = result.matchedStudent
                                    if (matched == null) {
                                        scannerTone = FaceScannerTone.WARNING
                                        scannerStatusText = "Wajah tidak dikenali (${(result.score * 100).toInt()}%)"
                                        rejectionReason = result.message
                                        nextDelayMs = 950L
                                    } else {
                                        rejectionReason = null
                                        val scorePct = (result.score * 100).toInt()
                                        val nowElapsed = SystemClock.elapsedRealtime()
                                        val scanCacheKey = "${matched.id}_${purpose.name}"
                                        val lastElapsed = recentStudentScans[scanCacheKey] ?: 0L
                                        val existingToday = latestTodayRecords.firstOrNull {
                                            it.studentAccountId == matched.id
                                        }
                                        val existingG7Today = latestTodayG7Logs.firstOrNull {
                                            it.studentAccountId == matched.id
                                        }

                                        if (purpose == CameraScanModePurpose.SHALAT_DZUHUR) {
                                            if (!matched.religion.equals("Islam", ignoreCase = true)) {
                                                scannerTone = FaceScannerTone.WARNING
                                                scannerStatusText = "${matched.fullName} beragama ${matched.religion} — khusus siswa Muslim."
                                                rejectionReason = "Presensi Shalat Dzuhur khusus untuk siswa beragama Islam (${matched.fullName}: ${matched.religion})."
                                                nextDelayMs = 1500L
                                                return@launch
                                            }
                                            val existingDzuhurTime = existingToday?.dzuhurTimeWib?.takeIf { it.isNotBlank() }
                                                ?: existingG7Today?.worshipDzuhurTime?.takeIf { it.isNotBlank() }
                                            if (existingDzuhurTime != null) {
                                                if (nowElapsed - lastElapsed >= 8_000L) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                                recentStudentScans[scanCacheKey] = nowElapsed
                                                val wasOnTime = TimeAndPrayerUtils.isPrayerOnTime(existingDzuhurTime, latestSchoolConfig.dzuhurTime)
                                                autoFeedback = AutoAttendanceFeedback(
                                                    student = matched,
                                                    scorePct = scorePct,
                                                    methodLabel = "Cocok $scorePct%",
                                                    modeLabel = "Shalat Dzuhur",
                                                    punctualityLabel = if (wasOnTime) "Tepat Waktu" else "Terlambat",
                                                    timeWib = existingDzuhurTime,
                                                    alreadyRecordedToday = true,
                                                    isDzuhurG7Synced = true,
                                                    recordedAtElapsed = nowElapsed
                                                )
                                                scannerTone = FaceScannerTone.MATCHED
                                                scannerStatusText = "${matched.fullName} sudah presensi Shalat Dzuhur ($existingDzuhurTime WIB)"
                                                nextDelayMs = 2200L
                                            } else if (nowElapsed - lastElapsed < 8_000L || latestIsBusy || latestOnRecordDzuhur == null) {
                                                scannerTone = FaceScannerTone.MATCHED
                                                scannerStatusText = "Teridentifikasi: ${matched.fullName} ($scorePct%)"
                                                nextDelayMs = 1400L
                                            } else {
                                                recentStudentScans[scanCacheKey] = nowElapsed
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val monthKey = TimeAndPrayerUtils.currentMonthKeyWib()
                                                val timeWib = TimeAndPrayerUtils.currentTimeWib()
                                                val finalDzEval = TimeAndPrayerUtils.evaluateDzuhurAttendanceWindow(
                                                    nowWib = timeWib,
                                                    config = latestSchoolConfig,
                                                    dateKey = dateKeyNow
                                                )
                                                val loc = latestDeviceLocation

                                                autoFeedback = AutoAttendanceFeedback(
                                                    student = matched,
                                                    scorePct = scorePct,
                                                    methodLabel = "Cocok $scorePct%",
                                                    modeLabel = "Shalat Dzuhur",
                                                    punctualityLabel = finalDzEval.punctualityLabel,
                                                    timeWib = timeWib,
                                                    alreadyRecordedToday = false,
                                                    isDzuhurG7Synced = true,
                                                    recordedAtElapsed = nowElapsed
                                                )
                                                scannerTone = FaceScannerTone.MATCHED
                                                scannerStatusText = "Shalat Dzuhur & G7KAIH tercatat: ${matched.fullName} ($timeWib WIB)"

                                                latestOnRecordDzuhur?.invoke(
                                                    matched,
                                                    dateKeyNow,
                                                    monthKey,
                                                    timeWib,
                                                    result.score,
                                                    loc?.latitude ?: schoolLat,
                                                    loc?.longitude ?: schoolLon,
                                                    latestDistanceMeters ?: 0.0,
                                                    latestWithinRadius,
                                                    "Presensi wajah otomatis ($scorePct%)"
                                                ) {
                                                    AdminSoundNotifier.playAttendanceSuccessSound(context)
                                                }
                                                nextDelayMs = 2400L
                                            }
                                        } else {
                                            val existingHadir = existingToday?.takeIf { it.statusEnum() == AttendanceStatus.HADIR }
                                            val alreadyDoneForDirection = existingHadir != null && if (dir == AttendanceDirection.DATANG) {
                                                existingHadir.checkInTimeWib.isNotBlank()
                                            } else {
                                                existingHadir.checkOutTimeWib.isNotBlank()
                                            }

                                            if (alreadyDoneForDirection) {
                                                if (nowElapsed - lastElapsed >= 8_000L) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                                recentStudentScans[scanCacheKey] = nowElapsed
                                                val recordedTime = if (dir == AttendanceDirection.DATANG) {
                                                    existingHadir!!.checkInTimeWib
                                                } else {
                                                    existingHadir!!.checkOutTimeWib
                                                }
                                                val timeLabel = recordedTime.ifBlank { nowWibCheck }
                                                val recordedPunctuality = if (dir == AttendanceDirection.DATANG) {
                                                    TimeAndPrayerUtils.evaluateCheckInPunctuality(timeLabel, latestSchoolConfig)?.label
                                                        ?: evalCheck!!.punctualityLabel
                                                } else {
                                                    TimeAndPrayerUtils.evaluateCheckOutPunctuality(timeLabel, latestSchoolConfig)?.label
                                                        ?: evalCheck!!.punctualityLabel
                                                }
                                                autoFeedback = AutoAttendanceFeedback(
                                                    student = matched,
                                                    scorePct = scorePct,
                                                    methodLabel = "Cocok $scorePct%",
                                                    modeLabel = dir.label,
                                                    punctualityLabel = recordedPunctuality,
                                                    timeWib = timeLabel,
                                                    alreadyRecordedToday = true,
                                                    recordedAtElapsed = nowElapsed
                                                )
                                                scannerTone = FaceScannerTone.MATCHED
                                                scannerStatusText = "${matched.fullName} sudah presensi ${dir.label.lowercase()} ($timeLabel WIB)"
                                                nextDelayMs = 2200L
                                            } else if (nowElapsed - lastElapsed < 8_000L || latestIsBusy) {
                                                scannerTone = FaceScannerTone.MATCHED
                                                scannerStatusText = "Teridentifikasi: ${matched.fullName} ($scorePct%)"
                                                nextDelayMs = 1400L
                                            } else {
                                                recentStudentScans[scanCacheKey] = nowElapsed
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                                                val dateKey = TimeAndPrayerUtils.todayDateKeyWib()
                                                val monthKey = TimeAndPrayerUtils.currentMonthKeyWib()
                                                val timeWib = TimeAndPrayerUtils.currentTimeWib()
                                                val finalEval = TimeAndPrayerUtils.evaluateAttendanceWindow(dir, timeWib, latestSchoolConfig)
                                                val loc = latestDeviceLocation

                                                autoFeedback = AutoAttendanceFeedback(
                                                    student = matched,
                                                    scorePct = scorePct,
                                                    methodLabel = "Cocok $scorePct%",
                                                    modeLabel = dir.label,
                                                    punctualityLabel = finalEval.punctualityLabel,
                                                    timeWib = timeWib,
                                                    alreadyRecordedToday = false,
                                                    recordedAtElapsed = nowElapsed
                                                )
                                                scannerTone = FaceScannerTone.MATCHED
                                                scannerStatusText = "Presensi ${dir.label} tercatat: ${matched.fullName} ($timeWib WIB)"

                                                latestOnRecordAttendance(
                                                    matched,
                                                    dateKey,
                                                    monthKey,
                                                    timeWib,
                                                    result.score,
                                                    loc?.latitude ?: schoolLat,
                                                    loc?.longitude ?: schoolLon,
                                                    latestDistanceMeters ?: 0.0,
                                                    latestWithinRadius,
                                                    "${dir.label} (${finalEval.punctualityLabel}): Presensi wajah otomatis terverifikasi ($scorePct%)",
                                                    AttendanceStatus.HADIR,
                                                    dir
                                                ) {
                                                    AdminSoundNotifier.playAttendanceSuccessSound(context)
                                                }
                                                nextDelayMs = 2400L
                                            }
                                        }
                                    }
                                }
                            }
                        } finally {
                            if (!bitmap.isRecycled) {
                                bitmap.recycle()
                            }
                            onComplete(nextDelayMs)
                        }
                    }
                }
            )

            // Pilihan Scan QR Code atau Kode Balok di bawah pemindai wajah
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Scan QR Code atau Kode Balok",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Gunakan pilihan ini untuk memindai Kode Balok NISN / QR Code pada Kartu Siswa apabila wajah tidak terbaca kamera.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            rejectionReason = null
                            barcodeTone = FaceScannerTone.SCANNING
                            barcodeStatusText = "Arahkan QR Code atau Kode Balok NISN Kartu Siswa ke kotak pemindai"
                            isBarcodeScanningEnabled = true
                            scanMode = AttendanceScanMode.BARCODE_OR_QR
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("switch_to_barcode_scan_button")
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Aktifkan Scan QR Code / Kode Balok")
                    }
                }
            }
        } else {
            BarcodeScanCard(
                title = "Scan QR Code / Kode Balok NISN",
                statusText = if (!isBarcodeScanningEnabled) {
                    "Pemindaian kode dijeda — ketuk tombol Dijeda untuk melanjutkan"
                } else {
                    barcodeStatusText
                },
                tone = if (!isBarcodeScanningEnabled) FaceScannerTone.PAUSED else barcodeTone,
                isScanningEnabled = isBarcodeScanningEnabled,
                onToggleScanning = {
                    isBarcodeScanningEnabled = !isBarcodeScanningEnabled
                    if (isBarcodeScanningEnabled) {
                        barcodeTone = FaceScannerTone.SCANNING
                        barcodeStatusText = "Arahkan QR Code atau Kode Balok NISN Kartu Siswa ke kotak pemindai"
                    }
                },
                onBarcodeDetected = { rawCode, onComplete ->
                    val code = rawCode.trim()
                    if (latestGeofenceEnabled && !latestWithinRadius) {
                        val msg = if (latestDeviceLocation == null) {
                            "Menunggu sinyal GPS sekolah sebelum presensi QR/Kode Balok..."
                        } else {
                            "Di luar radius sekolah (${latestDistanceMeters?.roundToInt() ?: "?"} m > ${latestMaxRadius.toInt()} m)."
                        }
                        barcodeTone = FaceScannerTone.WARNING
                        barcodeStatusText = msg
                        rejectionReason = if (latestDeviceLocation != null) "Presensi ditolak: $msg" else null
                        onComplete(1200L)
                        return@BarcodeScanCard
                    }

                    val purpose = latestScanPurpose
                    val dateKeyNow = TimeAndPrayerUtils.todayDateKeyWib()
                    val nowWibCheck = TimeAndPrayerUtils.currentTimeWib()
                    val dzuhurEvalCheck = if (purpose == CameraScanModePurpose.SHALAT_DZUHUR) {
                        TimeAndPrayerUtils.evaluateDzuhurAttendanceWindow(
                            nowWib = nowWibCheck,
                            config = latestSchoolConfig,
                            dateKey = dateKeyNow
                        )
                    } else null
                    val dir = if (purpose == CameraScanModePurpose.PULANG) {
                        AttendanceDirection.PULANG
                    } else {
                        AttendanceDirection.DATANG
                    }
                    val evalCheck = if (purpose != CameraScanModePurpose.SHALAT_DZUHUR) {
                        TimeAndPrayerUtils.evaluateAttendanceWindow(dir, nowWibCheck, latestSchoolConfig)
                    } else null

                    if (dzuhurEvalCheck != null && !dzuhurEvalCheck.allowedToScan) {
                        barcodeTone = FaceScannerTone.WARNING
                        barcodeStatusText = dzuhurEvalCheck.detailMessage
                        rejectionReason = "Presensi Shalat Dzuhur ditolak: ${dzuhurEvalCheck.detailMessage}"
                        onComplete(1200L)
                        return@BarcodeScanCard
                    }
                    if (evalCheck != null && !evalCheck.allowedToScan) {
                        barcodeTone = FaceScannerTone.WARNING
                        barcodeStatusText = evalCheck.detailMessage
                        rejectionReason = "Presensi ${dir.label} ditolak: ${evalCheck.detailMessage}"
                        onComplete(1200L)
                        return@BarcodeScanCard
                    }

                    val matched = latestAllStudents.firstOrNull { stu ->
                        stu.barcodeValue.equals(code, ignoreCase = true) ||
                            stu.identityNumber.equals(code, ignoreCase = true) ||
                            stu.id == code
                    }
                    if (matched == null) {
                        barcodeTone = FaceScannerTone.WARNING
                        barcodeStatusText = "Kode '$code' tidak terdaftar pada akun siswa aktif."
                        rejectionReason = "Kode '$code' belum terdaftar atau akun siswa nonaktif."
                        onComplete(1200L)
                        return@BarcodeScanCard
                    }

                    rejectionReason = null
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val scanCacheKey = "${matched.id}_${purpose.name}"
                    val lastElapsed = recentStudentScans[scanCacheKey] ?: 0L
                    val existingToday = latestTodayRecords.firstOrNull {
                        it.studentAccountId == matched.id
                    }
                    val existingG7Today = latestTodayG7Logs.firstOrNull {
                        it.studentAccountId == matched.id
                    }

                    if (purpose == CameraScanModePurpose.SHALAT_DZUHUR) {
                        if (!matched.religion.equals("Islam", ignoreCase = true)) {
                            barcodeTone = FaceScannerTone.WARNING
                            barcodeStatusText = "${matched.fullName} beragama ${matched.religion} — khusus siswa Muslim."
                            rejectionReason = "Presensi Shalat Dzuhur khusus untuk siswa beragama Islam (${matched.fullName}: ${matched.religion})."
                            onComplete(1500L)
                            return@BarcodeScanCard
                        }
                        val existingDzuhurTime = existingToday?.dzuhurTimeWib?.takeIf { it.isNotBlank() }
                            ?: existingG7Today?.worshipDzuhurTime?.takeIf { it.isNotBlank() }
                        if (existingDzuhurTime != null) {
                            if (nowElapsed - lastElapsed >= 6_000L) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            recentStudentScans[scanCacheKey] = nowElapsed
                            val wasOnTime = TimeAndPrayerUtils.isPrayerOnTime(existingDzuhurTime, latestSchoolConfig.dzuhurTime)
                            autoFeedback = AutoAttendanceFeedback(
                                student = matched,
                                scorePct = 100,
                                methodLabel = "QR / Kode Balok",
                                modeLabel = "Shalat Dzuhur",
                                punctualityLabel = if (wasOnTime) "Tepat Waktu" else "Terlambat",
                                timeWib = existingDzuhurTime,
                                alreadyRecordedToday = true,
                                isDzuhurG7Synced = true,
                                recordedAtElapsed = nowElapsed
                            )
                            barcodeTone = FaceScannerTone.MATCHED
                            barcodeStatusText = "${matched.fullName} sudah presensi Shalat Dzuhur ($existingDzuhurTime WIB)"
                            onComplete(2200L)
                        } else if (nowElapsed - lastElapsed < 6_000L || latestIsBusy || latestOnRecordDzuhur == null) {
                            barcodeTone = FaceScannerTone.MATCHED
                            barcodeStatusText = "Kode terbaca: ${matched.fullName}"
                            onComplete(1200L)
                        } else {
                            recentStudentScans[scanCacheKey] = nowElapsed
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val monthKey = TimeAndPrayerUtils.currentMonthKeyWib()
                            val timeWib = TimeAndPrayerUtils.currentTimeWib()
                            val finalDzEval = TimeAndPrayerUtils.evaluateDzuhurAttendanceWindow(
                                nowWib = timeWib,
                                config = latestSchoolConfig,
                                dateKey = dateKeyNow
                            )
                            val loc = latestDeviceLocation

                            autoFeedback = AutoAttendanceFeedback(
                                student = matched,
                                scorePct = 100,
                                methodLabel = "QR / Kode Balok",
                                modeLabel = "Shalat Dzuhur",
                                punctualityLabel = finalDzEval.punctualityLabel,
                                timeWib = timeWib,
                                alreadyRecordedToday = false,
                                isDzuhurG7Synced = true,
                                recordedAtElapsed = nowElapsed
                            )
                            barcodeTone = FaceScannerTone.MATCHED
                            barcodeStatusText = "Shalat Dzuhur & G7KAIH berhasil: ${matched.fullName} ($timeWib WIB)"

                            latestOnRecordDzuhur?.invoke(
                                matched,
                                dateKeyNow,
                                monthKey,
                                timeWib,
                                1.0,
                                loc?.latitude ?: schoolLat,
                                loc?.longitude ?: schoolLon,
                                latestDistanceMeters ?: 0.0,
                                latestWithinRadius,
                                "Presensi QR / Kode Balok ($code)"
                            ) {
                                AdminSoundNotifier.playAttendanceSuccessSound(context)
                            }
                            onComplete(2400L)
                        }
                    } else {
                        val existingHadir = existingToday?.takeIf { it.statusEnum() == AttendanceStatus.HADIR }
                        val alreadyDoneForDirection = existingHadir != null && if (dir == AttendanceDirection.DATANG) {
                            existingHadir.checkInTimeWib.isNotBlank()
                        } else {
                            existingHadir.checkOutTimeWib.isNotBlank()
                        }

                        if (alreadyDoneForDirection) {
                            if (nowElapsed - lastElapsed >= 6_000L) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            recentStudentScans[scanCacheKey] = nowElapsed
                            val recordedTime = if (dir == AttendanceDirection.DATANG) {
                                existingHadir!!.checkInTimeWib
                            } else {
                                existingHadir!!.checkOutTimeWib
                            }
                            val timeLabel = recordedTime.ifBlank { nowWibCheck }
                            val recordedPunctuality = if (dir == AttendanceDirection.DATANG) {
                                TimeAndPrayerUtils.evaluateCheckInPunctuality(timeLabel, latestSchoolConfig)?.label
                                    ?: evalCheck!!.punctualityLabel
                            } else {
                                TimeAndPrayerUtils.evaluateCheckOutPunctuality(timeLabel, latestSchoolConfig)?.label
                                    ?: evalCheck!!.punctualityLabel
                            }
                            autoFeedback = AutoAttendanceFeedback(
                                student = matched,
                                scorePct = 100,
                                methodLabel = "QR / Kode Balok",
                                modeLabel = dir.label,
                                punctualityLabel = recordedPunctuality,
                                timeWib = timeLabel,
                                alreadyRecordedToday = true,
                                recordedAtElapsed = nowElapsed
                            )
                            barcodeTone = FaceScannerTone.MATCHED
                            barcodeStatusText = "${matched.fullName} sudah presensi ${dir.label.lowercase()} ($timeLabel WIB)"
                            onComplete(2200L)
                        } else if (nowElapsed - lastElapsed < 6_000L || latestIsBusy) {
                            barcodeTone = FaceScannerTone.MATCHED
                            barcodeStatusText = "Kode terbaca: ${matched.fullName}"
                            onComplete(1200L)
                        } else {
                            recentStudentScans[scanCacheKey] = nowElapsed
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                            val dateKey = TimeAndPrayerUtils.todayDateKeyWib()
                            val monthKey = TimeAndPrayerUtils.currentMonthKeyWib()
                            val timeWib = TimeAndPrayerUtils.currentTimeWib()
                            val finalEval = TimeAndPrayerUtils.evaluateAttendanceWindow(dir, timeWib, latestSchoolConfig)
                            val loc = latestDeviceLocation

                            autoFeedback = AutoAttendanceFeedback(
                                student = matched,
                                scorePct = 100,
                                methodLabel = "QR / Kode Balok",
                                modeLabel = dir.label,
                                punctualityLabel = finalEval.punctualityLabel,
                                timeWib = timeWib,
                                alreadyRecordedToday = false,
                                recordedAtElapsed = nowElapsed
                            )
                            barcodeTone = FaceScannerTone.MATCHED
                            barcodeStatusText = "Presensi ${dir.label} berhasil: ${matched.fullName} ($timeWib WIB)"

                            latestOnRecordAttendance(
                                matched,
                                dateKey,
                                monthKey,
                                timeWib,
                                1.0,
                                loc?.latitude ?: schoolLat,
                                loc?.longitude ?: schoolLon,
                                latestDistanceMeters ?: 0.0,
                                latestWithinRadius,
                                "${dir.label} (${finalEval.punctualityLabel}): Presensi QR / Kode Balok terverifikasi ($code)",
                                AttendanceStatus.HADIR,
                                dir
                            ) {
                                AdminSoundNotifier.playAttendanceSuccessSound(context)
                            }
                            onComplete(2400L)
                        }
                    }
                }
            )

            OutlinedButton(
                onClick = {
                    rejectionReason = null
                    scanMode = AttendanceScanMode.FACE
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("switch_to_face_scan_button")
            ) {
                Icon(Icons.Rounded.FaceRetouchingNatural, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Kembali ke Pemindai Wajah Otomatis")
            }
        }

        AnimatedVisibility(visible = rejectionReason != null) {
            rejectionReason?.let { reason ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("auto_scan_rejection_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = autoFeedback != null) {
            autoFeedback?.let { feedback ->
                val matched = feedback.student
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().testTag("auto_scan_matched_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Base64Avatar(matched.facePhotoBase64, matched.fullName, size = 56.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = matched.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Kelas ${matched.className} • NISN ${matched.identityNumber.ifBlank { "-" }}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(2.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                StatusBadge(feedback.methodLabel, BadgeTone.SUCCESS)
                                val feedbackTone = when (feedback.punctualityLabel) {
                                    "Terlambat" -> BadgeTone.DANGER
                                    "Pulang Cepat" -> BadgeTone.WARNING
                                    else -> BadgeTone.PRIMARY
                                }
                                StatusBadge(
                                    text = if (feedback.alreadyRecordedToday) {
                                        "Sudah ${feedback.modeLabel} • ${feedback.punctualityLabel} (${feedback.timeWib} WIB)"
                                    } else {
                                        "${feedback.modeLabel} ${feedback.punctualityLabel} (${feedback.timeWib} WIB)"
                                    },
                                    tone = feedbackTone
                                )
                                if (feedback.isDzuhurG7Synced) {
                                    StatusBadge("Otomatis ke G7KAIH Beribadah", BadgeTone.SUCCESS)
                                }
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Terverifikasi",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        // Ringkasan Kehadiran Tercatat Hari Ini
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedClass.isBlank()) "Kehadiran Tercatat Hari Ini" else "Kehadiran Kelas $selectedClass Hari Ini",
                        style = MaterialTheme.typography.titleSmall
                    )
                    val checkedInCount = todayRecords.count { it.statusEnum() == AttendanceStatus.HADIR && it.checkInTimeWib.isNotBlank() }
                    val dzuhurCount = todayRecords.count { it.dzuhurTimeWib.isNotBlank() }
                    val checkedOutCount = todayRecords.count { it.checkOutTimeWib.isNotBlank() }
                    val summaryBadgeText = if (dzuhurCount > 0 || effectiveConfig.dzuhurAttendanceEnabled) {
                        "$checkedInCount Datang • $dzuhurCount Dzuhur • $checkedOutCount Pulang"
                    } else {
                        "$checkedInCount Datang • $checkedOutCount Pulang"
                    }
                    StatusBadge(summaryBadgeText, BadgeTone.PRIMARY)
                }
                if (availableClasses.isNotEmpty()) {
                    CollapsibleFilterSection(
                        title = "Filter Kelas Hari Ini",
                        activeSummary = if (selectedClass.isBlank()) "Semua Kelas" else "Kelas $selectedClass",
                        activeCount = if (selectedClass.isBlank()) 0 else 1,
                        onReset = { selectedClass = "" },
                        testTag = "camera_today_filter_toggle"
                    ) {
                        ClassFilterBar(
                            selectedClass = selectedClass,
                            availableClasses = availableClasses,
                            onClassSelected = { selectedClass = it },
                            testTagPrefix = "camera_today_class"
                        )
                    }
                }
                if (todayRecords.isEmpty()) {
                    Text(
                        text = if (selectedClass.isBlank()) {
                            "Belum ada siswa yang tercatat hari ini (${TimeAndPrayerUtils.formatReadableDate(todayKey)})."
                        } else {
                            "Belum ada siswa kelas $selectedClass yang tercatat hari ini."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    todayRecords.take(8).forEach { rec ->
                        val tone = when (rec.statusEnum()) {
                            AttendanceStatus.HADIR -> BadgeTone.SUCCESS
                            AttendanceStatus.IZIN, AttendanceStatus.SAKIT -> BadgeTone.WARNING
                            AttendanceStatus.ALPHA -> BadgeTone.DANGER
                        }
                        val isHadir = rec.statusEnum() == AttendanceStatus.HADIR
                        val checkInEval = if (isHadir) {
                            TimeAndPrayerUtils.evaluateCheckInPunctuality(rec.checkInTimeWib, effectiveConfig)
                        } else null
                        val checkOutEval = if (isHadir) {
                            TimeAndPrayerUtils.evaluateCheckOutPunctuality(rec.checkOutTimeWib, effectiveConfig)
                        } else null
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.studentName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    text = buildString {
                                        append("Kelas ${rec.className} • Datang: ${rec.checkInTimeWib.ifBlank { "-" }}")
                                        if (checkInEval?.isIssue == true) append(" (${checkInEval.label})")
                                        if (rec.dzuhurTimeWib.isNotBlank()) append(" • Dzuhur: ${rec.dzuhurTimeWib}")
                                        append(" • Pulang: ${rec.checkOutTimeWib.ifBlank { "-" }}")
                                        if (checkOutEval?.isIssue == true) append(" (${checkOutEval.label})")
                                        append(" WIB")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (checkInEval?.isIssue == true || checkOutEval?.isIssue == true) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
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
                                        text = if (rec.dzuhurOnTime) "Dzuhur ✓" else "Dzuhur",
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
                    }
                }
            }
        }
    }

    if (showCoordinateDialog && onUpdateSchoolConfig != null) {
        SchoolConfigDialog(
            initial = effectiveConfig,
            onDismiss = { showCoordinateDialog = false },
            onSave = { updated ->
                onUpdateSchoolConfig(updated)
                showCoordinateDialog = false
            },
            onMessage = onMessage
        )
    }

    if (showAttendanceTimeDialog && onUpdateSchoolConfig != null) {
        AdminAttendanceTimeSettingsDialog(
            initial = effectiveConfig,
            onDismiss = { showAttendanceTimeDialog = false },
            onSave = { updated ->
                onUpdateSchoolConfig(updated)
                showAttendanceTimeDialog = false
            }
        )
    }
}

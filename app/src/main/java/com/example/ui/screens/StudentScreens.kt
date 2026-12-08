package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.biometric.ImageUtils
import com.example.data.model.AppConstants
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.LeaveType
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.G7KaihLog
import com.example.reminder.G7KaihPushManager
import com.example.reminder.G7KaihReminderPrefs
import com.example.reminder.G7KaihReminderScheduler
import com.example.ui.components.BadgeTone
import com.example.ui.components.Base64PhotoCard
import com.example.ui.components.CollapsibleFilterSection
import com.example.ui.components.DropdownOption
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterDropdownField
import com.example.ui.components.StatusBadge
import com.example.util.TimeAndPrayerUtils
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentLeaveScreen(
    student: UserAccount,
    requests: List<LeaveRequest>,
    isBusy: Boolean,
    onSubmitLeave: (
        student: UserAccount,
        leaveType: LeaveType,
        startDate: String,
        endDate: String,
        reason: String,
        attachmentBase64: String?,
        onDone: () -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    var selectedStatusFilter by remember { mutableStateOf<LeaveStatus?>(null) }
    val allMyRequests = remember(requests, student.email) {
        requests.filter { it.studentEmail.equals(student.email, ignoreCase = true) }
            .sortedByDescending { it.startDate }
    }
    val myRequests = remember(allMyRequests, selectedStatusFilter) {
        if (selectedStatusFilter == null) allMyRequests
        else allMyRequests.filter { it.status == selectedStatusFilter!!.name }
    }

    var showCreate by remember { mutableStateOf(false) }
    var leaveType by remember { mutableStateOf(LeaveType.IZIN) }
    var startDate by remember { mutableStateOf(TimeAndPrayerUtils.todayDateKeyWib()) }
    var endDate by remember { mutableStateOf(TimeAndPrayerUtils.todayDateKeyWib()) }
    var reason by remember { mutableStateOf("") }
    var attachmentBase64 by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = ImageUtils.uriToCompressedBase64(context, uri, maxDim = 720)
            if (encoded.isNullOrBlank()) {
                formError = "Gagal memproses foto surat izin. Pilih gambar lain."
            } else {
                attachmentBase64 = encoded
                formError = null
            }
        }
    }

    val cameraPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            attachmentBase64 = ImageUtils.bitmapToBase64Jpeg(
                bitmap = bitmap,
                maxDim = 720,
                quality = 75,
                maxBase64Len = 175000
            )
            bitmap.recycle()
            formError = null
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreate = true },
                modifier = Modifier.testTag("create_leave_fab")
            ) {
                Icon(Icons.Rounded.NoteAdd, contentDescription = "Ajukan Izin atau Sakit")
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Pengajuan Izin, Sakit & Dispensasi", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Ajukan ketidakhadiran dan pantau keterangan persetujuan (Disetujui / Ditolak) dari Wali Kelas, Guru BK, atau Admin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (allMyRequests.isNotEmpty()) {
                val selectedLeaveStatusLabel = when (val st = selectedStatusFilter) {
                    null -> "Semua (${allMyRequests.size})"
                    else -> "${st.label} (${allMyRequests.count { it.status == st.name }})"
                }
                CollapsibleFilterSection(
                    title = "Filter Pengajuan",
                    activeSummary = selectedLeaveStatusLabel,
                    activeCount = if (selectedStatusFilter == null) 0 else 1,
                    onReset = { selectedStatusFilter = null },
                    testTag = "student_leave_filter_toggle"
                ) {
                    val leaveStatusOptions = remember(allMyRequests) {
                        listOf(DropdownOption<LeaveStatus?>(null, "Semua (${allMyRequests.size})")) +
                            LeaveStatus.entries.map { st ->
                                val count = allMyRequests.count { it.status == st.name }
                                DropdownOption<LeaveStatus?>(st, "${st.label} ($count)")
                            }
                    }
                    FilterDropdownField(
                        label = "Filter Status Pengajuan",
                        selectedLabel = selectedLeaveStatusLabel,
                        options = leaveStatusOptions,
                        selectedValue = selectedStatusFilter,
                        onOptionSelected = { selectedStatusFilter = it },
                        leadingIcon = Icons.Rounded.FilterList,
                        fieldTestTag = "student_leave_status_dropdown",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (myRequests.isEmpty()) {
                EmptyStateCard(
                    title = if (allMyRequests.isEmpty()) "Belum Ada Pengajuan" else "Tidak Ada Pengajuan ${selectedStatusFilter?.label ?: ""}",
                    description = if (allMyRequests.isEmpty()) {
                        "Tekan tombol + di kanan bawah jika ingin mengajukan izin, sakit, atau dispensasi."
                    } else {
                        "Pilih filter status lain untuk melihat riwayat pengajuan izin Anda."
                    },
                    icon = Icons.Rounded.NoteAdd
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(myRequests, key = { it.id }) { req ->
                        val statusEnum = req.statusEnum()
                        val tone = when (statusEnum) {
                            LeaveStatus.MENUNGGU -> BadgeTone.WARNING
                            LeaveStatus.DISETUJUI -> BadgeTone.SUCCESS
                            LeaveStatus.DITOLAK -> BadgeTone.DANGER
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp)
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
                                    Text(
                                        text = "${req.typeEnum().label} • ${req.startDate} s.d. ${req.endDate}",
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusBadge(statusEnum.label, tone)
                                }
                                Text(req.reason, style = MaterialTheme.typography.bodyMedium)
                                if (req.attachmentBase64.isNotBlank()) {
                                    Base64PhotoCard(req.attachmentBase64, "Lampiran Izin", height = 140.dp)
                                }

                                val statusBannerBg = when (statusEnum) {
                                    LeaveStatus.DISETUJUI -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    LeaveStatus.DITOLAK -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
                                    LeaveStatus.MENUNGGU -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                                }
                                val statusBannerFg = when (statusEnum) {
                                    LeaveStatus.DISETUJUI -> MaterialTheme.colorScheme.onPrimaryContainer
                                    LeaveStatus.DITOLAK -> MaterialTheme.colorScheme.onErrorContainer
                                    LeaveStatus.MENUNGGU -> MaterialTheme.colorScheme.onTertiaryContainer
                                }
                                val statusIcon = when (statusEnum) {
                                    LeaveStatus.DISETUJUI -> Icons.Rounded.CheckCircle
                                    LeaveStatus.DITOLAK -> Icons.Rounded.Cancel
                                    LeaveStatus.MENUNGGU -> Icons.Rounded.HourglassTop
                                }
                                Surface(
                                    color = statusBannerBg,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("student_leave_status_${req.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = statusIcon,
                                            contentDescription = statusEnum.label,
                                            tint = statusBannerFg,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = when (statusEnum) {
                                                    LeaveStatus.DISETUJUI -> "Keterangan Izin: DISETUJUI"
                                                    LeaveStatus.DITOLAK -> "Keterangan Izin: DITOLAK"
                                                    LeaveStatus.MENUNGGU -> "Keterangan Izin: MENUNGGU VERIFIKASI"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = statusBannerFg
                                            )
                                            Text(
                                                text = when (statusEnum) {
                                                    LeaveStatus.DISETUJUI -> {
                                                        val by = req.reviewedByName.ifBlank { "Wali Kelas / Guru BK / Admin" }
                                                        val attType = if (req.typeEnum() == LeaveType.SAKIT) "Sakit" else "Izin"
                                                        "Diverifikasi oleh $by • Kehadiran tercatat sebagai $attType."
                                                    }
                                                    LeaveStatus.DITOLAK -> {
                                                        val by = req.reviewedByName.ifBlank { "Wali Kelas / Guru BK / Admin" }
                                                        "Diverifikasi oleh $by."
                                                    }
                                                    LeaveStatus.MENUNGGU ->
                                                        "Menunggu tinjauan Wali Kelas, Guru BK, atau Admin."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = statusBannerFg
                                            )
                                            if (req.reviewNote.isNotBlank()) {
                                                Text(
                                                    text = "Catatan: ${req.reviewNote}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = statusBannerFg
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
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Ajukan Izin / Sakit") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LeaveType.entries.forEach { t ->
                            FilterChip(
                                selected = leaveType == t,
                                onClick = { leaveType = t },
                                label = { Text(t.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it },
                        label = { Text("Tanggal Mulai (yyyy-MM-dd)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it },
                        label = { Text("Tanggal Selesai (yyyy-MM-dd)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Alasan / Keterangan") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("leave_reason_input")
                    )
                    Text(
                        text = "Bukti Foto Surat Izin (Wajib)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Lampirkan foto surat izin / surat keterangan dokter agar pengajuan dapat dikirim.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { cameraPicker.launch(null) },
                            modifier = Modifier.weight(1f).testTag("leave_camera_btn")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Foto Surat")
                        }
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).testTag("leave_gallery_btn")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Galeri")
                        }
                    }
                    if (!attachmentBase64.isNullOrBlank()) {
                        Base64PhotoCard(
                            base64 = attachmentBase64!!,
                            contentDescription = "Preview Bukti Foto Surat Izin",
                            height = 140.dp
                        )
                        Text(
                            text = "Bukti foto surat izin sudah dilampirkan.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = "Belum ada foto surat izin yang dilampirkan.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (formError != null) {
                        Text(formError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reason.trim().length < 3) {
                            formError = "Alasan minimal 3 karakter."
                            return@Button
                        }
                        if (startDate.length != 10 || endDate.length != 10) {
                            formError = "Format tanggal harus yyyy-MM-dd."
                            return@Button
                        }
                        if (attachmentBase64.isNullOrBlank()) {
                            formError = "Bukti foto surat izin wajib dilampirkan."
                            return@Button
                        }
                        onSubmitLeave(student, leaveType, startDate, endDate, reason, attachmentBase64) {
                            reason = ""
                            attachmentBase64 = null
                            formError = null
                            showCreate = false
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("submit_leave_button")
                ) {
                    Text("Kirim")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    formError = null
                    showCreate = false
                }) { Text("Batal") }
            }
        )
    }
}

private enum class StudentG7Tab {
    BAGAN,
    HISTORY
}

private data class BaganHabitNode(
    val number: Int,
    val title: String,
    val scheduleText: String,
    val statusBadge: String,
    val tone: BadgeTone,
    val icon: ImageVector,
    val done: Boolean,
    val lockedExpired: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentG7KaihScreen(
    student: UserAccount,
    schoolConfig: SchoolConfig?,
    logs: List<G7KaihLog>,
    isBusy: Boolean,
    onSaveLog: (G7KaihLog, String) -> Unit,
    onMessage: (String) -> Unit,
    isOnline: Boolean = true,
    pendingSyncCount: Int = 0,
    isSyncing: Boolean = false,
    onSyncNow: () -> Unit = {}
) {
    val context = LocalContext.current
    val today = remember { TimeAndPrayerUtils.todayDateKeyWib() }
    val month = remember { TimeAndPrayerUtils.currentMonthKeyWib() }

    val myHistoryLogs = remember(logs, student.id, student.email) {
        logs.filter {
            it.studentAccountId == student.id || it.studentEmail.equals(student.email, ignoreCase = true)
        }.sortedByDescending { it.dateKey }
    }

    val todayLog = remember(myHistoryLogs, student.id, today) {
        myHistoryLogs.firstOrNull { it.dateKey == today } ?: G7KaihLog(
            studentAccountId = student.id,
            studentName = student.fullName,
            studentEmail = student.email.lowercase(),
            className = student.className,
            religion = student.religion.ifBlank { "Islam" },
            dateKey = today,
            monthKey = month,
            waliKelasEmail = student.waliKelasEmail,
            bkEmails = student.bkEmails,
            adminEmails = student.adminEmails.ifEmpty { listOf(AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) },
            libraryEmails = student.libraryEmails
        )
    }

    var selectedTab by remember { mutableStateOf(StudentG7Tab.BAGAN) }
    var selectedHabitNumber by remember { mutableStateOf<Int?>(null) }
    var historySelectedMonth by remember { mutableStateOf("") }

    BackHandler(enabled = selectedTab == StudentG7Tab.BAGAN && selectedHabitNumber != null) {
        selectedHabitNumber = null
    }

    var wakeInput by remember(todayLog.wakeUpTimeWib) {
        mutableStateOf(todayLog.wakeUpTimeWib.ifBlank { TimeAndPrayerUtils.currentTimeWib() })
    }
    var exerciseType by remember(todayLog.exerciseType) {
        mutableStateOf(todayLog.exerciseType.ifBlank { "Senam / Jogging Pagi" })
    }
    val healthyMenuFeatureEnabled = schoolConfig?.healthyMenuSelectionEnabled ?: true
    val configuredHealthyMenus = remember(schoolConfig?.healthyMealMenuOptions) {
        TimeAndPrayerUtils.effectiveHealthyMealMenus(schoolConfig)
    }
    val initialMealSelection = remember(todayLog.mealMenuNote, configuredHealthyMenus) {
        TimeAndPrayerUtils.parseHealthyMenuNote(todayLog.mealMenuNote, configuredHealthyMenus)
    }
    var selectedMealOption by remember(todayLog.mealMenuNote, configuredHealthyMenus) {
        mutableStateOf(initialMealSelection.selectedOption)
    }
    var customMealMenuText by remember(todayLog.mealMenuNote, configuredHealthyMenus) {
        mutableStateOf(initialMealSelection.customText)
    }
    val resolvedMealMenuNote = TimeAndPrayerUtils.resolveHealthyMenuNote(
        selectedOption = selectedMealOption,
        customText = customMealMenuText
    )
    var studySubject by remember(todayLog.studySubject) {
        mutableStateOf(todayLog.studySubject)
    }
    var studyTimeInput by remember(todayLog.studyTimeWib) {
        mutableStateOf(todayLog.studyTimeWib.ifBlank { TimeAndPrayerUtils.currentTimeWib() })
    }
    var worshipGeneralNote by remember(todayLog.worshipGeneralNote) {
        mutableStateOf(todayLog.worshipGeneralNote)
    }
    var communityActivity by remember(todayLog.communityActivity) {
        mutableStateOf(todayLog.communityActivity)
    }
    var communityPhoto by remember(todayLog.communityPhotoBase64) {
        mutableStateOf(todayLog.communityPhotoBase64)
    }
    var sleepTimeInput by remember(todayLog.sleepTimeWib) {
        mutableStateOf(todayLog.sleepTimeWib.ifBlank { TimeAndPrayerUtils.currentTimeWib() })
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val encoded = try {
                ImageUtils.bitmapToBase64JpegMax100Kb(bitmap)
            } finally {
                bitmap.recycle()
            }
            if (encoded.isNotBlank() && encoded.length <= 102400) {
                communityPhoto = encoded
            } else {
                onMessage("Foto gagal dikompresi ke batas maksimal 100 KB.")
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = ImageUtils.uriToCompressedBase64Max100Kb(context, uri)
            if (!encoded.isNullOrBlank() && encoded.length <= 102400) {
                communityPhoto = encoded
            } else {
                onMessage("Foto galeri gagal dimuat atau melebihi batas maksimal 100 KB.")
            }
        }
    }

    fun persist(updated: G7KaihLog, msg: String) {
        val count = TimeAndPrayerUtils.computeG7CompletedCount(
            wakeUpDone = updated.wakeUpDone,
            worshipDone = updated.worshipDone,
            exerciseDone = updated.exerciseDone,
            mealBreakfastDone = updated.mealBreakfastDone,
            mealLunchDone = updated.mealLunchDone,
            mealDinnerDone = updated.mealDinnerDone,
            studyDone = updated.studyDone,
            communityDone = updated.communityDone,
            sleepDone = updated.sleepDone
        )
        onSaveLog(updated.copy(completedCount = count), msg)
    }

    var nowWib by remember { mutableStateOf(TimeAndPrayerUtils.currentTimeWib()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowWib = TimeAndPrayerUtils.currentTimeWib()
            delay(30_000L)
        }
    }

    val pendingWarnings = remember(todayLog, schoolConfig, nowWib) {
        TimeAndPrayerUtils.computePendingG7Warnings(todayLog, schoolConfig, nowWib)
    }
    val overdueWarnings = remember(pendingWarnings) {
        pendingWarnings.filter { it.isOverdue }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasNotifPermission by remember {
        mutableStateOf(G7KaihReminderScheduler.hasNotificationPermission(context))
    }
    var canExactAlarm by remember {
        mutableStateOf(G7KaihReminderScheduler.canScheduleExactAlarms(context))
    }
    var canFullScreenIntent by remember {
        mutableStateOf(G7KaihReminderScheduler.canUseFullScreenIntent(context))
    }
    var permissionRequested by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, schoolConfig, student.religion) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val notifNow = G7KaihReminderScheduler.hasNotificationPermission(context)
                val exactNow = G7KaihReminderScheduler.canScheduleExactAlarms(context)
                val fullNow = G7KaihReminderScheduler.canUseFullScreenIntent(context)
                hasNotifPermission = notifNow
                canExactAlarm = exactNow
                canFullScreenIntent = fullNow
                if (G7KaihReminderPrefs.isStudentSessionActive(context) &&
                    G7KaihReminderPrefs.isManagedNotificationsEnabled(context) &&
                    notifNow
                ) {
                    G7KaihReminderScheduler.scheduleAllReminders(context, schoolConfig, student.religion)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted && G7KaihReminderPrefs.isStudentSessionActive(context)) {
            G7KaihReminderPrefs.setEnabled(context, true)
            G7KaihReminderScheduler.scheduleAllReminders(context, schoolConfig, student.religion)
        } else {
            G7KaihReminderPrefs.setEnabled(context, false)
            G7KaihReminderScheduler.cancelAllReminders(context)
            if (!granted) {
                onMessage("Izin notifikasi perangkat diperlukan agar alarm & pengingat G7KAIH dapat berjalan.")
            }
        }
    }

    val g7NotifEnabledByStaff = schoolConfig?.g7NotificationsEnabled ?: true
    val isRealStudentSession = G7KaihReminderPrefs.isStudentSessionActive(context)

    LaunchedEffect(g7NotifEnabledByStaff, isRealStudentSession) {
        val grantedNow = G7KaihReminderScheduler.hasNotificationPermission(context)
        hasNotifPermission = grantedNow
        canExactAlarm = G7KaihReminderScheduler.canScheduleExactAlarms(context)
        canFullScreenIntent = G7KaihReminderScheduler.canUseFullScreenIntent(context)
        if (g7NotifEnabledByStaff &&
            isRealStudentSession &&
            !grantedNow &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !permissionRequested
        ) {
            permissionRequested = true
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(todayLog, schoolConfig, hasNotifPermission, g7NotifEnabledByStaff, isRealStudentSession) {
        G7KaihReminderPrefs.setManagedNotificationsEnabled(context, g7NotifEnabledByStaff)
        G7KaihReminderPrefs.syncTodayProgress(context, student.fullName, todayLog)
        if (g7NotifEnabledByStaff && hasNotifPermission && isRealStudentSession) {
            G7KaihReminderPrefs.setEnabled(context, true)
            G7KaihReminderScheduler.scheduleAllReminders(context, schoolConfig, student.religion)
        } else {
            G7KaihReminderPrefs.setEnabled(context, false)
            G7KaihReminderScheduler.cancelAllReminders(context)
        }
    }

    LaunchedEffect(student.id, student.email, student.className, student.religion, schoolConfig, hasNotifPermission) {
        G7KaihPushManager.syncStudentPushRegistration(
            context = context,
            student = student,
            schoolConfig = schoolConfig,
            hasPermission = hasNotifPermission
        )
    }

    LaunchedEffect(overdueWarnings, student.id, today, hasNotifPermission, g7NotifEnabledByStaff, isRealStudentSession) {
        if (g7NotifEnabledByStaff && hasNotifPermission && isRealStudentSession && overdueWarnings.isNotEmpty()) {
            val sig = overdueWarnings.joinToString("|") { "${it.habitNumber}:${it.title}" }
            val studentKey = student.id.ifBlank { student.email.lowercase() }
            if (G7KaihReminderPrefs.markAndCheckStudentOverdue(context, studentKey, today, sig)) {
                val summary = overdueWarnings.joinToString(", ") { it.title }
                G7KaihReminderScheduler.postStudentAlarmNotification(
                    context = context,
                    title = "Alarm G7KAIH Terlewat (${student.fullName})",
                    message = "Kegiatan belum dilakukan melewati batas jam: $summary. Segera periksa jadwal G7KAIH.",
                    habitKey = "daily_recap",
                    notificationId = 7801
                )
            }
        }
    }

    val wakeLocked = schoolConfig?.wakeUpTimeLocked ?: true
    val (wakeStartMins, wakeEndMins) = TimeAndPrayerUtils.wakeUpRange(schoolConfig)
    val wakeRangeLabel = TimeAndPrayerUtils.formatRangeLabel(wakeStartMins, wakeEndMins)
    val wakeStartText = "%02d:%02d".format(java.util.Locale.US, wakeStartMins / 60, wakeStartMins % 60)
    val wakeWindow = TimeAndPrayerUtils.wakeUpWindowStatus(nowWib, schoolConfig)

    val exerciseFree = schoolConfig?.exerciseFreeTime ?: true
    val (exStartMins, exEndMins) = TimeAndPrayerUtils.exerciseRange(schoolConfig)
    val exerciseRangeLabel = TimeAndPrayerUtils.formatRangeLabel(exStartMins, exEndMins)
    val exerciseStartText = "%02d:%02d".format(java.util.Locale.US, exStartMins / 60, exStartMins % 60)
    val exerciseWindow = TimeAndPrayerUtils.exerciseWindowStatus(nowWib, schoolConfig)

    val mealLocked = schoolConfig?.mealTimeLocked ?: true
    val breakfastRangeLabel = TimeAndPrayerUtils.mealRange(TimeAndPrayerUtils.MealSlot.BREAKFAST, schoolConfig)
        .let { TimeAndPrayerUtils.formatRangeLabel(it.first, it.second) }
    val lunchRangeLabel = TimeAndPrayerUtils.mealRange(TimeAndPrayerUtils.MealSlot.LUNCH, schoolConfig)
        .let { TimeAndPrayerUtils.formatRangeLabel(it.first, it.second) }
    val dinnerRangeLabel = TimeAndPrayerUtils.mealRange(TimeAndPrayerUtils.MealSlot.DINNER, schoolConfig)
        .let { TimeAndPrayerUtils.formatRangeLabel(it.first, it.second) }
    val breakfastWindow = TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.BREAKFAST, nowWib, schoolConfig)
    val lunchWindow = TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.LUNCH, nowWib, schoolConfig)
    val dinnerWindow = TimeAndPrayerUtils.mealWindowStatus(TimeAndPrayerUtils.MealSlot.DINNER, nowWib, schoolConfig)
    val mealCount = listOf(todayLog.mealBreakfastDone, todayLog.mealLunchDone, todayLog.mealDinnerDone).count { it }

    val studyLocked = schoolConfig?.studyTimeLocked ?: false
    val (studyStartMins, studyEndMins) = TimeAndPrayerUtils.studyRange(schoolConfig)
    val studyRangeLabel = TimeAndPrayerUtils.formatRangeLabel(studyStartMins, studyEndMins)
    val studyStartText = "%02d:%02d".format(java.util.Locale.US, studyStartMins / 60, studyStartMins % 60)
    val studyWindow = TimeAndPrayerUtils.studyWindowStatus(nowWib, schoolConfig)

    val communityPhotoRequired = schoolConfig?.communityPhotoRequired ?: true

    val sleepLocked = schoolConfig?.sleepTimeLocked ?: true
    val (sleepStartMins, sleepEndMins) = TimeAndPrayerUtils.sleepRange(schoolConfig)
    val sleepRangeLabel = TimeAndPrayerUtils.formatRangeLabel(sleepStartMins, sleepEndMins)
    val sleepStartText = "%02d:%02d".format(java.util.Locale.US, sleepStartMins / 60, sleepStartMins % 60)
    val sleepWindow = TimeAndPrayerUtils.sleepWindowStatus(nowWib, schoolConfig)

    val prayerCountDone = listOf(
        todayLog.worshipSubuhTime,
        todayLog.worshipDzuhurTime,
        todayLog.worshipAsharTime,
        todayLog.worshipMaghribTime,
        todayLog.worshipIsyaTime
    ).count { it.isNotBlank() }

    val baganNodes = remember(
        todayLog,
        schoolConfig,
        wakeWindow,
        exerciseWindow,
        breakfastWindow,
        lunchWindow,
        dinnerWindow,
        mealCount,
        studyWindow,
        sleepWindow,
        prayerCountDone,
        student.religion
    ) {
        val mealExpiredAny = mealLocked && (
            (!todayLog.mealBreakfastDone && breakfastWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED) ||
                (!todayLog.mealLunchDone && lunchWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED) ||
                (!todayLog.mealDinnerDone && dinnerWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED)
            )
        val mealOpenAny = (!todayLog.mealBreakfastDone && breakfastWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN) ||
            (!todayLog.mealLunchDone && lunchWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN) ||
            (!todayLog.mealDinnerDone && dinnerWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN)

        listOf(
            BaganHabitNode(
                number = 1,
                title = "Bangun Pagi",
                scheduleText = if (wakeLocked) wakeRangeLabel else "Bebas ($wakeRangeLabel)",
                statusBadge = when {
                    todayLog.wakeUpDone -> "${todayLog.wakeUpTimeWib} WIB"
                    !wakeLocked -> "Fleksibel"
                    wakeWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> "Terlewat"
                    wakeWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN -> "Dibuka"
                    else -> "Buka $wakeStartText"
                },
                tone = when {
                    todayLog.wakeUpDone -> BadgeTone.SUCCESS
                    wakeWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> BadgeTone.DANGER
                    wakeWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN -> BadgeTone.PRIMARY
                    else -> BadgeTone.NEUTRAL
                },
                icon = Icons.Rounded.Alarm,
                done = todayLog.wakeUpDone,
                lockedExpired = wakeLocked && !todayLog.wakeUpDone && wakeWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED
            ),
            BaganHabitNode(
                number = 2,
                title = "Beribadah",
                scheduleText = when {
                    !student.religion.equals("Islam", true) -> "Ibadah Harian"
                    TimeAndPrayerUtils.isDzuhurAutoAttendanceActive(today, schoolConfig) -> "5 Waktu • Dzuhur Sekolah"
                    else -> "Shalat 5 Waktu"
                },
                statusBadge = when {
                    todayLog.worshipDone -> "Lengkap"
                    student.religion.equals("Islam", true) -> "$prayerCountDone/5 Shalat"
                    else -> "Belum"
                },
                tone = if (todayLog.worshipDone) BadgeTone.SUCCESS else if (prayerCountDone > 0) BadgeTone.PRIMARY else BadgeTone.WARNING,
                icon = Icons.Rounded.Mosque,
                done = todayLog.worshipDone,
                lockedExpired = false
            ),
            BaganHabitNode(
                number = 3,
                title = "Berolahraga",
                scheduleText = if (exerciseFree) "Waktu Bebas" else exerciseRangeLabel,
                statusBadge = when {
                    todayLog.exerciseDone -> "Sudah"
                    exerciseFree -> "Bebas"
                    exerciseWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> "Terlewat"
                    exerciseWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN -> "Dibuka"
                    else -> "Buka $exerciseStartText"
                },
                tone = when {
                    todayLog.exerciseDone -> BadgeTone.SUCCESS
                    !exerciseFree && exerciseWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> BadgeTone.DANGER
                    exerciseFree || exerciseWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN -> BadgeTone.PRIMARY
                    else -> BadgeTone.NEUTRAL
                },
                icon = Icons.Rounded.DirectionsRun,
                done = todayLog.exerciseDone,
                lockedExpired = !exerciseFree && !todayLog.exerciseDone && exerciseWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED
            ),
            BaganHabitNode(
                number = 4,
                title = "Makan Sehat",
                scheduleText = when {
                    todayLog.mealMenuNote.isNotBlank() -> todayLog.mealMenuNote
                    mealLocked -> "Pagi•Siang•Malam"
                    else -> "Jadwal Bebas"
                },
                statusBadge = when {
                    mealCount == 3 -> "3/3 Lengkap"
                    mealOpenAny -> "Dibuka ($mealCount/3)"
                    mealExpiredAny -> "Ada Terlewat ($mealCount/3)"
                    else -> "$mealCount/3 Makan"
                },
                tone = when {
                    mealCount == 3 -> BadgeTone.SUCCESS
                    mealOpenAny -> BadgeTone.PRIMARY
                    mealExpiredAny -> BadgeTone.DANGER
                    else -> BadgeTone.NEUTRAL
                },
                icon = Icons.Rounded.Restaurant,
                done = mealCount == 3,
                lockedExpired = mealExpiredAny && !mealOpenAny && mealCount < 3
            ),
            BaganHabitNode(
                number = 5,
                title = "Gemar Belajar",
                scheduleText = if (studyLocked) studyRangeLabel else "Bebas (Tanpa Batas)",
                statusBadge = when {
                    todayLog.studyDone -> todayLog.studyTimeWib
                    !studyLocked -> "Bebas"
                    studyWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> "Terlewat"
                    studyWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN -> "Dibuka"
                    else -> "Buka $studyStartText"
                },
                tone = when {
                    todayLog.studyDone -> BadgeTone.SUCCESS
                    studyLocked && studyWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> BadgeTone.DANGER
                    !studyLocked || studyWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN -> BadgeTone.PRIMARY
                    else -> BadgeTone.NEUTRAL
                },
                icon = Icons.Rounded.MenuBook,
                done = todayLog.studyDone,
                lockedExpired = studyLocked && !todayLog.studyDone && studyWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED
            ),
            BaganHabitNode(
                number = 6,
                title = "Bermasyarakat",
                scheduleText = if (communityPhotoRequired) "Bebas + Wajib Foto" else "Bebas (Foto Opsional)",
                statusBadge = when {
                    todayLog.communityDone -> if (todayLog.communityPhotoBase64.isNotBlank()) "Foto Terkirim" else "Tercatat"
                    communityPhotoRequired -> "Wajib Foto"
                    else -> "Opsional"
                },
                tone = if (todayLog.communityDone) BadgeTone.SUCCESS else if (communityPhotoRequired) BadgeTone.WARNING else BadgeTone.PRIMARY,
                icon = Icons.Rounded.Groups,
                done = todayLog.communityDone,
                lockedExpired = false
            ),
            BaganHabitNode(
                number = 7,
                title = "Tidur Cepat",
                scheduleText = if (sleepLocked) sleepRangeLabel else "Bebas ($sleepRangeLabel)",
                statusBadge = when {
                    todayLog.sleepDone -> "${todayLog.sleepTimeWib} WIB"
                    !sleepLocked -> "Fleksibel"
                    sleepWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> "Terlewat"
                    sleepWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN -> "Dibuka"
                    else -> "Buka $sleepStartText"
                },
                tone = when {
                    todayLog.sleepDone -> BadgeTone.SUCCESS
                    sleepWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> BadgeTone.DANGER
                    sleepWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN -> BadgeTone.PRIMARY
                    else -> BadgeTone.NEUTRAL
                },
                icon = Icons.Rounded.Bedtime,
                done = todayLog.sleepDone,
                lockedExpired = sleepLocked && !todayLog.sleepDone && sleepWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED
            )
        )
    }

    val historyMonths = remember(myHistoryLogs) {
        myHistoryLogs.map { it.monthKey }.filter { it.isNotBlank() }.distinct().sortedDescending()
    }
    val filteredHistory = remember(myHistoryLogs, historySelectedMonth) {
        if (historySelectedMonth.isBlank()) myHistoryLogs
        else myHistoryLogs.filter { it.monthKey == historySelectedMonth }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Progress Banner
        item(key = "hero_banner") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_g7kaih),
                        contentDescription = "Ilustrasi Gerakan 7 Anak Indonesia Hebat",
                        modifier = Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("G7KAIH Hari Ini", style = MaterialTheme.typography.titleLarge)
                            StatusBadge("${todayLog.completedCount}/7 Selesai", BadgeTone.PRIMARY)
                        }
                        Text(
                            text = "${TimeAndPrayerUtils.formatReadableDate(today)} • ${student.fullName} (${student.className})",
                            style = MaterialTheme.typography.bodySmall
                        )
                        LinearProgressIndicator(
                            progress = { (todayLog.completedCount.toFloat() / 7f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        !isOnline -> Icons.Rounded.CloudOff
                                        pendingSyncCount > 0 -> Icons.Rounded.CloudSync
                                        else -> Icons.Rounded.CloudDone
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = when {
                                        !isOnline -> "Offline • Catatan tersimpan lokal di HP"
                                        pendingSyncCount > 0 -> "$pendingSyncCount menunggu sinkronisasi"
                                        else -> "Tersinkron ke server sekolah"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (isOnline && pendingSyncCount > 0) {
                                TextButton(
                                    onClick = onSyncNow,
                                    enabled = !isSyncing,
                                    modifier = Modifier.testTag("student_sync_now_button")
                                ) {
                                    Text(if (isSyncing) "Sinkron..." else "Sinkronkan")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Switcher: Bagan Menu vs Riwayat Pencatatan
        item(key = "mode_tabs") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTab == StudentG7Tab.BAGAN,
                    onClick = { selectedTab = StudentG7Tab.BAGAN },
                    label = { Text("Bagan Menu G7KAIH") },
                    leadingIcon = { Icon(Icons.Rounded.Dashboard, null, Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("student_g7_tab_bagan")
                )
                FilterChip(
                    selected = selectedTab == StudentG7Tab.HISTORY,
                    onClick = {
                        selectedTab = StudentG7Tab.HISTORY
                        selectedHabitNumber = null
                    },
                    label = { Text("Riwayat Pencatatan (${myHistoryLogs.size})") },
                    leadingIcon = { Icon(Icons.Rounded.History, null, Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("student_g7_tab_history")
                )
            }
        }

        // Read-only Alarm & Notification Status Card (only Admin, Wali Kelas, and Guru BK can disable)
        item(key = "g7_notif_lock_status") {
            val needsSetup = g7NotifEnabledByStaff && (!hasNotifPermission || !canExactAlarm || !canFullScreenIntent)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        !g7NotifEnabledByStaff -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        needsSetup -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
                        else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("student_g7_notif_status_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (g7NotifEnabledByStaff) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = if (g7NotifEnabledByStaff) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = when {
                                    !g7NotifEnabledByStaff -> "Alarm & Notifikasi G7KAIH Dinonaktifkan"
                                    !hasNotifPermission -> "Izin Notifikasi Perangkat Diperlukan"
                                    !canFullScreenIntent || !canExactAlarm -> "Lengkapi Izin Alarm Di Atas Layar"
                                    else -> "Alarm & Notifikasi Di Atas Layar Aktif"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    !g7NotifEnabledByStaff -> "Saat ini dinonaktifkan oleh Admin, Wali Kelas, atau Guru BK."
                                    !hasNotifPermission -> "Aktifkan izin notifikasi agar alarm pengingat G7KAIH muncul saat aplikasi ditutup."
                                    !canFullScreenIntent || !canExactAlarm -> "Izinkan alarm tepat waktu & tampilan layar penuh agar alarm G7KAIH muncul di atas jendela lain meski aplikasi tidak dibuka."
                                    else -> "Siap berbunyi di atas layar & saat aplikasi ditutup • Terkunci oleh staf sekolah."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!g7NotifEnabledByStaff || !needsSetup) {
                            StatusBadge(
                                text = if (g7NotifEnabledByStaff) "Aktif" else "Nonaktif",
                                tone = if (g7NotifEnabledByStaff) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                            )
                        }
                    }

                    if (needsSetup) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                FilledTonalButton(
                                    onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    modifier = Modifier.testTag("student_grant_notif_permission_button")
                                ) {
                                    Text("Izinkan Notifikasi")
                                }
                            }
                            if (!canFullScreenIntent) {
                                FilledTonalButton(
                                    onClick = { G7KaihReminderScheduler.openFullScreenIntentSettings(context) },
                                    modifier = Modifier.testTag("student_grant_fullscreen_button")
                                ) {
                                    Text("Izinkan Tampil Di Atas Layar")
                                }
                            }
                            if (!canExactAlarm) {
                                OutlinedButton(
                                    onClick = { G7KaihReminderScheduler.openExactAlarmSettings(context) },
                                    modifier = Modifier.testTag("student_grant_exact_alarm_button")
                                ) {
                                    Text("Aktifkan Alarm Tepat Waktu")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedTab == StudentG7Tab.BAGAN) {
            if (selectedHabitNumber == null) {
                if (overdueWarnings.isNotEmpty()) {
                    item(key = "warnings") {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth().testTag("g7_warning_card")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Notifikasi: ${overdueWarnings.size} Kegiatan Melewati Batas Waktu",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    StatusBadge("Terlewat", BadgeTone.DANGER)
                                }
                                overdueWarnings.forEach { warn ->
                                    Text(
                                        text = "• ${warn.habitNumber}. ${warn.title}: ${warn.detail}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "bagan_chart") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth().testTag("g7_bagan_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Bagan 7 Kebiasaan Anak Indonesia Hebat",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Pilih menu pada bagan di bawah untuk masuk ke pencatatan manual harian ($nowWib WIB).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            val pairs = baganNodes.take(6).chunked(2)
                            pairs.forEach { rowNodes ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowNodes.forEach { node ->
                                        G7BaganTile(
                                            node = node,
                                            modifier = Modifier.weight(1f),
                                            onClick = { selectedHabitNumber = node.number }
                                        )
                                    }
                                }
                            }
                            G7BaganTile(
                                node = baganNodes.last(),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { selectedHabitNumber = 7 }
                            )
                        }
                    }
                }
            } else {
                val activeHabit = selectedHabitNumber!!
                item(key = "manual_nav_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = { selectedHabitNumber = null },
                                modifier = Modifier.testTag("g7_back_to_bagan_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Kembali ke Bagan")
                            }
                            StatusBadge("Menu $activeHabit / 7", BadgeTone.PRIMARY)
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            baganNodes.forEach { node ->
                                FilterChip(
                                    selected = activeHabit == node.number,
                                    onClick = { selectedHabitNumber = node.number },
                                    label = { Text("${node.number}. ${node.title}") }
                                )
                            }
                        }
                    }
                }

                item(key = "manual_habit_card_$activeHabit") {
                    when (activeHabit) {
                        1 -> {
                            val canRecordWake = !todayLog.wakeUpDone && (!wakeLocked || wakeWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN)
                            HabitCard(
                                number = "1",
                                title = "Bangun Pagi",
                                subtitle = if (wakeLocked) {
                                    "Terkunci pukul $wakeRangeLabel (dikunci setelah dicatat)"
                                } else {
                                    "Penguncian waktu tidak aktif • Target $wakeRangeLabel"
                                },
                                icon = Icons.Rounded.Alarm,
                                done = todayLog.wakeUpDone,
                                badgeText = when {
                                    todayLog.wakeUpDone -> "${todayLog.wakeUpTimeWib} WIB (Terkunci)"
                                    !wakeLocked -> "Waktu Terbuka"
                                    wakeWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> "Lewat Batas (Besok)"
                                    wakeWindow == TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN -> "Buka $wakeStartText WIB"
                                    else -> "Belum Dicatat"
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = if (todayLog.wakeUpDone) todayLog.wakeUpTimeWib else wakeInput,
                                            onValueChange = { if (canRecordWake) wakeInput = it },
                                            enabled = canRecordWake && !isBusy,
                                            readOnly = !canRecordWake,
                                            label = { Text("Jam Bangun (HH:mm WIB)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("g7_wakeup_time_input")
                                        )
                                        Button(
                                            onClick = {
                                                if (todayLog.wakeUpDone) {
                                                    onMessage("Jam bangun pagi sudah tercatat dan terkunci, tidak dapat diubah ulang.")
                                                    return@Button
                                                }
                                                if (wakeLocked && wakeWindow != TimeAndPrayerUtils.TimeWindowStatus.OPEN) {
                                                    onMessage("Melewati batas waktu bangun pagi ($wakeRangeLabel). Lanjutkan pencatatan besok hari.")
                                                    return@Button
                                                }
                                                val norm = TimeAndPrayerUtils.normalizeTimeHhMm(wakeInput)
                                                if (norm == null || (wakeLocked && !TimeAndPrayerUtils.isWakeUpOnTime(norm, schoolConfig))) {
                                                    onMessage("Jam bangun pagi harus dalam rentang $wakeRangeLabel (format HH:mm).")
                                                    return@Button
                                                }
                                                val onTime = !wakeLocked || TimeAndPrayerUtils.isWakeUpOnTime(norm, schoolConfig)
                                                persist(
                                                    todayLog.copy(wakeUpDone = true, wakeUpTimeWib = norm, wakeUpOnTime = onTime),
                                                    "Bangun pagi tercatat pukul $norm WIB."
                                                )
                                            },
                                            enabled = canRecordWake && !isBusy,
                                            modifier = Modifier.testTag("g7_wakeup_btn")
                                        ) { Text(if (todayLog.wakeUpDone) "Terkunci" else "Catat") }
                                    }
                                    if (todayLog.wakeUpDone) {
                                        Text(
                                            text = "Sudah tercatat pukul ${todayLog.wakeUpTimeWib} WIB dan terkunci. Tidak dapat mencatat ulang atau mengganti jam.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else if (wakeLocked && wakeWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED) {
                                        Text(
                                            text = "Batas waktu $wakeRangeLabel sudah terlewat ($nowWib WIB). Pencatatan ditutup hari ini dan dilanjutkan besok.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    } else if (wakeLocked && wakeWindow == TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN) {
                                        Text(
                                            text = "Pencatatan Bangun Pagi dibuka pukul $wakeRangeLabel.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        2 -> {
                            val subuhSched = schoolConfig?.subuhTime ?: "04:05"
                            val dzuhurSched = schoolConfig?.dzuhurTime ?: "11:32"
                            val asharSched = schoolConfig?.asharTime ?: "14:54"
                            val maghribSched = schoolConfig?.maghribTime ?: "17:38"
                            val isyaSched = schoolConfig?.isyaTime ?: "18:50"

                            HabitCard(
                                number = "2",
                                title = "Beribadah (${student.religion})",
                                subtitle = if (student.religion.equals("Islam", true)) {
                                    "Wajib Shalat 5 Waktu sesuai jadwal ${schoolConfig?.regionName ?: "daerah"}"
                                } else {
                                    "Catat waktu ibadah harian sesuai keyakinan"
                                },
                                icon = Icons.Rounded.Mosque,
                                done = todayLog.worshipDone,
                                badgeText = if (todayLog.worshipDone) "Tercatat" else "Belum Lengkap"
                            ) {
                                if (student.religion.equals("Islam", true)) {
                                    val liveNowWib = TimeAndPrayerUtils.currentTimeWib()
                                    val dzuhurEnabledByAdmin = schoolConfig?.dzuhurAttendanceEnabled ?: true
                                    val isSchoolDay = TimeAndPrayerUtils.isSchoolDzuhurDayWib(today)
                                    val dzuhurAutoActive = TimeAndPrayerUtils.isDzuhurAutoAttendanceActive(today, schoolConfig)
                                    val dzuhurSourceLabel = when {
                                        todayLog.worshipDzuhurSource == "PRESENSI_SEKOLAH" -> "Presensi Sekolah"
                                        todayLog.worshipDzuhurSource == "MANUAL" -> "Manual"
                                        else -> ""
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            color = if (dzuhurAutoActive) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth().testTag("student_dzuhur_mode_banner")
                                        ) {
                                            Text(
                                                text = when {
                                                    dzuhurAutoActive ->
                                                        "Presensi Shalat Dzuhur Aktif (Senin–Jumat): Shalat Dzuhur otomatis tercatat dari presensi sekolah. Sabtu & Minggu dicatat manual."
                                                    !isSchoolDay && dzuhurEnabledByAdmin ->
                                                        "Akhir Pekan (Sabtu–Minggu): Pencatatan Shalat Dzuhur dilakukan secara manual oleh siswa."
                                                    else ->
                                                        "Presensi Shalat Dzuhur sekolah dinonaktifkan Admin — catat Shalat Dzuhur secara manual."
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                            )
                                        }

                                        PrayerRow("Subuh ($subuhSched)", todayLog.worshipSubuhTime, todayLog.worshipSubuhOnTime) {
                                            val t = TimeAndPrayerUtils.currentTimeWib()
                                            val onTime = TimeAndPrayerUtils.isPrayerOnTime(t, subuhSched)
                                            val updated = todayLog.copy(worshipSubuhTime = t, worshipSubuhOnTime = onTime)
                                            val allFive = updated.worshipSubuhTime.isNotBlank() && updated.worshipDzuhurTime.isNotBlank() &&
                                                updated.worshipAsharTime.isNotBlank() && updated.worshipMaghribTime.isNotBlank() &&
                                                updated.worshipIsyaTime.isNotBlank()
                                            persist(updated.copy(worshipDone = allFive), "Shalat Subuh dicatat $t WIB")
                                        }
                                        PrayerRow(
                                            label = "Dzuhur ($dzuhurSched)",
                                            loggedTime = todayLog.worshipDzuhurTime,
                                            onTime = todayLog.worshipDzuhurOnTime,
                                            lockedBySchoolAttendance = dzuhurAutoActive,
                                            sourceLabel = dzuhurSourceLabel,
                                            buttonTestTag = "g7_prayer_dzuhur_button"
                                        ) {
                                            val t = TimeAndPrayerUtils.currentTimeWib()
                                            val onTime = TimeAndPrayerUtils.isPrayerOnTime(t, dzuhurSched)
                                            val updated = todayLog.copy(
                                                worshipDzuhurTime = t,
                                                worshipDzuhurOnTime = onTime,
                                                worshipDzuhurSource = "MANUAL"
                                            )
                                            val allFive = updated.worshipSubuhTime.isNotBlank() && updated.worshipDzuhurTime.isNotBlank() &&
                                                updated.worshipAsharTime.isNotBlank() && updated.worshipMaghribTime.isNotBlank() &&
                                                updated.worshipIsyaTime.isNotBlank()
                                            persist(updated.copy(worshipDone = allFive), "Shalat Dzuhur dicatat manual $t WIB")
                                        }
                                        PrayerRow("Ashar ($asharSched)", todayLog.worshipAsharTime, todayLog.worshipAsharOnTime) {
                                            val t = TimeAndPrayerUtils.currentTimeWib()
                                            val onTime = TimeAndPrayerUtils.isPrayerOnTime(t, asharSched)
                                            val updated = todayLog.copy(worshipAsharTime = t, worshipAsharOnTime = onTime)
                                            val allFive = updated.worshipSubuhTime.isNotBlank() && updated.worshipDzuhurTime.isNotBlank() &&
                                                updated.worshipAsharTime.isNotBlank() && updated.worshipMaghribTime.isNotBlank() &&
                                                updated.worshipIsyaTime.isNotBlank()
                                            persist(updated.copy(worshipDone = allFive), "Shalat Ashar dicatat $t WIB")
                                        }
                                        PrayerRow("Maghrib ($maghribSched)", todayLog.worshipMaghribTime, todayLog.worshipMaghribOnTime) {
                                            val t = TimeAndPrayerUtils.currentTimeWib()
                                            val onTime = TimeAndPrayerUtils.isPrayerOnTime(t, maghribSched)
                                            val updated = todayLog.copy(worshipMaghribTime = t, worshipMaghribOnTime = onTime)
                                            val allFive = updated.worshipSubuhTime.isNotBlank() && updated.worshipDzuhurTime.isNotBlank() &&
                                                updated.worshipAsharTime.isNotBlank() && updated.worshipMaghribTime.isNotBlank() &&
                                                updated.worshipIsyaTime.isNotBlank()
                                            persist(updated.copy(worshipDone = allFive), "Shalat Maghrib dicatat $t WIB")
                                        }
                                        PrayerRow("Isya ($isyaSched)", todayLog.worshipIsyaTime, todayLog.worshipIsyaOnTime) {
                                            val t = TimeAndPrayerUtils.currentTimeWib()
                                            val onTime = TimeAndPrayerUtils.isPrayerOnTime(t, isyaSched)
                                            val updated = todayLog.copy(worshipIsyaTime = t, worshipIsyaOnTime = onTime)
                                            val allFive = updated.worshipSubuhTime.isNotBlank() && updated.worshipDzuhurTime.isNotBlank() &&
                                                updated.worshipAsharTime.isNotBlank() && updated.worshipMaghribTime.isNotBlank() &&
                                                updated.worshipIsyaTime.isNotBlank()
                                            persist(updated.copy(worshipDone = allFive), "Shalat Isya dicatat $t WIB")
                                        }
                                        Text(
                                            "Waktu perangkat saat ini: $liveNowWib WIB (Tepat waktu jika sesuai jadwal daerah).",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = worshipGeneralNote,
                                            onValueChange = { worshipGeneralNote = it },
                                            label = { Text("Catatan Ibadah Harian") },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Button(
                                            onClick = {
                                                val now = TimeAndPrayerUtils.currentTimeWib()
                                                persist(
                                                    todayLog.copy(worshipDone = true, worshipGeneralTime = now, worshipGeneralNote = worshipGeneralNote),
                                                    "Ibadah dicatat pukul $now WIB"
                                                )
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text("Catat Beribadah Sekarang") }
                                    }
                                }
                            }
                        }

                        3 -> {
                            val canToggleExercise = exerciseFree || todayLog.exerciseDone || exerciseWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN
                            HabitCard(
                                number = "3",
                                title = "Berolahraga",
                                subtitle = if (exerciseFree) "Waktu olahraga bebas sepanjang hari" else "Jadwal ditentukan Admin: $exerciseRangeLabel",
                                icon = Icons.Rounded.DirectionsRun,
                                done = todayLog.exerciseDone,
                                badgeText = when {
                                    todayLog.exerciseDone -> "Sudah (${todayLog.exerciseTimeWib} WIB)"
                                    !exerciseFree && exerciseWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> "Lewat Batas"
                                    !exerciseFree && exerciseWindow == TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN -> "Buka $exerciseStartText"
                                    else -> "Belum Olahraga"
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = exerciseType,
                                        onValueChange = { exerciseType = it },
                                        label = { Text("Jenis Olahraga") },
                                        singleLine = true,
                                        enabled = canToggleExercise && !isBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            if (!exerciseFree && !todayLog.exerciseDone && exerciseWindow != TimeAndPrayerUtils.TimeWindowStatus.OPEN) {
                                                onMessage("Pencatatan olahraga dibuka sesuai jadwal $exerciseRangeLabel.")
                                                return@Button
                                            }
                                            val now = TimeAndPrayerUtils.currentTimeWib()
                                            persist(
                                                todayLog.copy(
                                                    exerciseDone = !todayLog.exerciseDone,
                                                    exerciseType = exerciseType.ifBlank { "Olahraga" },
                                                    exerciseTimeWib = now
                                                ),
                                                if (!todayLog.exerciseDone) "Aktivitas olahraga dicatat!" else "Status olahraga diperbarui"
                                            )
                                        },
                                        enabled = canToggleExercise && !isBusy,
                                        modifier = Modifier.fillMaxWidth().testTag("g7_exercise_btn")
                                    ) {
                                        Text(if (todayLog.exerciseDone) "Sudah Berolahraga (Ketuk untuk Ubah)" else "Tandai Sudah Berolahraga")
                                    }
                                    if (!exerciseFree && !todayLog.exerciseDone && exerciseWindow != TimeAndPrayerUtils.TimeWindowStatus.OPEN) {
                                        Text(
                                            text = "Pencatatan berolahraga hanya aktif pada pukul $exerciseRangeLabel ($nowWib WIB).",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (exerciseWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        4 -> {
                            val menuDropdownOptions = remember(configuredHealthyMenus) {
                                listOf(DropdownOption("", "Belum dipilih (Pilih Menu / Lainnya)")) +
                                    configuredHealthyMenus.map { menu ->
                                        DropdownOption(menu, menu)
                                    } +
                                    DropdownOption(
                                        TimeAndPrayerUtils.HEALTHY_MENU_OTHER_OPTION,
                                        "Lainnya (Ketik Menu Sendiri)"
                                    )
                            }
                            val selectedMenuDropdownLabel = when (selectedMealOption) {
                                "" -> "Belum dipilih (Pilih Menu / Lainnya)"
                                TimeAndPrayerUtils.HEALTHY_MENU_OTHER_OPTION -> "Lainnya (Ketik Menu Sendiri)"
                                else -> selectedMealOption
                            }
                            val menuNoteToAttachWithMeal = if (healthyMenuFeatureEnabled) {
                                resolvedMealMenuNote.ifBlank { todayLog.mealMenuNote }
                            } else {
                                todayLog.mealMenuNote
                            }

                            HabitCard(
                                number = "4",
                                title = "Makan Sehat dan Bergizi",
                                subtitle = if (mealLocked) {
                                    "Sarapan $breakfastRangeLabel • Siang $lunchRangeLabel • Malam $dinnerRangeLabel"
                                } else {
                                    "Kunci waktu nonaktif • Catat 3x makan sehat kapan saja"
                                },
                                icon = Icons.Rounded.Restaurant,
                                done = mealCount == 3,
                                badgeText = "$mealCount/3 Kali Makan"
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MealCheckRow(
                                        slot = TimeAndPrayerUtils.MealSlot.BREAKFAST,
                                        windowLabel = breakfastRangeLabel,
                                        timeLocked = mealLocked,
                                        checked = todayLog.mealBreakfastDone,
                                        windowStatus = breakfastWindow,
                                        isBusy = isBusy,
                                        testTag = "g7_meal_breakfast_checkbox"
                                    ) {
                                        persist(
                                            todayLog.copy(mealBreakfastDone = true, mealMenuNote = menuNoteToAttachWithMeal),
                                            "Sarapan pagi tercatat dan dikunci."
                                        )
                                    }
                                    MealCheckRow(
                                        slot = TimeAndPrayerUtils.MealSlot.LUNCH,
                                        windowLabel = lunchRangeLabel,
                                        timeLocked = mealLocked,
                                        checked = todayLog.mealLunchDone,
                                        windowStatus = lunchWindow,
                                        isBusy = isBusy,
                                        testTag = "g7_meal_lunch_checkbox"
                                    ) {
                                        persist(
                                            todayLog.copy(mealLunchDone = true, mealMenuNote = menuNoteToAttachWithMeal),
                                            "Makan siang tercatat dan dikunci."
                                        )
                                    }
                                    MealCheckRow(
                                        slot = TimeAndPrayerUtils.MealSlot.DINNER,
                                        windowLabel = dinnerRangeLabel,
                                        timeLocked = mealLocked,
                                        checked = todayLog.mealDinnerDone,
                                        windowStatus = dinnerWindow,
                                        isBusy = isBusy,
                                        testTag = "g7_meal_dinner_checkbox"
                                    ) {
                                        persist(
                                            todayLog.copy(mealDinnerDone = true, mealMenuNote = menuNoteToAttachWithMeal),
                                            "Makan malam tercatat dan dikunci."
                                        )
                                    }

                                    if (healthyMenuFeatureEnabled) {
                                        HorizontalDivider()

                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "Pilihan Menu Makan Sehat & Bergizi",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    StatusBadge(
                                                        text = if (todayLog.mealMenuNote.isNotBlank()) "Tersimpan" else "Pilih Menu",
                                                        tone = if (todayLog.mealMenuNote.isNotBlank()) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                                                    )
                                                }

                                                FilterDropdownField(
                                                    label = "Menu Makanan Bergizi",
                                                    selectedLabel = selectedMenuDropdownLabel,
                                                    options = menuDropdownOptions,
                                                    selectedValue = selectedMealOption,
                                                    onOptionSelected = { picked ->
                                                        selectedMealOption = picked
                                                        if (picked != TimeAndPrayerUtils.HEALTHY_MENU_OTHER_OPTION) {
                                                            customMealMenuText = ""
                                                        }
                                                    },
                                                    leadingIcon = Icons.Rounded.Restaurant,
                                                    fieldTestTag = "g7_meal_menu_dropdown",
                                                    modifier = Modifier.fillMaxWidth()
                                                )

                                                AnimatedVisibility(
                                                    visible = selectedMealOption == TimeAndPrayerUtils.HEALTHY_MENU_OTHER_OPTION
                                                ) {
                                                    OutlinedTextField(
                                                        value = customMealMenuText,
                                                        onValueChange = { if (it.length <= 150) customMealMenuText = it },
                                                        label = { Text("Tulis Menu Makanan Sehat Anda") },
                                                        placeholder = { Text("Contoh: Nasi merah, pepes ikan, tumis kangkung & jeruk") },
                                                        supportingText = {
                                                            Text("${customMealMenuText.length}/150 karakter • Jika menu tidak ada di daftar, ketik di sini")
                                                        },
                                                        maxLines = 2,
                                                        enabled = !isBusy,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("g7_meal_custom_input")
                                                    )
                                                }

                                                if (todayLog.mealMenuNote.isNotBlank()) {
                                                    Text(
                                                        text = "Menu tercatat hari ini: ${todayLog.mealMenuNote}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }

                                                FilledTonalButton(
                                                    onClick = {
                                                        when {
                                                            selectedMealOption == TimeAndPrayerUtils.HEALTHY_MENU_OTHER_OPTION &&
                                                                customMealMenuText.trim().isEmpty() -> {
                                                                onMessage("Ketik nama menu makan sehat Anda terlebih dahulu pada kolom Lainnya.")
                                                            }
                                                            resolvedMealMenuNote.isBlank() -> {
                                                                onMessage("Pilih menu dari daftar atau pilih Lainnya untuk mengetik menu sendiri.")
                                                            }
                                                            else -> {
                                                                persist(
                                                                    todayLog.copy(mealMenuNote = resolvedMealMenuNote),
                                                                    "Menu makan sehat disimpan: $resolvedMealMenuNote"
                                                                )
                                                            }
                                                        }
                                                    },
                                                    enabled = !isBusy,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("g7_meal_save_menu_btn")
                                                ) {
                                                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Simpan Pilihan Menu")
                                                }
                                            }
                                        }
                                    } else {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("g7_meal_menu_disabled_banner")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Pilihan menu makan sehat dinonaktifkan oleh Admin. Silakan langsung centang jadwal makan di atas.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (todayLog.mealMenuNote.isNotBlank()) {
                                                    Text(
                                                        text = "Menu tercatat hari ini: ${todayLog.mealMenuNote}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        5 -> {
                            val canRecordStudy = !studyLocked || studyWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN
                            val hasLibrarySync = todayLog.libraryVisitDone || todayLog.libraryBorrowedBookTitle.isNotBlank()
                            HabitCard(
                                number = "5",
                                title = "Gemar Belajar",
                                subtitle = if (studyLocked) {
                                    "Terkunci sesuai jadwal Admin: $studyRangeLabel"
                                } else {
                                    "Waktu belajar bebas (terhubung otomatis dengan Perpustakaan)"
                                },
                                icon = Icons.Rounded.MenuBook,
                                done = todayLog.studyDone,
                                badgeText = when {
                                    todayLog.studyDone && hasLibrarySync && todayLog.studyTimeWib.isNotBlank() ->
                                        "${todayLog.studyTimeWib} WIB • Perpus"
                                    todayLog.studyDone -> "${todayLog.studyTimeWib} WIB"
                                    studyLocked && studyWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> "Lewat Batas"
                                    studyLocked && studyWindow == TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN -> "Buka $studyStartText"
                                    else -> "Belum Dicatat"
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (hasLibrarySync) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("g7_study_library_sync_card")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Tercatat Otomatis dari Perpustakaan",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (todayLog.libraryBorrowedBookTitle.isNotBlank()) {
                                                    Text(
                                                        text = "• Pinjam Buku: \"${todayLog.libraryBorrowedBookTitle}\" (${todayLog.libraryBorrowedTimeWib.ifBlank { todayLog.studyTimeWib }} WIB)",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                                if (todayLog.libraryVisitDone) {
                                                    Text(
                                                        text = "• Kunjungan Perpustakaan: ${todayLog.libraryVisitTimeWib.ifBlank { todayLog.studyTimeWib }} WIB${if (todayLog.libraryVisitRecordedBy.isNotBlank()) " (Petugas: ${todayLog.libraryVisitRecordedBy})" else ""}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = studySubject,
                                        onValueChange = { studySubject = it },
                                        label = { Text("Mata Pelajaran / Buku yang Dipelajari") },
                                        singleLine = true,
                                        enabled = canRecordStudy && !isBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = studyTimeInput,
                                            onValueChange = { studyTimeInput = it },
                                            label = { Text("Jam Belajar (HH:mm WIB)") },
                                            singleLine = true,
                                            enabled = canRecordStudy && !isBusy,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                if (studyLocked && studyWindow != TimeAndPrayerUtils.TimeWindowStatus.OPEN) {
                                                    onMessage("Pencatatan Gemar Belajar hanya dibuka pukul $studyRangeLabel.")
                                                    return@Button
                                                }
                                                val norm = TimeAndPrayerUtils.normalizeTimeHhMm(studyTimeInput)
                                                if (norm == null || (studyLocked && !TimeAndPrayerUtils.isStudyOnSchedule(norm, schoolConfig))) {
                                                    onMessage(
                                                        if (studyLocked) "Jam belajar harus dalam rentang $studyRangeLabel."
                                                        else "Format jam harus HH:mm (mis. 15:30 atau 20:45)."
                                                    )
                                                    return@Button
                                                }
                                                persist(
                                                    todayLog.copy(
                                                        studyDone = true,
                                                        studyTimeWib = norm,
                                                        studySubject = studySubject.ifBlank { "Belajar Mandiri" },
                                                        studyOnTime = !studyLocked || TimeAndPrayerUtils.isStudyOnSchedule(norm, schoolConfig)
                                                    ),
                                                    "Aktivitas Gemar Belajar dicatat pukul $norm WIB"
                                                )
                                            },
                                            enabled = canRecordStudy && !isBusy,
                                            modifier = Modifier.testTag("g7_study_btn")
                                        ) { Text("Catat") }
                                    }
                                    if (studyLocked && studyWindow != TimeAndPrayerUtils.TimeWindowStatus.OPEN) {
                                        Text(
                                            text = "Pencatatan Gemar Belajar dikunci pukul $studyRangeLabel ($nowWib WIB).",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (studyWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        6 -> {
                            HabitCard(
                                number = "6",
                                title = if (communityPhotoRequired) "Bermasyarakat (Wajib Foto)" else "Bermasyarakat",
                                subtitle = if (communityPhotoRequired) {
                                    "Wajib foto kegiatan • Maksimal 100 KB (dikompresi otomatis)"
                                } else {
                                    "Foto kegiatan opsional • Maksimal 100 KB (dikompresi otomatis)"
                                },
                                icon = Icons.Rounded.Groups,
                                done = todayLog.communityDone,
                                badgeText = when {
                                    todayLog.communityDone -> if (todayLog.communityPhotoBase64.isNotBlank()) "Foto Terkirim" else "Tercatat"
                                    communityPhotoRequired -> "Wajib Foto"
                                    else -> "Foto Opsional"
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = communityActivity,
                                        onValueChange = { communityActivity = it },
                                        label = { Text("Deskripsi Kegiatan Bermasyarakat") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = { cameraCaptureLauncher.launch(null) },
                                            modifier = Modifier.weight(1f).testTag("g7_community_camera_btn")
                                        ) {
                                            Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Ambil Foto")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            },
                                            modifier = Modifier.weight(1f).testTag("g7_community_gallery_btn")
                                        ) {
                                            Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Galeri")
                                        }
                                    }
                                    Text(
                                        text = "Ukuran foto kamera/galeri otomatis disesuaikan menjadi maksimal 100 KB.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (communityPhoto.isNotBlank()) {
                                        val approxKb = ((communityPhoto.length * 3) / 4 / 1024).coerceAtLeast(1)
                                        Text(
                                            text = "Ukuran foto siap kirim: ~$approxKb KB (batas 100 KB)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Base64PhotoCard(communityPhoto, "Preview Foto Bermasyarakat", height = 160.dp)
                                    }
                                    Button(
                                        onClick = {
                                            if (communityPhotoRequired && communityPhoto.isBlank()) {
                                                onMessage("Kegiatan bermasyarakat wajib menyertakan foto kegiatan.")
                                                return@Button
                                            }
                                            if (communityPhoto.length > 102400) {
                                                onMessage("Ukuran foto melebihi batas maksimal 100 KB. Silakan ambil ulang foto.")
                                                return@Button
                                            }
                                            val now = TimeAndPrayerUtils.currentTimeWib()
                                            persist(
                                                todayLog.copy(
                                                    communityDone = true,
                                                    communityActivity = communityActivity.ifBlank { "Kegiatan Sosial / Gotong Royong" },
                                                    communityPhotoBase64 = communityPhoto,
                                                    communityTimeWib = now
                                                ),
                                                if (communityPhoto.isNotBlank()) {
                                                    "Foto kegiatan bermasyarakat berhasil disimpan!"
                                                } else {
                                                    "Kegiatan bermasyarakat berhasil disimpan!"
                                                }
                                            )
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.fillMaxWidth().testTag("g7_community_save_btn")
                                    ) {
                                        Text(if (communityPhotoRequired) "Simpan Kegiatan & Foto" else "Simpan Kegiatan")
                                    }
                                }
                            }
                        }

                        else -> {
                            val canRecordSleep = !todayLog.sleepDone && (!sleepLocked || sleepWindow == TimeAndPrayerUtils.TimeWindowStatus.OPEN)
                            HabitCard(
                                number = "7",
                                title = "Tidur Cepat",
                                subtitle = if (sleepLocked) {
                                    "Terkunci pada pukul $sleepRangeLabel"
                                } else {
                                    "Penguncian waktu tidak aktif • Target $sleepRangeLabel"
                                },
                                icon = Icons.Rounded.Bedtime,
                                done = todayLog.sleepDone,
                                badgeText = when {
                                    todayLog.sleepDone -> "${todayLog.sleepTimeWib} WIB (Terkunci)"
                                    !sleepLocked -> "Waktu Terbuka"
                                    sleepWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> "Lewat Batas (Besok)"
                                    sleepWindow == TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN -> "Buka $sleepStartText WIB"
                                    else -> "Belum Dicatat"
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = if (todayLog.sleepDone) todayLog.sleepTimeWib else sleepTimeInput,
                                            onValueChange = { if (canRecordSleep) sleepTimeInput = it },
                                            enabled = canRecordSleep && !isBusy,
                                            readOnly = !canRecordSleep,
                                            label = { Text("Jam Tidur (HH:mm WIB)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("g7_sleep_time_input")
                                        )
                                        Button(
                                            onClick = {
                                                if (todayLog.sleepDone) {
                                                    onMessage("Jam tidur cepat sudah tercatat dan terkunci.")
                                                    return@Button
                                                }
                                                if (sleepLocked && sleepWindow != TimeAndPrayerUtils.TimeWindowStatus.OPEN) {
                                                    onMessage("Pencatatan Tidur Cepat hanya dibuka pukul $sleepRangeLabel.")
                                                    return@Button
                                                }
                                                val norm = TimeAndPrayerUtils.normalizeTimeHhMm(sleepTimeInput)
                                                if (norm == null || (sleepLocked && !TimeAndPrayerUtils.isSleepOnTime(norm, schoolConfig))) {
                                                    onMessage("Jam Tidur Cepat harus antara $sleepRangeLabel (format HH:mm).")
                                                    return@Button
                                                }
                                                val onTime = !sleepLocked || TimeAndPrayerUtils.isSleepOnTime(norm, schoolConfig)
                                                persist(
                                                    todayLog.copy(sleepDone = true, sleepTimeWib = norm, sleepOnTime = onTime),
                                                    "Tidur cepat tercatat pukul $norm WIB dan dikunci."
                                                )
                                            },
                                            enabled = canRecordSleep && !isBusy,
                                            modifier = Modifier.testTag("g7_sleep_btn")
                                        ) { Text(if (todayLog.sleepDone) "Terkunci" else "Tidur") }
                                    }
                                    if (todayLog.sleepDone) {
                                        Text(
                                            text = "Tidur cepat tercatat pukul ${todayLog.sleepTimeWib} WIB dan terkunci hari ini.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else if (sleepLocked && sleepWindow == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED) {
                                        Text(
                                            text = "Melewati batas $sleepRangeLabel ($nowWib WIB). Pencatatan ditutup hari ini dan dilanjutkan besok.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    } else if (sleepLocked && sleepWindow == TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN) {
                                        Text(
                                            text = "Pencatatan Tidur Cepat dibuka pukul $sleepRangeLabel.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "manual_prev_next") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (activeHabit > 1) selectedHabitNumber = activeHabit - 1
                                else selectedHabitNumber = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (activeHabit > 1) "Menu ${activeHabit - 1}" else "Bagan")
                        }
                        Button(
                            onClick = {
                                if (activeHabit < 7) selectedHabitNumber = activeHabit + 1
                                else selectedHabitNumber = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (activeHabit < 7) "Menu ${activeHabit + 1}" else "Selesai ke Bagan")
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
                        }
                    }
                }
            }
        } else {
            // Riwayat Pencatatan G7KAIH Akun Siswa
            item(key = "history_summary_and_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val completeDays = myHistoryLogs.count { it.completedCount == 7L }
                    val avgScore = if (myHistoryLogs.isEmpty()) 0.0 else myHistoryLogs.sumOf { it.completedCount }.toDouble() / myHistoryLogs.size.toDouble()
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().testTag("student_g7_history_summary")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Riwayat Pencatatan G7KAIH Saya",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${myHistoryLogs.size} hari tercatat • $completeDays hari penuh 7/7 • Rata-rata ${"%.1f".format(avgScore)}/7 kebiasaan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (historyMonths.isNotEmpty()) {
                        val selectedHistoryMonthLabel = if (historySelectedMonth.isBlank()) {
                            "Semua Bulan (${myHistoryLogs.size})"
                        } else {
                            TimeAndPrayerUtils.formatReadableMonth(historySelectedMonth)
                        }
                        CollapsibleFilterSection(
                            title = "Filter Bulan Riwayat",
                            activeSummary = selectedHistoryMonthLabel,
                            activeCount = if (historySelectedMonth.isBlank()) 0 else 1,
                            onReset = { historySelectedMonth = "" },
                            testTag = "student_g7_history_filter_toggle"
                        ) {
                            val monthOptions = remember(historyMonths, myHistoryLogs.size) {
                                listOf(DropdownOption("", "Semua Bulan (${myHistoryLogs.size})")) +
                                    historyMonths.map { m ->
                                        DropdownOption(m, TimeAndPrayerUtils.formatReadableMonth(m))
                                    }
                            }
                            FilterDropdownField(
                                label = "Filter Bulan Riwayat",
                                selectedLabel = selectedHistoryMonthLabel,
                                options = monthOptions,
                                selectedValue = historySelectedMonth,
                                onOptionSelected = { historySelectedMonth = it },
                                leadingIcon = Icons.Rounded.CalendarMonth,
                                fieldTestTag = "student_g7_history_month_dropdown",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (filteredHistory.isEmpty()) {
                item(key = "history_empty") {
                    EmptyStateCard(
                        title = "Belum Ada Riwayat Pencatatan G7KAIH",
                        description = "Mulai catat 7 kebiasaan melalui Bagan Menu G7KAIH agar riwayat harian Anda tersimpan di sini.",
                        icon = Icons.Rounded.History
                    )
                }
            } else {
                items(filteredHistory, key = { it.id }) { log ->
                    StudentG7HistoryCard(log)
                }
            }
        }
    }
}

@Composable
private fun G7BaganTile(
    node: BaganHabitNode,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val containerColor = when {
        node.done -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        node.lockedExpired -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = when {
        node.done -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        node.lockedExpired -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("g7_bagan_tile_${node.number}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (node.done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                node.done -> Icons.Rounded.CheckCircle
                                node.lockedExpired -> Icons.Rounded.Lock
                                else -> node.icon
                            },
                            contentDescription = node.title,
                            tint = when {
                                node.done -> MaterialTheme.colorScheme.onPrimary
                                node.lockedExpired -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                StatusBadge(node.statusBadge, node.tone)
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${node.number}. ${node.title}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = node.scheduleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (node.done || node.lockedExpired) "Lihat Detail" else "Catat Manual",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun StudentG7HistoryCard(log: G7KaihLog) {
    var expanded by remember { mutableStateOf(false) }
    val progress = (log.completedCount.toFloat() / 7f).coerceIn(0f, 1f)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag("student_g7_history_card_${log.dateKey}")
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
                    Text(
                        text = TimeAndPrayerUtils.formatReadableDate(log.dateKey),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tanggal ${log.dateKey} • Agama ${log.religion}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(
                    text = "${log.completedCount}/7 Kebiasaan",
                    tone = if (log.completedCount >= 6) BadgeTone.SUCCESS else if (log.completedCount >= 3) BadgeTone.PRIMARY else BadgeTone.WARNING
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

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    StudentHistoryLine(
                        "1. Bangun Pagi",
                        if (log.wakeUpDone) "${log.wakeUpTimeWib} WIB (${if (log.wakeUpOnTime) "Tepat Waktu" else "Terlambat"})" else "Belum dicatat"
                    )
                    StudentHistoryLine(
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
                            if (prayers.isEmpty()) "Belum dicatat" else prayers.joinToString(", ")
                        } else {
                            if (log.worshipDone) "${log.worshipGeneralTime} WIB • ${log.worshipGeneralNote}" else "Belum dicatat"
                        }
                    )
                    StudentHistoryLine(
                        "3. Berolahraga",
                        if (log.exerciseDone) "${log.exerciseType.ifBlank { "Olahraga" }} (${log.exerciseTimeWib} WIB)" else "Belum dicatat"
                    )
                    val meals = listOfNotNull(
                        if (log.mealBreakfastDone) "Sarapan" else null,
                        if (log.mealLunchDone) "Siang" else null,
                        if (log.mealDinnerDone) "Malam" else null
                    )
                    StudentHistoryLine(
                        "4. Makan Sehat (${meals.size}/3)",
                        if (meals.isEmpty()) "Belum dicatat" else "${meals.joinToString(", ")}${if (log.mealMenuNote.isNotBlank()) " • ${log.mealMenuNote}" else ""}"
                    )
                    val studyExtras = listOfNotNull(
                        if (log.libraryBorrowedBookTitle.isNotBlank()) {
                            "Pinjam Buku: ${log.libraryBorrowedBookTitle}${if (log.libraryBorrowedTimeWib.isNotBlank()) " (${log.libraryBorrowedTimeWib} WIB)" else ""}"
                        } else null,
                        if (log.libraryVisitDone) {
                            "Kunjungan Perpus${if (log.libraryVisitTimeWib.isNotBlank()) " (${log.libraryVisitTimeWib} WIB)" else ""}"
                        } else null
                    )
                    StudentHistoryLine(
                        "5. Gemar Belajar",
                        if (log.studyDone) {
                            buildString {
                                append("${log.studyTimeWib.ifBlank { "-" }} WIB • ${log.studySubject.ifBlank { "Belajar Mandiri" }}")
                                if (studyExtras.isNotEmpty()) append(" • ${studyExtras.joinToString(" • ")}")
                            }
                        } else "Belum dicatat"
                    )
                    StudentHistoryLine(
                        "6. Bermasyarakat",
                        if (log.communityDone) "${log.communityTimeWib} WIB • ${log.communityActivity}" else "Belum dicatat"
                    )
                    if (log.communityPhotoBase64.isNotBlank()) {
                        Base64PhotoCard(
                            base64 = log.communityPhotoBase64,
                            contentDescription = "Foto Bermasyarakat ${log.dateKey}",
                            height = 160.dp
                        )
                    }
                    StudentHistoryLine(
                        "7. Tidur Cepat",
                        if (log.sleepDone) "${log.sleepTimeWib} WIB (${if (log.sleepOnTime) "Tepat Waktu" else "Di luar jadwal"})" else "Belum dicatat"
                    )
                }
            }
        }
    }
}

@Composable
private fun StudentHistoryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun HabitCard(
    number: String,
    title: String,
    subtitle: String,
    icon: ImageVector,
    done: Boolean,
    badgeText: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = if (done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (done) Icons.Rounded.CheckCircle else icon,
                                contentDescription = null,
                                tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("$number. $title", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(6.dp))
                StatusBadge(badgeText, if (done) BadgeTone.SUCCESS else BadgeTone.NEUTRAL)
            }
            content()
        }
    }
}

@Composable
private fun PrayerRow(
    label: String,
    loggedTime: String,
    onTime: Boolean,
    lockedBySchoolAttendance: Boolean = false,
    sourceLabel: String = "",
    buttonTestTag: String? = null,
    onTap: () -> Unit
) {
    val canTap = loggedTime.isBlank() && !lockedBySchoolAttendance
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (loggedTime.isNotBlank()) {
                val srcSuffix = if (sourceLabel.isNotBlank()) " • $sourceLabel" else ""
                Text(
                    text = "Dicatat $loggedTime WIB • ${if (onTime) "Tepat Waktu" else "Terlambat"}$srcSuffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (onTime) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                )
            } else if (lockedBySchoolAttendance) {
                Text(
                    text = "Menunggu presensi Shalat Dzuhur di sekolah (Senin–Jumat)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        FilledTonalButton(
            onClick = onTap,
            enabled = canTap,
            modifier = if (buttonTestTag != null) Modifier.testTag(buttonTestTag) else Modifier
        ) {
            Text(
                when {
                    loggedTime.isNotBlank() -> "Tercatat"
                    lockedBySchoolAttendance -> "Presensi Sekolah"
                    else -> "Catat Shalat"
                }
            )
        }
    }
}

@Composable
private fun MealCheckRow(
    slot: TimeAndPrayerUtils.MealSlot,
    windowLabel: String,
    timeLocked: Boolean,
    checked: Boolean,
    windowStatus: TimeAndPrayerUtils.TimeWindowStatus,
    isBusy: Boolean,
    testTag: String,
    onConfirmCheck: () -> Unit
) {
    val canCheck = !checked && (!timeLocked || windowStatus == TimeAndPrayerUtils.TimeWindowStatus.OPEN) && !isBusy
    val statusText = when {
        checked -> "Sudah tercatat & terkunci ($windowLabel)"
        !timeLocked -> "Kunci waktu tidak aktif • Terbuka ($windowLabel)"
        windowStatus == TimeAndPrayerUtils.TimeWindowStatus.OPEN -> "Dibuka sekarang ($windowLabel)"
        windowStatus == TimeAndPrayerUtils.TimeWindowStatus.NOT_YET_OPEN -> "Belum dibuka • Jadwal $windowLabel"
        else -> "Melewati batas $windowLabel • Lanjut besok hari"
    }
    val statusColor = when {
        checked -> MaterialTheme.colorScheme.primary
        timeLocked && windowStatus == TimeAndPrayerUtils.TimeWindowStatus.EXPIRED -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            enabled = canCheck,
            onCheckedChange = { if (it && canCheck) onConfirmCheck() },
            modifier = Modifier.testTag(testTag)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(slot.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor
            )
        }
    }
}

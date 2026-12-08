package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.GoogleAuthHelper
import com.example.data.model.AttendanceRecord
import com.example.data.model.BookLoan
import com.example.data.model.BookLoanStatus
import com.example.data.model.DeviceFaceEvent
import com.example.data.model.FaceDevice
import com.example.data.model.G7KaihLog
import com.example.data.model.G7KaihMessage
import com.example.data.model.LeaveRequest
import com.example.data.model.LibraryBook
import com.example.data.model.NameCorrectionRequest
import com.example.data.model.NameCorrectionStatus
import com.example.data.model.SchoolConfig
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.reminder.G7KaihPushManager
import com.example.reminder.G7KaihReminderPrefs
import com.example.reminder.G7KaihReminderScheduler
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NewAccountCredentialSetupDialog
import com.example.ui.components.StatusBadge
import com.example.util.TimeAndPrayerUtils
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.SessionStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class NavTabItem(
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    viewModel: MainViewModel,
    isLocalUsernameSession: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val sessionStatus by viewModel.sessionStatus.collectAsStateWithLifecycle()
    val schoolConfigUi by viewModel.schoolConfigState.collectAsStateWithLifecycle()
    val accountsUi by viewModel.accountsState.collectAsStateWithLifecycle()
    val attendanceUi by viewModel.attendanceState.collectAsStateWithLifecycle()
    val leavesUi by viewModel.leaveRequestsState.collectAsStateWithLifecycle()
    val g7Ui by viewModel.g7LogsState.collectAsStateWithLifecycle()
    val g7MessagesUi by viewModel.g7MessagesState.collectAsStateWithLifecycle()
    val nameCorrectionsUi by viewModel.nameCorrectionsState.collectAsStateWithLifecycle()
    val faceDevicesUi by viewModel.faceDevicesState.collectAsStateWithLifecycle()
    val deviceEventsUi by viewModel.deviceEventsState.collectAsStateWithLifecycle()
    val libraryBooksUi by viewModel.libraryBooksState.collectAsStateWithLifecycle()
    val bookLoansUi by viewModel.bookLoansState.collectAsStateWithLifecycle()
    val previewRole by viewModel.previewRole.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun performSignOut() {
        G7KaihReminderPrefs.setActiveUserRole(context, "")
        G7KaihReminderPrefs.setEnabled(context, false)
        G7KaihReminderScheduler.cancelAllReminders(context)
        scope.launch {
            G7KaihPushManager.clearStudentPushSubscriptions(context)
        }
        GoogleAuthHelper.signOut(credentialManager, scope)
    }

    fun performReloginWithNotice(notice: String) {
        G7KaihReminderPrefs.setActiveUserRole(context, "")
        G7KaihReminderPrefs.setEnabled(context, false)
        G7KaihReminderScheduler.cancelAllReminders(context)
        scope.launch {
            G7KaihPushManager.clearStudentPushSubscriptions(context)
        }
        GoogleAuthHelper.rejectAndSignOut(credentialManager, scope, notice)
    }

    when (val session = sessionStatus) {
        SessionStatus.Loading -> {
            Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { inner ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(inner),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Memuat profil & data sekolah...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        SessionStatus.NeedsSchoolInit -> {
            FirstTimeAdminSetupScreen(
                email = viewModel.currentUserEmail,
                isBusy = isBusy,
                onInitSchool = { name -> viewModel.initializeSchool(name, -8.0219, 112.1489) },
                onSignOut = { performSignOut() }
            )
        }

        is SessionStatus.Unregistered -> {
            LaunchedEffect(session.reason) {
                GoogleAuthHelper.rejectAndSignOut(credentialManager, scope, session.reason)
            }
            UnregisteredAccountScreen(
                email = viewModel.currentUserEmail,
                reason = session.reason,
                onSignOut = { performSignOut() }
            )
        }

        is SessionStatus.LoadError -> {
            Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { inner ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(inner).padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatusBadge("Gangguan Koneksi", BadgeTone.WARNING)
                            Text("Gagal Memuat Status Akun", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                            Text(
                                text = session.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(onClick = { performSignOut() }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Keluar / Coba Login Ulang")
                            }
                        }
                    }
                }
            }
        }

        is SessionStatus.Active -> {
            val schoolConfig = (schoolConfigUi as? UiState.Success)?.data
            val accounts = (accountsUi as? UiState.Success)?.data ?: emptyList()
            val attendance = (attendanceUi as? UiState.Success)?.data ?: emptyList()
            val leaves = (leavesUi as? UiState.Success)?.data ?: emptyList()
            val g7Logs = (g7Ui as? UiState.Success)?.data ?: emptyList()
            val g7Messages = (g7MessagesUi as? UiState.Success)?.data ?: emptyList()
            val nameCorrections = (nameCorrectionsUi as? UiState.Success)?.data ?: emptyList()
            val faceDevices = (faceDevicesUi as? UiState.Success)?.data ?: emptyList()
            val deviceEvents = (deviceEventsUi as? UiState.Success)?.data ?: emptyList()
            val libraryBooks = (libraryBooksUi as? UiState.Success)?.data ?: emptyList()
            val bookLoans = (bookLoansUi as? UiState.Success)?.data ?: emptyList()
            val pendingNameCorrectionsCount = remember(nameCorrections) {
                nameCorrections.count { it.statusEnum() == NameCorrectionStatus.MENUNGGU }
            }
            val pendingLibraryLoans = remember(bookLoans) {
                bookLoans.filter { it.statusEnum() == BookLoanStatus.MENUNGGU }
            }

            val effectiveRole = session.effectiveRole
            val isRealSelfSession = session.realRole == session.effectiveRole
            val needsNewAccountCredentialSetup = isRealSelfSession && (session.account?.mustChangeCredentials == true)
            var showCredentialSetupDialog by rememberSaveable(session.account?.id) { mutableStateOf(false) }
            var credentialSetupDismissedOnce by rememberSaveable(session.account?.id) { mutableStateOf(false) }
            LaunchedEffect(needsNewAccountCredentialSetup) {
                if (needsNewAccountCredentialSetup && !credentialSetupDismissedOnce) {
                    showCredentialSetupDialog = true
                } else if (!needsNewAccountCredentialSetup) {
                    showCredentialSetupDialog = false
                }
            }
            var adminDetailDest by remember(effectiveRole) { mutableStateOf<AdminMenuDest?>(null) }
            var selectedTab by remember(effectiveRole) { mutableIntStateOf(0) }

            LaunchedEffect(effectiveRole, selectedTab) {
                if (effectiveRole == UserRole.SISWA && selectedTab == 3) {
                    viewModel.ensureStudentLibraryCatalogLoaded()
                }
            }

            LaunchedEffect(session.realRole) {
                G7KaihReminderPrefs.setActiveUserRole(context, session.realRole.name)
                if (session.realRole != UserRole.SISWA) {
                    G7KaihReminderPrefs.setEnabled(context, false)
                    G7KaihReminderScheduler.cancelAllReminders(context)
                    G7KaihPushManager.clearStudentPushSubscriptions(context)
                }
            }

            var nowWib by remember { mutableStateOf(TimeAndPrayerUtils.currentTimeWib()) }
            LaunchedEffect(Unit) {
                while (true) {
                    nowWib = TimeAndPrayerUtils.currentTimeWib()
                    delay(30_000L)
                }
            }
            val todayKey = remember(nowWib) { TimeAndPrayerUtils.todayDateKeyWib() }
            val waliScopedClass = remember(session, accounts, effectiveRole) {
                if (effectiveRole != UserRole.WALI_KELAS) null
                else session.account?.className?.takeIf { it.isNotBlank() }
                    ?: accounts.firstOrNull { it.role == UserRole.WALI_KELAS.name }?.className
                    ?: accounts.firstOrNull { it.role == UserRole.SISWA.name }?.className
                    ?: "7A"
            }
            val staffOverdueAlerts = remember(effectiveRole, accounts, g7Logs, schoolConfig, todayKey, nowWib, waliScopedClass) {
                if (effectiveRole == UserRole.SISWA || effectiveRole == UserRole.PERPUSTAKAAN) {
                    emptyList()
                } else {
                    val scopedStudents = if (waliScopedClass.isNullOrBlank()) {
                        accounts
                    } else {
                        accounts.filter { it.className.equals(waliScopedClass, ignoreCase = true) }
                    }
                    TimeAndPrayerUtils.computeStaffG7OverdueAlerts(
                        students = scopedStudents,
                        logs = g7Logs,
                        config = schoolConfig,
                        dateKey = todayKey,
                        nowWib = nowWib
                    )
                }
            }
            val g7NotifEnabled = schoolConfig?.g7NotificationsEnabled ?: true
            var staffNotifPermissionAsked by rememberSaveable(session.realRole) { mutableStateOf(false) }
            val staffNotifPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { /* Staff notification permission result handled gracefully */ }

            LaunchedEffect(session.realRole, g7NotifEnabled) {
                G7KaihReminderPrefs.setManagedNotificationsEnabled(context, g7NotifEnabled)
                if (!g7NotifEnabled || session.realRole != UserRole.SISWA) {
                    G7KaihReminderPrefs.setEnabled(context, false)
                    G7KaihReminderScheduler.cancelAllReminders(context)
                }
                if (g7NotifEnabled &&
                    session.realRole != UserRole.SISWA &&
                    session.realRole != UserRole.PERPUSTAKAAN &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !G7KaihReminderScheduler.hasNotificationPermission(context) &&
                    !staffNotifPermissionAsked
                ) {
                    staffNotifPermissionAsked = true
                    staffNotifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            var dismissOverdueBanner by remember(todayKey, staffOverdueAlerts.size, effectiveRole) {
                mutableStateOf(false)
            }
            LaunchedEffect(effectiveRole, todayKey, staffOverdueAlerts, g7NotifEnabled) {
                if (g7NotifEnabled &&
                    effectiveRole != UserRole.SISWA &&
                    effectiveRole != UserRole.PERPUSTAKAAN &&
                    staffOverdueAlerts.isNotEmpty()
                ) {
                    val sig = staffOverdueAlerts.joinToString("|") { "${it.student.id}:${it.overdueWarnings.size}" }
                    if (G7KaihReminderPrefs.markAndCheckStaffAlert(context, effectiveRole.name, todayKey, sig)) {
                        val preview = staffOverdueAlerts.take(3).joinToString(", ") {
                            "${it.student.fullName} (${it.student.className})"
                        }
                        G7KaihReminderScheduler.postStaffNotification(
                            context = context,
                            title = "Peringatan G7KAIH (${staffOverdueAlerts.size} Siswa)",
                            message = "Belum melaksanakan kegiatan melewati batas jam ($nowWib WIB): $preview",
                            notificationId = 7850
                        )
                    }
                }
            }

            val studentEmailForBadge = remember(session, accounts, effectiveRole) {
                if (effectiveRole != UserRole.SISWA) ""
                else session.account?.email ?: accounts.firstOrNull { it.role == UserRole.SISWA.name }?.email.orEmpty()
            }
            val studentReadyPickupLoansCount = remember(effectiveRole, bookLoans, studentEmailForBadge) {
                if (effectiveRole != UserRole.SISWA || studentEmailForBadge.isBlank()) 0
                else bookLoans.count {
                    it.studentEmail.equals(studentEmailForBadge, ignoreCase = true) &&
                        it.statusEnum() == BookLoanStatus.DISETUJUI &&
                        !it.bookTaken
                }
            }
            val unreadStudentMsgs = remember(effectiveRole, g7Messages, studentEmailForBadge) {
                if (effectiveRole != UserRole.SISWA || studentEmailForBadge.isBlank()) emptyList()
                else g7Messages.filter {
                    it.studentEmail.equals(studentEmailForBadge, ignoreCase = true) && !it.readByStudent
                }
            }
            LaunchedEffect(effectiveRole, unreadStudentMsgs, g7NotifEnabled) {
                if (g7NotifEnabled && effectiveRole == UserRole.SISWA && unreadStudentMsgs.isNotEmpty()) {
                    val unseen = unreadStudentMsgs.filter {
                        G7KaihReminderPrefs.markAndCheckMessageNotif(context, it.id)
                    }
                    if (unseen.isNotEmpty()) {
                        val latest = unseen.first()
                        val title = if (unseen.size == 1) latest.title else "${unseen.size} Pesan Pengingat G7KAIH"
                        val body = if (unseen.size == 1) {
                            "${latest.senderRoleEnum().label}: ${latest.body}"
                        } else {
                            "Ada ${unseen.size} pesan pengingat baru dari guru untuk melengkapi kegiatan G7KAIH."
                        }
                        G7KaihReminderScheduler.postStaffNotification(
                            context = context,
                            title = title,
                            message = body,
                            notificationId = 7900
                        )
                    }
                }
            }

            if (adminDetailDest != null) {
                BackHandler { adminDetailDest = null }
            }

            val navTabs = remember(effectiveRole) {
                when (effectiveRole) {
                    UserRole.ADMIN -> listOf(
                        NavTabItem("Beranda", Icons.Rounded.Dashboard),
                        NavTabItem("Presensi", Icons.Rounded.CameraAlt),
                        NavTabItem("Wajah", Icons.Rounded.FaceRetouchingNatural),
                        NavTabItem("Riwayat", Icons.Rounded.History),
                        NavTabItem("G7KAIH", Icons.Rounded.WbSunny)
                    )
                    UserRole.WALI_KELAS, UserRole.GURU_BK -> listOf(
                        NavTabItem("Kehadiran", Icons.Rounded.History),
                        NavTabItem("G7KAIH", Icons.Rounded.WbSunny),
                        NavTabItem("Izin/Sakit", Icons.Rounded.NoteAlt),
                        NavTabItem("Pesan", Icons.Rounded.Mail),
                        NavTabItem("Profil", Icons.Rounded.Person)
                    )
                    UserRole.PERPUSTAKAAN -> listOf(
                        NavTabItem("Peminjaman", Icons.Rounded.MenuBook),
                        NavTabItem("Kunjungan", Icons.Rounded.HowToReg),
                        NavTabItem("Buku Perpus", Icons.Rounded.AutoStories),
                        NavTabItem("Profil", Icons.Rounded.Person)
                    )
                    UserRole.SISWA -> listOf(
                        NavTabItem("G7KAIH", Icons.Rounded.WbSunny),
                        NavTabItem("Kehadiran", Icons.Rounded.History),
                        NavTabItem("Izin/Sakit", Icons.Rounded.NoteAlt),
                        NavTabItem("Perpus", Icons.Rounded.LocalLibrary),
                        NavTabItem("Pesan", Icons.Rounded.Mail),
                        NavTabItem("Profil", Icons.Rounded.Person)
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(
                                        text = schoolConfig?.schoolName ?: "Hadir Hebat",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${effectiveRole.label} • ${session.account?.fullName ?: viewModel.currentUserEmail}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            actions = {
                                if (session.realRole == UserRole.ADMIN && previewRole != null) {
                                    FilledTonalButton(
                                        onClick = { viewModel.setPreviewRole(null) },
                                        modifier = Modifier.padding(end = 6.dp)
                                    ) {
                                        Text("Mode Admin")
                                    }
                                }
                                if (effectiveRole == UserRole.ADMIN) {
                                    IconButton(
                                        onClick = { adminDetailDest = AdminMenuDest.ADMIN_PROFILE },
                                        modifier = Modifier.testTag("admin_profile_top_button")
                                    ) {
                                        if (pendingNameCorrectionsCount > 0) {
                                            BadgedBox(
                                                badge = { Badge { Text("$pendingNameCorrectionsCount") } }
                                            ) {
                                                Icon(Icons.Rounded.Person, contentDescription = "Profil & Pengaturan Admin")
                                            }
                                        } else {
                                            Icon(Icons.Rounded.Person, contentDescription = "Profil & Pengaturan Admin")
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { performSignOut() },
                                    modifier = Modifier.testTag("sign_out_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Keluar")
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    },
                    bottomBar = {
                        if (!useRail && adminDetailDest == null) {
                            NavigationBar {
                                navTabs.forEachIndexed { idx, item ->
                                    val badgeCount = when {
                                        item.label == "Pesan" && effectiveRole == UserRole.SISWA -> unreadStudentMsgs.size
                                        item.label == "Perpus" && effectiveRole == UserRole.SISWA -> studentReadyPickupLoansCount
                                        item.label == "Peminjaman" && effectiveRole == UserRole.PERPUSTAKAAN -> pendingLibraryLoans.size
                                        else -> 0
                                    }
                                    NavigationBarItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = {
                                            if (badgeCount > 0) {
                                                BadgedBox(
                                                    badge = { Badge { Text("$badgeCount") } }
                                                ) {
                                                    Icon(item.icon, contentDescription = item.label)
                                                }
                                            } else {
                                                Icon(item.icon, contentDescription = item.label)
                                            }
                                        },
                                        label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag("nav_tab_${item.label.lowercase().replace(" ", "_")}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        AnimatedVisibility(visible = !isOnline || pendingSyncCount > 0) {
                            val containerColor = if (!isOnline) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                            val contentColor = if (!isOnline) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                            Surface(
                                color = containerColor,
                                contentColor = contentColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("offline_sync_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (!isOnline) Icons.Rounded.CloudOff else Icons.Rounded.CloudSync,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = when {
                                                !isOnline && pendingSyncCount > 0 ->
                                                    "Offline • $pendingSyncCount catatan tersimpan di perangkat & menunggu koneksi"
                                                !isOnline ->
                                                    "Mode Offline • Data tersimpan aman di perangkat"
                                                isSyncing ->
                                                    "Menyinkronkan $pendingSyncCount data offline ke server..."
                                                else ->
                                                    "$pendingSyncCount data offline siap disinkronkan"
                                            },
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    if (isOnline && pendingSyncCount > 0) {
                                        TextButton(
                                            onClick = { viewModel.syncPendingOfflineData(manual = true) },
                                            enabled = !isSyncing,
                                            modifier = Modifier.testTag("manual_sync_button")
                                        ) {
                                            Text(if (isSyncing) "Menyinkron..." else "Sinkronkan")
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = isLocalUsernameSession) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("local_session_cloud_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Masuk via Username (@${session.account?.username?.ifBlank { "-" } ?: "-"}) • Hubungkan Google untuk sinkronisasi cloud real-time",
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            GoogleAuthHelper.onGoogleSignInClicked(
                                                context = context,
                                                credentialManager = credentialManager,
                                                onAuthSuccess = { },
                                                onAuthError = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                },
                                                scope = scope
                                            )
                                        },
                                        modifier = Modifier.testTag("connect_google_sync_button")
                                    ) {
                                        Text("Hubungkan Google")
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = needsNewAccountCredentialSetup) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("new_account_credentials_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Key,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Akun baru terdaftar • Silakan langsung ganti username & kata sandi Anda",
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = { showCredentialSetupDialog = true },
                                        modifier = Modifier.testTag("prompt_change_credentials_button")
                                    ) {
                                        Text("Ganti Sekarang")
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = effectiveRole != UserRole.SISWA &&
                                effectiveRole != UserRole.PERPUSTAKAAN &&
                                staffOverdueAlerts.isNotEmpty() &&
                                !dismissOverdueBanner
                        ) {
                            val firstNames = staffOverdueAlerts.take(2).joinToString(", ") { alert ->
                                val items = alert.overdueWarnings.take(2).joinToString(", ") { it.title }
                                "${alert.student.fullName} (${alert.student.className}: $items)"
                            }
                            val extraCount = (staffOverdueAlerts.size - 2).coerceAtLeast(0)
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("staff_g7_overdue_notification_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Notifikasi G7KAIH ($nowWib WIB): ${staffOverdueAlerts.size} siswa melewati batas waktu — $firstNames${if (extraCount > 0) " (+$extraCount lainnya)" else ""}",
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            if (effectiveRole == UserRole.ADMIN) {
                                                adminDetailDest = AdminMenuDest.G7KAIH_MESSAGES
                                            } else {
                                                selectedTab = 3
                                            }
                                        },
                                        modifier = Modifier.testTag("staff_g7_banner_remind_button")
                                    ) {
                                        Text("Ingatkan")
                                    }
                                    TextButton(
                                        onClick = {
                                            adminDetailDest = null
                                            selectedTab = if (effectiveRole == UserRole.ADMIN) 4 else 1
                                        },
                                        modifier = Modifier.testTag("staff_g7_banner_view_button")
                                    ) {
                                        Text("Pantau")
                                    }
                                    TextButton(onClick = { dismissOverdueBanner = true }) {
                                        Text("Tutup")
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            if (useRail && adminDetailDest == null) {
                                NavigationRail {
                                    navTabs.forEachIndexed { idx, item ->
                                        val badgeCount = when {
                                            item.label == "Pesan" && effectiveRole == UserRole.SISWA -> unreadStudentMsgs.size
                                            item.label == "Perpus" && effectiveRole == UserRole.SISWA -> studentReadyPickupLoansCount
                                            item.label == "Peminjaman" && effectiveRole == UserRole.PERPUSTAKAAN -> pendingLibraryLoans.size
                                            else -> 0
                                        }
                                        NavigationRailItem(
                                            selected = selectedTab == idx,
                                            onClick = { selectedTab = idx },
                                            icon = {
                                                if (badgeCount > 0) {
                                                    BadgedBox(
                                                        badge = { Badge { Text("$badgeCount") } }
                                                    ) {
                                                        Icon(item.icon, contentDescription = item.label)
                                                    }
                                                } else {
                                                    Icon(item.icon, contentDescription = item.label)
                                                }
                                            },
                                            label = { Text(item.label) }
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = 860.dp)
                                ) {
                                    RoleScreenRouter(
                                        viewModel = viewModel,
                                        session = session,
                                        schoolConfig = schoolConfig,
                                        accounts = accounts,
                                        attendance = attendance,
                                        leaves = leaves,
                                        g7Logs = g7Logs,
                                        g7Messages = g7Messages,
                                        nameCorrections = nameCorrections,
                                        faceDevices = faceDevices,
                                        deviceEvents = deviceEvents,
                                        libraryBooks = libraryBooks,
                                        bookLoans = bookLoans,
                                        isLibraryCatalogLoading = libraryBooksUi is UiState.Loading,
                                        pendingNameCorrectionsCount = pendingNameCorrectionsCount,
                                        isBusy = isBusy,
                                        isOnline = isOnline,
                                        pendingSyncCount = pendingSyncCount,
                                        isSyncing = isSyncing,
                                        isLocalUsernameSession = isLocalUsernameSession,
                                        selectedTab = selectedTab,
                                        onSelectTab = { selectedTab = it },
                                        adminDetailDest = adminDetailDest,
                                        onOpenAdminDest = { dest ->
                                            when (dest) {
                                                AdminMenuDest.ATTENDANCE_CAMERA -> selectedTab = 1
                                                AdminMenuDest.FACE_MANAGE -> selectedTab = 2
                                                AdminMenuDest.ATTENDANCE_HISTORY -> selectedTab = 3
                                                AdminMenuDest.G7KAIH_MONITOR -> selectedTab = 4
                                                AdminMenuDest.ACCOUNT_SISWA,
                                                AdminMenuDest.ACCOUNT_WALI,
                                                AdminMenuDest.ACCOUNT_BK,
                                                AdminMenuDest.ACCOUNT_PERPUSTAKAAN,
                                                AdminMenuDest.ACCOUNT_ADMIN,
                                                AdminMenuDest.G7KAIH_MESSAGES,
                                                AdminMenuDest.LEAVE_APPROVAL,
                                                AdminMenuDest.ADMIN_PROFILE,
                                                AdminMenuDest.NAME_CORRECTIONS,
                                                AdminMenuDest.FACE_DEVICES -> adminDetailDest = dest
                                                AdminMenuDest.SCHOOL_COORDINATES -> Unit
                                            }
                                        },
                                        onCloseAdminDetail = { adminDetailDest = null },
                                        onReloginWithNotice = { performReloginWithNotice(it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showCredentialSetupDialog && session.account != null) {
                NewAccountCredentialSetupDialog(
                    account = session.account,
                    isLocalUsernameSession = isLocalUsernameSession,
                    isBusy = isBusy,
                    onDismissForLater = {
                        showCredentialSetupDialog = false
                        credentialSetupDismissedOnce = true
                    },
                    onSave = { newUsername, newPassword ->
                        viewModel.updateOwnCredentials(
                            newUsername = newUsername,
                            newPassword = newPassword,
                            newEmail = session.account.email.ifBlank { viewModel.currentUserEmail },
                            onLocalAccountUpdated = { GoogleAuthHelper.updateLocalSessionAccount(it) },
                            onEmailChangedRequireRelogin = { performReloginWithNotice(it) },
                            onDone = { showCredentialSetupDialog = false }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun RoleScreenRouter(
    viewModel: MainViewModel,
    session: SessionStatus.Active,
    schoolConfig: SchoolConfig?,
    accounts: List<UserAccount>,
    attendance: List<AttendanceRecord>,
    leaves: List<LeaveRequest>,
    g7Logs: List<G7KaihLog>,
    g7Messages: List<G7KaihMessage>,
    nameCorrections: List<NameCorrectionRequest>,
    faceDevices: List<FaceDevice>,
    deviceEvents: List<DeviceFaceEvent>,
    libraryBooks: List<LibraryBook>,
    bookLoans: List<BookLoan>,
    isLibraryCatalogLoading: Boolean,
    pendingNameCorrectionsCount: Int,
    isBusy: Boolean,
    isOnline: Boolean,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    isLocalUsernameSession: Boolean,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    adminDetailDest: AdminMenuDest?,
    onOpenAdminDest: (AdminMenuDest) -> Unit,
    onCloseAdminDetail: () -> Unit,
    onReloginWithNotice: (String) -> Unit
) {
    val localServerRunning by viewModel.localServerRunning.collectAsStateWithLifecycle()
    val localServerPort by viewModel.localServerPort.collectAsStateWithLifecycle()
    val localServerError by viewModel.localServerError.collectAsStateWithLifecycle()
    val localWifiIps by viewModel.localWifiIps.collectAsStateWithLifecycle()
    val activeConnectedDeviceIds by viewModel.activeConnectedDeviceIds.collectAsStateWithLifecycle()
    val lastGeneratedDeviceToken by viewModel.lastGeneratedDeviceToken.collectAsStateWithLifecycle()
    val discoveredServices by viewModel.discoveredLanServices.collectAsStateWithLifecycle()
    val isDiscoveringLan by viewModel.isDiscoveringLan.collectAsStateWithLifecycle()
    val connectedDeviceCount = activeConnectedDeviceIds.size +
        (if (localServerRunning) 1 else 0) +
        faceDevices.count { it.active && it.protocol == "CLOUD_BRIDGE" }
    val isPreviewMode = session.realRole != session.effectiveRole
    val saveOwnCredentialsHandler: ((String, String, String, () -> Unit) -> Unit)? =
        if (isPreviewMode) {
            null
        } else {
            { newUsername, newPassword, newEmail, onDone ->
                viewModel.updateOwnCredentials(
                    newUsername = newUsername,
                    newPassword = newPassword,
                    newEmail = newEmail,
                    onLocalAccountUpdated = { GoogleAuthHelper.updateLocalSessionAccount(it) },
                    onEmailChangedRequireRelogin = onReloginWithNotice,
                    onDone = onDone
                )
            }
        }

    when (session.effectiveRole) {
        UserRole.ADMIN -> {
            if (adminDetailDest != null) {
                when (adminDetailDest) {
                    AdminMenuDest.ACCOUNT_SISWA,
                    AdminMenuDest.ACCOUNT_WALI,
                    AdminMenuDest.ACCOUNT_BK,
                    AdminMenuDest.ACCOUNT_PERPUSTAKAAN,
                    AdminMenuDest.ACCOUNT_ADMIN -> {
                        val initialTab = when (adminDetailDest) {
                            AdminMenuDest.ACCOUNT_WALI -> UserRole.WALI_KELAS
                            AdminMenuDest.ACCOUNT_BK -> UserRole.GURU_BK
                            AdminMenuDest.ACCOUNT_PERPUSTAKAAN -> UserRole.PERPUSTAKAAN
                            AdminMenuDest.ACCOUNT_ADMIN -> UserRole.ADMIN
                            else -> UserRole.SISWA
                        }
                        AdminAccountsScreen(
                            accounts = accounts,
                            initialRoleTab = initialTab,
                            currentUserEmail = viewModel.currentUserEmail,
                            schoolName = schoolConfig?.schoolName ?: "SMP Negeri 3 Ponggok",
                            isBusy = isBusy,
                            onSaveAccount = { ex, name, uname, email, role, idNum, cls, rel, gen, webPwd, done ->
                                viewModel.saveAccount(ex, name, uname, email, role, idNum, cls, rel, gen, webPwd, done)
                            },
                            onImportAccountsBulk = { rows, done -> viewModel.importAccountsBulk(rows, done) },
                            onGenerateBarcodes = { list, done -> viewModel.generateStudentBarcodes(list, done) },
                            onGenerateStudentCards = { list, done -> viewModel.generateStudentCards(list, done) },
                            onMessage = { viewModel.emitMessage(it) },
                            onDeleteAccount = { viewModel.deleteAccount(it) },
                            onToggleActive = { acc, active -> viewModel.toggleAccountActive(acc, active) },
                            onBack = onCloseAdminDetail
                        )
                    }
                    AdminMenuDest.G7KAIH_MESSAGES -> G7KaihStaffMessagesScreen(
                        role = UserRole.ADMIN,
                        students = accounts,
                        logs = g7Logs,
                        messages = g7Messages,
                        schoolConfig = schoolConfig,
                        assignedClassFilter = null,
                        isBusy = isBusy,
                        onSendMessages = { targets, title, bodyTemplate, pendingMap, done ->
                            viewModel.sendG7ReminderMessages(targets, title, bodyTemplate, pendingMap, done)
                        },
                        onBack = onCloseAdminDetail
                    )
                    AdminMenuDest.LEAVE_APPROVAL -> LeaveApprovalScreen(
                        role = UserRole.ADMIN,
                        requests = leaves,
                        students = accounts,
                        isBusy = isBusy,
                        onReview = { req, status, note -> viewModel.reviewLeaveRequest(req, status, note) },
                        onBack = onCloseAdminDetail
                    )
                    AdminMenuDest.ADMIN_PROFILE -> AdminProfileAndSettingsScreen(
                        account = session.account,
                        fallbackEmail = viewModel.currentUserEmail,
                        schoolConfig = schoolConfig,
                        pendingCorrectionCount = pendingNameCorrectionsCount,
                        isBusy = isBusy,
                        isLocalUsernameSession = isLocalUsernameSession,
                        onSaveOwnProfile = { name, nip, photo, done ->
                            viewModel.updateOwnProfile(name, nip, photo, done)
                        },
                        onSaveCredentials = saveOwnCredentialsHandler,
                        onUpdateSchoolConfig = { viewModel.updateSchoolConfig(it) },
                        onToggleG7Notifications = { viewModel.setG7KaihNotificationsEnabled(it) },
                        onToggleDzuhurAttendance = { viewModel.setDzuhurAttendanceEnabled(it) },
                        onToggleHealthyMenu = { viewModel.setHealthyMenuSelectionEnabled(it) },
                        onOpenNameCorrections = { onOpenAdminDest(AdminMenuDest.NAME_CORRECTIONS) },
                        onMessage = { viewModel.emitMessage(it) },
                        onBack = onCloseAdminDetail
                    )
                    AdminMenuDest.NAME_CORRECTIONS -> AdminNameCorrectionsScreen(
                        requests = nameCorrections,
                        isBusy = isBusy,
                        onReviewRequest = { req, approved, note ->
                            viewModel.reviewNameCorrectionRequest(req, approved, note)
                        },
                        onBack = { onOpenAdminDest(AdminMenuDest.ADMIN_PROFILE) }
                    )
                    AdminMenuDest.FACE_DEVICES -> AdminFaceDeviceScreen(
                        devices = faceDevices,
                        deviceEvents = deviceEvents,
                        localServerRunning = localServerRunning,
                        localServerPort = localServerPort,
                        localServerError = localServerError,
                        localWifiIps = localWifiIps,
                        activeConnectedDeviceIds = activeConnectedDeviceIds,
                        lastGeneratedToken = lastGeneratedDeviceToken,
                        discoveredServices = discoveredServices,
                        isDiscoveringLan = isDiscoveringLan,
                        isBusy = isBusy,
                        getPlainToken = { viewModel.getFaceDevicePlainToken(it) },
                        onStartLocalServer = { viewModel.startLocalDeviceServer(it) },
                        onStopLocalServer = { viewModel.stopLocalDeviceServer() },
                        onRefreshWifiIps = { viewModel.refreshLocalWifiIps() },
                        onStartLanDiscovery = { viewModel.startLanDeviceDiscovery() },
                        onStopLanDiscovery = { viewModel.stopLanDeviceDiscovery() },
                        onSaveDevice = { ex, name, code, proto, loc, url, token, dirMode, autoAtt, autoEnroll, done ->
                            viewModel.saveFaceDevice(ex, name, code, proto, loc, url, token, dirMode, autoAtt, autoEnroll, done)
                        },
                        onRegenerateToken = { viewModel.regenerateFaceDeviceToken(it) },
                        onToggleDeviceActive = { dev, active -> viewModel.toggleFaceDeviceActive(dev, active) },
                        onDeleteDevice = { viewModel.deleteFaceDevice(it) },
                        onTestDeviceConnection = { viewModel.testFaceDeviceConnection(it) },
                        onSyncRosterToDevice = { viewModel.syncStudentsToDevice(it) },
                        onConnectDevice = { viewModel.connectFaceDevice(it) },
                        onDisconnectDevice = { viewModel.disconnectFaceDevice(it) },
                        onSubmitUsbHidScan = { dev, input, type, dir ->
                            viewModel.submitUsbHidScan(dev, input, type, dir)
                        },
                        onClearLastGeneratedToken = { viewModel.clearLastGeneratedDeviceToken() },
                        onMessage = { viewModel.emitMessage(it) },
                        onBack = onCloseAdminDetail
                    )
                    else -> Unit
                }
            } else {
                when (selectedTab) {
                    0 -> AdminHomeDashboard(
                        schoolConfig = schoolConfig,
                        accounts = accounts,
                        attendance = attendance,
                        leaveRequests = leaves,
                        g7Logs = g7Logs,
                        pendingNameCorrectionsCount = pendingNameCorrectionsCount,
                        connectedDeviceCount = connectedDeviceCount,
                        previewRole = viewModel.previewRole.collectAsStateWithLifecycle().value,
                        onSelectPreviewRole = { viewModel.setPreviewRole(it) },
                        onNavigateMenu = onOpenAdminDest,
                        onUpdateSchoolConfig = { viewModel.updateSchoolConfig(it) },
                        onMessage = { viewModel.emitMessage(it) }
                    )
                    1 -> AdminAttendanceCameraScreen(
                        schoolConfig = schoolConfig,
                        accounts = accounts,
                        attendanceRecords = attendance,
                        isBusy = isBusy,
                        onRecordAttendance = { stu, d, m, t, score, lat, lon, dist, inRad, notes, st, dir, done ->
                            viewModel.recordFaceAttendance(stu, d, m, t, score, lat, lon, dist, inRad, notes, st, dir, done)
                        },
                        g7Logs = g7Logs,
                        onRecordDzuhurAttendance = { stu, d, m, t, score, lat, lon, dist, inRad, methodNote, done ->
                            viewModel.recordDzuhurAttendance(stu, d, m, t, score, lat, lon, dist, inRad, methodNote, done)
                        },
                        connectedDeviceCount = connectedDeviceCount,
                        onOpenFaceDevices = { onOpenAdminDest(AdminMenuDest.FACE_DEVICES) },
                        onUpdateSchoolConfig = { viewModel.updateSchoolConfig(it) },
                        onMessage = { viewModel.emitMessage(it) }
                    )
                    2 -> AdminFaceManageScreen(
                        accounts = accounts,
                        isBusy = isBusy,
                        onEnrollFace = { stu, emb, thumb, done -> viewModel.enrollStudentFace(stu, emb, thumb, done) },
                        onClearFace = { viewModel.clearStudentFace(it) },
                        connectedDeviceCount = connectedDeviceCount,
                        onOpenFaceDevices = { onOpenAdminDest(AdminMenuDest.FACE_DEVICES) }
                    )
                    3 -> AttendanceHistoryScreen(
                        role = UserRole.ADMIN,
                        records = attendance,
                        students = accounts,
                        schoolConfig = schoolConfig,
                        schoolName = schoolConfig?.schoolName ?: "SMP Negeri 3 Ponggok",
                        exportedByName = session.account?.fullName ?: viewModel.currentUserEmail,
                        onMessage = { viewModel.emitMessage(it) },
                        onPeriodScopeChanged = { d, m -> viewModel.setAttendancePeriodScope(d, m) },
                        onDisposeResetScope = { viewModel.resetAttendancePeriodScope() }
                    )
                    4 -> G7KaihMonitoringScreen(
                        role = UserRole.ADMIN,
                        logs = g7Logs,
                        students = accounts,
                        schoolConfig = schoolConfig,
                        schoolName = schoolConfig?.schoolName ?: "SMP Negeri 3 Ponggok",
                        exportedByName = session.account?.fullName ?: viewModel.currentUserEmail,
                        onMessage = { viewModel.emitMessage(it) },
                        onPeriodScopeChanged = { d, m -> viewModel.setG7PeriodScope(d, m) },
                        onDisposeResetScope = { viewModel.resetG7PeriodScope() }
                    )
                }
            }
        }

        UserRole.WALI_KELAS -> {
            // If real user is Wali Kelas, scope strictly to their assigned class.
            // If Admin is previewing Wali Kelas, pick the first available class (or any Wali Kelas's class).
            val assignedClass = session.account?.className?.takeIf { it.isNotBlank() }
                ?: accounts.firstOrNull { it.role == UserRole.WALI_KELAS.name }?.className
                ?: accounts.firstOrNull { it.role == UserRole.SISWA.name }?.className
                ?: "7A"

            when (selectedTab) {
                0 -> AttendanceHistoryScreen(
                    role = UserRole.WALI_KELAS,
                    records = attendance,
                    students = accounts,
                    schoolConfig = schoolConfig,
                    assignedClassFilter = assignedClass,
                    schoolName = schoolConfig?.schoolName ?: "SMP Negeri 3 Ponggok",
                    exportedByName = session.account?.fullName ?: viewModel.currentUserEmail,
                    onMessage = { viewModel.emitMessage(it) },
                    onPeriodScopeChanged = { d, m -> viewModel.setAttendancePeriodScope(d, m) },
                    onDisposeResetScope = { viewModel.resetAttendancePeriodScope() }
                )
                1 -> G7KaihMonitoringScreen(
                    role = UserRole.WALI_KELAS,
                    logs = g7Logs,
                    students = accounts,
                    schoolConfig = schoolConfig,
                    assignedClassFilter = assignedClass,
                    schoolName = schoolConfig?.schoolName ?: "SMP Negeri 3 Ponggok",
                    exportedByName = session.account?.fullName ?: viewModel.currentUserEmail,
                    onMessage = { viewModel.emitMessage(it) },
                    onPeriodScopeChanged = { d, m -> viewModel.setG7PeriodScope(d, m) },
                    onDisposeResetScope = { viewModel.resetG7PeriodScope() }
                )
                2 -> LeaveApprovalScreen(
                    role = UserRole.WALI_KELAS,
                    requests = leaves,
                    assignedClassFilter = assignedClass,
                    isBusy = isBusy,
                    onReview = { req, status, note -> viewModel.reviewLeaveRequest(req, status, note) }
                )
                3 -> G7KaihStaffMessagesScreen(
                    role = UserRole.WALI_KELAS,
                    students = accounts,
                    logs = g7Logs,
                    messages = g7Messages,
                    schoolConfig = schoolConfig,
                    assignedClassFilter = assignedClass,
                    isBusy = isBusy,
                    onSendMessages = { targets, title, bodyTemplate, pendingMap, done ->
                        viewModel.sendG7ReminderMessages(targets, title, bodyTemplate, pendingMap, done)
                    }
                )
                4 -> {
                    val waliAccount = session.account
                        ?: accounts.firstOrNull { it.role == UserRole.WALI_KELAS.name }
                    StaffProfileScreen(
                        account = waliAccount,
                        fallbackEmail = viewModel.currentUserEmail,
                        role = UserRole.WALI_KELAS,
                        isBusy = isBusy,
                        schoolConfig = schoolConfig,
                        isLocalUsernameSession = isLocalUsernameSession,
                        onToggleG7Notifications = { viewModel.setG7KaihNotificationsEnabled(it) },
                        onSaveProfile = { name, nip, photo, done ->
                            viewModel.updateOwnProfile(name, nip, photo, done)
                        },
                        onSaveCredentials = saveOwnCredentialsHandler,
                        onMessage = { viewModel.emitMessage(it) }
                    )
                }
            }
        }

        UserRole.GURU_BK -> {
            when (selectedTab) {
                0 -> AttendanceHistoryScreen(
                    role = UserRole.GURU_BK,
                    records = attendance,
                    students = accounts,
                    schoolConfig = schoolConfig,
                    assignedClassFilter = null,
                    schoolName = schoolConfig?.schoolName ?: "SMP Negeri 3 Ponggok",
                    exportedByName = session.account?.fullName ?: viewModel.currentUserEmail,
                    onMessage = { viewModel.emitMessage(it) },
                    onPeriodScopeChanged = { d, m -> viewModel.setAttendancePeriodScope(d, m) },
                    onDisposeResetScope = { viewModel.resetAttendancePeriodScope() }
                )
                1 -> G7KaihMonitoringScreen(
                    role = UserRole.GURU_BK,
                    logs = g7Logs,
                    students = accounts,
                    schoolConfig = schoolConfig,
                    assignedClassFilter = null,
                    schoolName = schoolConfig?.schoolName ?: "SMP Negeri 3 Ponggok",
                    exportedByName = session.account?.fullName ?: viewModel.currentUserEmail,
                    onMessage = { viewModel.emitMessage(it) },
                    onPeriodScopeChanged = { d, m -> viewModel.setG7PeriodScope(d, m) },
                    onDisposeResetScope = { viewModel.resetG7PeriodScope() }
                )
                2 -> LeaveApprovalScreen(
                    role = UserRole.GURU_BK,
                    requests = leaves,
                    students = accounts,
                    assignedClassFilter = null,
                    isBusy = isBusy,
                    onReview = { req, status, note -> viewModel.reviewLeaveRequest(req, status, note) }
                )
                3 -> G7KaihStaffMessagesScreen(
                    role = UserRole.GURU_BK,
                    students = accounts,
                    logs = g7Logs,
                    messages = g7Messages,
                    schoolConfig = schoolConfig,
                    assignedClassFilter = null,
                    isBusy = isBusy,
                    onSendMessages = { targets, title, bodyTemplate, pendingMap, done ->
                        viewModel.sendG7ReminderMessages(targets, title, bodyTemplate, pendingMap, done)
                    }
                )
                4 -> {
                    val bkAccount = session.account
                        ?: accounts.firstOrNull { it.role == UserRole.GURU_BK.name }
                    StaffProfileScreen(
                        account = bkAccount,
                        fallbackEmail = viewModel.currentUserEmail,
                        role = UserRole.GURU_BK,
                        isBusy = isBusy,
                        schoolConfig = schoolConfig,
                        isLocalUsernameSession = isLocalUsernameSession,
                        onToggleG7Notifications = { viewModel.setG7KaihNotificationsEnabled(it) },
                        onSaveProfile = { name, nip, photo, done ->
                            viewModel.updateOwnProfile(name, nip, photo, done)
                        },
                        onSaveCredentials = saveOwnCredentialsHandler,
                        onMessage = { viewModel.emitMessage(it) }
                    )
                }
            }
        }

        UserRole.PERPUSTAKAAN -> {
            when (selectedTab) {
                0 -> LibraryBookLoansScreen(
                    loans = bookLoans,
                    isBusy = isBusy,
                    onApproveLoan = { loan, note, markTakenNow ->
                        viewModel.approveBookLoan(loan, note, markTakenNow)
                    },
                    onMarkTaken = { loan -> viewModel.markBookLoanTaken(loan) },
                    onMarkReturned = { loan, note -> viewModel.markBookLoanReturned(loan, note) },
                    onRejectLoan = { loan, note -> viewModel.rejectBookLoan(loan, note) }
                )
                1 -> LibraryStudentVisitsScreen(
                    accounts = accounts,
                    todayG7Logs = g7Logs,
                    isBusy = isBusy,
                    onRecordVisit = { student -> viewModel.recordLibraryVisit(student) }
                )
                2 -> LibraryBooksCatalogScreen(
                    books = libraryBooks,
                    loans = bookLoans,
                    isBusy = isBusy,
                    onSaveBook = { existing, title, publisher, code, stock, active, done ->
                        viewModel.saveLibraryBook(existing, title, publisher, code, stock, active, done)
                    },
                    onImportBooksBulk = { rows, done ->
                        viewModel.importLibraryBooksBulk(rows, done)
                    },
                    onToggleBookActive = { book, active ->
                        viewModel.toggleLibraryBookActive(book, active)
                    },
                    onDeleteBook = { book -> viewModel.deleteLibraryBook(book) },
                    onMessage = { viewModel.emitMessage(it) }
                )
                3 -> {
                    val libraryAccount = session.account
                        ?: accounts.firstOrNull { it.role == UserRole.PERPUSTAKAAN.name }
                    StaffProfileScreen(
                        account = libraryAccount,
                        fallbackEmail = viewModel.currentUserEmail,
                        role = UserRole.PERPUSTAKAAN,
                        isBusy = isBusy,
                        schoolConfig = schoolConfig,
                        isLocalUsernameSession = isLocalUsernameSession,
                        onToggleG7Notifications = null,
                        onSaveProfile = { name, nip, photo, done ->
                            viewModel.updateOwnProfile(name, nip, photo, done)
                        },
                        onSaveCredentials = saveOwnCredentialsHandler,
                        onMessage = { viewModel.emitMessage(it) }
                    )
                }
            }
        }

        UserRole.SISWA -> {
            val activeStudent = session.account
                ?: accounts.firstOrNull { it.role == UserRole.SISWA.name }

            if (activeStudent == null) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    EmptyStateCard(
                        title = "Belum Ada Data Siswa",
                        description = "Admin perlu membuat akun siswa terlebih dahulu sebelum pratinjau siswa dapat ditampilkan.",
                        icon = Icons.Rounded.School
                    )
                }
            } else {
                when (selectedTab) {
                    0 -> StudentG7KaihScreen(
                        student = activeStudent,
                        schoolConfig = schoolConfig,
                        logs = g7Logs,
                        isBusy = isBusy,
                        isOnline = isOnline,
                        pendingSyncCount = pendingSyncCount,
                        isSyncing = isSyncing,
                        onSyncNow = { viewModel.syncPendingOfflineData(manual = true) },
                        onSaveLog = { log, msg -> viewModel.upsertG7KaihLog(log, msg) },
                        onMessage = { viewModel.emitMessage(it) }
                    )
                    1 -> AttendanceHistoryScreen(
                        role = UserRole.SISWA,
                        records = attendance.filter {
                            it.studentAccountId == activeStudent.id ||
                                it.studentEmail.equals(activeStudent.email, ignoreCase = true)
                        },
                        schoolConfig = schoolConfig,
                        schoolName = schoolConfig?.schoolName ?: "SMP Negeri 3 Ponggok",
                        exportedByName = activeStudent.fullName,
                        onPeriodScopeChanged = { d, m -> viewModel.setAttendancePeriodScope(d, m) },
                        onDisposeResetScope = { viewModel.resetAttendancePeriodScope() }
                    )
                    2 -> StudentLeaveScreen(
                        student = activeStudent,
                        requests = leaves,
                        isBusy = isBusy,
                        onSubmitLeave = { stu, type, start, end, reason, img, done ->
                            viewModel.submitLeaveRequest(stu, type, start, end, reason, img, done)
                        }
                    )
                    3 -> StudentLibraryScreen(
                        student = activeStudent,
                        books = libraryBooks,
                        loans = bookLoans,
                        isBusy = isBusy,
                        isCatalogLoading = isLibraryCatalogLoading,
                        onRefreshBooks = { viewModel.ensureStudentLibraryCatalogLoaded(forceRefresh = true) },
                        onSubmitBorrowRequest = { stu, book, note, done ->
                            viewModel.submitBookLoanRequest(stu, book, note, done)
                        },
                        onCancelLoan = { loan -> viewModel.cancelBookLoan(loan) }
                    )
                    4 -> StudentMessagesScreen(
                        student = activeStudent,
                        messages = g7Messages,
                        onMarkRead = { viewModel.markG7MessageRead(it) },
                        onOpenG7Kaih = { onSelectTab(0) }
                    )
                    5 -> StudentProfileScreen(
                        student = activeStudent,
                        schoolName = schoolConfig?.schoolName ?: "SMP Negeri 3 Ponggok",
                        nameCorrections = nameCorrections,
                        isBusy = isBusy,
                        isLocalUsernameSession = isLocalUsernameSession,
                        onSaveCredentials = saveOwnCredentialsHandler,
                        onSubmitNameCorrection = { reqName, docType, docPhoto, done ->
                            viewModel.submitNameCorrectionRequest(activeStudent, reqName, docType, docPhoto, done)
                        },
                        onMessage = { viewModel.emitMessage(it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FirstTimeAdminSetupScreen(
    email: String,
    isBusy: Boolean,
    onInitSchool: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var schoolName by remember { mutableStateOf("SMP Negeri 3 Ponggok") }

    Scaffold { inner ->
        Box(
            modifier = Modifier.fillMaxSize().padding(inner).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text("Inisialisasi Sekolah Pertama Kali", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Text(
                        text = "Anda masuk sebagai $email. Daftarkan sekolah untuk mengaktifkan panel Admin, pembuatan akun guru/siswa, dan absensi wajah.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    OutlinedTextField(
                        value = schoolName,
                        onValueChange = { schoolName = it },
                        label = { Text("Nama Sekolah") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onInitSchool(schoolName) },
                        enabled = !isBusy && schoolName.trim().length >= 2,
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Aktifkan Sekolah sebagai Admin")
                    }
                    OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                        Text("Ganti Akun Google")
                    }
                }
            }
        }
    }
}

@Composable
private fun UnregisteredAccountScreen(
    email: String,
    reason: String,
    onSignOut: () -> Unit
) {
    Scaffold { inner ->
        Box(
            modifier = Modifier.fillMaxSize().padding(inner).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatusBadge("Akses Login Ditolak", BadgeTone.DANGER)
                    Text("Email Belum Terdaftar", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = email,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Kembali ke Layar Masuk")
                    }
                }
            }
        }
    }
}

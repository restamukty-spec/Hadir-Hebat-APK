package com.example.ui.screens

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.biometric.ImageUtils
import com.example.data.model.NameCorrectionRequest
import com.example.data.model.NameCorrectionStatus
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.reminder.G7KaihReminderScheduler
import com.example.ui.components.AccountCredentialsSettingsCard
import com.example.ui.components.BadgeTone
import com.example.ui.components.Base64Avatar
import com.example.ui.components.Base64PhotoCard
import com.example.ui.components.CollapsibleFilterSection
import com.example.ui.components.DropdownOption
import com.example.ui.components.FilterDropdownField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusBadge
import com.example.util.TimeAndPrayerUtils

@Composable
fun StaffProfileScreen(
    account: UserAccount?,
    fallbackEmail: String,
    role: UserRole,
    isBusy: Boolean,
    schoolConfig: SchoolConfig? = null,
    isLocalUsernameSession: Boolean = false,
    onToggleG7Notifications: ((Boolean) -> Unit)? = null,
    onSaveProfile: (fullName: String, identityNumber: String, facePhotoBase64: String, onDone: () -> Unit) -> Unit,
    onSaveCredentials: ((newUsername: String, newPassword: String, newEmail: String, onDone: () -> Unit) -> Unit)? = null,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var fullName by remember(account?.fullName) { mutableStateOf(account?.fullName ?: "") }
    var nip by remember(account?.identityNumber) { mutableStateOf(account?.identityNumber ?: "") }
    var photoBase64 by remember(account?.facePhotoBase64) { mutableStateOf(account?.facePhotoBase64 ?: "") }
    var localError by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp: Bitmap? ->
        if (bmp != null) {
            photoBase64 = ImageUtils.bitmapToBase64Jpeg(bmp, maxDim = 240, quality = 75, maxBase64Len = 45000)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val encoded = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return@use null
                val b64 = ImageUtils.bitmapToBase64Jpeg(bmp, maxDim = 240, quality = 75, maxBase64Len = 45000)
                bmp.recycle()
                b64
            }
        }.getOrNull()
        if (!encoded.isNullOrBlank()) {
            photoBase64 = encoded
        } else {
            onMessage("Gagal memuat foto profil dari galeri.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Profil ${role.label}", style = MaterialTheme.typography.headlineSmall)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Base64Avatar(
                        base64 = photoBase64,
                        contentDescription = "Foto profil ${role.label}",
                        size = 84.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = fullName.ifBlank { role.label },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = account?.email?.ifBlank { fallbackEmail } ?: fallbackEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (role == UserRole.WALI_KELAS && !account?.className.isNullOrBlank()) {
                            StatusBadge("Wali Kelas ${account?.className}", BadgeTone.PRIMARY)
                        } else {
                            StatusBadge(role.label, BadgeTone.PRIMARY)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { cameraLauncher.launch(null) },
                        modifier = Modifier.weight(1f).testTag("staff_profile_camera_button")
                    ) {
                        Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Foto Kamera")
                    }
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("staff_profile_gallery_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Galeri")
                    }
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it; localError = null },
                    label = { Text("Nama Lengkap") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("staff_profile_name_input")
                )

                OutlinedTextField(
                    value = nip,
                    onValueChange = { nip = it; localError = null },
                    label = { Text("NIP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("staff_profile_nip_input")
                )

                if (localError != null) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Button(
                    onClick = {
                        if (fullName.trim().length < 2) {
                            localError = "Nama lengkap minimal 2 karakter."
                            return@Button
                        }
                        onSaveProfile(fullName.trim(), nip.trim(), photoBase64) {}
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("staff_save_profile_button")
                ) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Simpan Profil")
                }
            }
        }

        val showG7NotifControl = (role == UserRole.WALI_KELAS || role == UserRole.GURU_BK) && onToggleG7Notifications != null
        if (onSaveCredentials != null || showG7NotifControl) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Pengaturan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            if (onSaveCredentials != null) {
                AccountCredentialsSettingsCard(
                    account = account,
                    fallbackEmail = fallbackEmail,
                    isBusy = isBusy,
                    isLocalUsernameSession = isLocalUsernameSession,
                    onSaveCredentials = onSaveCredentials
                )
            }
            if (showG7NotifControl) {
                val g7NotifEnabled = schoolConfig?.g7NotificationsEnabled ?: true
                G7NotificationControlCard(
                    enabled = g7NotifEnabled,
                    isBusy = isBusy,
                    roleLabel = role.label,
                    testTag = "staff_g7_notifications_switch",
                    onToggle = onToggleG7Notifications!!
                )
            }
        }
    }
}

@Composable
fun AdminProfileAndSettingsScreen(
    account: UserAccount?,
    fallbackEmail: String,
    schoolConfig: SchoolConfig?,
    pendingCorrectionCount: Int,
    isBusy: Boolean,
    isLocalUsernameSession: Boolean = false,
    onSaveOwnProfile: (fullName: String, identityNumber: String, facePhotoBase64: String, onDone: () -> Unit) -> Unit,
    onSaveCredentials: ((newUsername: String, newPassword: String, newEmail: String, onDone: () -> Unit) -> Unit)? = null,
    onUpdateSchoolConfig: (SchoolConfig) -> Unit,
    onToggleG7Notifications: (Boolean) -> Unit = { enabled ->
        onUpdateSchoolConfig((schoolConfig ?: SchoolConfig()).copy(g7NotificationsEnabled = enabled))
    },
    onToggleDzuhurAttendance: (Boolean) -> Unit = { enabled ->
        onUpdateSchoolConfig((schoolConfig ?: SchoolConfig()).copy(dzuhurAttendanceEnabled = enabled))
    },
    onToggleHealthyMenu: (Boolean) -> Unit = { enabled ->
        onUpdateSchoolConfig((schoolConfig ?: SchoolConfig()).copy(healthyMenuSelectionEnabled = enabled))
    },
    onOpenNameCorrections: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val effectiveConfig = schoolConfig ?: SchoolConfig()
    val effectiveHealthyMenus = remember(effectiveConfig.healthyMealMenuOptions) {
        TimeAndPrayerUtils.effectiveHealthyMealMenus(effectiveConfig)
    }
    var showEditAdminDialog by remember { mutableStateOf(false) }
    var showAttendanceTimeDialog by remember { mutableStateOf(false) }
    var showG7SettingsDialog by remember { mutableStateOf(false) }
    var showHealthyMenuDialog by remember { mutableStateOf(false) }
    var showCoordinatesDialog by remember { mutableStateOf(false) }
    var showPrayerDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("admin_profile_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
            }
            Column {
                Text("Profil & Pengaturan Admin", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Kelola profil pengguna Admin serta konfigurasi G7KAIH, Koordinat, & Waktu Shalat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Pilihan 1: Profil Pengguna (Menampilkan Profil Admin)
        Text(
            text = "Profil Pengguna",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().testTag("admin_user_profile_card")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Base64Avatar(
                        base64 = account?.facePhotoBase64.orEmpty(),
                        contentDescription = "Foto Profil Admin",
                        size = 76.dp
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = account?.fullName?.ifBlank { "Admin Sekolah" } ?: "Admin Sekolah",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = account?.email?.ifBlank { fallbackEmail } ?: fallbackEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "NIP: ${account?.identityNumber?.ifBlank { "-" } ?: "-"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    StatusBadge("Admin Sekolah", BadgeTone.PRIMARY)
                }

                FilledTonalButton(
                    onClick = { showEditAdminDialog = true },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("edit_admin_profile_button")
                ) {
                    Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Edit Profil Pengguna Admin")
                }
            }
        }

        // Verifikasi Perbaikan Nama Siswa
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenNameCorrections() }
                .testTag("open_name_corrections_button")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pengajuan Perbaikan Nama Siswa", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (pendingCorrectionCount > 0) {
                            "$pendingCorrectionCount pengajuan menunggu verifikasi KK / Akte"
                        } else {
                            "Periksa dokumen kependudukan pengajuan ubah nama siswa"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (pendingCorrectionCount > 0) {
                    StatusBadge("$pendingCorrectionCount Baru", BadgeTone.WARNING)
                    Spacer(Modifier.width(6.dp))
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
            }
        }

        // Pilihan 2: Menu Pengaturan / Setting (di bawah Profil Pengguna)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = "Pengaturan / Setting",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onSaveCredentials != null) {
                AccountCredentialsSettingsCard(
                    account = account,
                    fallbackEmail = fallbackEmail,
                    isBusy = isBusy,
                    isLocalUsernameSession = isLocalUsernameSession,
                    onSaveCredentials = onSaveCredentials
                )
            }

            AdminSettingMenuTile(
                icon = Icons.Rounded.Schedule,
                title = "Pengaturan Waktu Presensi (Datang & Pulang)",
                subtitle = "Datang ${effectiveConfig.attendanceCheckInStartTime}–${effectiveConfig.attendanceCheckInEndTime} WIB • Pulang ${effectiveConfig.attendanceCheckOutStartTime}–${effectiveConfig.attendanceCheckOutEndTime} WIB (${if (effectiveConfig.attendanceTimeLocked) "Terkunci" else "Fleksibel"})",
                testTag = "admin_setting_attendance_time_button",
                onClick = { showAttendanceTimeDialog = true }
            )

            AdminSettingMenuTile(
                icon = Icons.Rounded.WbSunny,
                title = "Pengaturan Kegiatan G7KAIH",
                subtitle = buildString {
                    append("Bangun ${effectiveConfig.wakeUpStartTime}–${effectiveConfig.wakeUpEndTime}")
                    append(if (effectiveConfig.wakeUpTimeLocked) " (Terkunci)" else " (Bebas)")
                    append(" • Olahraga ")
                    append(if (effectiveConfig.exerciseFreeTime) "Waktu Bebas" else "${effectiveConfig.exerciseStartTime}–${effectiveConfig.exerciseEndTime}")
                    append(" • Tidur ${effectiveConfig.sleepStartTime}–${effectiveConfig.sleepEndTime}")
                },
                testTag = "admin_setting_g7kaih_button",
                onClick = { showG7SettingsDialog = true }
            )

            AdminSettingMenuTile(
                icon = Icons.Rounded.LocationOn,
                title = "Pengaturan Koordinat Absensi",
                subtitle = if (effectiveConfig.geofenceEnabled) {
                    "${effectiveConfig.schoolName} • Radius ${effectiveConfig.radiusMeters} m (${"%.4f".format(effectiveConfig.latitude)}, ${"%.4f".format(effectiveConfig.longitude)})"
                } else {
                    "Pembatasan lokasi nonaktif (Presensi bebas koordinat)"
                },
                testTag = "admin_setting_coordinates_button",
                onClick = { showCoordinatesDialog = true }
            )

            AdminSettingMenuTile(
                icon = Icons.Rounded.Mosque,
                title = "Pengaturan Waktu Shalat",
                subtitle = "${effectiveConfig.regionName} • Subuh ${effectiveConfig.subuhTime}, Dzuhur ${effectiveConfig.dzuhurTime}, Ashar ${effectiveConfig.asharTime}, Maghrib ${effectiveConfig.maghribTime}, Isya ${effectiveConfig.isyaTime} • Presensi Dzuhur ${if (effectiveConfig.dzuhurAttendanceEnabled) "Aktif" else "Nonaktif"}",
                testTag = "admin_setting_prayer_button",
                onClick = { showPrayerDialog = true }
            )

            DzuhurAttendanceControlCard(
                enabled = effectiveConfig.dzuhurAttendanceEnabled,
                dzuhurTime = effectiveConfig.dzuhurTime,
                isBusy = isBusy,
                testTag = "admin_dzuhur_attendance_switch",
                onToggle = onToggleDzuhurAttendance
            )

            AdminSettingMenuTile(
                icon = Icons.Rounded.Restaurant,
                title = "Pengaturan Menu Makan Sehat & Bergizi",
                subtitle = "${effectiveHealthyMenus.size} pilihan menu terdaftar • Status ${if (effectiveConfig.healthyMenuSelectionEnabled) "Aktif" else "Nonaktif"}",
                testTag = "admin_setting_healthy_menu_button",
                onClick = { showHealthyMenuDialog = true }
            )

            HealthyMenuControlCard(
                enabled = effectiveConfig.healthyMenuSelectionEnabled,
                menuCount = effectiveHealthyMenus.size,
                isBusy = isBusy,
                testTag = "admin_healthy_menu_switch",
                onToggle = onToggleHealthyMenu,
                onManageMenus = { showHealthyMenuDialog = true }
            )

            G7NotificationControlCard(
                enabled = effectiveConfig.g7NotificationsEnabled,
                isBusy = isBusy,
                roleLabel = "Admin",
                testTag = "admin_g7_notifications_switch",
                onToggle = onToggleG7Notifications
            )
        }
    }

    if (showEditAdminDialog) {
        EditAdminProfileDialog(
            initialName = account?.fullName.orEmpty(),
            initialNip = account?.identityNumber.orEmpty(),
            initialPhoto = account?.facePhotoBase64.orEmpty(),
            isBusy = isBusy,
            onDismiss = { showEditAdminDialog = false },
            onSave = { name, nip, photo ->
                onSaveOwnProfile(name, nip, photo) {
                    showEditAdminDialog = false
                }
            },
            onMessage = onMessage
        )
    }

    if (showAttendanceTimeDialog) {
        AdminAttendanceTimeSettingsDialog(
            initial = effectiveConfig,
            onDismiss = { showAttendanceTimeDialog = false },
            onSave = { updated ->
                onUpdateSchoolConfig(updated)
                showAttendanceTimeDialog = false
            }
        )
    }

    if (showG7SettingsDialog) {
        AdminG7KaihSettingsDialog(
            initial = effectiveConfig,
            onDismiss = { showG7SettingsDialog = false },
            onSave = { updated ->
                onUpdateSchoolConfig(updated)
                showG7SettingsDialog = false
            }
        )
    }

    if (showHealthyMenuDialog) {
        AdminHealthyMenuSettingsDialog(
            initial = effectiveConfig,
            isBusy = isBusy,
            onDismiss = { showHealthyMenuDialog = false },
            onSave = { updated ->
                onUpdateSchoolConfig(updated)
                showHealthyMenuDialog = false
            }
        )
    }

    if (showCoordinatesDialog || showPrayerDialog) {
        SchoolConfigDialog(
            initial = effectiveConfig,
            onDismiss = {
                showCoordinatesDialog = false
                showPrayerDialog = false
            },
            onSave = { updated ->
                onUpdateSchoolConfig(updated)
                showCoordinatesDialog = false
                showPrayerDialog = false
            },
            onMessage = onMessage
        )
    }
}

@Composable
private fun AdminSettingMenuTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun DzuhurAttendanceControlCard(
    enabled: Boolean,
    dzuhurTime: String,
    isBusy: Boolean,
    testTag: String,
    onToggle: (Boolean) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            }
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Mosque,
                contentDescription = if (enabled) "Presensi Shalat Dzuhur Aktif" else "Presensi Shalat Dzuhur Nonaktif",
                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Presensi Shalat Dzuhur → G7KAIH",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusBadge(
                        text = if (enabled) "Aktif" else "Nonaktif",
                        tone = if (enabled) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                    )
                }
                Text(
                    text = if (enabled) {
                        "Senin–Jumat presensi Shalat Dzuhur ($dzuhurTime WIB) di sekolah otomatis mencatat kegiatan Beribadah (Dzuhur) G7KAIH. Sabtu & Minggu dicatat manual oleh siswa."
                    } else {
                        "Presensi Shalat Dzuhur di sekolah dinonaktifkan. Siswa mencatat Shalat Dzuhur secara manual setiap hari di menu Beribadah G7KAIH."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                enabled = !isBusy,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}

@Composable
private fun HealthyMenuControlCard(
    enabled: Boolean,
    menuCount: Int,
    isBusy: Boolean,
    testTag: String,
    onToggle: (Boolean) -> Unit,
    onManageMenus: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            }
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Restaurant,
                    contentDescription = if (enabled) "Pilihan Menu Makan Sehat Aktif" else "Pilihan Menu Makan Sehat Nonaktif",
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Pilihan Menu Makan Sehat → G7KAIH",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StatusBadge(
                            text = if (enabled) "Aktif" else "Nonaktif",
                            tone = if (enabled) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                        )
                    }
                    Text(
                        text = if (enabled) {
                            "Aktif ($menuCount menu tersedia): siswa dapat memilih menu bergizi dari daftar atau memilih Lainnya untuk mengetik sendiri."
                        } else {
                            "Nonaktif: daftar pilihan menu makan sehat disembunyikan pada menu Makan Sehat G7KAIH siswa."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    enabled = !isBusy,
                    modifier = Modifier.testTag(testTag)
                )
            }
            FilledTonalButton(
                onClick = onManageMenus,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_manage_healthy_menu_button")
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tambah & Kelola Daftar Menu ($menuCount)")
            }
        }
    }
}

@Composable
private fun G7NotificationControlCard(
    enabled: Boolean,
    isBusy: Boolean,
    roleLabel: String,
    testTag: String,
    onToggle: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var hasNotifPermission by remember {
        mutableStateOf(G7KaihReminderScheduler.hasNotificationPermission(context))
    }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            }
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (enabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                    contentDescription = if (enabled) "Notifikasi G7KAIH Aktif" else "Notifikasi G7KAIH Nonaktif",
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Notifikasi & Alarm G7KAIH Siswa",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StatusBadge(
                            text = if (enabled) "Aktif" else "Nonaktif",
                            tone = if (enabled) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                        )
                    }
                    Text(
                        text = if (enabled) {
                            "Akun siswa menerima notifikasi & alarm di atas layar; akun $roleLabel hanya menerima notifikasi tanpa alarm. Kontrol oleh $roleLabel — siswa tidak dapat menonaktifkan secara mandiri."
                        } else {
                            "Alarm & notifikasi kegiatan G7KAIH sedang dinonaktifkan oleh staf sekolah. Aktifkan kembali kapan saja."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    enabled = !isBusy,
                    modifier = Modifier.testTag(testTag)
                )
            }

            if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                FilledTonalButton(
                    onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    modifier = Modifier.fillMaxWidth().testTag("staff_grant_notif_permission_button")
                ) {
                    Text("Izinkan Notifikasi Perangkat ($roleLabel)")
                }
            }
        }
    }
}

@Composable
private fun EditAdminProfileDialog(
    initialName: String,
    initialNip: String,
    initialPhoto: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, nip: String, photoBase64: String) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialName) }
    var nip by remember { mutableStateOf(initialNip) }
    var photo by remember { mutableStateOf(initialPhoto) }
    var error by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            photo = ImageUtils.bitmapToBase64Jpeg(bmp, maxDim = 240, quality = 75, maxBase64Len = 45000)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val encoded = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return@use null
                val b64 = ImageUtils.bitmapToBase64Jpeg(bmp, maxDim = 240, quality = 75, maxBase64Len = 45000)
                bmp.recycle()
                b64
            }
        }.getOrNull()
        if (!encoded.isNullOrBlank()) photo = encoded else onMessage("Gagal membaca foto dari galeri.")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Profil Admin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Base64Avatar(photo, "Foto Admin", size = 64.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        FilledTonalButton(onClick = { cameraLauncher.launch(null) }, modifier = Modifier.weight(1f)) {
                            Text("Kamera")
                        }
                        OutlinedButton(
                            onClick = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Galeri")
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Nama Admin") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nip,
                    onValueChange = { nip = it },
                    label = { Text("NIP / ID Admin") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().length < 2) error = "Nama minimal 2 karakter."
                    else onSave(name.trim(), nip.trim(), photo)
                },
                enabled = !isBusy
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminNameCorrectionsScreen(
    requests: List<NameCorrectionRequest>,
    isBusy: Boolean,
    onReviewRequest: (request: NameCorrectionRequest, approved: Boolean, note: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var filterStatus by remember { mutableStateOf<NameCorrectionStatus?>(null) }
    var rejectingTarget by remember { mutableStateOf<NameCorrectionRequest?>(null) }
    var rejectNote by remember { mutableStateOf("") }

    val filtered = remember(requests, filterStatus) {
        requests.filter { filterStatus == null || it.statusEnum() == filterStatus }
            .sortedWith(
                compareBy<NameCorrectionRequest> { it.statusEnum() != NameCorrectionStatus.MENUNGGU }
                    .thenByDescending { it.createdAt?.seconds ?: 0L }
            )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
            }
            Column {
                Text("Perbaikan Nama Siswa", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Verifikasi dokumen KK / Akte sebelum mengubah nama akun siswa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val selectedStatusLabel = when (val st = filterStatus) {
            null -> "Semua (${requests.size})"
            else -> "${st.label} (${requests.count { it.statusEnum() == st }})"
        }
        CollapsibleFilterSection(
            title = "Filter Status Pengajuan",
            activeSummary = selectedStatusLabel,
            activeCount = if (filterStatus == null) 0 else 1,
            onReset = { filterStatus = null },
            testTag = "name_correction_filter_toggle"
        ) {
            val statusOptions = remember(requests) {
                listOf(DropdownOption<NameCorrectionStatus?>(null, "Semua (${requests.size})")) +
                    NameCorrectionStatus.entries.map { st ->
                        val cnt = requests.count { it.statusEnum() == st }
                        DropdownOption<NameCorrectionStatus?>(st, "${st.label} ($cnt)")
                    }
            }
            FilterDropdownField(
                label = "Filter Status Pengajuan",
                selectedLabel = selectedStatusLabel,
                options = statusOptions,
                selectedValue = filterStatus,
                onOptionSelected = { filterStatus = it },
                fieldTestTag = "name_correction_status_dropdown",
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (filtered.isEmpty()) {
            EmptyStateCard(
                title = "Belum Ada Pengajuan Perbaikan Nama",
                description = "Pengajuan perbaikan nama dari menu Profil Siswa akan langsung tampil di sini.",
                icon = Icons.Rounded.Person
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered, key = { it.id }) { req ->
                    val tone = when (req.statusEnum()) {
                        NameCorrectionStatus.DISETUJUI -> BadgeTone.SUCCESS
                        NameCorrectionStatus.DITOLAK -> BadgeTone.DANGER
                        NameCorrectionStatus.MENUNGGU -> BadgeTone.WARNING
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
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
                                        text = "${req.currentFullName} → ${req.requestedFullName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Kelas ${req.className} • NISN ${req.studentNisn.ifBlank { "-" }} • ${req.documentType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(req.statusEnum().label, tone)
                            }

                            if (req.documentPhotoBase64.isNotBlank()) {
                                Base64PhotoCard(
                                    base64 = req.documentPhotoBase64,
                                    contentDescription = "Lampiran ${req.documentType}",
                                    height = 180.dp
                                )
                            }

                            if (req.reviewNote.isNotBlank()) {
                                Text(
                                    text = "Catatan: ${req.reviewNote} (${req.reviewedByName})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (req.statusEnum() == NameCorrectionStatus.MENUNGGU) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            rejectingTarget = req
                                            rejectNote = ""
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Tolak")
                                    }
                                    Button(
                                        onClick = {
                                            onReviewRequest(req, true, "Sesuai dokumen ${req.documentType}")
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("approve_name_correction_${req.id}")
                                    ) {
                                        Icon(Icons.Rounded.Check, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Setujui Nama")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (rejectingTarget != null) {
        AlertDialog(
            onDismissRequest = { rejectingTarget = null },
            title = { Text("Tolak Perbaikan Nama?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ajuan perubahan nama ${rejectingTarget!!.currentFullName} → ${rejectingTarget!!.requestedFullName}.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = rejectNote,
                        onValueChange = { rejectNote = it },
                        label = { Text("Alasan penolakan (mis. Foto KK buram)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val t = rejectingTarget!!
                        rejectingTarget = null
                        onReviewRequest(t, false, rejectNote.ifBlank { "Dokumen belum sesuai, silakan unggah ulang." })
                    },
                    enabled = !isBusy
                ) { Text("Tolak") }
            },
            dismissButton = {
                TextButton(onClick = { rejectingTarget = null }) { Text("Batal") }
            }
        )
    }
}

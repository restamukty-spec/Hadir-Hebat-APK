package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.SchoolConfig
import com.example.ui.components.BadgeTone
import com.example.ui.components.StatusBadge
import com.example.util.TimeAndPrayerUtils
import java.util.Locale

private enum class G7TimePickerTarget(val label: String) {
    WAKE_START("Mulai Bangun Pagi"),
    WAKE_END("Batas Bangun Pagi"),
    EXERCISE_START("Mulai Berolahraga"),
    EXERCISE_END("Batas Berolahraga"),
    BREAKFAST_START("Mulai Sarapan"),
    BREAKFAST_END("Batas Sarapan"),
    LUNCH_START("Mulai Makan Siang"),
    LUNCH_END("Batas Makan Siang"),
    DINNER_START("Mulai Makan Malam"),
    DINNER_END("Batas Makan Malam"),
    STUDY_START("Mulai Gemar Belajar"),
    STUDY_END("Batas Gemar Belajar"),
    SLEEP_START("Mulai Tidur Cepat"),
    SLEEP_END("Batas Tidur Cepat")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminG7KaihSettingsDialog(
    initial: SchoolConfig,
    onDismiss: () -> Unit,
    onSave: (SchoolConfig) -> Unit
) {
    var wakeStart by remember { mutableStateOf(initial.wakeUpStartTime) }
    var wakeEnd by remember { mutableStateOf(initial.wakeUpEndTime) }
    var wakeLocked by remember { mutableStateOf(initial.wakeUpTimeLocked) }

    var exerciseFree by remember { mutableStateOf(initial.exerciseFreeTime) }
    var exerciseStart by remember { mutableStateOf(initial.exerciseStartTime) }
    var exerciseEnd by remember { mutableStateOf(initial.exerciseEndTime) }

    var mealLocked by remember { mutableStateOf(initial.mealTimeLocked) }
    var breakfastStart by remember { mutableStateOf(initial.breakfastStartTime) }
    var breakfastEnd by remember { mutableStateOf(initial.breakfastEndTime) }
    var lunchStart by remember { mutableStateOf(initial.lunchStartTime) }
    var lunchEnd by remember { mutableStateOf(initial.lunchEndTime) }
    var dinnerStart by remember { mutableStateOf(initial.dinnerStartTime) }
    var dinnerEnd by remember { mutableStateOf(initial.dinnerEndTime) }

    var studyLocked by remember { mutableStateOf(initial.studyTimeLocked) }
    var studyStart by remember { mutableStateOf(initial.studyStartTime) }
    var studyEnd by remember { mutableStateOf(initial.studyEndTime) }

    var communityPhotoRequired by remember { mutableStateOf(initial.communityPhotoRequired) }

    var sleepStart by remember { mutableStateOf(initial.sleepStartTime) }
    var sleepEnd by remember { mutableStateOf(initial.sleepEndTime) }
    var sleepLocked by remember { mutableStateOf(initial.sleepTimeLocked) }
    var g7NotificationsEnabled by remember { mutableStateOf(initial.g7NotificationsEnabled) }
    var healthyMenuSelectionEnabled by remember { mutableStateOf(initial.healthyMenuSelectionEnabled) }

    var activePicker by remember { mutableStateOf<G7TimePickerTarget?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pengaturan Kegiatan G7KAIH") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Semua pengaturan di sini langsung mengendalikan aturan waktu, kunci jadwal, dan kewajiban foto kegiatan G7KAIH di akun Siswa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SettingSectionHeader("Notifikasi & Alarm G7KAIH")
                SettingToggleRow(
                    title = "Notifikasi & Alarm Kegiatan Siswa",
                    subtitle = if (g7NotificationsEnabled) {
                        "Aktif: alarm & pengingat G7KAIH siswa aktif (hanya Admin, Wali Kelas & Guru BK yang dapat menonaktifkan)"
                    } else {
                        "Nonaktif: alarm & notifikasi G7KAIH di perangkat siswa dimatikan"
                    },
                    checked = g7NotificationsEnabled,
                    onCheckedChange = { g7NotificationsEnabled = it },
                    tag = "switch_g7_notifications_dialog"
                )
                HorizontalDivider()

                // 1. Bangun Pagi
                SettingSectionHeader("1. Bangun Pagi")
                SettingToggleRow(
                    title = "Penguncian Waktu Bangun Pagi",
                    subtitle = if (wakeLocked) "Terkunci: siswa hanya bisa mencatat dalam jam di bawah" else "Terbuka: siswa dapat mencatat kapan saja hari ini",
                    checked = wakeLocked,
                    onCheckedChange = { wakeLocked = it },
                    tag = "switch_g7_wakeup_lock"
                )
                TimeRangeRow(
                    startLabel = "Jam Mulai",
                    startValue = wakeStart,
                    onStartChange = { wakeStart = it; errorMessage = null },
                    onPickStart = { activePicker = G7TimePickerTarget.WAKE_START },
                    endLabel = "Jam Batas",
                    endValue = wakeEnd,
                    onEndChange = { wakeEnd = it; errorMessage = null },
                    onPickEnd = { activePicker = G7TimePickerTarget.WAKE_END }
                )

                HorizontalDivider()

                // 2. Berolahraga
                SettingSectionHeader("2. Berolahraga")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = exerciseFree,
                        onClick = { exerciseFree = true },
                        label = { Text("Waktu Bebas") },
                        modifier = Modifier.testTag("chip_g7_exercise_free")
                    )
                    FilterChip(
                        selected = !exerciseFree,
                        onClick = { exerciseFree = false },
                        label = { Text("Tentukan Jam") },
                        modifier = Modifier.testTag("chip_g7_exercise_scheduled")
                    )
                }
                if (!exerciseFree) {
                    TimeRangeRow(
                        startLabel = "Mulai Olahraga",
                        startValue = exerciseStart,
                        onStartChange = { exerciseStart = it; errorMessage = null },
                        onPickStart = { activePicker = G7TimePickerTarget.EXERCISE_START },
                        endLabel = "Batas Olahraga",
                        endValue = exerciseEnd,
                        onEndChange = { exerciseEnd = it; errorMessage = null },
                        onPickEnd = { activePicker = G7TimePickerTarget.EXERCISE_END }
                    )
                }

                HorizontalDivider()

                // 3. Makan Sehat
                SettingSectionHeader("3. Makan Sehat dan Bergizi")
                SettingToggleRow(
                    title = "Aktifkan Pilihan Menu Makan Sehat",
                    subtitle = if (healthyMenuSelectionEnabled) "Aktif: siswa dapat memilih menu bergizi dari daftar Admin atau mengetik Lainnya" else "Nonaktif: pilihan menu disembunyikan pada akun siswa",
                    checked = healthyMenuSelectionEnabled,
                    onCheckedChange = { healthyMenuSelectionEnabled = it },
                    tag = "switch_g7_healthy_menu_enabled"
                )
                SettingToggleRow(
                    title = "Kunci Waktu Makan Sehat",
                    subtitle = if (mealLocked) "Terkunci sesuai rentang Sarapan, Siang & Malam" else "Bebas: centang makan sehat terbuka sepanjang hari",
                    checked = mealLocked,
                    onCheckedChange = { mealLocked = it },
                    tag = "switch_g7_meal_lock"
                )
                Text("Sarapan Pagi", style = MaterialTheme.typography.labelMedium)
                TimeRangeRow(
                    startLabel = "Mulai",
                    startValue = breakfastStart,
                    onStartChange = { breakfastStart = it; errorMessage = null },
                    onPickStart = { activePicker = G7TimePickerTarget.BREAKFAST_START },
                    endLabel = "Batas",
                    endValue = breakfastEnd,
                    onEndChange = { breakfastEnd = it; errorMessage = null },
                    onPickEnd = { activePicker = G7TimePickerTarget.BREAKFAST_END }
                )
                Text("Makan Siang", style = MaterialTheme.typography.labelMedium)
                TimeRangeRow(
                    startLabel = "Mulai",
                    startValue = lunchStart,
                    onStartChange = { lunchStart = it; errorMessage = null },
                    onPickStart = { activePicker = G7TimePickerTarget.LUNCH_START },
                    endLabel = "Batas",
                    endValue = lunchEnd,
                    onEndChange = { lunchEnd = it; errorMessage = null },
                    onPickEnd = { activePicker = G7TimePickerTarget.LUNCH_END }
                )
                Text("Makan Malam", style = MaterialTheme.typography.labelMedium)
                TimeRangeRow(
                    startLabel = "Mulai",
                    startValue = dinnerStart,
                    onStartChange = { dinnerStart = it; errorMessage = null },
                    onPickStart = { activePicker = G7TimePickerTarget.DINNER_START },
                    endLabel = "Batas",
                    endValue = dinnerEnd,
                    onEndChange = { dinnerEnd = it; errorMessage = null },
                    onPickEnd = { activePicker = G7TimePickerTarget.DINNER_END }
                )

                HorizontalDivider()

                // 4. Gemar Belajar
                SettingSectionHeader("4. Gemar Belajar")
                SettingToggleRow(
                    title = "Kunci Waktu Gemar Belajar",
                    subtitle = if (studyLocked) "Terkunci sesuai jam belajar di bawah" else "Bebas tanpa penguncian jam",
                    checked = studyLocked,
                    onCheckedChange = { studyLocked = it },
                    tag = "switch_g7_study_lock"
                )
                TimeRangeRow(
                    startLabel = "Mulai Belajar",
                    startValue = studyStart,
                    onStartChange = { studyStart = it; errorMessage = null },
                    onPickStart = { activePicker = G7TimePickerTarget.STUDY_START },
                    endLabel = "Batas Belajar",
                    endValue = studyEnd,
                    onEndChange = { studyEnd = it; errorMessage = null },
                    onPickEnd = { activePicker = G7TimePickerTarget.STUDY_END }
                )

                HorizontalDivider()

                // 5. Bermasyarakat
                SettingSectionHeader("5. Bermasyarakat")
                SettingToggleRow(
                    title = "Wajib Mengirim Foto Kegiatan",
                    subtitle = if (communityPhotoRequired) "Wajib melampirkan foto kegiatan bermasyarakat" else "Foto opsional (siswa bisa mencatat tanpa foto)",
                    checked = communityPhotoRequired,
                    onCheckedChange = { communityPhotoRequired = it },
                    tag = "switch_g7_community_photo"
                )

                HorizontalDivider()

                // 6. Tidur Cepat
                SettingSectionHeader("6. Tidur Cepat")
                SettingToggleRow(
                    title = "Kunci Waktu Tidur Cepat",
                    subtitle = if (sleepLocked) "Terkunci sesuai rentang jam tidur di bawah" else "Terbuka tanpa penguncian jam",
                    checked = sleepLocked,
                    onCheckedChange = { sleepLocked = it },
                    tag = "switch_g7_sleep_lock"
                )
                TimeRangeRow(
                    startLabel = "Mulai Tidur",
                    startValue = sleepStart,
                    onStartChange = { sleepStart = it; errorMessage = null },
                    onPickStart = { activePicker = G7TimePickerTarget.SLEEP_START },
                    endLabel = "Batas Tidur",
                    endValue = sleepEnd,
                    onEndChange = { sleepEnd = it; errorMessage = null },
                    onPickEnd = { activePicker = G7TimePickerTarget.SLEEP_END }
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    fun validRange(startRaw: String, endRaw: String, label: String): Pair<String, String>? {
                        val s = TimeAndPrayerUtils.normalizeTimeHhMm(startRaw)
                        val e = TimeAndPrayerUtils.normalizeTimeHhMm(endRaw)
                        if (s == null || e == null) {
                            errorMessage = "Format jam $label harus JJ:MM (contoh 05:30)."
                            return null
                        }
                        val sm = TimeAndPrayerUtils.toMinutesOfDay(s) ?: 0
                        val em = TimeAndPrayerUtils.toMinutesOfDay(e) ?: 0
                        if (em < sm) {
                            errorMessage = "Jam batas $label tidak boleh lebih awal dari jam mulai."
                            return null
                        }
                        return s to e
                    }

                    val wakePair = validRange(wakeStart, wakeEnd, "Bangun Pagi") ?: return@Button
                    val exPair = validRange(exerciseStart, exerciseEnd, "Berolahraga") ?: return@Button
                    val brkPair = validRange(breakfastStart, breakfastEnd, "Sarapan") ?: return@Button
                    val lunPair = validRange(lunchStart, lunchEnd, "Makan Siang") ?: return@Button
                    val dinPair = validRange(dinnerStart, dinnerEnd, "Makan Malam") ?: return@Button
                    val stuPair = validRange(studyStart, studyEnd, "Gemar Belajar") ?: return@Button
                    val slpPair = validRange(sleepStart, sleepEnd, "Tidur Cepat") ?: return@Button

                    onSave(
                        initial.copy(
                            wakeUpStartTime = wakePair.first,
                            wakeUpEndTime = wakePair.second,
                            wakeUpTimeLocked = wakeLocked,
                            exerciseFreeTime = exerciseFree,
                            exerciseStartTime = exPair.first,
                            exerciseEndTime = exPair.second,
                            mealTimeLocked = mealLocked,
                            breakfastStartTime = brkPair.first,
                            breakfastEndTime = brkPair.second,
                            lunchStartTime = lunPair.first,
                            lunchEndTime = lunPair.second,
                            dinnerStartTime = dinPair.first,
                            dinnerEndTime = dinPair.second,
                            studyTimeLocked = studyLocked,
                            studyStartTime = stuPair.first,
                            studyEndTime = stuPair.second,
                            communityPhotoRequired = communityPhotoRequired,
                            sleepStartTime = slpPair.first,
                            sleepEndTime = slpPair.second,
                            sleepTimeLocked = sleepLocked,
                            g7NotificationsEnabled = g7NotificationsEnabled,
                            healthyMenuSelectionEnabled = healthyMenuSelectionEnabled
                        )
                    )
                },
                modifier = Modifier.testTag("save_g7kaih_settings_button")
            ) {
                Text("Simpan Pengaturan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    val target = activePicker
    if (target != null) {
        val raw = when (target) {
            G7TimePickerTarget.WAKE_START -> wakeStart
            G7TimePickerTarget.WAKE_END -> wakeEnd
            G7TimePickerTarget.EXERCISE_START -> exerciseStart
            G7TimePickerTarget.EXERCISE_END -> exerciseEnd
            G7TimePickerTarget.BREAKFAST_START -> breakfastStart
            G7TimePickerTarget.BREAKFAST_END -> breakfastEnd
            G7TimePickerTarget.LUNCH_START -> lunchStart
            G7TimePickerTarget.LUNCH_END -> lunchEnd
            G7TimePickerTarget.DINNER_START -> dinnerStart
            G7TimePickerTarget.DINNER_END -> dinnerEnd
            G7TimePickerTarget.STUDY_START -> studyStart
            G7TimePickerTarget.STUDY_END -> studyEnd
            G7TimePickerTarget.SLEEP_START -> sleepStart
            G7TimePickerTarget.SLEEP_END -> sleepEnd
        }
        val mins = TimeAndPrayerUtils.toMinutesOfDay(TimeAndPrayerUtils.normalizeTimeHhMm(raw) ?: "06:00") ?: 360
        val pickerState = rememberTimePickerState(initialHour = mins / 60, initialMinute = mins % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { activePicker = null },
            title = { Text("${target.label} (WIB)") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(onClick = {
                    val formatted = "%02d:%02d".format(Locale.US, pickerState.hour, pickerState.minute)
                    when (target) {
                        G7TimePickerTarget.WAKE_START -> wakeStart = formatted
                        G7TimePickerTarget.WAKE_END -> wakeEnd = formatted
                        G7TimePickerTarget.EXERCISE_START -> exerciseStart = formatted
                        G7TimePickerTarget.EXERCISE_END -> exerciseEnd = formatted
                        G7TimePickerTarget.BREAKFAST_START -> breakfastStart = formatted
                        G7TimePickerTarget.BREAKFAST_END -> breakfastEnd = formatted
                        G7TimePickerTarget.LUNCH_START -> lunchStart = formatted
                        G7TimePickerTarget.LUNCH_END -> lunchEnd = formatted
                        G7TimePickerTarget.DINNER_START -> dinnerStart = formatted
                        G7TimePickerTarget.DINNER_END -> dinnerEnd = formatted
                        G7TimePickerTarget.STUDY_START -> studyStart = formatted
                        G7TimePickerTarget.STUDY_END -> studyEnd = formatted
                        G7TimePickerTarget.SLEEP_START -> sleepStart = formatted
                        G7TimePickerTarget.SLEEP_END -> sleepEnd = formatted
                    }
                    errorMessage = null
                    activePicker = null
                }) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { activePicker = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun SettingSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun TimeRangeRow(
    startLabel: String,
    startValue: String,
    onStartChange: (String) -> Unit,
    onPickStart: () -> Unit,
    endLabel: String,
    endValue: String,
    onEndChange: (String) -> Unit,
    onPickEnd: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = startValue,
            onValueChange = onStartChange,
            label = { Text(startLabel) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = onPickStart) {
                    Icon(Icons.Rounded.Schedule, contentDescription = "Pilih $startLabel")
                }
            },
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = endValue,
            onValueChange = onEndChange,
            label = { Text(endLabel) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = onPickEnd) {
                    Icon(Icons.Rounded.Schedule, contentDescription = "Pilih $endLabel")
                }
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun AdminHealthyMenuSettingsDialog(
    initial: SchoolConfig,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (SchoolConfig) -> Unit
) {
    var menuEnabled by remember(initial.healthyMenuSelectionEnabled) {
        mutableStateOf(initial.healthyMenuSelectionEnabled)
    }
    val menus = remember(initial.healthyMealMenuOptions) {
        mutableStateListOf<String>().apply {
            addAll(TimeAndPrayerUtils.effectiveHealthyMealMenus(initial))
        }
    }
    var newMenuInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Restaurant, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Menu Makan Sehat & Bergizi")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Kelola daftar menu makanan sehat & bergizi yang tampil di G7KAIH akun Siswa, serta tombol aktif/nonaktif fitur pilihan menu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = if (menuEnabled) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Aktifkan Pilihan Menu",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (menuEnabled) {
                                    "Siswa memilih dari daftar menu di bawah atau ketik Lainnya."
                                } else {
                                    "Pilihan menu disembunyikan pada G7KAIH akun Siswa."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = menuEnabled,
                            onCheckedChange = {
                                menuEnabled = it
                                errorMessage = null
                            },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("dialog_healthy_menu_switch")
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Tambah Menu Makanan Baru",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newMenuInput,
                        onValueChange = {
                            if (it.length <= 120) newMenuInput = it
                            errorMessage = null
                        },
                        label = { Text("Nama Menu Bergizi") },
                        placeholder = { Text("Mis. Nasi + Ikan + Bayam + Jeruk") },
                        singleLine = true,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_add_healthy_menu_input")
                    )
                    Button(
                        onClick = {
                            val candidate = newMenuInput.trim().take(120)
                            when {
                                candidate.length < 3 -> {
                                    errorMessage = "Nama menu minimal 3 karakter."
                                }
                                menus.size >= 40 -> {
                                    errorMessage = "Maksimal 40 pilihan menu."
                                }
                                menus.any { it.equals(candidate, ignoreCase = true) } -> {
                                    errorMessage = "Menu '$candidate' sudah ada dalam daftar."
                                }
                                else -> {
                                    menus.add(0, candidate)
                                    newMenuInput = ""
                                    errorMessage = null
                                }
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("admin_add_healthy_menu_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tambah menu", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tambah")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Daftar Menu Aktif",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        StatusBadge("${menus.size}/40", BadgeTone.PRIMARY)
                    }
                    TextButton(
                        onClick = {
                            menus.clear()
                            menus.addAll(TimeAndPrayerUtils.HEALTHY_MEAL_MENU_OPTIONS)
                            errorMessage = null
                        },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("admin_restore_default_menus_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Menu Bawaan")
                    }
                }

                if (menus.isEmpty()) {
                    Text(
                        text = "Daftar menu kosong. Tambahkan minimal 1 menu atau tekan 'Menu Bawaan'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        menus.forEachIndexed { index, menu ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${index + 1}. $menu",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            menus.removeAt(index)
                                            errorMessage = null
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("admin_remove_healthy_menu_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Hapus menu $menu",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sanitized = menus.map { it.trim().take(120) }
                        .filter { it.isNotBlank() }
                        .distinctBy { it.lowercase() }
                        .take(40)
                    if (menuEnabled && sanitized.isEmpty()) {
                        errorMessage = "Tambahkan minimal 1 menu atau tekan 'Menu Bawaan' sebelum mengaktifkan fitur."
                        return@Button
                    }
                    onSave(
                        initial.copy(
                            healthyMenuSelectionEnabled = menuEnabled,
                            healthyMealMenuOptions = sanitized
                        )
                    )
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("save_healthy_menu_settings_button")
            ) {
                Text("Simpan Menu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

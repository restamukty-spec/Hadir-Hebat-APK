package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.SchoolConfig
import com.example.util.TimeAndPrayerUtils
import java.util.Locale

private enum class AttendanceTimePickerTarget(val label: String) {
    CHECK_IN_START("Mulai Presensi Datang"),
    CHECK_IN_END("Batas Tepat Waktu Datang"),
    CHECK_OUT_START("Mulai Presensi Pulang"),
    CHECK_OUT_END("Batas Akhir Presensi Pulang")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAttendanceTimeSettingsDialog(
    initial: SchoolConfig,
    onDismiss: () -> Unit,
    onSave: (SchoolConfig) -> Unit
) {
    var checkInStart by remember { mutableStateOf(initial.attendanceCheckInStartTime) }
    var checkInEnd by remember { mutableStateOf(initial.attendanceCheckInEndTime) }
    var checkOutStart by remember { mutableStateOf(initial.attendanceCheckOutStartTime) }
    var checkOutEnd by remember { mutableStateOf(initial.attendanceCheckOutEndTime) }
    var timeLocked by remember { mutableStateOf(initial.attendanceTimeLocked) }

    var activePicker by remember { mutableStateOf<AttendanceTimePickerTarget?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pengaturan Waktu Presensi") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Atur jam operasional presensi kehadiran datang dan pulang siswa (WIB). Pengaturan ini berlaku langsung pada pemindai wajah dan QR / Kode Balok.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kunci Jam Presensi Datang & Pulang",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (timeLocked) {
                                "Terkunci: pemindaian di luar jam datang atau pulang akan ditolak"
                            } else {
                                "Fleksibel: pemindaian tetap diterima dan otomatis ditandai Tepat Waktu / Terlambat"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = timeLocked,
                        onCheckedChange = { timeLocked = it },
                        modifier = Modifier.testTag("switch_attendance_time_lock")
                    )
                }

                HorizontalDivider()

                Text(
                    text = "1. Waktu Presensi Datang",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Rentang jam kedatangan tepat waktu. Siswa yang hadir setelah jam batas akan dicatat Terlambat (atau ditolak bila terkunci).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AttendanceTimeRangeFields(
                    startLabel = "Jam Mulai",
                    startValue = checkInStart,
                    onStartChange = { checkInStart = it; errorMessage = null },
                    onPickStart = { activePicker = AttendanceTimePickerTarget.CHECK_IN_START },
                    startTag = "input_checkin_start_time",
                    endLabel = "Batas Tepat",
                    endValue = checkInEnd,
                    onEndChange = { checkInEnd = it; errorMessage = null },
                    onPickEnd = { activePicker = AttendanceTimePickerTarget.CHECK_IN_END },
                    endTag = "input_checkin_end_time"
                )

                HorizontalDivider()

                Text(
                    text = "2. Waktu Presensi Pulang",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Rentang jam pemindaian kepulangan siswa setelah kegiatan belajar selesai.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AttendanceTimeRangeFields(
                    startLabel = "Jam Mulai",
                    startValue = checkOutStart,
                    onStartChange = { checkOutStart = it; errorMessage = null },
                    onPickStart = { activePicker = AttendanceTimePickerTarget.CHECK_OUT_START },
                    startTag = "input_checkout_start_time",
                    endLabel = "Jam Tutup",
                    endValue = checkOutEnd,
                    onEndChange = { checkOutEnd = it; errorMessage = null },
                    onPickEnd = { activePicker = AttendanceTimePickerTarget.CHECK_OUT_END },
                    endTag = "input_checkout_end_time"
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
                    fun validateRange(startRaw: String, endRaw: String, label: String): Pair<String, String>? {
                        val s = TimeAndPrayerUtils.normalizeTimeHhMm(startRaw)
                        val e = TimeAndPrayerUtils.normalizeTimeHhMm(endRaw)
                        if (s == null || e == null) {
                            errorMessage = "Format jam $label harus JJ:MM (contoh 06:00)."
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

                    val inPair = validateRange(checkInStart, checkInEnd, "Presensi Datang") ?: return@Button
                    val outPair = validateRange(checkOutStart, checkOutEnd, "Presensi Pulang") ?: return@Button

                    onSave(
                        initial.copy(
                            attendanceCheckInStartTime = inPair.first,
                            attendanceCheckInEndTime = inPair.second,
                            attendanceCheckOutStartTime = outPair.first,
                            attendanceCheckOutEndTime = outPair.second,
                            attendanceTimeLocked = timeLocked
                        )
                    )
                },
                modifier = Modifier.testTag("save_attendance_time_settings_button")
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
            AttendanceTimePickerTarget.CHECK_IN_START -> checkInStart
            AttendanceTimePickerTarget.CHECK_IN_END -> checkInEnd
            AttendanceTimePickerTarget.CHECK_OUT_START -> checkOutStart
            AttendanceTimePickerTarget.CHECK_OUT_END -> checkOutEnd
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
                        AttendanceTimePickerTarget.CHECK_IN_START -> checkInStart = formatted
                        AttendanceTimePickerTarget.CHECK_IN_END -> checkInEnd = formatted
                        AttendanceTimePickerTarget.CHECK_OUT_START -> checkOutStart = formatted
                        AttendanceTimePickerTarget.CHECK_OUT_END -> checkOutEnd = formatted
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
private fun AttendanceTimeRangeFields(
    startLabel: String,
    startValue: String,
    onStartChange: (String) -> Unit,
    onPickStart: () -> Unit,
    startTag: String,
    endLabel: String,
    endValue: String,
    onEndChange: (String) -> Unit,
    onPickEnd: () -> Unit,
    endTag: String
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
            modifier = Modifier.weight(1f).testTag(startTag)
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
            modifier = Modifier.weight(1f).testTag(endTag)
        )
    }
}

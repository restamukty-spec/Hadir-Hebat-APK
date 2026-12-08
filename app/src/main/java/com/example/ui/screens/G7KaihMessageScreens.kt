package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.model.G7KaihLog
import com.example.data.model.G7KaihMessage
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.ui.components.BadgeTone
import com.example.ui.components.ClassFilterBar
import com.example.ui.components.CollapsibleFilterSection
import com.example.ui.components.DropdownOption
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterDropdownField
import com.example.ui.components.StatusBadge
import com.example.util.G7KaihMessageHelper
import com.example.util.StudentG7PendingSummary
import com.example.util.TimeAndPrayerUtils

private enum class StaffMessageTab {
    BELUM_LENGKAP,
    RIWAYAT_PESAN
}

private enum class ComposerTargetMode {
    SINGLE,
    BROADCAST
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun G7KaihStaffMessagesScreen(
    role: UserRole,
    students: List<UserAccount>,
    logs: List<G7KaihLog>,
    messages: List<G7KaihMessage>,
    schoolConfig: SchoolConfig?,
    assignedClassFilter: String? = null,
    isBusy: Boolean,
    onSendMessages: (
        targets: List<UserAccount>,
        title: String,
        bodyTemplate: String,
        pendingHabitsByEmail: Map<String, List<String>>,
        onDone: () -> Unit
    ) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val today = remember { TimeAndPrayerUtils.todayDateKeyWib() }
    val nowWib = remember { TimeAndPrayerUtils.currentTimeWib() }
    var activeTab by remember { mutableStateOf(StaffMessageTab.BELUM_LENGKAP) }
    var selectedClass by remember(assignedClassFilter) { mutableStateOf(assignedClassFilter ?: "") }
    var onlyZeroLogged by remember { mutableStateOf(false) }

    var composerMode by remember { mutableStateOf<ComposerTargetMode?>(null) }
    var singleTarget by remember { mutableStateOf<StudentG7PendingSummary?>(null) }
    var draftTitle by remember { mutableStateOf("") }
    var draftBody by remember { mutableStateOf("") }

    val scopedStudents = remember(students, assignedClassFilter) {
        students.filter { it.role == UserRole.SISWA.name && it.active }
            .filter { assignedClassFilter.isNullOrBlank() || it.className.equals(assignedClassFilter, ignoreCase = true) }
    }
    val availableClasses = remember(scopedStudents) {
        scopedStudents.map { it.className.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val effectiveClass = assignedClassFilter?.takeIf { it.isNotBlank() } ?: selectedClass

    val incompleteSummaries = remember(scopedStudents, logs, schoolConfig, today, nowWib, effectiveClass) {
        G7KaihMessageHelper.computeIncompleteStudents(
            students = scopedStudents,
            logs = logs,
            config = schoolConfig,
            dateKey = today,
            nowWib = nowWib,
            classFilter = effectiveClass
        )
    }
    val displayedIncomplete = remember(incompleteSummaries, onlyZeroLogged) {
        if (onlyZeroLogged) incompleteSummaries.filter { it.hasNotLoggedAny }
        else incompleteSummaries
    }

    val scopedSentMessages = remember(messages, effectiveClass) {
        messages.filter { msg ->
            effectiveClass.isBlank() || msg.className.equals(effectiveClass, ignoreCase = true)
        }.sortedByDescending { (it.createdAt?.seconds ?: 0L) }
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
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (role == UserRole.WALI_KELAS) "Pesan Pengingat Kelas ${assignedClassFilter ?: ""}"
                    else "Pesan Pengingat G7KAIH",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "${TimeAndPrayerUtils.formatReadableDate(today)} • ${incompleteSummaries.size} siswa belum lengkap hari ini",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val activeMsgFilterCount = listOf(
            assignedClassFilter.isNullOrBlank() && selectedClass.isNotBlank(),
            activeTab != StaffMessageTab.BELUM_LENGKAP,
            activeTab == StaffMessageTab.BELUM_LENGKAP && onlyZeroLogged
        ).count { it }
        val msgTabLabel = if (activeTab == StaffMessageTab.BELUM_LENGKAP) {
            "Perlu Diingatkan (${incompleteSummaries.size})"
        } else {
            "Pesan Terkirim (${scopedSentMessages.size})"
        }
        val msgFilterSummary = buildString {
            append(msgTabLabel)
            if (assignedClassFilter.isNullOrBlank() && selectedClass.isNotBlank()) {
                append(" • Kelas $selectedClass")
            }
            if (activeTab == StaffMessageTab.BELUM_LENGKAP && onlyZeroLogged) {
                append(" • Belum Isi Sama Sekali")
            }
        }

        CollapsibleFilterSection(
            title = "Filter Pesan Pengingat",
            activeSummary = msgFilterSummary,
            activeCount = activeMsgFilterCount,
            onReset = {
                if (assignedClassFilter.isNullOrBlank()) selectedClass = ""
                activeTab = StaffMessageTab.BELUM_LENGKAP
                onlyZeroLogged = false
            },
            testTag = "staff_msg_filter_toggle"
        ) {
            if (assignedClassFilter.isNullOrBlank() && availableClasses.isNotEmpty()) {
                ClassFilterBar(
                    selectedClass = selectedClass,
                    availableClasses = availableClasses,
                    onClassSelected = { selectedClass = it },
                    testTagPrefix = "msg_class"
                )
            }

            val msgTabOptions = listOf(
                DropdownOption(StaffMessageTab.BELUM_LENGKAP, "Perlu Diingatkan (${incompleteSummaries.size})"),
                DropdownOption(StaffMessageTab.RIWAYAT_PESAN, "Pesan Terkirim (${scopedSentMessages.size})")
            )
            FilterDropdownField(
                label = "Filter Tampilan Pesan",
                selectedLabel = msgTabLabel,
                options = msgTabOptions,
                selectedValue = activeTab,
                onOptionSelected = { activeTab = it },
                leadingIcon = Icons.Rounded.NotificationsActive,
                fieldTestTag = "staff_msg_tab_dropdown",
                modifier = Modifier.fillMaxWidth()
            )

            if (activeTab == StaffMessageTab.BELUM_LENGKAP && incompleteSummaries.isNotEmpty()) {
                val zeroCount = incompleteSummaries.count { it.hasNotLoggedAny }
                val conditionOptions = listOf(
                    DropdownOption(false, "Semua Belum Lengkap (${incompleteSummaries.size})"),
                    DropdownOption(true, "Belum Isi Sama Sekali ($zeroCount)")
                )
                FilterDropdownField(
                    label = "Filter Kondisi Siswa",
                    selectedLabel = if (onlyZeroLogged) {
                        "Belum Isi Sama Sekali ($zeroCount)"
                    } else {
                        "Semua Belum Lengkap (${incompleteSummaries.size})"
                    },
                    options = conditionOptions,
                    selectedValue = onlyZeroLogged,
                    onOptionSelected = { onlyZeroLogged = it },
                    fieldTestTag = "staff_msg_zero_filter_dropdown",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (activeTab == StaffMessageTab.BELUM_LENGKAP) {
            if (incompleteSummaries.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Ingatkan Massal (${displayedIncomplete.size} Siswa)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Kirim pesan pengingat G7KAIH langsung ke akun siswa terpilih.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                singleTarget = null
                                composerMode = ComposerTargetMode.BROADCAST
                                draftTitle = G7KaihMessageHelper.buildDefaultReminderTitle(isBroadcast = true)
                                draftBody = G7KaihMessageHelper.buildDefaultBroadcastBody()
                            },
                            enabled = !isBusy && displayedIncomplete.isNotEmpty(),
                            modifier = Modifier.testTag("broadcast_g7_reminder_button")
                        ) {
                            Icon(Icons.Rounded.Campaign, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Kirim Semua")
                        }
                    }
                }
            }

            if (displayedIncomplete.isEmpty()) {
                EmptyStateCard(
                    title = "Semua Siswa Sudah Lengkap!",
                    description = "Tidak ada siswa yang belum melaksanakan kegiatan G7KAIH pada filter ini hari ini.",
                    icon = Icons.Rounded.CheckCircle
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(displayedIncomplete, key = { it.student.id.ifBlank { it.student.email } }) { item ->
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
                                        Text(
                                            text = item.student.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Kelas ${item.student.className} • ${item.student.religion}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadge(
                                        text = "${item.completedCount}/7 Selesai",
                                        tone = if (item.hasNotLoggedAny) BadgeTone.DANGER else BadgeTone.WARNING
                                    )
                                }

                                if (item.overdueHabitNames.isNotEmpty()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Melewati batas jam: ${item.overdueHabitNames.joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "Belum lengkap: ${item.missingHabitNames.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            singleTarget = item
                                            composerMode = ComposerTargetMode.SINGLE
                                            draftTitle = G7KaihMessageHelper.buildDefaultReminderTitle(isBroadcast = false)
                                            draftBody = G7KaihMessageHelper.buildDefaultReminderBody(item)
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("send_g7_message_button_${item.student.id}")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Kirim Pesan")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (scopedSentMessages.isEmpty()) {
                EmptyStateCard(
                    title = "Belum Ada Pesan Terkirim",
                    description = "Pesan pengingat G7KAIH yang dikirim ke siswa akan tampil di sini beserta status dibacanya.",
                    icon = Icons.Rounded.MailOutline
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(scopedSentMessages, key = { it.id }) { msg ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp)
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
                                        Text(
                                            text = "Kepada: ${msg.studentName} (${msg.className})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${TimeAndPrayerUtils.formatReadableDate(msg.dateKey)} • Oleh ${msg.senderName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadge(
                                        text = if (msg.readByStudent) "Dibaca ${msg.readAtTimeWib}" else "Belum Dibaca",
                                        tone = if (msg.readByStudent) BadgeTone.SUCCESS else BadgeTone.WARNING
                                    )
                                }
                                HorizontalDivider()
                                Text(msg.title, style = MaterialTheme.typography.labelLarge)
                                Text(msg.body, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (composerMode != null) {
        val targetList = remember(composerMode, singleTarget, displayedIncomplete) {
            if (composerMode == ComposerTargetMode.SINGLE) {
                listOfNotNull(singleTarget)
            } else {
                displayedIncomplete
            }
        }
        AlertDialog(
            onDismissRequest = { if (!isBusy) composerMode = null },
            title = {
                Text(
                    if (composerMode == ComposerTargetMode.SINGLE) {
                        "Kirim Pengingat ke ${singleTarget?.student?.fullName.orEmpty()}"
                    } else {
                        "Kirim Pengingat Massal (${targetList.size} Siswa)"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (composerMode == ComposerTargetMode.SINGLE && singleTarget != null) {
                        Text(
                            text = "Kelas ${singleTarget!!.student.className} • Progres ${singleTarget!!.completedCount}/7",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = "Setiap siswa akan menerima pesan personal beserta daftar kegiatan G7KAIH yang belum lengkap.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text("Judul Pesan") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("g7_msg_title_input")
                    )
                    OutlinedTextField(
                        value = draftBody,
                        onValueChange = { draftBody = it },
                        label = { Text("Isi Pesan Pengingat") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("g7_msg_body_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val accountsToSend = targetList.map { it.student }
                        val habitsMap = targetList.associate {
                            it.student.email.trim().lowercase() to it.missingHabitNames
                        }
                        onSendMessages(accountsToSend, draftTitle, draftBody, habitsMap) {
                            composerMode = null
                            singleTarget = null
                        }
                    },
                    enabled = !isBusy && draftTitle.trim().length >= 2 && draftBody.trim().length >= 3 && targetList.isNotEmpty(),
                    modifier = Modifier.testTag("confirm_send_g7_message_button")
                ) {
                    Text(if (isBusy) "Mengirim..." else "Kirim Pesan")
                }
            },
            dismissButton = {
                TextButton(onClick = { composerMode = null }, enabled = !isBusy) {
                    Text("Batal")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentMessagesScreen(
    student: UserAccount,
    messages: List<G7KaihMessage>,
    onMarkRead: (G7KaihMessage) -> Unit,
    onOpenG7Kaih: () -> Unit
) {
    val myMessages = remember(messages, student.email) {
        messages.filter { it.studentEmail.equals(student.email, ignoreCase = true) }
            .sortedByDescending { (it.createdAt?.seconds ?: 0L) }
    }
    val unreadCount = remember(myMessages) { myMessages.count { !it.readByStudent } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Pesan Pengingat G7KAIH", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = if (unreadCount > 0) "$unreadCount pesan belum dibaca dari guru" else "Semua pesan pengingat sudah dibaca",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (unreadCount > 0) {
                StatusBadge("$unreadCount Baru", BadgeTone.WARNING)
            }
        }

        if (myMessages.isEmpty()) {
            EmptyStateCard(
                title = "Belum Ada Pesan Pengingat",
                description = "Pesan pengingat dari Wali Kelas, Guru BK, atau Admin terkait kegiatan G7KAIH akan muncul di sini.",
                icon = Icons.Rounded.MailOutline
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(myMessages, key = { it.id }) { msg ->
                    val unread = !msg.readByStudent
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (unread) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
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
                                    Text(
                                        text = msg.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${msg.senderRoleEnum().label}: ${msg.senderName} • ${TimeAndPrayerUtils.formatReadableDate(msg.dateKey)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(
                                    text = if (unread) "Belum Dibaca" else "Dibaca",
                                    tone = if (unread) BadgeTone.WARNING else BadgeTone.SUCCESS
                                )
                            }

                            Text(msg.body, style = MaterialTheme.typography.bodyMedium)

                            if (msg.pendingHabits.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    msg.pendingHabits.forEach { habit ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Schedule,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = habit,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (unread) {
                                    OutlinedButton(
                                        onClick = { onMarkRead(msg) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("mark_read_msg_button_${msg.id}")
                                    ) {
                                        Icon(Icons.Rounded.DoneAll, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Tandai Dibaca")
                                    }
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.MarkEmailRead,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (msg.readAtTimeWib.isNotBlank()) "Dibaca pukul ${msg.readAtTimeWib} WIB" else "Sudah dibaca",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (unread) onMarkRead(msg)
                                        onOpenG7Kaih()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("open_g7_from_msg_button_${msg.id}")
                                ) {
                                    Icon(Icons.Rounded.WbSunny, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Isi G7KAIH")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

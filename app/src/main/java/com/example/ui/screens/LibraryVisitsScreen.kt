package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.ui.components.BadgeTone
import com.example.ui.components.CollapsibleFilterSection
import com.example.ui.components.DropdownOption
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterDropdownField
import com.example.ui.components.StatusBadge
import com.example.util.TimeAndPrayerUtils

private enum class VisitStatusFilter(val label: String) {
    ALL("Semua Siswa"),
    NOT_VISITED("Belum Berkunjung Hari Ini"),
    VISITED("Sudah Berkunjung Hari Ini")
}

@Composable
fun LibraryStudentVisitsScreen(
    accounts: List<UserAccount>,
    todayG7Logs: List<G7KaihLog>,
    isBusy: Boolean,
    onRecordVisit: (UserAccount) -> Unit
) {
    val todayKey = remember { TimeAndPrayerUtils.todayDateKeyWib() }
    var search by remember { mutableStateOf("") }
    var classFilter by remember { mutableStateOf("") }
    var visitFilter by remember { mutableStateOf(VisitStatusFilter.ALL) }

    val activeStudents = remember(accounts) {
        accounts.filter { it.role == UserRole.SISWA.name && it.active }
            .sortedWith(compareBy<UserAccount> { it.className }.thenBy { it.fullName.lowercase() })
    }

    val todayLogByStudentId = remember(todayG7Logs, todayKey) {
        todayG7Logs
            .filter { it.dateKey == todayKey }
            .associateBy { it.studentAccountId }
    }
    val todayLogByStudentEmail = remember(todayG7Logs, todayKey) {
        todayG7Logs
            .filter { it.dateKey == todayKey && it.studentEmail.isNotBlank() }
            .associateBy { it.studentEmail.trim().lowercase() }
    }

    fun findTodayLog(student: UserAccount): G7KaihLog? =
        todayLogByStudentId[student.id] ?: todayLogByStudentEmail[student.email.trim().lowercase()]

    val availableClasses = remember(activeStudents) {
        activeStudents.map { it.className.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val visitedTodayCount = remember(activeStudents, todayG7Logs, todayKey) {
        activeStudents.count { findTodayLog(it)?.libraryVisitDone == true }
    }

    val filteredStudents = remember(activeStudents, todayG7Logs, todayKey, search, classFilter, visitFilter) {
        val q = search.trim()
        activeStudents.filter { student ->
            val log = findTodayLog(student)
            val visited = log?.libraryVisitDone == true
            val matchStatus = when (visitFilter) {
                VisitStatusFilter.ALL -> true
                VisitStatusFilter.NOT_VISITED -> !visited
                VisitStatusFilter.VISITED -> visited
            }
            val matchClass = classFilter.isBlank() || student.className.equals(classFilter, ignoreCase = true)
            val matchSearch = q.isBlank() ||
                student.fullName.contains(q, ignoreCase = true) ||
                student.identityNumber.contains(q, ignoreCase = true) ||
                student.className.contains(q, ignoreCase = true)
            matchStatus && matchClass && matchSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Kunjungan Perpustakaan Siswa",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "${activeStudents.size} siswa aktif • $visitedTodayCount berkunjung hari ini (${TimeAndPrayerUtils.formatReadableDate(todayKey)})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("library_visit_info_banner")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.HowToReg,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Daftar Nama & NISN diambil langsung dari akun siswa Admin. Ketuk tombol Berkunjung untuk mencatat kunjungan langsung ke kegiatan Gemar Belajar G7KAIH (tanpa foto).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        val activeCount = (if (search.isNotBlank()) 1 else 0) +
            (if (classFilter.isNotBlank()) 1 else 0) +
            (if (visitFilter != VisitStatusFilter.ALL) 1 else 0)
        val filterSummary = listOfNotNull(
            if (visitFilter != VisitStatusFilter.ALL) visitFilter.label else null,
            if (classFilter.isNotBlank()) "Kelas $classFilter" else null,
            if (search.isNotBlank()) "\"${search.trim()}\"" else null
        ).joinToString(" • ")

        CollapsibleFilterSection(
            title = "Cari & Filter Siswa",
            activeSummary = filterSummary,
            activeCount = activeCount,
            onReset = {
                search = ""
                classFilter = ""
                visitFilter = VisitStatusFilter.ALL
            },
            testTag = "library_visits_filter_toggle"
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Cari Nama Siswa atau NISN") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_visit_search_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterDropdownField(
                    label = "Status Kunjungan",
                    selectedLabel = visitFilter.label,
                    options = VisitStatusFilter.entries.map { DropdownOption(it, it.label) },
                    selectedValue = visitFilter,
                    onOptionSelected = { visitFilter = it },
                    fieldTestTag = "library_visit_status_dropdown",
                    modifier = Modifier.weight(1f)
                )

                if (availableClasses.isNotEmpty()) {
                    FilterDropdownField(
                        label = "Filter Kelas",
                        selectedLabel = if (classFilter.isBlank()) "Semua Kelas" else "Kelas $classFilter",
                        options = listOf(DropdownOption("", "Semua Kelas")) +
                            availableClasses.map { DropdownOption(it, "Kelas $it") },
                        selectedValue = classFilter,
                        onOptionSelected = { classFilter = it },
                        fieldTestTag = "library_visit_class_dropdown",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (filteredStudents.isEmpty()) {
            EmptyStateCard(
                title = if (activeStudents.isEmpty()) "Belum Ada Data Siswa Aktif" else "Siswa Tidak Ditemukan",
                description = if (activeStudents.isEmpty()) {
                    "Data Nama & NISN siswa akan muncul otomatis setelah Admin membuat akun siswa aktif."
                } else {
                    "Tidak ada siswa yang sesuai pencarian atau filter kelas saat ini."
                },
                icon = Icons.Rounded.School
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredStudents, key = { it.id }) { student ->
                    val log = findTodayLog(student)
                    val visitedToday = log?.libraryVisitDone == true
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_visit_student_card_${student.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = student.fullName.ifBlank { "-" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "NISN: ${student.identityNumber.ifBlank { "-" }} • Kelas ${student.className.ifBlank { "-" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                StatusBadge(
                                    text = if (visitedToday) {
                                        "Berkunjung ${log?.libraryVisitTimeWib.orEmpty()} WIB"
                                    } else {
                                        "Belum Berkunjung"
                                    },
                                    tone = if (visitedToday) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                                )
                            }

                            if (visitedToday) {
                                Text(
                                    text = buildString {
                                        append("Tercatat di Gemar Belajar G7KAIH")
                                        val recorder = log?.libraryVisitRecordedBy.orEmpty()
                                        if (recorder.isNotBlank()) append(" • Petugas: $recorder")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (!log?.libraryBorrowedBookTitle.isNullOrBlank()) {
                                Text(
                                    text = "Pinjam buku hari ini: ${log?.libraryBorrowedBookTitle} (${log?.libraryBorrowedTimeWib} WIB)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (visitedToday) {
                                FilledTonalButton(
                                    onClick = { onRecordVisit(student) },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("library_visit_btn_${student.id}")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Berkunjung Lagi")
                                }
                            } else {
                                Button(
                                    onClick = { onRecordVisit(student) },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("library_visit_btn_${student.id}")
                                ) {
                                    Icon(Icons.Rounded.HowToReg, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Berkunjung")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

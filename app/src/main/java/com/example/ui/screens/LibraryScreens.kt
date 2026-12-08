package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AssignmentReturn
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BookLoan
import com.example.data.model.BookLoanStatus
import com.example.data.model.LibraryBook
import com.example.data.model.UserAccount
import com.example.ui.components.BadgeTone
import com.example.ui.components.CollapsibleFilterSection
import com.example.ui.components.DropdownOption
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterDropdownField
import com.example.ui.components.StatusBadge
import com.example.util.ExcelLibraryBookCodec
import com.example.util.LibraryBookExcelImportResult
import com.example.util.ParsedLibraryBookRow
import com.example.util.TimeAndPrayerUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class LibraryLoanFilterOption(val label: String) {
    ALL("Semua Status"),
    MENUNGGU("Menunggu Persetujuan"),
    BELUM_DIAMBIL("Disetujui • Belum Diambil"),
    BELUM_DIKEMBALIKAN("Belum Dikembalikan"),
    DIKEMBALIKAN("Sudah Dikembalikan"),
    DITOLAK("Ditolak")
}

private enum class BookActiveFilter(val label: String) {
    ALL("Semua Buku"),
    ACTIVE_ONLY("Aktif Tersedia"),
    INACTIVE_ONLY("Nonaktif")
}

private enum class StudentCatalogAvailabilityFilter(val label: String) {
    ALL("Semua Buku"),
    AVAILABLE_ONLY("Stok Tersedia")
}

@Composable
fun LibraryBookLoansScreen(
    loans: List<BookLoan>,
    isBusy: Boolean,
    onApproveLoan: (loan: BookLoan, reviewNote: String, markTakenNow: Boolean) -> Unit,
    onMarkTaken: (loan: BookLoan) -> Unit,
    onMarkReturned: (loan: BookLoan, returnNote: String) -> Unit,
    onRejectLoan: (loan: BookLoan, reviewNote: String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(LibraryLoanFilterOption.ALL) }
    var classFilter by remember { mutableStateOf("") }
    var monthFilter by remember { mutableStateOf("") }

    var approvingTarget by remember { mutableStateOf<BookLoan?>(null) }
    var approvalNote by remember { mutableStateOf("") }
    var rejectingTarget by remember { mutableStateOf<BookLoan?>(null) }
    var rejectNote by remember { mutableStateOf("") }
    var returningTarget by remember { mutableStateOf<BookLoan?>(null) }
    var returnNote by remember { mutableStateOf("") }

    val availableClasses = remember(loans) {
        loans.map { it.className.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val availableMonths = remember(loans) {
        loans.map { it.monthKey.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedDescending()
    }

    val waitingCount = remember(loans) { loans.count { it.statusEnum() == BookLoanStatus.MENUNGGU } }
    val notTakenYetCount = remember(loans) { loans.count { it.statusEnum() == BookLoanStatus.DISETUJUI && !it.bookTaken } }
    val notReturnedCount = remember(loans) {
        loans.count {
            val st = it.statusEnum()
            (st == BookLoanStatus.DISETUJUI || st == BookLoanStatus.DIPINJAM) && !it.bookReturned
        }
    }
    val returnedCount = remember(loans) {
        loans.count { it.statusEnum() == BookLoanStatus.DIKEMBALIKAN || it.bookReturned }
    }

    val filtered = remember(loans, search, statusFilter, classFilter, monthFilter) {
        loans.filter { loan ->
            val st = loan.statusEnum()
            val matchStatus = when (statusFilter) {
                LibraryLoanFilterOption.ALL -> true
                LibraryLoanFilterOption.MENUNGGU -> st == BookLoanStatus.MENUNGGU
                LibraryLoanFilterOption.BELUM_DIAMBIL -> st == BookLoanStatus.DISETUJUI && !loan.bookTaken
                LibraryLoanFilterOption.BELUM_DIKEMBALIKAN ->
                    (st == BookLoanStatus.DISETUJUI || st == BookLoanStatus.DIPINJAM) && !loan.bookReturned
                LibraryLoanFilterOption.DIKEMBALIKAN -> st == BookLoanStatus.DIKEMBALIKAN || loan.bookReturned
                LibraryLoanFilterOption.DITOLAK -> st == BookLoanStatus.DITOLAK
            }
            val matchClass = classFilter.isBlank() || loan.className.equals(classFilter, ignoreCase = true)
            val matchMonth = monthFilter.isBlank() || loan.monthKey == monthFilter
            val q = search.trim()
            val matchSearch = q.isBlank() ||
                loan.studentName.contains(q, ignoreCase = true) ||
                loan.studentNisn.contains(q, ignoreCase = true) ||
                loan.bookTitle.contains(q, ignoreCase = true) ||
                loan.bookCode.contains(q, ignoreCase = true) ||
                loan.bookPublisher.contains(q, ignoreCase = true)
            matchStatus && matchClass && matchMonth && matchSearch
        }.sortedWith(
            compareBy<BookLoan> { loan ->
                when (loan.statusEnum()) {
                    BookLoanStatus.MENUNGGU -> 0
                    BookLoanStatus.DISETUJUI -> 1
                    BookLoanStatus.DIPINJAM -> 2
                    BookLoanStatus.DIKEMBALIKAN -> 3
                    BookLoanStatus.DITOLAK -> 4
                }
            }.thenByDescending { "${it.loanDateKey}_${it.loanTimeWib}" }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Riwayat & Persetujuan Peminjaman",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "$waitingCount menunggu • $notTakenYetCount belum diambil • $notReturnedCount belum kembali • $returnedCount dikembalikan",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (waitingCount > 0) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_pending_loan_alert")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = "Permintaan Pinjam Baru",
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$waitingCount Permintaan Pinjam Menunggu Persetujuan",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        val names = loans
                            .filter { it.statusEnum() == BookLoanStatus.MENUNGGU }
                            .take(2)
                            .joinToString(", ") { "${it.studentName} (${it.className})" }
                        Text(
                            text = names,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = { statusFilter = LibraryLoanFilterOption.MENUNGGU },
                        modifier = Modifier.testTag("library_filter_waiting_quick_button")
                    ) {
                        Text("Tampilkan")
                    }
                }
            }
        }

        val loanFilterActiveCount = (if (search.isNotBlank()) 1 else 0) +
            (if (statusFilter != LibraryLoanFilterOption.ALL) 1 else 0) +
            (if (classFilter.isNotBlank()) 1 else 0) +
            (if (monthFilter.isNotBlank()) 1 else 0)
        val loanFilterSummary = listOfNotNull(
            if (statusFilter != LibraryLoanFilterOption.ALL) statusFilter.label else null,
            if (classFilter.isNotBlank()) "Kelas $classFilter" else null,
            if (monthFilter.isNotBlank()) TimeAndPrayerUtils.formatReadableMonth(monthFilter) else null,
            if (search.isNotBlank()) "\"${search.trim()}\"" else null
        ).joinToString(" • ")

        CollapsibleFilterSection(
            title = "Filter & Pencarian Peminjaman",
            activeSummary = loanFilterSummary,
            activeCount = loanFilterActiveCount,
            onReset = {
                search = ""
                statusFilter = LibraryLoanFilterOption.ALL
                classFilter = ""
                monthFilter = ""
            },
            testTag = "library_loans_filter_toggle"
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Cari nama siswa, NISN, judul, atau kode buku") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_loans_search_input")
            )

            FilterDropdownField(
                label = "Filter Status Peminjaman",
                selectedLabel = statusFilter.label,
                options = LibraryLoanFilterOption.entries.map { DropdownOption(it, it.label) },
                selectedValue = statusFilter,
                onOptionSelected = { statusFilter = it },
                fieldTestTag = "library_loan_status_dropdown",
                modifier = Modifier.fillMaxWidth()
            )

            if (availableClasses.isNotEmpty() || availableMonths.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (availableClasses.isNotEmpty()) {
                        FilterDropdownField(
                            label = "Filter Kelas",
                            selectedLabel = if (classFilter.isBlank()) "Semua Kelas" else "Kelas $classFilter",
                            options = listOf(DropdownOption("", "Semua Kelas")) +
                                availableClasses.map { DropdownOption(it, "Kelas $it") },
                            selectedValue = classFilter,
                            onOptionSelected = { classFilter = it },
                            fieldTestTag = "library_loan_class_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (availableMonths.isNotEmpty()) {
                        FilterDropdownField(
                            label = "Filter Bulan",
                            selectedLabel = if (monthFilter.isBlank()) "Semua Bulan" else TimeAndPrayerUtils.formatReadableMonth(monthFilter),
                            options = listOf(DropdownOption("", "Semua Bulan")) +
                                availableMonths.map { DropdownOption(it, TimeAndPrayerUtils.formatReadableMonth(it)) },
                            selectedValue = monthFilter,
                            onOptionSelected = { monthFilter = it },
                            fieldTestTag = "library_loan_month_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            EmptyStateCard(
                title = "Belum Ada Riwayat Peminjaman",
                description = "Permintaan pinjam buku dari akun siswa akan muncul di sini secara real-time untuk Anda setujui.",
                icon = Icons.Rounded.MenuBook
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { loan ->
                    LibraryLoanStaffCard(
                        loan = loan,
                        isBusy = isBusy,
                        onOpenApprove = {
                            approvingTarget = loan
                            approvalNote = ""
                        },
                        onOpenReject = {
                            rejectingTarget = loan
                            rejectNote = ""
                        },
                        onMarkTaken = { onMarkTaken(loan) },
                        onOpenReturn = {
                            returningTarget = loan
                            returnNote = ""
                        }
                    )
                }
            }
        }
    }

    if (approvingTarget != null) {
        val target = approvingTarget!!
        AlertDialog(
            onDismissRequest = { approvingTarget = null },
            title = { Text("Setujui Peminjaman Buku") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${target.studentName} (Kelas ${target.className}) mengajukan pinjam \"${target.bookTitle}\" (${target.bookCode}).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = approvalNote,
                        onValueChange = { approvalNote = it },
                        label = { Text("Catatan petugas (opsional)") },
                        placeholder = { Text("mis. Batas pengembalian 7 hari") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_approve_note_input")
                    )
                    Text(
                        text = "Pilih apakah siswa belum mengambil buku atau sudah mengambil buku langsung di ruang perpustakaan.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Button(
                        onClick = {
                            approvingTarget = null
                            onApproveLoan(target, approvalNote.trim(), true)
                        },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("library_confirm_approve_taken_button")
                    ) {
                        Text("Setujui & Sudah Diambil")
                    }
                    FilledTonalButton(
                        onClick = {
                            approvingTarget = null
                            onApproveLoan(target, approvalNote.trim(), false)
                        },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("library_confirm_approve_only_button")
                    ) {
                        Text("Setujui (Belum Diambil)")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { approvingTarget = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (rejectingTarget != null) {
        val target = rejectingTarget!!
        AlertDialog(
            onDismissRequest = { rejectingTarget = null },
            title = { Text("Tolak Peminjaman Buku?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Pengajuan ${target.studentName} untuk buku \"${target.bookTitle}\".",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = rejectNote,
                        onValueChange = { rejectNote = it },
                        label = { Text("Alasan penolakan (opsional)") },
                        placeholder = { Text("mis. Buku sedang dipinjam / stok habis") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_reject_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        rejectingTarget = null
                        onRejectLoan(target, rejectNote.trim().ifBlank { "Pengajuan tidak dapat disetujui saat ini." })
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("library_confirm_reject_button")
                ) {
                    Text("Tolak Pengajuan")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectingTarget = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (returningTarget != null) {
        val target = returningTarget!!
        AlertDialog(
            onDismissRequest = { returningTarget = null },
            title = { Text("Konfirmasi Pengembalian Buku") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tandai buku \"${target.bookTitle}\" (${target.bookCode}) milik ${target.studentName} (Kelas ${target.className}) sudah dikembalikan?",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = returnNote,
                        onValueChange = { returnNote = it },
                        label = { Text("Catatan pengembalian (opsional)") },
                        placeholder = { Text("mis. Kondisi buku baik & lengkap") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_return_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        returningTarget = null
                        onMarkReturned(target, returnNote.trim())
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("library_confirm_returned_button")
                ) {
                    Text("Buku Sudah Dikembalikan")
                }
            },
            dismissButton = {
                TextButton(onClick = { returningTarget = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun LibraryLoanStaffCard(
    loan: BookLoan,
    isBusy: Boolean,
    onOpenApprove: () -> Unit,
    onOpenReject: () -> Unit,
    onMarkTaken: () -> Unit,
    onOpenReturn: () -> Unit
) {
    val st = loan.statusEnum()
    val mainBadgeTone = when (st) {
        BookLoanStatus.MENUNGGU -> BadgeTone.WARNING
        BookLoanStatus.DISETUJUI -> BadgeTone.PRIMARY
        BookLoanStatus.DIPINJAM -> BadgeTone.WARNING
        BookLoanStatus.DIKEMBALIKAN -> BadgeTone.SUCCESS
        BookLoanStatus.DITOLAK -> BadgeTone.DANGER
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_loan_card_${loan.id}")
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = loan.studentName.ifBlank { "Siswa" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Kelas ${loan.className.ifBlank { "-" }} • NISN ${loan.studentNisn.ifBlank { "-" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(text = st.label, tone = mainBadgeTone)
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = loan.bookTitle.ifBlank { "-" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Kode: ${loan.bookCode.ifBlank { "-" }} • Penerbit: ${loan.bookPublisher.ifBlank { "-" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Tanggal Pinjam: ${TimeAndPrayerUtils.formatReadableDate(loan.loanDateKey)} • ${loan.loanTimeWib.ifBlank { "-" }} WIB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (loan.borrowNote.isNotBlank()) {
                Text(
                    text = "Catatan siswa: ${loan.borrowNote}",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // Status Keterangan Pengambilan & Pengembalian
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(
                    text = if (loan.bookTaken) "Buku Sudah Diambil" else "Buku Belum Diambil",
                    tone = if (loan.bookTaken) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                )
                StatusBadge(
                    text = if (loan.bookReturned) "Dikembalikan" else "Belum Dikembalikan",
                    tone = if (loan.bookReturned) BadgeTone.SUCCESS else if (st == BookLoanStatus.DITOLAK) BadgeTone.DANGER else BadgeTone.WARNING
                )
            }

            if (loan.bookTaken && loan.takenDateKey.isNotBlank()) {
                Text(
                    text = "Diambil: ${TimeAndPrayerUtils.formatReadableDate(loan.takenDateKey)} • ${loan.takenTimeWib} WIB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (loan.bookReturned && loan.returnedDateKey.isNotBlank()) {
                Text(
                    text = "Dikembalikan: ${TimeAndPrayerUtils.formatReadableDate(loan.returnedDateKey)} • ${loan.returnedTimeWib} WIB${if (loan.returnedConfirmedByName.isNotBlank()) " (Petugas: ${loan.returnedConfirmedByName})" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (loan.reviewNote.isNotBlank()) {
                Text(
                    text = "Catatan perpustakaan: ${loan.reviewNote}${if (loan.reviewedByName.isNotBlank()) " (${loan.reviewedByName})" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            when (st) {
                BookLoanStatus.MENUNGGU -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenReject,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("library_reject_${loan.id}")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tolak")
                        }
                        Button(
                            onClick = onOpenApprove,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("library_approve_${loan.id}")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Setujui")
                        }
                    }
                }
                BookLoanStatus.DISETUJUI -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onMarkTaken,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("library_mark_taken_${loan.id}")
                        ) {
                            Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sudah Diambil")
                        }
                        Button(
                            onClick = onOpenReturn,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("library_mark_returned_${loan.id}")
                        ) {
                            Icon(Icons.Rounded.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sudah Dikembalikan")
                        }
                    }
                }
                BookLoanStatus.DIPINJAM -> {
                    Button(
                        onClick = onOpenReturn,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("library_mark_returned_${loan.id}")
                    ) {
                        Icon(Icons.Rounded.AssignmentReturn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Buku Sudah Dikembalikan")
                    }
                }
                BookLoanStatus.DIKEMBALIKAN, BookLoanStatus.DITOLAK -> Unit
            }
        }
    }
}

@Composable
fun LibraryBooksCatalogScreen(
    books: List<LibraryBook>,
    loans: List<BookLoan>,
    isBusy: Boolean,
    onSaveBook: (
        existing: LibraryBook?,
        title: String,
        publisher: String,
        bookCode: String,
        stock: Long,
        active: Boolean,
        onDone: () -> Unit
    ) -> Unit,
    onImportBooksBulk: (rows: List<ParsedLibraryBookRow>, onDone: () -> Unit) -> Unit,
    onToggleBookActive: (book: LibraryBook, active: Boolean) -> Unit,
    onDeleteBook: (book: LibraryBook) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var search by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(BookActiveFilter.ALL) }
    var publisherFilter by remember { mutableStateOf("") }

    var editingBook by remember { mutableStateOf<LibraryBook?>(null) }
    var showBookDialog by remember { mutableStateOf(false) }
    var pendingDeleteBook by remember { mutableStateOf<LibraryBook?>(null) }
    var excelImportResult by remember { mutableStateOf<LibraryBookExcelImportResult?>(null) }

    val templateSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ExcelLibraryBookCodec.writeTemplateXlsx(out)
                    } ?: error("Tidak dapat membuka file tujuan.")
                }
            }
            res.onSuccess {
                onMessage("Format Excel buku perpustakaan berhasil disimpan.")
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Gagal menyimpan format Excel buku.")
            }
        }
    }

    val excelPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        ExcelLibraryBookCodec.parseBooksFile(input)
                    } ?: error("Tidak dapat membaca file Excel yang dipilih.")
                }
            }
            res.onSuccess { parsed ->
                excelImportResult = parsed
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Gagal membaca file Excel buku.")
            }
        }
    }

    val activeLoanCountByBookId = remember(loans) {
        loans.filter { loan ->
            val st = loan.statusEnum()
            st == BookLoanStatus.MENUNGGU || st == BookLoanStatus.DISETUJUI || st == BookLoanStatus.DIPINJAM
        }.groupingBy { it.bookId }.eachCount()
    }

    val availablePublishers = remember(books) {
        books.map { it.publisher.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val filtered = remember(books, search, activeFilter, publisherFilter) {
        books.filter { book ->
            val matchActive = when (activeFilter) {
                BookActiveFilter.ALL -> true
                BookActiveFilter.ACTIVE_ONLY -> book.active
                BookActiveFilter.INACTIVE_ONLY -> !book.active
            }
            val matchPublisher = publisherFilter.isBlank() ||
                book.publisher.equals(publisherFilter, ignoreCase = true)
            val q = search.trim()
            val matchSearch = q.isBlank() ||
                book.title.contains(q, ignoreCase = true) ||
                book.bookCode.contains(q, ignoreCase = true) ||
                book.publisher.contains(q, ignoreCase = true)
            matchActive && matchPublisher && matchSearch
        }.sortedBy { it.title.lowercase() }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingBook = null
                    showBookDialog = true
                },
                modifier = Modifier.testTag("add_library_book_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Tambah buku perpustakaan")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Katalog Buku Perpustakaan",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Input buku satu per satu atau unggah sekaligus melalui format Excel (.xlsx / .csv).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        editingBook = null
                        showBookDialog = true
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("header_add_library_book_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah")
                }
            }

            val catalogFilterCount = (if (search.isNotBlank()) 1 else 0) +
                (if (activeFilter != BookActiveFilter.ALL) 1 else 0) +
                (if (publisherFilter.isNotBlank()) 1 else 0)
            val catalogFilterSummary = listOfNotNull(
                if (activeFilter != BookActiveFilter.ALL) activeFilter.label else null,
                if (publisherFilter.isNotBlank()) publisherFilter else null,
                if (search.isNotBlank()) "\"${search.trim()}\"" else null
            ).joinToString(" • ")

            CollapsibleFilterSection(
                title = "Filter & Pencarian Buku",
                activeSummary = catalogFilterSummary,
                activeCount = catalogFilterCount,
                onReset = {
                    search = ""
                    activeFilter = BookActiveFilter.ALL
                    publisherFilter = ""
                },
                testTag = "library_books_filter_toggle"
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Cari nama buku, penerbit, atau kode buku") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_books_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterDropdownField(
                        label = "Filter Status",
                        selectedLabel = activeFilter.label,
                        options = BookActiveFilter.entries.map { DropdownOption(it, it.label) },
                        selectedValue = activeFilter,
                        onOptionSelected = { activeFilter = it },
                        fieldTestTag = "library_book_active_dropdown",
                        modifier = Modifier.weight(1f)
                    )
                    if (availablePublishers.isNotEmpty()) {
                        FilterDropdownField(
                            label = "Filter Penerbit",
                            selectedLabel = if (publisherFilter.isBlank()) "Semua Penerbit" else publisherFilter,
                            options = listOf(DropdownOption("", "Semua Penerbit")) +
                                availablePublishers.map { DropdownOption(it, it) },
                            selectedValue = publisherFilter,
                            onOptionSelected = { publisherFilter = it },
                            fieldTestTag = "library_book_publisher_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "library_books_excel_card") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.TableView,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Input Buku Massal via Excel",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Text(
                                text = "Kolom wajib: Nama Buku, Penerbit, Kode Buku (plus opsional Stok, default 1).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { templateSaver.launch("format_buku_perpustakaan.xlsx") },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("download_library_book_template_button")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Unduh Format")
                                }
                                Button(
                                    onClick = {
                                        excelPicker.launch(
                                            arrayOf(
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                "text/csv",
                                                "text/comma-separated-values",
                                                "application/csv",
                                                "*/*"
                                            )
                                        )
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("import_library_book_excel_button")
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Impor Excel")
                                }
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "library_books_empty") {
                        EmptyStateCard(
                            title = "Belum Ada Buku Perpustakaan",
                            description = "Tambahkan buku satu per satu atau impor daftar buku melalui file Excel agar siswa dapat meminjamnya.",
                            icon = Icons.Rounded.Book
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { book ->
                        val activeLoans = activeLoanCountByBookId[book.id] ?: 0
                        val remainingStock = (book.stock - activeLoans).coerceAtLeast(0L)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("library_book_card_${book.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Book,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = book.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Penerbit: ${book.publisher.ifBlank { "-" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadge(
                                        text = book.bookCode,
                                        tone = BadgeTone.PRIMARY
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusBadge(
                                            text = if (book.active) "Aktif" else "Nonaktif",
                                            tone = if (book.active) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                                        )
                                        StatusBadge(
                                            text = "Tersisa $remainingStock / ${book.stock}",
                                            tone = if (remainingStock > 0L) BadgeTone.SUCCESS else BadgeTone.WARNING
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = book.active,
                                            onCheckedChange = { onToggleBookActive(book, it) },
                                            enabled = !isBusy,
                                            modifier = Modifier.testTag("toggle_library_book_${book.id}")
                                        )
                                        IconButton(
                                            onClick = {
                                                editingBook = book
                                                showBookDialog = true
                                            },
                                            modifier = Modifier.testTag("edit_library_book_${book.id}")
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit buku ${book.title}")
                                        }
                                        IconButton(
                                            onClick = { pendingDeleteBook = book },
                                            modifier = Modifier.testTag("delete_library_book_${book.id}")
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Hapus buku ${book.title}",
                                                tint = MaterialTheme.colorScheme.error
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

    if (showBookDialog) {
        LibraryBookEditorDialog(
            existing = editingBook,
            isBusy = isBusy,
            onDismiss = { showBookDialog = false },
            onSave = { title, publisher, code, stock, active ->
                onSaveBook(editingBook, title, publisher, code, stock, active) {
                    showBookDialog = false
                }
            }
        )
    }

    if (pendingDeleteBook != null) {
        val target = pendingDeleteBook!!
        AlertDialog(
            onDismissRequest = { pendingDeleteBook = null },
            title = { Text("Hapus Buku Perpustakaan?") },
            text = {
                Text("Buku \"${target.title}\" (${target.bookCode}) akan dihapus dari katalog perpustakaan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteBook = null
                        onDeleteBook(target)
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("confirm_delete_library_book_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteBook = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (excelImportResult != null) {
        LibraryExcelImportPreviewDialog(
            result = excelImportResult!!,
            isBusy = isBusy,
            onDismiss = { excelImportResult = null },
            onConfirmImport = { selectedRows ->
                onImportBooksBulk(selectedRows) {
                    excelImportResult = null
                }
            }
        )
    }
}

@Composable
private fun LibraryBookEditorDialog(
    existing: LibraryBook?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, publisher: String, bookCode: String, stock: Long, active: Boolean) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var publisher by remember { mutableStateOf(existing?.publisher ?: "") }
    var bookCode by remember { mutableStateOf(existing?.bookCode ?: "") }
    var stockText by remember { mutableStateOf((existing?.stock ?: 1L).toString()) }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Tambah Buku Perpustakaan" else "Edit Buku Perpustakaan") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; localError = null },
                    label = { Text("Nama Buku") },
                    placeholder = { Text("mis. Laskar Pelangi") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_book_title_input")
                )
                OutlinedTextField(
                    value = publisher,
                    onValueChange = { publisher = it; localError = null },
                    label = { Text("Penerbit") },
                    placeholder = { Text("mis. Bentang Pustaka") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_book_publisher_input")
                )
                OutlinedTextField(
                    value = bookCode,
                    onValueChange = { bookCode = it.uppercase(); localError = null },
                    label = { Text("Kode Buku") },
                    placeholder = { Text("mis. LP-001") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_book_code_input")
                )
                OutlinedTextField(
                    value = stockText,
                    onValueChange = { stockText = it.filter { ch -> ch.isDigit() }; localError = null },
                    label = { Text("Jumlah Stok / Eksemplar") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_book_stock_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tampilkan di Katalog Siswa", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Jika aktif, siswa dapat memilih & meminjam buku ini.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = active,
                        onCheckedChange = { active = it }
                    )
                }
                if (localError != null) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanPublisher = publisher.trim()
                    val cleanCode = bookCode.trim().uppercase()
                    val stockVal = stockText.toLongOrNull()
                    when {
                        cleanTitle.length < 2 -> localError = "Nama buku minimal 2 karakter."
                        cleanPublisher.isBlank() -> localError = "Penerbit wajib diisi."
                        cleanCode.isBlank() -> localError = "Kode buku wajib diisi."
                        stockVal == null || stockVal <= 0L || stockVal > 10000L ->
                            localError = "Stok buku harus bernilai 1 sampai 10000."
                        else -> onSave(cleanTitle, cleanPublisher, cleanCode, stockVal, active)
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("save_library_book_button")
            ) {
                Text("Simpan Buku")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun LibraryExcelImportPreviewDialog(
    result: LibraryBookExcelImportResult,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmImport: (List<ParsedLibraryBookRow>) -> Unit
) {
    val checkedMap = remember(result) {
        mutableStateMapOf<Int, Boolean>().apply {
            result.validRows.forEach { put(it.rowNumber, true) }
        }
    }
    val chosenRows = result.validRows.filter { checkedMap[it.rowNumber] == true }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pratinjau Impor Buku Excel") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Ditemukan ${result.validRows.size} buku valid untuk diimpor ke katalog perpustakaan.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (result.rowErrors.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Baris dilewati (${result.rowErrors.size}):",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            result.rowErrors.take(8).forEach { err ->
                                Text(
                                    text = "• $err",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            if (result.rowErrors.size > 8) {
                                Text(
                                    text = "...dan ${result.rowErrors.size - 8} peringatan lainnya.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                if (result.validRows.isEmpty()) {
                    Text(
                        text = "Tidak ada data buku valid yang dapat diimpor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    result.validRows.forEachIndexed { idx, row ->
                        if (idx > 0) HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checkedMap[row.rowNumber] == true,
                                onCheckedChange = { checkedMap[row.rowNumber] = it }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.title,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Kode: ${row.bookCode} • Penerbit: ${row.publisher} • Stok: ${row.stock}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmImport(chosenRows) },
                enabled = chosenRows.isNotEmpty() && !isBusy,
                modifier = Modifier.testTag("confirm_library_excel_import_button")
            ) {
                Text("Impor ${chosenRows.size} Buku")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun StudentLibraryScreen(
    student: UserAccount,
    books: List<LibraryBook>,
    loans: List<BookLoan>,
    isBusy: Boolean,
    isCatalogLoading: Boolean = false,
    onRefreshBooks: (() -> Unit)? = null,
    onSubmitBorrowRequest: (student: UserAccount, book: LibraryBook, borrowNote: String, onDone: () -> Unit) -> Unit,
    onCancelLoan: (loan: BookLoan) -> Unit
) {
    var innerTab by remember { mutableIntStateOf(0) } // 0 = Katalog Buku, 1 = Riwayat Peminjaman
    var search by remember { mutableStateOf("") }
    var publisherFilter by remember { mutableStateOf("") }
    var availabilityFilter by remember { mutableStateOf(StudentCatalogAvailabilityFilter.ALL) }
    var historyStatusFilter by remember { mutableStateOf<BookLoanStatus?>(null) }

    var borrowingBook by remember { mutableStateOf<LibraryBook?>(null) }
    var borrowNote by remember { mutableStateOf("") }
    var cancellingLoan by remember { mutableStateOf<BookLoan?>(null) }

    val studentLoans = remember(loans, student) {
        loans.filter { loan ->
            loan.studentAccountId == student.id ||
                loan.studentEmail.equals(student.email, ignoreCase = true)
        }.sortedByDescending { "${it.loanDateKey}_${it.loanTimeWib}" }
    }

    val activeLoansByBookId = remember(loans) {
        loans.filter { loan ->
            val st = loan.statusEnum()
            st == BookLoanStatus.MENUNGGU || st == BookLoanStatus.DISETUJUI || st == BookLoanStatus.DIPINJAM
        }.groupingBy { it.bookId }.eachCount()
    }

    val studentActiveLoanByBookId = remember(studentLoans) {
        studentLoans.filter { loan ->
            val st = loan.statusEnum()
            st == BookLoanStatus.MENUNGGU || st == BookLoanStatus.DISETUJUI || st == BookLoanStatus.DIPINJAM
        }.associateBy { it.bookId }
    }

    val waitingCount = remember(studentLoans) { studentLoans.count { it.statusEnum() == BookLoanStatus.MENUNGGU } }
    val readyToPickUpCount = remember(studentLoans) {
        studentLoans.count { it.statusEnum() == BookLoanStatus.DISETUJUI && !it.bookTaken }
    }
    val borrowedCount = remember(studentLoans) { studentLoans.count { it.statusEnum() == BookLoanStatus.DIPINJAM } }
    val returnedCount = remember(studentLoans) {
        studentLoans.count { it.statusEnum() == BookLoanStatus.DIKEMBALIKAN || it.bookReturned }
    }

    val activeCatalogBooks = remember(books) { books.filter { it.active } }
    val availablePublishers = remember(activeCatalogBooks) {
        activeCatalogBooks.map { it.publisher.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val filteredBooks = remember(activeCatalogBooks, search, publisherFilter, availabilityFilter, activeLoansByBookId) {
        activeCatalogBooks.filter { book ->
            val used = activeLoansByBookId[book.id] ?: 0
            val remaining = (book.stock - used).coerceAtLeast(0L)
            val matchAvailability = availabilityFilter == StudentCatalogAvailabilityFilter.ALL || remaining > 0L
            val matchPublisher = publisherFilter.isBlank() ||
                book.publisher.equals(publisherFilter, ignoreCase = true)
            val q = search.trim()
            val matchSearch = q.isBlank() ||
                book.title.contains(q, ignoreCase = true) ||
                book.bookCode.contains(q, ignoreCase = true) ||
                book.publisher.contains(q, ignoreCase = true)
            matchAvailability && matchPublisher && matchSearch
        }.sortedBy { it.title.lowercase() }
    }

    val filteredHistory = remember(studentLoans, historyStatusFilter) {
        studentLoans.filter { historyStatusFilter == null || it.statusEnum() == historyStatusFilter }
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
            Icon(
                imageVector = Icons.Rounded.LocalLibrary,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Perpustakaan Sekolah",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "$waitingCount menunggu • $readyToPickUpCount siap diambil • $borrowedCount dipinjam • $returnedCount kembali",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onRefreshBooks != null) {
                IconButton(
                    onClick = onRefreshBooks,
                    enabled = !isCatalogLoading && !isBusy,
                    modifier = Modifier.testTag("student_library_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Muat ulang katalog buku"
                    )
                }
            }
        }

        if (isCatalogLoading && innerTab == 0) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        TabRow(selectedTabIndex = innerTab) {
            Tab(
                selected = innerTab == 0,
                onClick = { innerTab = 0 },
                text = { Text("Katalog Buku (${activeCatalogBooks.size})") },
                modifier = Modifier.testTag("student_library_catalog_tab")
            )
            Tab(
                selected = innerTab == 1,
                onClick = { innerTab = 1 },
                text = { Text("Riwayat Pinjam (${studentLoans.size})") },
                modifier = Modifier.testTag("student_library_history_tab")
            )
        }

        if (innerTab == 0) {
            val studentCatalogFilterCount = (if (search.isNotBlank()) 1 else 0) +
                (if (availabilityFilter != StudentCatalogAvailabilityFilter.ALL) 1 else 0) +
                (if (publisherFilter.isNotBlank()) 1 else 0)
            val studentCatalogFilterSummary = listOfNotNull(
                if (availabilityFilter != StudentCatalogAvailabilityFilter.ALL) availabilityFilter.label else null,
                if (publisherFilter.isNotBlank()) publisherFilter else null,
                if (search.isNotBlank()) "\"${search.trim()}\"" else null
            ).joinToString(" • ")

            CollapsibleFilterSection(
                title = "Filter & Pencarian Buku",
                activeSummary = studentCatalogFilterSummary,
                activeCount = studentCatalogFilterCount,
                onReset = {
                    search = ""
                    availabilityFilter = StudentCatalogAvailabilityFilter.ALL
                    publisherFilter = ""
                },
                testTag = "student_library_catalog_filter_toggle"
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Cari judul buku, kode, atau penerbit") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_library_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterDropdownField(
                        label = "Filter Ketersediaan",
                        selectedLabel = availabilityFilter.label,
                        options = StudentCatalogAvailabilityFilter.entries.map { DropdownOption(it, it.label) },
                        selectedValue = availabilityFilter,
                        onOptionSelected = { availabilityFilter = it },
                        fieldTestTag = "student_library_availability_dropdown",
                        modifier = Modifier.weight(1f)
                    )
                    if (availablePublishers.isNotEmpty()) {
                        FilterDropdownField(
                            label = "Filter Penerbit",
                            selectedLabel = if (publisherFilter.isBlank()) "Semua Penerbit" else publisherFilter,
                            options = listOf(DropdownOption("", "Semua Penerbit")) +
                                availablePublishers.map { DropdownOption(it, it) },
                            selectedValue = publisherFilter,
                            onOptionSelected = { publisherFilter = it },
                            fieldTestTag = "student_library_publisher_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (filteredBooks.isEmpty()) {
                EmptyStateCard(
                    title = "Belum Ada Buku di Katalog",
                    description = "Petugas perpustakaan belum menginput daftar buku atau tidak ada buku yang cocok dengan filter.",
                    icon = Icons.Rounded.MenuBook
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredBooks, key = { it.id }) { book ->
                        val activeLoans = activeLoansByBookId[book.id] ?: 0
                        val remaining = (book.stock - activeLoans).coerceAtLeast(0L)
                        val existingMyLoan = studentActiveLoanByBookId[book.id]
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("student_book_card_${book.id}")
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
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = book.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Penerbit: ${book.publisher.ifBlank { "-" }} • Kode: ${book.bookCode}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadge(
                                        text = if (remaining > 0L) "Sisa $remaining" else "Habis",
                                        tone = if (remaining > 0L) BadgeTone.SUCCESS else BadgeTone.WARNING
                                    )
                                }

                                if (existingMyLoan != null) {
                                    StatusBadge(
                                        text = existingMyLoan.statusEnum().label,
                                        tone = BadgeTone.PRIMARY
                                    )
                                }

                                Button(
                                    onClick = {
                                        borrowingBook = book
                                        borrowNote = ""
                                    },
                                    enabled = !isBusy && existingMyLoan == null && remaining > 0L,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("student_borrow_book_${book.id}")
                                ) {
                                    Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        when {
                                            existingMyLoan != null -> "Sedang Dalam Pengajuan / Dipinjam"
                                            remaining <= 0L -> "Stok Sedang Habis"
                                            else -> "Pinjam Buku"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val statusOptions = remember(studentLoans) {
                listOf(DropdownOption<BookLoanStatus?>(null, "Semua Status (${studentLoans.size})")) +
                    BookLoanStatus.entries.map { st ->
                        val cnt = studentLoans.count { it.statusEnum() == st }
                        DropdownOption<BookLoanStatus?>(st, "${st.label} ($cnt)")
                    }
            }
            val selectedLabel = when (val st = historyStatusFilter) {
                null -> "Semua Status (${studentLoans.size})"
                else -> "${st.label} (${studentLoans.count { it.statusEnum() == st }})"
            }
            CollapsibleFilterSection(
                title = "Filter Status Peminjaman",
                activeSummary = historyStatusFilter?.label ?: "",
                activeCount = if (historyStatusFilter != null) 1 else 0,
                onReset = { historyStatusFilter = null },
                testTag = "student_library_history_filter_toggle"
            ) {
                FilterDropdownField(
                    label = "Filter Status Peminjaman",
                    selectedLabel = selectedLabel,
                    options = statusOptions,
                    selectedValue = historyStatusFilter,
                    onOptionSelected = { historyStatusFilter = it },
                    fieldTestTag = "student_library_history_status_dropdown",
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filteredHistory.isEmpty()) {
                EmptyStateCard(
                    title = "Belum Ada Riwayat Peminjaman",
                    description = "Pilih buku di tab Katalog Buku untuk mengajukan peminjaman ke perpustakaan.",
                    icon = Icons.Rounded.AutoStories
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredHistory, key = { it.id }) { loan ->
                        StudentBookLoanHistoryCard(
                            loan = loan,
                            isBusy = isBusy,
                            onRequestCancel = { cancellingLoan = loan }
                        )
                    }
                }
            }
        }
    }

    if (borrowingBook != null) {
        val target = borrowingBook!!
        AlertDialog(
            onDismissRequest = { borrowingBook = null },
            title = { Text("Ajukan Pinjam Buku") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Buku: ${target.title}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Kode: ${target.bookCode} • Penerbit: ${target.publisher}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = borrowNote,
                        onValueChange = { borrowNote = it },
                        label = { Text("Catatan untuk perpustakaan (opsional)") },
                        placeholder = { Text("mis. Untuk tugas Bahasa Indonesia") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("student_borrow_note_input")
                    )
                    Text(
                        text = "Pengajuan akan masuk ke akun Perpustakaan untuk disetujui dan langsung tercatat di kegiatan Gemar Belajar G7KAIH hari ini.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSubmitBorrowRequest(student, target, borrowNote.trim()) {
                            borrowingBook = null
                            innerTab = 1
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("student_confirm_borrow_button")
                ) {
                    Text("Kirim Pengajuan")
                }
            },
            dismissButton = {
                TextButton(onClick = { borrowingBook = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (cancellingLoan != null) {
        val target = cancellingLoan!!
        AlertDialog(
            onDismissRequest = { cancellingLoan = null },
            title = { Text("Batalkan Pengajuan Pinjam?") },
            text = {
                Text("Pengajuan peminjaman buku \"${target.bookTitle}\" (${target.bookCode}) akan dibatalkan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        cancellingLoan = null
                        onCancelLoan(target)
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("student_confirm_cancel_loan_button")
                ) {
                    Text("Ya, Batalkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { cancellingLoan = null }) {
                    Text("Kembali")
                }
            }
        )
    }
}

@Composable
private fun StudentBookLoanHistoryCard(
    loan: BookLoan,
    isBusy: Boolean,
    onRequestCancel: () -> Unit
) {
    val st = loan.statusEnum()
    val approvalTone = when (st) {
        BookLoanStatus.MENUNGGU -> BadgeTone.WARNING
        BookLoanStatus.DITOLAK -> BadgeTone.DANGER
        else -> BadgeTone.SUCCESS
    }
    val approvalText = when (st) {
        BookLoanStatus.MENUNGGU -> "Menunggu Persetujuan Perpustakaan"
        BookLoanStatus.DITOLAK -> "Pengajuan Ditolak"
        else -> "Disetujui Perpustakaan"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("student_loan_card_${loan.id}")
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = loan.bookTitle.ifBlank { "-" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Kode: ${loan.bookCode.ifBlank { "-" }} • Penerbit: ${loan.bookPublisher.ifBlank { "-" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Diajukan: ${TimeAndPrayerUtils.formatReadableDate(loan.loanDateKey)} • ${loan.loanTimeWib.ifBlank { "-" }} WIB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider()

            // Keterangan lengkap: Persetujuan, Pengambilan, Pengembalian
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Persetujuan", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StatusBadge(text = approvalText, tone = approvalTone)
                }

                if (st != BookLoanStatus.DITOLAK) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Pengambilan Buku", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StatusBadge(
                            text = if (loan.bookTaken) "Buku Sudah Diambil" else "Buku Belum Diambil",
                            tone = if (loan.bookTaken) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Pengembalian Buku", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StatusBadge(
                            text = if (loan.bookReturned) "Buku Sudah Dikembalikan" else "Buku Belum Dikembalikan",
                            tone = if (loan.bookReturned) BadgeTone.SUCCESS else BadgeTone.WARNING
                        )
                    }
                }
            }

            if (loan.bookTaken && loan.takenDateKey.isNotBlank()) {
                Text(
                    text = "Waktu diambil: ${TimeAndPrayerUtils.formatReadableDate(loan.takenDateKey)} • ${loan.takenTimeWib} WIB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (loan.bookReturned && loan.returnedDateKey.isNotBlank()) {
                Text(
                    text = "Waktu dikembalikan: ${TimeAndPrayerUtils.formatReadableDate(loan.returnedDateKey)} • ${loan.returnedTimeWib} WIB${if (loan.returnedConfirmedByName.isNotBlank()) " (Petugas: ${loan.returnedConfirmedByName})" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (loan.reviewNote.isNotBlank()) {
                Text(
                    text = "Catatan perpustakaan: ${loan.reviewNote}${if (loan.reviewedByName.isNotBlank()) " (${loan.reviewedByName})" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (st == BookLoanStatus.MENUNGGU) {
                OutlinedButton(
                    onClick = onRequestCancel,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("student_cancel_loan_${loan.id}")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Batalkan Pengajuan")
                }
            }
        }
    }
}

package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LockPerson
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AppConstants
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.ui.components.BadgeTone
import com.example.ui.components.Base64Avatar
import com.example.ui.components.ClassFilterBar
import com.example.ui.components.CollapsibleFilterSection
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusBadge
import com.example.util.BarcodeAndCardGenerator
import com.example.util.ExcelAccountCodec
import com.example.util.ExcelImportResult
import com.example.util.ParsedAccountRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAccountsScreen(
    accounts: List<UserAccount>,
    initialRoleTab: UserRole = UserRole.SISWA,
    currentUserEmail: String = "",
    schoolName: String = "SMP Negeri 3 Ponggok",
    isBusy: Boolean,
    onSaveAccount: (
        existing: UserAccount?,
        fullName: String,
        username: String,
        email: String,
        role: UserRole,
        identityNumber: String,
        className: String,
        religion: String,
        gender: String,
        webPassword: String,
        onDone: () -> Unit
    ) -> Unit,
    onImportAccountsBulk: (List<ParsedAccountRow>, () -> Unit) -> Unit = { _, _ -> },
    onGenerateBarcodes: (List<UserAccount>, () -> Unit) -> Unit = { _, _ -> },
    onGenerateStudentCards: (List<UserAccount>, () -> Unit) -> Unit = { _, _ -> },
    onMessage: (String) -> Unit = {},
    onDeleteAccount: (UserAccount) -> Unit,
    onToggleActive: (UserAccount, Boolean) -> Unit = { _, _ -> },
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tabs = listOf(
        UserRole.SISWA,
        UserRole.WALI_KELAS,
        UserRole.GURU_BK,
        UserRole.PERPUSTAKAAN,
        UserRole.ADMIN
    )
    var activeRole by remember(initialRoleTab) { mutableStateOf(initialRoleTab) }
    var search by remember { mutableStateOf("") }
    var selectedClass by remember { mutableStateOf("") }
    var editingAccount by remember { mutableStateOf<UserAccount?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<UserAccount?>(null) }
    var excelImportResult by remember { mutableStateOf<ExcelImportResult?>(null) }
    var previewBarcodeStudent by remember { mutableStateOf<UserAccount?>(null) }
    var previewCardStudent by remember { mutableStateOf<UserAccount?>(null) }
    var isExportingBulkPdf by remember { mutableStateOf(false) }

    val templateSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ExcelAccountCodec.writeTemplateXlsx(out, activeRole)
                    } ?: error("Tidak dapat membuka file tujuan.")
                }
            }
            result.onSuccess {
                onMessage("Format Excel (${activeRole.label}) berhasil disimpan.")
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Gagal menyimpan format Excel.")
            }
        }
    }

    val excelPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        ExcelAccountCodec.parseAccountsFile(input, activeRole)
                    } ?: error("Tidak dapat membaca file Excel yang dipilih.")
                }
            }
            result.onSuccess { parsed ->
                excelImportResult = parsed
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Gagal membaca file Excel.")
            }
        }
    }

    val roleSupportsClass = activeRole == UserRole.SISWA || activeRole == UserRole.WALI_KELAS
    val availableClasses = remember(accounts, activeRole) {
        if (!roleSupportsClass) emptyList()
        else accounts.filter { it.role == activeRole.name && it.className.isNotBlank() }
            .map { it.className.trim().uppercase() }
            .distinct()
            .sorted()
    }

    val filtered = remember(accounts, activeRole, search, selectedClass) {
        accounts.filter { it.role == activeRole.name }
            .filter {
                !roleSupportsClass || selectedClass.isBlank() ||
                    it.className.equals(selectedClass, ignoreCase = true)
            }
            .filter {
                search.isBlank() ||
                    it.fullName.contains(search, ignoreCase = true) ||
                    it.username.contains(search, ignoreCase = true) ||
                    it.email.contains(search, ignoreCase = true) ||
                    it.className.contains(search, ignoreCase = true) ||
                    it.identityNumber.contains(search, ignoreCase = true)
            }
            .sortedBy { it.className + it.fullName }
    }

    val bulkPdfCardLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val cardStudents = filtered.filter { it.identityNumber.isNotBlank() && it.studentCardEnabled }
        if (cardStudents.isEmpty()) {
            onMessage("Belum ada kartu siswa aktif pada filter ini. Klik 'Buat Kartu Siswa Massal' terlebih dahulu.")
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isExportingBulkPdf = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        BarcodeAndCardGenerator.exportStudentCardsPdf(out, cardStudents, schoolName)
                    } ?: error("Tidak dapat membuka berkas PDF tujuan.")
                }
            }
            isExportingBulkPdf = false
            res.onSuccess {
                onMessage("Berhasil mengunduh ${cardStudents.size} Kartu Siswa ke berkas PDF.")
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Gagal mengunduh Kartu Siswa massal PDF.")
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingAccount = null
                    showCreateDialog = true
                },
                modifier = Modifier.testTag("add_account_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Tambah akun ${activeRole.label}")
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
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pembuatan & Kelola Akun", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = when (activeRole) {
                            UserRole.ADMIN -> "Daftarkan email Google, username, & kata sandi Admin sekolah (akses penuh)."
                            else -> "Daftarkan email Google, username, & kata sandi login untuk ${activeRole.label}."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        editingAccount = null
                        showCreateDialog = true
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("header_add_account_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah")
                }
            }

            ScrollableTabRow(
                selectedTabIndex = tabs.indexOf(activeRole).coerceAtLeast(0),
                edgePadding = 0.dp
            ) {
                tabs.forEach { role ->
                    val count = accounts.count { it.role == role.name }
                    Tab(
                        selected = activeRole == role,
                        onClick = { activeRole = role },
                        text = { Text("${role.label} ($count)") },
                        modifier = Modifier.testTag("tab_role_${role.name.lowercase()}")
                    )
                }
            }

            val activeAccountFilterCount = listOf(
                search.isNotBlank(),
                roleSupportsClass && selectedClass.isNotBlank()
            ).count { it }
            val accountFilterSummary = listOfNotNull(
                if (roleSupportsClass && selectedClass.isNotBlank()) "Kelas $selectedClass" else null,
                search.trim().takeIf { it.isNotBlank() }?.let { "Cari: \"$it\"" }
            ).ifEmpty { listOf("${filtered.size} akun ditampilkan") }.joinToString(" • ")

            CollapsibleFilterSection(
                title = "Filter & Pencarian Akun",
                activeSummary = accountFilterSummary,
                activeCount = activeAccountFilterCount,
                onReset = {
                    search = ""
                    selectedClass = ""
                },
                testTag = "admin_accounts_filter_toggle"
            ) {
                    OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Cari nama, username, email, atau kelas...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (roleSupportsClass && availableClasses.isNotEmpty()) {
                    ClassFilterBar(
                        selectedClass = selectedClass,
                        availableClasses = availableClasses,
                        onClassSelected = { selectedClass = it },
                        testTagPrefix = "accounts_class"
                    )
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                item(key = "excel_bulk_card") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.TableView,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Impor Massal Akun via Excel (.xlsx)", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Format ${activeRole.label} mencakup Email Google, Username, & Kata Sandi login (tersimpan ter-hash aman).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        templateSaver.launch("format_akun_${activeRole.name.lowercase()}.xlsx")
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("download_excel_template_button")
                                ) {
                                    Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Unduh Format")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        excelPicker.launch(
                                            arrayOf(
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                "text/csv",
                                                "text/comma-separated-values",
                                                "application/vnd.ms-excel",
                                                "*/*"
                                            )
                                        )
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("import_excel_button")
                                ) {
                                    Icon(Icons.Rounded.UploadFile, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Impor Excel")
                                }
                            }
                        }
                    }
                }

                if (activeRole == UserRole.SISWA) {
                    item(key = "barcode_and_card_bulk_card") {
                        val nisnReadyCount = filtered.count { it.identityNumber.isNotBlank() }
                        val barcodeReadyCount = filtered.count { it.barcodeValue.isNotBlank() }
                        val cardReadyCount = filtered.count { it.studentCardEnabled }
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Kode Balok NISN & Kartu Siswa Massal",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "$nisnReadyCount siswa punya NISN • $barcodeReadyCount Kode Balok • $cardReadyCount Kartu Siswa siap",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = { onGenerateBarcodes(filtered) {} },
                                        enabled = !isBusy && nisnReadyCount > 0,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("bulk_generate_barcode_button")
                                    ) {
                                        Icon(Icons.Rounded.QrCode2, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Kode Balok Massal")
                                    }
                                    Button(
                                        onClick = { onGenerateStudentCards(filtered) {} },
                                        enabled = !isBusy && nisnReadyCount > 0,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("bulk_generate_card_button")
                                    ) {
                                        Icon(Icons.Rounded.CreditCard, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Kartu Siswa Massal")
                                    }
                                }
                                if (cardReadyCount > 0) {
                                    OutlinedButton(
                                        onClick = {
                                            val slug = selectedClass.ifBlank { "semua_kelas" }.lowercase()
                                            bulkPdfCardLauncher.launch("kartu_siswa_${slug}.pdf")
                                        },
                                        enabled = !isBusy && !isExportingBulkPdf,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("bulk_download_card_pdf_button")
                                    ) {
                                        Icon(Icons.Rounded.PictureAsPdf, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (isExportingBulkPdf) "Menyiapkan PDF..."
                                            else "Unduh Kartu Siswa Massal (PDF • $cardReadyCount Kartu)"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "strict_login_banner") {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.LockPerson, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Gerbang Login Ketat Aktif: Hanya email yang terdaftar dan berstatus Aktif di akun Admin yang dapat masuk ke aplikasi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                if (activeRole == UserRole.ADMIN &&
                    accounts.none { it.email.equals(AppConstants.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) }
                ) {
                    item(key = "primary_admin_card") {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            ),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Admin Utama Sekolah", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = AppConstants.BOOTSTRAPPED_ADMIN_EMAIL,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StatusBadge("Admin Utama", BadgeTone.PRIMARY)
                                        StatusBadge("Login Aktif", BadgeTone.SUCCESS)
                                    }
                                }
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_accounts") {
                        EmptyStateCard(
                            title = "Belum Ada Akun ${activeRole.label}",
                            description = if (activeRole == UserRole.ADMIN) {
                                "Tekan tombol Tambah atau + untuk mendaftarkan Admin sekolah tambahan (maksimal 20 Admin)."
                            } else {
                                "Tekan tombol + di kanan bawah atau gunakan Impor Excel untuk menambahkan akun ${activeRole.label}."
                            },
                            icon = Icons.Rounded.People
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { acc ->
                        val isBootstrapped = acc.email.equals(AppConstants.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
                        val isSelf = currentUserEmail.isNotBlank() && acc.email.equals(currentUserEmail.trim(), ignoreCase = true)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Base64Avatar(acc.facePhotoBase64, acc.fullName, size = 48.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(acc.fullName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = if (acc.username.isNotBlank()) {
                                                "@${acc.username} • ${acc.email}"
                                            } else {
                                                acc.email
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (acc.roleEnum() == UserRole.ADMIN) {
                                                StatusBadge(
                                                    if (isBootstrapped) "Admin Utama" else "Admin Sekolah",
                                                    BadgeTone.PRIMARY
                                                )
                                            }
                                            if (isSelf) {
                                                StatusBadge("Akun Anda", BadgeTone.PRIMARY)
                                            }
                                            if (acc.className.isNotBlank()) {
                                                StatusBadge("Kelas ${acc.className}", BadgeTone.PRIMARY)
                                            }
                                            if (acc.identityNumber.isNotBlank()) {
                                                StatusBadge(
                                                    if (acc.roleEnum() == UserRole.SISWA) "NISN ${acc.identityNumber}" else "NIP ${acc.identityNumber}",
                                                    BadgeTone.NEUTRAL
                                                )
                                            }
                                            if (acc.roleEnum() == UserRole.SISWA) {
                                                StatusBadge(acc.religion, BadgeTone.NEUTRAL)
                                                if (acc.barcodeValue.isNotBlank()) {
                                                    StatusBadge("Kode Balok Siap", BadgeTone.SUCCESS)
                                                }
                                                if (acc.studentCardEnabled) {
                                                    StatusBadge("Kartu Siap", BadgeTone.PRIMARY)
                                                }
                                            }
                                            StatusBadge(
                                                if (acc.webPasswordHash.isNotBlank()) "Sandi Login Aktif" else "Sandi Belum Diatur",
                                                if (acc.webPasswordHash.isNotBlank()) BadgeTone.PRIMARY else BadgeTone.WARNING
                                            )
                                            StatusBadge(
                                                if (acc.active) "Login Aktif" else "Login Nonaktif",
                                                if (acc.active) BadgeTone.SUCCESS else BadgeTone.DANGER
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = acc.active,
                                        onCheckedChange = { checked -> onToggleActive(acc, checked) },
                                        enabled = !isBusy && !isBootstrapped && !isSelf,
                                        modifier = Modifier.testTag("toggle_active_${acc.id}")
                                    )
                                    IconButton(onClick = {
                                        editingAccount = acc
                                        showCreateDialog = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit ${acc.fullName}")
                                    }
                                    if (!isBootstrapped && !isSelf) {
                                        IconButton(onClick = { pendingDelete = acc }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Hapus ${acc.fullName}",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }

                                if (acc.roleEnum() == UserRole.SISWA) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                val nisn = acc.identityNumber.trim()
                                                if (nisn.isBlank()) {
                                                    onMessage("Isi NISN siswa terlebih dahulu agar Kode Balok dapat dibuat.")
                                                    return@OutlinedButton
                                                }
                                                if (acc.barcodeValue.isBlank()) {
                                                    onGenerateBarcodes(listOf(acc)) {
                                                        previewBarcodeStudent = acc.copy(barcodeValue = nisn)
                                                    }
                                                } else {
                                                    previewBarcodeStudent = acc
                                                }
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("student_barcode_btn_${acc.id}")
                                        ) {
                                            Icon(Icons.Rounded.QrCode2, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (acc.barcodeValue.isBlank()) "Buat Kode Balok" else "Kode Balok")
                                        }
                                        FilledTonalButton(
                                            onClick = {
                                                val nisn = acc.identityNumber.trim()
                                                if (nisn.isBlank()) {
                                                    onMessage("Isi NISN siswa terlebih dahulu sebelum membuat Kartu Siswa.")
                                                    return@FilledTonalButton
                                                }
                                                if (!acc.studentCardEnabled) {
                                                    onGenerateStudentCards(listOf(acc)) {
                                                        previewCardStudent = acc.copy(
                                                            barcodeValue = acc.barcodeValue.ifBlank { nisn },
                                                            studentCardEnabled = true
                                                        )
                                                    }
                                                } else {
                                                    previewCardStudent = acc
                                                }
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("student_card_btn_${acc.id}")
                                        ) {
                                            Icon(Icons.Rounded.CreditCard, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (!acc.studentCardEnabled) "Buat Kartu Siswa" else "Kartu Siswa")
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

    if (showCreateDialog) {
        AccountEditorDialog(
            existing = editingAccount,
            defaultRole = activeRole,
            currentUserEmail = currentUserEmail,
            isBusy = isBusy,
            onDismiss = { showCreateDialog = false },
            onSave = { name, username, email, role, idNum, cls, religion, gender, webPassword ->
                onSaveAccount(editingAccount, name, username, email, role, idNum, cls, religion, gender, webPassword) {
                    showCreateDialog = false
                }
            }
        )
    }

    if (excelImportResult != null) {
        ExcelImportPreviewDialog(
            result = excelImportResult!!,
            isBusy = isBusy,
            onDismiss = { excelImportResult = null },
            onConfirmImport = { selectedRows ->
                onImportAccountsBulk(selectedRows) {
                    excelImportResult = null
                }
            }
        )
    }

    if (previewBarcodeStudent != null) {
        BarcodePreviewDialog(
            student = previewBarcodeStudent!!,
            schoolName = schoolName,
            onDismiss = { previewBarcodeStudent = null },
            onMessage = onMessage
        )
    }

    if (previewCardStudent != null) {
        StudentCardPreviewAndExportDialog(
            student = previewCardStudent!!,
            schoolName = schoolName,
            onDismiss = { previewCardStudent = null },
            onMessage = onMessage
        )
    }

    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus Akun?") },
            text = { Text("Akun ${pendingDelete!!.fullName} (${pendingDelete!!.roleEnum().label}) akan dihapus permanen.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteAccount(pendingDelete!!)
                    pendingDelete = null
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun BarcodePreviewDialog(
    student: UserAccount,
    schoolName: String,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nisn = BarcodeAndCardGenerator.resolveBarcodeContent(student)
    val barcodeBmp = remember(nisn) {
        BarcodeAndCardGenerator.generateCode128Bitmap(nisn, width = 760, height = 180)
    }
    val pngSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        BarcodeAndCardGenerator.exportBarcodePng(out, nisn, student.fullName, schoolName)
                    } ?: error("Tidak dapat membuka berkas tujuan.")
                }
            }
            res.onSuccess { onMessage("Kode Balok (PNG) berhasil diunduh.") }
                .onFailure { onMessage(it.localizedMessage ?: "Gagal menyimpan Kode Balok.") }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kode Balok NISN") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(student.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Kelas ${student.className} • NISN $nisn", style = MaterialTheme.typography.bodySmall)
                if (barcodeBmp != null) {
                    Image(
                        bitmap = barcodeBmp.asImageBitmap(),
                        contentDescription = "Kode Balok NISN $nisn",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                Text(
                    text = nisn,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { pngSaver.launch("kode_balok_${nisn.ifBlank { "siswa" }}.png") },
                enabled = barcodeBmp != null
            ) {
                Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Unduh PNG")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun ExcelImportPreviewDialog(
    result: ExcelImportResult,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmImport: (List<ParsedAccountRow>) -> Unit
) {
    val checkedMap = remember(result) {
        mutableStateMapOf<Int, Boolean>().apply {
            result.validRows.forEach { put(it.rowNumber, true) }
        }
    }
    val chosenRows = result.validRows.filter { checkedMap[it.rowNumber] == true }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pratinjau Impor Excel") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Ditemukan ${result.validRows.size} baris valid untuk diimpor ke akun sekolah.",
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
                        text = "Tidak ada data valid yang dapat diimpor. Periksa kembali format Excel Anda.",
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
                                    text = "${row.fullName} (${row.role.label})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = buildString {
                                        append(row.email)
                                        if (row.className.isNotBlank()) append(" • Kelas ${row.className}")
                                        if (row.identityNumber.isNotBlank()) append(" • ${row.identityNumber}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Login: @${row.username.ifBlank { "-" }} • ${if (row.webPassword.isNotBlank()) "Kata sandi diatur" else "Kata sandi kosong"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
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
                modifier = Modifier.testTag("confirm_excel_import_button")
            ) {
                Text("Impor ${chosenRows.size} Akun")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountEditorDialog(
    existing: UserAccount?,
    defaultRole: UserRole,
    currentUserEmail: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, UserRole, String, String, String, String, String) -> Unit
) {
    var role by remember { mutableStateOf(existing?.roleEnum() ?: defaultRole) }
    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var username by remember { mutableStateOf(existing?.username ?: "") }
    var webPassword by remember { mutableStateOf("") }
    var showWebPassword by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var identityNumber by remember { mutableStateOf(existing?.identityNumber ?: "") }
    var className by remember { mutableStateOf(existing?.className ?: if (defaultRole == UserRole.SISWA || defaultRole == UserRole.WALI_KELAS) "7A" else "") }
    var religion by remember { mutableStateOf(existing?.religion ?: "Islam") }
    var gender by remember { mutableStateOf(existing?.gender ?: "Laki-laki") }

    var showReligionMenu by remember { mutableStateOf(false) }
    var showClassMenu by remember { mutableStateOf(false) }
    var showGenderMenu by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val isBootstrappedExisting = existing?.email?.equals(AppConstants.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) == true
    val isSelfExisting = currentUserEmail.isNotBlank() && existing?.email?.equals(currentUserEmail.trim(), ignoreCase = true) == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Buat Akun ${role.label}" else "Edit Akun ${role.label}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Peran Akun",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UserRole.entries.forEach { option ->
                        FilterChip(
                            selected = role == option,
                            enabled = !isBootstrappedExisting && !isSelfExisting,
                            onClick = {
                                role = option
                                if ((option == UserRole.SISWA || option == UserRole.WALI_KELAS) && className.isBlank()) {
                                    className = "7A"
                                }
                            },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("account_role_chip_${option.name.lowercase()}")
                        )
                    }
                }
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Nama Lengkap") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_name_input")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.lowercase().replace(" ", "") },
                    label = { Text("Username Login") },
                    placeholder = {
                        Text(
                            when (role) {
                                UserRole.ADMIN -> "mis. admin2"
                                UserRole.GURU_BK -> "mis. gurubk"
                                UserRole.PERPUSTAKAAN -> "mis. perpus1"
                                UserRole.SISWA -> "mis. andi.siswa7a"
                                UserRole.WALI_KELAS -> "mis. walikelas7a"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_username_input")
                )
                OutlinedTextField(
                    value = webPassword,
                    onValueChange = { webPassword = it },
                    label = {
                        Text(
                            if (existing?.webPasswordHash?.isNotBlank() == true) {
                                "Kata Sandi Baru (opsional)"
                            } else {
                                "Kata Sandi Login"
                            }
                        )
                    },
                    placeholder = { Text("Minimal 6 karakter") },
                    supportingText = {
                        Text(
                            if (existing?.webPasswordHash?.isNotBlank() == true) {
                                "Kosongkan jika tidak ingin mengubah kata sandi yang tersimpan. Pengguna dapat mengganti username & kata sandi sendiri setelah masuk."
                            } else {
                                "Dipakai ${role.label} untuk masuk dengan Username & Kata Sandi. Akun baru dapat langsung mengganti username & sandinya saat pertama kali masuk."
                            }
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showWebPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showWebPassword = !showWebPassword }) {
                            Icon(
                                imageVector = if (showWebPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showWebPassword) "Sembunyikan kata sandi" else "Tampilkan kata sandi"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("account_web_password_input")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    enabled = !isBootstrappedExisting,
                    label = {
                        Text(
                            when (role) {
                                UserRole.SISWA -> "Email Google Siswa"
                                UserRole.ADMIN -> "Email Google Admin"
                                else -> "Email Google (untuk Masuk dengan Google)"
                            }
                        )
                    },
                    placeholder = {
                        Text(
                            when (role) {
                                UserRole.SISWA -> "mis. siswa@gmail.com"
                                UserRole.ADMIN -> "mis. admin2@gmail.com"
                                UserRole.PERPUSTAKAAN -> "mis. perpus@gmail.com"
                                else -> "mis. guru@gmail.com"
                            }
                        )
                    },
                    supportingText = when (role) {
                        UserRole.SISWA -> {
                            { Text("Siswa dapat masuk dengan Username/Kata Sandi atau Email Google ini.") }
                        }
                        UserRole.ADMIN -> {
                            { Text("Email Google ini otomatis mendapat hak akses Admin penuh.") }
                        }
                        UserRole.PERPUSTAKAAN -> {
                            { Text("Akun Perpustakaan mengelola katalog buku & menyetujui peminjaman buku siswa.") }
                        }
                        else -> null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_email_input")
                )
                OutlinedTextField(
                    value = identityNumber,
                    onValueChange = { identityNumber = it },
                    label = {
                        Text(
                            when (role) {
                                UserRole.SISWA -> "NISN Siswa"
                                UserRole.ADMIN -> "NIP / ID Admin (opsional)"
                                UserRole.PERPUSTAKAAN -> "NIP / ID Petugas Perpus (opsional)"
                                else -> "NIP Guru"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_id_input")
                )

                if (role == UserRole.SISWA || role == UserRole.WALI_KELAS) {
                    Box {
                        OutlinedTextField(
                            value = className,
                            onValueChange = { className = it.uppercase() },
                            label = { Text(if (role == UserRole.WALI_KELAS) "Kelas yang Diampu (mis. 7A)" else "Kelas (mis. 7A)") },
                            singleLine = true,
                            trailingIcon = {
                                TextButton(onClick = { showClassMenu = true }) { Text("Pilih") }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("account_class_input")
                        )
                        DropdownMenu(expanded = showClassMenu, onDismissRequest = { showClassMenu = false }) {
                            AppConstants.DEFAULT_CLASSES.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text("Kelas $c") },
                                    onClick = {
                                        className = c
                                        showClassMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (role == UserRole.SISWA) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { showReligionMenu = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Agama: $religion")
                            }
                            DropdownMenu(expanded = showReligionMenu, onDismissRequest = { showReligionMenu = false }) {
                                AppConstants.RELIGIONS.forEach { rel ->
                                    DropdownMenuItem(
                                        text = { Text(rel) },
                                        onClick = {
                                            religion = rel
                                            showReligionMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { showGenderMenu = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(gender)
                            }
                            DropdownMenu(expanded = showGenderMenu, onDismissRequest = { showGenderMenu = false }) {
                                AppConstants.GENDERS.forEach { g ->
                                    DropdownMenuItem(
                                        text = { Text(g) },
                                        onClick = {
                                            gender = g
                                            showGenderMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (localError != null) {
                    Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (fullName.trim().length < 2) {
                        localError = "Nama lengkap minimal 2 karakter."
                        return@Button
                    }
                    if (!email.contains("@") || email.trim().length < 5) {
                        localError = "Masukkan email Google yang valid."
                        return@Button
                    }
                    if ((role == UserRole.SISWA || role == UserRole.WALI_KELAS) && className.isBlank()) {
                        localError = "Kelas wajib diisi."
                        return@Button
                    }
                    val cleanUname = username.trim().lowercase().replace(" ", "")
                    if (cleanUname.isNotBlank() && (cleanUname.length < 3 || !cleanUname.matches(Regex("^[a-z0-9._-]+$")))) {
                        localError = "Username minimal 3 karakter (huruf kecil, angka, titik, _, -)."
                        return@Button
                    }
                    if (webPassword.isNotBlank() && webPassword.length < 6) {
                        localError = "Kata sandi login minimal 6 karakter."
                        return@Button
                    }
                    onSave(
                        fullName,
                        cleanUname,
                        email,
                        role,
                        identityNumber,
                        className,
                        religion,
                        gender,
                        webPassword
                    )
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("save_account_button")
            ) {
                Text("Simpan Akun")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

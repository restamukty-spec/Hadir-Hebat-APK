package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.biometric.ImageUtils
import com.example.data.model.NameCorrectionRequest
import com.example.data.model.NameCorrectionStatus
import com.example.data.model.UserAccount
import com.example.ui.components.AccountCredentialsSettingsCard
import com.example.ui.components.BadgeTone
import com.example.ui.components.Base64Avatar
import com.example.ui.components.Base64PhotoCard
import com.example.ui.components.StatusBadge
import com.example.util.BarcodeAndCardGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun StudentProfileScreen(
    student: UserAccount,
    schoolName: String,
    nameCorrections: List<NameCorrectionRequest>,
    isBusy: Boolean,
    isLocalUsernameSession: Boolean = false,
    onSaveCredentials: ((newUsername: String, newPassword: String, newEmail: String, onDone: () -> Unit) -> Unit)? = null,
    onSubmitNameCorrection: (
        requestedFullName: String,
        documentType: String,
        documentPhotoBase64: String,
        onDone: () -> Unit
    ) -> Unit,
    onMessage: (String) -> Unit
) {
    var showCorrectionDialog by remember { mutableStateOf(false) }
    var showStudentCardDialog by remember { mutableStateOf(false) }

    val myCorrections = remember(nameCorrections, student.id, student.email) {
        nameCorrections.filter {
            it.studentAccountId == student.id ||
                it.studentEmail.equals(student.email, ignoreCase = true)
        }.sortedByDescending { it.createdAt?.seconds ?: 0L }
    }
    val hasPendingCorrection = remember(myCorrections) {
        myCorrections.any { it.statusEnum() == NameCorrectionStatus.MENUNGGU }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "student_profile_header") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth().testTag("student_profile_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Base64Avatar(
                            base64 = student.facePhotoBase64,
                            contentDescription = "Foto wajah siswa ${student.fullName}",
                            size = 84.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = student.fullName.ifBlank { "-" },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "NISN: ${student.identityNumber.ifBlank { "-" }}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Kelas ${student.className.ifBlank { "-" }} • ${student.religion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProfileInfoRow("Username", if (student.username.isNotBlank()) "@${student.username}" else "Belum diatur")
                        ProfileInfoRow("Email Akun", student.email)
                        ProfileInfoRow("NISN", student.identityNumber.ifBlank { "Belum diisi Admin" })
                        ProfileInfoRow("Jenis Kelamin", student.gender.ifBlank { "-" })
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Foto Biometrik Wajah",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            StatusBadge(
                                text = if (student.facePhotoBase64.isNotBlank()) "Foto Terekam" else "Belum Terekam",
                                tone = if (student.facePhotoBase64.isNotBlank()) BadgeTone.SUCCESS else BadgeTone.WARNING
                            )
                        }
                    }
                }
            }
        }

        if (onSaveCredentials != null) {
            item(key = "student_credentials_settings") {
                AccountCredentialsSettingsCard(
                    account = student,
                    fallbackEmail = student.email,
                    isBusy = isBusy,
                    isLocalUsernameSession = isLocalUsernameSession,
                    onSaveCredentials = onSaveCredentials
                )
            }
        }

        item(key = "name_correction_card") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Perbaikan Nama Sesuai Data Kependudukan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Jika nama akun belum sesuai Kartu Keluarga (KK) atau Akte Kelahiran, ajukan pembetulan nama disertai foto/scan dokumen. Pengajuan langsung masuk ke Admin sekolah.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { showCorrectionDialog = true },
                        enabled = !isBusy && !hasPendingCorrection,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_name_correction_dialog_button")
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (hasPendingCorrection) "Pengajuan Menunggu Verifikasi Admin"
                            else "Ajukan Perbaikan Nama"
                        )
                    }
                }
            }
        }

        if (myCorrections.isNotEmpty()) {
            item(key = "my_corrections_header") {
                Text(
                    text = "Riwayat Pengajuan Perbaikan Nama",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(myCorrections, key = { it.id }) { req ->
                val tone = when (req.statusEnum()) {
                    NameCorrectionStatus.DISETUJUI -> BadgeTone.SUCCESS
                    NameCorrectionStatus.DITOLAK -> BadgeTone.DANGER
                    NameCorrectionStatus.MENUNGGU -> BadgeTone.WARNING
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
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
                            Text(
                                text = req.requestedFullName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusBadge(req.statusEnum().label, tone)
                        }
                        Text(
                            text = "Nama sebelumnya: ${req.currentFullName} • Dokumen: ${req.documentType}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (req.reviewNote.isNotBlank()) {
                            Text(
                                text = "Catatan Admin: ${req.reviewNote}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (req.documentPhotoBase64.isNotBlank()) {
                            Base64PhotoCard(
                                base64 = req.documentPhotoBase64,
                                contentDescription = "Scan dokumen ${req.documentType}",
                                height = 140.dp
                            )
                        }
                    }
                }
            }
        }

        // Pilihan Kartu Siswa di bagian bawah Menu Profil
        item(key = "student_card_menu_bottom") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (student.studentCardEnabled) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    }
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.CreditCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = "Kartu Siswa",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (student.studentCardEnabled) {
                                        "Kartu resmi dengan Foto, Nama, NISN & Kode Balok siap diunduh."
                                    } else {
                                        "Menunggu Admin membuat Kartu Siswa pada menu Akun Siswa."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusBadge(
                            text = if (student.studentCardEnabled) "Tersedia" else "Belum Dibuat",
                            tone = if (student.studentCardEnabled) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                        )
                    }

                    Button(
                        onClick = {
                            if (student.studentCardEnabled) {
                                showStudentCardDialog = true
                            } else {
                                onMessage("Kartu Siswa belum dibuat oleh Admin. Hubungi Admin untuk membuatkan Kartu Siswa Anda.")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("student_card_menu_button")
                    ) {
                        Icon(Icons.Rounded.Badge, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Lihat & Unduh Kartu Siswa")
                    }
                }
            }
        }
    }

    if (showCorrectionDialog) {
        NameCorrectionSubmissionDialog(
            currentName = student.fullName,
            isBusy = isBusy,
            onDismiss = { showCorrectionDialog = false },
            onSubmit = { requestedName, docType, docPhoto ->
                onSubmitNameCorrection(requestedName, docType, docPhoto) {
                    showCorrectionDialog = false
                }
            },
            onMessage = onMessage
        )
    }

    if (showStudentCardDialog) {
        StudentCardPreviewAndExportDialog(
            student = student,
            schoolName = schoolName,
            onDismiss = { showStudentCardDialog = false },
            onMessage = onMessage
        )
    }
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NameCorrectionSubmissionDialog(
    currentName: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (requestedName: String, docType: String, docPhotoBase64: String) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var requestedName by remember { mutableStateOf(currentName) }
    var documentType by remember { mutableStateOf("Kartu Keluarga (KK)") }
    var docPhotoBase64 by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp: Bitmap? ->
        if (bmp != null) {
            docPhotoBase64 = ImageUtils.bitmapToBase64Jpeg(bmp, maxDim = 720, quality = 75, maxBase64Len = 175000)
            localError = null
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val encoded = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return@use null
                val b64 = ImageUtils.bitmapToBase64Jpeg(bmp, maxDim = 720, quality = 75, maxBase64Len = 175000)
                bmp.recycle()
                b64
            }
        }.getOrNull()
        if (!encoded.isNullOrBlank()) {
            docPhotoBase64 = encoded
            localError = null
        } else {
            onMessage("Gagal membaca foto dokumen dari galeri.")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajukan Perbaikan Nama") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Nama tercatat saat ini: $currentName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = requestedName,
                    onValueChange = { requestedName = it; localError = null },
                    label = { Text("Nama Betul Sesuai KK / Akte") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("name_correction_input")
                )
                Text(
                    text = "Dokumen Pendukung",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Kartu Keluarga (KK)", "Akte Kelahiran", "KK & Akte").forEach { opt ->
                        FilterChip(
                            selected = documentType == opt,
                            onClick = { documentType = opt },
                            label = { Text(opt) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { cameraLauncher.launch(null) },
                        modifier = Modifier.weight(1f).testTag("name_correction_camera_btn")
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
                        modifier = Modifier.weight(1f).testTag("name_correction_gallery_btn")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pilih Scan")
                    }
                }
                if (docPhotoBase64.isNotBlank()) {
                    Base64PhotoCard(
                        base64 = docPhotoBase64,
                        contentDescription = "Preview Foto Scan KK/Akte",
                        height = 170.dp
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
                    val trimmed = requestedName.trim()
                    when {
                        trimmed.length < 2 -> localError = "Masukkan nama lengkap yang valid (minimal 2 karakter)."
                        docPhotoBase64.isBlank() -> localError = "Wajib melampirkan foto atau scan KK / Akte Kelahiran."
                        else -> onSubmit(trimmed, documentType, docPhotoBase64)
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("submit_name_correction_button")
            ) {
                Text("Kirim ke Admin")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun StudentCardPreviewAndExportDialog(
    student: UserAccount,
    schoolName: String,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isExporting by remember { mutableStateOf(false) }

    val cardBitmap = remember(student, schoolName) {
        BarcodeAndCardGenerator.renderStudentCardBitmap(student, schoolName)
    }
    val fileSlug = remember(student) {
        (student.identityNumber.ifBlank { student.fullName })
            .replace(Regex("[^A-Za-z0-9_-]+"), "_")
            .trim('_')
            .ifBlank { "siswa" }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExporting = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        BarcodeAndCardGenerator.exportStudentCardsPdf(out, listOf(student), schoolName)
                    } ?: error("Gagal membuka berkas PDF tujuan.")
                }
            }
            isExporting = false
            res.onSuccess { onMessage("Kartu Siswa (PDF) berhasil disimpan.") }
                .onFailure { onMessage(it.localizedMessage ?: "Gagal menyimpan PDF.") }
        }
    }

    val pngLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExporting = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        BarcodeAndCardGenerator.exportStudentCardPng(out, student, schoolName)
                    } ?: error("Gagal membuka berkas PNG tujuan.")
                }
            }
            isExporting = false
            res.onSuccess { onMessage("Kartu Siswa (PNG) berhasil disimpan.") }
                .onFailure { onMessage(it.localizedMessage ?: "Gagal menyimpan PNG.") }
        }
    }

    val jpegLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExporting = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        BarcodeAndCardGenerator.exportStudentCardJpeg(out, student, schoolName)
                    } ?: error("Gagal membuka berkas JPEG tujuan.")
                }
            }
            isExporting = false
            res.onSuccess { onMessage("Kartu Siswa (JPEG) berhasil disimpan.") }
                .onFailure { onMessage(it.localizedMessage ?: "Gagal menyimpan JPEG.") }
        }
    }

    val jpgLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExporting = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        BarcodeAndCardGenerator.exportStudentCardJpeg(out, student, schoolName)
                    } ?: error("Gagal membuka berkas JPG tujuan.")
                }
            }
            isExporting = false
            res.onSuccess { onMessage("Kartu Siswa (JPG) berhasil disimpan.") }
                .onFailure { onMessage(it.localizedMessage ?: "Gagal menyimpan JPG.") }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kartu Siswa Resmi") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    bitmap = cardBitmap.asImageBitmap(),
                    contentDescription = "Kartu Siswa ${student.fullName}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1050f / 660f)
                        .clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Fit
                )
                Text(
                    text = "Pilih format unduhan Kartu Siswa:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { pdfLauncher.launch("kartu_siswa_${fileSlug}.pdf") },
                        enabled = !isExporting,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("download_card_pdf_btn")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF")
                    }
                    FilledTonalButton(
                        onClick = { pngLauncher.launch("kartu_siswa_${fileSlug}.png") },
                        enabled = !isExporting,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("download_card_png_btn")
                    ) {
                        Icon(Icons.Rounded.Image, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PNG")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { jpegLauncher.launch("kartu_siswa_${fileSlug}.jpeg") },
                        enabled = !isExporting,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("download_card_jpeg_btn")
                    ) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("JPEG")
                    }
                    OutlinedButton(
                        onClick = { jpgLauncher.launch("kartu_siswa_${fileSlug}.jpg") },
                        enabled = !isExporting,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("download_card_jpg_btn")
                    ) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("JPG")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

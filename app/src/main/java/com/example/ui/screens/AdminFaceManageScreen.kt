package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.biometric.CollisionCheckResult
import com.example.biometric.FaceBiometricEngine
import com.example.biometric.FaceExtractionResult
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.ui.components.BadgeTone
import com.example.ui.components.Base64Avatar
import com.example.ui.components.CameraCaptureCard
import com.example.ui.components.ClassFilterBar
import com.example.ui.components.CollapsibleFilterSection
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusBadge
import com.example.util.AdminSoundNotifier
import kotlinx.coroutines.launch

@Composable
fun AdminFaceManageScreen(
    accounts: List<UserAccount>,
    isBusy: Boolean,
    onEnrollFace: (UserAccount, List<Double>, String, () -> Unit) -> Unit,
    onClearFace: (UserAccount) -> Unit,
    connectedDeviceCount: Int = 0,
    onOpenFaceDevices: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val students = remember(accounts) {
        accounts.filter { it.role == UserRole.SISWA.name }.sortedBy { it.className + it.fullName }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedClass by remember { mutableStateOf("") }
    var selectedStudent by remember { mutableStateOf<UserAccount?>(null) }
    var isExtracting by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var collisionWarning by remember { mutableStateOf<CollisionCheckResult?>(null) }
    var pendingCapture by remember { mutableStateOf<Pair<List<Double>, String>?>(null) }

    val availableClasses = remember(students) {
        students.map { it.className.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val filtered = remember(students, searchQuery, selectedClass) {
        students.filter { stu ->
            (selectedClass.isBlank() || stu.className.equals(selectedClass, ignoreCase = true)) &&
                (searchQuery.isBlank() ||
                    stu.fullName.contains(searchQuery, ignoreCase = true) ||
                    stu.className.contains(searchQuery, ignoreCase = true) ||
                    stu.identityNumber.contains(searchQuery, ignoreCase = true))
        }
    }

    if (selectedStudent != null) {
        val target = selectedStudent!!
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    selectedStudent = null
                    feedbackError = null
                    collisionWarning = null
                    pendingCapture = null
                }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali")
                }
                Spacer(Modifier.width(4.dp))
                Column {
                    Text("Rekam Wajah Biometrik", style = MaterialTheme.typography.titleLarge)
                    Text("${target.fullName} • Kelas ${target.className}", style = MaterialTheme.typography.bodySmall)
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Base64Avatar(target.facePhotoBase64, "Foto ${target.fullName}", size = 52.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(target.fullName, style = MaterialTheme.typography.titleSmall)
                        Text("NISN: ${target.identityNumber.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Sistem otomatis mengecek kemiripan dengan siswa lain agar wajah tidak tertukar.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            CameraCaptureCard(
                title = "Ambil Foto Wajah Siswa",
                captureButtonLabel = "Pindai & Verifikasi Wajah",
                isProcessing = isExtracting || isBusy,
                defaultFrontCamera = false,
                onBitmapCaptured = { bitmap ->
                    scope.launch {
                        isExtracting = true
                        feedbackError = null
                        collisionWarning = null
                        pendingCapture = null
                        when (val res = FaceBiometricEngine.extractBiometricProfile(bitmap)) {
                            is FaceExtractionResult.Rejected -> {
                                feedbackError = res.reason
                            }
                            is FaceExtractionResult.Success -> {
                                val collision = FaceBiometricEngine.checkEnrollmentCollision(
                                    probe = res.embedding,
                                    targetStudentId = target.id,
                                    enrolledStudents = students
                                )
                                if (collision.hasCollision) {
                                    collisionWarning = collision
                                    pendingCapture = res.embedding to res.faceThumbnailBase64
                                } else {
                                    onEnrollFace(target, res.embedding, res.faceThumbnailBase64) {
                                        AdminSoundNotifier.playFaceEnrollSuccessSound(context)
                                        selectedStudent = null
                                    }
                                }
                            }
                        }
                        bitmap.recycle()
                        isExtracting = false
                    }
                }
            )

            if (feedbackError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = feedbackError!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            if (collisionWarning != null && collisionWarning!!.conflictingStudent != null) {
                val conflict = collisionWarning!!.conflictingStudent!!
                val pct = (collisionWarning!!.similarity * 100).toInt()
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Peringatan: Wajah Terdeteksi Mirip Siswa Lain!",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Base64Avatar(conflict.facePhotoBase64, conflict.fullName, size = 44.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Cocok $pct% dengan: ${conflict.fullName} (Kelas ${conflict.className})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "Pastikan siswa di depan kamera adalah ${target.fullName} agar wajah tidak tertukar.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    collisionWarning = null
                                    pendingCapture = null
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Ulangi Foto")
                            }
                            Button(
                                onClick = {
                                    pendingCapture?.let { (emb, thumb) ->
                                        onEnrollFace(target, emb, thumb) {
                                            AdminSoundNotifier.playFaceEnrollSuccessSound(context)
                                            collisionWarning = null
                                            pendingCapture = null
                                            selectedStudent = null
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Tetap Simpan")
                            }
                        }
                    }
                }
            }
        }
        return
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
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali")
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Kelola Wajah Biometrik", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Rekam & verifikasi wajah per siswa agar tidak tertukar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusBadge("${filtered.count { it.faceEnrolled }}/${filtered.size} Terekam", BadgeTone.PRIMARY)
        }

        if (onOpenFaceDevices != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Sensors, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Perekaman via Alat Face Recognition", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (connectedDeviceCount > 0) {
                                    "$connectedDeviceCount jalur alat aktif siap mengirim hasil rekam wajah real-time."
                                } else {
                                    "Sambungkan alat eksternal agar perekaman wajah langsung masuk ke aplikasi."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onOpenFaceDevices,
                        modifier = Modifier.testTag("face_manage_open_devices_button")
                    ) {
                        Text(if (connectedDeviceCount > 0) "Kelola" else "Hubungkan")
                    }
                }
            }
        }

        val activeFaceFilterCount = listOf(
            searchQuery.isNotBlank(),
            selectedClass.isNotBlank()
        ).count { it }
        val faceFilterSummary = listOfNotNull(
            selectedClass.takeIf { it.isNotBlank() }?.let { "Kelas $it" },
            searchQuery.trim().takeIf { it.isNotBlank() }?.let { "Cari: \"$it\"" }
        ).ifEmpty { listOf("${filtered.size} siswa ditampilkan") }.joinToString(" • ")

        CollapsibleFilterSection(
            title = "Filter & Pencarian Siswa",
            activeSummary = faceFilterSummary,
            activeCount = activeFaceFilterCount,
            onReset = {
                searchQuery = ""
                selectedClass = ""
            },
            testTag = "admin_face_filter_toggle"
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari nama, NISN, atau kelas...") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("face_search_input")
            )

            if (availableClasses.isNotEmpty()) {
                ClassFilterBar(
                    selectedClass = selectedClass,
                    availableClasses = availableClasses,
                    onClassSelected = { selectedClass = it },
                    testTagPrefix = "face_class"
                )
            }
        }

        if (filtered.isEmpty()) {
            EmptyStateCard(
                title = "Belum Ada Akun Siswa",
                description = "Tambahkan akun siswa terlebih dahulu di menu Pembuatan Akun Siswa untuk merekam wajah biometrik.",
                icon = Icons.Rounded.FaceRetouchingNatural
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered, key = { it.id }) { student ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Base64Avatar(student.facePhotoBase64, "Wajah ${student.fullName}", size = 54.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(student.fullName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Kelas ${student.className} • NISN ${student.identityNumber.ifBlank { "-" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                StatusBadge(
                                    text = if (student.faceEnrolled) "Biometrik Terekam" else "Belum Direkam",
                                    tone = if (student.faceEnrolled) BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                FilledTonalButton(
                                    onClick = { selectedStudent = student },
                                    modifier = Modifier.testTag("enroll_face_${student.id}")
                                ) {
                                    Text(if (student.faceEnrolled) "Ubah" else "Rekam")
                                }
                                if (student.faceEnrolled) {
                                    IconButton(onClick = { onClearFace(student) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Hapus wajah ${student.fullName}",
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

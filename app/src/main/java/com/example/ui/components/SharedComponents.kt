package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.biometric.ImageUtils
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusDangerContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import com.example.util.TimeAndPrayerUtils
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@Composable
fun StatTile(
    title: String,
    value: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = contentColor,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

enum class BadgeTone { SUCCESS, WARNING, DANGER, NEUTRAL, PRIMARY }

@Composable
fun StatusBadge(text: String, tone: BadgeTone, modifier: Modifier = Modifier) {
    val (bg, fg) = when (tone) {
        BadgeTone.SUCCESS -> StatusSuccessContainer to StatusSuccess
        BadgeTone.WARNING -> StatusWarningContainer to StatusWarning
        BadgeTone.DANGER -> StatusDangerContainer to StatusDanger
        BadgeTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        BadgeTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun Base64Avatar(
    base64: String,
    contentDescription: String,
    size: Dp = 48.dp
) {
    val bmp = remember(base64) { ImageUtils.decodeBase64ToImageBitmap(base64) }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        Surface(
            modifier = Modifier.size(size),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun Base64PhotoCard(
    base64: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp
) {
    val bmp = remember(base64) { ImageUtils.decodeBase64ToImageBitmap(base64) }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = contentDescription,
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(14.dp)),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    description: String,
    icon: ImageVector = Icons.Rounded.Inbox
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

data class DropdownOption<T>(
    val value: T,
    val label: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> FilterDropdownField(
    label: String,
    selectedLabel: String,
    options: List<DropdownOption<T>>,
    onOptionSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = Icons.Rounded.FilterList,
    selectedValue: T? = null,
    fieldTestTag: String? = null
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            textStyle = MaterialTheme.typography.bodyMedium,
            leadingIcon = if (leadingIcon != null) {
                { Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp)) }
            } else null,
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                .fillMaxWidth()
                .let { base -> if (!fieldTestTag.isNullOrBlank()) base.testTag(fieldTestTag) else base }
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                val isSelected = selectedValue != null && option.value == selectedValue
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.label,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        onOptionSelected(option.value)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun DateMonthFilterBar(
    selectedDate: String,
    selectedMonth: String,
    availableDates: List<String>,
    availableMonths: List<String>,
    onDateSelected: (String) -> Unit,
    onMonthSelected: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val allDates = remember(availableDates) {
        (listOf(TimeAndPrayerUtils.todayDateKeyWib()) + availableDates).distinct().sortedDescending()
    }
    val allMonths = remember(availableMonths) {
        (TimeAndPrayerUtils.recentMonthKeysWib(6) + availableMonths).distinct().sortedDescending()
    }

    val dateOptions = remember(allDates) {
        listOf(DropdownOption("", "Semua Tanggal")) +
            allDates.map { d -> DropdownOption(d, TimeAndPrayerUtils.formatReadableDate(d)) }
    }
    val monthOptions = remember(allMonths) {
        listOf(DropdownOption("", "Semua Bulan")) +
            allMonths.map { m -> DropdownOption(m, TimeAndPrayerUtils.formatReadableMonth(m)) }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterDropdownField(
            label = "Filter Tanggal",
            selectedLabel = if (selectedDate.isBlank()) "Semua Tanggal" else TimeAndPrayerUtils.formatReadableDate(selectedDate),
            options = dateOptions,
            selectedValue = selectedDate,
            onOptionSelected = onDateSelected,
            leadingIcon = Icons.Rounded.DateRange,
            fieldTestTag = "filter_date_chip",
            modifier = Modifier.weight(1f)
        )

        FilterDropdownField(
            label = "Filter Bulan",
            selectedLabel = if (selectedMonth.isBlank()) "Semua Bulan" else TimeAndPrayerUtils.formatReadableMonth(selectedMonth),
            options = monthOptions,
            selectedValue = selectedMonth,
            onOptionSelected = onMonthSelected,
            leadingIcon = Icons.Rounded.CalendarMonth,
            fieldTestTag = "filter_month_chip",
            modifier = Modifier.weight(1f)
        )

        if (selectedDate.isNotBlank() || selectedMonth.isNotBlank()) {
            IconButton(onClick = onClearAll) {
                Icon(Icons.Rounded.Clear, contentDescription = "Reset filter")
            }
        }
    }
}

@Composable
fun ClassFilterBar(
    selectedClass: String,
    availableClasses: List<String>,
    onClassSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "filter_class"
) {
    if (availableClasses.isEmpty()) return
    val options = remember(availableClasses) {
        listOf(DropdownOption("", "Semua Kelas")) +
            availableClasses.map { cls -> DropdownOption(cls, "Kelas $cls") }
    }

    FilterDropdownField(
        label = "Filter Kelas",
        selectedLabel = if (selectedClass.isBlank()) "Semua Kelas" else "Kelas $selectedClass",
        options = options,
        selectedValue = selectedClass,
        onOptionSelected = onClassSelected,
        leadingIcon = Icons.Rounded.School,
        fieldTestTag = "${testTagPrefix}_dropdown_chip",
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun CollapsibleFilterSection(
    modifier: Modifier = Modifier,
    title: String = "Filter & Pencarian",
    activeSummary: String = "",
    activeCount: Int = 0,
    onReset: (() -> Unit)? = null,
    initiallyExpanded: Boolean = false,
    testTag: String = "collapsible_filter_toggle",
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val hasActive = activeCount > 0 || activeSummary.isNotBlank()

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            onClick = { expanded = !expanded },
            color = if (hasActive) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FilterList,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (activeSummary.isNotBlank()) {
                        Text(
                            text = activeSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (activeCount > 0) {
                    StatusBadge(
                        text = "$activeCount aktif",
                        tone = BadgeTone.PRIMARY
                    )
                }
                if (activeCount > 0 && onReset != null) {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("${testTag}_reset")
                    ) {
                        Text("Reset")
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (expanded) "Sembunyikan" else "Tampilkan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Sembunyikan filter" else "Tampilkan filter",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(180))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
    }
}

@Composable
fun CameraCaptureCard(
    title: String,
    captureButtonLabel: String,
    isProcessing: Boolean,
    defaultFrontCamera: Boolean = true,
    onBitmapCaptured: (Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    var lensFacing by remember {
        mutableIntStateOf(
            if (defaultFrontCamera) CameraSelector.LENS_FACING_FRONT
            else CameraSelector.LENS_FACING_BACK
        )
    }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                if (hasCameraPermission) {
                    FilledTonalButton(
                        onClick = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                                CameraSelector.LENS_FACING_BACK
                            } else {
                                CameraSelector.LENS_FACING_FRONT
                            }
                        },
                        modifier = Modifier.testTag("switch_camera_button")
                    ) {
                        Icon(Icons.Rounded.Cameraswitch, contentDescription = "Ganti Kamera", Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (lensFacing == CameraSelector.LENS_FACING_FRONT) "Depan" else "Belakang")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (!hasCameraPermission) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Face, contentDescription = null, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Izinkan akses kamera untuk pemindaian wajah biometrik dan dokumentasi kegiatan.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.testTag("grant_camera_button")
                        ) {
                            Text("Izinkan Kamera")
                        }
                    }
                }
            } else {
                val previewView = remember {
                    PreviewView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                }

                DisposableEffect(lensFacing) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    val executor = ContextCompat.getMainExecutor(context)
                    cameraProviderFuture.addListener({
                        try {
                            val provider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .build()
                            imageCapture = capture
                            val selector = CameraSelector.Builder()
                                .requireLensFacing(lensFacing)
                                .build()
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                            cameraError = null
                        } catch (e: Exception) {
                            cameraError = "Kamera tidak tersedia: ${e.localizedMessage}"
                        }
                    }, executor)

                    onDispose {
                        try {
                            cameraProviderFuture.get().unbindAll()
                        } catch (_: Exception) {
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Viewfinder overlay ring
                    Box(
                        modifier = Modifier
                            .size(185.dp, 225.dp)
                            .border(
                                width = 2.5.dp,
                                color = Color.White.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(90.dp)
                            )
                    )
                    if (cameraError != null) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.75f),
                            modifier = Modifier.padding(16.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = cameraError!!,
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        val cap = imageCapture ?: return@Button
                        cap.takePicture(
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    val bmp = ImageUtils.imageProxyToBitmap(image)
                                    image.close()
                                    if (bmp != null) {
                                        onBitmapCaptured(bmp)
                                    } else {
                                        cameraError = "Gagal membaca gambar dari kamera."
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    cameraError = "Gagal mengambil foto: ${exception.localizedMessage}"
                                }
                            }
                        )
                    },
                    enabled = !isProcessing && cameraError == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("capture_camera_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Memproses Wajah...")
                    } else {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(captureButtonLabel)
                    }
                }
            }
        }
    }
}

enum class FaceScannerTone {
    SCANNING,
    MATCHED,
    WARNING,
    PAUSED
}

@Composable
fun AutoFaceScanCard(
    title: String,
    statusText: String,
    tone: FaceScannerTone,
    isScanningEnabled: Boolean,
    onToggleScanning: () -> Unit,
    defaultFrontCamera: Boolean = false,
    cooldownMs: Long = 450L,
    onFrameAvailable: (bitmap: Bitmap, onComplete: (pauseNextMs: Long) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    var lensFacing by remember {
        mutableIntStateOf(
            if (defaultFrontCamera) CameraSelector.LENS_FACING_FRONT
            else CameraSelector.LENS_FACING_BACK
        )
    }

    var cameraError by remember { mutableStateOf<String?>(null) }

    val currentEnabled by rememberUpdatedState(isScanningEnabled)
    val currentOnFrame by rememberUpdatedState(onFrameAvailable)
    val isFrameBusy = remember { AtomicBoolean(false) }
    val nextAllowedElapsedMs = remember { AtomicLong(0L) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    val ringBaseColor by animateColorAsState(
        targetValue = when {
            !isScanningEnabled || tone == FaceScannerTone.PAUSED -> Color.White.copy(alpha = 0.55f)
            tone == FaceScannerTone.MATCHED -> StatusSuccess
            tone == FaceScannerTone.WARNING -> StatusWarning
            else -> Color.White
        },
        animationSpec = tween(durationMillis = 250),
        label = "scanner_ring_color"
    )

    val pulseTransition = rememberInfiniteTransition(label = "scanner_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanner_pulse_alpha"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (hasCameraPermission) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = onToggleScanning,
                            modifier = Modifier.testTag("toggle_auto_scan_button")
                        ) {
                            Icon(
                                imageVector = if (isScanningEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isScanningEnabled) "Jeda Scan" else "Aktifkan Scan",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isScanningEnabled) "Aktif" else "Dijeda")
                        }
                        FilledTonalButton(
                            onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                                    CameraSelector.LENS_FACING_BACK
                                } else {
                                    CameraSelector.LENS_FACING_FRONT
                                }
                            },
                            modifier = Modifier.testTag("switch_camera_button")
                        ) {
                            Icon(Icons.Rounded.Cameraswitch, contentDescription = "Ganti Kamera", Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (lensFacing == CameraSelector.LENS_FACING_FRONT) "Depan" else "Belakang")
                        }
                    }
                }
            }

            if (!hasCameraPermission) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Face, contentDescription = null, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Izinkan akses kamera untuk pemindaian wajah otomatis secara langsung.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.testTag("grant_camera_button")
                        ) {
                            Text("Izinkan Kamera")
                        }
                    }
                }
            } else {
                val previewView = remember {
                    PreviewView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                }

                DisposableEffect(lensFacing) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    val executor = ContextCompat.getMainExecutor(context)
                    cameraProviderFuture.addListener({
                        try {
                            val provider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                val now = SystemClock.elapsedRealtime()
                                if (!currentEnabled ||
                                    now < nextAllowedElapsedMs.get() ||
                                    !isFrameBusy.compareAndSet(false, true)
                                ) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                val bitmap = try {
                                    ImageUtils.imageProxyToBitmap(imageProxy)
                                } finally {
                                    imageProxy.close()
                                }
                                if (bitmap == null) {
                                    nextAllowedElapsedMs.set(SystemClock.elapsedRealtime() + cooldownMs)
                                    isFrameBusy.set(false)
                                    return@setAnalyzer
                                }
                                currentOnFrame(bitmap) { pauseMs ->
                                    val wait = pauseMs.coerceAtLeast(cooldownMs)
                                    nextAllowedElapsedMs.set(SystemClock.elapsedRealtime() + wait)
                                    isFrameBusy.set(false)
                                }
                            }
                            val selector = CameraSelector.Builder()
                                .requireLensFacing(lensFacing)
                                .build()
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                            cameraError = null
                        } catch (e: Exception) {
                            cameraError = "Kamera tidak tersedia: ${e.localizedMessage}"
                        }
                    }, executor)

                    onDispose {
                        try {
                            cameraProviderFuture.get().unbindAll()
                        } catch (_: Exception) {
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Animated face guide oval
                    val borderAlpha = if (isScanningEnabled && tone == FaceScannerTone.SCANNING) pulseAlpha else 0.95f
                    Box(
                        modifier = Modifier
                            .size(190.dp, 232.dp)
                            .border(
                                width = 3.dp,
                                color = ringBaseColor.copy(alpha = borderAlpha),
                                shape = RoundedCornerShape(95.dp)
                            )
                    )

                    // Live mode indicator pill (top-start)
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            !isScanningEnabled -> Color.Gray
                                            tone == FaceScannerTone.MATCHED -> StatusSuccess
                                            tone == FaceScannerTone.WARNING -> StatusWarning
                                            else -> StatusSuccess.copy(alpha = pulseAlpha)
                                        }
                                    )
                            )
                            Text(
                                text = if (isScanningEnabled) "SCAN OTOMATIS" else "DIJEDA",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Bottom real-time status overlay
                    Surface(
                        color = when {
                            !isScanningEnabled || tone == FaceScannerTone.PAUSED -> Color.Black.copy(alpha = 0.72f)
                            tone == FaceScannerTone.MATCHED -> StatusSuccess.copy(alpha = 0.88f)
                            tone == FaceScannerTone.WARNING -> Color(0xFF92400E).copy(alpha = 0.88f)
                            else -> Color.Black.copy(alpha = 0.70f)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(12.dp)
                            .testTag("auto_scan_status_pill")
                    ) {
                        Text(
                            text = statusText,
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    if (cameraError != null) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.8f),
                            modifier = Modifier.padding(16.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = cameraError!!,
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BarcodeScanCard(
    title: String,
    statusText: String,
    tone: FaceScannerTone,
    isScanningEnabled: Boolean,
    onToggleScanning: () -> Unit,
    cooldownMs: Long = 900L,
    onBarcodeDetected: (rawValue: String, onComplete: (pauseNextMs: Long) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val currentEnabled by rememberUpdatedState(isScanningEnabled)
    val currentOnDetected by rememberUpdatedState(onBarcodeDetected)
    val isFrameBusy = remember { AtomicBoolean(false) }
    val nextAllowedElapsedMs = remember { AtomicLong(0L) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    val barcodeScanner = remember {
        val opts = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(opts)
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { barcodeScanner.close() }
            analysisExecutor.shutdown()
        }
    }

    val boxColor by animateColorAsState(
        targetValue = when {
            !isScanningEnabled || tone == FaceScannerTone.PAUSED -> Color.White.copy(alpha = 0.55f)
            tone == FaceScannerTone.MATCHED -> StatusSuccess
            tone == FaceScannerTone.WARNING -> StatusWarning
            else -> Color.White
        },
        animationSpec = tween(durationMillis = 250),
        label = "barcode_box_color"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (hasCameraPermission) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = onToggleScanning,
                            modifier = Modifier.testTag("toggle_barcode_scan_button")
                        ) {
                            Icon(
                                imageVector = if (isScanningEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isScanningEnabled) "Jeda Scan" else "Aktifkan Scan",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isScanningEnabled) "Aktif" else "Dijeda")
                        }
                        FilledTonalButton(
                            onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            },
                            modifier = Modifier.testTag("switch_barcode_camera_button")
                        ) {
                            Icon(Icons.Rounded.Cameraswitch, contentDescription = "Ganti Kamera", Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (lensFacing == CameraSelector.LENS_FACING_FRONT) "Depan" else "Belakang")
                        }
                    }
                }
            }

            if (!hasCameraPermission) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Izinkan akses kamera untuk memindai QR Code atau Kode Balok NISN siswa.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.testTag("grant_barcode_camera_button")
                        ) {
                            Text("Izinkan Kamera")
                        }
                    }
                }
            } else {
                val previewView = remember {
                    PreviewView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                }

                DisposableEffect(lensFacing) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    val executor = ContextCompat.getMainExecutor(context)
                    cameraProviderFuture.addListener({
                        try {
                            val provider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                val now = SystemClock.elapsedRealtime()
                                if (!currentEnabled ||
                                    now < nextAllowedElapsedMs.get() ||
                                    !isFrameBusy.compareAndSet(false, true)
                                ) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                val bitmap = try {
                                    ImageUtils.imageProxyToBitmap(imageProxy)
                                } finally {
                                    imageProxy.close()
                                }
                                if (bitmap == null) {
                                    nextAllowedElapsedMs.set(SystemClock.elapsedRealtime() + cooldownMs)
                                    isFrameBusy.set(false)
                                    return@setAnalyzer
                                }
                                val image = InputImage.fromBitmap(bitmap, 0)
                                barcodeScanner.process(image)
                                    .addOnSuccessListener { barcodes ->
                                        val code = barcodes.firstNotNullOfOrNull { it.rawValue?.trim() }
                                            ?.takeIf { it.isNotBlank() }
                                        bitmap.recycle()
                                        if (code != null) {
                                            currentOnDetected(code) { pauseMs ->
                                                nextAllowedElapsedMs.set(
                                                    SystemClock.elapsedRealtime() + pauseMs.coerceAtLeast(cooldownMs)
                                                )
                                                isFrameBusy.set(false)
                                            }
                                        } else {
                                            nextAllowedElapsedMs.set(SystemClock.elapsedRealtime() + 280L)
                                            isFrameBusy.set(false)
                                        }
                                    }
                                    .addOnFailureListener {
                                        bitmap.recycle()
                                        nextAllowedElapsedMs.set(SystemClock.elapsedRealtime() + cooldownMs)
                                        isFrameBusy.set(false)
                                    }
                            }
                            val selector = CameraSelector.Builder()
                                .requireLensFacing(lensFacing)
                                .build()
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                            cameraError = null
                        } catch (e: Exception) {
                            cameraError = "Kamera tidak tersedia: ${e.localizedMessage}"
                        }
                    }, executor)

                    onDispose {
                        try {
                            cameraProviderFuture.get().unbindAll()
                        } catch (_: Exception) {
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )

                    Box(
                        modifier = Modifier
                            .size(260.dp, 136.dp)
                            .border(
                                width = 3.dp,
                                color = boxColor,
                                shape = RoundedCornerShape(16.dp)
                            )
                    )

                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = if (isScanningEnabled) "SCAN QR / KODE BALOK" else "DIJEDA",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    Surface(
                        color = when {
                            !isScanningEnabled || tone == FaceScannerTone.PAUSED -> Color.Black.copy(alpha = 0.72f)
                            tone == FaceScannerTone.MATCHED -> StatusSuccess.copy(alpha = 0.88f)
                            tone == FaceScannerTone.WARNING -> Color(0xFF92400E).copy(alpha = 0.88f)
                            else -> Color.Black.copy(alpha = 0.70f)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(12.dp)
                            .testTag("barcode_scan_status_pill")
                    ) {
                        Text(
                            text = statusText,
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    if (cameraError != null) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.8f),
                            modifier = Modifier.padding(16.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = cameraError!!,
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

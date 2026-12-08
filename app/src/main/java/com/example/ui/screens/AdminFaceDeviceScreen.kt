package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceDirection
import com.example.data.model.DeviceConnectionStatus
import com.example.data.model.DeviceDirectionMode
import com.example.data.model.DeviceEventProcessStatus
import com.example.data.model.DeviceEventType
import com.example.data.model.DeviceFaceEvent
import com.example.data.model.FaceDevice
import com.example.data.model.FaceDeviceProtocol
import com.example.hardware.FaceDeviceSecurity
import com.example.hardware.LanDiscoveredService
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusBadge
import com.example.util.TimeAndPrayerUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminFaceDeviceScreen(
    devices: List<FaceDevice>,
    deviceEvents: List<DeviceFaceEvent>,
    localServerRunning: Boolean,
    localServerPort: Int,
    localServerError: String?,
    localWifiIps: List<String>,
    activeConnectedDeviceIds: Set<String>,
    lastGeneratedToken: Pair<String, String>?,
    discoveredServices: List<LanDiscoveredService>,
    isDiscoveringLan: Boolean,
    isBusy: Boolean,
    getPlainToken: (deviceId: String) -> String,
    onStartLocalServer: (Int) -> Unit,
    onStopLocalServer: () -> Unit,
    onRefreshWifiIps: () -> Unit,
    onStartLanDiscovery: () -> Unit,
    onStopLanDiscovery: () -> Unit,
    onSaveDevice: (
        existing: FaceDevice?,
        name: String,
        deviceCode: String,
        protocol: FaceDeviceProtocol,
        locationLabel: String,
        endpointUrl: String,
        plainTokenInput: String,
        directionMode: DeviceDirectionMode,
        autoRecordAttendance: Boolean,
        autoEnrollFace: Boolean,
        onDone: (FaceDevice) -> Unit
    ) -> Unit,
    onRegenerateToken: (FaceDevice) -> Unit,
    onToggleDeviceActive: (FaceDevice, Boolean) -> Unit,
    onDeleteDevice: (FaceDevice) -> Unit,
    onTestDeviceConnection: (FaceDevice) -> Unit,
    onSyncRosterToDevice: (FaceDevice) -> Unit,
    onConnectDevice: (FaceDevice) -> Unit,
    onDisconnectDevice: (String) -> Unit,
    onSubmitUsbHidScan: (FaceDevice?, String, DeviceEventType, AttendanceDirection?) -> Unit,
    onClearLastGeneratedToken: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showDeviceFormDialog by remember { mutableStateOf(false) }
    var editingDevice by remember { mutableStateOf<FaceDevice?>(null) }
    var prefillUrlForNewDevice by remember { mutableStateOf("") }
    var prefillNameForNewDevice by remember { mutableStateOf("") }
    var prefillProtocolForNewDevice by remember { mutableStateOf(FaceDeviceProtocol.LOCAL_WEBHOOK) }

    var guideDevice by remember { mutableStateOf<FaceDevice?>(null) }
    var deleteCandidate by remember { mutableStateOf<FaceDevice?>(null) }
    var portText by remember(localServerPort) { mutableStateOf(localServerPort.toString()) }

    var usbInput by remember { mutableStateOf("") }
    var usbEventType by remember { mutableStateOf(DeviceEventType.ATTENDANCE) }
    var usbDirection by remember { mutableStateOf<AttendanceDirection?>(null) }
    val defaultUsbDevice = remember(devices) {
        devices.firstOrNull { it.active && it.protocolEnum() == FaceDeviceProtocol.USB_HID }
            ?: devices.firstOrNull { it.active }
    }

    fun copyText(label: String, text: String) {
        clipboard.setText(AnnotatedString(text))
        onMessage("$label disalin ke clipboard.")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("face_devices_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Alat Face Recognition", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Integrasi real-time mesin absensi wajah & perekaman ke database aplikasi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = {
                        editingDevice = null
                        prefillUrlForNewDevice = ""
                        prefillNameForNewDevice = ""
                        prefillProtocolForNewDevice = FaceDeviceProtocol.LOCAL_WEBHOOK
                        showDeviceFormDialog = true
                    },
                    modifier = Modifier.testTag("add_face_device_button")
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah Alat")
                }
            }
        }

        // Token baru yang baru saja digenerate
        if (lastGeneratedToken != null) {
            val (code, token) = lastGeneratedToken
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().testTag("generated_device_token_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.VpnKey, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Token Pairing Alat $code",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "Tempelkan token ini pada header X-Device-Token atau field token pada alat face recognition / gateway sekolah:",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = token,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { copyText("Token alat $code", token) },
                                modifier = Modifier.weight(1f).testTag("copy_generated_device_token_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Salin Token")
                            }
                            TextButton(onClick = onClearLastGeneratedToken) {
                                Text("Tutup")
                            }
                        }
                    }
                }
            }
        }

        // 1. Server Penerima Webhook LAN Real-Time
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().testTag("lan_webhook_server_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Router, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Server Penerima LAN (Push Alat)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Alat mengirim hasil scan/perekaman ke aplikasi via Wi-Fi sekolah.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusBadge(
                            text = if (localServerRunning) "Aktif :$localServerPort" else "Berhenti",
                            tone = if (localServerRunning) BadgeTone.SUCCESS else BadgeTone.WARNING
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                            label = { Text("Port LAN") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            enabled = !localServerRunning,
                            modifier = Modifier.width(120.dp).testTag("lan_server_port_input")
                        )
                        Button(
                            onClick = {
                                if (localServerRunning) {
                                    onStopLocalServer()
                                } else {
                                    val p = portText.toIntOrNull()?.coerceIn(8000, 65535) ?: 8765
                                    portText = p.toString()
                                    onStartLocalServer(p)
                                }
                            },
                            colors = if (localServerRunning) {
                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            modifier = Modifier.weight(1f).testTag("toggle_lan_webhook_server_button")
                        ) {
                            Icon(
                                imageVector = if (localServerRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (localServerRunning) "Hentikan Penerima" else "Aktifkan Penerima")
                        }
                    }

                    if (!localServerError.isNullOrBlank()) {
                        Text(
                            text = localServerError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Alamat Endpoint Webhook di Perangkat Ini:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(
                            onClick = onRefreshWifiIps,
                            modifier = Modifier.testTag("refresh_wifi_ip_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Segarkan IP")
                        }
                    }

                    if (localWifiIps.isEmpty()) {
                        Text(
                            text = "Belum ada IP Wi-Fi/LAN lokal terdeteksi. Hubungkan perangkat ke Wi-Fi sekolah yang sama dengan alat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        localWifiIps.forEach { ip ->
                            val webhookUrl = "http://$ip:$localServerPort/api/face-event"
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = webhookUrl,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { copyText("URL Webhook", webhookUrl) }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin URL Webhook", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Auto-discovery LAN via NsdManager
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Wifi, null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Cari Alat di Wi-Fi Sekolah", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Temukan alat atau gateway mDNS (_http._tcp) yang aktif di jaringan lokal.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = { if (isDiscoveringLan) onStopLanDiscovery() else onStartLanDiscovery() },
                            modifier = Modifier.testTag("scan_lan_devices_button")
                        ) {
                            if (isDiscoveringLan) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Hentikan")
                            } else {
                                Icon(Icons.Rounded.Search, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pindai Wi-Fi")
                            }
                        }
                    }

                    AnimatedVisibility(visible = discoveredServices.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            discoveredServices.forEach { svc ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(svc.serviceName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                svc.suggestedUrl,
                                                fontFamily = FontFamily.Monospace,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        Button(onClick = {
                                            editingDevice = null
                                            prefillNameForNewDevice = svc.serviceName.take(40)
                                            prefillUrlForNewDevice = svc.suggestedUrl
                                            prefillProtocolForNewDevice = FaceDeviceProtocol.LAN_HTTP_POLL
                                            showDeviceFormDialog = true
                                        }) {
                                            Text("Pasangkan")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Input Terminal USB / Bluetooth HID
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Usb, null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Terminal USB OTG / Bluetooth HID", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Terima output langsung (NISN, ID siswa, atau JSON) dari perangkat face/card reader eksternal.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = usbEventType == DeviceEventType.ATTENDANCE && usbDirection == null,
                            onClick = {
                                usbEventType = DeviceEventType.ATTENDANCE
                                usbDirection = null
                            },
                            label = { Text("Presensi Otomatis") }
                        )
                        FilterChip(
                            selected = usbEventType == DeviceEventType.ATTENDANCE && usbDirection == AttendanceDirection.DATANG,
                            onClick = {
                                usbEventType = DeviceEventType.ATTENDANCE
                                usbDirection = AttendanceDirection.DATANG
                            },
                            label = { Text("Presensi Datang") }
                        )
                        FilterChip(
                            selected = usbEventType == DeviceEventType.ATTENDANCE && usbDirection == AttendanceDirection.PULANG,
                            onClick = {
                                usbEventType = DeviceEventType.ATTENDANCE
                                usbDirection = AttendanceDirection.PULANG
                            },
                            label = { Text("Presensi Pulang") }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = usbInput,
                            onValueChange = { usbInput = it },
                            label = { Text("Input NISN / Payload Terminal") },
                            placeholder = { Text("Tempel atau pindai dari alat...") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                if (usbInput.isNotBlank()) {
                                    onSubmitUsbHidScan(defaultUsbDevice, usbInput, usbEventType, usbDirection)
                                    usbInput = ""
                                }
                            }),
                            modifier = Modifier.weight(1f).testTag("usb_hid_scan_input")
                        )
                        Button(
                            onClick = {
                                onSubmitUsbHidScan(defaultUsbDevice, usbInput, usbEventType, usbDirection)
                                usbInput = ""
                            },
                            enabled = !isBusy && usbInput.isNotBlank(),
                            modifier = Modifier.testTag("submit_usb_hid_button")
                        ) {
                            Text("Proses")
                        }
                    }
                }
            }
        }

        // 4. Daftar Alat Face Recognition
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Daftar Alat Terdaftar (${devices.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                if (activeConnectedDeviceIds.isNotEmpty() || localServerRunning) {
                    StatusBadge(
                        text = "${activeConnectedDeviceIds.size + if (localServerRunning) 1 else 0} Jalur Aktif",
                        tone = BadgeTone.SUCCESS
                    )
                }
            }
        }

        if (devices.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum Ada Alat Face Recognition",
                    description = "Tambahkan mesin face recognition sekolah (ZKTeco/Hikvision bridge, Raspberry Pi, ESP32-CAM, atau kiosk) agar hasil scan & perekaman wajah otomatis masuk real-time.",
                    icon = Icons.Rounded.Devices
                )
            }
        } else {
            items(devices, key = { it.id }) { dev ->
                val isLiveConnected = dev.id in activeConnectedDeviceIds ||
                    (dev.protocolEnum() == FaceDeviceProtocol.LOCAL_WEBHOOK && dev.active && localServerRunning) ||
                    (dev.protocolEnum() == FaceDeviceProtocol.CLOUD_BRIDGE && dev.active)
                val badgeTone = when {
                    !dev.active -> BadgeTone.WARNING
                    isLiveConnected || dev.statusEnum() == DeviceConnectionStatus.CONNECTED -> BadgeTone.SUCCESS
                    dev.statusEnum() == DeviceConnectionStatus.ERROR -> BadgeTone.DANGER
                    else -> BadgeTone.PRIMARY
                }
                val badgeLabel = when {
                    !dev.active -> "Nonaktif"
                    isLiveConnected -> "Real-Time Aktif"
                    else -> dev.statusEnum().label
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().testTag("face_device_card_${dev.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Sensors, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(dev.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${dev.deviceCode} • ${dev.locationLabel.ifBlank { "Lokasi tidak diset" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusBadge(text = badgeLabel, tone = badgeTone)
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusBadge(dev.protocolEnum().label, BadgeTone.PRIMARY)
                            StatusBadge(dev.directionModeEnum().label, BadgeTone.NEUTRAL)
                            if (dev.autoRecordAttendance) {
                                StatusBadge("Presensi Auto", BadgeTone.SUCCESS)
                            }
                            if (dev.autoEnrollFace) {
                                StatusBadge("Rekam Wajah Auto", BadgeTone.SUCCESS)
                            }
                        }

                        if (dev.endpointUrl.isNotBlank()) {
                            Text(
                                text = "Endpoint: ${dev.endpointUrl}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = "Token: ${dev.tokenHint.ifBlank { "••••" }} • ${dev.lastEventSummary.ifBlank { "Menunggu data alat" }}${if (dev.lastHeartbeatWib.isNotBlank()) " (${dev.lastHeartbeatWib} WIB)" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Status Aktif Alat", style = MaterialTheme.typography.labelMedium)
                            Switch(
                                checked = dev.active,
                                onCheckedChange = { onToggleDeviceActive(dev, it) },
                                modifier = Modifier.testTag("toggle_device_active_${dev.id}")
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val needsExplicitConnect = dev.protocolEnum() == FaceDeviceProtocol.LAN_HTTP_POLL ||
                                dev.protocolEnum() == FaceDeviceProtocol.WEBSOCKET
                            if (needsExplicitConnect) {
                                val connectedNow = dev.id in activeConnectedDeviceIds
                                Button(
                                    onClick = {
                                        if (connectedNow) onDisconnectDevice(dev.id)
                                        else onConnectDevice(dev)
                                    },
                                    enabled = dev.active,
                                    colors = if (connectedNow) {
                                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                    } else {
                                        ButtonDefaults.buttonColors()
                                    },
                                    modifier = Modifier.testTag("connect_device_${dev.id}")
                                ) {
                                    Icon(
                                        imageVector = if (connectedNow) Icons.Rounded.LinkOff else Icons.Rounded.Link,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (connectedNow) "Putus" else "Hubungkan")
                                }
                            }

                            FilledTonalButton(
                                onClick = { onTestDeviceConnection(dev) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("test_device_${dev.id}")
                            ) {
                                Icon(Icons.Rounded.NetworkCheck, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Uji Koneksi")
                            }

                            if (dev.endpointUrl.isNotBlank()) {
                                FilledTonalButton(
                                    onClick = { onSyncRosterToDevice(dev) },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("sync_roster_${dev.id}")
                                ) {
                                    Icon(Icons.Rounded.Sync, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Sinkron Siswa")
                                }
                            }

                            OutlinedButton(
                                onClick = { guideDevice = dev },
                                modifier = Modifier.testTag("guide_device_${dev.id}")
                            ) {
                                Icon(Icons.Rounded.Code, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("API & Token")
                            }

                            OutlinedButton(
                                onClick = {
                                    editingDevice = dev
                                    showDeviceFormDialog = true
                                },
                                modifier = Modifier.testTag("edit_device_${dev.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }

                            OutlinedButton(
                                onClick = { deleteCandidate = dev },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.testTag("delete_device_${dev.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hapus")
                            }
                        }
                    }
                }
            }
        }

        // 5. Log Aktivitas Real-Time Alat
        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Aktivitas Real-Time Alat (${deviceEvents.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (deviceEvents.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Belum ada scan atau perekaman wajah yang masuk dari alat eksternal. Begitu ada wajah terpindai di alat, hasilnya langsung tampil di sini & di riwayat presensi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(deviceEvents.take(30), key = { it.id }) { evt ->
                val evtTone = when (evt.processStatusEnum()) {
                    DeviceEventProcessStatus.PROCESSED -> BadgeTone.SUCCESS
                    DeviceEventProcessStatus.PENDING -> BadgeTone.WARNING
                    DeviceEventProcessStatus.FAILED -> BadgeTone.DANGER
                }
                val evtIcon = when {
                    evt.processStatusEnum() == DeviceEventProcessStatus.FAILED -> Icons.Rounded.ErrorOutline
                    evt.eventTypeEnum() == DeviceEventType.FACE_ENROLL -> Icons.Rounded.FaceRetouchingNatural
                    else -> Icons.Rounded.CheckCircle
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("device_event_${evt.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = evtIcon,
                            contentDescription = evt.eventTypeEnum().label,
                            tint = if (evt.processStatusEnum() == DeviceEventProcessStatus.FAILED) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = evt.studentName.ifBlank { "NISN ${evt.studentNisn.ifBlank { "-" }}" },
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBadge(evt.processStatusEnum().label, evtTone)
                            }
                            Text(
                                text = "${evt.deviceName} • ${evt.eventTypeEnum().label} (${evt.directionEnum().label}) • ${evt.eventTimeWib} WIB (${TimeAndPrayerUtils.formatReadableDate(evt.dateKey)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = evt.processMessage,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeviceFormDialog) {
        FaceDeviceFormDialog(
            initial = editingDevice,
            prefillName = prefillNameForNewDevice,
            prefillUrl = prefillUrlForNewDevice,
            prefillProtocol = prefillProtocolForNewDevice,
            isBusy = isBusy,
            onDismiss = { showDeviceFormDialog = false },
            onSave = { name, code, proto, loc, url, token, dirMode, autoAtt, autoEnroll ->
                onSaveDevice(
                    editingDevice,
                    name,
                    code,
                    proto,
                    loc,
                    url,
                    token,
                    dirMode,
                    autoAtt,
                    autoEnroll
                ) {
                    showDeviceFormDialog = false
                }
            }
        )
    }

    if (guideDevice != null) {
        val dev = guideDevice!!
        val storedToken = getPlainToken(dev.id)
        val primaryIp = localWifiIps.firstOrNull() ?: "<IP-ANDROID-ANDA>"
        val webhookEndpoint = "http://$primaryIp:$localServerPort/api/face-event"
        val enrollSampleJson = """
            {
              "eventType": "FACE_ENROLL",
              "deviceCode": "${dev.deviceCode}",
              "token": "${storedToken.ifBlank { "<TOKEN_ALAT>" }}",
              "studentNisn": "0081234567",
              "facePhotoBase64": "<BASE64_FOTO_WAJAH_JPEG>"
            }
        """.trimIndent()
        val attSampleJson = """
            {
              "eventType": "ATTENDANCE",
              "deviceCode": "${dev.deviceCode}",
              "token": "${storedToken.ifBlank { "<TOKEN_ALAT>" }}",
              "studentNisn": "0081234567",
              "direction": "DATANG",
              "confidenceScore": 0.96,
              "eventTimeWib": "${TimeAndPrayerUtils.currentTimeWib()}"
            }
        """.trimIndent()

        AlertDialog(
            onDismissRequest = { guideDevice = null },
            title = { Text("Panduan Integrasi ${dev.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Protokol: ${dev.protocolEnum().label}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Endpoint Webhook LAN:\nPOST $webhookEndpoint\nHeader: X-Device-Token: ${storedToken.ifBlank { dev.tokenHint }}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (storedToken.isNotBlank()) {
                        OutlinedButton(
                            onClick = { copyText("Token ${dev.deviceCode}", storedToken) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Salin Token Alat")
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onRegenerateToken(dev)
                                guideDevice = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.VpnKey, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Buat Token Pairing Baru")
                        }
                    }
                    Text("Contoh JSON Presensi Real-Time:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = attSampleJson,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Text("Contoh JSON Perekaman Wajah Real-Time:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = enrollSampleJson,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Text(
                        "Endpoint Sinkron Data Siswa ke Alat:\nGET http://$primaryIp:$localServerPort/api/students",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { copyText("Contoh JSON", attSampleJson) }) {
                    Text("Salin JSON")
                }
            },
            dismissButton = {
                TextButton(onClick = { guideDevice = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    if (deleteCandidate != null) {
        val target = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Hapus Alat Face Recognition?") },
            text = { Text("Perangkat \"${target.name}\" (${target.deviceCode}) akan diputus dan dihapus dari daftar integrasi.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDevice(target)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FaceDeviceFormDialog(
    initial: FaceDevice?,
    prefillName: String,
    prefillUrl: String,
    prefillProtocol: FaceDeviceProtocol,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        deviceCode: String,
        protocol: FaceDeviceProtocol,
        locationLabel: String,
        endpointUrl: String,
        plainTokenInput: String,
        directionMode: DeviceDirectionMode,
        autoRecordAttendance: Boolean,
        autoEnrollFace: Boolean
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: prefillName) }
    var deviceCode by remember {
        mutableStateOf(
            initial?.deviceCode ?: ("FACE_${(100..999).random()}")
        )
    }
    var protocol by remember { mutableStateOf(initial?.protocolEnum() ?: prefillProtocol) }
    var locationLabel by remember { mutableStateOf(initial?.locationLabel ?: "Gerbang Utama") }
    var endpointUrl by remember { mutableStateOf(initial?.endpointUrl ?: prefillUrl) }
    var plainTokenInput by remember { mutableStateOf("") }
    var directionMode by remember { mutableStateOf(initial?.directionModeEnum() ?: DeviceDirectionMode.AUTO_SCHEDULE) }
    var autoRecordAttendance by remember { mutableStateOf(initial?.autoRecordAttendance ?: true) }
    var autoEnrollFace by remember { mutableStateOf(initial?.autoEnrollFace ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Alat Face Recognition" else "Edit Alat Face Recognition") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text("Nama Alat") },
                    placeholder = { Text("Contoh: Mesin Gerbang Depan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("device_name_input")
                )
                OutlinedTextField(
                    value = deviceCode,
                    onValueChange = { deviceCode = it; validationError = null },
                    label = { Text("Kode Perangkat (Device ID / SN)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("device_code_input")
                )
                OutlinedTextField(
                    value = locationLabel,
                    onValueChange = { locationLabel = it },
                    label = { Text("Lokasi Pemasangan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("device_location_input")
                )

                Text("Protokol Koneksi Real-Time", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FaceDeviceProtocol.entries.forEach { p ->
                        FilterChip(
                            selected = protocol == p,
                            onClick = { protocol = p; validationError = null },
                            label = { Text(p.label) },
                            modifier = Modifier.testTag("protocol_${p.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = protocol.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (protocol == FaceDeviceProtocol.LAN_HTTP_POLL || protocol == FaceDeviceProtocol.WEBSOCKET) {
                    OutlinedTextField(
                        value = endpointUrl,
                        onValueChange = { endpointUrl = it; validationError = null },
                        label = {
                            Text(
                                if (protocol == FaceDeviceProtocol.WEBSOCKET) "URL WebSocket Alat" else "URL / IP LAN Alat"
                            )
                        },
                        placeholder = {
                            Text(
                                if (protocol == FaceDeviceProtocol.WEBSOCKET) "ws://192.168.1.50:8765/ws"
                                else "http://192.168.1.50:8080"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("device_endpoint_input")
                    )
                }

                OutlinedTextField(
                    value = plainTokenInput,
                    onValueChange = { plainTokenInput = it },
                    label = {
                        Text(
                            if (initial == null) "Token Pairing (kosongkan = otomatis)" else "Ganti Token Pairing (opsional)"
                        )
                    },
                    placeholder = { Text(if (initial == null) "Otomatis dibuat aman" else "Biarkan kosong untuk tetap") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("device_token_input")
                )

                Text("Mode Presensi Alat", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DeviceDirectionMode.entries.forEach { d ->
                        FilterChip(
                            selected = directionMode == d,
                            onClick = { directionMode = d },
                            label = { Text(d.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Otomatis Catat Presensi", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoRecordAttendance, onCheckedChange = { autoRecordAttendance = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Izinkan Perekaman Wajah dari Alat", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoEnrollFace, onCheckedChange = { autoEnrollFace = it })
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanCode = deviceCode.trim()
                    if (cleanName.length < 2) {
                        validationError = "Nama alat minimal 2 karakter."
                        return@Button
                    }
                    if (cleanCode.length < 2) {
                        validationError = "Kode alat minimal 2 karakter."
                        return@Button
                    }
                    if ((protocol == FaceDeviceProtocol.LAN_HTTP_POLL || protocol == FaceDeviceProtocol.WEBSOCKET) &&
                        endpointUrl.isBlank()
                    ) {
                        validationError = "URL / IP alat wajib diisi untuk protokol ${protocol.label}."
                        return@Button
                    }
                    if (endpointUrl.isNotBlank()) {
                        val (safe, err) = FaceDeviceSecurity.isSafeOutboundEndpoint(endpointUrl)
                        if (!safe) {
                            validationError = err
                            return@Button
                        }
                    }
                    onSave(
                        cleanName,
                        cleanCode,
                        protocol,
                        locationLabel.trim(),
                        endpointUrl.trim(),
                        plainTokenInput.trim(),
                        directionMode,
                        autoRecordAttendance,
                        autoEnrollFace
                    )
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("save_face_device_button")
            ) {
                Text("Simpan Alat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

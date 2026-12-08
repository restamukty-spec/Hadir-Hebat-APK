package com.example.hardware

import android.content.Context
import com.example.biometric.FaceBiometricEngine
import com.example.biometric.FaceExtractionResult
import com.example.biometric.ImageUtils
import com.example.data.model.AppConstants
import com.example.data.model.AttendanceDirection
import com.example.data.model.AttendanceStatus
import com.example.data.model.DeviceConnectionStatus
import com.example.data.model.DeviceDirectionMode
import com.example.data.model.DeviceEventProcessStatus
import com.example.data.model.DeviceEventType
import com.example.data.model.DeviceFaceEvent
import com.example.data.model.FaceDevice
import com.example.data.model.FaceDeviceProtocol
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.data.repository.HadirHebatRepository
import com.example.util.AdminSoundNotifier
import com.example.util.TimeAndPrayerUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.WebSocket
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates real-time bidirectional integration between external face recognition hardware
 * devices (LAN Webhook receiver, HTTP Polling, WebSocket, Cloud Bridge, USB/Bluetooth HID)
 * and Hadir Hebat Firestore attendance / face biometric repositories.
 */
class HardwareFaceCoordinator(
    private val scope: CoroutineScope,
    private val repository: HadirHebatRepository,
    private val appContext: Context?,
    private val currentUserEmail: String,
    private val currentUserDisplayName: String,
    private val getAccounts: () -> List<UserAccount>,
    private val getSchoolConfig: () -> SchoolConfig?,
    private val getIsAdmin: () -> Boolean,
    private val getDevices: () -> List<FaceDevice>,
    private val onMessage: (String) -> Unit,
    private val onBusyChanged: (Boolean) -> Unit
) {
    private val cleanEmail = currentUserEmail.trim().lowercase()
    private val eventMutex = Mutex()
    private val recentProcessedKeys = LinkedHashMap<String, Long>()
    private val processingCloudEventIds = Collections.synchronizedSet(mutableSetOf<String>())

    private val pollJobs = ConcurrentHashMap<String, Job>()
    private val activeWebSockets = ConcurrentHashMap<String, WebSocket>()
    private val memTokens = ConcurrentHashMap<String, String>()
    private val prefs = appContext?.getSharedPreferences("hadir_hebat_device_secrets", Context.MODE_PRIVATE)

    private var stopDiscoveryLambda: (() -> Unit)? = null

    private val _localServerRunning = MutableStateFlow(false)
    val localServerRunning: StateFlow<Boolean> = _localServerRunning.asStateFlow()

    private val _localServerPort = MutableStateFlow(LocalFaceDeviceServer.DEFAULT_PORT)
    val localServerPort: StateFlow<Int> = _localServerPort.asStateFlow()

    private val _localServerError = MutableStateFlow<String?>(null)
    val localServerError: StateFlow<String?> = _localServerError.asStateFlow()

    private val _localWifiIps = MutableStateFlow(LocalFaceDeviceServer.getLocalWifiIpv4Addresses())
    val localWifiIps: StateFlow<List<String>> = _localWifiIps.asStateFlow()

    private val _activeConnectedDeviceIds = MutableStateFlow<Set<String>>(emptySet())
    val activeConnectedDeviceIds: StateFlow<Set<String>> = _activeConnectedDeviceIds.asStateFlow()

    private val _lastGeneratedDeviceToken = MutableStateFlow<Pair<String, String>?>(null)
    val lastGeneratedDeviceToken: StateFlow<Pair<String, String>?> = _lastGeneratedDeviceToken.asStateFlow()

    private val _discoveredServices = MutableStateFlow<List<LanDiscoveredService>>(emptyList())
    val discoveredServices: StateFlow<List<LanDiscoveredService>> = _discoveredServices.asStateFlow()

    private val _isDiscoveringLan = MutableStateFlow(false)
    val isDiscoveringLan: StateFlow<Boolean> = _isDiscoveringLan.asStateFlow()

    private var autoStartedWebhookServer = false

    private val localServer = LocalFaceDeviceServer(
        scope = scope,
        getDevices = { getDevices() },
        getStudents = { getAccounts().filter { it.role == UserRole.SISWA.name && it.active } },
        onPayloadReceived = { device, payload ->
            processIncomingHardwarePayload(
                device = device,
                payload = payload,
                sourceProtocol = FaceDeviceProtocol.LOCAL_WEBHOOK.name
            )
        },
        onStatusChanged = { running, port, error ->
            _localServerRunning.value = running
            _localServerPort.value = port
            _localServerError.value = error
            refreshLocalWifiIps()
        }
    )

    fun refreshLocalWifiIps() {
        _localWifiIps.value = LocalFaceDeviceServer.getLocalWifiIpv4Addresses()
    }

    fun clearLastGeneratedToken() {
        _lastGeneratedDeviceToken.value = null
    }

    fun getPlainTokenLocally(deviceId: String): String {
        if (deviceId.isBlank()) return ""
        return memTokens[deviceId]
            ?: prefs?.getString("token_$deviceId", null).orEmpty().also { stored ->
                if (stored.isNotBlank()) memTokens[deviceId] = stored
            }
    }

    private fun savePlainTokenLocally(deviceId: String, plainToken: String) {
        if (deviceId.isBlank() || plainToken.isBlank()) return
        memTokens[deviceId] = plainToken
        prefs?.edit()?.putString("token_$deviceId", plainToken)?.apply()
    }

    private fun clearPlainTokenLocally(deviceId: String) {
        if (deviceId.isBlank()) return
        memTokens.remove(deviceId)
        prefs?.edit()?.remove("token_$deviceId")?.apply()
    }

    fun startLocalServer(port: Int = _localServerPort.value, showToast: Boolean = true) {
        if (!getIsAdmin()) return
        refreshLocalWifiIps()
        localServer.start(port)
        autoStartedWebhookServer = true
        if (showToast) {
            onMessage("Server penerima alat face recognition aktif di port $port.")
        }
    }

    fun stopLocalServer(showToast: Boolean = true) {
        localServer.stop()
        if (showToast) {
            onMessage("Server penerima LAN dihentikan.")
        }
    }

    fun onDevicesSnapshot(devices: List<FaceDevice>) {
        if (!getIsAdmin()) {
            disposeNetworkListenersOnly()
            return
        }
        val hasActiveWebhook = devices.any {
            it.active && it.protocolEnum() == FaceDeviceProtocol.LOCAL_WEBHOOK
        }
        if (hasActiveWebhook && !autoStartedWebhookServer && !localServer.isRunning) {
            startLocalServer(_localServerPort.value, showToast = false)
        }
        // Disconnect any devices deleted or deactivated
        val activeIds = devices.filter { it.active }.map { it.id }.toSet()
        pollJobs.keys.toList().filter { it !in activeIds }.forEach { disconnectDevice(it, silent = true) }
        activeWebSockets.keys.toList().filter { it !in activeIds }.forEach { disconnectDevice(it, silent = true) }
    }

    fun onCloudBridgeEventsSnapshot(events: List<DeviceFaceEvent>) {
        if (!getIsAdmin()) return
        val devicesById = getDevices().associateBy { it.id }
        val devicesByCode = getDevices().associateBy { it.deviceCode.uppercase() }
        val pending = events.filter { it.processStatusEnum() == DeviceEventProcessStatus.PENDING }
        pending.forEach { evt ->
            if (!processingCloudEventIds.add(evt.id)) return@forEach
            scope.launch {
                try {
                    val dev = devicesById[evt.deviceId]
                        ?: devicesByCode[evt.deviceId.uppercase()]
                        ?: FaceDevice(
                            id = evt.deviceId.ifBlank { "cloud_bridge" },
                            name = evt.deviceName.ifBlank { "Cloud Face Terminal" },
                            deviceCode = evt.deviceId.ifBlank { "CLOUD_BRIDGE" },
                            protocol = FaceDeviceProtocol.CLOUD_BRIDGE.name,
                            directionMode = DeviceDirectionMode.AUTO_SCHEDULE.name,
                            autoRecordAttendance = true,
                            autoEnrollFace = true,
                            active = true
                        )
                    val payload = ParsedHardwareFacePayload(
                        eventType = evt.eventTypeEnum(),
                        deviceCode = dev.deviceCode,
                        authToken = "",
                        studentAccountId = evt.studentAccountId,
                        studentNisn = evt.studentNisn,
                        studentEmail = "",
                        studentName = evt.studentName,
                        direction = evt.directionEnum(),
                        confidenceScore = evt.confidenceScore,
                        photoBase64 = evt.facePhotoBase64,
                        faceEmbedding = evt.faceEmbedding,
                        eventTimeWib = evt.eventTimeWib
                    )
                    val res = processIncomingHardwarePayload(
                        device = dev,
                        payload = payload,
                        sourceProtocol = evt.sourceProtocol.ifBlank { FaceDeviceProtocol.CLOUD_BRIDGE.name },
                        logNewEventDoc = false
                    )
                    val matchedStudent = resolveStudentForPayload(payload)
                    repository.markDeviceEventProcessed(
                        eventId = evt.id,
                        studentAccountId = matchedStudent?.id ?: evt.studentAccountId,
                        studentName = matchedStudent?.fullName ?: evt.studentName,
                        className = matchedStudent?.className ?: evt.className,
                        processStatus = if (res.success) DeviceEventProcessStatus.PROCESSED else DeviceEventProcessStatus.FAILED,
                        processMessage = res.message
                    )
                } finally {
                    processingCloudEventIds.remove(evt.id)
                }
            }
        }
    }

    fun startLanDiscovery() {
        val ctx = appContext ?: run {
            onMessage("Konteks aplikasi tidak tersedia untuk pemindaian Wi-Fi.")
            return
        }
        stopLanDiscovery()
        _discoveredServices.value = emptyList()
        _isDiscoveringLan.value = true
        stopDiscoveryLambda = FaceDeviceNetworkClient.startLanDiscovery(
            context = ctx,
            onFound = { svc ->
                val current = _discoveredServices.value
                if (current.none { it.suggestedUrl == svc.suggestedUrl }) {
                    _discoveredServices.value = current + svc
                }
            },
            onError = { err ->
                _isDiscoveringLan.value = false
                onMessage(err)
            }
        )
        scope.launch {
            delay(10_000L)
            stopLanDiscovery()
        }
    }

    fun stopLanDiscovery() {
        stopDiscoveryLambda?.invoke()
        stopDiscoveryLambda = null
        _isDiscoveringLan.value = false
    }

    fun saveFaceDevice(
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
        onDone: (FaceDevice) -> Unit = {}
    ) {
        scope.launch {
            val cleanUrl = endpointUrl.trim().trimEnd('/')
            if (cleanUrl.isNotBlank()) {
                val (safe, errMsg) = FaceDeviceSecurity.isSafeOutboundEndpoint(cleanUrl)
                if (!safe) {
                    onMessage(errMsg)
                    return@launch
                }
            }

            val cleanInputToken = plainTokenInput.trim()
            val existingLocalToken = existing?.id?.let { getPlainTokenLocally(it) }.orEmpty()
            val generatedToken: String?
            val authHash: String
            val hint: String

            when {
                cleanInputToken.isNotBlank() -> {
                    generatedToken = cleanInputToken
                    authHash = FaceDeviceSecurity.hashToken(cleanInputToken)
                    hint = FaceDeviceSecurity.tokenHint(cleanInputToken)
                }
                existing != null && existing.authTokenHash.length >= 16 -> {
                    generatedToken = existingLocalToken.takeIf { it.isNotBlank() }
                    authHash = existing.authTokenHash
                    hint = existing.tokenHint
                }
                else -> {
                    val fresh = FaceDeviceSecurity.generatePairingToken()
                    generatedToken = fresh
                    authHash = FaceDeviceSecurity.hashToken(fresh)
                    hint = FaceDeviceSecurity.tokenHint(fresh)
                }
            }

            onBusyChanged(true)
            val res = repository.saveFaceDevice(
                existing = existing,
                name = name,
                deviceCode = deviceCode,
                protocol = protocol,
                locationLabel = locationLabel,
                endpointUrl = cleanUrl,
                authTokenHash = authHash,
                tokenHint = hint,
                directionMode = directionMode,
                autoRecordAttendance = autoRecordAttendance,
                autoEnrollFace = autoEnrollFace,
                schoolConfig = getSchoolConfig()
            )
            onBusyChanged(false)
            res.onSuccess { saved ->
                if (!generatedToken.isNullOrBlank()) {
                    savePlainTokenLocally(saved.id, generatedToken)
                    _lastGeneratedDeviceToken.value = saved.deviceCode to generatedToken
                }
                onMessage("Alat \"${saved.name}\" (${saved.deviceCode}) berhasil disimpan.")
                onDone(saved)
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Gagal menyimpan konfigurasi alat.")
            }
        }
    }

    fun regenerateToken(device: FaceDevice) {
        val newToken = FaceDeviceSecurity.generatePairingToken()
        saveFaceDevice(
            existing = device,
            name = device.name,
            deviceCode = device.deviceCode,
            protocol = device.protocolEnum(),
            locationLabel = device.locationLabel,
            endpointUrl = device.endpointUrl,
            plainTokenInput = newToken,
            directionMode = device.directionModeEnum(),
            autoRecordAttendance = device.autoRecordAttendance,
            autoEnrollFace = device.autoEnrollFace
        )
    }

    fun toggleDeviceActive(device: FaceDevice, active: Boolean) {
        scope.launch {
            if (!active) disconnectDevice(device.id, silent = true)
            onBusyChanged(true)
            val res = repository.setFaceDeviceActive(device, active)
            onBusyChanged(false)
            res.onSuccess {
                onMessage("Alat ${device.name} ${if (active) "diaktifkan" else "dinonaktifkan"}.")
            }.onFailure {
                onMessage(it.localizedMessage ?: "Gagal mengubah status aktif alat.")
            }
        }
    }

    fun deleteDevice(device: FaceDevice) {
        scope.launch {
            disconnectDevice(device.id, silent = true)
            clearPlainTokenLocally(device.id)
            onBusyChanged(true)
            val res = repository.deleteFaceDevice(device)
            onBusyChanged(false)
            res.onSuccess {
                onMessage("Alat ${device.name} dihapus.")
            }.onFailure {
                onMessage(it.localizedMessage ?: "Gagal menghapus alat.")
            }
        }
    }

    fun testDeviceConnection(device: FaceDevice) {
        scope.launch {
            val proto = device.protocolEnum()
            when (proto) {
                FaceDeviceProtocol.LOCAL_WEBHOOK -> {
                    startLocalServer(_localServerPort.value, showToast = false)
                    val ip = _localWifiIps.value.firstOrNull() ?: "IP-WiFi-Perangkat"
                    onMessage("Penerima webhook siap di http://$ip:${_localServerPort.value}/api/face-event")
                    repository.updateFaceDeviceRuntimeStatus(
                        deviceId = device.id,
                        onlineStatus = DeviceConnectionStatus.READY,
                        lastHeartbeatWib = TimeAndPrayerUtils.currentTimeWib(),
                        lastEventSummary = "Webhook siap menerima data di port ${_localServerPort.value}"
                    )
                }
                FaceDeviceProtocol.CLOUD_BRIDGE -> {
                    onMessage("Cloud Bridge Firestore aktif — data dari koleksi device_scan_events diproses real-time.")
                    repository.updateFaceDeviceRuntimeStatus(
                        deviceId = device.id,
                        onlineStatus = DeviceConnectionStatus.READY,
                        lastHeartbeatWib = TimeAndPrayerUtils.currentTimeWib(),
                        lastEventSummary = "Cloud Bridge Firestore siap"
                    )
                }
                FaceDeviceProtocol.USB_HID -> {
                    onMessage("Terminal USB/Bluetooth HID siap menerima pindaian langsung di kolom input.")
                    repository.updateFaceDeviceRuntimeStatus(
                        deviceId = device.id,
                        onlineStatus = DeviceConnectionStatus.READY,
                        lastHeartbeatWib = TimeAndPrayerUtils.currentTimeWib(),
                        lastEventSummary = "Terminal HID siap"
                    )
                }
                FaceDeviceProtocol.LAN_HTTP_POLL, FaceDeviceProtocol.WEBSOCKET -> {
                    if (device.endpointUrl.isBlank()) {
                        onMessage("Isi URL endpoint alat terlebih dahulu untuk menguji koneksi.")
                        return@launch
                    }
                    onBusyChanged(true)
                    val token = getPlainTokenLocally(device.id)
                    val res = FaceDeviceNetworkClient.pingEndpoint(device.endpointUrl, token)
                    onBusyChanged(false)
                    val nowWib = TimeAndPrayerUtils.currentTimeWib()
                    if (res.success) {
                        onMessage("Koneksi ke ${device.name} (${device.endpointUrl}) berhasil!")
                        repository.updateFaceDeviceRuntimeStatus(
                            deviceId = device.id,
                            onlineStatus = DeviceConnectionStatus.CONNECTED,
                            lastHeartbeatWib = nowWib,
                            lastEventSummary = "Uji koneksi berhasil ($nowWib WIB)"
                        )
                    } else {
                        val errMsg = res.errorMessage ?: "Alat tidak merespons."
                        onMessage("Gagal menjangkau ${device.name}: $errMsg")
                        repository.updateFaceDeviceRuntimeStatus(
                            deviceId = device.id,
                            onlineStatus = DeviceConnectionStatus.ERROR,
                            lastHeartbeatWib = nowWib,
                            lastEventSummary = errMsg.take(220)
                        )
                    }
                }
            }
        }
    }

    fun syncRosterToDevice(device: FaceDevice) {
        scope.launch {
            if (device.endpointUrl.isBlank()) {
                onMessage("Endpoint alat belum diisi. Untuk Webhook/Cloud Bridge, alat dapat menarik daftar siswa via GET /api/students.")
                return@launch
            }
            val rosterJson = withContext(Dispatchers.Default) {
                FaceDevicePayloadParser.buildStudentRosterJson(
                    accounts = getAccounts(),
                    includeEmbeddings = true
                )
            }
            onBusyChanged(true)
            val res = FaceDeviceNetworkClient.pushStudentRoster(
                endpointUrl = device.endpointUrl,
                rosterJson = rosterJson,
                authToken = getPlainTokenLocally(device.id)
            )
            onBusyChanged(false)
            val studentCount = getAccounts().count { it.role == UserRole.SISWA.name && it.active }
            val nowWib = TimeAndPrayerUtils.currentTimeWib()
            if (res.success) {
                onMessage("$studentCount profil siswa disinkronkan ke ${device.name}.")
                repository.updateFaceDeviceRuntimeStatus(
                    deviceId = device.id,
                    onlineStatus = DeviceConnectionStatus.CONNECTED,
                    lastHeartbeatWib = nowWib,
                    lastEventSummary = "Sinkron $studentCount data siswa berhasil ($nowWib WIB)"
                )
            } else {
                onMessage("Gagal mengirim data siswa ke ${device.name}: ${res.errorMessage ?: "HTTP ${res.statusCode}"}")
            }
        }
    }

    fun connectDevice(device: FaceDevice) {
        if (!device.active) {
            onMessage("Aktifkan alat terlebih dahulu sebelum menghubungkan.")
            return
        }
        when (device.protocolEnum()) {
            FaceDeviceProtocol.LOCAL_WEBHOOK -> startLocalServer(_localServerPort.value, showToast = true)
            FaceDeviceProtocol.CLOUD_BRIDGE, FaceDeviceProtocol.USB_HID -> {
                onMessage("${device.protocolEnum().label} sudah aktif otomatis.")
            }
            FaceDeviceProtocol.LAN_HTTP_POLL -> startHttpPolling(device)
            FaceDeviceProtocol.WEBSOCKET -> startWebSocket(device)
        }
    }

    fun disconnectDevice(deviceId: String, silent: Boolean = false) {
        pollJobs.remove(deviceId)?.cancel()
        activeWebSockets.remove(deviceId)?.close(1000, "Admin disconnected")
        _activeConnectedDeviceIds.value = _activeConnectedDeviceIds.value - deviceId
        if (!silent) {
            onMessage("Koneksi real-time alat diputuskan.")
            scope.launch {
                repository.updateFaceDeviceRuntimeStatus(
                    deviceId = deviceId,
                    onlineStatus = DeviceConnectionStatus.OFFLINE,
                    lastHeartbeatWib = TimeAndPrayerUtils.currentTimeWib(),
                    lastEventSummary = "Diputuskan oleh Admin"
                )
            }
        }
    }

    private fun startHttpPolling(device: FaceDevice) {
        if (device.endpointUrl.isBlank()) {
            onMessage("Endpoint alat belum diisi.")
            return
        }
        disconnectDevice(device.id, silent = true)
        _activeConnectedDeviceIds.value = _activeConnectedDeviceIds.value + device.id
        onMessage("Menghubungkan real-time ke ${device.name} (HTTP Polling)...")

        val job = scope.launch {
            var markedConnected = false
            while (isActive) {
                val res = FaceDeviceNetworkClient.pollEvents(device.endpointUrl, getPlainTokenLocally(device.id))
                val nowWib = TimeAndPrayerUtils.currentTimeWib()
                if (res.success) {
                    if (!markedConnected) {
                        markedConnected = true
                        repository.updateFaceDeviceRuntimeStatus(
                            deviceId = device.id,
                            onlineStatus = DeviceConnectionStatus.CONNECTED,
                            lastHeartbeatWib = nowWib,
                            lastEventSummary = "Terhubung real-time via HTTP Polling"
                        )
                    }
                    val payloads = FaceDevicePayloadParser.parseBatchOrSingle(res.body)
                    for (p in payloads) {
                        processIncomingHardwarePayload(device, p, FaceDeviceProtocol.LAN_HTTP_POLL.name)
                    }
                } else if (markedConnected) {
                    markedConnected = false
                    repository.updateFaceDeviceRuntimeStatus(
                        deviceId = device.id,
                        onlineStatus = DeviceConnectionStatus.ERROR,
                        lastHeartbeatWib = nowWib,
                        lastEventSummary = res.errorMessage ?: "Polling gagal"
                    )
                }
                delay(3000L)
            }
        }
        pollJobs[device.id] = job
    }

    private fun startWebSocket(device: FaceDevice) {
        if (device.endpointUrl.isBlank()) {
            onMessage("URL WebSocket alat (ws:// atau wss://) belum diisi.")
            return
        }
        disconnectDevice(device.id, silent = true)
        _activeConnectedDeviceIds.value = _activeConnectedDeviceIds.value + device.id
        onMessage("Membuka koneksi WebSocket ke ${device.name}...")

        val ws = FaceDeviceNetworkClient.openWebSocket(
            endpointUrl = device.endpointUrl,
            authToken = getPlainTokenLocally(device.id),
            onOpen = {
                val nowWib = TimeAndPrayerUtils.currentTimeWib()
                onMessage("WebSocket ${device.name} terhubung real-time!")
                scope.launch {
                    repository.updateFaceDeviceRuntimeStatus(
                        deviceId = device.id,
                        onlineStatus = DeviceConnectionStatus.CONNECTED,
                        lastHeartbeatWib = nowWib,
                        lastEventSummary = "Terhubung real-time via WebSocket"
                    )
                }
            },
            onMessage = { text ->
                scope.launch {
                    val payloads = FaceDevicePayloadParser.parseBatchOrSingle(text)
                    payloads.forEach { p ->
                        processIncomingHardwarePayload(device, p, FaceDeviceProtocol.WEBSOCKET.name)
                    }
                }
            },
            onClosedOrError = { reason ->
                activeWebSockets.remove(device.id)
                _activeConnectedDeviceIds.value = _activeConnectedDeviceIds.value - device.id
                scope.launch {
                    repository.updateFaceDeviceRuntimeStatus(
                        deviceId = device.id,
                        onlineStatus = DeviceConnectionStatus.OFFLINE,
                        lastHeartbeatWib = TimeAndPrayerUtils.currentTimeWib(),
                        lastEventSummary = reason ?: "Koneksi WebSocket terputus"
                    )
                }
            }
        )
        if (ws != null) {
            activeWebSockets[device.id] = ws
        } else {
            _activeConnectedDeviceIds.value = _activeConnectedDeviceIds.value - device.id
        }
    }

    fun submitUsbHidScan(
        device: FaceDevice?,
        rawInput: String,
        eventType: DeviceEventType = DeviceEventType.ATTENDANCE,
        directionOverride: AttendanceDirection? = null
    ) {
        val clean = rawInput.trim()
        if (clean.isBlank()) {
            onMessage("Masukkan NISN / ID siswa / JSON dari terminal terlebih dahulu.")
            return
        }
        scope.launch {
            val targetDevice = device ?: FaceDevice(
                id = "usb_hid_terminal",
                name = "Terminal USB / HID",
                deviceCode = "USB_HID",
                protocol = FaceDeviceProtocol.USB_HID.name,
                directionMode = DeviceDirectionMode.AUTO_SCHEDULE.name,
                autoRecordAttendance = true,
                autoEnrollFace = true,
                active = true
            )
            val payload = if (clean.startsWith("{")) {
                FaceDevicePayloadParser.parseSinglePayload(clean, defaultEventType = eventType)
            } else {
                ParsedHardwareFacePayload(
                    eventType = eventType,
                    deviceCode = targetDevice.deviceCode,
                    authToken = "",
                    studentAccountId = "",
                    studentNisn = clean.take(40),
                    studentEmail = if (clean.contains("@")) clean.lowercase() else "",
                    studentName = "",
                    direction = directionOverride,
                    confidenceScore = 1.0,
                    photoBase64 = "",
                    faceEmbedding = emptyList(),
                    eventTimeWib = TimeAndPrayerUtils.currentTimeWib()
                )
            }
            if (payload == null) {
                onMessage("Format data dari terminal tidak valid.")
                return@launch
            }
            val effectivePayload = if (directionOverride != null && payload.direction == null) {
                payload.copy(direction = directionOverride)
            } else {
                payload
            }
            val res = processIncomingHardwarePayload(
                device = targetDevice,
                payload = effectivePayload,
                sourceProtocol = FaceDeviceProtocol.USB_HID.name
            )
            if (!res.success) {
                onMessage(res.message)
            }
        }
    }

    suspend fun processIncomingHardwarePayload(
        device: FaceDevice,
        payload: ParsedHardwareFacePayload,
        sourceProtocol: String,
        logNewEventDoc: Boolean = true
    ): HardwareWebhookResponse = eventMutex.withLock {
        val nowWib = TimeAndPrayerUtils.currentTimeWib()
        val eventTimeWib = payload.eventTimeWib.ifBlank { nowWib }
        val dateKey = TimeAndPrayerUtils.todayDateKeyWib()
        val monthKey = TimeAndPrayerUtils.currentMonthKeyWib()
        val config = getSchoolConfig()

        if (payload.eventType == DeviceEventType.HEARTBEAT) {
            if (device.id.isNotBlank() && device.id != "usb_hid_terminal") {
                repository.updateFaceDeviceRuntimeStatus(
                    deviceId = device.id,
                    onlineStatus = DeviceConnectionStatus.CONNECTED,
                    lastHeartbeatWib = nowWib,
                    lastEventSummary = "Heartbeat alat aktif ($nowWib WIB)"
                )
            }
            return@withLock HardwareWebhookResponse(200, true, "Heartbeat alat diterima")
        }

        // Deduplicate burst events from terminals within 8 seconds
        val dedupStudentKey = payload.studentAccountId
            .ifBlank { payload.studentNisn }
            .ifBlank { payload.studentEmail }
            .ifBlank { payload.faceEmbedding.take(4).joinToString(",") }
        val dedupKey = "${device.id}_${payload.eventType.name}_${dedupStudentKey}_$eventTimeWib"
        val nowMs = System.currentTimeMillis()
        recentProcessedKeys.entries.removeAll { nowMs - it.value > 15_000L }
        val prevMs = recentProcessedKeys[dedupKey]
        if (dedupStudentKey.isNotBlank() && prevMs != null && (nowMs - prevMs) < 8_000L) {
            return@withLock HardwareWebhookResponse(200, true, "Event duplikat diabaikan (baru saja diproses)")
        }
        recentProcessedKeys[dedupKey] = nowMs

        val effectiveStudents = getAccounts().filter { it.role == UserRole.SISWA.name && it.active }
        var matchedStudent = resolveStudentForPayload(payload)
        var resolvedScore = payload.confidenceScore
        var extractedFromPhotoEmbedding: List<Double> = emptyList()
        var extractedThumbnailBase64 = payload.photoBase64.take(60000)

        // Extract local 80-dim ML Kit embedding whenever hardware provides a face image
        if (payload.photoBase64.isNotBlank()) {
            val bitmap = withContext(Dispatchers.Default) {
                ImageUtils.decodeBase64ToBitmap(payload.photoBase64)
            }
            if (bitmap != null) {
                val extractRes = withContext(Dispatchers.Default) {
                    FaceBiometricEngine.extractBiometricProfile(bitmap, includeThumbnail = true)
                }
                bitmap.recycle()
                if (extractRes is FaceExtractionResult.Success) {
                    extractedFromPhotoEmbedding = extractRes.embedding
                    if (extractRes.faceThumbnailBase64.isNotBlank()) {
                        extractedThumbnailBase64 = extractRes.faceThumbnailBase64
                    }
                }
            }
        }

        val effectiveEmbedding = when {
            extractedFromPhotoEmbedding.size == 80 -> extractedFromPhotoEmbedding
            payload.faceEmbedding.isNotEmpty() -> payload.faceEmbedding
            else -> emptyList()
        }

        // For attendance, allow biometric matching if student NISN/ID was omitted by raw camera terminal
        if (matchedStudent == null && payload.eventType == DeviceEventType.ATTENDANCE && effectiveEmbedding.size == 80) {
            val matchRes = FaceBiometricEngine.findBestMatch(effectiveEmbedding, effectiveStudents)
            if (matchRes.matchedStudent != null) {
                matchedStudent = matchRes.matchedStudent
                resolvedScore = matchRes.score
            }
        }

        val resolvedDirection = payload.direction ?: when (device.directionModeEnum()) {
            DeviceDirectionMode.DATANG -> AttendanceDirection.DATANG
            DeviceDirectionMode.PULANG -> AttendanceDirection.PULANG
            DeviceDirectionMode.AUTO_SCHEDULE -> TimeAndPrayerUtils.suggestedAttendanceDirection(eventTimeWib, config)
        }

        suspend fun recordAudit(status: DeviceEventProcessStatus, msg: String) {
            if (device.id.isNotBlank() && device.id != "usb_hid_terminal") {
                repository.updateFaceDeviceRuntimeStatus(
                    deviceId = device.id,
                    onlineStatus = DeviceConnectionStatus.CONNECTED,
                    lastHeartbeatWib = nowWib,
                    lastEventSummary = msg.take(240)
                )
            }
            if (logNewEventDoc) {
                repository.recordDeviceFaceEvent(
                    device = device,
                    eventType = payload.eventType,
                    studentNisn = matchedStudent?.identityNumber ?: payload.studentNisn,
                    studentAccountId = matchedStudent?.id ?: payload.studentAccountId,
                    studentName = matchedStudent?.fullName ?: payload.studentName,
                    className = matchedStudent?.className.orEmpty(),
                    direction = resolvedDirection,
                    confidenceScore = resolvedScore,
                    facePhotoBase64 = extractedThumbnailBase64.take(55000),
                    faceEmbedding = effectiveEmbedding.take(80),
                    eventTimeWib = eventTimeWib,
                    dateKey = dateKey,
                    processStatus = status,
                    processMessage = msg,
                    sourceProtocol = sourceProtocol,
                    schoolConfig = config
                )
            }
        }

        if (matchedStudent == null) {
            val failMsg = "Siswa tidak ditemukan (NISN=${payload.studentNisn.ifBlank { "-" }}, ID=${payload.studentAccountId.ifBlank { "-" }})."
            recordAudit(DeviceEventProcessStatus.FAILED, failMsg)
            return@withLock HardwareWebhookResponse(404, false, failMsg)
        }

        when (payload.eventType) {
            DeviceEventType.FACE_ENROLL -> {
                if (!device.autoEnrollFace) {
                    val denyMsg = "Perekaman wajah dari alat ${device.name} dinonaktifkan di pengaturan perangkat."
                    recordAudit(DeviceEventProcessStatus.FAILED, denyMsg)
                    return@withLock HardwareWebhookResponse(403, false, denyMsg, matchedStudent.fullName)
                }
                if (effectiveEmbedding.isEmpty()) {
                    val emptyVecMsg = "Alat ${device.name} tidak mengirimkan foto wajah yang jelas atau vektor biometrik untuk perekaman ${matchedStudent.fullName}."
                    recordAudit(DeviceEventProcessStatus.FAILED, emptyVecMsg)
                    return@withLock HardwareWebhookResponse(400, false, emptyVecMsg, matchedStudent.fullName)
                }
                if (effectiveEmbedding.size == 80) {
                    val collision = FaceBiometricEngine.checkEnrollmentCollision(
                        probe = effectiveEmbedding,
                        targetStudentId = matchedStudent.id,
                        enrolledStudents = effectiveStudents
                    )
                    if (collision.hasCollision && collision.conflictingStudent != null) {
                        val clashMsg = "Perekaman ditolak: wajah dari alat mirip dengan ${collision.conflictingStudent.fullName} (${collision.conflictingStudent.className})."
                        recordAudit(DeviceEventProcessStatus.FAILED, clashMsg)
                        return@withLock HardwareWebhookResponse(409, false, clashMsg, matchedStudent.fullName)
                    }
                }
                val enrollRes = repository.enrollStudentFace(
                    studentId = matchedStudent.id,
                    embedding = effectiveEmbedding,
                    facePhotoBase64 = extractedThumbnailBase64
                )
                return@withLock enrollRes.fold(
                    onSuccess = {
                        appContext?.let { AdminSoundNotifier.playFaceEnrollSuccessSound(it) }
                        val okMsg = "Perekaman wajah ${matchedStudent.fullName} (${matchedStudent.className}) dari alat ${device.name} berhasil!"
                        onMessage(okMsg)
                        recordAudit(DeviceEventProcessStatus.PROCESSED, okMsg)
                        HardwareWebhookResponse(200, true, okMsg, matchedStudent.fullName)
                    },
                    onFailure = { err ->
                        val errMsg = err.localizedMessage ?: "Gagal menyimpan rekaman wajah dari alat."
                        recordAudit(DeviceEventProcessStatus.FAILED, errMsg)
                        HardwareWebhookResponse(500, false, errMsg, matchedStudent.fullName)
                    }
                )
            }

            DeviceEventType.ATTENDANCE -> {
                if (!device.autoRecordAttendance) {
                    val denyMsg = "Pencatatan presensi otomatis untuk alat ${device.name} dinonaktifkan."
                    recordAudit(DeviceEventProcessStatus.FAILED, denyMsg)
                    return@withLock HardwareWebhookResponse(403, false, denyMsg, matchedStudent.fullName)
                }
                val windowEval = TimeAndPrayerUtils.evaluateAttendanceWindow(resolvedDirection, eventTimeWib, config)
                if (!windowEval.allowedToScan) {
                    val lockedMsg = "${matchedStudent.fullName}: ${windowEval.detailMessage}"
                    recordAudit(DeviceEventProcessStatus.FAILED, lockedMsg)
                    onMessage(lockedMsg)
                    return@withLock HardwareWebhookResponse(403, false, lockedMsg, matchedStudent.fullName)
                }

                val allAccounts = getAccounts()
                val resolvedWaliEmail = allAccounts.firstOrNull {
                    it.role == UserRole.WALI_KELAS.name &&
                        it.active &&
                        it.className.equals(matchedStudent.className, ignoreCase = true)
                }?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
                    ?: matchedStudent.waliKelasEmail.trim().lowercase()
                val resolvedBkEmails = ((config?.bkEmails ?: emptyList()) +
                    allAccounts.filter { it.role == UserRole.GURU_BK.name && it.active }.map { it.email } +
                    matchedStudent.bkEmails)
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
                val resolvedAdminEmails = ((config?.adminEmails ?: emptyList()) +
                    allAccounts.filter { it.role == UserRole.ADMIN.name && it.active }.map { it.email } +
                    matchedStudent.adminEmails +
                    AppConstants.BOOTSTRAPPED_ADMIN_EMAIL +
                    cleanEmail)
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)

                val lat = config?.latitude ?: 0.0
                val lon = config?.longitude ?: 0.0
                val locTag = device.locationLabel.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                val notes = "${resolvedDirection.label} (${windowEval.punctualityLabel}) • Alat ${device.name}$locTag"

                val recRes = repository.recordFaceAttendance(
                    student = matchedStudent,
                    dateKey = dateKey,
                    monthKey = monthKey,
                    checkInTimeWib = eventTimeWib,
                    faceMatchScore = resolvedScore.coerceIn(0.0, 1.0),
                    latitude = lat,
                    longitude = lon,
                    distanceMeters = 0.0,
                    withinRadius = true,
                    recordedByName = "${device.name} (${device.deviceCode})",
                    notes = notes,
                    status = AttendanceStatus.HADIR,
                    direction = resolvedDirection,
                    resolvedWaliKelasEmail = resolvedWaliEmail,
                    resolvedBkEmails = resolvedBkEmails,
                    resolvedAdminEmails = resolvedAdminEmails
                )
                return@withLock recRes.fold(
                    onSuccess = { writeRes ->
                        appContext?.let { AdminSoundNotifier.playAttendanceSuccessSound(it) }
                        val syncSuffix = if (writeRes.syncedToCloud) "" else " (offline)"
                        val okMsg = "Alat ${device.name}: Kehadiran ${resolvedDirection.label} ${matchedStudent.fullName} (${matchedStudent.className}) tercatat$syncSuffix [${windowEval.punctualityLabel}]"
                        onMessage(okMsg)
                        recordAudit(DeviceEventProcessStatus.PROCESSED, okMsg)
                        HardwareWebhookResponse(200, true, okMsg, matchedStudent.fullName)
                    },
                    onFailure = { err ->
                        val errMsg = err.localizedMessage ?: "Gagal mencatat kehadiran dari alat."
                        recordAudit(DeviceEventProcessStatus.FAILED, errMsg)
                        HardwareWebhookResponse(500, false, errMsg, matchedStudent.fullName)
                    }
                )
            }

            DeviceEventType.HEARTBEAT -> {
                HardwareWebhookResponse(200, true, "Heartbeat alat diterima")
            }
        }
    }

    private fun resolveStudentForPayload(payload: ParsedHardwareFacePayload): UserAccount? {
        val students = getAccounts().filter { it.role == UserRole.SISWA.name && it.active }
        if (payload.studentAccountId.isNotBlank()) {
            students.firstOrNull { it.id == payload.studentAccountId }?.let { return it }
        }
        if (payload.studentNisn.isNotBlank()) {
            val cleanCode = payload.studentNisn.trim()
            students.firstOrNull {
                it.identityNumber.equals(cleanCode, ignoreCase = true) ||
                    it.barcodeValue.equals(cleanCode, ignoreCase = true)
            }?.let { return it }
        }
        if (payload.studentEmail.isNotBlank()) {
            students.firstOrNull { it.email.equals(payload.studentEmail, ignoreCase = true) }?.let { return it }
        }
        return null
    }

    private fun disposeNetworkListenersOnly() {
        localServer.stop()
        pollJobs.values.forEach { it.cancel() }
        pollJobs.clear()
        activeWebSockets.values.forEach { runCatching { it.close(1000, "Disposed") } }
        activeWebSockets.clear()
        _activeConnectedDeviceIds.value = emptySet()
        stopLanDiscovery()
    }

    fun dispose() {
        disposeNetworkListenersOnly()
    }
}

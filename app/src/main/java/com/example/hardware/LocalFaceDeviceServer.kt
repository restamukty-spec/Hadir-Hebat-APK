package com.example.hardware

import com.example.data.model.DeviceEventType
import com.example.data.model.FaceDevice
import com.example.data.model.UserAccount
import com.example.util.TimeAndPrayerUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale

data class HardwareWebhookResponse(
    val statusCode: Int,
    val success: Boolean,
    val message: String,
    val studentName: String = ""
)

/**
 * Embedded LAN HTTP/1.1 webhook receiver so external face recognition hardware (ZKTeco/Hikvision
 * bridge, Raspberry Pi, ESP32-CAM, or school mini-PC/kiosk) can push attendance scans and
 * face enrollments directly to this Android app over school Wi-Fi in real time.
 */
class LocalFaceDeviceServer(
    private val scope: CoroutineScope,
    private val getDevices: () -> List<FaceDevice>,
    private val getStudents: () -> List<UserAccount>,
    private val onPayloadReceived: suspend (device: FaceDevice, payload: ParsedHardwareFacePayload) -> HardwareWebhookResponse,
    private val onStatusChanged: (running: Boolean, port: Int, error: String?) -> Unit
) {
    companion object {
        const val DEFAULT_PORT = 8765
        private const val MAX_BODY_BYTES = 512 * 1024 // 512 KB cap for safety

        fun getLocalWifiIpv4Addresses(): List<String> {
            return runCatching {
                NetworkInterface.getNetworkInterfaces()
                    ?.toList()
                    ?.filter { it.isUp && !it.isLoopback }
                    ?.flatMap { it.inetAddresses.toList() }
                    ?.filterIsInstance<Inet4Address>()
                    ?.filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    ?.mapNotNull { it.hostAddress }
                    ?.distinct()
                    .orEmpty()
            }.getOrDefault(emptyList())
        }
    }

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    @Volatile
    var activePort: Int = DEFAULT_PORT
        private set

    fun start(port: Int = DEFAULT_PORT) {
        val safePort = port.coerceIn(8000, 65535)
        if (isRunning && activePort == safePort) return
        stop()

        acceptJob = scope.launch(Dispatchers.IO) {
            try {
                val socket = ServerSocket(safePort)
                socket.reuseAddress = true
                serverSocket = socket
                activePort = safePort
                isRunning = true
                onStatusChanged(true, safePort, null)

                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (e: Exception) {
                        if (!isActive || socket.isClosed) break
                        continue
                    }
                    launch {
                        handleClient(client)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                isRunning = false
                onStatusChanged(false, safePort, "Server LAN gagal berjalan di port $safePort: ${e.localizedMessage}")
            } finally {
                isRunning = false
                runCatching { serverSocket?.close() }
                serverSocket = null
            }
        }
    }

    fun stop() {
        isRunning = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
        onStatusChanged(false, activePort, null)
    }

    private suspend fun handleClient(client: Socket) {
        try {
            client.soTimeout = 5000
            val input = BufferedInputStream(client.getInputStream())
            val headerBytes = readUntilHeaderEnd(input) ?: run {
                writeJsonResponse(client, 400, """{"ok":false,"message":"Invalid HTTP request"}""")
                return
            }

            val headerText = headerBytes.toString(Charsets.UTF_8)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull()?.split(" ") ?: emptyList()
            if (requestLine.size < 2) {
                writeJsonResponse(client, 400, """{"ok":false,"message":"Malformed request line"}""")
                return
            }

            val method = requestLine[0].uppercase(Locale.US)
            val rawPath = requestLine[1].substringBefore("?")
            val headers = mutableMapOf<String, String>()
            for (i in 1 until lines.size) {
                val line = lines[i]
                val idx = line.indexOf(':')
                if (idx > 0) {
                    headers[line.substring(0, idx).trim().lowercase(Locale.US)] =
                        line.substring(idx + 1).trim()
                }
            }

            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            if (contentLength > MAX_BODY_BYTES) {
                writeJsonResponse(client, 413, """{"ok":false,"message":"Payload too large (max 512KB)"}""")
                return
            }

            val bodyStr = if (contentLength > 0) {
                val bodyBuf = ByteArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val n = input.read(bodyBuf, readTotal, contentLength - readTotal)
                    if (n <= 0) break
                    readTotal += n
                }
                String(bodyBuf, 0, readTotal, Charsets.UTF_8)
            } else {
                ""
            }

            val authToken = headers["x-device-token"]
                ?: headers["authorization"]?.removePrefix("Bearer ")?.removePrefix("bearer ")?.trim()
                ?: ""

            if (method == "GET" && (rawPath == "/api/health" || rawPath == "/health" || rawPath == "/")) {
                val json = MiniJson.stringify(
                    linkedMapOf(
                        "ok" to true,
                        "app" to "HadirHebat",
                        "port" to activePort,
                        "serverTimeWib" to TimeAndPrayerUtils.currentTimeWib()
                    )
                )
                writeJsonResponse(client, 200, json)
                return
            }

            val activeDevices = getDevices().filter { it.active }
            if (method == "GET" && rawPath == "/api/students") {
                val authorizedDevice = activeDevices.firstOrNull {
                    FaceDeviceSecurity.matchesToken(authToken, it.authTokenHash)
                }
                if (authorizedDevice == null) {
                    writeJsonResponse(client, 401, """{"ok":false,"message":"Unauthorized: token alat tidak valid"}""")
                    return
                }
                val rosterJson = FaceDevicePayloadParser.buildStudentRosterJson(getStudents(), includeEmbeddings = true)
                writeJsonResponse(client, 200, rosterJson)
                return
            }

            if (method == "POST" && (rawPath == "/api/face-event" || rawPath == "/api/face-attendance" || rawPath == "/api/face-enroll")) {
                val defaultType = if (rawPath == "/api/face-enroll") DeviceEventType.FACE_ENROLL else DeviceEventType.ATTENDANCE
                val parsed = FaceDevicePayloadParser.parseSinglePayload(
                    rawJson = bodyStr,
                    headerToken = authToken,
                    defaultEventType = defaultType
                )
                if (parsed == null) {
                    writeJsonResponse(client, 400, """{"ok":false,"message":"Payload JSON tidak valid"}""")
                    return
                }

                val matchedDevice = activeDevices.firstOrNull { dev ->
                    val tokenOk = FaceDeviceSecurity.matchesToken(parsed.authToken, dev.authTokenHash)
                    val codeMatches = parsed.deviceCode.isBlank() || dev.deviceCode.equals(parsed.deviceCode, ignoreCase = true)
                    tokenOk && codeMatches
                } ?: activeDevices.firstOrNull { dev ->
                    FaceDeviceSecurity.matchesToken(parsed.authToken, dev.authTokenHash)
                }

                if (matchedDevice == null) {
                    writeJsonResponse(client, 401, """{"ok":false,"message":"Unauthorized: device token atau kode alat tidak terdaftar"}""")
                    return
                }

                val result = onPayloadReceived(matchedDevice, parsed)
                val respMap = linkedMapOf<String, Any?>(
                    "ok" to result.success,
                    "message" to result.message
                )
                if (result.studentName.isNotBlank()) respMap["studentName"] = result.studentName
                writeJsonResponse(client, result.statusCode, MiniJson.stringify(respMap))
                return
            }

            writeJsonResponse(client, 404, """{"ok":false,"message":"Endpoint tidak ditemukan"}""")
        } catch (_: Exception) {
            runCatching {
                writeJsonResponse(client, 500, """{"ok":false,"message":"Kesalahan internal pemrosesan event alat"}""")
            }
        } finally {
            runCatching { client.close() }
        }
    }

    private fun readUntilHeaderEnd(input: BufferedInputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        var matched = 0
        val maxHeader = 16 * 1024
        while (out.size() < maxHeader) {
            val b = input.read()
            if (b == -1) return null
            out.write(b)
            matched = when {
                matched == 0 && b == '\r'.code -> 1
                matched == 1 && b == '\n'.code -> 2
                matched == 2 && b == '\r'.code -> 3
                matched == 3 && b == '\n'.code -> return out.toByteArray()
                else -> if (b == '\r'.code) 1 else 0
            }
        }
        return null
    }

    private suspend fun writeJsonResponse(client: Socket, statusCode: Int, jsonBody: String) {
        withContext(Dispatchers.IO) {
            val statusText = when (statusCode) {
                200 -> "OK"
                202 -> "Accepted"
                400 -> "Bad Request"
                401 -> "Unauthorized"
                404 -> "Not Found"
                413 -> "Payload Too Large"
                else -> "Internal Server Error"
            }
            val bodyBytes = jsonBody.toByteArray(Charsets.UTF_8)
            val headers = buildString {
                append("HTTP/1.1 $statusCode $statusText\r\n")
                append("Content-Type: application/json; charset=utf-8\r\n")
                append("Content-Length: ${bodyBytes.size}\r\n")
                append("Connection: close\r\n\r\n")
            }
            val out = client.getOutputStream()
            out.write(headers.toByteArray(Charsets.US_ASCII))
            out.write(bodyBytes)
            out.flush()
        }
    }
}

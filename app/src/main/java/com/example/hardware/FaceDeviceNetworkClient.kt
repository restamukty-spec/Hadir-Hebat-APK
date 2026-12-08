package com.example.hardware

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

data class LanDiscoveredService(
    val serviceName: String,
    val hostIp: String,
    val port: Int,
    val suggestedUrl: String
)

data class HttpExchangeResult(
    val success: Boolean,
    val statusCode: Int,
    val body: String,
    val errorMessage: String? = null
)

/**
 * Outbound client for connecting to external face recognition terminals over:
 * 1. Verified HTTPS / WSS endpoints (via OkHttp with standard TLS).
 * 2. Verified private school LAN IPv4 addresses (192.168.x.x / 10.x.x.x / 172.16-31.x.x)
 *    for hardware appliances exposing local HTTP/WebSocket APIs without relaxing global cleartext rules.
 * 3. Android NsdManager (mDNS) auto-discovery on the school Wi-Fi network.
 */
object FaceDeviceNetworkClient {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    suspend fun pingEndpoint(endpointUrl: String, authToken: String = ""): HttpExchangeResult {
        val clean = endpointUrl.trim().trimEnd('/')
        val (safe, err) = FaceDeviceSecurity.isSafeOutboundEndpoint(clean)
        if (!safe) return HttpExchangeResult(false, 0, "", err)
        if (clean.isBlank()) return HttpExchangeResult(false, 0, "", "URL endpoint alat belum diisi.")

        val uri = runCatching { URI(clean) }.getOrNull()
            ?: return HttpExchangeResult(false, 0, "", "URL endpoint tidak valid.")
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()

        return if (scheme == "ws" || scheme == "wss") {
            testTcpReachability(uri.host, if (uri.port > 0) uri.port else if (scheme == "wss") 443 else 80)
        } else {
            val res = executeHttp(method = "GET", fullUrl = "$clean/api/health", authToken = authToken)
            if (res.success || res.statusCode in 200..499) {
                res.copy(success = true)
            } else {
                // Fallback to root GET for generic devices without /api/health
                val rootRes = executeHttp(method = "GET", fullUrl = clean, authToken = authToken)
                if (rootRes.success || rootRes.statusCode in 200..499) {
                    rootRes.copy(success = true)
                } else {
                    rootRes
                }
            }
        }
    }

    suspend fun pollEvents(endpointUrl: String, authToken: String = ""): HttpExchangeResult {
        val clean = endpointUrl.trim().trimEnd('/')
        val (safe, err) = FaceDeviceSecurity.isSafeOutboundEndpoint(clean)
        if (!safe || clean.isBlank()) {
            return HttpExchangeResult(false, 0, "", err.ifBlank { "Endpoint kosong." })
        }
        val firstTry = executeHttp("GET", "$clean/api/events", authToken)
        if (firstTry.success) return firstTry
        return if (firstTry.statusCode == 404) {
            executeHttp("GET", "$clean/events", authToken)
        } else {
            firstTry
        }
    }

    suspend fun pushStudentRoster(endpointUrl: String, rosterJson: String, authToken: String = ""): HttpExchangeResult {
        val clean = endpointUrl.trim().trimEnd('/')
        val (safe, err) = FaceDeviceSecurity.isSafeOutboundEndpoint(clean)
        if (!safe || clean.isBlank()) {
            return HttpExchangeResult(false, 0, "", err.ifBlank { "Endpoint alat belum diisi." })
        }
        val firstTry = executeHttp("POST", "$clean/api/students/sync", authToken, rosterJson)
        if (firstTry.success) return firstTry
        return if (firstTry.statusCode == 404) {
            executeHttp("POST", "$clean/students/sync", authToken, rosterJson)
        } else {
            firstTry
        }
    }

    fun openWebSocket(
        endpointUrl: String,
        authToken: String = "",
        onOpen: () -> Unit,
        onMessage: (String) -> Unit,
        onClosedOrError: (String?) -> Unit
    ): WebSocket? {
        val clean = endpointUrl.trim()
        val (safe, err) = FaceDeviceSecurity.isSafeOutboundEndpoint(clean)
        if (!safe || clean.isBlank()) {
            onClosedOrError(err.ifBlank { "Endpoint WebSocket kosong." })
            return null
        }
        val reqBuilder = Request.Builder().url(clean)
        if (authToken.isNotBlank()) {
            reqBuilder.addHeader("X-Device-Token", authToken)
            reqBuilder.addHeader("Authorization", "Bearer $authToken")
        }
        return okHttpClient.newWebSocket(
            reqBuilder.build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    onOpen()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    onMessage(text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                    onClosedOrError(reason.ifBlank { "Koneksi WebSocket ditutup." })
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    onClosedOrError(t.localizedMessage ?: "Gagal terhubung ke WebSocket alat.")
                }
            }
        )
    }

    private suspend fun testTcpReachability(host: String, port: Int): HttpExchangeResult =
        withContext(Dispatchers.IO) {
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 4500)
                }
                HttpExchangeResult(true, 200, """{"ok":true}""")
            }.getOrElse { err ->
                HttpExchangeResult(false, 0, "", "Tidak dapat menjangkau $host:$port (${err.localizedMessage})")
            }
        }

    private suspend fun executeHttp(
        method: String,
        fullUrl: String,
        authToken: String,
        jsonBody: String? = null
    ): HttpExchangeResult = withContext(Dispatchers.IO) {
        val uri = runCatching { URI(fullUrl) }.getOrNull()
            ?: return@withContext HttpExchangeResult(false, 0, "", "URL tidak valid")
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()

        if (scheme == "https") {
            return@withContext runCatching {
                val builder = Request.Builder().url(fullUrl)
                if (authToken.isNotBlank()) {
                    builder.addHeader("X-Device-Token", authToken)
                    builder.addHeader("Authorization", "Bearer $authToken")
                }
                if (method == "POST") {
                    builder.post((jsonBody ?: "{}").toRequestBody(jsonMediaType))
                } else {
                    builder.get()
                }
                okHttpClient.newCall(builder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    HttpExchangeResult(
                        success = resp.isSuccessful,
                        statusCode = resp.code,
                        body = body,
                        errorMessage = if (resp.isSuccessful) null else "HTTP ${resp.code}"
                    )
                }
            }.getOrElse { e ->
                HttpExchangeResult(false, 0, "", e.localizedMessage ?: "Gagal terhubung HTTPS")
            }
        }

        // Private LAN HTTP socket client (only executed after FaceDeviceSecurity.isSafeOutboundEndpoint check)
        val host = uri.host.orEmpty()
        if (!FaceDeviceSecurity.isPrivateOrLocalHost(host)) {
            return@withContext HttpExchangeResult(false, 0, "", "HTTP non-TLS diblokir untuk host publik.")
        }
        val port = if (uri.port > 0) uri.port else 80
        val pathAndQuery = buildString {
            append(uri.rawPath?.takeIf { it.isNotBlank() } ?: "/")
            if (!uri.rawQuery.isNullOrBlank()) {
                append("?").append(uri.rawQuery)
            }
        }

        return@withContext runCatching {
            Socket().use { socket ->
                socket.soTimeout = 6000
                socket.connect(InetSocketAddress(host, port), 4500)
                val bodyBytes = jsonBody?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
                val reqText = buildString {
                    append("$method $pathAndQuery HTTP/1.1\r\n")
                    append("Host: $host:$port\r\n")
                    append("Accept: application/json\r\n")
                    append("Connection: close\r\n")
                    if (authToken.isNotBlank()) {
                        append("X-Device-Token: $authToken\r\n")
                        append("Authorization: Bearer $authToken\r\n")
                    }
                    if (method == "POST") {
                        append("Content-Type: application/json; charset=utf-8\r\n")
                        append("Content-Length: ${bodyBytes.size}\r\n")
                    }
                    append("\r\n")
                }
                val out = socket.getOutputStream()
                out.write(reqText.toByteArray(Charsets.US_ASCII))
                if (method == "POST" && bodyBytes.isNotEmpty()) {
                    out.write(bodyBytes)
                }
                out.flush()

                val input = BufferedInputStream(socket.getInputStream())
                val rawResp = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (total < 1024 * 1024) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    rawResp.write(buf, 0, n)
                    total += n
                }
                val respStr = rawResp.toString(Charsets.UTF_8.name())
                val headerEndIdx = respStr.indexOf("\r\n\r\n")
                val headerBlock = if (headerEndIdx >= 0) respStr.substring(0, headerEndIdx) else respStr
                val respBody = if (headerEndIdx >= 0) respStr.substring(headerEndIdx + 4) else ""
                val statusLine = headerBlock.lineSequence().firstOrNull().orEmpty()
                val code = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: 0
                HttpExchangeResult(
                    success = code in 200..299,
                    statusCode = code,
                    body = respBody,
                    errorMessage = if (code in 200..299) null else "HTTP $code dari $host:$port"
                )
            }
        }.getOrElse { err ->
            HttpExchangeResult(false, 0, "", "Gagal terhubung ke $host:$port: ${err.localizedMessage}")
        }
    }

    /**
     * Discovers local face recognition terminals/services advertised via mDNS (_http._tcp.) on school Wi-Fi.
     * Caller invokes the returned stop lambda to stop discovery cleanly.
     */
    fun startLanDiscovery(
        context: Context,
        onFound: (LanDiscoveredService) -> Unit,
        onError: (String) -> Unit
    ): () -> Unit {
        val nsdManager = runCatching {
            context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: run {
            onError("Layanan pencarian Wi-Fi (NSD) tidak tersedia pada perangkat ini.")
            return {}
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsdManager.resolveService(
                    serviceInfo,
                    object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit

                        override fun onServiceResolved(info: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val ip = info.host?.hostAddress ?: return
                            val port = info.port
                            if (port > 0) {
                                onFound(
                                    LanDiscoveredService(
                                        serviceName = info.serviceName,
                                        hostIp = ip,
                                        port = port,
                                        suggestedUrl = "http://$ip:$port"
                                    )
                                )
                            }
                        }
                    }
                )
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                onError("Gagal memulai pencarian alat di jaringan Wi-Fi (kode $errorCode).")
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }

        runCatching {
            nsdManager.discoverServices("_http._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            onError(it.localizedMessage ?: "Tidak dapat memindai jaringan Wi-Fi.")
        }

        return {
            runCatching { nsdManager.stopServiceDiscovery(listener) }
        }
    }
}

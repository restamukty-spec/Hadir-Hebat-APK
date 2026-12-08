package com.example.hardware

import com.example.data.model.AttendanceDirection
import com.example.data.model.DeviceEventType
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.sqrt

data class ParsedHardwareFacePayload(
    val eventType: DeviceEventType,
    val deviceCode: String,
    val authToken: String,
    val studentAccountId: String,
    val studentNisn: String,
    val studentEmail: String,
    val studentName: String,
    val direction: AttendanceDirection?,
    val confidenceScore: Double,
    val photoBase64: String,
    val faceEmbedding: List<Double>,
    val eventTimeWib: String
)

object FaceDeviceSecurity {
    private val random = SecureRandom()

    fun generatePairingToken(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return "hhd_" + bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashToken(plainToken: String): String {
        val normalized = plainToken.trim()
        if (normalized.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun tokenHint(plainToken: String): String {
        val clean = plainToken.trim()
        if (clean.length <= 4) return "••••"
        return "••••" + clean.takeLast(4).uppercase()
    }

    fun matchesToken(plainToken: String, storedHash: String): Boolean {
        val incomingHash = hashToken(plainToken)
        if (incomingHash.isBlank() || storedHash.isBlank()) return false
        return MessageDigest.isEqual(
            incomingHash.toByteArray(Charsets.US_ASCII),
            storedHash.trim().lowercase().toByteArray(Charsets.US_ASCII)
        )
    }

    fun isSafeOutboundEndpoint(rawUrl: String): Pair<Boolean, String> {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return true to ""
        val uri = runCatching { URI(clean) }.getOrNull()
            ?: return false to "Format URL alat tidak valid."
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) return false to "Host / IP alat tidak boleh kosong."

        // Block AWS/GCP/Azure link-local metadata endpoints to prevent SSRF
        if (host == "169.254.169.254" || host == "metadata.google.internal") {
            return false to "Alamat host tidak diizinkan."
        }

        if (scheme == "https" || scheme == "wss") {
            return true to ""
        }
        if (scheme == "http" || scheme == "ws") {
            val privateLan = isPrivateOrLocalHost(host)
            return if (privateLan) {
                true to ""
            } else {
                false to "Alamat publik wajib menggunakan HTTPS/WSS. HTTP/WS hanya diizinkan untuk IP jaringan LAN sekolah (192.168.x.x / 10.x.x.x)."
            }
        }
        return false to "Protokol endpoint harus https://, http:// (LAN), wss://, atau ws:// (LAN)."
    }

    fun isPrivateOrLocalHost(host: String): Boolean {
        val clean = host.trim().lowercase()
        if (clean == "localhost" || clean == "127.0.0.1" || clean.endsWith(".local")) return true
        if (clean.startsWith("192.168.") || clean.startsWith("10.")) return true
        if (clean.startsWith("172.")) {
            val second = clean.removePrefix("172.").substringBefore('.').toIntOrNull()
            if (second != null && second in 16..31) return true
        }
        return runCatching {
            val addr = InetAddress.getByName(clean)
            addr is Inet4Address && (addr.isSiteLocalAddress || addr.isLoopbackAddress)
        }.getOrDefault(false)
    }
}

/**
 * Pure-Kotlin RFC-8259 JSON parser and serializer so hardware payload parsing works
 * identically across Android runtime and pure JVM unit tests without org.json stubs.
 */
internal object MiniJson {
    fun parse(raw: String): Any? {
        val parser = Parser(raw)
        parser.skipWhitespace()
        if (parser.isEnd()) return null
        return parser.readValue()
    }

    fun escapeString(value: String): String = buildString(value.length + 2) {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u%04x".format(ch.code))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }

    fun stringify(value: Any?): String = when (value) {
        null -> "null"
        is Boolean, is Int, is Long -> value.toString()
        is Double -> if (value.isFinite()) value.toString() else "0.0"
        is Float -> if (value.isFinite()) value.toString() else "0.0"
        is String -> escapeString(value)
        is Map<*, *> -> value.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
            "${escapeString(k.toString())}:${stringify(v)}"
        }
        is Iterable<*> -> value.joinToString(prefix = "[", postfix = "]", separator = ",") { stringify(it) }
        else -> escapeString(value.toString())
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun isEnd(): Boolean = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        fun readValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) error("Unexpected end of JSON")
            return when (val ch = src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't', 'f' -> readBoolean()
                'n' -> readNull()
                '-', in '0'..'9' -> readNumber()
                else -> error("Unexpected char '$ch' at $pos")
            }
        }

        private fun readObject(): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                if (src[pos] != '"') error("Expected string key at $pos")
                val key = readString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') error("Expected ':' at $pos")
                pos++
                val value = readValue()
                map[key] = value
                skipWhitespace()
                if (pos >= src.length) error("Unterminated object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
            error("Unterminated object")
        }

        private fun readArray(): List<Any?> {
            pos++ // '['
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(readValue())
                skipWhitespace()
                if (pos >= src.length) error("Unterminated array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
            error("Unterminated array")
        }

        private fun readString(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) error("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) error("Invalid unicode escape")
                                val code = src.substring(pos, pos + 4).toInt(16)
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun readBoolean(): Boolean = if (src.startsWith("true", pos)) {
            pos += 4; true
        } else if (src.startsWith("false", pos)) {
            pos += 5; false
        } else {
            error("Invalid boolean at $pos")
        }

        private fun readNull(): Any? {
            if (src.startsWith("null", pos)) {
                pos += 4
                return null
            }
            error("Invalid null at $pos")
        }

        private fun readNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLongOrNull() ?: token.toDouble()
        }
    }
}

object FaceDevicePayloadParser {
    private val base64DataUriPrefix = Regex("^data:image/[^;]+;base64,", RegexOption.IGNORE_CASE)

    fun parseSinglePayload(
        rawJson: String,
        headerToken: String = "",
        defaultEventType: DeviceEventType = DeviceEventType.ATTENDANCE
    ): ParsedHardwareFacePayload? {
        @Suppress("UNCHECKED_CAST")
        val obj = runCatching { MiniJson.parse(rawJson) as? Map<String, Any?> }.getOrNull() ?: return null
        return parseJsonObject(obj, headerToken, defaultEventType)
    }

    fun parseBatchOrSingle(
        rawJson: String,
        headerToken: String = "",
        defaultEventType: DeviceEventType = DeviceEventType.ATTENDANCE
    ): List<ParsedHardwareFacePayload> {
        val parsed = runCatching { MiniJson.parse(rawJson) }.getOrNull() ?: return emptyList()
        return when (parsed) {
            is List<*> -> parsed.mapNotNull { item ->
                @Suppress("UNCHECKED_CAST")
                (item as? Map<String, Any?>)?.let { parseJsonObject(it, headerToken, defaultEventType) }
            }
            is Map<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                val obj = parsed as Map<String, Any?>
                val nestedEvents = (obj["events"] as? List<*>) ?: (obj["data"] as? List<*>)
                if (nestedEvents != null) {
                    nestedEvents.mapNotNull { item ->
                        @Suppress("UNCHECKED_CAST")
                        (item as? Map<String, Any?>)?.let { parseJsonObject(it, headerToken, defaultEventType) }
                    }
                } else {
                    listOfNotNull(parseJsonObject(obj, headerToken, defaultEventType))
                }
            }
            else -> emptyList()
        }
    }

    private fun parseJsonObject(
        obj: Map<String, Any?>,
        headerToken: String,
        defaultEventType: DeviceEventType
    ): ParsedHardwareFacePayload {
        val typeRaw = firstNonBlank(
            obj,
            "eventType", "event_type", "type", "action", "event"
        ).uppercase()
        val eventType = when {
            typeRaw.contains("ENROLL") || typeRaw.contains("REGISTER") || typeRaw.contains("REKAM") -> DeviceEventType.FACE_ENROLL
            typeRaw.contains("HEARTBEAT") || typeRaw.contains("PING") || typeRaw.contains("STATUS") -> DeviceEventType.HEARTBEAT
            typeRaw.contains("ATTEND") || typeRaw.contains("SCAN") || typeRaw.contains("ABSEN") || typeRaw.contains("PRESENSI") -> DeviceEventType.ATTENDANCE
            else -> defaultEventType
        }

        val dirRaw = firstNonBlank(
            obj,
            "direction", "mode", "attendanceType", "checkType", "inOut"
        ).uppercase()
        val direction = when {
            dirRaw.contains("PULANG") || dirRaw == "OUT" || dirRaw == "CHECKOUT" || dirRaw == "CHECK_OUT" -> AttendanceDirection.PULANG
            dirRaw.contains("DATANG") || dirRaw == "IN" || dirRaw == "CHECKIN" || dirRaw == "CHECK_IN" -> AttendanceDirection.DATANG
            else -> null
        }

        val rawConfidence = firstDouble(
            obj,
            "confidenceScore", "confidence", "score", "similarity",
            fallback = 0.95
        ).let { score ->
            when {
                score.isNaN() || score < 0.0 -> 0.0
                score > 1.0 && score <= 100.0 -> (score / 100.0).coerceIn(0.0, 1.0)
                else -> score.coerceIn(0.0, 1.0)
            }
        }

        val rawPhoto = firstNonBlank(
            obj,
            "facePhotoBase64", "photoBase64", "imageBase64", "faceImage", "image", "photo"
        ).replace(base64DataUriPrefix, "").trim().take(60000)

        val embList = (obj["faceEmbedding"] as? List<*>)
            ?: (obj["embedding"] as? List<*>)
            ?: (obj["faceVector"] as? List<*>)
            ?: (obj["descriptor"] as? List<*>)
        val normalizedEmbedding = normalizeEmbedding(embList)

        val nisn = firstNonBlank(
            obj,
            "studentNisn", "nisn", "identityNumber", "employeeNo", "userCode", "pin", "cardNo"
        ).take(40)
        val accountId = firstNonBlank(obj, "studentAccountId", "studentId", "accountId").take(128)
        val studentEmail = firstNonBlank(obj, "studentEmail", "email").lowercase().take(150)
        val studentName = firstNonBlank(obj, "studentName", "fullName", "name").take(100)
        val deviceCode = firstNonBlank(obj, "deviceCode", "deviceId", "sn", "terminalId").take(64)
        val token = headerToken.ifBlank {
            firstNonBlank(obj, "token", "authToken", "apiKey", "secret")
        }
        val timeWib = firstNonBlank(obj, "eventTimeWib", "timeWib", "time", "timestamp")
            .let { extractHhMm(it) }

        return ParsedHardwareFacePayload(
            eventType = eventType,
            deviceCode = deviceCode,
            authToken = token,
            studentAccountId = accountId,
            studentNisn = nisn,
            studentEmail = studentEmail,
            studentName = studentName,
            direction = direction,
            confidenceScore = rawConfidence,
            photoBase64 = rawPhoto,
            faceEmbedding = normalizedEmbedding,
            eventTimeWib = timeWib
        )
    }

    private fun normalizeEmbedding(list: List<*>?): List<Double> {
        if (list.isNullOrEmpty()) return emptyList()
        val raw = mutableListOf<Double>()
        for (item in list.take(128)) {
            val v = when (item) {
                is Number -> item.toDouble()
                is String -> item.toDoubleOrNull() ?: Double.NaN
                else -> Double.NaN
            }
            if (!v.isNaN() && v.isFinite()) {
                raw.add(v)
            }
        }
        if (raw.isEmpty()) return emptyList()
        val norm = sqrt(raw.sumOf { it * it }).coerceAtLeast(1e-9)
        return raw.map { ((it / norm) * 10000.0).toInt() / 10000.0 }
    }

    private fun firstDouble(obj: Map<String, Any?>, vararg keys: String, fallback: Double): Double {
        for (k in keys) {
            val v = obj[k] ?: continue
            when (v) {
                is Number -> return v.toDouble()
                is String -> v.toDoubleOrNull()?.let { return it }
            }
        }
        return fallback
    }

    private fun firstNonBlank(obj: Map<String, Any?>, vararg keys: String): String {
        for (k in keys) {
            val raw = obj[k] ?: continue
            val v = raw.toString().trim()
            if (v.isNotEmpty() && v != "null") return v
        }
        return ""
    }

    private fun extractHhMm(raw: String): String {
        if (raw.isBlank()) return ""
        val hhmmRegex = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
        val match = hhmmRegex.find(raw) ?: return ""
        val h = match.groupValues[1].toIntOrNull() ?: return ""
        val m = match.groupValues[2].toIntOrNull() ?: return ""
        return "%02d:%02d".format(h, m)
    }

    fun buildStudentRosterJson(accounts: List<UserAccount>, includeEmbeddings: Boolean = false): String {
        val students = accounts.filter { it.role == UserRole.SISWA.name && it.active }
        val arr = students.map { stu ->
            val map = linkedMapOf<String, Any?>(
                "studentAccountId" to stu.id,
                "studentNisn" to stu.identityNumber,
                "fullName" to stu.fullName,
                "className" to stu.className,
                "barcodeValue" to stu.barcodeValue.ifBlank { stu.identityNumber },
                "faceEnrolled" to stu.faceEnrolled
            )
            if (includeEmbeddings && stu.faceEmbedding.isNotEmpty()) {
                map["faceEmbedding"] = stu.faceEmbedding
            }
            map
        }
        return MiniJson.stringify(
            linkedMapOf(
                "count" to students.size,
                "students" to arr
            )
        )
    }
}

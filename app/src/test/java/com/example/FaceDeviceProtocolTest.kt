package com.example

import com.example.data.model.AttendanceDirection
import com.example.data.model.DeviceEventType
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.hardware.FaceDevicePayloadParser
import com.example.hardware.FaceDeviceSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class FaceDeviceProtocolTest {

    @Test
    fun pairingTokenHashingAndConstantTimeVerificationWork() {
        val token = FaceDeviceSecurity.generatePairingToken()
        assertTrue(token.startsWith("hhd_"))
        val hash = FaceDeviceSecurity.hashToken(token)
        assertEquals(64, hash.length)
        assertTrue(FaceDeviceSecurity.matchesToken(token, hash))
        assertFalse(FaceDeviceSecurity.matchesToken(token + "x", hash))
        assertFalse(FaceDeviceSecurity.matchesToken("", hash))
    }

    @Test
    fun ssrfAndCleartextEndpointValidationBlocksPublicHttpAndMetadata() {
        assertTrue(FaceDeviceSecurity.isSafeOutboundEndpoint("http://192.168.1.50:8080").first)
        assertTrue(FaceDeviceSecurity.isSafeOutboundEndpoint("http://10.0.0.15:8765").first)
        assertTrue(FaceDeviceSecurity.isSafeOutboundEndpoint("ws://192.168.0.20:81/ws").first)
        assertTrue(FaceDeviceSecurity.isSafeOutboundEndpoint("https://gate.sekolah.sch.id/api").first)
        assertTrue(FaceDeviceSecurity.isSafeOutboundEndpoint("wss://gate.sekolah.sch.id/ws").first)

        // Public cleartext HTTP & cloud metadata IPs must be rejected
        assertFalse(FaceDeviceSecurity.isSafeOutboundEndpoint("http://example.com/api").first)
        assertFalse(FaceDeviceSecurity.isSafeOutboundEndpoint("http://169.254.169.254/latest/meta-data").first)
        assertFalse(FaceDeviceSecurity.isSafeOutboundEndpoint("ftp://192.168.1.50").first)
    }

    @Test
    fun parseAttendanceAndEnrollmentPayloadsNormalizesFieldsAndVectors() {
        val attJson = """
            {
              "eventType": "SCAN",
              "deviceCode": "ZK_GATE_01",
              "nisn": "0081234567",
              "checkType": "CHECK_OUT",
              "confidence": 96.5,
              "timestamp": "2026-12-01 14:25:10"
            }
        """.trimIndent()
        val att = FaceDevicePayloadParser.parseSinglePayload(attJson, headerToken = "hhd_secret")
        assertNotNull(att)
        assertEquals(DeviceEventType.ATTENDANCE, att!!.eventType)
        assertEquals("ZK_GATE_01", att.deviceCode)
        assertEquals("0081234567", att.studentNisn)
        assertEquals(AttendanceDirection.PULANG, att.direction)
        assertEquals(0.965, att.confidenceScore, 0.001)
        assertEquals("14:25", att.eventTimeWib)
        assertEquals("hhd_secret", att.authToken)

        val enrollJson = """
            {
              "action": "FACE_ENROLL",
              "studentAccountId": "stu_01",
              "faceImage": "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
              "faceEmbedding": [3.0, 4.0]
            }
        """.trimIndent()
        val enroll = FaceDevicePayloadParser.parseSinglePayload(enrollJson)
        assertNotNull(enroll)
        assertEquals(DeviceEventType.FACE_ENROLL, enroll!!.eventType)
        assertEquals("/9j/4AAQSkZJRg==", enroll.photoBase64)
        assertEquals(2, enroll.faceEmbedding.size)
        val norm = sqrt(enroll.faceEmbedding.sumOf { it * it })
        assertEquals(1.0, norm, 0.001)
    }

    @Test
    fun parseBatchPayloadAndBuildRosterJsonWork() {
        val batchJson = """
            {
              "events": [
                {"eventType": "ATTENDANCE", "studentNisn": "111", "direction": "DATANG"},
                {"eventType": "HEARTBEAT", "deviceCode": "D1"}
              ]
            }
        """.trimIndent()
        val items = FaceDevicePayloadParser.parseBatchOrSingle(batchJson)
        assertEquals(2, items.size)
        assertEquals(DeviceEventType.ATTENDANCE, items[0].eventType)
        assertEquals(DeviceEventType.HEARTBEAT, items[1].eventType)

        val roster = FaceDevicePayloadParser.buildStudentRosterJson(
            accounts = listOf(
                UserAccount(
                    id = "s1",
                    fullName = "Budi Santoso",
                    role = UserRole.SISWA.name,
                    identityNumber = "00998877",
                    className = "7A",
                    faceEnrolled = true,
                    faceEmbedding = listOf(0.5, 0.5),
                    active = true
                ),
                UserAccount(
                    id = "w1",
                    fullName = "Bu Wali",
                    role = UserRole.WALI_KELAS.name,
                    active = true
                )
            ),
            includeEmbeddings = true
        )
        assertTrue(roster.contains("\"count\":1"))
        assertTrue(roster.contains("Budi Santoso"))
        assertFalse(roster.contains("Bu Wali"))
    }
}

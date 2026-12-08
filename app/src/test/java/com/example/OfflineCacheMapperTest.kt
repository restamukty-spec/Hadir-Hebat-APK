package com.example

import com.example.data.local.RoomConverters
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.local.toLoginAccountEntity
import com.example.data.local.toProfileEntity
import com.example.data.model.AttendanceRecord
import com.example.data.model.G7KaihLog
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineCacheMapperTest {

    @Test
    fun roomConverters_roundTripsStringListsAndIgnoresBlankEntries() {
        val converters = RoomConverters()
        val encoded = converters.fromStringList(listOf("admin@school.id", " bk@school.id ", ""))
        val decoded = converters.toStringList(encoded)
        assertEquals(listOf("admin@school.id", "bk@school.id"), decoded)
        assertEquals(emptyList<String>(), converters.toStringList(null))
        assertEquals(emptyList<String>(), converters.toStringList("   "))
    }

    @Test
    fun attendanceEntity_roundTripsDomainFieldsAndPreservesPendingSync() {
        val record = AttendanceRecord(
            id = "",
            studentAccountId = "stu_01",
            studentName = "Budi Santoso",
            studentEmail = "BUDI@SCHOOL.ID",
            studentNisn = "00998877",
            className = "8A",
            dateKey = "2026-11-29",
            monthKey = "2026-11",
            status = "HADIR",
            checkInTimeWib = "06:45",
            checkOutTimeWib = "14:05",
            dzuhurTimeWib = "11:40",
            dzuhurOnTime = true,
            faceMatchScore = 0.94,
            latitude = -8.0219,
            longitude = 112.1489,
            distanceMeters = 18.5,
            withinRadius = true,
            recordedByUid = "uid_admin",
            recordedByName = "Admin Sekolah",
            notes = "Presensi pagi",
            waliKelasEmail = "WALI8A@SCHOOL.ID",
            bkEmails = listOf("BK@SCHOOL.ID"),
            adminEmails = listOf("ADMIN@SCHOOL.ID")
        )

        val entity = record.toEntity(pendingSync = true, nowMillis = 1_700_000_000_000L)
        assertEquals("att_stu_01_2026-11-29", entity.id)
        assertTrue(entity.pendingSync)
        assertEquals("budi@school.id", entity.studentEmail)
        assertEquals("wali8a@school.id", entity.waliKelasEmail)
        assertEquals("14:05", entity.checkOutTimeWib)
        assertEquals("11:40", entity.dzuhurTimeWib)
        assertTrue(entity.dzuhurOnTime)

        val restored = entity.toDomain()
        assertEquals("att_stu_01_2026-11-29", restored.id)
        assertEquals("Budi Santoso", restored.studentName)
        assertEquals("8A", restored.className)
        assertEquals("06:45", restored.checkInTimeWib)
        assertEquals("14:05", restored.checkOutTimeWib)
        assertEquals("11:40", restored.dzuhurTimeWib)
        assertTrue(restored.dzuhurOnTime)
        assertEquals(0.94, restored.faceMatchScore, 0.0001)
        assertEquals(listOf("bk@school.id"), restored.bkEmails)
        assertEquals(listOf("admin@school.id"), restored.adminEmails)
    }

    @Test
    fun g7KaihEntity_roundTripsAllSevenHabitsAndPendingSync() {
        val log = G7KaihLog(
            id = "",
            studentAccountId = "stu_02",
            studentName = "Siti Aminah",
            studentEmail = "SITI@SCHOOL.ID",
            className = "7B",
            religion = "Islam",
            dateKey = "2026-11-29",
            monthKey = "2026-11",
            wakeUpDone = true,
            wakeUpTimeWib = "04:30",
            wakeUpOnTime = true,
            worshipDone = true,
            worshipSubuhTime = "04:40",
            worshipSubuhOnTime = true,
            worshipDzuhurTime = "11:40",
            worshipDzuhurOnTime = true,
            worshipDzuhurSource = "PRESENSI_SEKOLAH",
            exerciseDone = true,
            exerciseType = "Jogging",
            exerciseTimeWib = "06:00",
            mealBreakfastDone = true,
            mealLunchDone = false,
            mealDinnerDone = false,
            mealMenuNote = "Nasi, telur, sayur",
            studyDone = true,
            studyTimeWib = "19:15",
            studySubject = "Matematika",
            studyOnTime = true,
            libraryVisitDone = true,
            libraryVisitTimeWib = "09:40",
            libraryVisitRecordedBy = "Ibu Pustakawan",
            libraryBorrowedBookTitle = "Laskar Pelangi",
            libraryBorrowedTimeWib = "10:15",
            communityDone = true,
            communityActivity = "Kerja bakti",
            communityPhotoBase64 = "abc123",
            communityTimeWib = "16:00",
            sleepDone = true,
            sleepTimeWib = "21:00",
            sleepOnTime = true,
            completedCount = 7,
            waliKelasEmail = "WALI7B@SCHOOL.ID",
            bkEmails = listOf("BK@SCHOOL.ID"),
            adminEmails = listOf("ADMIN@SCHOOL.ID"),
            libraryEmails = listOf("PERPUS@SCHOOL.ID")
        )

        val entity = log.toEntity(pendingSync = true, nowMillis = 1_700_000_000_000L)
        assertEquals("g7_stu_02_2026-11-29", entity.id)
        assertTrue(entity.pendingSync)

        val restored = entity.toDomain()
        assertEquals("g7_stu_02_2026-11-29", restored.id)
        assertEquals("siti@school.id", restored.studentEmail)
        assertEquals("11:40", restored.worshipDzuhurTime)
        assertTrue(restored.worshipDzuhurOnTime)
        assertEquals("PRESENSI_SEKOLAH", restored.worshipDzuhurSource)
        assertEquals("Matematika", restored.studySubject)
        assertTrue(restored.libraryVisitDone)
        assertEquals("09:40", restored.libraryVisitTimeWib)
        assertEquals("Ibu Pustakawan", restored.libraryVisitRecordedBy)
        assertEquals("Laskar Pelangi", restored.libraryBorrowedBookTitle)
        assertEquals("10:15", restored.libraryBorrowedTimeWib)
        assertEquals(listOf("perpus@school.id"), restored.libraryEmails)
        assertEquals("abc123", restored.communityPhotoBase64)
        assertEquals(7L, restored.completedCount)
        assertFalse(restored.mealLunchDone)
        assertTrue(restored.wakeUpDone && restored.sleepDone)
    }

    @Test
    fun schoolConfigAndProfileEntities_roundTripAccurately() {
        val config = SchoolConfig(
            id = "main",
            schoolName = "SMP Negeri 3 Ponggok",
            latitude = -8.0219,
            longitude = 112.1489,
            radiusMeters = 150,
            geofenceEnabled = true,
            regionName = "Kabupaten Blitar",
            subuhTime = "04:05",
            wakeUpStartTime = "04:15",
            wakeUpEndTime = "05:45",
            wakeUpTimeLocked = false,
            exerciseFreeTime = false,
            exerciseStartTime = "06:00",
            exerciseEndTime = "07:30",
            mealTimeLocked = false,
            studyTimeLocked = true,
            studyStartTime = "18:30",
            studyEndTime = "20:30",
            communityPhotoRequired = false,
            sleepStartTime = "20:30",
            sleepEndTime = "22:30",
            sleepTimeLocked = false,
            attendanceCheckInStartTime = "06:15",
            attendanceCheckInEndTime = "07:10",
            attendanceCheckOutStartTime = "13:45",
            attendanceCheckOutEndTime = "16:15",
            attendanceTimeLocked = true,
            g7NotificationsEnabled = false,
            dzuhurAttendanceEnabled = false,
            healthyMenuSelectionEnabled = false,
            healthyMealMenuOptions = listOf("Nasi + Ikan + Sayur Bayam + Jeruk", "Soto Ayam + Nasi"),
            adminEmails = listOf("admin@school.id"),
            bkEmails = listOf("bk@school.id"),
            waliEmails = listOf("wali7a@school.id")
        )
        val restoredConfig = config.toEntity().toDomain()
        assertEquals("SMP Negeri 3 Ponggok", restoredConfig.schoolName)
        assertEquals(150L, restoredConfig.radiusMeters)
        assertEquals(listOf("bk@school.id"), restoredConfig.bkEmails)
        assertEquals(listOf("wali7a@school.id"), restoredConfig.waliEmails)
        assertEquals("04:15", restoredConfig.wakeUpStartTime)
        assertFalse(restoredConfig.wakeUpTimeLocked)
        assertFalse(restoredConfig.exerciseFreeTime)
        assertEquals("06:00", restoredConfig.exerciseStartTime)
        assertFalse(restoredConfig.mealTimeLocked)
        assertTrue(restoredConfig.studyTimeLocked)
        assertEquals("18:30", restoredConfig.studyStartTime)
        assertFalse(restoredConfig.communityPhotoRequired)
        assertFalse(restoredConfig.sleepTimeLocked)
        assertEquals("06:15", restoredConfig.attendanceCheckInStartTime)
        assertEquals("07:10", restoredConfig.attendanceCheckInEndTime)
        assertEquals("13:45", restoredConfig.attendanceCheckOutStartTime)
        assertEquals("16:15", restoredConfig.attendanceCheckOutEndTime)
        assertTrue(restoredConfig.attendanceTimeLocked)
        assertFalse(restoredConfig.g7NotificationsEnabled)
        assertFalse(restoredConfig.dzuhurAttendanceEnabled)
        assertFalse(restoredConfig.healthyMenuSelectionEnabled)
        assertEquals(listOf("Nasi + Ikan + Sayur Bayam + Jeruk", "Soto Ayam + Nasi"), restoredConfig.healthyMealMenuOptions)

        val profile = UserAccount(
            id = "siswa_1",
            fullName = "Siti Aminah",
            mustChangeCredentials = true,
            email = "SITI@SCHOOL.ID",
            role = "SISWA",
            identityNumber = "0099887766",
            className = "7B",
            religion = "Islam",
            barcodeValue = "0099887766",
            studentCardEnabled = true,
            active = true,
            waliKelasEmail = "WALI7B@SCHOOL.ID"
        )
        val restoredProfile = profile.toProfileEntity().toDomain()
        assertEquals("siswa_1", restoredProfile.id)
        assertTrue(restoredProfile.mustChangeCredentials)
        assertEquals("siti@school.id", restoredProfile.email)
        assertEquals("7B", restoredProfile.className)
        assertEquals("wali7b@school.id", restoredProfile.waliKelasEmail)
        assertEquals("0099887766", restoredProfile.barcodeValue)
        assertTrue(restoredProfile.studentCardEnabled)

        val loginAcc = profile.copy(
            username = " Siti.7B ",
            webPasswordHash = "pbkdf2_sha256\$100000\$abcd\$ef01",
            mustChangeCredentials = false
        )
        val restoredLoginAcc = loginAcc.toLoginAccountEntity().toDomain()
        assertEquals("siti.7b", restoredLoginAcc.username)
        assertEquals("pbkdf2_sha256\$100000\$abcd\$ef01", restoredLoginAcc.webPasswordHash)
        assertFalse(restoredLoginAcc.mustChangeCredentials)
        assertEquals("SISWA", restoredLoginAcc.role)
    }
}

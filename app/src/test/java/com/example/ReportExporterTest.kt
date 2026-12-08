package com.example

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.G7KaihLog
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.util.ReportExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class ReportExporterTest {

    @Test
    fun `attendance excel export builds valid openxml workbook with stats and rows`() {
        val records = listOf(
            AttendanceRecord(
                id = "a1",
                studentName = "Andi & Budi",
                studentNisn = "008123",
                className = "7A",
                dateKey = "2026-11-29",
                monthKey = "2026-11",
                status = AttendanceStatus.HADIR.name,
                checkInTimeWib = "06:45",
                checkOutTimeWib = "14:05",
                faceMatchScore = 0.94,
                distanceMeters = 18.0,
                withinRadius = true,
                recordedByName = "Admin Sekolah",
                notes = "Presensi wajah terverifikasi"
            ),
            AttendanceRecord(
                id = "a2",
                studentName = "Siti Aminah",
                studentNisn = "008124",
                className = "7A",
                dateKey = "2026-11-29",
                monthKey = "2026-11",
                status = AttendanceStatus.IZIN.name,
                checkInTimeWib = "-",
                faceMatchScore = 0.0,
                recordedByName = "Wali Kelas 7A",
                notes = "Izin keluarga"
            )
        )

        val stats = ReportExporter.computeAttendanceStats(records)
        assertEquals(2, stats.total)
        assertEquals(1, stats.hadir)
        assertEquals(1, stats.izin)

        val out = ByteArrayOutputStream()
        ReportExporter.exportAttendanceExcel(
            outputStream = out,
            schoolName = "SMP Negeri 3 Ponggok",
            filterLabel = "November 2026 • Kelas 7A",
            exportedByLabel = "Wali Kelas",
            records = records
        )

        val entries = readZipEntries(out.toByteArray())
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        val sheet = entries["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue(sheet.contains("LAPORAN RIWAYAT KEHADIRAN SISWA"))
        assertTrue(sheet.contains("Jam Datang (WIB)"))
        assertTrue(sheet.contains("Jam Pulang (WIB)"))
        assertTrue(sheet.contains("06:45"))
        assertTrue(sheet.contains("14:05"))
        assertTrue(sheet.contains("Andi &amp; Budi"))
        assertTrue(sheet.contains("94%"))
        assertTrue(sheet.contains("Dalam Radius"))
        assertTrue(sheet.contains("Izin keluarga"))
    }

    @Test
    fun `g7kaih excel export includes 7 habits and missing students table`() {
        val log = G7KaihLog(
            id = "g1",
            studentName = "Rafi Pratama",
            className = "8B",
            religion = "Islam",
            dateKey = "2026-11-29",
            monthKey = "2026-11",
            wakeUpDone = true,
            wakeUpTimeWib = "04:20",
            wakeUpOnTime = true,
            worshipDone = true,
            worshipSubuhTime = "04:25",
            worshipDzuhurTime = "11:40",
            exerciseDone = true,
            exerciseType = "Jogging",
            exerciseTimeWib = "05:45",
            mealBreakfastDone = true,
            mealLunchDone = true,
            mealDinnerDone = false,
            studyDone = true,
            studyTimeWib = "19:15",
            studySubject = "Matematika",
            communityDone = false,
            sleepDone = true,
            sleepTimeWib = "21:10",
            sleepOnTime = true,
            completedCount = 5L
        )
        val missing = listOf(
            UserAccount(
                id = "s2",
                fullName = "Dewi Lestari",
                email = "dewi@gmail.com",
                role = UserRole.SISWA.name,
                identityNumber = "009555",
                className = "8B"
            )
        )

        val out = ByteArrayOutputStream()
        ReportExporter.exportG7KaihExcel(
            outputStream = out,
            schoolName = "SMP Negeri 3 Ponggok",
            filterLabel = "2026-11-29 • Kelas 8B",
            exportedByLabel = "Guru BK",
            logs = listOf(log),
            missingStudents = missing
        )

        val entries = readZipEntries(out.toByteArray())
        val sheet = entries["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue(sheet.contains("LAPORAN MONITORING G7KAIH"))
        assertTrue(sheet.contains("Rafi Pratama"))
        assertTrue(sheet.contains("Subuh 04:25, Dzuhur 11:40"))
        assertTrue(sheet.contains("Pagi, Siang (2/3)"))
        assertTrue(sheet.contains("DAFTAR SISWA BELUM MENGISI G7KAIH"))
        assertTrue(sheet.contains("Dewi Lestari"))
    }

    @Test
    fun `monthly student recap counts hadir izin sakit alpha and includes zero-record roster`() {
        val students = listOf(
            UserAccount(
                id = "s1",
                fullName = "Andi Pratama",
                email = "andi@gmail.com",
                role = UserRole.SISWA.name,
                identityNumber = "008101",
                className = "7A",
                active = true
            ),
            UserAccount(
                id = "s2",
                fullName = "Bunga Citra",
                email = "bunga@gmail.com",
                role = UserRole.SISWA.name,
                identityNumber = "008102",
                className = "7A",
                active = true
            ),
            UserAccount(
                id = "s3",
                fullName = "Candra Wijaya",
                email = "candra@gmail.com",
                role = UserRole.SISWA.name,
                identityNumber = "008103",
                className = "7A",
                active = true
            )
        )
        val records = listOf(
            AttendanceRecord(
                id = "r1",
                studentAccountId = "s1",
                studentName = "Andi Pratama",
                studentNisn = "008101",
                className = "7A",
                dateKey = "2026-11-28",
                monthKey = "2026-11",
                status = AttendanceStatus.HADIR.name,
                checkInTimeWib = "06:40"
            ),
            AttendanceRecord(
                id = "r2",
                studentAccountId = "s1",
                studentName = "Andi Pratama",
                studentNisn = "008101",
                className = "7A",
                dateKey = "2026-11-29",
                monthKey = "2026-11",
                status = AttendanceStatus.SAKIT.name,
                checkInTimeWib = "-"
            ),
            AttendanceRecord(
                id = "r3",
                studentAccountId = "s2",
                studentName = "Bunga Citra",
                studentNisn = "008102",
                className = "7A",
                dateKey = "2026-11-29",
                monthKey = "2026-11",
                status = AttendanceStatus.ALPHA.name,
                checkInTimeWib = "-"
            )
        )

        val recaps = ReportExporter.computeStudentRecaps(records, students)
        assertEquals(3, recaps.size)
        val andi = recaps.first { it.studentName == "Andi Pratama" }
        assertEquals(1, andi.hadir)
        assertEquals(1, andi.sakit)
        assertEquals(2, andi.total)
        assertEquals(50, andi.attendancePercent)

        val candra = recaps.first { it.studentName == "Candra Wijaya" }
        assertEquals(0, candra.total)
        assertEquals(0, candra.attendancePercent)

        val out = ByteArrayOutputStream()
        ReportExporter.exportAttendanceExcel(
            outputStream = out,
            schoolName = "SMP Negeri 3 Ponggok",
            filterLabel = "November 2026 • Kelas 7A",
            exportedByLabel = "Guru BK",
            records = records,
            students = students
        )

        val entries = readZipEntries(out.toByteArray())
        assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))
        val workbook = entries["xl/workbook.xml"].orEmpty()
        assertTrue(workbook.contains("Riwayat Kehadiran"))
        assertTrue(workbook.contains("Rekap Bulanan"))
        val recapSheet = entries["xl/worksheets/sheet2.xml"].orEmpty()
        assertTrue(recapSheet.contains("REKAPITULASI KEHADIRAN BULANAN PER SISWA"))
        assertTrue(recapSheet.contains("Andi Pratama"))
        assertTrue(recapSheet.contains("50%"))
        assertTrue(recapSheet.contains("Candra Wijaya"))
        assertTrue(recapSheet.contains("TOTAL"))
    }

    @Test
    fun `attendance export includes Terlambat and Pulang Cepat remarks and counts`() {
        val cfg = com.example.data.model.SchoolConfig(
            attendanceCheckInStartTime = "06:00",
            attendanceCheckInEndTime = "07:15",
            attendanceCheckOutStartTime = "13:30",
            attendanceCheckOutEndTime = "16:30"
        )
        val records = listOf(
            AttendanceRecord(
                id = "t1",
                studentAccountId = "s1",
                studentName = "Budi Santoso",
                studentNisn = "008201",
                className = "8A",
                dateKey = "2026-11-30",
                monthKey = "2026-11",
                status = AttendanceStatus.HADIR.name,
                checkInTimeWib = "07:45",
                checkOutTimeWib = "12:20"
            ),
            AttendanceRecord(
                id = "t2",
                studentAccountId = "s2",
                studentName = "Citra Kirana",
                studentNisn = "008202",
                className = "8A",
                dateKey = "2026-11-30",
                monthKey = "2026-11",
                status = AttendanceStatus.HADIR.name,
                checkInTimeWib = "06:50",
                checkOutTimeWib = "14:10"
            )
        )

        val stats = ReportExporter.computeAttendanceStats(records, cfg)
        assertEquals(1, stats.lateCount)
        assertEquals(1, stats.earlyOutCount)

        val out = ByteArrayOutputStream()
        ReportExporter.exportAttendanceExcel(
            outputStream = out,
            schoolName = "SMP Negeri 3 Ponggok",
            filterLabel = "30 Nov 2026 • Kelas 8A",
            exportedByLabel = "Wali Kelas",
            records = records,
            schoolConfig = cfg
        )
        val entries = readZipEntries(out.toByteArray())
        val sheet = entries["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue(sheet.contains("Keterangan Waktu"))
        assertTrue(sheet.contains("Terlambat: 1"))
        assertTrue(sheet.contains("Pulang Cepat: 1"))
        assertTrue(sheet.contains("Terlambat • Pulang Cepat"))
        assertTrue(sheet.contains("Datang Tepat Waktu • Pulang Tepat Waktu"))
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, String> {
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return entries
    }

    @Test
    fun `g7 meal export summary includes selected or custom healthy menu note`() {
        val logWithMenu = G7KaihLog(
            mealBreakfastDone = true,
            mealLunchDone = true,
            mealDinnerDone = false,
            mealMenuNote = "Nasi + Ikan + Sayur Sop + Buah"
        )
        assertEquals("Pagi, Siang (2/3) • Nasi + Ikan + Sayur Sop + Buah", ReportExporter.formatG7Meals(logWithMenu))

        val logNoMenu = G7KaihLog(mealBreakfastDone = true)
        assertEquals("Pagi (1/3)", ReportExporter.formatG7Meals(logNoMenu))
    }
}

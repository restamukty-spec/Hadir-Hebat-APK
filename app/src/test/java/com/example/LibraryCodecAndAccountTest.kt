package com.example

import com.example.data.model.BookLoan
import com.example.data.model.BookLoanStatus
import com.example.data.model.G7KaihLog
import com.example.data.model.UserRole
import com.example.util.ExcelAccountCodec
import com.example.util.ExcelLibraryBookCodec
import com.example.util.ReportExporter
import com.example.util.TimeAndPrayerUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class LibraryCodecAndAccountTest {

    @Test
    fun `perpustakaan role account excel template and csv parse properly`() {
        val out = ByteArrayOutputStream()
        ExcelAccountCodec.writeTemplateXlsx(out, UserRole.PERPUSTAKAAN)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        val sheet = entries["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue(sheet.contains("PERPUSTAKAAN"))
        assertTrue(sheet.contains("Username"))
        assertTrue(sheet.contains("Kata Sandi"))

        val csv = """
            Peran,Nama Lengkap,Email Google,NIP / NISN,Kelas,Agama,Jenis Kelamin,Username Web,Sandi Web
            PERPUSTAKAAN,Ibu Pustakawan,perpus@gmail.com,19850101,,,,perpus1,SandiAman123
            PUSTAKAWAN,Pak Perpus,perpus2@gmail.com,,,,,perpus2,SandiAman456
        """.trimIndent()
        val parsedCsv = ExcelAccountCodec.parseAccountsFile(
            ByteArrayInputStream(csv.toByteArray()),
            UserRole.PERPUSTAKAAN
        )
        assertEquals(0, parsedCsv.rowErrors.size)
        assertEquals(2, parsedCsv.validRows.size)
        assertEquals(UserRole.PERPUSTAKAAN, parsedCsv.validRows[0].role)
        assertEquals(UserRole.PERPUSTAKAAN, parsedCsv.validRows[1].role)
        assertEquals("perpus1", parsedCsv.validRows[0].username)
    }

    @Test
    fun `library book xlsx template generates valid openxml package with nama buku penerbit kode buku`() {
        val out = ByteArrayOutputStream()
        ExcelLibraryBookCodec.writeTemplateXlsx(out)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/styles.xml"))
        val sheet = entries["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue(sheet.contains("Nama Buku"))
        assertTrue(sheet.contains("Penerbit"))
        assertTrue(sheet.contains("Kode Buku"))
        assertTrue(sheet.contains("Laskar Pelangi"))
        assertTrue(sheet.contains("Bentang Pustaka"))
        assertTrue(sheet.contains("LP-001"))
    }

    @Test
    fun `library book csv import validates required columns and optional stock`() {
        val csv = """
            Nama Buku,Penerbit,Kode Buku,Stok
            IPA Terpadu VII,Erlangga,ipa-701,5
            IPS Terpadu VIII,Kemdikbud,ips-802,
            A,Erlangga,ERR-1,1
            Matematika IX,,MTK-901,2
            Fisika Dasar,Yudhistira,,2
            Kimia Dasar,Grafindo,KIM-01,0
        """.trimIndent()

        val result = ExcelLibraryBookCodec.parseBooksFile(ByteArrayInputStream(csv.toByteArray()))
        assertEquals(2, result.validRows.size)
        assertEquals(4, result.rowErrors.size)

        assertEquals("IPA Terpadu VII", result.validRows[0].title)
        assertEquals("IPA-701", result.validRows[0].bookCode)
        assertEquals(5L, result.validRows[0].stock)

        assertEquals("IPS Terpadu VIII", result.validRows[1].title)
        assertEquals("IPS-802", result.validRows[1].bookCode)
        assertEquals(1L, result.validRows[1].stock)
    }

    @Test
    fun `library book import rejects missing required headers`() {
        val csv = """
            Nama Buku,Kategori,Stok
            Laskar Pelangi,Novel,2
        """.trimIndent()

        val result = ExcelLibraryBookCodec.parseBooksFile(ByteArrayInputStream(csv.toByteArray()))
        assertTrue(result.validRows.isEmpty())
        assertEquals(1, result.rowErrors.size)
        assertTrue(result.rowErrors.first().contains("Format kolom tidak sesuai"))
    }

    @Test
    fun `book loan model tracks taken and returned status accurately`() {
        val loan = BookLoan(
            id = "loan1",
            bookId = "book1",
            bookCode = "LP-001",
            bookTitle = "Laskar Pelangi",
            bookPublisher = "Bentang Pustaka",
            status = BookLoanStatus.MENUNGGU.name,
            bookTaken = false,
            bookReturned = false
        )
        assertEquals(BookLoanStatus.MENUNGGU, loan.statusEnum())
        assertFalse(loan.bookTaken)
        assertFalse(loan.bookReturned)
    }

    @Test
    fun `library visit and book borrow feed gemar belajar summary and completed count`() {
        val log = G7KaihLog(
            studentAccountId = "stu_1",
            studentName = "Andi Pratama",
            className = "7A",
            dateKey = "2026-12-08",
            monthKey = "2026-12",
            studyDone = true,
            studyTimeWib = "09:15",
            studySubject = "Pinjam Buku: Laskar Pelangi",
            libraryVisitDone = true,
            libraryVisitTimeWib = "09:10",
            libraryVisitRecordedBy = "Ibu Pustakawan",
            libraryBorrowedBookTitle = "Laskar Pelangi",
            libraryBorrowedTimeWib = "09:15"
        )
        val completed = TimeAndPrayerUtils.computeG7CompletedCount(
            wakeUpDone = log.wakeUpDone,
            worshipDone = log.worshipDone,
            exerciseDone = log.exerciseDone,
            mealBreakfastDone = log.mealBreakfastDone,
            mealLunchDone = log.mealLunchDone,
            mealDinnerDone = log.mealDinnerDone,
            studyDone = log.studyDone,
            communityDone = log.communityDone,
            sleepDone = log.sleepDone
        )
        assertEquals(1L, completed)

        val formatted = ReportExporter.formatG7Study(log)
        assertTrue(formatted.contains("09:15 WIB"))
        assertTrue(formatted.contains("Pinjam: Laskar Pelangi (09:15)"))
        assertTrue(formatted.contains("Kunjungan Perpus (09:10)"))
    }
}

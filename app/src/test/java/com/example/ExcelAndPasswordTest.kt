package com.example

import com.example.data.model.UserRole
import com.example.util.ExcelAccountCodec
import com.example.util.PasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class ExcelAndPasswordTest {

    @Test
    fun `password hasher produces unique salted pbkdf2 hashes and verifies correctly`() {
        val hash1 = PasswordHasher.hashWebPassword("SandiAman123")
        val hash2 = PasswordHasher.hashWebPassword("SandiAman123")

        assertTrue(hash1.startsWith("pbkdf2_sha256$100000$"))
        assertNotEquals(hash1, hash2)
        assertTrue(PasswordHasher.verifyWebPassword("SandiAman123", hash1))
        assertTrue(PasswordHasher.verifyWebPassword("SandiAman123", hash2))
        assertFalse(PasswordHasher.verifyWebPassword("SandiSalah", hash1))
    }

    @Test
    fun `excel siswa template generates valid openxml package with username and password columns`() {
        val out = ByteArrayOutputStream()
        ExcelAccountCodec.writeTemplateXlsx(out, UserRole.SISWA)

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
        assertTrue(sheet.contains("Email Google"))
        assertTrue(sheet.contains("andi.siswa7a@gmail.com"))
        assertTrue(sheet.contains("Username"))
        assertTrue(sheet.contains("Kata Sandi"))
        assertTrue(sheet.contains("andi.siswa7a"))
    }

    @Test
    fun `excel wali kelas template generates openxml package with username and password columns`() {
        val out = ByteArrayOutputStream()
        ExcelAccountCodec.writeTemplateXlsx(out, UserRole.WALI_KELAS)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sheet = entries["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue(sheet.contains("Username"))
        assertTrue(sheet.contains("Kata Sandi"))
        assertTrue(sheet.contains("walikelas7a"))
    }

    @Test
    fun `csv import validates roles and preserves username and password for all roles including siswa`() {
        val csv = """
            Peran,Nama Lengkap,Email Google,NIP / NISN,Kelas,Agama,Jenis Kelamin,Username,Kata Sandi
            WALI_KELAS,Guru A,bukan-email,1980,7A,Islam,Laki-laki,gurua,SandiAman123
            GURU_BK,Guru B,gurub@gmail.com,1981,,Islam,Perempuan,gurub,123
            WALI_KELAS,Pak Budi,pakbudi@gmail.com,1982,7A,Islam,Laki-laki,walikelas7a,SandiAman123
            SISWA,Murid C,muridc@gmail.com,0091,8B,Kristen,P,muridc,Rahasia123
            PERPUSTAKAAN,Bu Sari,sari@gmail.com,1989,,Islam,P,perpus01,PerpusAman1
        """.trimIndent()

        val result = ExcelAccountCodec.parseAccountsFile(
            ByteArrayInputStream(csv.toByteArray()),
            UserRole.SISWA
        )

        assertEquals(2, result.rowErrors.size)
        assertEquals(3, result.validRows.size)

        val wali = result.validRows[0]
        assertEquals(UserRole.WALI_KELAS, wali.role)
        assertEquals("walikelas7a", wali.username)
        assertEquals("SandiAman123", wali.webPassword)

        val student = result.validRows[1]
        assertEquals(UserRole.SISWA, student.role)
        assertEquals("Perempuan", student.gender)
        assertEquals("muridc", student.username)
        assertEquals("Rahasia123", student.webPassword)

        val lib = result.validRows[2]
        assertEquals(UserRole.PERPUSTAKAAN, lib.role)
        assertEquals("perpus01", lib.username)
        assertEquals("PerpusAman1", lib.webPassword)
    }
}

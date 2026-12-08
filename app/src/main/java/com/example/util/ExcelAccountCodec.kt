package com.example.util

import com.example.data.model.AppConstants
import com.example.data.model.UserRole
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.StringReader
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ParsedAccountRow(
    val rowNumber: Int,
    val role: UserRole,
    val fullName: String,
    val email: String,
    val identityNumber: String,
    val className: String,
    val religion: String,
    val gender: String,
    val username: String,
    val webPassword: String
)

data class ExcelImportResult(
    val validRows: List<ParsedAccountRow>,
    val rowErrors: List<String>
)

/**
 * Pure-Kotlin Office Open XML (.xlsx) template writer & reader (+ CSV fallback)
 * without heavy Apache POI / java.awt dependencies.
 */
object ExcelAccountCodec {
    private const val MAX_IMPORT_BYTES = 5 * 1024 * 1024 // 5 MB limit

    fun writeTemplateXlsx(outputStream: OutputStream, defaultRole: UserRole) {
        val rows: List<List<String>> = if (defaultRole == UserRole.SISWA) {
            listOf(
                listOf("Peran", "Nama Lengkap", "Email Google", "NISN", "Kelas", "Agama", "Jenis Kelamin", "Username", "Kata Sandi"),
                listOf("SISWA", "Andi Pratama", "andi.siswa7a@gmail.com", "0081234567", "7A", "Islam", "Laki-laki", "andi.siswa7a", "SandiAman123"),
                listOf("SISWA", "Siti Nurhaliza", "siti.siswa7a@gmail.com", "0081234568", "7A", "Islam", "Perempuan", "siti.siswa7a", "SandiAman123")
            )
        } else {
            val sampleRole = defaultRole.name
            val sampleClass = if (defaultRole == UserRole.WALI_KELAS) "7A" else ""
            val sampleUsername = when (defaultRole) {
                UserRole.WALI_KELAS -> "walikelas7a"
                UserRole.GURU_BK -> "gurubk01"
                UserRole.PERPUSTAKAAN -> "perpus01"
                else -> "adminsekolah2"
            }
            val sampleName = when (defaultRole) {
                UserRole.WALI_KELAS -> "Budi Santoso, S.Pd"
                UserRole.GURU_BK -> "Rina Marlina, S.Pd"
                UserRole.PERPUSTAKAAN -> "Sari Puspa, S.IP"
                else -> "Wakil Admin Sekolah"
            }
            val sampleEmail = when (defaultRole) {
                UserRole.WALI_KELAS -> "wali7a.contoh@gmail.com"
                UserRole.GURU_BK -> "gurubk.contoh@gmail.com"
                UserRole.PERPUSTAKAAN -> "perpus.contoh@gmail.com"
                else -> "admin2.contoh@gmail.com"
            }
            listOf(
                listOf("Peran", "Nama Lengkap", "Email Google", "NIP / NISN", "Kelas", "Agama", "Jenis Kelamin", "Username", "Kata Sandi"),
                listOf(sampleRole, sampleName, sampleEmail, "198501012010011001", sampleClass, "Islam", "Laki-laki", sampleUsername, "SandiAman123"),
                listOf("GURU_BK", "Dewi Kartika, S.Psi", "bk.contoh@gmail.com", "198904122014022002", "", "Islam", "Perempuan", "gurubk02", "SandiAman123")
            )
        }

        val sheetName = if (defaultRole == UserRole.SISWA) "Format Akun Siswa" else "Format Akun Staf"
        val sheetXml = buildSheetXml(rows)

        ZipOutputStream(outputStream).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
            writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zip, "xl/workbook.xml", buildWorkbookXml(sheetName))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            writeZipEntry(zip, "xl/styles.xml", STYLES_XML)
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", sheetXml)
        }
    }

    fun parseAccountsFile(inputStream: InputStream, defaultRole: UserRole): ExcelImportResult {
        val bytes = readBoundedBytes(inputStream)
        if (bytes.isEmpty()) {
            return ExcelImportResult(emptyList(), listOf("File kosong atau tidak dapat dibaca."))
        }

        val rawRows: List<List<String>> = if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            parseXlsxRows(bytes)
        } else {
            parseCsvRows(bytes.toString(Charsets.UTF_8))
        }

        if (rawRows.isEmpty()) {
            return ExcelImportResult(emptyList(), listOf("Tidak ditemukan baris data di dalam file."))
        }

        // Locate header row (first non-empty row)
        val headerIdx = rawRows.indexOfFirst { row -> row.any { it.isNotBlank() } }
        if (headerIdx == -1) {
            return ExcelImportResult(emptyList(), listOf("Lembar kerja Excel kosong."))
        }

        val headers = rawRows[headerIdx].map { normalizeHeader(it) }
        val colRole = findColumn(headers, "peran", "role", "jabatan", "status akun")
        val colName = findColumn(headers, "nama lengkap", "nama", "full name", "fullname", "nama siswa", "nama guru")
        val colEmail = findColumn(headers, "email google", "email", "alamat email", "gmail")
        val colIdentity = findColumn(headers, "nisn", "nip", "nip / nisn", "nisn / nip", "no induk", "identity", "identitynumber")
        val colClass = findColumn(headers, "kelas", "class", "rombel", "kelas yang diampu")
        val colReligion = findColumn(headers, "agama", "religion")
        val colGender = findColumn(headers, "jenis kelamin", "kelamin", "gender", "jk")
        val colUsername = findColumn(headers, "username web", "username", "user web", "user", "nama pengguna")
        val colPassword = findColumn(headers, "sandi web", "kata sandi", "sandi", "password", "password web", "pass")

        if (colName == -1 || colEmail == -1) {
            return ExcelImportResult(
                emptyList(),
                listOf("Format kolom tidak sesuai. Pastikan ada kolom 'Nama Lengkap' dan 'Email Google'. Unduh format resmi dari aplikasi.")
            )
        }

        val validRows = mutableListOf<ParsedAccountRow>()
        val rowErrors = mutableListOf<String>()

        for (i in (headerIdx + 1) until rawRows.size) {
            val row = rawRows[i]
            if (row.all { it.isBlank() }) continue
            val rowNum = i + 1

            fun cell(idx: Int): String = if (idx in row.indices) row[idx].trim() else ""

            val rawRole = cell(colRole)
            val parsedRole = if (rawRole.isBlank()) defaultRole else parseRoleOrNull(rawRole)
            if (parsedRole == null) {
                rowErrors += "Baris $rowNum: Peran '$rawRole' tidak dikenali (gunakan SISWA, WALI_KELAS, GURU_BK, PERPUSTAKAAN, atau ADMIN)."
                continue
            }

            val fullName = cell(colName)
            if (fullName.length < 2) {
                rowErrors += "Baris $rowNum: Nama lengkap wajib minimal 2 karakter."
                continue
            }

            val email = cell(colEmail).lowercase()
            if (!email.contains("@") || !email.contains(".") || email.length < 5) {
                rowErrors += "Baris $rowNum ($fullName): Email Google '$email' tidak valid."
                continue
            }

            val identityNumber = cell(colIdentity)
            val className = cell(colClass).uppercase()
            if ((parsedRole == UserRole.SISWA || parsedRole == UserRole.WALI_KELAS) && className.isBlank()) {
                rowErrors += "Baris $rowNum ($fullName): Kolom Kelas wajib diisi untuk ${parsedRole.label}."
                continue
            }

            val rawReligion = cell(colReligion)
            val religion = AppConstants.RELIGIONS.firstOrNull { it.equals(rawReligion, ignoreCase = true) }
                ?: if (rawReligion.isBlank()) "Islam" else rawReligion.take(30)

            val rawGender = cell(colGender)
            val gender = when {
                rawGender.equals("P", ignoreCase = true) || rawGender.contains("perempuan", ignoreCase = true) || rawGender.contains("wanita", ignoreCase = true) -> "Perempuan"
                rawGender.equals("L", ignoreCase = true) || rawGender.contains("laki", ignoreCase = true) || rawGender.contains("pria", ignoreCase = true) -> "Laki-laki"
                else -> "Laki-laki"
            }

            val username = cell(colUsername).lowercase().replace("\\s+".toRegex(), "").take(50)
            val webPassword = cell(colPassword)

            if (username.isNotBlank() && (username.length < 3 || !username.matches(Regex("^[a-z0-9._-]+$")))) {
                rowErrors += "Baris $rowNum ($fullName): Username '$username' minimal 3 karakter dan hanya huruf kecil, angka, titik, _, atau -."
                continue
            }
            if (webPassword.isNotBlank() && webPassword.length < 6) {
                rowErrors += "Baris $rowNum ($fullName): Kata sandi minimal 6 karakter."
                continue
            }

            validRows += ParsedAccountRow(
                rowNumber = rowNum,
                role = parsedRole,
                fullName = fullName.take(100),
                email = email.take(150),
                identityNumber = identityNumber.take(40),
                className = className.take(30),
                religion = religion,
                gender = gender,
                username = username,
                webPassword = webPassword
            )
        }

        return ExcelImportResult(validRows, rowErrors)
    }

    private fun parseRoleOrNull(raw: String): UserRole? {
        val norm = raw.trim().uppercase().replace("-", "_").replace("\\s+".toRegex(), "_")
        return when {
            norm == "SISWA" || norm == "MURID" || norm == "STUDENT" -> UserRole.SISWA
            norm == "WALI_KELAS" || norm == "WALIKELAS" || norm == "WALI" || norm == "GURU_WALI" -> UserRole.WALI_KELAS
            norm == "GURU_BK" || norm == "GURUBK" || norm == "BK" -> UserRole.GURU_BK
            norm == "PERPUSTAKAAN" || norm == "PERPUS" || norm == "PUSTAKAWAN" || norm == "LIBRARY" -> UserRole.PERPUSTAKAAN
            norm == "ADMIN" || norm == "ADMIN_SEKOLAH" || norm == "ADMINISTRATOR" -> UserRole.ADMIN
            else -> null
        }
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase().replace("_", " ").replace("\\s+".toRegex(), " ")

    private fun findColumn(headers: List<String>, vararg aliases: String): Int {
        for (alias in aliases) {
            val exact = headers.indexOfFirst { it == alias }
            if (exact != -1) return exact
        }
        for (alias in aliases) {
            val partial = headers.indexOfFirst { it.contains(alias) }
            if (partial != -1) return partial
        }
        return -1
    }

    private fun readBoundedBytes(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > MAX_IMPORT_BYTES) {
                throw IllegalArgumentException("Ukuran file melebihi batas 5 MB.")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun parseXlsxRows(zipBytes: ByteArray): List<List<String>> {
        var sharedStringsXml: String? = null
        var firstSheetXml: String? = null
        var firstSheetName: String? = null

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val name = entry.name.lowercase()
                if (!entry.isDirectory) {
                    if (name == "xl/sharedstrings.xml") {
                        sharedStringsXml = zis.readBytes().toString(Charsets.UTF_8)
                    } else if (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
                        if (firstSheetName == null || name < firstSheetName!!) {
                            firstSheetName = name
                            firstSheetXml = zis.readBytes().toString(Charsets.UTF_8)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sheetXml = firstSheetXml ?: return emptyList()
        val sharedStrings = sharedStringsXml?.let { parseSharedStrings(it) } ?: emptyList()
        return parseWorksheetXml(sheetXml, sharedStrings)
    }

    private fun parseSharedStrings(xml: String): List<String> {
        val result = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var inSi = false
        var inT = false
        val currentSi = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            inSi = true
                            currentSi.clear()
                        }
                        "t" -> if (inSi) inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inT) currentSi.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "t" -> inT = false
                        "si" -> {
                            result += currentSi.toString()
                            inSi = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorksheetXml(xml: String, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var currentRow = mutableListOf<String>()
        var currentColIdx = 0
        var inRow = false
        var inCell = false
        var cellType = ""
        var inV = false
        var inIs = false
        var inT = false
        val cellText = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            inRow = true
                            currentRow = mutableListOf()
                            currentColIdx = 0
                        }
                        "c" -> if (inRow) {
                            inCell = true
                            cellType = parser.getAttributeValue(null, "t") ?: ""
                            val ref = parser.getAttributeValue(null, "r")
                            currentColIdx = if (!ref.isNullOrBlank()) colRefToIndex(ref) else currentRow.size
                            cellText.clear()
                        }
                        "v" -> if (inCell) inV = true
                        "is" -> if (inCell) inIs = true
                        "t" -> if (inCell && inIs) inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inCell && (inV || (inIs && inT))) {
                        cellText.append(parser.text)
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v" -> inV = false
                        "t" -> inT = false
                        "is" -> inIs = false
                        "c" -> if (inCell) {
                            val raw = cellText.toString()
                            val resolved = when (cellType) {
                                "s" -> raw.trim().toIntOrNull()?.let { idx ->
                                    if (idx in sharedStrings.indices) sharedStrings[idx] else ""
                                } ?: ""
                                else -> raw
                            }
                            while (currentRow.size < currentColIdx) {
                                currentRow.add("")
                            }
                            if (currentColIdx < currentRow.size) {
                                currentRow[currentColIdx] = resolved
                            } else {
                                currentRow.add(resolved)
                            }
                            inCell = false
                        }
                        "row" -> if (inRow) {
                            rows.add(currentRow)
                            inRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun colRefToIndex(ref: String): Int {
        var idx = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                idx = idx * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                idx = idx * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun parseCsvRows(text: String): List<List<String>> {
        val cleanText = text.removePrefix("\uFEFF")
        val lines = cleanText.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val first = lines.first()
        val delimiter = if (first.count { it == ';' } > first.count { it == ',' }) ';' else ','
        return lines.map { line -> splitCsvLine(line, delimiter) }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val cells = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    cur.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (ch == delimiter && !inQuotes) {
                cells.add(cur.toString())
                cur.clear()
            } else {
                cur.append(ch)
            }
            i++
        }
        cells.add(cur.toString())
        return cells
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildSheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<cols>""")
        val maxCols = rows.maxOfOrNull { it.size } ?: 7
        for (c in 1..maxCols) {
            val width = when (c) {
                1 -> 15
                2 -> 26
                3 -> 30
                else -> 20
            }
            sb.append("""<col min="$c" max="$c" width="$width" customWidth="1"/>""")
        }
        sb.append("""</cols>""")
        sb.append("""<sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            sb.append("""<row r="$rowNum">""")
            row.forEachIndexed { cIdx, value ->
                val ref = "${indexToColRef(cIdx)}$rowNum"
                val styleAttr = if (rIdx == 0) """ s="1"""" else ""
                sb.append("""<c r="$ref" t="inlineStr"$styleAttr><is><t xml:space="preserve">${escapeXml(value)}</t></is></c>""")
            }
            sb.append("""</row>""")
        }
        sb.append("""</sheetData></worksheet>""")
        return sb.toString()
    }

    private fun indexToColRef(colIndex: Int): String {
        var n = colIndex + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun buildWorkbookXml(sheetName: String): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="${escapeXml(sheetName)}" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF0F4C43"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD9F0EC"/></patternFill></fill>
  </fills>
  <borders count="1"><border/></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""
}

package com.example.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.util.Base64
import com.example.data.model.UserAccount
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import java.io.OutputStream

object BarcodeAndCardGenerator {

    fun resolveBarcodeContent(student: UserAccount): String {
        return student.barcodeValue.trim().ifBlank { student.identityNumber.trim() }
    }

    fun generateCode128Bitmap(
        content: String,
        width: Int = 760,
        height: Int = 140
    ): Bitmap? {
        val trimmed = content.trim()
        if (trimmed.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 2
            )
            val matrix = MultiFormatWriter().encode(
                trimmed,
                BarcodeFormat.CODE_128,
                width.coerceAtLeast(160),
                height.coerceAtLeast(48),
                hints
            )
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, w, 0, 0, w, h)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun renderStudentCardBitmap(
        student: UserAccount,
        schoolName: String
    ): Bitmap {
        val cardW = 1050
        val cardH = 660
        val bitmap = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Card background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        canvas.drawRoundRect(RectF(0f, 0f, cardW.toFloat(), cardH.toFloat()), 32f, 32f, bgPaint)

        // Subtle card outer border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(2f, 2f, cardW - 2f, cardH - 2f), 32f, 32f, borderPaint)

        // Top header gradient band
        val headerH = 142f
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, cardW.toFloat(), headerH,
                Color.parseColor("#0F766E"),
                Color.parseColor("#065F46"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.save()
        val clipPath = android.graphics.Path().apply {
            addRoundRect(RectF(0f, 0f, cardW.toFloat(), cardH.toFloat()), 32f, 32f, android.graphics.Path.Direction.CW)
        }
        canvas.clipPath(clipPath)
        canvas.drawRect(0f, 0f, cardW.toFloat(), headerH, headerPaint)

        // Amber accent bar under header
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B") }
        canvas.drawRect(0f, headerH - 8f, cardW.toFloat(), headerH, accentPaint)

        // Header text
        val resolvedSchool = schoolName.trim().ifBlank { "SMP Negeri 3 Ponggok" }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CCFBF1")
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#115E59")
        }
        canvas.drawText(ellipsizeText(resolvedSchool.uppercase(), titlePaint, cardW - 96f), 44f, 64f, titlePaint)
        canvas.drawText("KARTU IDENTITAS & PRESENSI SISWA • HADIR HEBAT", 44f, 106f, subtitlePaint)

        // Photo frame (left column)
        val photoLeft = 44f
        val photoTop = 174f
        val photoW = 216f
        val photoH = 264f
        val photoRect = RectF(photoLeft, photoTop, photoLeft + photoW, photoTop + photoH)

        val photoFrameBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") }
        canvas.drawRoundRect(photoRect, 22f, 22f, photoFrameBg)

        val faceBmp = decodeBase64Bitmap(student.facePhotoBase64)
        if (faceBmp != null) {
            canvas.save()
            val photoPath = android.graphics.Path().apply {
                addRoundRect(photoRect, 22f, 22f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(photoPath)
            val srcRect = centerCropRect(faceBmp.width, faceBmp.height, photoW / photoH)
            canvas.drawBitmap(faceBmp, srcRect, photoRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
            faceBmp.recycle()
        } else {
            val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F766E") }
            val cx = photoRect.centerX()
            val cy = photoRect.centerY() - 12f
            canvas.drawCircle(cx, cy, 56f, circlePaint)
            val initials = student.fullName.trim().split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
                .ifBlank { "S" }
            val initPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 40f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(initials, cx, cy + 14f, initPaint)

            val noPhotoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 18f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Foto Siswa", cx, photoRect.bottom - 24f, noPhotoPaint)
        }

        val photoBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawRoundRect(photoRect, 22f, 22f, photoBorder)

        // Student metadata (right column)
        val infoLeft = 294f
        val infoMaxW = cardW - infoLeft - 44f
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawText("NAMA LENGKAP SISWA", infoLeft, 206f, labelPaint)
        val nameLines = wrapText(student.fullName.trim().ifBlank { "-" }, valuePaint, infoMaxW, maxLines = 2)
        var cursorY = 248f
        nameLines.forEach { line ->
            canvas.drawText(line, infoLeft, cursorY, valuePaint)
            cursorY += 42f
        }

        val nisn = resolveBarcodeContent(student).ifBlank { "-" }
        val nisnY = maxOf(cursorY + 22f, 326f)
        canvas.drawText("NISN", infoLeft, nisnY, labelPaint)
        canvas.drawText(nisn, infoLeft, nisnY + 38f, subValuePaint)

        val clsText = student.className.trim().ifBlank { "-" }
        val classColLeft = infoLeft + 360f
        canvas.drawText("KELAS", classColLeft, nisnY, labelPaint)
        canvas.drawText(clsText, classColLeft, nisnY + 38f, subValuePaint)

        // Class pill top-right in body
        val pillRect = RectF(infoLeft, 404f, infoLeft + 260f, 444f)
        canvas.drawRoundRect(pillRect, 20f, 20f, badgeBgPaint)
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("STATUS: SISWA AKTIF", pillRect.centerX(), pillRect.centerY() + 7f, pillTextPaint)

        // Barcode container at bottom
        val barcodeBox = RectF(44f, 468f, cardW - 44f, 628f)
        val whiteBox = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val boxBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(barcodeBox, 18f, 18f, whiteBox)
        canvas.drawRoundRect(barcodeBox, 18f, 18f, boxBorder)

        val barcodeContent = resolveBarcodeContent(student)
        val barcodeBmp = generateCode128Bitmap(barcodeContent, width = 820, height = 104)
        if (barcodeBmp != null) {
            val dest = RectF(
                barcodeBox.left + 72f,
                barcodeBox.top + 14f,
                barcodeBox.right - 72f,
                barcodeBox.bottom - 40f
            )
            canvas.drawBitmap(barcodeBmp, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
            barcodeBmp.recycle()

            val codeLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 24f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.MONOSPACE
                letterSpacing = 0.2f
            }
            canvas.drawText(barcodeContent, barcodeBox.centerX(), barcodeBox.bottom - 12f, codeLabelPaint)
        } else {
            val missingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#B45309")
                textSize = 24f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("NISN belum diisi — Kode Balok belum tersedia", barcodeBox.centerX(), barcodeBox.centerY() + 8f, missingPaint)
        }

        canvas.restore()
        return bitmap
    }

    fun exportStudentCardPng(
        outputStream: OutputStream,
        student: UserAccount,
        schoolName: String
    ) {
        val bmp = renderStudentCardBitmap(student, schoolName)
        try {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
        } finally {
            bmp.recycle()
        }
    }

    fun exportStudentCardJpeg(
        outputStream: OutputStream,
        student: UserAccount,
        schoolName: String
    ) {
        val bmp = renderStudentCardBitmap(student, schoolName)
        try {
            bmp.compress(Bitmap.CompressFormat.JPEG, 95, outputStream)
        } finally {
            bmp.recycle()
        }
    }

    fun exportBarcodePng(
        outputStream: OutputStream,
        nisn: String,
        studentName: String,
        schoolName: String
    ) {
        val width = 900
        val height = 340
        val outBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        canvas.drawColor(Color.WHITE)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 28f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(studentName.ifBlank { "Siswa" }, width / 2f, 44f, headerPaint)
        canvas.drawText(schoolName.ifBlank { "Hadir Hebat" }, width / 2f, 76f, subPaint)

        val codeBmp = generateCode128Bitmap(nisn, width = 760, height = 170)
        if (codeBmp != null) {
            canvas.drawBitmap(codeBmp, null, RectF(70f, 96f, width - 70f, 266f), null)
            codeBmp.recycle()
        }
        val digitsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 28f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.22f
        }
        canvas.drawText(nisn.trim(), width / 2f, 308f, digitsPaint)

        try {
            outBmp.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
        } finally {
            outBmp.recycle()
        }
    }

    fun exportStudentCardsPdf(
        outputStream: OutputStream,
        students: List<UserAccount>,
        schoolName: String
    ) {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val cardsPerPage = 3
        val cardDrawW = 460f
        val cardDrawH = cardDrawW * (660f / 1050f) // ~289f -> Wait: 3 cards fit cleanly at ~415x260
        val finalW = 415f
        val finalH = finalW * (660f / 1050f) // ~260.8f; 3 * 260.8 = 782 -> fits comfortably inside 842!
        val leftX = (pageWidth - finalW) / 2f
        val topMargin = 22f
        val gap = 14f

        val guidePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
        }

        val listToPrint = if (students.isEmpty()) emptyList() else students
        val totalPages = if (listToPrint.isEmpty()) 1 else (listToPrint.size + cardsPerPage - 1) / cardsPerPage

        for (pageIndex in 0 until totalPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            val chunk = listToPrint.drop(pageIndex * cardsPerPage).take(cardsPerPage)

            chunk.forEachIndexed { idx, student ->
                val y = topMargin + idx * (finalH + gap)
                val bmp = renderStudentCardBitmap(student, schoolName)
                val dest = RectF(leftX, y, leftX + finalW, y + finalH)
                canvas.drawBitmap(bmp, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.drawRect(dest, guidePaint)
                bmp.recycle()
            }
            pdf.finishPage(page)
        }

        pdf.writeTo(outputStream)
        pdf.close()
    }

    private fun decodeBase64Bitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun centerCropRect(srcW: Int, srcH: Int, targetAspect: Float): Rect {
        val srcAspect = srcW.toFloat() / srcH.toFloat().coerceAtLeast(1f)
        return if (srcAspect > targetAspect) {
            val cropW = (srcH * targetAspect).toInt().coerceIn(1, srcW)
            val x = ((srcW - cropW) / 2).coerceAtLeast(0)
            Rect(x, 0, x + cropW, srcH)
        } else {
            val cropH = (srcW / targetAspect).toInt().coerceIn(1, srcH)
            val y = ((srcH - cropH) / 2).coerceAtLeast(0)
            Rect(0, y, srcW, y + cropH)
        }
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 3 && paint.measureText(text.substring(0, end) + "...") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "..."
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        val words = text.split(" ").filter { it.isNotBlank() }
        if (words.isEmpty()) return listOf("-")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current)
                    if (lines.size == maxLines - 1) {
                        val remaining = words.drop(words.indexOf(word)).joinToString(" ")
                        lines.add(ellipsizeText(remaining, paint, maxWidth))
                        return lines
                    }
                    current = word
                } else {
                    lines.add(ellipsizeText(word, paint, maxWidth))
                    if (lines.size == maxLines) return lines
                    current = ""
                }
            }
        }
        if (current.isNotEmpty() && lines.size < maxLines) {
            lines.add(current)
        }
        return lines
    }
}

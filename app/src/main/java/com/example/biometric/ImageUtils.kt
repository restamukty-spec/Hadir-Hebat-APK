package com.example.biometric

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.net.Uri
import android.util.Base64
import androidx.camera.core.ImageProxy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import kotlin.math.max

object ImageUtils {

    fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        return try {
            val bitmap = try {
                imageProxy.toBitmap()
            } catch (_: Throwable) {
                if (imageProxy.format == ImageFormat.JPEG) {
                    val buffer = imageProxy.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } else {
                    yuv420ToBitmap(imageProxy)
                }
            } ?: return null

            val rotation = imageProxy.imageInfo.rotationDegrees
            if (rotation == 0) return bitmap

            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            rotated
        } catch (_: Exception) {
            null
        }
    }

    private fun yuv420ToBitmap(image: ImageProxy): Bitmap? {
        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)
        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 90, out)
        val imageBytes = out.toByteArray()
        return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
    }

    fun bitmapToBase64Jpeg(bitmap: Bitmap, maxDim: Int = 480, quality: Int = 72, maxBase64Len: Int = 140000): String {
        val scale = max(bitmap.width, bitmap.height).toFloat() / maxDim.toFloat()
        val resized = if (scale > 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width / scale).toInt().coerceAtLeast(1),
                (bitmap.height / scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        var currentQuality = quality
        var result = ""
        while (currentQuality >= 35) {
            val stream = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, currentQuality, stream)
            val encoded = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
            if (encoded.length <= maxBase64Len) {
                result = encoded
                break
            }
            currentQuality -= 10
        }
        if (result.isEmpty()) {
            val stream = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, 30, stream)
            result = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP).take(maxBase64Len)
        }
        if (resized != bitmap) {
            resized.recycle()
        }
        return result
    }

    /**
     * Compresses a photo so both the raw JPEG byte size (< 75 KB) and its Base64 payload (<= 100 KB / 100_000 chars)
     * strictly stay within 100 KB without truncating the JPEG byte stream.
     */
    fun bitmapToBase64JpegMax100Kb(
        bitmap: Bitmap,
        initialMaxDim: Int = 640,
        initialQuality: Int = 82,
        maxBase64Len: Int = 100_000,
        maxBinaryBytes: Int = 74_000
    ): String {
        var dim = initialMaxDim.coerceAtLeast(160)
        var bestEncoded = ""

        while (dim >= 160) {
            val scale = max(bitmap.width, bitmap.height).toFloat() / dim.toFloat()
            val candidate = if (scale > 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width / scale).toInt().coerceAtLeast(1),
                    (bitmap.height / scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            try {
                var quality = initialQuality.coerceIn(30, 90)
                while (quality >= 28) {
                    val stream = ByteArrayOutputStream()
                    candidate.compress(Bitmap.CompressFormat.JPEG, quality, stream)
                    val bytes = stream.toByteArray()
                    val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    bestEncoded = encoded
                    if (bytes.size <= maxBinaryBytes && encoded.length <= maxBase64Len) {
                        return encoded
                    }
                    quality -= 10
                }
            } finally {
                if (candidate != bitmap) {
                    candidate.recycle()
                }
            }
            dim = (dim * 0.76f).toInt()
        }
        return bestEncoded
    }

    fun uriToCompressedBase64(context: Context, uri: Uri, maxDim: Int = 560): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return null
                val encoded = bitmapToBase64Jpeg(bmp, maxDim = maxDim, quality = 74, maxBase64Len = 160000)
                bmp.recycle()
                encoded
            }
        } catch (_: Exception) {
            null
        }
    }

    fun uriToCompressedBase64Max100Kb(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return null
                try {
                    bitmapToBase64JpegMax100Kb(bmp)
                } finally {
                    bmp.recycle()
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return try {
            val clean = base64.replace(Regex("^data:image/[^;]+;base64,", RegexOption.IGNORE_CASE), "").trim()
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? =
        decodeBase64ToBitmap(base64)?.asImageBitmap()
}

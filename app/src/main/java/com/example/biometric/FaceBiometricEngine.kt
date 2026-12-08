package com.example.biometric

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import com.example.data.model.UserAccount
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.tasks.await
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

sealed interface FaceExtractionResult {
    data class Success(
        val embedding: List<Double>,
        val faceThumbnailBase64: String,
        val qualityMessage: String
    ) : FaceExtractionResult

    data class Rejected(
        val reason: String,
        val noFaceDetected: Boolean = false
    ) : FaceExtractionResult
}

data class FaceMatchResult(
    val matchedStudent: UserAccount?,
    val score: Double,
    val message: String
)

data class CollisionCheckResult(
    val hasCollision: Boolean,
    val conflictingStudent: UserAccount? = null,
    val similarity: Double = 0.0
)

object FaceBiometricEngine {
    const val MATCH_THRESHOLD = 0.84
    const val COLLISION_THRESHOLD = 0.87
    const val MARGIN_THRESHOLD = 0.025

    private val detectorOptions = FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
        .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
        .setMinFaceSize(0.18f)
        .build()

    private val detector: FaceDetector by lazy {
        FaceDetection.getClient(detectorOptions)
    }

    suspend fun extractBiometricProfile(
        bitmap: Bitmap,
        includeThumbnail: Boolean = true
    ): FaceExtractionResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        val faces = try {
            detector.process(image).await()
        } catch (e: Exception) {
            return FaceExtractionResult.Rejected("Gagal memproses deteksi wajah: ${e.localizedMessage}")
        }

        if (faces.isEmpty()) {
            return FaceExtractionResult.Rejected(
                reason = "Tidak ada wajah terdeteksi. Arahkan wajah siswa ke dalam bingkai kamera.",
                noFaceDetected = true
            )
        }
        if (faces.size > 1) {
            return FaceExtractionResult.Rejected("Terdeteksi lebih dari satu wajah. Pastikan hanya 1 siswa di depan kamera.")
        }

        val face = faces.first()
        val box = face.boundingBox
        val minBoxPx = (minOf(bitmap.width, bitmap.height) * 0.14f).toInt().coerceIn(56, 100)
        if (box.width() < minBoxPx || box.height() < minBoxPx) {
            return FaceExtractionResult.Rejected("Wajah terlalu jauh. Dekatkan posisi wajah ke kamera.")
        }
        if (abs(face.headEulerAngleY) > 20f || abs(face.headEulerAngleZ) > 18f || abs(face.headEulerAngleX) > 20f) {
            return FaceExtractionResult.Rejected("Posisi kepala kurang lurus. Hadapkan wajah tegak lurus ke kamera.")
        }
        val leftEyeProb = face.leftEyeOpenProbability
        val rightEyeProb = face.rightEyeOpenProbability
        if ((leftEyeProb != null && leftEyeProb < 0.3f) || (rightEyeProb != null && rightEyeProb < 0.3f)) {
            return FaceExtractionResult.Rejected("Pastikan kedua mata terbuka jelas saat pemindaian.")
        }

        val embedding = computeHybridDescriptor(bitmap, face)
            ?: return FaceExtractionResult.Rejected("Fitur landmark wajah belum lengkap. Pastikan pencahayaan cukup.")

        val thumbBase64 = if (includeThumbnail) {
            val croppedThumb = cropAlignedFaceThumbnail(bitmap, box)
            val encoded = ImageUtils.bitmapToBase64Jpeg(
                croppedThumb,
                maxDim = 112,
                quality = 75,
                maxBase64Len = 45000
            )
            if (croppedThumb != bitmap) croppedThumb.recycle()
            encoded
        } else {
            ""
        }

        return FaceExtractionResult.Success(
            embedding = embedding,
            faceThumbnailBase64 = thumbBase64,
            qualityMessage = "Kualitas wajah baik (80 dimensi biometrik)"
        )
    }

    private fun computeHybridDescriptor(bitmap: Bitmap, face: Face): List<Double>? {
        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
        val mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
        val mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position
        val mouthBottom = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position
        val leftCheek = face.getLandmark(FaceLandmark.LEFT_CHEEK)?.position
        val rightCheek = face.getLandmark(FaceLandmark.RIGHT_CHEEK)?.position

        if (leftEye == null || rightEye == null || nose == null) return null

        val eyeDx = (rightEye.x - leftEye.x).toDouble()
        val eyeDy = (rightEye.y - leftEye.y).toDouble()
        val eyeDist = hypot(eyeDx, eyeDy).coerceAtLeast(1.0)
        val midEyeX = (leftEye.x + rightEye.x) / 2.0
        val midEyeY = (leftEye.y + rightEye.y) / 2.0
        val angleRad = atan2(eyeDy, eyeDx)

        fun relDist(x1: Float, y1: Float, x2: Float, y2: Float): Double =
            hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()) / eyeDist

        val box = face.boundingBox
        val geo = mutableListOf<Double>()
        geo.add(relDist(leftEye.x, leftEye.y, nose.x, nose.y))
        geo.add(relDist(rightEye.x, rightEye.y, nose.x, nose.y))
        geo.add(relDist(midEyeX.toFloat(), midEyeY.toFloat(), nose.x, nose.y))
        if (mouthLeft != null && mouthRight != null) {
            geo.add(relDist(mouthLeft.x, mouthLeft.y, mouthRight.x, mouthRight.y))
            geo.add(relDist(leftEye.x, leftEye.y, mouthLeft.x, mouthLeft.y))
            geo.add(relDist(rightEye.x, rightEye.y, mouthRight.x, mouthRight.y))
            geo.add(relDist(nose.x, nose.y, mouthLeft.x, mouthLeft.y))
            geo.add(relDist(nose.x, nose.y, mouthRight.x, mouthRight.y))
        } else {
            repeat(5) { geo.add(1.0) }
        }
        if (mouthBottom != null) {
            geo.add(relDist(nose.x, nose.y, mouthBottom.x, mouthBottom.y))
            geo.add(relDist(midEyeX.toFloat(), midEyeY.toFloat(), mouthBottom.x, mouthBottom.y))
        } else {
            repeat(2) { geo.add(1.2) }
        }
        if (leftCheek != null && rightCheek != null) {
            geo.add(relDist(leftCheek.x, leftCheek.y, rightCheek.x, rightCheek.y))
            geo.add(relDist(leftCheek.x, leftCheek.y, nose.x, nose.y))
            geo.add(relDist(rightCheek.x, rightCheek.y, nose.x, nose.y))
        } else {
            repeat(3) { geo.add(1.1) }
        }
        geo.add((box.width().toDouble() / box.height().toDouble().coerceAtLeast(1.0)))
        geo.add(box.width().toDouble() / eyeDist)
        geo.add(box.height().toDouble() / eyeDist)

        // Normalize geometric sub-vector
        val geoNorm = l2Normalize(geo)

        // Aligned 8x8 appearance luminance + local contrast grid (64 dims)
        val angleDeg = (angleRad * 180.0 / PI).toFloat()
        val alignedBitmap = rotateBitmapAround(bitmap, midEyeX.toFloat(), midEyeY.toFloat(), -angleDeg)
        val appGrid = extractAppearanceGrid8x8(alignedBitmap, box)
        if (alignedBitmap != bitmap) alignedBitmap.recycle()

        val combined = mutableListOf<Double>()
        geoNorm.forEach { combined.add(it * 0.40) }
        appGrid.forEach { combined.add(it * 0.60) }
        return l2Normalize(combined).map { (it * 10000.0).toInt() / 10000.0 }
    }

    private fun rotateBitmapAround(src: Bitmap, px: Float, py: Float, degrees: Float): Bitmap {
        if (abs(degrees) < 2f) return src
        val matrix = Matrix().apply { postRotate(degrees, px, py) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private fun extractAppearanceGrid8x8(bitmap: Bitmap, box: Rect): List<Double> {
        val left = box.left.coerceIn(0, (bitmap.width - 2).coerceAtLeast(0))
        val top = box.top.coerceIn(0, (bitmap.height - 2).coerceAtLeast(0))
        val width = box.width().coerceIn(8, (bitmap.width - left).coerceAtLeast(1))
        val height = box.height().coerceIn(8, (bitmap.height - top).coerceAtLeast(1))

        val crop = Bitmap.createBitmap(bitmap, left, top, width, height)
        val small = Bitmap.createScaledBitmap(crop, 8, 8, true)
        if (crop != bitmap) crop.recycle()

        val vals = DoubleArray(64)
        var sum = 0.0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val pixel = small.getPixel(x, y)
                val lum = 0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)
                vals[y * 8 + x] = lum
                sum += lum
            }
        }
        small.recycle()

        val mean = sum / 64.0
        val centered = vals.map { it - mean }
        return l2Normalize(centered)
    }

    private fun cropAlignedFaceThumbnail(bitmap: Bitmap, box: Rect): Bitmap {
        val padW = (box.width() * 0.2f).toInt()
        val padH = (box.height() * 0.2f).toInt()
        val left = (box.left - padW).coerceIn(0, (bitmap.width - 2).coerceAtLeast(0))
        val top = (box.top - padH).coerceIn(0, (bitmap.height - 2).coerceAtLeast(0))
        val right = (box.right + padW).coerceIn(left + 1, bitmap.width)
        val bottom = (box.bottom + padH).coerceIn(top + 1, bitmap.height)
        return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
    }

    private fun l2Normalize(vec: List<Double>): List<Double> {
        val norm = sqrt(vec.sumOf { it * it }).coerceAtLeast(1e-9)
        return vec.map { it / norm }
    }

    fun cosineSimilarity(a: List<Double>, b: List<Double>): Double {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom <= 1e-9) 0.0 else (dot / denom).coerceIn(-1.0, 1.0)
    }

    fun checkEnrollmentCollision(
        probe: List<Double>,
        targetStudentId: String,
        enrolledStudents: List<UserAccount>
    ): CollisionCheckResult {
        var bestOther: UserAccount? = null
        var bestSim = 0.0
        for (student in enrolledStudents) {
            if (student.id == targetStudentId || !student.faceEnrolled || student.faceEmbedding.isEmpty()) continue
            val sim = cosineSimilarity(probe, student.faceEmbedding)
            if (sim > bestSim) {
                bestSim = sim
                bestOther = student
            }
        }
        return if (bestOther != null && bestSim >= COLLISION_THRESHOLD) {
            CollisionCheckResult(hasCollision = true, conflictingStudent = bestOther, similarity = bestSim)
        } else {
            CollisionCheckResult(hasCollision = false, conflictingStudent = bestOther, similarity = bestSim)
        }
    }

    fun findBestMatch(
        probe: List<Double>,
        enrolledStudents: List<UserAccount>
    ): FaceMatchResult {
        val candidates = enrolledStudents.filter { it.faceEnrolled && it.faceEmbedding.isNotEmpty() && it.active }
        if (candidates.isEmpty()) {
            return FaceMatchResult(
                matchedStudent = null,
                score = 0.0,
                message = "Belum ada wajah siswa yang terekam di aplikasi. Rekam wajah di menu Kelola Wajah terlebih dahulu."
            )
        }

        val scored = candidates.map { student ->
            student to cosineSimilarity(probe, student.faceEmbedding)
        }.sortedByDescending { it.second }

        val (topStudent, topScore) = scored.first()
        val secondScore = scored.getOrNull(1)?.second ?: 0.0

        return when {
            topScore < MATCH_THRESHOLD -> FaceMatchResult(
                matchedStudent = null,
                score = topScore,
                message = "Wajah tidak dikenali (kemiripan ${(topScore * 100).toInt()}%). Hanya wajah yang sudah terekam yang dapat dicatat."
            )
            scored.size > 1 && (topScore - secondScore) < MARGIN_THRESHOLD -> FaceMatchResult(
                matchedStudent = null,
                score = topScore,
                message = "Wajah terlalu mirip antara beberapa siswa. Posisikan ulang wajah lebih jelas."
            )
            else -> FaceMatchResult(
                matchedStudent = topStudent,
                score = topScore,
                message = "Teridentifikasi: ${topStudent.fullName} (${topStudent.className}) — ${(topScore * 100).toInt()}%"
            )
        }
    }
}

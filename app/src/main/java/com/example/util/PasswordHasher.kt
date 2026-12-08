package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Standard RFC 2898 PBKDF2-HMAC-SHA256 password hasher compatible with Node.js crypto.pbkdf2Sync
 * on all Android API levels (minSdk 24+). Never stores plaintext passwords.
 */
object PasswordHasher {
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BYTES = 32
    private const val SALT_BYTES = 16
    private const val PREFIX = "pbkdf2_sha256"

    fun hashWebPassword(password: String): String {
        val clean = password
        require(clean.length >= 6) { "Kata sandi minimal 6 karakter." }
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val derived = pbkdf2HmacSha256(clean.toByteArray(Charsets.UTF_8), salt, ITERATIONS, KEY_LENGTH_BYTES)
        return "$PREFIX$$ITERATIONS$${salt.toHex()}$${derived.toHex()}"
    }

    fun verifyWebPassword(password: String, storedHash: String): Boolean {
        val parts = storedHash.split("$")
        if (parts.size != 4 || parts[0] != PREFIX) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations < 10_000 || iterations > 500_000) return false
        val salt = parts[2].hexToBytes() ?: return false
        val expected = parts[3].hexToBytes() ?: return false
        val actual = pbkdf2HmacSha256(password.toByteArray(Charsets.UTF_8), salt, iterations, expected.size)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))

        val hashLen = 32
        val blocks = (keyLengthBytes + hashLen - 1) / hashLen
        val dk = ByteArray(blocks * hashLen)

        for (blockIndex in 1..blocks) {
            val intBlock = byteArrayOf(
                ((blockIndex ushr 24) and 0xFF).toByte(),
                ((blockIndex ushr 16) and 0xFF).toByte(),
                ((blockIndex ushr 8) and 0xFF).toByte(),
                (blockIndex and 0xFF).toByte()
            )
            mac.reset()
            mac.update(salt)
            mac.update(intBlock)
            var u = mac.doFinal()
            val t = u.copyOf()
            for (iter in 2..iterations) {
                mac.reset()
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, dk, (blockIndex - 1) * hashLen, hashLen)
        }
        return dk.copyOf(keyLengthBytes)
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray? {
        if (length % 2 != 0) return null
        return try {
            ByteArray(length / 2) { idx ->
                substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }
}

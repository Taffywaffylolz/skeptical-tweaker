package com.skeptical.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PasswordHasher {
    const val ITERATIONS = 210_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private val random = SecureRandom()

    data class Hashed(val hash: String, val salt: String, val iterations: Int)

    fun hash(password: String, salt: ByteArray = randomBytes(SALT_BYTES), iterations: Int = ITERATIONS): Hashed {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return Hashed(
            hash = Base64.getEncoder().encodeToString(bytes),
            salt = Base64.getEncoder().encodeToString(salt),
            iterations = iterations,
        )
    }

    fun verify(password: String, expectedHash: String, saltBase64: String, iterations: Int): Boolean {
        return try {
            val salt = Base64.getDecoder().decode(saltBase64)
            val actual = hash(password, salt, iterations).hash
            MessageDigest.isEqual(actual.toByteArray(Charsets.UTF_8), expectedHash.toByteArray(Charsets.UTF_8))
        } catch (_: Throwable) {
            false
        }
    }

    fun randomBytes(count: Int): ByteArray = ByteArray(count).also { random.nextBytes(it) }

    fun randomToken(bytes: Int = 32): String = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(bytes))

    fun randomNumericCode(digits: Int = 6): String {
        val sb = StringBuilder()
        repeat(digits) { sb.append(random.nextInt(10)) }
        return sb.toString()
    }

    fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

package com.example.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Handles salted PBKDF2-HMAC-SHA256 PIN hashing and optional Android Keystore
 * AES-256-GCM encryption before persisting to Jetpack DataStore.
 */
object PinSecurity {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "umpetin_pin_master_key_v1"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 12_000
    private const val HASH_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val GCM_TAG_BITS = 128

    fun generateSalt(): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun hashPin(pin: String, saltBase64: String): String {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
        val hashBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return Base64.encodeToString(hashBytes, Base64.NO_WRAP)
    }

    fun verifyPin(candidatePin: String, saltBase64: String, storedProtectedHash: String): Boolean {
        val expectedHash = decryptIfEncrypted(storedProtectedHash) ?: return false
        val candidateHash = hashPin(candidatePin, saltBase64)
        return MessageDigest.isEqual(
            expectedHash.toByteArray(Charsets.UTF_8),
            candidateHash.toByteArray(Charsets.UTF_8),
        )
    }

    /**
     * Encrypts the base64 PIN hash using Android Keystore AES-256-GCM.
     * Falls back to returning the prefixed salted PBKDF2 hash if Keystore is unavailable
     * (e.g. JVM unit tests).
     */
    fun protectHash(rawHashBase64: String): String {
        return try {
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherText = cipher.doFinal(rawHashBase64.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(cipherText, Base64.NO_WRAP)
            "ks:$ivB64:$ctB64"
        } catch (_: Throwable) {
            "raw:$rawHashBase64"
        }
    }

    private fun decryptIfEncrypted(protectedValue: String): String? {
        return when {
            protectedValue.startsWith("ks:") -> {
                val parts = protectedValue.split(":")
                if (parts.size != 3) return null
                try {
                    val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                    val cipherText = Base64.decode(parts[2], Base64.NO_WRAP)
                    val secretKey = getOrCreateSecretKey()
                    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                    String(cipher.doFinal(cipherText), Charsets.UTF_8)
                } catch (_: Throwable) {
                    null
                }
            }
            protectedValue.startsWith("raw:") -> protectedValue.removePrefix("raw:")
            else -> protectedValue
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null)
        if (existingKey is SecretKey) return existingKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}

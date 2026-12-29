package com.omnidroid.ide.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AndroidKeyStore AES-256-GCM helper for encrypting secrets at rest (API keys, OAuth tokens,
 * release keystore passwords).
 *
 * On real Android devices, encryption failure throws [IllegalStateException] instead of silently
 * downgrading secrets to unencrypted Base64 (`v0:`). The `v0:` fallback is only permitted inside
 * JVM / Robolectric unit test environments where `AndroidKeyStore` is absent.
 */
object SecureCryptoBox {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private fun isRobolectricOrJvmTest(): Boolean {
        val fp = Build.FINGERPRINT ?: ""
        return fp.equals("robolectric", ignoreCase = true) ||
            fp.equals("unknown", ignoreCase = true) && Build.MODEL.isNullOrBlank()
    }

    private fun getOrCreateKey(alias: String): SecretKey? {
        return runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(alias, null) as? SecretKey
            if (existing != null) return@runCatching existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        }.getOrNull()
    }

    fun encrypt(alias: String, plainText: String): String {
        val secretKey = getOrCreateKey(alias)
        if (secretKey != null) {
            val encrypted = runCatching {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val iv = cipher.iv
                val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
                val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
                "v1:$ivB64:$dataB64"
            }.getOrNull()
            if (encrypted != null) return encrypted
        }

        if (isRobolectricOrJvmTest()) {
            val rawB64 = Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            return "v0:$rawB64"
        }

        throw IllegalStateException("AndroidKeyStore encryption unavailable for alias '$alias'.")
    }

    fun decrypt(alias: String, blob: String): String? {
        return when {
            blob.startsWith("v1:") -> {
                val parts = blob.removePrefix("v1:").split(':', limit = 2)
                if (parts.size != 2) return null
                val secretKey = getOrCreateKey(alias) ?: return null
                runCatching {
                    val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                    val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                    String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
                }.getOrNull()
            }
            blob.startsWith("v0:") -> {
                runCatching {
                    val raw = Base64.decode(blob.removePrefix("v0:"), Base64.NO_WRAP)
                    String(raw, Charsets.UTF_8)
                }.getOrNull()
            }
            else -> null
        }
    }

    fun isEncrypted(blob: String): Boolean = blob.startsWith("v1:")
}

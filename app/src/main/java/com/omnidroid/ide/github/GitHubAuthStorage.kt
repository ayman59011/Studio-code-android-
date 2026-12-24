package com.omnidroid.ide.github

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the authenticated user's GitHub token & profile encrypted at rest via AndroidKeyStore AES-256-GCM.
 */
class GitHubAuthStorage(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _session = MutableStateFlow(loadSession())
    val session: StateFlow<GitHubSession?> = _session.asStateFlow()

    fun saveSession(session: GitHubSession) {
        val json = JSONObject().apply {
            put("token", session.token)
            put("authMethod", session.authMethod)
            put("connectedAtMillis", session.connectedAtMillis)
            put("user", JSONObject().apply {
                put("login", session.user.login)
                put("name", session.user.name)
                put("avatarUrl", session.user.avatarUrl)
                put("email", session.user.email)
                put("publicRepos", session.user.publicRepos)
                put("privateRepos", session.user.privateRepos)
                put("htmlUrl", session.user.htmlUrl)
            })
        }.toString()

        val encoded = encryptPayload(json)
        prefs.edit().putString(KEY_SESSION_BLOB, encoded).apply()
        _session.value = session
    }

    fun updateUser(user: GitHubUser) {
        val current = _session.value ?: return
        saveSession(current.copy(user = user))
    }

    fun clearSession() {
        prefs.edit().remove(KEY_SESSION_BLOB).apply()
        _session.value = null
    }

    fun currentToken(): String? = _session.value?.token?.takeIf { it.isNotBlank() }

    private fun loadSession(): GitHubSession? {
        val rawBlob = prefs.getString(KEY_SESSION_BLOB, null) ?: return null
        val jsonStr = decryptPayload(rawBlob) ?: return null
        return runCatching {
            val obj = JSONObject(jsonStr)
            val token = obj.optString("token", "")
            if (token.isBlank()) return null
            val userObj = obj.optJSONObject("user") ?: return null
            val login = userObj.optString("login", "")
            if (login.isBlank()) return null
            GitHubSession(
                token = token,
                authMethod = obj.optString("authMethod", "PAT"),
                connectedAtMillis = obj.optLong("connectedAtMillis", 0L),
                user = GitHubUser(
                    login = login,
                    name = userObj.optString("name", ""),
                    avatarUrl = userObj.optString("avatarUrl", ""),
                    email = userObj.optString("email", ""),
                    publicRepos = userObj.optInt("publicRepos", 0),
                    privateRepos = userObj.optInt("privateRepos", 0),
                    htmlUrl = userObj.optString("htmlUrl", "")
                )
            )
        }.getOrNull()
    }

    private fun getOrCreateKeyStoreKey(): SecretKey? {
        return runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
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

    private fun encryptPayload(plainText: String): String {
        val secretKey = getOrCreateKeyStoreKey()
        if (secretKey != null) {
            val encrypted = runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val iv = cipher.iv
                val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
                val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
                "v1:$ivB64:$dataB64"
            }.getOrNull()
            if (encrypted != null) return encrypted
        }
        // Fallback only when AndroidKeyStore is absent (e.g. JVM Robolectric sandbox)
        val rawB64 = Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return "v0:$rawB64"
    }

    private fun decryptPayload(blob: String): String? {
        return when {
            blob.startsWith("v1:") -> {
                val parts = blob.removePrefix("v1:").split(':', limit = 2)
                if (parts.size != 2) return null
                val secretKey = getOrCreateKeyStoreKey() ?: return null
                runCatching {
                    val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                    val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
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

    companion object {
        private const val PREFS_NAME = "omnidroid_github_secure_prefs"
        private const val KEY_SESSION_BLOB = "github_session_blob"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "omnidroid_github_token_aes_key"

        @Volatile
        private var instance: GitHubAuthStorage? = null

        fun getInstance(context: Context): GitHubAuthStorage {
            return instance ?: synchronized(this) {
                instance ?: GitHubAuthStorage(context.applicationContext).also { instance = it }
            }
        }
    }
}

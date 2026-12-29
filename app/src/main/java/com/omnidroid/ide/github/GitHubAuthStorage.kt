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

    private fun encryptPayload(plainText: String): String =
        com.omnidroid.ide.security.SecureCryptoBox.encrypt(KEY_ALIAS, plainText)

    private fun decryptPayload(blob: String): String? =
        com.omnidroid.ide.security.SecureCryptoBox.decrypt(KEY_ALIAS, blob)

    companion object {
        private const val PREFS_NAME = "omnidroid_github_secure_prefs"
        private const val KEY_SESSION_BLOB = "github_session_blob"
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

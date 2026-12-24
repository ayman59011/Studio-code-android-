package com.omnidroid.ide.sync

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.data.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

@IgnoreExtraProperties
data class UserCloudSettings(
    @DocumentId val id: String = "preferences",
    val userId: String = "",
    val userEmail: String = "",
    val themeMode: String = "WARM_ESPRESSO",
    val accentColor: String = "PEACH",
    val customAccentHex: String = "",
    val customBgHex: String = "",
    val appFont: String = "SYSTEM",
    val appTextScale: Double = 1.0,
    val customSyntaxKeywordHex: String = "#FF7B72",
    val customSyntaxFunctionHex: String = "#D2A8FF",
    val customSyntaxStringHex: String = "#A5D6FF",
    val customSyntaxCommentHex: String = "#8B949E",
    val customSyntaxNumberHex: String = "#79C0FF",
    val editorFontSize: Int = 14,
    val editorKeymap: String = "DEFAULT",
    val customKeymapBindings: String = "",
    val autoTrimWhitespace: Boolean = true,
    val showLineNumbers: Boolean = true,
    val enableFirK2: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class SettingsSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        Firebase.auth
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before syncing settings.")
    }

    private fun requireUserEmail(): String {
        return auth.currentUser?.email?.take(200) ?: ""
    }

    suspend fun pushSettings(settings: UserSettings): Result<Long> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val email = requireUserEmail()
        val path = "users/$uid/settings/$DOC_ID"
        val docRef = db.collection("users").document(uid).collection("settings").document(DOC_ID)

        return try {
            withTimeout(SYNC_TIMEOUT_MS) {
                val existingSnap = docRef.get().await()
                val baseFields = hashMapOf<String, Any>(
                    "userId" to uid,
                    "userEmail" to email,
                    "themeMode" to settings.themeMode.take(40).ifBlank { "WARM_ESPRESSO" },
                    "accentColor" to settings.accentColor.take(40).ifBlank { "PEACH" },
                    "customAccentHex" to settings.customAccentHex.take(16),
                    "customBgHex" to settings.customBgHex.take(16),
                    "appFont" to settings.appFont.take(40).ifBlank { "SYSTEM" },
                    "appTextScale" to settings.appTextScale.toDouble().coerceIn(0.5, 2.0),
                    "customSyntaxKeywordHex" to settings.customSyntaxKeywordHex.take(16),
                    "customSyntaxFunctionHex" to settings.customSyntaxFunctionHex.take(16),
                    "customSyntaxStringHex" to settings.customSyntaxStringHex.take(16),
                    "customSyntaxCommentHex" to settings.customSyntaxCommentHex.take(16),
                    "customSyntaxNumberHex" to settings.customSyntaxNumberHex.take(16),
                    "editorFontSize" to settings.editorFontSize.coerceIn(8, 36),
                    "editorKeymap" to settings.editorKeymap.take(30).ifBlank { "DEFAULT" },
                    "customKeymapBindings" to settings.customKeymapBindings.take(4000),
                    "autoTrimWhitespace" to settings.autoTrimWhitespace,
                    "showLineNumbers" to settings.showLineNumbers,
                    "enableFirK2" to settings.enableFirK2,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!existingSnap.exists()) {
                    baseFields["createdAt"] = FieldValue.serverTimestamp()
                    docRef.set(baseFields).await()
                } else {
                    docRef.update(baseFields).await()
                }
            }
            Result.success(System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pullSettings(): Result<UserCloudSettings?> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$uid/settings/$DOC_ID"
        val docRef = db.collection("users").document(uid).collection("settings").document(DOC_ID)

        return try {
            val snap = withTimeout(SYNC_TIMEOUT_MS) { docRef.get().await() }
            if (!snap.exists()) {
                Result.success(null)
            } else {
                val parsed = snap.toObject(
                    UserCloudSettings::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun applyCloudSettingsToLocal(cloud: UserCloudSettings, settingsManager: SettingsManager) {
        settingsManager.updateSettings { current ->
            current.copy(
                themeMode = cloud.themeMode,
                accentColor = cloud.accentColor,
                customAccentHex = cloud.customAccentHex,
                customBgHex = cloud.customBgHex,
                appFont = cloud.appFont,
                appTextScale = cloud.appTextScale.toFloat().coerceIn(0.5f, 2.0f),
                customSyntaxKeywordHex = cloud.customSyntaxKeywordHex,
                customSyntaxFunctionHex = cloud.customSyntaxFunctionHex,
                customSyntaxStringHex = cloud.customSyntaxStringHex,
                customSyntaxCommentHex = cloud.customSyntaxCommentHex,
                customSyntaxNumberHex = cloud.customSyntaxNumberHex,
                editorFontSize = cloud.editorFontSize.coerceIn(8, 36),
                editorKeymap = cloud.editorKeymap,
                customKeymapBindings = cloud.customKeymapBindings,
                autoTrimWhitespace = cloud.autoTrimWhitespace,
                showLineNumbers = cloud.showLineNumbers,
                enableFirK2 = cloud.enableFirK2
            )
        }
    }

    companion object {
        const val DOC_ID = "preferences"
        private const val SYNC_TIMEOUT_MS = 15_000L
    }
}

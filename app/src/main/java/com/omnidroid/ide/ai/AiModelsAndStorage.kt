package com.omnidroid.ide.ai

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class AiPermissionMode(
    val key: String,
    val arabicTitle: String,
    val description: String
) {
    ASK_APPROVAL(
        key = "ASK_APPROVAL",
        arabicTitle = "طلب الموافقة",
        description = "يعرض الذكاء الاصطناعي التعديلات والعمليات للموافقة قبل حفظها أو تنفيذها."
    ),
    AUTO_APPROVE_EDITS(
        key = "AUTO_APPROVE_EDITS",
        arabicTitle = "موافقة تلقائية",
        description = "يطبّق تعديلات الملفات والمكتبات والموارد والثيم تلقائياً مع تأكيد الحذف والبناء."
    ),
    FULL_AUTONOMOUS(
        key = "FULL_AUTONOMOUS",
        arabicTitle = "تحكم كامل",
        description = "وكيل مستقل ينفذ كافة الأوامر وتعديلات الملفات والمكتبات والطرفية مباشرة دون انتظار موافقة."
    );

    companion object {
        fun fromKey(key: String?): AiPermissionMode =
            entries.find { it.key.equals(key, ignoreCase = true) } ?: ASK_APPROVAL
    }
}

data class OpenRouterModelInfo(
    val id: String,
    val name: String,
    val contextLength: Int = 32768,
    val supportsVision: Boolean = false,
    val supportsTools: Boolean = true,
    val isAuto: Boolean = false,
    val description: String = ""
)

object OpenRouterCatalog {
    const val AUTO_FREE_MODEL_ID = "openrouter/free"

    val AUTO_MODEL = OpenRouterModelInfo(
        id = AUTO_FREE_MODEL_ID,
        name = "Auto (توجيه ذكي مجاني تلقائي)",
        contextLength = 128000,
        supportsVision = true,
        supportsTools = true,
        isAuto = true,
        description = "يختار OpenRouter تلقائياً أفضل نموذج مجاني متاح حسب المهمة وسرعة الاستجابة."
    )

    val FALLBACK_FREE_MODELS: List<OpenRouterModelInfo> = listOf(
        AUTO_MODEL,
        OpenRouterModelInfo(
            id = "qwen/qwen-2.5-coder-32b-instruct:free",
            name = "Qwen 2.5 Coder 32B (Free)",
            contextLength = 32768,
            supportsVision = false,
            supportsTools = true,
            description = "متخصص في برمجة Kotlin و Java و Dart وإصلاح أخطاء الشيفرة."
        ),
        OpenRouterModelInfo(
            id = "meta-llama/llama-3.3-70b-instruct:free",
            name = "Llama 3.3 70B Instruct (Free)",
            contextLength = 131072,
            supportsVision = false,
            supportsTools = true,
            description = "نموذج قوي للاستدلال المعماري والشرح واستخدام الأدوات."
        ),
        OpenRouterModelInfo(
            id = "deepseek/deepseek-r1:free",
            name = "DeepSeek R1 (Free)",
            contextLength = 65536,
            supportsVision = false,
            supportsTools = false,
            description = "تحليل عميق للأخطاء المعقدة خطوة بخطوة."
        ),
        OpenRouterModelInfo(
            id = "mistralai/mistral-small-3.1-24b-instruct:free",
            name = "Mistral Small 3.1 24B (Free)",
            contextLength = 96000,
            supportsVision = true,
            supportsTools = true,
            description = "نموذج متعدد الوسائط يدعم قراءة الصور والنصوص واستدعاء الأدوات."
        ),
        OpenRouterModelInfo(
            id = "qwen/qwen2.5-vl-32b-instruct:free",
            name = "Qwen 2.5 VL 32B (Free Vision)",
            contextLength = 32768,
            supportsVision = true,
            supportsTools = false,
            description = "يدعم تحليل الصور ولقطات الشاشة واستخراج الأكواد والأخطاء."
        )
    )
}

data class OpenRouterAccountStatus(
    val isConnected: Boolean = false,
    val label: String = "",
    val isFreeTier: Boolean = true,
    val usageUsd: Double = 0.0,
    val usageDailyUsd: Double = 0.0,
    val usageWeeklyUsd: Double = 0.0,
    val usageMonthlyUsd: Double = 0.0,
    val limitUsd: Double? = null,
    val limitRemainingUsd: Double? = null,
    val rateLimitRequests: Int? = null,
    val rateLimitInterval: String = "",
    val lastSyncedMillis: Long = 0L,
    val syncError: String? = null
)

data class AiCodeEdit(
    val filePath: String,
    val originalSnippet: String,
    val replacementSnippet: String,
    val rationale: String
)

data class AiFixSuggestion(
    val rootCause: String,
    val explanation: String,
    val summary: String,
    val edits: List<AiCodeEdit>
)

data class DiffLine(
    val prefix: Char,
    val text: String
)

enum class AiAttachmentKind {
    TEXT_FILE,
    IMAGE
}

data class AiAttachment(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val mimeType: String,
    val kind: AiAttachmentKind,
    val textContent: String = "",
    val base64DataUrl: String = "",
    val sizeBytes: Long = 0L
)

enum class AiActionStatus {
    PENDING,
    APPROVED,
    REJECTED,
    FAILED
}

data class AiProposedAction(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val title: String,
    val description: String,
    val argumentsJson: String,
    val codeEditPreview: AiCodeEdit? = null,
    val status: AiActionStatus = AiActionStatus.PENDING,
    val resultMessage: String = ""
)

data class AiAgentToolExecution(
    val toolName: String,
    val summary: String,
    val succeeded: Boolean = true
)

enum class AiMessageRole {
    USER,
    ASSISTANT
}

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: AiMessageRole,
    val content: String,
    val attachments: List<AiAttachment> = emptyList(),
    val toolExecutions: List<AiAgentToolExecution> = emptyList(),
    val proposedActions: List<AiProposedAction> = emptyList(),
    val modelUsed: String = "",
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = 0,
    val webSearchUsed: Boolean = false,
    val isError: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class AiChatSession(
    val id: String = UUID.randomUUID().toString(),
    val projectId: String? = null,
    val projectName: String = "Workspace",
    val title: String = "محادثة جديدة",
    val isAutoTitled: Boolean = false,
    val messages: List<AiChatMessage> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

sealed interface AiAssistantUiState {
    data object Idle : AiAssistantUiState
    data class Loading(val statusLabel: String) : AiAssistantUiState
    data class StreamingExplanation(val text: String, val modelLabel: String) : AiAssistantUiState
    data class ExplanationReady(val text: String, val modelLabel: String) : AiAssistantUiState
    data class FixReady(val suggestion: AiFixSuggestion, val modelLabel: String) : AiAssistantUiState
    data class Error(val message: String) : AiAssistantUiState
}

data class AiOperationLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestampMillis: Long = System.currentTimeMillis(),
    val projectId: String? = null,
    val projectName: String = "Workspace",
    val operationType: String,
    val modelId: String,
    val promptSummary: String,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = 0,
    val webSearchUsed: Boolean = false,
    val toolsUsed: List<String> = emptyList(),
    val durationMs: Long = 0L,
    val success: Boolean = true,
    val errorMessage: String = ""
)

data class AiMonthlyUsageSnapshot(
    val monthKey: String,
    val promptTokensUsed: Long,
    val completionTokensUsed: Long,
    val totalTokensUsed: Long,
    val requestsCount: Int,
    val lastRequestTotalTokens: Int
)

/**
 * Encrypts and stores the user's OpenRouter API key at rest using AndroidKeyStore AES-256-GCM.
 */
class OpenRouterKeyStorage(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _apiKey = MutableStateFlow(loadKey())
    val apiKey: StateFlow<String?> = _apiKey.asStateFlow()

    private val _accountStatus = MutableStateFlow(loadAccountStatus())
    val accountStatus: StateFlow<OpenRouterAccountStatus> = _accountStatus.asStateFlow()

    fun saveApiKey(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isBlank()) {
            clearApiKey()
            return
        }
        val encoded = encryptPayload(clean)
        prefs.edit().putString(KEY_API_BLOB, encoded).apply()
        _apiKey.value = clean
    }

    fun clearApiKey() {
        prefs.edit()
            .remove(KEY_API_BLOB)
            .remove(KEY_ACCOUNT_STATUS)
            .apply()
        _apiKey.value = null
        _accountStatus.value = OpenRouterAccountStatus(isConnected = false)
    }

    fun currentKey(): String? = _apiKey.value?.takeIf { it.isNotBlank() }

    fun saveAccountStatus(status: OpenRouterAccountStatus) {
        _accountStatus.value = status
        val json = JSONObject().apply {
            put("isConnected", status.isConnected)
            put("label", status.label)
            put("isFreeTier", status.isFreeTier)
            put("usageUsd", status.usageUsd)
            put("usageDailyUsd", status.usageDailyUsd)
            put("usageWeeklyUsd", status.usageWeeklyUsd)
            put("usageMonthlyUsd", status.usageMonthlyUsd)
            if (status.limitUsd != null) put("limitUsd", status.limitUsd)
            if (status.limitRemainingUsd != null) put("limitRemainingUsd", status.limitRemainingUsd)
            if (status.rateLimitRequests != null) put("rateLimitRequests", status.rateLimitRequests)
            put("rateLimitInterval", status.rateLimitInterval)
            put("lastSyncedMillis", status.lastSyncedMillis)
            put("syncError", status.syncError ?: "")
        }.toString()
        prefs.edit().putString(KEY_ACCOUNT_STATUS, json).apply()
    }

    private fun loadKey(): String? {
        val rawBlob = prefs.getString(KEY_API_BLOB, null) ?: return null
        return decryptPayload(rawBlob)?.takeIf { it.isNotBlank() }
    }

    private fun loadAccountStatus(): OpenRouterAccountStatus {
        val raw = prefs.getString(KEY_ACCOUNT_STATUS, null) ?: return OpenRouterAccountStatus(
            isConnected = currentKey() != null
        )
        return runCatching {
            val obj = JSONObject(raw)
            OpenRouterAccountStatus(
                isConnected = obj.optBoolean("isConnected", currentKey() != null),
                label = obj.optString("label", ""),
                isFreeTier = obj.optBoolean("isFreeTier", true),
                usageUsd = obj.optDouble("usageUsd", 0.0),
                usageDailyUsd = obj.optDouble("usageDailyUsd", 0.0),
                usageWeeklyUsd = obj.optDouble("usageWeeklyUsd", 0.0),
                usageMonthlyUsd = obj.optDouble("usageMonthlyUsd", 0.0),
                limitUsd = if (obj.has("limitUsd")) obj.optDouble("limitUsd") else null,
                limitRemainingUsd = if (obj.has("limitRemainingUsd")) obj.optDouble("limitRemainingUsd") else null,
                rateLimitRequests = if (obj.has("rateLimitRequests")) obj.optInt("rateLimitRequests") else null,
                rateLimitInterval = obj.optString("rateLimitInterval", ""),
                lastSyncedMillis = obj.optLong("lastSyncedMillis", 0L),
                syncError = obj.optString("syncError", "").takeIf { it.isNotBlank() }
            )
        }.getOrElse { OpenRouterAccountStatus(isConnected = currentKey() != null) }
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
        private const val PREFS_NAME = "omnidroid_openrouter_secure_prefs"
        private const val KEY_API_BLOB = "openrouter_api_key_blob"
        private const val KEY_ACCOUNT_STATUS = "openrouter_account_status"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "omnidroid_openrouter_aes_key"

        @Volatile
        private var instance: OpenRouterKeyStorage? = null

        fun getInstance(context: Context): OpenRouterKeyStorage {
            return instance ?: synchronized(this) {
                instance ?: OpenRouterKeyStorage(context.applicationContext).also { instance = it }
            }
        }
    }
}

/**
 * Persists real token usage (monthly bucket) and detailed AI operation logs to disk.
 */
class AiUsageTracker(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val logsFile = File(context.filesDir, "ai_operation_logs.json")

    private val _usage = MutableStateFlow(loadUsage())
    val usage: StateFlow<AiMonthlyUsageSnapshot> = _usage.asStateFlow()

    private val _logs = MutableStateFlow(loadLogs())
    val logs: StateFlow<List<AiOperationLogEntry>> = _logs.asStateFlow()

    private fun currentMonthKey(): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    private fun loadUsage(): AiMonthlyUsageSnapshot {
        val month = currentMonthKey()
        val storedMonth = prefs.getString(KEY_MONTH, month) ?: month
        if (storedMonth != month) {
            prefs.edit()
                .putString(KEY_MONTH, month)
                .putLong(KEY_PROMPT_TOKENS, 0L)
                .putLong(KEY_COMPLETION_TOKENS, 0L)
                .putLong(KEY_TOTAL_TOKENS, 0L)
                .putInt(KEY_REQUESTS_COUNT, 0)
                .putInt(KEY_LAST_REQUEST_TOKENS, 0)
                .apply()
            return AiMonthlyUsageSnapshot(month, 0L, 0L, 0L, 0, 0)
        }
        return AiMonthlyUsageSnapshot(
            monthKey = month,
            promptTokensUsed = prefs.getLong(KEY_PROMPT_TOKENS, 0L),
            completionTokensUsed = prefs.getLong(KEY_COMPLETION_TOKENS, 0L),
            totalTokensUsed = prefs.getLong(KEY_TOTAL_TOKENS, 0L),
            requestsCount = prefs.getInt(KEY_REQUESTS_COUNT, 0),
            lastRequestTotalTokens = prefs.getInt(KEY_LAST_REQUEST_TOKENS, 0)
        )
    }

    @Synchronized
    fun recordOperation(entry: AiOperationLogEntry) {
        val month = currentMonthKey()
        val base = loadUsage()
        val updatedPrompt = base.promptTokensUsed + entry.promptTokens.coerceAtLeast(0)
        val updatedCompletion = base.completionTokensUsed + entry.completionTokens.coerceAtLeast(0)
        val deltaTotal = if (entry.totalTokens > 0) entry.totalTokens else (entry.promptTokens + entry.completionTokens)
        val updatedTotal = base.totalTokensUsed + deltaTotal.coerceAtLeast(0)
        val updatedCount = base.requestsCount + 1

        prefs.edit()
            .putString(KEY_MONTH, month)
            .putLong(KEY_PROMPT_TOKENS, updatedPrompt)
            .putLong(KEY_COMPLETION_TOKENS, updatedCompletion)
            .putLong(KEY_TOTAL_TOKENS, updatedTotal)
            .putInt(KEY_REQUESTS_COUNT, updatedCount)
            .putInt(KEY_LAST_REQUEST_TOKENS, deltaTotal.coerceAtLeast(0))
            .apply()

        _usage.value = AiMonthlyUsageSnapshot(
            monthKey = month,
            promptTokensUsed = updatedPrompt,
            completionTokensUsed = updatedCompletion,
            totalTokensUsed = updatedTotal,
            requestsCount = updatedCount,
            lastRequestTotalTokens = deltaTotal.coerceAtLeast(0)
        )

        val updatedLogs = (listOf(entry) + _logs.value).take(MAX_LOGS)
        _logs.value = updatedLogs
        saveLogs(updatedLogs)
    }

    @Synchronized
    fun resetMonthlyTokens() {
        val month = currentMonthKey()
        prefs.edit()
            .putString(KEY_MONTH, month)
            .putLong(KEY_PROMPT_TOKENS, 0L)
            .putLong(KEY_COMPLETION_TOKENS, 0L)
            .putLong(KEY_TOTAL_TOKENS, 0L)
            .putInt(KEY_REQUESTS_COUNT, 0)
            .putInt(KEY_LAST_REQUEST_TOKENS, 0)
            .apply()
        _usage.value = AiMonthlyUsageSnapshot(month, 0L, 0L, 0L, 0, 0)
    }

    @Synchronized
    fun clearLogs() {
        _logs.value = emptyList()
        runCatching {
            if (logsFile.exists()) logsFile.delete()
        }
    }

    private fun loadLogs(): List<AiOperationLogEntry> {
        if (!logsFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(logsFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val toolsArr = obj.optJSONArray("toolsUsed")
                    val tools = buildList {
                        if (toolsArr != null) {
                            for (j in 0 until toolsArr.length()) {
                                toolsArr.optString(j)?.takeIf { it.isNotBlank() }?.let(::add)
                            }
                        }
                    }
                    add(
                        AiOperationLogEntry(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            timestampMillis = obj.optLong("timestampMillis", 0L),
                            projectId = obj.optString("projectId", "").takeIf { it.isNotBlank() },
                            projectName = obj.optString("projectName", "Workspace"),
                            operationType = obj.optString("operationType", "Chat"),
                            modelId = obj.optString("modelId", OpenRouterCatalog.AUTO_FREE_MODEL_ID),
                            promptSummary = obj.optString("promptSummary", ""),
                            promptTokens = obj.optInt("promptTokens", 0),
                            completionTokens = obj.optInt("completionTokens", 0),
                            totalTokens = obj.optInt("totalTokens", 0),
                            webSearchUsed = obj.optBoolean("webSearchUsed", false),
                            toolsUsed = tools,
                            durationMs = obj.optLong("durationMs", 0L),
                            success = obj.optBoolean("success", true),
                            errorMessage = obj.optString("errorMessage", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveLogs(entries: List<AiOperationLogEntry>) {
        runCatching {
            val arr = JSONArray()
            entries.forEach { entry ->
                arr.put(JSONObject().apply {
                    put("id", entry.id)
                    put("timestampMillis", entry.timestampMillis)
                    put("projectId", entry.projectId ?: "")
                    put("projectName", entry.projectName)
                    put("operationType", entry.operationType)
                    put("modelId", entry.modelId)
                    put("promptSummary", entry.promptSummary)
                    put("promptTokens", entry.promptTokens)
                    put("completionTokens", entry.completionTokens)
                    put("totalTokens", entry.totalTokens)
                    put("webSearchUsed", entry.webSearchUsed)
                    put("toolsUsed", JSONArray(entry.toolsUsed))
                    put("durationMs", entry.durationMs)
                    put("success", entry.success)
                    put("errorMessage", entry.errorMessage)
                })
            }
            logsFile.parentFile?.mkdirs()
            logsFile.writeText(arr.toString())
        }
    }

    companion object {
        private const val PREFS_NAME = "omnidroid_ai_usage_prefs"
        private const val KEY_MONTH = "usage_month_key"
        private const val KEY_PROMPT_TOKENS = "usage_prompt_tokens"
        private const val KEY_COMPLETION_TOKENS = "usage_completion_tokens"
        private const val KEY_TOTAL_TOKENS = "usage_total_tokens"
        private const val KEY_REQUESTS_COUNT = "usage_requests_count"
        private const val KEY_LAST_REQUEST_TOKENS = "usage_last_request_tokens"
        private const val MAX_LOGS = 250

        @Volatile
        private var instance: AiUsageTracker? = null

        fun getInstance(context: Context): AiUsageTracker {
            return instance ?: synchronized(this) {
                instance ?: AiUsageTracker(context.applicationContext).also { instance = it }
            }
        }
    }
}

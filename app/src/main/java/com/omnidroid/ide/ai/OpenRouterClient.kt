package com.omnidroid.ide.ai

import com.omnidroid.ide.network.IdeNetworkTrafficRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class OpenRouterToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String
)

data class OpenRouterMessagePayload(
    val role: String,
    val textContent: String = "",
    val attachments: List<AiAttachment> = emptyList(),
    val toolCalls: List<OpenRouterToolCall> = emptyList(),
    val toolCallId: String? = null,
    val toolName: String? = null
)

data class OpenRouterCompletionResult(
    val content: String,
    val modelUsed: String,
    val toolCalls: List<OpenRouterToolCall>,
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int
)

/**
 * Pure OkHttp client for OpenRouter API (free models, Auto routing, key usage, and tool-calling).
 * Zero Google/Gemini dependencies.
 */
class OpenRouterClient(
    private val httpClient: OkHttpClient = defaultClient()
) {

    suspend fun fetchKeyInfo(apiKey: String): Result<OpenRouterAccountStatus> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("مفتاح OpenRouter API فارغ."))
        }
        runCatching {
            val primaryReq = Request.Builder()
                .url("$BASE_URL/key")
                .header("Authorization", "Bearer $cleanKey")
                .header("HTTP-Referer", APP_REFERER)
                .header("X-Title", APP_TITLE)
                .get()
                .build()
            var responseBody = executeText(primaryReq, redactAuth = true)
            if (responseBody.first == 404) {
                val fallbackReq = Request.Builder()
                    .url("$BASE_URL/auth/key")
                    .header("Authorization", "Bearer $cleanKey")
                    .header("HTTP-Referer", APP_REFERER)
                    .header("X-Title", APP_TITLE)
                    .get()
                    .build()
                responseBody = executeText(fallbackReq, redactAuth = true)
            }
            val (code, body) = responseBody
            if (code !in 200..299) {
                val errMsg = parseOpenRouterError(body, code)
                throw IllegalStateException(errMsg)
            }
            parseKeyInfoJson(body)
        }
    }

    suspend fun fetchFreeModels(apiKey: String? = null): Result<List<OpenRouterModelInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Request.Builder()
                .url("$BASE_URL/models")
                .header("HTTP-Referer", APP_REFERER)
                .header("X-Title", APP_TITLE)
                .get()
            if (!apiKey.isNullOrBlank()) {
                builder.header("Authorization", "Bearer ${apiKey.trim()}")
            }
            val (code, body) = executeText(builder.build(), redactAuth = true)
            if (code !in 200..299) {
                throw IllegalStateException(parseOpenRouterError(body, code))
            }
            parseFreeModelsJson(body)
        }
    }

    suspend fun chatCompletion(
        apiKey: String,
        modelId: String,
        messages: List<OpenRouterMessagePayload>,
        toolsSchema: JSONArray?,
        maxTokens: Int,
        temperature: Float
    ): Result<OpenRouterCompletionResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("يرجى إدخال وربط مفتاح OpenRouter API من الإعدادات أولاً."))
        }
        val effectiveModel = modelId.trim().ifBlank { OpenRouterCatalog.AUTO_FREE_MODEL_ID }
        if (effectiveModel.startsWith("google/", ignoreCase = true) || effectiveModel.contains("gemini", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("تم تعطيل نماذج Google/Gemini؛ يرجى اختيار وضع Auto أو نموذج مجاني آخر."))
        }

        runCatching {
            val payload = buildChatRequestBody(
                modelId = effectiveModel,
                messages = messages,
                toolsSchema = toolsSchema,
                maxTokens = maxTokens.coerceIn(128, 16384),
                temperature = temperature.coerceIn(0f, 1.5f)
            )
            val req = Request.Builder()
                .url("$BASE_URL/chat/completions")
                .header("Authorization", "Bearer $cleanKey")
                .header("HTTP-Referer", APP_REFERER)
                .header("X-Title", APP_TITLE)
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            var (code, body) = executeText(req, redactAuth = true)

            // Some free OpenRouter models don't support native `tools` parameter; retry once without tools
            if (toolsSchema != null && toolsSchema.length() > 0 && (code == 400 || code == 404 || code == 422)) {
                val lowered = body.lowercase()
                if (lowered.contains("tool") || lowered.contains("function") || lowered.contains("not supported") || lowered.contains("provider returned error")) {
                    val fallbackPayload = buildChatRequestBody(
                        modelId = effectiveModel,
                        messages = messages,
                        toolsSchema = null,
                        maxTokens = maxTokens.coerceIn(128, 16384),
                        temperature = temperature.coerceIn(0f, 1.5f)
                    )
                    val fallbackReq = Request.Builder()
                        .url("$BASE_URL/chat/completions")
                        .header("Authorization", "Bearer $cleanKey")
                        .header("HTTP-Referer", APP_REFERER)
                        .header("X-Title", APP_TITLE)
                        .header("Content-Type", "application/json")
                        .post(fallbackPayload.toString().toRequestBody(JSON_MEDIA))
                        .build()
                    val retryRes = executeText(fallbackReq, redactAuth = true)
                    code = retryRes.first
                    body = retryRes.second
                }
            }

            if (code !in 200..299) {
                throw IllegalStateException(parseOpenRouterError(body, code))
            }
            parseChatCompletionResponse(body, effectiveModel)
        }
    }

    private fun buildChatRequestBody(
        modelId: String,
        messages: List<OpenRouterMessagePayload>,
        toolsSchema: JSONArray?,
        maxTokens: Int,
        temperature: Float
    ): JSONObject {
        val msgArray = JSONArray()
        messages.forEach { msg ->
            val obj = JSONObject()
            obj.put("role", msg.role)

            if (msg.role == "tool") {
                obj.put("tool_call_id", msg.toolCallId ?: "tool_call")
                if (!msg.toolName.isNullOrBlank()) {
                    obj.put("name", msg.toolName)
                }
                obj.put("content", msg.textContent)
            } else if (msg.attachments.any { it.kind == AiAttachmentKind.IMAGE && it.base64DataUrl.isNotBlank() }) {
                val parts = JSONArray()
                val textBody = buildString {
                    append(msg.textContent)
                    msg.attachments.filter { it.kind == AiAttachmentKind.TEXT_FILE && it.textContent.isNotBlank() }.forEach { att ->
                        appendLine()
                        appendLine("[Attached File: ${att.displayName}]")
                        appendLine("```")
                        appendLine(att.textContent.take(12000))
                        appendLine("```")
                    }
                }.trim()
                if (textBody.isNotBlank()) {
                    parts.put(JSONObject().apply {
                        put("type", "text")
                        put("text", textBody)
                    })
                }
                msg.attachments.filter { it.kind == AiAttachmentKind.IMAGE && it.base64DataUrl.isNotBlank() }.forEach { img ->
                    parts.put(JSONObject().apply {
                        put("type", "image_url")
                        put("image_url", JSONObject().put("url", img.base64DataUrl))
                    })
                }
                obj.put("content", parts)
            } else {
                val textBody = buildString {
                    append(msg.textContent)
                    msg.attachments.filter { it.kind == AiAttachmentKind.TEXT_FILE && it.textContent.isNotBlank() }.forEach { att ->
                        appendLine()
                        appendLine("[Attached File: ${att.displayName}]")
                        appendLine("```")
                        appendLine(att.textContent.take(12000))
                        appendLine("```")
                    }
                }.trim()
                obj.put("content", textBody)
            }

            if (msg.toolCalls.isNotEmpty()) {
                val tcArr = JSONArray()
                msg.toolCalls.forEach { tc ->
                    tcArr.put(JSONObject().apply {
                        put("id", tc.id)
                        put("type", "function")
                        put("function", JSONObject().apply {
                            put("name", tc.name)
                            put("arguments", tc.argumentsJson)
                        })
                    })
                }
                obj.put("tool_calls", tcArr)
            }
            msgArray.put(obj)
        }

        return JSONObject().apply {
            put("model", modelId)
            put("messages", msgArray)
            put("max_tokens", maxTokens)
            put("temperature", temperature.toDouble())
            if (toolsSchema != null && toolsSchema.length() > 0) {
                put("tools", toolsSchema)
                put("tool_choice", "auto")
            }
        }
    }

    private fun executeText(request: Request, redactAuth: Boolean): Pair<Int, String> {
        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            return response.code to rawBody
        }
    }

    companion object {
        const val BASE_URL = "https://openrouter.ai/api/v1"
        private const val APP_REFERER = "https://omnidroid.studio"
        private const val APP_TITLE = "OmniDroid Studio"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = IdeNetworkTrafficRecorder.client.newBuilder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        fun parseKeyInfoJson(rawJson: String): OpenRouterAccountStatus {
            val root = JSONObject(rawJson)
            val data = root.optJSONObject("data") ?: root
            val rateObj = data.optJSONObject("rate_limit")
            return OpenRouterAccountStatus(
                isConnected = true,
                label = data.optString("label", "OpenRouter Key").ifBlank { "OpenRouter Key" },
                isFreeTier = data.optBoolean("is_free_tier", true),
                usageUsd = data.optDouble("usage", 0.0),
                usageDailyUsd = data.optDouble("usage_daily", 0.0),
                usageWeeklyUsd = data.optDouble("usage_weekly", 0.0),
                usageMonthlyUsd = data.optDouble("usage_monthly", data.optDouble("usage", 0.0)),
                limitUsd = if (data.isNull("limit")) null else data.optDouble("limit"),
                limitRemainingUsd = if (data.isNull("limit_remaining")) null else data.optDouble("limit_remaining"),
                rateLimitRequests = rateObj?.let { if (it.isNull("requests")) null else it.optInt("requests") },
                rateLimitInterval = rateObj?.optString("interval", "") ?: "",
                lastSyncedMillis = System.currentTimeMillis(),
                syncError = null
            )
        }

        fun parseFreeModelsJson(rawJson: String): List<OpenRouterModelInfo> {
            val root = JSONObject(rawJson)
            val data = root.optJSONArray("data") ?: return OpenRouterCatalog.FALLBACK_FREE_MODELS
            val freeList = mutableListOf<OpenRouterModelInfo>()
            freeList.add(OpenRouterCatalog.AUTO_MODEL)

            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val id = item.optString("id", "").trim()
                if (id.isBlank()) continue
                // Strictly exclude ALL Google / Gemini models per user mandate
                if (id.startsWith("google/", ignoreCase = true) || id.contains("gemini", ignoreCase = true)) {
                    continue
                }
                if (id == OpenRouterCatalog.AUTO_FREE_MODEL_ID || id == "openrouter/auto") {
                    continue
                }
                val pricing = item.optJSONObject("pricing")
                val promptPrice = pricing?.optString("prompt", "")?.toDoubleOrNull() ?: -1.0
                val completionPrice = pricing?.optString("completion", "")?.toDoubleOrNull() ?: -1.0
                val isFree = id.endsWith(":free", ignoreCase = true) ||
                    (promptPrice == 0.0 && completionPrice == 0.0)
                if (!isFree) continue

                val arch = item.optJSONObject("architecture")
                val inputModalities = arch?.optJSONArray("input_modalities")
                var supportsVision = false
                if (inputModalities != null) {
                    for (m in 0 until inputModalities.length()) {
                        if (inputModalities.optString(m).equals("image", ignoreCase = true)) {
                            supportsVision = true
                        }
                    }
                }
                val supportedParams = item.optJSONArray("supported_parameters")
                var supportsTools = false
                if (supportedParams != null) {
                    for (p in 0 until supportedParams.length()) {
                        if (supportedParams.optString(p).equals("tools", ignoreCase = true)) {
                            supportsTools = true
                        }
                    }
                }
                freeList.add(
                    OpenRouterModelInfo(
                        id = id,
                        name = item.optString("name", id).ifBlank { id },
                        contextLength = item.optInt("context_length", 32768).coerceAtLeast(4096),
                        supportsVision = supportsVision,
                        supportsTools = supportsTools,
                        isAuto = false,
                        description = item.optString("description", "").take(140)
                    )
                )
            }
            return if (freeList.size > 1) freeList else OpenRouterCatalog.FALLBACK_FREE_MODELS
        }

        fun parseChatCompletionResponse(rawJson: String, fallbackModel: String): OpenRouterCompletionResult {
            val root = JSONObject(rawJson)
            if (root.has("error")) {
                throw IllegalStateException(parseOpenRouterError(rawJson, 400))
            }
            val modelUsed = root.optString("model", fallbackModel).ifBlank { fallbackModel }
            val choices = root.optJSONArray("choices")
            val firstChoice = choices?.optJSONObject(0)
                ?: throw IllegalStateException("أعاد OpenRouter استجابة بدون خيارات.")
            val message = firstChoice.optJSONObject("message")
                ?: throw IllegalStateException("استجابة OpenRouter لا تحتوي على رسالة.")

            val rawContent = when (val c = message.opt("content")) {
                is String -> c
                is JSONArray -> buildString {
                    for (i in 0 until c.length()) {
                        val part = c.optJSONObject(i) ?: continue
                        if (part.optString("type") == "text") {
                            append(part.optString("text", ""))
                        }
                    }
                }
                else -> ""
            }

            val parsedCalls = mutableListOf<OpenRouterToolCall>()
            val toolCallsArr = message.optJSONArray("tool_calls")
            if (toolCallsArr != null) {
                for (i in 0 until toolCallsArr.length()) {
                    val tcObj = toolCallsArr.optJSONObject(i) ?: continue
                    val fnObj = tcObj.optJSONObject("function") ?: continue
                    val name = fnObj.optString("name", "").trim()
                    if (name.isBlank()) continue
                    val args = fnObj.optString("arguments", "{}").ifBlank { "{}" }
                    parsedCalls.add(
                        OpenRouterToolCall(
                            id = tcObj.optString("id", "tc_$i"),
                            name = name,
                            argumentsJson = args
                        )
                    )
                }
            }

            // Fallback tool block parser for free models that emit <tool_call>{...}</tool_call>
            var cleanedContent = rawContent.trim()
            if (parsedCalls.isEmpty() && cleanedContent.contains("<tool_call>")) {
                val regex = Regex("""<tool_call>\s*(\{[\s\S]*?\})\s*</tool_call>""")
                regex.findAll(cleanedContent).forEachIndexed { idx, match ->
                    runCatching {
                        val obj = JSONObject(match.groupValues[1])
                        val fnName = obj.optString("name", obj.optString("tool", "")).trim()
                        val argsVal = obj.opt("arguments") ?: obj.opt("args") ?: JSONObject()
                        val argsStr = if (argsVal is JSONObject) argsVal.toString() else argsVal.toString()
                        if (fnName.isNotBlank()) {
                            parsedCalls.add(OpenRouterToolCall("tc_fallback_$idx", fnName, argsStr))
                        }
                    }
                }
                cleanedContent = regex.replace(cleanedContent, "").trim()
            }

            val usageObj = root.optJSONObject("usage")
            val promptTokens = usageObj?.optInt("prompt_tokens", 0) ?: 0
            val completionTokens = usageObj?.optInt("completion_tokens", 0) ?: 0
            val totalTokens = usageObj?.optInt("total_tokens", promptTokens + completionTokens)
                ?: (promptTokens + completionTokens)

            return OpenRouterCompletionResult(
                content = cleanedContent,
                modelUsed = modelUsed,
                toolCalls = parsedCalls,
                promptTokens = promptTokens,
                completionTokens = completionTokens,
                totalTokens = totalTokens
            )
        }

        private fun parseOpenRouterError(rawBody: String, statusCode: Int): String {
            return runCatching {
                val errObj = JSONObject(rawBody).optJSONObject("error")
                val msg = errObj?.optString("message", "").orEmpty()
                if (msg.isNotBlank()) "OpenRouter ($statusCode): $msg" else "خطأ من OpenRouter (HTTP $statusCode)"
            }.getOrElse {
                "تعذر الاتصال بـ OpenRouter (HTTP $statusCode)"
            }
        }
    }
}

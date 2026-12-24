package com.omnidroid.ide.ai

import android.content.Context
import android.util.Log
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.IdeFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AiCodeAssistant"

/**
 * Full-featured OpenRouter AI Agent & Code Assistant.
 * Zero Google/Gemini dependencies. Supports OpenRouter Auto + Free Models,
 * built-in & custom Skills, duckduckgo/WebView search, multi-session chat history,
 * permission-gated IDE tool execution, real token tracking, and operation audit logs.
 */
class AiCodeAssistant(context: Context? = null) {

    private val appContext: Context? = context?.applicationContext
    private val keyStorage: OpenRouterKeyStorage? = appContext?.let { OpenRouterKeyStorage.getInstance(it) }
    private val usageTracker: AiUsageTracker? = appContext?.let { AiUsageTracker.getInstance(it) }
    private val skillsRepo: AiSkillsRepository? = appContext?.let { AiSkillsRepository.getInstance(it) }
    private val sessionStore: AiChatSessionStore? = appContext?.let { AiChatSessionStore.getInstance(it) }
    private val settingsManager: SettingsManager? = appContext?.let { SettingsManager.getInstance(it) }
    private val webSearchEngine = AiWebSearchEngine(appContext)
    private val openRouterClient = OpenRouterClient()

    private val _uiState = MutableStateFlow<AiAssistantUiState>(AiAssistantUiState.Idle)
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _freeModels = MutableStateFlow(OpenRouterCatalog.FALLBACK_FREE_MODELS)
    val freeModels: StateFlow<List<OpenRouterModelInfo>> = _freeModels.asStateFlow()

    private val _isRefreshingModels = MutableStateFlow(false)
    val isRefreshingModels: StateFlow<Boolean> = _isRefreshingModels.asStateFlow()

    private val _selectedModelId = MutableStateFlow(
        settingsManager?.settings?.value?.aiSelectedModelId ?: OpenRouterCatalog.AUTO_FREE_MODEL_ID
    )
    val selectedModelId: StateFlow<String> = _selectedModelId.asStateFlow()

    val apiKey: StateFlow<String?> = keyStorage?.apiKey ?: MutableStateFlow(null)
    val accountStatus: StateFlow<OpenRouterAccountStatus> =
        keyStorage?.accountStatus ?: MutableStateFlow(OpenRouterAccountStatus())
    val usageSnapshot: StateFlow<AiMonthlyUsageSnapshot> =
        usageTracker?.usage ?: MutableStateFlow(AiMonthlyUsageSnapshot("", 0L, 0L, 0L, 0, 0))
    val operationLogs: StateFlow<List<AiOperationLogEntry>> =
        usageTracker?.logs ?: MutableStateFlow(emptyList())
    val skills: StateFlow<List<AiSkill>> =
        skillsRepo?.skills ?: MutableStateFlow(AiSkillsRepository.defaultBuiltInSkills())
    val sessions: StateFlow<List<AiChatSession>> =
        sessionStore?.sessions ?: MutableStateFlow(emptyList())
    val activeSessionId: StateFlow<String?> =
        sessionStore?.activeSessionId ?: MutableStateFlow(null)

    fun selectModel(modelId: String) {
        val clean = modelId.trim().ifBlank { OpenRouterCatalog.AUTO_FREE_MODEL_ID }
        if (clean.startsWith("google/", ignoreCase = true) || clean.contains("gemini", ignoreCase = true)) {
            return
        }
        _selectedModelId.value = clean
        settingsManager?.updateSettings { s ->
            s.copy(
                aiSelectedModelId = clean,
                aiAutoRoutingMode = (clean == OpenRouterCatalog.AUTO_FREE_MODEL_ID)
            )
        }
    }

    fun selectPermissionMode(mode: AiPermissionMode) {
        settingsManager?.updateSettings { s -> s.copy(aiPermissionMode = mode.key) }
    }

    fun toggleSkill(skillId: String, enabled: Boolean? = null) {
        skillsRepo?.toggleSkill(skillId, enabled)
    }

    fun ensureProjectSession(projectId: String?, projectName: String): AiChatSession? {
        return sessionStore?.ensureSessionForProject(projectId, projectName)
    }

    fun createNewSession(projectId: String?, projectName: String): AiChatSession? {
        return sessionStore?.createNewSession(projectId, projectName)
    }

    fun selectSession(sessionId: String) {
        sessionStore?.selectSession(sessionId)
    }

    fun renameSession(sessionId: String, title: String) {
        sessionStore?.renameSession(sessionId, title, markAutoTitled = false)
    }

    fun deleteSession(sessionId: String, fallbackProjectId: String?, fallbackProjectName: String) {
        sessionStore?.deleteSession(sessionId, fallbackProjectId, fallbackProjectName)
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    suspend fun saveAndVerifyApiKey(rawKey: String): Result<OpenRouterAccountStatus> {
        val storage = keyStorage ?: return Result.failure(IllegalStateException("التخزين غير مهيأ"))
        val clean = rawKey.trim()
        if (clean.isBlank()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال مفتاح OpenRouter API صالح."))
        }
        storage.saveApiKey(clean)
        val infoRes = openRouterClient.fetchKeyInfo(clean)
        infoRes.onSuccess { status ->
            storage.saveAccountStatus(status)
            refreshFreeModelsOnly()
        }.onFailure { err ->
            storage.saveAccountStatus(
                OpenRouterAccountStatus(
                    isConnected = true,
                    label = "OpenRouter Key (مخزن مشفراً)",
                    lastSyncedMillis = System.currentTimeMillis(),
                    syncError = err.localizedMessage
                )
            )
        }
        return infoRes
    }

    fun disconnectApiKey() {
        keyStorage?.clearApiKey()
    }

    @Volatile
    private var lastModelsSyncAtMs: Long = 0L

    @Volatile
    private var lastKeySyncAtMs: Long = 0L

    @Volatile
    private var lastSyncedKeyHash: Int = 0

    suspend fun refreshOpenRouterData(force: Boolean = false): Result<Unit> {
        val key = keyStorage?.currentKey()
        val now = System.currentTimeMillis()
        val keyHash = key?.hashCode() ?: 0
        val modelsFresh = !force &&
            (now - lastModelsSyncAtMs) < MODELS_CACHE_TTL_MS &&
            _freeModels.value.size > OpenRouterCatalog.FALLBACK_FREE_MODELS.size
        val keyFresh = !force &&
            keyHash == lastSyncedKeyHash &&
            (now - lastKeySyncAtMs) < KEY_CACHE_TTL_MS &&
            accountStatus.value.lastSyncedMillis > 0L

        if (modelsFresh && (key.isNullOrBlank() || keyFresh)) {
            return Result.success(Unit)
        }

        _isRefreshingModels.value = true
        return try {
            if (!modelsFresh) {
                val modelsRes = openRouterClient.fetchFreeModels(key)
                modelsRes.onSuccess { models ->
                    if (models.isNotEmpty()) {
                        _freeModels.value = models
                        lastModelsSyncAtMs = System.currentTimeMillis()
                    }
                }
            }
            if (!key.isNullOrBlank() && !keyFresh) {
                val keyRes = openRouterClient.fetchKeyInfo(key)
                keyRes.onSuccess { status ->
                    keyStorage?.saveAccountStatus(status)
                    lastKeySyncAtMs = System.currentTimeMillis()
                    lastSyncedKeyHash = keyHash
                }.onFailure { err ->
                    val prev = accountStatus.value
                    keyStorage?.saveAccountStatus(
                        prev.copy(
                            isConnected = true,
                            lastSyncedMillis = System.currentTimeMillis(),
                            syncError = err.localizedMessage
                        )
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isRefreshingModels.value = false
        }
    }

    private suspend fun refreshFreeModelsOnly() {
        _isRefreshingModels.value = true
        try {
            openRouterClient.fetchFreeModels(keyStorage?.currentKey()).onSuccess { models ->
                if (models.isNotEmpty()) {
                    _freeModels.value = models
                    lastModelsSyncAtMs = System.currentTimeMillis()
                }
            }
        } finally {
            _isRefreshingModels.value = false
        }
    }

    suspend fun analyzeBuildFailure(
        bridge: AiAgentIdeBridge,
        buildErrorLog: String?
    ) {
        val project = bridge.currentProject
        val active = bridge.activeFile
        val prompt = buildString {
            appendLine("قم بتحليل أخطاء البناء والتشخيصات الحالية في المشروع واقترح أو طبّق الإصلاح المناسب بدقة.")
            if (project != null) {
                appendLine("المشروع: ${project.name} (${project.packageName}, ${project.type.displayName})")
            }
            if (active != null) {
                appendLine("الملف المفتوح حالياً: ${active.path}")
            }
            if (!buildErrorLog.isNullOrBlank()) {
                appendLine("\nسجل أخطاء البناء الأخير:")
                appendLine(buildErrorLog.take(4000))
            }
            val diags = bridge.diagnostics
            if (diags.isNotEmpty()) {
                appendLine("\nالمشاكل والتشخيصات الحالية (${diags.size}):")
                diags.take(15).forEach { d ->
                    appendLine("- [${d.severity}] ${d.file}:${d.line} -> ${d.message}")
                }
            }
        }
        sendAgentMessage(
            userPrompt = prompt,
            attachments = emptyList(),
            webSearchEnabled = false,
            operationType = "تحليل وإصلاح البناء",
            bridge = bridge
        )
    }

    suspend fun explainSelectedFile(
        file: IdeFile,
        bridge: AiAgentIdeBridge
    ) {
        val prompt = buildString {
            appendLine("اشرح الملف `${file.path}` بالكامل باللغة العربية مع ذكر دوره المعماري في المشروع، وأهم الدوال/الكلاسات فيه، وأي ملاحظات أو تحسينات مقترحة.")
            appendLine("```${file.language.name.lowercase()}")
            appendLine(file.content.take(10_000))
            appendLine("```")
        }
        sendAgentMessage(
            userPrompt = prompt,
            attachments = emptyList(),
            webSearchEnabled = false,
            operationType = "شرح الملف: ${file.name}",
            bridge = bridge
        )
    }

    suspend fun sendAgentMessage(
        userPrompt: String,
        attachments: List<AiAttachment>,
        webSearchEnabled: Boolean,
        operationType: String = "محادثة الوكيل",
        bridge: AiAgentIdeBridge
    ) {
        val proj = bridge.currentProject
        val session = ensureProjectSession(proj?.id, proj?.name ?: "Workspace")
        val cleanPrompt = userPrompt.trim()
        if (cleanPrompt.isBlank() && attachments.isEmpty()) return

        val key = keyStorage?.currentKey()
        if (key.isNullOrBlank()) {
            _uiState.value = AiAssistantUiState.Error("لم يتم ربط مفتاح OpenRouter API بعد. أدخل المفتاح من صفحة الإعدادات أو عبر بطاقة الربط في الأعلى.")
            return
        }

        val currentSettings = settingsManager?.settings?.value
        val modelId = _selectedModelId.value.ifBlank {
            currentSettings?.aiSelectedModelId ?: OpenRouterCatalog.AUTO_FREE_MODEL_ID
        }
        val maxTokens = (currentSettings?.aiMaxTokensPerResponse ?: 2048).coerceIn(256, 16384)
        val temperature = (currentSettings?.aiTemperature ?: 0.3f).coerceIn(0f, 1.5f)
        val permissionMode = AiPermissionMode.fromKey(currentSettings?.aiPermissionMode)

        // Append user message immediately to chat history
        val userMessage = AiChatMessage(
            role = AiMessageRole.USER,
            content = cleanPrompt,
            attachments = attachments,
            webSearchUsed = webSearchEnabled
        )
        if (session != null) {
            sessionStore?.appendMessage(session.id, userMessage)
        }

        _isBusy.value = true
        _statusBanner.value = "جاري الاتصال بـ OpenRouter..."
        _uiState.value = AiAssistantUiState.Loading("جاري التفكير والتنفيذ عبر $modelId...")

        val startedMs = System.currentTimeMillis()
        val executedTools = mutableListOf<AiAgentToolExecution>()
        val proposedActions = mutableListOf<AiProposedAction>()
        var totalPromptTokens = 0
        var totalCompletionTokens = 0
        var finalModelUsed = modelId
        var didWebSearch = webSearchEnabled

        try {
            var webContext = ""
            if (webSearchEnabled && cleanPrompt.isNotBlank()) {
                _statusBanner.value = "جاري البحث في الويب..."
                val searchRes = webSearchEngine.searchWeb(cleanPrompt, maxResults = 4)
                searchRes.onSuccess { hits ->
                    if (hits.isNotEmpty()) {
                        didWebSearch = true
                        executedTools.add(AiAgentToolExecution("search_web", "بحث في الويب: ${hits.size} نتائج"))
                        webContext = buildString {
                            appendLine("=== WEB SEARCH RESULTS FOR USER QUERY ===")
                            hits.forEachIndexed { idx, h ->
                                appendLine("${idx + 1}. ${h.title}")
                                appendLine("   URL: ${h.url}")
                                appendLine("   Snippet: ${h.snippet}")
                            }
                        }
                    }
                }.onFailure { err ->
                    executedTools.add(AiAgentToolExecution("search_web", "فشل بحث الويب: ${err.message}", succeeded = false))
                }
            }

            val conversationPayloads = mutableListOf<OpenRouterMessagePayload>()
            conversationPayloads.add(
                OpenRouterMessagePayload(
                    role = "system",
                    textContent = buildAgentSystemPrompt(
                        bridge = bridge,
                        customSystemPrompt = currentSettings?.aiSystemPrompt.orEmpty(),
                        permissionMode = permissionMode,
                        webContext = webContext
                    )
                )
            )

            // Include recent prior messages from active session for conversational memory
            val latestSession = session?.let { s ->
                sessionStore?.sessions?.value?.find { it.id == s.id } ?: s
            }
            val historyMsgs = latestSession?.messages?.takeLast(12).orEmpty()
            historyMsgs.forEach { msg ->
                when (msg.role) {
                    AiMessageRole.USER -> conversationPayloads.add(
                        OpenRouterMessagePayload(
                            role = "user",
                            textContent = msg.content,
                            attachments = msg.attachments
                        )
                    )
                    AiMessageRole.ASSISTANT -> if (msg.content.isNotBlank()) {
                        conversationPayloads.add(
                            OpenRouterMessagePayload(
                                role = "assistant",
                                textContent = msg.content
                            )
                        )
                    }
                }
            }

            val useNativeTools = _freeModels.value.find { it.id == modelId }?.supportsTools != false
            var finalAssistantText = ""

            for (step in 0 until MAX_AGENT_STEPS) {
                val res = openRouterClient.chatCompletion(
                    apiKey = key,
                    modelId = modelId,
                    messages = conversationPayloads,
                    toolsSchema = if (useNativeTools) AGENT_TOOLS_SCHEMA else null,
                    maxTokens = maxTokens,
                    temperature = temperature
                ).getOrThrow()

                finalModelUsed = res.modelUsed.ifBlank { modelId }
                totalPromptTokens += res.promptTokens
                totalCompletionTokens += res.completionTokens

                if (res.toolCalls.isEmpty()) {
                    finalAssistantText = res.content.ifBlank {
                        if (proposedActions.isNotEmpty()) {
                            "تم تحليل الطلب وإعداد الإجراءات المقترحة أدناه للمراجعة."
                        } else if (executedTools.isNotEmpty()) {
                            "تم تنفيذ الأدوات المطلوبة بنجاح."
                        } else {
                            "تمت معالجة الطلب."
                        }
                    }
                    break
                }

                // Assistant emitted tool calls
                conversationPayloads.add(
                    OpenRouterMessagePayload(
                        role = "assistant",
                        textContent = res.content,
                        toolCalls = res.toolCalls
                    )
                )

                for (tc in res.toolCalls) {
                    _statusBanner.value = "تنفيذ أداة الوكيل: ${tc.name}..."
                    val outcome = handleToolCall(
                        toolCall = tc,
                        permissionMode = permissionMode,
                        bridge = bridge
                    )
                    outcome.toolExecution?.let { executedTools.add(it) }
                    outcome.proposedAction?.let { proposedActions.add(it) }

                    conversationPayloads.add(
                        OpenRouterMessagePayload(
                            role = "tool",
                            textContent = outcome.toolResultForModel,
                            toolCallId = tc.id,
                            toolName = tc.name
                        )
                    )
                }

                // If queued for approval, make one final pass so model summarizes what is awaiting approval, or break if last step
                if (step == MAX_AGENT_STEPS - 1) {
                    finalAssistantText = res.content.ifBlank {
                        "أتم الوكيل خطوات الفحص وإعداد التعديلات المقترحة."
                    }
                }
            }

            val totalTokens = (totalPromptTokens + totalCompletionTokens).coerceAtLeast(1)
            val assistantMessage = AiChatMessage(
                role = AiMessageRole.ASSISTANT,
                content = finalAssistantText,
                toolExecutions = executedTools,
                proposedActions = proposedActions,
                modelUsed = finalModelUsed,
                promptTokens = totalPromptTokens,
                completionTokens = totalCompletionTokens,
                totalTokens = totalTokens,
                webSearchUsed = didWebSearch
            )

            if (session != null) {
                sessionStore?.appendMessage(session.id, assistantMessage)
                maybeAutoTitleSession(
                    session = session,
                    firstUserPrompt = cleanPrompt,
                    assistantReply = finalAssistantText,
                    apiKey = key,
                    modelId = modelId,
                    projectName = proj?.name ?: "Workspace"
                )
            }

            usageTracker?.recordOperation(
                AiOperationLogEntry(
                    projectId = proj?.id,
                    projectName = proj?.name ?: "Workspace",
                    operationType = operationType,
                    modelId = finalModelUsed,
                    promptSummary = cleanPrompt.take(120),
                    promptTokens = totalPromptTokens,
                    completionTokens = totalCompletionTokens,
                    totalTokens = totalTokens,
                    webSearchUsed = didWebSearch,
                    toolsUsed = executedTools.map { it.toolName }.distinct(),
                    durationMs = System.currentTimeMillis() - startedMs,
                    success = true
                )
            )

            // Refresh OpenRouter real key balance/usage silently
            runCatching {
                openRouterClient.fetchKeyInfo(key).onSuccess { keyStorage?.saveAccountStatus(it) }
            }

            _uiState.value = AiAssistantUiState.ExplanationReady(
                text = finalAssistantText,
                modelLabel = finalModelUsed
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "OpenRouter Agent request failed", e)
            val errMsg = e.localizedMessage ?: "تعذر الاتصال بـ OpenRouter."
            val errChatMsg = AiChatMessage(
                role = AiMessageRole.ASSISTANT,
                content = "تعذر إتمام الطلب: $errMsg",
                modelUsed = finalModelUsed,
                isError = true
            )
            if (session != null) {
                sessionStore?.appendMessage(session.id, errChatMsg)
            }
            usageTracker?.recordOperation(
                AiOperationLogEntry(
                    projectId = proj?.id,
                    projectName = proj?.name ?: "Workspace",
                    operationType = operationType,
                    modelId = finalModelUsed,
                    promptSummary = cleanPrompt.take(120),
                    promptTokens = totalPromptTokens,
                    completionTokens = totalCompletionTokens,
                    totalTokens = totalPromptTokens + totalCompletionTokens,
                    webSearchUsed = didWebSearch,
                    toolsUsed = executedTools.map { it.toolName }.distinct(),
                    durationMs = System.currentTimeMillis() - startedMs,
                    success = false,
                    errorMessage = errMsg
                )
            )
            _uiState.value = AiAssistantUiState.Error(errMsg)
        } finally {
            _isBusy.value = false
            _statusBanner.value = null
        }
    }

    fun approveProposedAction(
        sessionId: String,
        messageId: String,
        action: AiProposedAction,
        bridge: AiAgentIdeBridge
    ): Pair<Boolean, String> {
        val (ok, msg) = executeMutatingTool(action.toolName, action.argumentsJson, bridge)
        sessionStore?.updateProposedActionStatus(
            sessionId = sessionId,
            messageId = messageId,
            actionId = action.id,
            newStatus = if (ok) AiActionStatus.APPROVED else AiActionStatus.FAILED,
            resultMessage = msg
        )
        return ok to msg
    }

    fun rejectProposedAction(
        sessionId: String,
        messageId: String,
        action: AiProposedAction
    ) {
        sessionStore?.updateProposedActionStatus(
            sessionId = sessionId,
            messageId = messageId,
            actionId = action.id,
            newStatus = AiActionStatus.REJECTED,
            resultMessage = "تم رفض الإجراء من قبل المستخدم."
        )
    }

    private suspend fun maybeAutoTitleSession(
        session: AiChatSession,
        firstUserPrompt: String,
        assistantReply: String,
        apiKey: String,
        modelId: String,
        projectName: String
    ) {
        val currentSession = sessionStore?.sessions?.value?.find { it.id == session.id } ?: return
        if (currentSession.isAutoTitled || firstUserPrompt.isBlank()) return

        val titleRes = openRouterClient.chatCompletion(
            apiKey = apiKey,
            modelId = OpenRouterCatalog.AUTO_FREE_MODEL_ID,
            messages = listOf(
                OpenRouterMessagePayload(
                    role = "system",
                    textContent = "Generate a concise 3-5 word title in Arabic (preserving English technical identifiers) summarizing this developer chat. Output ONLY the title, no quotes or punctuation."
                ),
                OpenRouterMessagePayload(
                    role = "user",
                    textContent = "Project: $projectName\nUser: ${firstUserPrompt.take(280)}\nAssistant: ${assistantReply.take(200)}"
                )
            ),
            toolsSchema = null,
            maxTokens = 40,
            temperature = 0.2f
        )

        val generated = titleRes.getOrNull()?.content
            ?.lineSequence()?.firstOrNull()
            ?.trim()
            ?.trim('"', '\'', '.', '،', ':')
            ?.take(48)
            ?.takeIf { it.isNotBlank() }

        val finalTitle = generated ?: firstUserPrompt.replace("\n", " ").trim().take(36)
        sessionStore?.renameSession(session.id, finalTitle, markAutoTitled = true)

        val usage = titleRes.getOrNull()
        if (usage != null && usage.totalTokens > 0) {
            usageTracker?.recordOperation(
                AiOperationLogEntry(
                    projectId = session.projectId,
                    projectName = projectName,
                    operationType = "تسمية المحادثة تلقائياً",
                    modelId = usage.modelUsed.ifBlank { modelId },
                    promptSummary = finalTitle,
                    promptTokens = usage.promptTokens,
                    completionTokens = usage.completionTokens,
                    totalTokens = usage.totalTokens,
                    success = true
                )
            )
        }
    }

    private data class ToolCallOutcome(
        val toolResultForModel: String,
        val toolExecution: AiAgentToolExecution? = null,
        val proposedAction: AiProposedAction? = null
    )

    private suspend fun handleToolCall(
        toolCall: OpenRouterToolCall,
        permissionMode: AiPermissionMode,
        bridge: AiAgentIdeBridge
    ): ToolCallOutcome {
        val args = runCatching { JSONObject(toolCall.argumentsJson) }.getOrElse { JSONObject() }
        val name = toolCall.name.trim()

        // Read-only tools execute immediately regardless of permission mode
        return when (name) {
            "list_project_files" -> {
                val out = bridge.listProjectFiles(args.optString("filter", ""))
                ToolCallOutcome(out, AiAgentToolExecution(name, "عرض ملفات المشروع"))
            }
            "read_file" -> {
                val path = args.optString("filePath", "")
                val out = bridge.readFile(path)
                val ok = !out.startsWith("خطأ:")
                ToolCallOutcome(out, AiAgentToolExecution(name, "قراءة $path", ok))
            }
            "get_diagnostics" -> {
                val out = bridge.getDiagnosticsSummary()
                ToolCallOutcome(out, AiAgentToolExecution(name, "فحص أخطاء وتشخيصات الكود"))
            }
            "get_terminal_and_build_logs" -> {
                val out = bridge.getTerminalAndBuildLogs()
                ToolCallOutcome(out, AiAgentToolExecution(name, "قراءة سجلات الطرفية والبناء"))
            }
            "search_libraries" -> {
                val q = args.optString("query", "")
                val out = bridge.searchLibraries(q)
                ToolCallOutcome(out, AiAgentToolExecution(name, "فحص المكتبات ($q)"))
            }
            "list_resources" -> {
                val out = bridge.listResources()
                ToolCallOutcome(out, AiAgentToolExecution(name, "استعراض موارد res/"))
            }
            "get_appearance" -> {
                val out = bridge.getAppearanceInfo()
                ToolCallOutcome(out, AiAgentToolExecution(name, "قراءة إعدادات المظهر"))
            }
            "search_web" -> {
                val query = args.optString("query", "")
                val hits = webSearchEngine.searchWeb(query, maxResults = 5).getOrElse {
                    return ToolCallOutcome("فشل بحث الويب: ${it.message}", AiAgentToolExecution(name, "بحث ويب: $query", false))
                }
                val formatted = if (hits.isEmpty()) "لم يتم العثور على نتائج." else hits.joinToString("\n\n") {
                    "${it.title}\n${it.url}\n${it.snippet}"
                }
                ToolCallOutcome(formatted, AiAgentToolExecution(name, "بحث ويب: $query (${hits.size})"))
            }
            "fetch_web_page" -> {
                val url = args.optString("url", "")
                val txt = webSearchEngine.fetchUrlText(url).getOrElse {
                    return ToolCallOutcome("تعذر قراءة الصفحة: ${it.message}", AiAgentToolExecution(name, "فتح $url", false))
                }
                ToolCallOutcome(txt, AiAgentToolExecution(name, "قراءة صفحة ويب"))
            }
            else -> {
                // Mutating / Execution tools respect AiPermissionMode
                val isDestructiveOrHeavy = name in setOf("delete_file", "run_terminal_command", "trigger_build")
                val shouldExecuteImmediately = when (permissionMode) {
                    AiPermissionMode.FULL_AUTONOMOUS -> true
                    AiPermissionMode.AUTO_APPROVE_EDITS -> !isDestructiveOrHeavy
                    AiPermissionMode.ASK_APPROVAL -> false
                }

                if (shouldExecuteImmediately) {
                    val (ok, resultMsg) = executeMutatingTool(name, toolCall.argumentsJson, bridge)
                    ToolCallOutcome(
                        toolResultForModel = resultMsg,
                        toolExecution = AiAgentToolExecution(name, resultMsg, ok)
                    )
                } else {
                    val proposed = buildProposedAction(name, args)
                    ToolCallOutcome(
                        toolResultForModel = "Action queued for user approval in IDE UI (${proposed.title}). Do NOT assume it is applied until user clicks Approve.",
                        proposedAction = proposed
                    )
                }
            }
        }
    }

    private fun buildProposedAction(toolName: String, args: JSONObject): AiProposedAction {
        return when (toolName) {
            "edit_file" -> {
                val filePath = args.optString("filePath", "")
                val orig = args.optString("originalSnippet", "")
                val repl = args.optString("replacementSnippet", "")
                val rationale = args.optString("rationale", "تعديل الكود")
                AiProposedAction(
                    toolName = toolName,
                    title = "تعديل الملف: $filePath",
                    description = rationale,
                    argumentsJson = args.toString(),
                    codeEditPreview = AiCodeEdit(filePath, orig, repl, rationale)
                )
            }
            "create_or_overwrite_file" -> {
                val path = args.optString("path", "")
                val content = args.optString("content", "")
                AiProposedAction(
                    toolName = toolName,
                    title = "إنشاء / كتابة ملف: $path",
                    description = "كتابة ${content.lines().size} سطر في $path",
                    argumentsJson = args.toString(),
                    codeEditPreview = AiCodeEdit(path, "", content.take(2000), "محتوى الملف الجديد")
                )
            }
            "create_folder" -> AiProposedAction(
                toolName = toolName,
                title = "إنشاء مجلد: ${args.optString("folderPath")}",
                description = "إضافة مجلد جديد داخل شجرة المشروع",
                argumentsJson = args.toString()
            )
            "delete_file" -> AiProposedAction(
                toolName = toolName,
                title = "حذف ملف: ${args.optString("filePath")}",
                description = "إزالة الملف من المشروع نهائياً",
                argumentsJson = args.toString()
            )
            "add_library" -> AiProposedAction(
                toolName = toolName,
                title = "إضافة مكتبة: ${args.optString("coordinate")}",
                description = "حقن التبعية في build.gradle / pubspec.yaml",
                argumentsJson = args.toString()
            )
            "update_library_version" -> AiProposedAction(
                toolName = toolName,
                title = "تحديث مكتبة: ${args.optString("artifact")} → ${args.optString("newVersion")}",
                description = "ترقية إصدار المكتبة في المشروع",
                argumentsJson = args.toString()
            )
            "remove_library" -> AiProposedAction(
                toolName = toolName,
                title = "إزالة مكتبة: ${args.optString("artifact")}",
                description = "حذف التبعية من ملف البناء",
                argumentsJson = args.toString()
            )
            "upsert_string_resource" -> AiProposedAction(
                toolName = toolName,
                title = "إضافة/تحديث نص: @string/${args.optString("name")}",
                description = args.optString("value"),
                argumentsJson = args.toString()
            )
            "upsert_color_resource" -> AiProposedAction(
                toolName = toolName,
                title = "إضافة/تحديث لون: @color/${args.optString("name")}",
                description = args.optString("hexValue"),
                argumentsJson = args.toString()
            )
            "update_appearance" -> AiProposedAction(
                toolName = toolName,
                title = "تخصيص مظهر التطبيق والثيم",
                description = args.toString(),
                argumentsJson = args.toString()
            )
            "run_terminal_command" -> AiProposedAction(
                toolName = toolName,
                title = "تشغيل أمر في الطرفية: ${args.optString("command")}",
                description = "تنفيذ الأمر داخل OmniDroid Toolchain Shell",
                argumentsJson = args.toString()
            )
            "trigger_build" -> AiProposedAction(
                toolName = toolName,
                title = "تشغيل بناء المشروع (${args.optString("buildType", "DEBUG_APK")})",
                description = "بدء التجميع وبناء حزمة التطبيق",
                argumentsJson = args.toString()
            )
            else -> AiProposedAction(
                toolName = toolName,
                title = "تنفيذ أداة: $toolName",
                description = args.toString(),
                argumentsJson = args.toString()
            )
        }
    }

    private fun executeMutatingTool(
        toolName: String,
        argumentsJson: String,
        bridge: AiAgentIdeBridge
    ): Pair<Boolean, String> {
        val args = runCatching { JSONObject(argumentsJson) }.getOrElse { JSONObject() }
        return when (toolName) {
            "edit_file" -> bridge.editFile(
                AiCodeEdit(
                    filePath = args.optString("filePath", ""),
                    originalSnippet = args.optString("originalSnippet", ""),
                    replacementSnippet = args.optString("replacementSnippet", ""),
                    rationale = args.optString("rationale", "")
                )
            )
            "create_or_overwrite_file" -> bridge.createOrOverwriteFile(
                path = args.optString("path", ""),
                content = args.optString("content", "")
            )
            "create_folder" -> bridge.createFolder(args.optString("folderPath", ""))
            "delete_file" -> bridge.deleteFile(args.optString("filePath", ""))
            "add_library" -> bridge.addLibrary(args.optString("coordinate", ""))
            "update_library_version" -> bridge.updateLibraryVersion(
                artifact = args.optString("artifact", ""),
                newVersion = args.optString("newVersion", "")
            )
            "remove_library" -> bridge.removeLibrary(args.optString("artifact", ""))
            "upsert_string_resource" -> bridge.upsertStringResource(
                name = args.optString("name", ""),
                value = args.optString("value", "")
            )
            "upsert_color_resource" -> bridge.upsertColorResource(
                name = args.optString("name", ""),
                hexValue = args.optString("hexValue", "")
            )
            "update_appearance" -> bridge.updateAppearance(
                themeMode = args.optString("themeMode", "").takeIf { it.isNotBlank() },
                accentColor = args.optString("accentColor", "").takeIf { it.isNotBlank() },
                customAccentHex = if (args.has("customAccentHex")) args.optString("customAccentHex") else null,
                customBgHex = if (args.has("customBgHex")) args.optString("customBgHex") else null,
                editorColorScheme = args.optString("editorColorScheme", "").takeIf { it.isNotBlank() },
                editorFontSize = if (args.has("editorFontSize")) args.optInt("editorFontSize") else null
            )
            "run_terminal_command" -> bridge.runTerminalCommand(args.optString("command", ""))
            "trigger_build" -> {
                val rawType = args.optString("buildType", "DEBUG_APK").uppercase()
                val buildType = when {
                    rawType.contains("RELEASE") -> BuildType.RELEASE_APK
                    rawType.contains("AAB") || rawType.contains("BUNDLE") -> BuildType.AAB_BUNDLE
                    else -> BuildType.DEBUG_APK
                }
                bridge.triggerBuild(buildType)
            }
            else -> false to "أداة غير معروفة: $toolName"
        }
    }

    private fun buildAgentSystemPrompt(
        bridge: AiAgentIdeBridge,
        customSystemPrompt: String,
        permissionMode: AiPermissionMode,
        webContext: String
    ): String = buildString {
        appendLine("You are OmniDroid AI Coding Agent inside OmniDroid Studio (Android Kotlin/Java/Flutter mobile IDE).")
        appendLine("Respond clearly in Arabic while preserving all code, symbols, file paths, and identifiers in English.")
        appendLine("Current permission mode: ${permissionMode.key} (${permissionMode.arabicTitle}).")
        bridge.currentProject?.let { p ->
            appendLine("Active Project: ${p.name} | package=${p.packageName} | type=${p.type.displayName} | minSdk=${p.minSdk} | targetSdk=${p.targetSdk}")
        }
        bridge.activeFile?.let { f ->
            appendLine("Active Open File: ${f.path} (${f.language.name})")
        }
        appendLine("Total Project Files: ${bridge.currentFiles.size} | Current Active File Diagnostics: ${bridge.diagnostics.size}")

        val skillsBlock = skillsRepo?.buildActiveSkillsSystemBlock().orEmpty()
        if (skillsBlock.isNotBlank()) {
            appendLine()
            appendLine(skillsBlock)
        }
        if (customSystemPrompt.isNotBlank()) {
            appendLine()
            appendLine("=== USER CUSTOM SYSTEM INSTRUCTIONS ===")
            appendLine(customSystemPrompt.trim())
        }
        if (webContext.isNotBlank()) {
            appendLine()
            appendLine(webContext)
        }
        appendLine()
        appendLine("Use the provided IDE tools whenever inspecting files, reading terminal/build logs, managing libraries, updating strings/colors, adjusting themes, or editing project files.")
        appendLine("Before using edit_file, always read_file first so originalSnippet matches exact lines.")
    }

    companion object {
        private const val MAX_AGENT_STEPS = 6
        const val MODELS_CACHE_TTL_MS = 5L * 60L * 1000L
        const val KEY_CACHE_TTL_MS = 2L * 60L * 1000L

        @Volatile
        private var sharedInstance: AiCodeAssistant? = null

        fun getInstance(context: Context): AiCodeAssistant {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: AiCodeAssistant(context.applicationContext).also { sharedInstance = it }
            }
        }

        private fun fnTool(name: String, description: String, properties: Map<String, Pair<String, String>>, required: List<String> = emptyList()): JSONObject {
            val propsObj = JSONObject()
            properties.forEach { (k, typeDesc) ->
                propsObj.put(k, JSONObject().apply {
                    put("type", typeDesc.first)
                    put("description", typeDesc.second)
                })
            }
            return JSONObject().apply {
                put("type", "function")
                put("function", JSONObject().apply {
                    put("name", name)
                    put("description", description)
                    put("parameters", JSONObject().apply {
                        put("type", "object")
                        put("properties", propsObj)
                        if (required.isNotEmpty()) {
                            put("required", JSONArray(required))
                        }
                    })
                })
            }
        }

        val AGENT_TOOLS_SCHEMA: JSONArray = JSONArray().apply {
            put(fnTool("list_project_files", "List project file tree paths and languages", mapOf("filter" to ("string" to "Optional path/name substring filter"))))
            put(fnTool("read_file", "Read full source code of a project file", mapOf("filePath" to ("string" to "Path or filename")), listOf("filePath")))
            put(fnTool(
                "edit_file",
                "Apply an exact code replacement to an existing project file",
                mapOf(
                    "filePath" to ("string" to "Target file path"),
                    "originalSnippet" to ("string" to "Exact existing lines to replace"),
                    "replacementSnippet" to ("string" to "New replacement code"),
                    "rationale" to ("string" to "Short Arabic reason")
                ),
                listOf("filePath", "originalSnippet", "replacementSnippet", "rationale")
            ))
            put(fnTool(
                "create_or_overwrite_file",
                "Create a new file or overwrite an existing file in the project",
                mapOf("path" to ("string" to "Relative file path"), "content" to ("string" to "Complete file contents")),
                listOf("path", "content")
            ))
            put(fnTool("create_folder", "Create a directory in the project tree", mapOf("folderPath" to ("string" to "Folder path")), listOf("folderPath")))
            put(fnTool("delete_file", "Delete a file from the project", mapOf("filePath" to ("string" to "File path to delete")), listOf("filePath")))
            put(fnTool("get_diagnostics", "Get all IDE lint/compiler diagnostics across the project", emptyMap()))
            put(fnTool("get_terminal_and_build_logs", "Read recent terminal output, build logs, and logcat errors", emptyMap()))
            put(fnTool("run_terminal_command", "Execute a command in OmniDroid Terminal (e.g. help, lint, deps, aapt2, kotlinc, javac, clean)", mapOf("command" to ("string" to "Command string")), listOf("command")))
            put(fnTool("search_libraries", "List installed dependencies and search built-in library catalog", mapOf("query" to ("string" to "Search query")), listOf("query")))
            put(fnTool("add_library", "Inject a Gradle Maven dependency (group:artifact:version) or Flutter pub package", mapOf("coordinate" to ("string" to "Maven group:artifact:version or package name")), listOf("coordinate")))
            put(fnTool("update_library_version", "Update an existing dependency version", mapOf("artifact" to ("string" to "Artifact ID"), "newVersion" to ("string" to "New version")), listOf("artifact", "newVersion")))
            put(fnTool("remove_library", "Remove a dependency from build configuration", mapOf("artifact" to ("string" to "Artifact ID or coordinate")), listOf("artifact")))
            put(fnTool("list_resources", "List Android res/ files, strings.xml keys, and colors.xml entries", emptyMap()))
            put(fnTool("upsert_string_resource", "Add or update a <string> resource in strings.xml", mapOf("name" to ("string" to "Resource key"), "value" to ("string" to "String value")), listOf("name", "value")))
            put(fnTool("upsert_color_resource", "Add or update a <color> resource in colors.xml", mapOf("name" to ("string" to "Color key"), "hexValue" to ("string" to "Hex color #RRGGBB")), listOf("name", "hexValue")))
            put(fnTool("get_appearance", "Read current IDE theme, accent color, and editor font scheme", emptyMap()))
            put(fnTool(
                "update_appearance",
                "Customize IDE theme, accent color, custom hex colors, editor theme, or font size",
                mapOf(
                    "themeMode" to ("string" to "WARM_ESPRESSO, AMOLED_DARK, NAVY_NIGHT, CYBER_CHARCOAL"),
                    "accentColor" to ("string" to "PEACH, CYAN, EMERALD, PURPLE, ROSE, GOLD, CRIMSON, VIOLET, AMBER, TEAL"),
                    "customBgHex" to ("string" to "Optional custom background hex e.g. #0B0E14"),
                    "customAccentHex" to ("string" to "Optional custom accent hex"),
                    "editorColorScheme" to ("string" to "AMOLED Dark, Dracula, or Monokai Pro"),
                    "editorFontSize" to ("integer" to "10 to 28")
                )
            ))
            put(fnTool("trigger_build", "Start a project build (DEBUG_APK, RELEASE_APK, or AAB_BUNDLE)", mapOf("buildType" to ("string" to "DEBUG_APK, RELEASE_APK, or AAB_BUNDLE"))))
            put(fnTool("search_web", "Search the web using DuckDuckGo for documentation or solutions", mapOf("query" to ("string" to "Search query")), listOf("query")))
            put(fnTool("fetch_web_page", "Fetch readable text from a web URL (supports JS rendering fallback)", mapOf("url" to ("string" to "HTTP/HTTPS URL")), listOf("url")))
        }

        fun applyEditToContent(currentContent: String, edit: AiCodeEdit): String? {
            if (edit.originalSnippet.isBlank()) {
                return if (edit.replacementSnippet.isNotBlank()) {
                    currentContent.trimEnd() + "\n" + edit.replacementSnippet
                } else null
            }
            if (currentContent.contains(edit.originalSnippet)) {
                return currentContent.replaceFirst(edit.originalSnippet, edit.replacementSnippet)
            }
            val normalizedCurrent = currentContent.replace("\r\n", "\n")
            val trimmedOriginal = edit.originalSnippet.replace("\r\n", "\n").trim()
            if (trimmedOriginal.isNotBlank() && normalizedCurrent.contains(trimmedOriginal)) {
                return normalizedCurrent.replaceFirst(trimmedOriginal, edit.replacementSnippet)
            }
            return null
        }

        fun buildLineDiff(original: String, replacement: String): List<DiffLine> {
            val beforeLines = original.lines()
            val afterLines = replacement.lines()
            val result = mutableListOf<DiffLine>()
            val prefixCommon = beforeLines.zip(afterLines).takeWhile { it.first == it.second }.size
            for (i in 0 until prefixCommon) {
                result.add(DiffLine(' ', beforeLines[i]))
            }
            val suffixCommon = beforeLines.drop(prefixCommon).reversed()
                .zip(afterLines.drop(prefixCommon).reversed())
                .takeWhile { it.first == it.second }.size
            val midBefore = beforeLines.subList(prefixCommon, beforeLines.size - suffixCommon)
            val midAfter = afterLines.subList(prefixCommon, afterLines.size - suffixCommon)
            midBefore.forEach { result.add(DiffLine('-', it)) }
            midAfter.forEach { result.add(DiffLine('+', it)) }
            val suffixStart = beforeLines.size - suffixCommon
            for (i in suffixStart until beforeLines.size) {
                result.add(DiffLine(' ', beforeLines[i]))
            }
            return result
        }
    }
}

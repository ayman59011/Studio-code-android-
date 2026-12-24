package com.omnidroid.ide.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Persists multi-session AI Agent chat histories (create, rename, delete, switch, and per-action approvals).
 */
class AiChatSessionStore(context: Context) {

    private val sessionsFile = File(context.filesDir, "ai_chat_sessions.json")
    private val _sessions = MutableStateFlow(loadSessions())
    val sessions: StateFlow<List<AiChatSession>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow(_sessions.value.firstOrNull()?.id)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    @Synchronized
    fun ensureSessionForProject(projectId: String?, projectName: String): AiChatSession {
        val currentId = _activeSessionId.value
        val existingActive = _sessions.value.find { it.id == currentId }
        if (existingActive != null && existingActive.projectId == projectId) {
            return existingActive
        }
        val projectSession = _sessions.value.firstOrNull { it.projectId == projectId }
        if (projectSession != null) {
            _activeSessionId.value = projectSession.id
            return projectSession
        }
        return createNewSession(projectId, projectName)
    }

    @Synchronized
    fun createNewSession(projectId: String?, projectName: String, title: String = "محادثة جديدة"): AiChatSession {
        val now = System.currentTimeMillis()
        val session = AiChatSession(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            projectName = projectName.ifBlank { "Workspace" },
            title = title,
            isAutoTitled = false,
            messages = emptyList(),
            createdAtMillis = now,
            updatedAtMillis = now
        )
        val updated = listOf(session) + _sessions.value
        _sessions.value = updated
        _activeSessionId.value = session.id
        saveSessions(updated)
        return session
    }

    @Synchronized
    fun selectSession(sessionId: String) {
        if (_sessions.value.any { it.id == sessionId }) {
            _activeSessionId.value = sessionId
        }
    }

    @Synchronized
    fun renameSession(sessionId: String, newTitle: String, markAutoTitled: Boolean = false) {
        val clean = newTitle.trim().take(60)
        if (clean.isBlank()) return
        val updated = _sessions.value.map { s ->
            if (s.id == sessionId) {
                s.copy(
                    title = clean,
                    isAutoTitled = if (markAutoTitled) true else s.isAutoTitled,
                    updatedAtMillis = System.currentTimeMillis()
                )
            } else s
        }
        _sessions.value = updated
        saveSessions(updated)
    }

    @Synchronized
    fun deleteSession(sessionId: String, fallbackProjectId: String?, fallbackProjectName: String) {
        val remaining = _sessions.value.filterNot { it.id == sessionId }
        if (remaining.isEmpty()) {
            _sessions.value = emptyList()
            _activeSessionId.value = null
            createNewSession(fallbackProjectId, fallbackProjectName)
        } else {
            _sessions.value = remaining
            if (_activeSessionId.value == sessionId) {
                _activeSessionId.value = remaining.firstOrNull { it.projectId == fallbackProjectId }?.id
                    ?: remaining.first().id
            }
            saveSessions(remaining)
        }
    }

    @Synchronized
    fun appendMessage(sessionId: String, message: AiChatMessage) {
        val updated = _sessions.value.map { s ->
            if (s.id == sessionId) {
                s.copy(
                    messages = s.messages + message,
                    updatedAtMillis = System.currentTimeMillis()
                )
            } else s
        }.sortedByDescending { it.updatedAtMillis }
        _sessions.value = updated
        saveSessions(updated)
    }

    @Synchronized
    fun updateProposedActionStatus(
        sessionId: String,
        messageId: String,
        actionId: String,
        newStatus: AiActionStatus,
        resultMessage: String
    ) {
        val updated = _sessions.value.map { s ->
            if (s.id != sessionId) s
            else s.copy(
                messages = s.messages.map { m ->
                    if (m.id != messageId) m
                    else m.copy(
                        proposedActions = m.proposedActions.map { act ->
                            if (act.id == actionId) act.copy(status = newStatus, resultMessage = resultMessage)
                            else act
                        }
                    )
                },
                updatedAtMillis = System.currentTimeMillis()
            )
        }
        _sessions.value = updated
        saveSessions(updated)
    }

    private fun loadSessions(): List<AiChatSession> {
        if (!sessionsFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(sessionsFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val msgsArr = obj.optJSONArray("messages") ?: JSONArray()
                    val msgs = buildList {
                        for (j in 0 until msgsArr.length()) {
                            val m = msgsArr.optJSONObject(j) ?: continue
                            val toolsArr = m.optJSONArray("toolExecutions") ?: JSONArray()
                            val tools = buildList {
                                for (k in 0 until toolsArr.length()) {
                                    val t = toolsArr.optJSONObject(k) ?: continue
                                    add(
                                        AiAgentToolExecution(
                                            toolName = t.optString("toolName", ""),
                                            summary = t.optString("summary", ""),
                                            succeeded = t.optBoolean("succeeded", true)
                                        )
                                    )
                                }
                            }
                            val actionsArr = m.optJSONArray("proposedActions") ?: JSONArray()
                            val actions = buildList {
                                for (k in 0 until actionsArr.length()) {
                                    val a = actionsArr.optJSONObject(k) ?: continue
                                    val editObj = a.optJSONObject("codeEditPreview")
                                    val preview = editObj?.let {
                                        AiCodeEdit(
                                            filePath = it.optString("filePath", ""),
                                            originalSnippet = it.optString("originalSnippet", ""),
                                            replacementSnippet = it.optString("replacementSnippet", ""),
                                            rationale = it.optString("rationale", "")
                                        )
                                    }
                                    add(
                                        AiProposedAction(
                                            id = a.optString("id", UUID.randomUUID().toString()),
                                            toolName = a.optString("toolName", ""),
                                            title = a.optString("title", ""),
                                            description = a.optString("description", ""),
                                            argumentsJson = a.optString("argumentsJson", "{}"),
                                            codeEditPreview = preview,
                                            status = runCatching {
                                                AiActionStatus.valueOf(a.optString("status", "PENDING"))
                                            }.getOrDefault(AiActionStatus.PENDING),
                                            resultMessage = a.optString("resultMessage", "")
                                        )
                                    )
                                }
                            }
                            val attArr = m.optJSONArray("attachments") ?: JSONArray()
                            val attachments = buildList {
                                for (k in 0 until attArr.length()) {
                                    val attObj = attArr.optJSONObject(k) ?: continue
                                    add(
                                        AiAttachment(
                                            id = attObj.optString("id", UUID.randomUUID().toString()),
                                            displayName = attObj.optString("displayName", "file"),
                                            mimeType = attObj.optString("mimeType", "text/plain"),
                                            kind = runCatching {
                                                AiAttachmentKind.valueOf(attObj.optString("kind", "TEXT_FILE"))
                                            }.getOrDefault(AiAttachmentKind.TEXT_FILE),
                                            textContent = attObj.optString("textContent", ""),
                                            base64DataUrl = attObj.optString("base64DataUrl", ""),
                                            sizeBytes = attObj.optLong("sizeBytes", 0L)
                                        )
                                    )
                                }
                            }
                            add(
                                AiChatMessage(
                                    id = m.optString("id", UUID.randomUUID().toString()),
                                    role = runCatching {
                                        AiMessageRole.valueOf(m.optString("role", "ASSISTANT"))
                                    }.getOrDefault(AiMessageRole.ASSISTANT),
                                    content = m.optString("content", ""),
                                    attachments = attachments,
                                    toolExecutions = tools,
                                    proposedActions = actions,
                                    modelUsed = m.optString("modelUsed", ""),
                                    promptTokens = m.optInt("promptTokens", 0),
                                    completionTokens = m.optInt("completionTokens", 0),
                                    totalTokens = m.optInt("totalTokens", 0),
                                    webSearchUsed = m.optBoolean("webSearchUsed", false),
                                    isError = m.optBoolean("isError", false),
                                    timestampMillis = m.optLong("timestampMillis", 0L)
                                )
                            )
                        }
                    }
                    add(
                        AiChatSession(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            projectId = obj.optString("projectId", "").takeIf { it.isNotBlank() },
                            projectName = obj.optString("projectName", "Workspace"),
                            title = obj.optString("title", "محادثة جديدة"),
                            isAutoTitled = obj.optBoolean("isAutoTitled", false),
                            messages = msgs,
                            createdAtMillis = obj.optLong("createdAtMillis", 0L),
                            updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.updatedAtMillis }
        }.getOrDefault(emptyList())
    }

    private fun saveSessions(list: List<AiChatSession>) {
        runCatching {
            val arr = JSONArray()
            list.take(MAX_SESSIONS).forEach { s ->
                val msgsArr = JSONArray()
                s.messages.takeLast(80).forEach { m ->
                    val toolsArr = JSONArray()
                    m.toolExecutions.forEach { t ->
                        toolsArr.put(JSONObject().apply {
                            put("toolName", t.toolName)
                            put("summary", t.summary)
                            put("succeeded", t.succeeded)
                        })
                    }
                    val actionsArr = JSONArray()
                    m.proposedActions.forEach { a ->
                        actionsArr.put(JSONObject().apply {
                            put("id", a.id)
                            put("toolName", a.toolName)
                            put("title", a.title)
                            put("description", a.description)
                            put("argumentsJson", a.argumentsJson)
                            a.codeEditPreview?.let { e ->
                                put("codeEditPreview", JSONObject().apply {
                                    put("filePath", e.filePath)
                                    put("originalSnippet", e.originalSnippet)
                                    put("replacementSnippet", e.replacementSnippet)
                                    put("rationale", e.rationale)
                                })
                            }
                            put("status", a.status.name)
                            put("resultMessage", a.resultMessage)
                        })
                    }
                    val attArr = JSONArray()
                    m.attachments.forEach { att ->
                        attArr.put(JSONObject().apply {
                            put("id", att.id)
                            put("displayName", att.displayName)
                            put("mimeType", att.mimeType)
                            put("kind", att.kind.name)
                            put("textContent", att.textContent.take(6000))
                            // Avoid bloating JSON disk store with massive image base64 across restarts
                            put("base64DataUrl", if (att.base64DataUrl.length < 180_000) att.base64DataUrl else "")
                            put("sizeBytes", att.sizeBytes)
                        })
                    }
                    msgsArr.put(JSONObject().apply {
                        put("id", m.id)
                        put("role", m.role.name)
                        put("content", m.content)
                        put("attachments", attArr)
                        put("toolExecutions", toolsArr)
                        put("proposedActions", actionsArr)
                        put("modelUsed", m.modelUsed)
                        put("promptTokens", m.promptTokens)
                        put("completionTokens", m.completionTokens)
                        put("totalTokens", m.totalTokens)
                        put("webSearchUsed", m.webSearchUsed)
                        put("isError", m.isError)
                        put("timestampMillis", m.timestampMillis)
                    })
                }
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("projectId", s.projectId ?: "")
                    put("projectName", s.projectName)
                    put("title", s.title)
                    put("isAutoTitled", s.isAutoTitled)
                    put("messages", msgsArr)
                    put("createdAtMillis", s.createdAtMillis)
                    put("updatedAtMillis", s.updatedAtMillis)
                })
            }
            sessionsFile.parentFile?.mkdirs()
            sessionsFile.writeText(arr.toString())
        }
    }

    companion object {
        private const val MAX_SESSIONS = 40

        @Volatile
        private var instance: AiChatSessionStore? = null

        fun getInstance(context: Context): AiChatSessionStore {
            return instance ?: synchronized(this) {
                instance ?: AiChatSessionStore(context.applicationContext).also { instance = it }
            }
        }
    }
}

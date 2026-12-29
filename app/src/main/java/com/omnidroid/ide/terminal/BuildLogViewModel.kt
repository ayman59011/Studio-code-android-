package com.omnidroid.ide.terminal

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.*

enum class BuildLogLevel(val label: String, val colorHex: Long) {
    VERBOSE("VERBOSE", 0xFF90A4AE),
    DEBUG("DEBUG", 0xFF80D8FF),
    INFO("INFO", 0xFF00E676),
    WARN("WARN", 0xFFFFD54F),
    ERROR("ERROR", 0xFFFF5252),
    STDOUT("STDOUT", 0xFFECEFF1),
    STDERR("STDERR", 0xFFFF8A80);

    val composeColor: Color get() = Color(colorHex)
}

data class BuildLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val formattedTime: String = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date()),
    val message: String,
    val level: BuildLogLevel = BuildLogLevel.INFO,
    val source: String = "gradle",
    val file: String? = null,
    val line: Int? = null,
    val column: Int? = null
)

class BuildLogViewModel : ViewModel() {

    private data class ProjectBuildLogSession(
        val entries: List<BuildLogEntry>,
        val filter: BuildLogLevel?,
        val query: String,
        val isBuilding: Boolean,
        val errorCount: Int,
        val warnCount: Int
    )

    private fun defaultInitialLogs(): List<BuildLogEntry> = listOf(
        BuildLogEntry(
            message = "OmniDroid Build Engine initialized (Gradle Daemon 8.4, Java 17)",
            level = BuildLogLevel.INFO,
            source = "system"
        )
    )

    private val projectSessions = mutableMapOf<String, ProjectBuildLogSession>()
    private var activeProjectId: String? = null

    private val _logEntries = MutableStateFlow(defaultInitialLogs())
    val logEntries: StateFlow<List<BuildLogEntry>> = _logEntries.asStateFlow()

    private val _activeFilter = MutableStateFlow<BuildLogLevel?>(null)
    val activeFilter: StateFlow<BuildLogLevel?> = _activeFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isAutoScroll = MutableStateFlow(true)
    val isAutoScroll: StateFlow<Boolean> = _isAutoScroll.asStateFlow()

    private val _isBuilding = MutableStateFlow(false)
    val isBuilding: StateFlow<Boolean> = _isBuilding.asStateFlow()

    private val _errorCount = MutableStateFlow(0)
    val errorCount: StateFlow<Int> = _errorCount.asStateFlow()

    private val _warnCount = MutableStateFlow(0)
    val warnCount: StateFlow<Int> = _warnCount.asStateFlow()

    private fun saveCurrentSession() {
        val currentId = activeProjectId ?: return
        projectSessions[currentId] = ProjectBuildLogSession(
            entries = _logEntries.value,
            filter = _activeFilter.value,
            query = _searchQuery.value,
            isBuilding = _isBuilding.value,
            errorCount = _errorCount.value,
            warnCount = _warnCount.value
        )
    }

    fun switchProject(projectId: String) {
        if (activeProjectId == projectId) return
        saveCurrentSession()
        activeProjectId = projectId
        val restored = projectSessions[projectId]
        if (restored != null) {
            _logEntries.value = restored.entries
            _activeFilter.value = restored.filter
            _searchQuery.value = restored.query
            _isBuilding.value = restored.isBuilding
            _errorCount.value = restored.errorCount
            _warnCount.value = restored.warnCount
        } else {
            _logEntries.value = defaultInitialLogs()
            _activeFilter.value = null
            _searchQuery.value = ""
            _isBuilding.value = false
            _errorCount.value = 0
            _warnCount.value = 0
        }
    }

    fun clearActiveSession() {
        saveCurrentSession()
        activeProjectId = null
        _logEntries.value = defaultInitialLogs()
        _activeFilter.value = null
        _searchQuery.value = ""
        _isBuilding.value = false
        _errorCount.value = 0
        _warnCount.value = 0
    }

    fun removeProjectSession(projectId: String) {
        projectSessions.remove(projectId)
        if (activeProjectId == projectId) {
            activeProjectId = null
            _logEntries.value = defaultInitialLogs()
            _activeFilter.value = null
            _searchQuery.value = ""
            _isBuilding.value = false
            _errorCount.value = 0
            _warnCount.value = 0
        }
    }

    fun appendLog(
        message: String,
        level: BuildLogLevel = BuildLogLevel.INFO,
        source: String = "gradle",
        targetProjectId: String? = null
    ) {
        val entry = parseLogLine(message, level, source)
        if (targetProjectId != null && targetProjectId != activeProjectId) {
            val existing = projectSessions[targetProjectId] ?: ProjectBuildLogSession(
                entries = defaultInitialLogs(),
                filter = null,
                query = "",
                isBuilding = false,
                errorCount = 0,
                warnCount = 0
            )
            val errInc = if (entry.level == BuildLogLevel.ERROR || entry.level == BuildLogLevel.STDERR) 1 else 0
            val warnInc = if (entry.level == BuildLogLevel.WARN) 1 else 0
            projectSessions[targetProjectId] = existing.copy(
                entries = (existing.entries + entry).takeLast(MAX_BUILD_LOG_ENTRIES),
                errorCount = existing.errorCount + errInc,
                warnCount = existing.warnCount + warnInc
            )
            return
        }

        _logEntries.value = (_logEntries.value + entry).takeLast(MAX_BUILD_LOG_ENTRIES)
        if (entry.level == BuildLogLevel.ERROR || entry.level == BuildLogLevel.STDERR) {
            _errorCount.value += 1
        } else if (entry.level == BuildLogLevel.WARN) {
            _warnCount.value += 1
        }
        saveCurrentSession()
    }

    companion object {
        const val MAX_BUILD_LOG_ENTRIES = 1500
    }

    fun captureStdout(line: String, source: String = "gradle", targetProjectId: String? = null) {
        val inferredLevel = when {
            line.contains("[ERROR]") || line.contains("[FATAL]") || line.contains("Exception") ||
                line.contains("FAILED") || line.contains("error:", ignoreCase = true) || line.contains(": [e]") -> BuildLogLevel.ERROR
            line.contains("warning:", ignoreCase = true) || line.contains("[WARN]") -> BuildLogLevel.WARN
            line.contains("UP-TO-DATE") || line.contains("[SUCCESS]") || line.contains("✓") -> BuildLogLevel.INFO
            else -> BuildLogLevel.STDOUT
        }
        appendLog(line, inferredLevel, source, targetProjectId)
    }

    fun captureStderr(line: String, source: String = "gradle", targetProjectId: String? = null) {
        appendLog(line, BuildLogLevel.STDERR, source, targetProjectId)
    }

    fun clearLogs() {
        _logEntries.value = emptyList()
        _errorCount.value = 0
        _warnCount.value = 0
        saveCurrentSession()
    }

    fun setFilter(level: BuildLogLevel?) {
        _activeFilter.value = level
        saveCurrentSession()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        saveCurrentSession()
    }

    fun toggleAutoScroll() {
        _isAutoScroll.value = !_isAutoScroll.value
    }

    fun setIsBuilding(building: Boolean, targetProjectId: String? = null) {
        if (targetProjectId != null && targetProjectId != activeProjectId) {
            val existing = projectSessions[targetProjectId] ?: ProjectBuildLogSession(
                entries = defaultInitialLogs(),
                filter = null,
                query = "",
                isBuilding = false,
                errorCount = 0,
                warnCount = 0
            )
            projectSessions[targetProjectId] = existing.copy(isBuilding = building)
            return
        }
        _isBuilding.value = building
        saveCurrentSession()
    }

    fun getFilteredLogs(): List<BuildLogEntry> {
        val filter = _activeFilter.value
        val query = _searchQuery.value.trim().lowercase()

        return _logEntries.value.filter { entry ->
            val matchesFilter = (filter == null) || (entry.level == filter)
            val matchesQuery = query.isBlank() ||
                    entry.message.lowercase().contains(query) ||
                    (entry.file?.lowercase()?.contains(query) == true)
            matchesFilter && matchesQuery
        }
    }

    private fun parseLogLine(raw: String, defaultLevel: BuildLogLevel, source: String): BuildLogEntry {
        // Match error format: e: /path/MainActivity.kt:14:5: ... or FileName.java:10: error: ...
        val fileRegex = Regex("([A-Za-z0-9_\\-\\.]+\\.(?:kt|java|xml|dart|rs|toml)):(\\d+)(?::(\\d+))?")
        val match = fileRegex.find(raw)

        val file = match?.groupValues?.get(1)
        val line = match?.groupValues?.get(2)?.toIntOrNull()
        val column = match?.groupValues?.get(3)?.toIntOrNull()

        val level = when {
            raw.contains("error:", ignoreCase = true) || raw.contains("[ERROR]") || raw.startsWith("e:") -> BuildLogLevel.ERROR
            raw.contains("warning:", ignoreCase = true) || raw.contains("[WARN]") || raw.startsWith("w:") -> BuildLogLevel.WARN
            raw.contains("SUCCESS") || raw.contains("BUILD SUCCESSFUL") -> BuildLogLevel.INFO
            else -> defaultLevel
        }

        return BuildLogEntry(
            message = raw,
            level = level,
            source = source,
            file = file,
            line = line,
            column = column
        )
    }
}

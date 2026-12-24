package com.omnidroid.ide.terminal

import android.os.Process
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Process-wide live log bus capturing real IDE runtime, build, HTTP, linter, Git, and test events
 * using the actual OS PID (`android.os.Process.myPid()`).
 */
object IdeLogBus {

    private val _entries = MutableStateFlow<List<LogcatEntry>>(emptyList())
    val entries: StateFlow<List<LogcatEntry>> = _entries.asStateFlow()

    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    }

    @Volatile
    private var processName: String = "com.aistudio.omnidroid.vktx"

    fun setProcessName(name: String) {
        if (name.isNotBlank()) processName = name
    }

    fun log(
        level: LogLevel,
        tag: String,
        message: String,
        isSystemEvent: Boolean = false
    ) {
        val pid = runCatching { Process.myPid() }.getOrDefault(0)
        val ts = timeFormat.get()?.format(Date()) ?: ""
        val entry = LogcatEntry(
            timestamp = ts,
            level = level,
            pid = pid,
            process = processName,
            tag = tag,
            message = message,
            isSystemEvent = isSystemEvent,
            isStackTrace = message.contains("Exception") ||
                message.contains("\tat ") ||
                level == LogLevel.ERROR ||
                level == LogLevel.ASSERT
        )
        synchronized(this) {
            _entries.value = (_entries.value + entry).takeLast(300)
        }
    }

    fun clear() {
        synchronized(this) {
            _entries.value = emptyList()
        }
    }
}

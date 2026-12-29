package com.omnidroid.ide.diagnostics

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import com.omnidroid.ide.model.Diagnostic
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local, privacy-safe diagnostic report exporter for build failures and uncaught crashes.
 *
 * Reports are saved under `cacheDir/diagnostics/` with automatic secret redaction
 * and retention pruning so users can inspect or share failure details on demand.
 */
object BuildDiagnosticReportExporter {

    private const val MAX_RETAINED_REPORTS = 10
    private const val MAX_LOG_LINES = 250
    private const val DIAGNOSTICS_DIR_NAME = "diagnostics"

    private val BEARER_TOKEN_REGEX = Regex("""(?i)(Bearer\s+)[A-Za-z0-9._\-+/=]+""")
    private val GITHUB_TOKEN_REGEX = Regex("""\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9_]{10,}\b|\bgithub_pat_[A-Za-z0-9_]{10,}\b""")
    private val API_KEY_REGEX = Regex("""\bsk-[A-Za-z0-9._\-]{12,}\b""")
    private val PASSWORD_ASSIGN_REGEX = Regex("""(?i)(password|passwd|storePassword|keyPassword|token|api[_-]?key)\s*[:=]\s*["']?[^"'\s,;]+["']?""")

    private val SAFE_NAME_REGEX = Regex("""[^A-Za-z0-9._-]""")

    fun redactSecrets(input: String): String {
        var sanitized = BEARER_TOKEN_REGEX.replace(input, "$1[REDACTED]")
        sanitized = GITHUB_TOKEN_REGEX.replace(sanitized, "[REDACTED_GH_TOKEN]")
        sanitized = API_KEY_REGEX.replace(sanitized, "[REDACTED_API_KEY]")
        sanitized = PASSWORD_ASSIGN_REGEX.replace(sanitized) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        return sanitized
    }

    fun formatBuildReport(
        projectName: String,
        packageName: String,
        buildType: String,
        summaryError: String?,
        diagnostics: List<Diagnostic> = emptyList(),
        logLines: List<String> = emptyList(),
        appVersion: String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        deviceInfo: String = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}"
    ): String {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        val body = buildString {
            appendLine("# OmniDroid Studio Build Diagnostic Report")
            appendLine("Generated: $timestamp")
            appendLine("App Version: $appVersion")
            appendLine("Device: $deviceInfo")
            appendLine("Project: $projectName ($packageName)")
            appendLine("Build Type: $buildType")
            if (!summaryError.isNullOrBlank()) {
                appendLine()
                appendLine("## Summary Error")
                appendLine(summaryError.trim())
            }
            if (diagnostics.isNotEmpty()) {
                appendLine()
                appendLine("## Diagnostics (${diagnostics.size})")
                diagnostics.take(100).forEach { diag ->
                    appendLine("- [${diag.severity}] ${diag.file}:${diag.line}:${diag.column} — ${diag.message}")
                }
            }
            if (logLines.isNotEmpty()) {
                val tail = if (logLines.size > MAX_LOG_LINES) {
                    logLines.takeLast(MAX_LOG_LINES)
                } else {
                    logLines
                }
                appendLine()
                appendLine("## Recent Build Logs (${tail.size}/${logLines.size} line(s))")
                appendLine("```text")
                tail.forEach { appendLine(it) }
                appendLine("```")
            }
        }
        return redactSecrets(body)
    }

    fun formatCrashReport(
        threadName: String,
        throwable: Throwable,
        appVersion: String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        deviceInfo: String = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}"
    ): String {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val body = buildString {
            appendLine("# OmniDroid Studio Crash Report")
            appendLine("Generated: $timestamp")
            appendLine("App Version: $appVersion")
            appendLine("Device: $deviceInfo")
            appendLine("Thread: $threadName")
            appendLine("Exception: ${throwable.javaClass.name}: ${throwable.message.orEmpty()}")
            appendLine()
            appendLine("## Stack Trace")
            appendLine("```text")
            appendLine(sw.toString().trimEnd())
            appendLine("```")
        }
        return redactSecrets(body)
    }

    fun saveReportToDir(
        reportsDir: File,
        prefix: String,
        content: String,
        maxRetained: Int = MAX_RETAINED_REPORTS
    ): File {
        if (!reportsDir.exists()) reportsDir.mkdirs()
        val safePrefix = SAFE_NAME_REGEX.replace(prefix.ifBlank { "report" }, "_").take(32)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val target = File(reportsDir, "${safePrefix}_$stamp.md")
        target.writeText(redactSecrets(content), Charsets.UTF_8)
        pruneOldReports(reportsDir, maxRetained)
        return target
    }

    fun saveBuildReport(
        context: Context,
        projectName: String,
        packageName: String,
        buildType: String,
        summaryError: String?,
        diagnostics: List<Diagnostic> = emptyList(),
        logLines: List<String> = emptyList()
    ): File {
        val reportsDir = File(context.cacheDir, DIAGNOSTICS_DIR_NAME)
        val report = formatBuildReport(
            projectName = projectName,
            packageName = packageName,
            buildType = buildType,
            summaryError = summaryError,
            diagnostics = diagnostics,
            logLines = logLines
        )
        return saveReportToDir(reportsDir, "build_${projectName}", report)
    }

    fun listReports(context: Context): List<File> {
        val dir = File(context.cacheDir, DIAGNOSTICS_DIR_NAME)
        if (!dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.extension == "md" }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    /**
     * Installs an optional local crash logger that persists a redacted stack trace
     * and delegates to the previous default uncaught exception handler.
     */
    fun installUncaughtCrashLogger(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val reportsDir = File(appContext.cacheDir, DIAGNOSTICS_DIR_NAME)
                val report = formatCrashReport(thread.name, throwable)
                saveReportToDir(reportsDir, "crash", report)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun pruneOldReports(reportsDir: File, maxRetained: Int) {
        if (maxRetained <= 0) return
        val files = reportsDir.listFiles()
            ?.filter { it.isFile && it.extension == "md" }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        if (files.size > maxRetained) {
            files.drop(maxRetained).forEach { it.delete() }
        }
    }
}

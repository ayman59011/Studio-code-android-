package com.omnidroid.ide.ai

import com.omnidroid.ide.diagnostics.BuildDiagnosticReportExporter
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.Language

/**
 * Builds concise, secret-redacted prompts for one-tap AI fixing of build/compiler errors.
 */
object BuildErrorFixPromptBuilder {

    private const val DEFAULT_CONTEXT_RADIUS = 12
    private const val MAX_ADDITIONAL_ERRORS = 5

    fun buildPrompt(
        fileName: String,
        language: Language,
        fileContent: String,
        primaryError: Diagnostic,
        relatedErrors: List<Diagnostic> = emptyList(),
        contextRadius: Int = DEFAULT_CONTEXT_RADIUS
    ): String {
        val lines = fileContent.lines()
        val errorLineIdx = (primaryError.line - 1).coerceIn(0, (lines.size - 1).coerceAtLeast(0))
        val startIdx = (errorLineIdx - contextRadius).coerceAtLeast(0)
        val endIdx = (errorLineIdx + contextRadius).coerceAtMost((lines.size - 1).coerceAtLeast(0))

        val snippet = buildString {
            for (idx in startIdx..endIdx) {
                if (idx !in lines.indices) continue
                val lineNo = idx + 1
                val marker = if (lineNo == primaryError.line) ">" else " "
                appendLine("$marker ${lineNo.toString().padStart(4)} | ${lines[idx]}")
            }
        }.trimEnd()

        val prompt = buildString {
            appendLine("Fix the following ${language.displayName} compiler error with minimal changes.")
            appendLine()
            appendLine("File: $fileName")
            appendLine("Error at line ${primaryError.line}, col ${primaryError.column}: ${primaryError.message}")

            val extras = relatedErrors
                .filter { it != primaryError }
                .take(MAX_ADDITIONAL_ERRORS)
            if (extras.isNotEmpty()) {
                appendLine()
                appendLine("Additional related diagnostics:")
                extras.forEach { d ->
                    appendLine("- ${d.file.ifBlank { fileName }}:${d.line}:${d.column} — ${d.message}")
                }
            }

            if (snippet.isNotBlank()) {
                appendLine()
                appendLine("Relevant code context:")
                appendLine("```${language.extension}")
                appendLine(snippet)
                appendLine("```")
            }

            appendLine()
            appendLine("Return:")
            appendLine("1. A brief explanation of the root cause.")
            appendLine("2. The corrected code snippet only for the affected block.")
        }

        return BuildDiagnosticReportExporter.redactSecrets(prompt)
    }
}

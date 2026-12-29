package com.omnidroid.ide.diagnostics

import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BuildDiagnosticReportExporterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun redactSecrets_masksTokensKeysAndPasswords() {
        val raw = """
            Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.secret.sig
            github_token=ghp_1234567890abcdef123456
            openrouter=sk-or-v1-abcdefghijklmnopqrstuv
            storePassword="superSecretPassword"
        """.trimIndent()

        val redacted = BuildDiagnosticReportExporter.redactSecrets(raw)
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("ghp_1234567890abcdef123456"))
        assertFalse(redacted.contains("sk-or-v1-abcdefghijklmnopqrstuv"))
        assertFalse(redacted.contains("superSecretPassword"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun formatBuildReport_includesMetadataDiagnosticsAndTailLogs() {
        val diag = Diagnostic(
            file = "MainActivity.kt",
            line = 12,
            column = 5,
            message = "Unresolved reference: foo",
            severity = DiagnosticSeverity.ERROR
        )
        val report = BuildDiagnosticReportExporter.formatBuildReport(
            projectName = "DemoApp",
            packageName = "com.example.demo",
            buildType = "DEBUG_APK",
            summaryError = "Compilation failed with token=secretValue123",
            diagnostics = listOf(diag),
            logLines = listOf("Step 1 OK", "ERROR: failed"),
            appVersion = "2.6.1 (27)",
            deviceInfo = "Android 15 (SDK 35)"
        )

        assertTrue(report.contains("DemoApp (com.example.demo)"))
        assertTrue(report.contains("2.6.1 (27)"))
        assertTrue(report.contains("MainActivity.kt:12:5"))
        assertFalse(report.contains("secretValue123"))
    }

    @Test
    fun saveReportToDir_sanitizesFilenameAndPrunesOldReports() {
        val dir = tempFolder.newFolder("diagnostics")
        repeat(5) { idx ->
            val file = BuildDiagnosticReportExporter.saveReportToDir(
                reportsDir = dir,
                prefix = "build/Demo App:$idx",
                content = "Report #$idx",
                maxRetained = 3
            )
            assertTrue(file.exists())
            assertFalse(file.name.contains('/'))
            assertFalse(file.name.contains(':'))
            file.setLastModified(1_000_000L + idx * 1_000L)
        }

        val remaining = dir.listFiles()?.filter { it.extension == "md" }.orEmpty()
        assertEquals(3, remaining.size)
    }
}

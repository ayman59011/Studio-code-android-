package com.omnidroid.ide.ai

import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.Language
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildErrorFixPromptBuilderTest {

    @Test
    fun buildPrompt_includesMarkedErrorLineContextAndRedactsSecrets() {
        val code = """
            package com.demo
            fun connect() {
                val token = "ghp_1234567890abcdef123456"
                val x: Int = "wrong"
            }
        """.trimIndent()
        val primary = Diagnostic(
            line = 4,
            column = 18,
            message = "Type mismatch: inferred type is String but Int was expected",
            severity = DiagnosticSeverity.ERROR,
            file = "Network.kt"
        )
        val related = Diagnostic(
            line = 3,
            column = 9,
            message = "Variable 'token' is never used",
            severity = DiagnosticSeverity.WARNING,
            file = "Network.kt"
        )

        val prompt = BuildErrorFixPromptBuilder.buildPrompt(
            fileName = "Network.kt",
            language = Language.KOTLIN,
            fileContent = code,
            primaryError = primary,
            relatedErrors = listOf(primary, related)
        )

        assertTrue(prompt.contains("Kotlin compiler error"))
        assertTrue(prompt.contains(">    4 |     val x: Int = \"wrong\""))
        assertTrue(prompt.contains("Variable 'token' is never used"))
        assertFalse(prompt.contains("ghp_1234567890abcdef123456"))
    }
}

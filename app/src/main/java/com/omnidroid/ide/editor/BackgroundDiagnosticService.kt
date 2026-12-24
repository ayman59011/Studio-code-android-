package com.omnidroid.ide.editor

import com.omnidroid.ide.compiler.ProjectCompatibilityValidator
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.sdk.SdkToolchainIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Stack

class BackgroundDiagnosticService {

    suspend fun analyzeProjectFileAsync(
        file: IdeFile,
        allFiles: List<IdeFile>,
        project: IdeProject?,
        sdkIndex: SdkToolchainIndex?
    ): List<Diagnostic> = withContext(Dispatchers.Default) {
        val base = analyzeCodeAsync(file.content, file.name, file.language)
            .map { it.copy(file = file.path.ifBlank { file.name }) }
        val compat = ProjectCompatibilityValidator.validateSingleFileInContext(
            targetFile = file,
            allFiles = allFiles,
            project = project,
            sdkIndex = sdkIndex
        )
        return@withContext (base + compat)
            .distinctBy { "${it.line}:${it.column}:${it.message}" }
            .sortedWith(compareBy<Diagnostic> { it.line }.thenBy { it.column })
    }

    suspend fun analyzeCodeAsync(
        code: String,
        fileName: String,
        language: Language
    ): List<Diagnostic> = withContext(Dispatchers.Default) {
        val diagnostics = mutableListOf<Diagnostic>()
        if (code.isBlank()) return@withContext emptyList()

        val lines = code.lines()

        // 1. Bracket & Structural Balance (Clean parser that ignores comments, raw strings, and Rust lifetimes)
        if (fileName != "Cargo.toml") {
            diagnostics.addAll(checkBracketIntegrity(code, lines, language))
        }

        // 2. Language-Specific AST Static Analysis
        when {
            fileName == "Cargo.toml" -> diagnostics.addAll(analyzeCargoToml(code, lines))
            language == Language.KOTLIN -> diagnostics.addAll(analyzeKotlin(code, lines))
            language == Language.JAVA -> diagnostics.addAll(analyzeJava(code, fileName, lines))
            language == Language.XML -> diagnostics.addAll(analyzeXml(code, fileName, lines))
            language == Language.DART -> diagnostics.addAll(analyzeDart(code, lines))
            language == Language.RUST -> diagnostics.addAll(analyzeRust(code, fileName, lines))
        }

        return@withContext diagnostics.sortedBy { it.line }
    }

    private fun checkBracketIntegrity(
        code: String,
        lines: List<String>,
        language: Language = Language.OTHER
    ): List<Diagnostic> {
        val results = mutableListOf<Diagnostic>()
        val bracketStack = Stack<Triple<Char, Int, Int>>() // (char, line, col)

        var inSingleLineComment = false
        var inMultiLineComment = false
        var inSingleQuote = false
        var inDoubleQuote = false
        var inTripleQuote = false

        var curLine = 1
        var curCol = 1

        var i = 0
        val len = code.length

        while (i < len) {
            val ch = code[i]
            val nextCh = if (i + 1 < len) code[i + 1] else ' '

            if (ch == '\n') {
                curLine++
                curCol = 1
                inSingleLineComment = false
                i++
                continue
            }

            // Comment handling
            if (!inSingleQuote && !inDoubleQuote && !inTripleQuote) {
                if (inMultiLineComment) {
                    if (ch == '*' && nextCh == '/') {
                        inMultiLineComment = false
                        i += 2
                        curCol += 2
                        continue
                    }
                    i++
                    curCol++
                    continue
                } else if (inSingleLineComment) {
                    i++
                    curCol++
                    continue
                } else if (ch == '/' && nextCh == '/') {
                    inSingleLineComment = true
                    i += 2
                    curCol += 2
                    continue
                } else if (ch == '/' && nextCh == '*') {
                    inMultiLineComment = true
                    i += 2
                    curCol += 2
                    continue
                }
            }

            // String & Character Literal handling
            if (!inSingleLineComment && !inMultiLineComment) {
                if (inTripleQuote) {
                    if (ch == '"' && i + 2 < len && code[i + 1] == '"' && code[i + 2] == '"') {
                        inTripleQuote = false
                        i += 3
                        curCol += 3
                        continue
                    }
                    i++
                    curCol++
                    continue
                } else if (inDoubleQuote) {
                    if (ch == '\\') {
                        i += 2
                        curCol += 2
                        continue
                    }
                    if (ch == '"') {
                        inDoubleQuote = false
                    }
                    i++
                    curCol++
                    continue
                } else if (inSingleQuote) {
                    if (ch == '\\') {
                        i += 2
                        curCol += 2
                        continue
                    }
                    if (ch == '\'') {
                        inSingleQuote = false
                    }
                    i++
                    curCol++
                    continue
                } else {
                    if (ch == '"' && i + 2 < len && code[i + 1] == '"' && code[i + 2] == '"') {
                        inTripleQuote = true
                        i += 3
                        curCol += 3
                        continue
                    } else if (ch == '"') {
                        inDoubleQuote = true
                        i++
                        curCol++
                        continue
                    } else if (ch == '\'') {
                        val isLifetime = language == Language.RUST && DiagnosticsLinter.isRustLifetimeToken(code, i)
                        if (!isLifetime) {
                            inSingleQuote = true
                        }
                        i++
                        curCol++
                        continue
                    } else if (language == Language.RUST && ch == 'r' && (i == 0 || !code[i - 1].isLetterOrDigit())) {
                        var hashes = 0
                        var p = i + 1
                        while (p < len && code[p] == '#') {
                            hashes++
                            p++
                        }
                        if (p < len && code[p] == '"') {
                            p++
                            val delimiter = "\"" + "#".repeat(hashes)
                            val closeIdx = code.indexOf(delimiter, p)
                            val end = if (closeIdx >= 0) closeIdx + delimiter.length else len
                            while (i < end) {
                                if (code[i] == '\n') {
                                    curLine++
                                    curCol = 1
                                } else {
                                    curCol++
                                }
                                i++
                            }
                            continue
                        }
                    }
                }

                // Parentheses and Braces check (outside strings and comments)
                when (ch) {
                    '{', '(', '[' -> {
                        bracketStack.push(Triple(ch, curLine, curCol))
                    }
                    '}', ')', ']' -> {
                        if (bracketStack.isEmpty()) {
                            results.add(
                                Diagnostic(
                                    line = curLine,
                                    column = curCol,
                                    message = "Unmatched closing bracket '$ch'",
                                    severity = DiagnosticSeverity.ERROR,
                                    quickFix = "Remove '$ch'"
                                )
                            )
                        } else {
                            val top = bracketStack.pop()
                            val expected = when (top.first) {
                                '{' -> '}'
                                '(' -> ')'
                                '[' -> ']'
                                else -> ' '
                            }
                            if (ch != expected) {
                                results.add(
                                    Diagnostic(
                                        line = curLine,
                                        column = curCol,
                                        message = "Mismatched bracket: expected '$expected' for '${top.first}' from line ${top.second}",
                                        severity = DiagnosticSeverity.ERROR,
                                        quickFix = "Replace with '$expected'"
                                    )
                                )
                            }
                        }
                    }
                }
            }

            i++
            curCol++
        }

        while (!bracketStack.isEmpty()) {
            val unclosed = bracketStack.pop()
            val expected = when (unclosed.first) {
                '{' -> '}'
                '(' -> ')'
                '[' -> ']'
                else -> ' '
            }
            results.add(
                Diagnostic(
                    line = unclosed.second,
                    column = unclosed.third,
                    message = "Unclosed bracket '${unclosed.first}', expected '$expected'",
                    severity = DiagnosticSeverity.ERROR,
                    quickFix = "Add '$expected'"
                )
            )
        }

        return results
    }

    private fun analyzeKotlin(code: String, lines: List<String>): List<Diagnostic> {
        val results = mutableListOf<Diagnostic>()

        // 1. KSP Room Entity check
        if (code.contains("@Entity") && !code.contains("@PrimaryKey") && !code.contains("primaryKeys")) {
            val entityLine = lines.indexOfFirst { it.contains("@Entity") } + 1
            results.add(
                Diagnostic(
                    line = if (entityLine > 0) entityLine else 1,
                    column = 1,
                    message = "[KSP Room] Entity class must declare at least one @PrimaryKey",
                    severity = DiagnosticSeverity.ERROR,
                    quickFix = "@PrimaryKey val id: Long = 0L"
                )
            )
        }

        // 2. State delegation suggestion (Warning only)
        for ((idx, line) in lines.withIndex()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("val ") && trimmed.contains("= remember { mutableStateOf(") && !trimmed.contains("by remember")) {
                results.add(
                    Diagnostic(
                        line = idx + 1,
                        column = 1,
                        message = "[Compose Lint] Consider using 'by remember { mutableStateOf(...) }' for direct value access",
                        severity = DiagnosticSeverity.WARNING,
                        quickFix = "Replace '=' with 'by'"
                    )
                )
            }
        }

        return results
    }

    private fun analyzeJava(code: String, fileName: String, lines: List<String>): List<Diagnostic> {
        val results = mutableListOf<Diagnostic>()
        val baseName = fileName.removeSuffix(".java")

        // Check if public class matches filename
        if (fileName.endsWith(".java") && code.contains("public class ") && !code.contains("public class $baseName")) {
            val classLine = lines.indexOfFirst { it.contains("public class ") } + 1
            if (classLine > 0) {
                results.add(
                    Diagnostic(
                        line = classLine,
                        column = 1,
                        message = "[Java Lint] The public type must be defined in its own file named $fileName",
                        severity = DiagnosticSeverity.ERROR,
                        quickFix = "Rename class to $baseName"
                    )
                )
            }
        }

        return results
    }

    private fun analyzeXml(code: String, fileName: String, lines: List<String>): List<Diagnostic> {
        val results = mutableListOf<Diagnostic>()

        if (fileName == "AndroidManifest.xml") {
            if (!code.contains("xmlns:android=\"http://schemas.android.com/apk/res/android\"")) {
                results.add(
                    Diagnostic(
                        line = 1,
                        column = 1,
                        message = "[AAPT2 Lint] Missing android namespace declaration",
                        severity = DiagnosticSeverity.ERROR,
                        quickFix = "Add xmlns:android=\"http://schemas.android.com/apk/res/android\""
                    )
                )
            }
        }

        // Accurate XML tag matching across multiline elements
        // Strip XML comments first
        val commentCleaned = code.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), " ")
        val tagRegex = Regex("""<(/)?([a-zA-Z0-9_:\.-]+)([^>]*?)(/?)>""")
        val tagStack = Stack<String>()

        for (match in tagRegex.findAll(commentCleaned)) {
            val isClosing = match.groupValues[1] == "/"
            val tagName = match.groupValues[2]
            val isSelfClosing = match.groupValues[4] == "/"

            if (tagName.startsWith("?") || tagName.startsWith("!")) {
                continue // skip <?xml...?> and <!DOCTYPE...>
            }

            if (isSelfClosing) {
                // e.g. <path ... /> or <TextView ... />
                continue
            }

            if (isClosing) {
                if (tagStack.isEmpty()) {
                    val lineNum = findLineNumber(code, match.range.first)
                    results.add(
                        Diagnostic(
                            line = lineNum,
                            column = 1,
                            message = "[XML Parser] Unexpected closing tag '</$tagName>'",
                            severity = DiagnosticSeverity.ERROR,
                            quickFix = "Remove '</$tagName>'"
                        )
                    )
                } else {
                    val top = tagStack.pop()
                    if (top != tagName) {
                        val lineNum = findLineNumber(code, match.range.first)
                        results.add(
                            Diagnostic(
                                line = lineNum,
                                column = 1,
                                message = "[XML Parser] Mismatched tag: expected '</$top>' but found '</$tagName>'",
                                severity = DiagnosticSeverity.ERROR,
                                quickFix = "Replace with '</$top>'"
                            )
                        )
                    }
                }
            } else {
                // Opening tag
                tagStack.push(tagName)
            }
        }

        if (tagStack.isNotEmpty()) {
            val unclosed = tagStack.peek()
            results.add(
                Diagnostic(
                    line = lines.size,
                    column = 1,
                    message = "[XML Parser] Unclosed XML element tag '<$unclosed>'",
                    severity = DiagnosticSeverity.ERROR,
                    quickFix = "Add '</$unclosed>'"
                )
            )
        }

        return results
    }

    private fun analyzeDart(code: String, lines: List<String>): List<Diagnostic> {
        val results = mutableListOf<Diagnostic>()
        if (code.contains("StatelessWidget") && !code.contains("Widget build(BuildContext context)")) {
            val lineIdx = lines.indexOfFirst { it.contains("StatelessWidget") } + 1
            results.add(
                Diagnostic(
                    line = if (lineIdx > 0) lineIdx else 1,
                    column = 1,
                    message = "[Flutter Lint] Missing required override 'Widget build(BuildContext context)'",
                    severity = DiagnosticSeverity.ERROR,
                    quickFix = "@override Widget build(BuildContext context) { return Container(); }"
                )
            )
        }
        return results
    }

    private fun analyzeRust(code: String, fileName: String, lines: List<String>): List<Diagnostic> {
        val results = mutableListOf<Diagnostic>()
        results.addAll(DiagnosticsLinter.lint(code, Language.RUST).filter {
            it.message.startsWith("[Rust")
        })
        if (fileName == "main.rs" && !Regex("""\bfn\s+main\s*\(""").containsMatchIn(code)) {
            results.add(
                Diagnostic(
                    line = 1,
                    column = 1,
                    message = "[Rustc E0601] `main` function not found in binary crate `main.rs`",
                    severity = DiagnosticSeverity.ERROR,
                    quickFix = "fn main() {\n    println!(\"Hello, Rust!\");\n}"
                )
            )
        }
        return results
    }

    private fun analyzeCargoToml(code: String, lines: List<String>): List<Diagnostic> {
        val results = mutableListOf<Diagnostic>()
        if (!code.contains("[package]")) {
            results.add(
                Diagnostic(
                    line = 1,
                    column = 1,
                    message = "[Cargo.toml] Missing [package] section header",
                    severity = DiagnosticSeverity.ERROR,
                    quickFix = "[package]\nname = \"app\"\nversion = \"0.1.0\"\nedition = \"2021\""
                )
            )
        } else {
            if (!Regex("""(?m)^\s*name\s*=""").containsMatchIn(code)) {
                results.add(
                    Diagnostic(
                        line = 1,
                        column = 1,
                        message = "[Cargo.toml] Missing required package `name` field",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
            if (!Regex("""(?m)^\s*version\s*=""").containsMatchIn(code)) {
                results.add(
                    Diagnostic(
                        line = 1,
                        column = 1,
                        message = "[Cargo.toml] Missing required package `version` field",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
        }
        for ((idx, line) in lines.withIndex()) {
            val trimmed = line.substringBefore("#").trim()
            if (trimmed.isEmpty()) continue
            val quoteCount = trimmed.count { it == '"' }
            if (quoteCount % 2 != 0) {
                results.add(
                    Diagnostic(
                        line = idx + 1,
                        column = 1,
                        message = "[Cargo.toml] Unclosed string quote in manifest",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
        }
        return results
    }

    private fun findLineNumber(code: String, charIndex: Int): Int {
        var count = 1
        val limit = charIndex.coerceAtMost(code.length)
        for (idx in 0 until limit) {
            if (code[idx] == '\n') count++
        }
        return count
    }
}

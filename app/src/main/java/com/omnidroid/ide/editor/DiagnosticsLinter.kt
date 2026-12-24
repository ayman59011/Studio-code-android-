package com.omnidroid.ide.editor

import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.Language
import java.util.Stack

object DiagnosticsLinter {

    fun lint(code: String, language: Language): List<Diagnostic> {
        val diagnostics = mutableListOf<Diagnostic>()
        if (code.isBlank()) return emptyList()

        val lines = code.lines()

        // 1. Bracket & Structural Check
        val bracketStack = Stack<Triple<Char, Int, Int>>()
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
                        val isRustLifetime = language == Language.RUST && isRustLifetimeToken(code, i)
                        if (!isRustLifetime) {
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

                when (ch) {
                    '{', '(', '[' -> bracketStack.push(Triple(ch, curLine, curCol))
                    '}', ')', ']' -> {
                        if (bracketStack.isNotEmpty()) {
                            val top = bracketStack.pop()
                            val expected = when (top.first) {
                                '{' -> '}'
                                '(' -> ')'
                                '[' -> ']'
                                else -> ' '
                            }
                            if (ch != expected) {
                                diagnostics.add(
                                    Diagnostic(
                                        line = curLine,
                                        column = curCol,
                                        message = "Mismatched bracket: expected '$expected' for '${top.first}'",
                                        severity = DiagnosticSeverity.ERROR,
                                        quickFix = "Replace with '$expected'"
                                    )
                                )
                            }
                        } else {
                            diagnostics.add(
                                Diagnostic(
                                    line = curLine,
                                    column = curCol,
                                    message = "Unmatched closing bracket '$ch'",
                                    severity = DiagnosticSeverity.ERROR,
                                    quickFix = "Remove '$ch'"
                                )
                            )
                        }
                    }
                }
            }

            i++
            curCol++
        }

        while (bracketStack.isNotEmpty()) {
            val unclosed = bracketStack.pop()
            val expected = when (unclosed.first) {
                '{' -> '}'
                '(' -> ')'
                '[' -> ']'
                else -> ' '
            }
            diagnostics.add(
                Diagnostic(
                    line = unclosed.second,
                    column = unclosed.third,
                    message = "Unclosed bracket '${unclosed.first}'",
                    severity = DiagnosticSeverity.ERROR,
                    quickFix = if (expected != ' ') "Add '$expected'" else null
                )
            )
        }

        // Rust static analysis
        if (language == Language.RUST) {
            diagnostics.addAll(lintRust(code, lines))
        }

        // XML tag balance check
        if (language == Language.XML) {
            val sbXml = StringBuilder(code.length)
            var xi = 0
            while (xi < code.length) {
                if (code.startsWith("<!--", xi)) {
                    val closeIdx = code.indexOf("-->", xi + 4)
                    xi = if (closeIdx >= 0) closeIdx + 3 else code.length
                    sbXml.append(' ')
                } else {
                    sbXml.append(code[xi])
                    xi++
                }
            }
            val commentCleaned = sbXml.toString()
            val tagRegex = Regex("""<(/)?([a-zA-Z0-9_:\.-]+)([^>]*)(/?)>""")
            val tagStack = Stack<String>()

            for (match in tagRegex.findAll(commentCleaned)) {
                val isClosing = match.groupValues[1] == "/"
                val tagName = match.groupValues[2]
                val isSelfClosing = match.groupValues[4] == "/"

                if (tagName.startsWith("?") || tagName.startsWith("!")) continue
                if (isSelfClosing) continue

                if (isClosing) {
                    if (tagStack.isNotEmpty()) {
                        tagStack.pop()
                    }
                } else {
                    tagStack.push(tagName)
                }
            }

            if (tagStack.isNotEmpty()) {
                val unclosed = tagStack.peek()
                diagnostics.add(
                    Diagnostic(
                        line = lines.size,
                        column = 1,
                        message = "Unclosed XML element tag '<$unclosed>'",
                        severity = DiagnosticSeverity.INFO,
                        quickFix = "Add '</$unclosed>'"
                    )
                )
            }
        }

        return diagnostics.sortedBy { it.line }
    }

    internal fun isRustLifetimeToken(code: String, quoteIndex: Int): Boolean {
        val len = code.length
        if (quoteIndex + 1 >= len) return false
        if (quoteIndex > 0 && code[quoteIndex - 1] == 'b') return false
        val next = code[quoteIndex + 1]
        if (next == '\\') return false
        if (quoteIndex + 2 < len && code[quoteIndex + 2] == '\'') return false
        return next.isLetter() || next == '_'
    }

    private fun lintRust(code: String, lines: List<String>): List<Diagnostic> {
        val results = mutableListOf<Diagnostic>()
        for ((idx, raw) in lines.withIndex()) {
            val trimmed = raw.substringBefore("//").trim()
            if (trimmed.isEmpty()) continue

            if (trimmed.startsWith("use ") &&
                !trimmed.endsWith(";") &&
                !trimmed.endsWith("{") &&
                !trimmed.endsWith(",") &&
                !trimmed.endsWith("(")
            ) {
                results.add(
                    Diagnostic(
                        line = idx + 1,
                        column = raw.length.coerceAtLeast(1),
                        message = "[Rustc] Expected ';' after use import declaration",
                        severity = DiagnosticSeverity.ERROR,
                        quickFix = "Add ';'"
                    )
                )
            }

            if (trimmed.startsWith("let ") &&
                trimmed.contains("=") &&
                !trimmed.endsWith(";") &&
                !trimmed.endsWith("{") &&
                !trimmed.endsWith("(") &&
                !trimmed.endsWith("[") &&
                !trimmed.endsWith(",") &&
                !trimmed.endsWith("=") &&
                !trimmed.endsWith("+") &&
                !trimmed.endsWith("&&") &&
                !trimmed.endsWith("||") &&
                !trimmed.endsWith("\\")
            ) {
                val nextLineTrimmed = lines.drop(idx + 1).firstOrNull { it.trim().isNotEmpty() }?.trim().orEmpty()
                if (!nextLineTrimmed.startsWith(".") &&
                    !nextLineTrimmed.startsWith("?") &&
                    !nextLineTrimmed.startsWith("|") &&
                    !nextLineTrimmed.startsWith("else") &&
                    !nextLineTrimmed.startsWith("]") &&
                    !nextLineTrimmed.startsWith(")")
                ) {
                    results.add(
                        Diagnostic(
                            line = idx + 1,
                            column = raw.length.coerceAtLeast(1),
                            message = "[Rustc] Missing ';' at end of let binding",
                            severity = DiagnosticSeverity.ERROR,
                            quickFix = "Add ';'"
                        )
                    )
                }
            }

            if (trimmed.contains(".unwrap()") && !trimmed.contains("#[test]")) {
                results.add(
                    Diagnostic(
                        line = idx + 1,
                        column = (raw.indexOf(".unwrap()") + 1).coerceAtLeast(1),
                        message = "[Rust Clippy] Avoid '.unwrap()' which may panic; prefer '?' or '.expect(\"...\")'",
                        severity = DiagnosticSeverity.WARNING,
                        quickFix = "Replace with '.expect(\"value expected\")'"
                    )
                )
            }
        }
        return results
    }
}

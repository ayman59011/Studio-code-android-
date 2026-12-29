package com.omnidroid.ide.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.omnidroid.ide.model.Language
import java.util.regex.Pattern

data class EditorTheme(
    val name: String,
    val background: Color,
    val surface: Color,
    val lineNumberColor: Color,
    val currentLineBackground: Color,
    val keywordColor: Color,
    val typeColor: Color,
    val functionColor: Color,
    val stringColor: Color,
    val numberColor: Color,
    val commentColor: Color,
    val annotationColor: Color,
    val xmlTagColor: Color,
    val xmlAttributeColor: Color,
    val operatorColor: Color,
    val textColor: Color
) {
    companion object {
        val AmoledStudio = EditorTheme(
            name = "AMOLED Dark",
            background = Color(0xFF0A0E14),
            surface = Color(0xFF121824),
            lineNumberColor = Color(0xFF4C566A),
            currentLineBackground = Color(0xFF1A2332),
            keywordColor = Color(0xFFFF7043),      // Vibrant Orange/Coral
            typeColor = Color(0xFF80D8FF),         // Cyan
            functionColor = Color(0xFFFFD54F),     // Gold
            stringColor = Color(0xFFA5D6A7),       // Soft Green
            numberColor = Color(0xFFCE93D8),       // Lavender
            commentColor = Color(0xFF78909C),      // Slate Grey
            annotationColor = Color(0xFFF48FB1),   // Pink
            xmlTagColor = Color(0xFF81D4FA),       // Light Blue
            xmlAttributeColor = Color(0xFFFFB74D), // Amber
            operatorColor = Color(0xFFFFAB91),     // Coral Light
            textColor = Color(0xFFECEFF1)
        )

        val Dracula = EditorTheme(
            name = "Dracula",
            background = Color(0xFF1E1F29),
            surface = Color(0xFF282A36),
            lineNumberColor = Color(0xFF6272A4),
            currentLineBackground = Color(0xFF343746),
            keywordColor = Color(0xFFFF79C6),
            typeColor = Color(0xFF8BE9FD),
            functionColor = Color(0xFF50FA7B),
            stringColor = Color(0xFFF1FA8C),
            numberColor = Color(0xFFBD93F9),
            commentColor = Color(0xFF6272A4),
            annotationColor = Color(0xFFFFB86C),
            xmlTagColor = Color(0xFFFF79C6),
            xmlAttributeColor = Color(0xFF50FA7B),
            operatorColor = Color(0xFFFF79C6),
            textColor = Color(0xFFF8F8F2)
        )

        val MonokaiPro = EditorTheme(
            name = "Monokai Pro",
            background = Color(0xFF19181A),
            surface = Color(0xFF221F22),
            lineNumberColor = Color(0xFF5B595C),
            currentLineBackground = Color(0xFF2D2A2E),
            keywordColor = Color(0xFFFF6188),
            typeColor = Color(0xFF78DCE8),
            functionColor = Color(0xFFA9DC76),
            stringColor = Color(0xFFFFD866),
            numberColor = Color(0xFFAB9DF2),
            commentColor = Color(0xFF727072),
            annotationColor = Color(0xFFFC9867),
            xmlTagColor = Color(0xFFFF6188),
            xmlAttributeColor = Color(0xFF78DCE8),
            operatorColor = Color(0xFFFF6188),
            textColor = Color(0xFFFCFCFA)
        )
    }
}

object SyntaxHighlighter {

    private data class CachedHighlight(
        val text: String,
        val annotated: AnnotatedString
    )

    private const val MAX_CACHE_ENTRIES = 32
    private const val MAX_CACHEABLE_LENGTH = 200_000

    private val cacheLock = Any()
    private val highlightCache = object : LinkedHashMap<String, CachedHighlight>(MAX_CACHE_ENTRIES + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedHighlight>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    // Safe non-backtracking patterns (no .*? DOTALL or (\\.|[^"])* alternation)
    private val ANNOTATION_PATTERN: Pattern = Pattern.compile("@[A-Za-z0-9_]+")
    private val NUMBER_PATTERN: Pattern = Pattern.compile("\\b(0x[0-9a-fA-F]+|\\d+(?:\\.\\d+)?[fFdDlL]?)\\b")
    private val WORD_PATTERN: Pattern = Pattern.compile("\\b[A-Za-z_][A-Za-z0-9_]*\\b")

    private val XML_TAG_PATTERN: Pattern = Pattern.compile("</?[A-Za-z0-9_\\-.:]+")
    private val XML_ATTR_PATTERN: Pattern = Pattern.compile("\\b[A-Za-z0-9_\\-.:]+(?=\\=)")

    private val JSON_NUM_PATTERN: Pattern = Pattern.compile("\\b\\d+(?:\\.\\d+)?\\b")
    private val MD_HEADER_PATTERN: Pattern = Pattern.compile("^#{1,6}\\s.*$", Pattern.MULTILINE)

    private val KOTLIN_KEYWORDS = setOf(
        "package", "import", "class", "interface", "fun", "val", "var", "override",
        "private", "public", "protected", "internal", "object", "companion", "data",
        "sealed", "enum", "if", "else", "when", "for", "while", "return", "throw",
        "try", "catch", "finally", "this", "super", "null", "true", "false", "is",
        "as", "in", "by", "suspend", "inline", "crossinline", "noinline", "reified",
        "tailrec", "operator", "infix", "const", "lateinit", "typealias", "constructor",
        "init", "where", "out", "remember", "mutableStateOf", "mutableIntStateOf"
    )

    private val GRADLE_KEYWORDS = KOTLIN_KEYWORDS + setOf(
        "plugins", "android", "dependencies", "implementation", "alias",
        "namespace", "compileSdk", "targetSdk", "minSdk"
    )

    private val JAVA_KEYWORDS = setOf(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char",
        "class", "const", "continue", "default", "do", "double", "else", "enum",
        "extends", "final", "finally", "float", "for", "goto", "if", "implements",
        "import", "instanceof", "int", "interface", "long", "native", "new",
        "package", "private", "protected", "public", "return", "short", "static",
        "strictfp", "super", "switch", "synchronized", "this", "throw", "throws",
        "transient", "try", "void", "volatile", "while", "true", "false", "null"
    )

    private val DART_KEYWORDS = setOf(
        "abstract", "as", "assert", "async", "await", "break", "case", "catch",
        "class", "const", "continue", "covariant", "default", "deferred", "do",
        "dynamic", "else", "enum", "export", "extends", "extension", "external",
        "factory", "false", "final", "finally", "for", "Function", "get", "hide",
        "if", "implements", "import", "in", "interface", "is", "late", "library",
        "mixin", "new", "null", "on", "operator", "part", "required", "rethrow",
        "return", "set", "show", "static", "super", "switch", "sync", "this",
        "throw", "true", "try", "typedef", "var", "void", "while", "with", "yield",
        "setState", "runApp", "build"
    )

    private val RUST_MACRO_PATTERN: Pattern = Pattern.compile("\\b[a-z_][A-Za-z0-9_]*!")
    private val RUST_ATTR_PATTERN: Pattern = Pattern.compile("#!?\\[[^\\]\n]*\\]")
    private val RUST_LIFETIME_PATTERN: Pattern = Pattern.compile("'(?:static|[A-Za-z_][A-Za-z0-9_]*)\\b")

    private val RUST_KEYWORDS = setOf(
        "as", "async", "await", "break", "const", "continue", "crate", "dyn",
        "else", "enum", "extern", "false", "fn", "for", "if", "impl", "in",
        "let", "loop", "match", "mod", "move", "mut", "pub", "ref", "return",
        "self", "Self", "static", "struct", "super", "trait", "true", "type",
        "unsafe", "use", "where", "while", "macro_rules"
    )

    private val RUST_TYPES = setOf(
        "bool", "char", "str", "String", "Vec", "Option", "Result", "Box", "Rc",
        "Arc", "Mutex", "RwLock", "HashMap", "HashSet", "BTreeMap", "Path", "PathBuf",
        "i8", "i16", "i32", "i64", "i128", "isize",
        "u8", "u16", "u32", "u64", "u128", "usize",
        "f32", "f64", "c_void", "JNIEnv", "JObject", "JClass", "JString"
    )

    fun highlight(text: String, language: Language, theme: EditorTheme = EditorTheme.AmoledStudio): AnnotatedString {
        if (text.isEmpty()) return AnnotatedString("")

        val cacheKey = if (text.length <= MAX_CACHEABLE_LENGTH) {
            "${theme.name}|${language.name}|${text.length}|${text.hashCode()}"
        } else null

        if (cacheKey != null) {
            synchronized(cacheLock) {
                val cached = highlightCache[cacheKey]
                if (cached != null && cached.text == text) {
                    return cached.annotated
                }
            }
        }

        val result = try {
            buildAnnotatedString {
                append(text)

                // Base style
                addStyle(
                    SpanStyle(color = theme.textColor, fontFamily = FontFamily.Monospace),
                    0,
                    text.length
                )

                when (language) {
                    Language.KOTLIN -> highlightCode(text, KOTLIN_KEYWORDS, theme)
                    Language.JAVA -> highlightCode(text, JAVA_KEYWORDS, theme)
                    Language.DART -> highlightCode(text, DART_KEYWORDS, theme)
                    Language.RUST -> highlightRust(text, theme)
                    Language.XML -> highlightXml(text, theme)
                    Language.GRADLE, Language.GRADLE_KTS -> highlightCode(text, GRADLE_KEYWORDS, theme)
                    Language.JSON -> highlightJson(text, theme)
                    Language.MARKDOWN -> highlightMarkdown(text, theme)
                    Language.OTHER -> {
                        if (text.contains("[package]") || text.contains("[dependencies]")) {
                            highlightToml(text, theme)
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            AnnotatedString(text, SpanStyle(color = theme.textColor, fontFamily = FontFamily.Monospace))
        }

        if (cacheKey != null) {
            synchronized(cacheLock) {
                highlightCache[cacheKey] = CachedHighlight(text, result)
            }
        }

        return result
    }

    /**
     * Linear O(n) single-pass scanner for strings ("...", """...""", '...') and comments (//..., /*...*/).
     * Completely avoids java.util.regex recursion / StackOverflowError on Android ART.
     */
    private fun AnnotatedString.Builder.scanCodeStringsAndComments(text: String, theme: EditorTheme) {
        val n = text.length
        var i = 0
        while (i < n) {
            val ch = text[i]
            when {
                ch == '/' && i + 1 < n && text[i + 1] == '/' -> {
                    val start = i
                    i += 2
                    while (i < n && text[i] != '\n') i++
                    addStyle(SpanStyle(color = theme.commentColor, fontStyle = FontStyle.Italic), start, i)
                }
                ch == '/' && i + 1 < n && text[i + 1] == '*' -> {
                    val start = i
                    val close = text.indexOf("*/", i + 2)
                    val end = if (close >= 0) close + 2 else n
                    addStyle(SpanStyle(color = theme.commentColor, fontStyle = FontStyle.Italic), start, end)
                    i = end
                }
                ch == '"' && i + 2 < n && text[i + 1] == '"' && text[i + 2] == '"' -> {
                    val start = i
                    val close = text.indexOf("\"\"\"", i + 3)
                    val end = if (close >= 0) close + 3 else n
                    addStyle(SpanStyle(color = theme.stringColor), start, end)
                    i = end
                }
                ch == '"' || ch == '\'' -> {
                    val quote = ch
                    val start = i
                    i++
                    while (i < n) {
                        val c = text[i]
                        if (c == '\\') {
                            i += 2
                            continue
                        }
                        if (c == quote) {
                            i++
                            break
                        }
                        if (c == '\n') {
                            break
                        }
                        i++
                    }
                    addStyle(SpanStyle(color = theme.stringColor), start, i.coerceAtMost(n))
                }
                else -> i++
            }
        }
    }

    private fun AnnotatedString.Builder.highlightCode(
        text: String,
        keywords: Set<String>,
        theme: EditorTheme
    ) {
        val wordMatcher = WORD_PATTERN.matcher(text)
        while (wordMatcher.find()) {
            val word = wordMatcher.group()
            val start = wordMatcher.start()
            val end = wordMatcher.end()

            when {
                keywords.contains(word) -> {
                    addStyle(SpanStyle(color = theme.keywordColor, fontWeight = FontWeight.SemiBold), start, end)
                }
                word.firstOrNull()?.isUpperCase() == true -> {
                    addStyle(SpanStyle(color = theme.typeColor, fontWeight = FontWeight.Medium), start, end)
                }
            }
        }

        val numberMatcher = NUMBER_PATTERN.matcher(text)
        while (numberMatcher.find()) {
            addStyle(SpanStyle(color = theme.numberColor), numberMatcher.start(), numberMatcher.end())
        }

        val annotationMatcher = ANNOTATION_PATTERN.matcher(text)
        while (annotationMatcher.find()) {
            addStyle(SpanStyle(color = theme.annotationColor, fontWeight = FontWeight.Bold), annotationMatcher.start(), annotationMatcher.end())
        }

        // Apply strings and comments last so they win precedence visually over words inside strings/comments
        scanCodeStringsAndComments(text, theme)
    }

    private fun AnnotatedString.Builder.highlightRust(text: String, theme: EditorTheme) {
        val wordMatcher = WORD_PATTERN.matcher(text)
        while (wordMatcher.find()) {
            val word = wordMatcher.group()
            val start = wordMatcher.start()
            val end = wordMatcher.end()
            when {
                RUST_KEYWORDS.contains(word) -> {
                    addStyle(SpanStyle(color = theme.keywordColor, fontWeight = FontWeight.SemiBold), start, end)
                }
                RUST_TYPES.contains(word) || word.firstOrNull()?.isUpperCase() == true -> {
                    addStyle(SpanStyle(color = theme.typeColor, fontWeight = FontWeight.Medium), start, end)
                }
            }
        }

        val macroMatcher = RUST_MACRO_PATTERN.matcher(text)
        while (macroMatcher.find()) {
            addStyle(SpanStyle(color = theme.functionColor, fontWeight = FontWeight.Bold), macroMatcher.start(), macroMatcher.end())
        }

        val numberMatcher = NUMBER_PATTERN.matcher(text)
        while (numberMatcher.find()) {
            addStyle(SpanStyle(color = theme.numberColor), numberMatcher.start(), numberMatcher.end())
        }

        val attrMatcher = RUST_ATTR_PATTERN.matcher(text)
        while (attrMatcher.find()) {
            addStyle(SpanStyle(color = theme.annotationColor, fontWeight = FontWeight.Bold), attrMatcher.start(), attrMatcher.end())
        }

        val lifetimeMatcher = RUST_LIFETIME_PATTERN.matcher(text)
        while (lifetimeMatcher.find()) {
            val start = lifetimeMatcher.start()
            val end = lifetimeMatcher.end()
            // Skip char literal like 'a'
            val isCharLiteral = end < text.length && text[end] == '\''
            if (!isCharLiteral) {
                addStyle(SpanStyle(color = theme.annotationColor, fontStyle = FontStyle.Italic), start, end)
            }
        }

        scanRustStringsAndComments(text, theme)
    }

    private fun AnnotatedString.Builder.scanRustStringsAndComments(text: String, theme: EditorTheme) {
        val n = text.length
        var i = 0
        while (i < n) {
            val ch = text[i]
            when {
                ch == '/' && i + 1 < n && text[i + 1] == '/' -> {
                    val start = i
                    i += 2
                    while (i < n && text[i] != '\n') i++
                    addStyle(SpanStyle(color = theme.commentColor, fontStyle = FontStyle.Italic), start, i)
                }
                ch == '/' && i + 1 < n && text[i + 1] == '*' -> {
                    // Rust supports nested /* ... /* ... */ ... */ block comments
                    val start = i
                    var depth = 1
                    i += 2
                    while (i < n && depth > 0) {
                        if (i + 1 < n && text[i] == '/' && text[i + 1] == '*') {
                            depth++
                            i += 2
                        } else if (i + 1 < n && text[i] == '*' && text[i + 1] == '/') {
                            depth--
                            i += 2
                        } else {
                            i++
                        }
                    }
                    addStyle(SpanStyle(color = theme.commentColor, fontStyle = FontStyle.Italic), start, i.coerceAtMost(n))
                }
                ch == 'r' && (i == 0 || !text[i - 1].isLetterOrDigit()) -> {
                    var hashes = 0
                    var p = i + 1
                    while (p < n && text[p] == '#') {
                        hashes++
                        p++
                    }
                    if (p < n && text[p] == '"') {
                        val start = i
                        p++
                        val closingDelimiter = "\"" + "#".repeat(hashes)
                        val closeIdx = text.indexOf(closingDelimiter, p)
                        val end = if (closeIdx >= 0) closeIdx + closingDelimiter.length else n
                        addStyle(SpanStyle(color = theme.stringColor), start, end)
                        i = end
                    } else {
                        i++
                    }
                }
                ch == '"' -> {
                    val start = i
                    i++
                    while (i < n) {
                        val c = text[i]
                        if (c == '\\') {
                            i += 2
                            continue
                        }
                        if (c == '"') {
                            i++
                            break
                        }
                        i++
                    }
                    addStyle(SpanStyle(color = theme.stringColor), start, i.coerceAtMost(n))
                }
                ch == '\'' -> {
                    // Distinguish char literal ('x', '\n', '\u{1F600}') from Rust lifetimes ('a, 'static)
                    val isEscapeChar = i + 1 < n && text[i + 1] == '\\'
                    val isSingleChar = i + 2 < n && text[i + 2] == '\''
                    if (isEscapeChar || isSingleChar) {
                        val start = i
                        i++
                        while (i < n) {
                            val c = text[i]
                            if (c == '\\') {
                                i += 2
                                continue
                            }
                            if (c == '\'') {
                                i++
                                break
                            }
                            if (c == '\n') break
                            i++
                        }
                        addStyle(SpanStyle(color = theme.stringColor), start, i.coerceAtMost(n))
                    } else {
                        i++
                    }
                }
                else -> i++
            }
        }
    }

    private val TOML_SECTION_PATTERN: Pattern = Pattern.compile("^\\s*\\[[^\\]\n]+\\]", Pattern.MULTILINE)
    private val TOML_KEY_PATTERN: Pattern = Pattern.compile("^\\s*[A-Za-z0-9_.-]+(?=\\s*=)", Pattern.MULTILINE)

    private fun AnnotatedString.Builder.highlightToml(text: String, theme: EditorTheme) {
        val sectionMatcher = TOML_SECTION_PATTERN.matcher(text)
        while (sectionMatcher.find()) {
            addStyle(SpanStyle(color = theme.keywordColor, fontWeight = FontWeight.Bold), sectionMatcher.start(), sectionMatcher.end())
        }
        val keyMatcher = TOML_KEY_PATTERN.matcher(text)
        while (keyMatcher.find()) {
            addStyle(SpanStyle(color = theme.typeColor, fontWeight = FontWeight.Medium), keyMatcher.start(), keyMatcher.end())
        }
        val n = text.length
        var i = 0
        while (i < n) {
            val ch = text[i]
            when {
                ch == '#' -> {
                    val start = i
                    while (i < n && text[i] != '\n') i++
                    addStyle(SpanStyle(color = theme.commentColor, fontStyle = FontStyle.Italic), start, i)
                }
                ch == '"' -> {
                    val start = i
                    i++
                    while (i < n) {
                        if (text[i] == '\\') {
                            i += 2
                            continue
                        }
                        if (text[i] == '"') {
                            i++
                            break
                        }
                        if (text[i] == '\n') break
                        i++
                    }
                    addStyle(SpanStyle(color = theme.stringColor), start, i.coerceAtMost(n))
                }
                else -> i++
            }
        }
    }

    private fun AnnotatedString.Builder.highlightXml(text: String, theme: EditorTheme) {
        val tagMatcher = XML_TAG_PATTERN.matcher(text)
        while (tagMatcher.find()) {
            addStyle(SpanStyle(color = theme.xmlTagColor, fontWeight = FontWeight.Bold), tagMatcher.start(), tagMatcher.end())
        }

        val attrMatcher = XML_ATTR_PATTERN.matcher(text)
        while (attrMatcher.find()) {
            addStyle(SpanStyle(color = theme.xmlAttributeColor), attrMatcher.start(), attrMatcher.end())
        }

        // Linear scan for XML strings and <!-- ... --> comments
        val n = text.length
        var i = 0
        while (i < n) {
            val ch = text[i]
            when {
                ch == '<' && text.startsWith("<!--", i) -> {
                    val close = text.indexOf("-->", i + 4)
                    val end = if (close >= 0) close + 3 else n
                    addStyle(SpanStyle(color = theme.commentColor, fontStyle = FontStyle.Italic), i, end)
                    i = end
                }
                ch == '"' -> {
                    val start = i
                    i++
                    while (i < n && text[i] != '"') {
                        if (text[i] == '\\') i += 2 else i++
                    }
                    val end = if (i < n) i + 1 else n
                    addStyle(SpanStyle(color = theme.stringColor), start, end)
                    i = end
                }
                else -> i++
            }
        }
    }

    private fun AnnotatedString.Builder.highlightJson(text: String, theme: EditorTheme) {
        val numMatcher = JSON_NUM_PATTERN.matcher(text)
        while (numMatcher.find()) {
            addStyle(SpanStyle(color = theme.numberColor), numMatcher.start(), numMatcher.end())
        }

        val n = text.length
        var i = 0
        while (i < n) {
            if (text[i] == '"') {
                val start = i
                i++
                while (i < n) {
                    if (text[i] == '\\') {
                        i += 2
                        continue
                    }
                    if (text[i] == '"') {
                        i++
                        break
                    }
                    i++
                }
                val end = i.coerceAtMost(n)
                var lookAhead = end
                while (lookAhead < n && text[lookAhead].isWhitespace()) lookAhead++
                val isKey = lookAhead < n && text[lookAhead] == ':'
                val style = if (isKey) {
                    SpanStyle(color = theme.typeColor, fontWeight = FontWeight.Medium)
                } else {
                    SpanStyle(color = theme.stringColor)
                }
                addStyle(style, start, end)
            } else {
                i++
            }
        }
    }

    private fun AnnotatedString.Builder.highlightMarkdown(text: String, theme: EditorTheme) {
        val headerMatcher = MD_HEADER_PATTERN.matcher(text)
        while (headerMatcher.find()) {
            addStyle(SpanStyle(color = theme.keywordColor, fontWeight = FontWeight.Bold), headerMatcher.start(), headerMatcher.end())
        }

        val n = text.length
        var i = 0
        while (i < n) {
            if (text[i] == '`') {
                val start = i
                val close = text.indexOf('`', i + 1)
                if (close > start) {
                    addStyle(
                        SpanStyle(color = theme.stringColor, background = theme.currentLineBackground),
                        start,
                        close + 1
                    )
                    i = close + 1
                } else {
                    break
                }
            } else {
                i++
            }
        }
    }
}

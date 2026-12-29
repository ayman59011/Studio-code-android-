package com.omnidroid.ide.editor

import java.util.LinkedHashMap

/**
 * Pure editing helpers for auto-pairing brackets/quotes, smart Enter indentation,
 * and lightweight in-memory cursor/scroll state persistence across editor tab switches.
 */
object EditorSmartEditing {

    private val AUTO_PAIRS: Map<Char, Char> = mapOf(
        '(' to ')',
        '{' to '}',
        '[' to ']',
        '"' to '"',
        '\'' to '\''
    )

    private const val INDENT_UNIT = "    "

    /**
     * Given the old text, previous cursor, and the newly inserted single character,
     * returns `(updatedText, newCursorOffset)` when auto-pairing applies, or `null` otherwise.
     */
    fun applyAutoPair(
        prevText: String,
        prevCursor: Int,
        insertedChar: Char
    ): Pair<String, Int>? {
        val closing = AUTO_PAIRS[insertedChar] ?: return null
        val safeCursor = prevCursor.coerceIn(0, prevText.length)
        val charBefore = prevText.getOrNull(safeCursor - 1)
        val charAfter = prevText.getOrNull(safeCursor)

        // Avoid auto-pairing quotes right after an identifier char (e.g. English apostrophes or raw words)
        if ((insertedChar == '\'' || insertedChar == '"') &&
            charBefore != null &&
            (charBefore.isLetterOrDigit() || charBefore == '_')
        ) {
            return null
        }

        // Skip duplicating quote if the same quote is already right after the cursor
        if ((insertedChar == '\'' || insertedChar == '"') && charAfter == closing) {
            return null
        }

        val updated = prevText.substring(0, safeCursor) +
            insertedChar + closing +
            prevText.substring(safeCursor)
        return updated to (safeCursor + 1)
    }

    /**
     * Computes smart auto-indentation when the user inserts a newline at `prevCursor`.
     * Preserves current line indentation, adds an extra indent after `{`/`(`/`,`,
     * and splits `{|}` across three properly indented lines.
     */
    fun applySmartNewline(
        prevText: String,
        prevCursor: Int
    ): Pair<String, Int> {
        val safeCursor = prevCursor.coerceIn(0, prevText.length)
        val lineStart = prevText.lastIndexOf('\n', startIndex = (safeCursor - 1).coerceAtLeast(0))
            .let { if (it < 0 || safeCursor == 0) 0 else it + 1 }
        val lineBeforeCursor = prevText.substring(lineStart, safeCursor)
        val baseIndent = lineBeforeCursor.takeWhile { it == ' ' || it == '\t' }
        val trimmedBefore = lineBeforeCursor.trimEnd()
        val charAfter = prevText.getOrNull(safeCursor)

        val opensBlock = trimmedBefore.endsWith("{") ||
            trimmedBefore.endsWith("(") ||
            trimmedBefore.endsWith("[")

        val closingMatches = (trimmedBefore.endsWith("{") && charAfter == '}') ||
            (trimmedBefore.endsWith("(") && charAfter == ')') ||
            (trimmedBefore.endsWith("[") && charAfter == ']')

        val insert = when {
            closingMatches -> "\n$baseIndent$INDENT_UNIT\n$baseIndent"
            opensBlock -> "\n$baseIndent$INDENT_UNIT"
            else -> "\n$baseIndent"
        }

        val cursorDelta = when {
            closingMatches -> 1 + baseIndent.length + INDENT_UNIT.length
            else -> insert.length
        }

        val updated = prevText.substring(0, safeCursor) + insert + prevText.substring(safeCursor)
        return updated to (safeCursor + cursorDelta)
    }
}

/**
 * Keeps cursor offset and scroll position per fileId across tab switches (LRU-capped).
 */
object EditorViewStateStore {
    data class State(
        val cursorIndex: Int = 0,
        val verticalScroll: Int = 0,
        val horizontalScroll: Int = 0
    )

    private const val MAX_ENTRIES = 64

    private val states = object : LinkedHashMap<String, State>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, State>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    @Synchronized
    fun get(fileId: String): State? = states[fileId]

    @Synchronized
    fun put(fileId: String, state: State) {
        states[fileId] = state
    }

    @Synchronized
    fun clear() {
        states.clear()
    }
}

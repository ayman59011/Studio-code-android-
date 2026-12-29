package com.omnidroid.ide.git

/**
 * Pure parser for unified Git diffs and merge conflict markers.
 *
 * Designed for rendering colorized diff views and offering simple
 * accept-current / accept-incoming / accept-both conflict resolution.
 */
object GitDiffAndConflictParser {

    enum class DiffLineKind {
        FILE_HEADER,
        HUNK_HEADER,
        ADDED,
        REMOVED,
        CONTEXT
    }

    data class DiffLine(
        val text: String,
        val kind: DiffLineKind,
        val oldLineNumber: Int? = null,
        val newLineNumber: Int? = null
    )

    data class ParsedDiff(
        val lines: List<DiffLine>,
        val addedCount: Int,
        val removedCount: Int,
        val hunkCount: Int
    )

    enum class ConflictResolution {
        OURS,
        THEIRS,
        BOTH
    }

    data class MergeConflict(
        val startLineIndex: Int,
        val endLineIndex: Int,
        val oursLabel: String,
        val theirsLabel: String,
        val oursContent: String,
        val theirsContent: String
    )

    private val HUNK_HEADER_REGEX = Regex("""^@@\s+-(\d+)(?:,\d+)?\s+\+(\d+)(?:,\d+)?\s+@@""")

    fun parseUnifiedDiff(rawDiff: String): ParsedDiff {
        if (rawDiff.isBlank()) {
            return ParsedDiff(emptyList(), 0, 0, 0)
        }

        val out = ArrayList<DiffLine>()
        var oldLine = 0
        var newLine = 0
        var added = 0
        var removed = 0
        var hunks = 0

        for (line in rawDiff.lines()) {
            when {
                line.startsWith("diff --git") ||
                    line.startsWith("index ") ||
                    line.startsWith("--- ") ||
                    line.startsWith("+++ ") -> {
                    out.add(DiffLine(line, DiffLineKind.FILE_HEADER))
                }
                line.startsWith("@@ ") -> {
                    hunks++
                    val match = HUNK_HEADER_REGEX.find(line)
                    if (match != null) {
                        oldLine = match.groupValues[1].toIntOrNull() ?: 0
                        newLine = match.groupValues[2].toIntOrNull() ?: 0
                    }
                    out.add(DiffLine(line, DiffLineKind.HUNK_HEADER))
                }
                line.startsWith("+") -> {
                    added++
                    out.add(DiffLine(line, DiffLineKind.ADDED, newLineNumber = newLine))
                    newLine++
                }
                line.startsWith("-") -> {
                    removed++
                    out.add(DiffLine(line, DiffLineKind.REMOVED, oldLineNumber = oldLine))
                    oldLine++
                }
                else -> {
                    val o = if (oldLine > 0) oldLine else null
                    val n = if (newLine > 0) newLine else null
                    out.add(DiffLine(line, DiffLineKind.CONTEXT, oldLineNumber = o, newLineNumber = n))
                    if (oldLine > 0) oldLine++
                    if (newLine > 0) newLine++
                }
            }
        }

        return ParsedDiff(out, added, removed, hunks)
    }

    fun parseMergeConflicts(content: String): List<MergeConflict> {
        val lines = content.lines()
        val conflicts = ArrayList<MergeConflict>()
        var i = 0
        while (i < lines.size) {
            if (lines[i].startsWith("<<<<<<<")) {
                val startIdx = i
                val oursLabel = lines[i].removePrefix("<<<<<<<").trim()
                val oursLines = ArrayList<String>()
                i++
                while (i < lines.size && !lines[i].startsWith("=======")) {
                    oursLines.add(lines[i])
                    i++
                }
                if (i >= lines.size) break // malformed conflict without separator
                i++ // skip =======
                val theirsLines = ArrayList<String>()
                while (i < lines.size && !lines[i].startsWith(">>>>>>>")) {
                    theirsLines.add(lines[i])
                    i++
                }
                if (i >= lines.size) break // malformed conflict without closing marker
                val theirsLabel = lines[i].removePrefix(">>>>>>>").trim()
                conflicts.add(
                    MergeConflict(
                        startLineIndex = startIdx,
                        endLineIndex = i,
                        oursLabel = oursLabel,
                        theirsLabel = theirsLabel,
                        oursContent = oursLines.joinToString("\n"),
                        theirsContent = theirsLines.joinToString("\n")
                    )
                )
            }
            i++
        }
        return conflicts
    }

    fun resolveConflict(
        content: String,
        conflict: MergeConflict,
        resolution: ConflictResolution
    ): String {
        val lines = content.lines().toMutableList()
        if (conflict.startLineIndex < 0 || conflict.endLineIndex >= lines.size ||
            conflict.startLineIndex > conflict.endLineIndex
        ) {
            return content
        }
        val replacement = when (resolution) {
            ConflictResolution.OURS -> if (conflict.oursContent.isEmpty()) emptyList() else conflict.oursContent.lines()
            ConflictResolution.THEIRS -> if (conflict.theirsContent.isEmpty()) emptyList() else conflict.theirsContent.lines()
            ConflictResolution.BOTH -> buildList {
                if (conflict.oursContent.isNotEmpty()) addAll(conflict.oursContent.lines())
                if (conflict.theirsContent.isNotEmpty()) addAll(conflict.theirsContent.lines())
            }
        }
        val head = lines.subList(0, conflict.startLineIndex).toList()
        val tail = lines.subList(conflict.endLineIndex + 1, lines.size).toList()
        return (head + replacement + tail).joinToString("\n")
    }
}

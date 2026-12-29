package com.omnidroid.ide.git

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GitDiffAndConflictParserTest {

    @Test
    fun parseUnifiedDiff_classifiesLinesAndTracksLineNumbers() {
        val diff = """
            diff --git a/Main.kt b/Main.kt
            --- a/Main.kt
            +++ b/Main.kt
            @@ -10,3 +10,4 @@
             val a = 1
            -val b = 2
            +val b = 3
            +val c = 4
        """.trimIndent()

        val parsed = GitDiffAndConflictParser.parseUnifiedDiff(diff)
        assertEquals(1, parsed.hunkCount)
        assertEquals(2, parsed.addedCount)
        assertEquals(1, parsed.removedCount)

        val addedLines = parsed.lines.filter { it.kind == GitDiffAndConflictParser.DiffLineKind.ADDED }
        assertEquals(11, addedLines[0].newLineNumber)
        assertEquals(12, addedLines[1].newLineNumber)

        val removedLines = parsed.lines.filter { it.kind == GitDiffAndConflictParser.DiffLineKind.REMOVED }
        assertEquals(11, removedLines[0].oldLineNumber)
    }

    @Test
    fun parseAndResolveMergeConflicts_supportsOursTheirsAndBoth() {
        val content = """
            header
            <<<<<<< HEAD
            val mode = "local"
            =======
            val mode = "remote"
            >>>>>>> feature/branch
            footer
        """.trimIndent()

        val conflicts = GitDiffAndConflictParser.parseMergeConflicts(content)
        assertEquals(1, conflicts.size)
        val c = conflicts.first()
        assertEquals("HEAD", c.oursLabel)
        assertEquals("feature/branch", c.theirsLabel)

        val ours = GitDiffAndConflictParser.resolveConflict(content, c, GitDiffAndConflictParser.ConflictResolution.OURS)
        assertEquals("header\nval mode = \"local\"\nfooter", ours)

        val theirs = GitDiffAndConflictParser.resolveConflict(content, c, GitDiffAndConflictParser.ConflictResolution.THEIRS)
        assertEquals("header\nval mode = \"remote\"\nfooter", theirs)

        val both = GitDiffAndConflictParser.resolveConflict(content, c, GitDiffAndConflictParser.ConflictResolution.BOTH)
        assertTrue(both.contains("val mode = \"local\""))
        assertTrue(both.contains("val mode = \"remote\""))
    }
}

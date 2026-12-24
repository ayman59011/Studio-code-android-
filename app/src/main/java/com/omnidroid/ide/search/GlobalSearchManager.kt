package com.omnidroid.ide.search

import com.omnidroid.ide.model.IdeFile

data class GlobalSearchMatch(
    val file: IdeFile,
    val lineNumber: Int,
    val columnNumber: Int,
    val lineContent: String,
    val matchText: String,
    val startIndexInLine: Int,
    val endIndexInLine: Int
)

data class GlobalSearchResult(
    val file: IdeFile,
    val matches: List<GlobalSearchMatch>
) {
    val count: Int get() = matches.size
}

object GlobalSearchManager {

    fun searchInProject(
        query: String,
        files: List<IdeFile>,
        matchCase: Boolean = false,
        wholeWord: Boolean = false,
        isRegex: Boolean = false,
        filePattern: String = ""
    ): List<GlobalSearchResult> {
        if (query.isBlank()) return emptyList()

        val results = mutableListOf<GlobalSearchResult>()
        val pattern = buildRegex(query, matchCase, wholeWord, isRegex) ?: return emptyList()

        val filteredFiles = if (filePattern.isBlank() || filePattern == "*") {
            files
        } else {
            val exts = filePattern.split(",").map { it.trim().removePrefix("*.") }
            files.filter { file -> exts.any { ext -> file.name.endsWith(".$ext", ignoreCase = true) } }
        }

        for (file in filteredFiles) {
            val lines = file.content.lines()
            val fileMatches = mutableListOf<GlobalSearchMatch>()

            for ((idx, line) in lines.withIndex()) {
                val lineNum = idx + 1
                val matchesInLine = pattern.findAll(line)
                for (m in matchesInLine) {
                    fileMatches.add(
                        GlobalSearchMatch(
                            file = file,
                            lineNumber = lineNum,
                            columnNumber = m.range.first + 1,
                            lineContent = line,
                            matchText = m.value,
                            startIndexInLine = m.range.first,
                            endIndexInLine = m.range.last + 1
                        )
                    )
                }
            }

            if (fileMatches.isNotEmpty()) {
                results.add(GlobalSearchResult(file, fileMatches))
            }
        }

        return results
    }

    fun replaceAll(
        query: String,
        replacement: String,
        files: List<IdeFile>,
        matchCase: Boolean = false,
        wholeWord: Boolean = false,
        isRegex: Boolean = false,
        filePattern: String = ""
    ): Pair<List<IdeFile>, Int> {
        val pattern = buildRegex(query, matchCase, wholeWord, isRegex) ?: return Pair(files, 0)
        var totalReplaced = 0
        val updatedFiles = mutableListOf<IdeFile>()

        for (file in files) {
            val matchCount = pattern.findAll(file.content).count()
            if (matchCount > 0) {
                totalReplaced += matchCount
                val newContent = pattern.replace(file.content, replacement)
                updatedFiles.add(file.copy(content = newContent))
            } else {
                updatedFiles.add(file)
            }
        }

        return Pair(updatedFiles, totalReplaced)
    }

    private fun buildRegex(query: String, matchCase: Boolean, wholeWord: Boolean, isRegex: Boolean): Regex? {
        return try {
            val raw = if (isRegex) query else Regex.escape(query)
            val patternStr = if (wholeWord) "\\b$raw\\b" else raw
            val options = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
            Regex(patternStr, options)
        } catch (_: Exception) {
            null
        }
    }
}

package com.omnidroid.ide.editor

import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.Language

/**
 * Lightweight cross-file workspace indexer for autocomplete suggestions.
 *
 * Indexes classes, functions, variables, and Android XML resources across project files
 * so typing in one file suggests symbols and `R.*` resources declared in other files.
 */
object WorkspaceSymbolIndex {

    private val BINARY_EXTENSIONS = setOf("jar", "aar", "so", "png", "jpg", "jpeg", "webp", "ico", "dex", "apk", "aab")
    private val XML_ID_DEF_REGEX = Regex("android:id=\"@\\+id/([A-Za-z0-9_]+)\"")
    private val XML_STRING_DEF_REGEX = Regex("<string\\s+name=\"([A-Za-z0-9_]+)\"")
    private val XML_COLOR_DEF_REGEX = Regex("<color\\s+name=\"([A-Za-z0-9_]+)\"")
    private val LAYOUT_PATH_REGEX = Regex("""res/layout/([A-Za-z0-9_]+)\.xml$""")

    private const val MAX_INDEXED_FILES = 200
    private const val MAX_INDEXED_FILE_BYTES = 128_000

    fun indexSymbols(
        files: List<IdeFile>,
        activeLanguage: Language,
        excludeFileId: String? = null
    ): List<CodeCompletionItem> {
        if (files.isEmpty()) return emptyList()
        val results = ArrayList<CodeCompletionItem>(64)

        var processed = 0
        for (file in files) {
            if (processed >= MAX_INDEXED_FILES) break
            if (file.isDirectory) continue
            if (excludeFileId != null && file.id == excludeFileId) continue
            val ext = file.name.substringAfterLast('.', "").lowercase()
            if (ext in BINARY_EXTENSIONS) continue
            if (file.content.length > MAX_INDEXED_FILE_BYTES) continue
            processed++

            val isAndroidCode = activeLanguage == Language.KOTLIN || activeLanguage == Language.JAVA
            val sameFamily = file.language == activeLanguage ||
                (isAndroidCode && (file.language == Language.KOTLIN || file.language == Language.JAVA))

            if (sameFamily && file.language != Language.XML) {
                CodeCompletionEngine.extractDocumentSymbols(file.content, file.language).forEach { sym ->
                    results.add(sym.copy(detail = "${sym.detail} • ${file.name}"))
                }
            }

            if (file.language == Language.XML) {
                indexXmlResources(file, activeLanguage, results)
            }
        }

        return results.distinctBy { it.label }
    }

    private fun indexXmlResources(
        file: IdeFile,
        activeLanguage: Language,
        out: MutableList<CodeCompletionItem>
    ) {
        val isCode = activeLanguage == Language.KOTLIN || activeLanguage == Language.JAVA
        val isXml = activeLanguage == Language.XML
        if (!isCode && !isXml) return

        val layoutMatch = LAYOUT_PATH_REGEX.find(file.path.replace('\\', '/'))
        if (layoutMatch != null) {
            val layoutName = layoutMatch.groupValues[1]
            if (isCode) {
                out.add(CodeCompletionItem("R.layout.$layoutName", "R.layout.$layoutName", "layout • ${file.name}", CompletionItemKind.RESOURCE))
            } else {
                out.add(CodeCompletionItem("@layout/$layoutName", "@layout/$layoutName", "layout • ${file.name}", CompletionItemKind.RESOURCE))
            }
        }

        for (m in XML_ID_DEF_REGEX.findAll(file.content)) {
            val id = m.groupValues[1]
            if (isCode) {
                out.add(CodeCompletionItem("R.id.$id", "R.id.$id", "id • ${file.name}", CompletionItemKind.RESOURCE))
            } else {
                out.add(CodeCompletionItem("@id/$id", "@id/$id", "id • ${file.name}", CompletionItemKind.RESOURCE))
            }
        }

        for (m in XML_STRING_DEF_REGEX.findAll(file.content)) {
            val name = m.groupValues[1]
            if (isCode) {
                out.add(CodeCompletionItem("R.string.$name", "R.string.$name", "string • ${file.name}", CompletionItemKind.RESOURCE))
            } else {
                out.add(CodeCompletionItem("@string/$name", "@string/$name", "string • ${file.name}", CompletionItemKind.RESOURCE))
            }
        }

        for (m in XML_COLOR_DEF_REGEX.findAll(file.content)) {
            val name = m.groupValues[1]
            if (isCode) {
                out.add(CodeCompletionItem("R.color.$name", "R.color.$name", "color • ${file.name}", CompletionItemKind.RESOURCE))
            } else {
                out.add(CodeCompletionItem("@color/$name", "@color/$name", "color • ${file.name}", CompletionItemKind.RESOURCE))
            }
        }
    }
}

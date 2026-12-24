package com.omnidroid.ide.designer

import androidx.compose.ui.graphics.Color
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.ui.theme.parseHexColor
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.util.concurrent.atomic.AtomicLong

/**
 * Bidirectional Android layout XML parser and serializer.
 *
 * Uses [XmlPullParser] with `FEATURE_PROCESS_NAMESPACES = false` so literal attribute
 * prefixes (`xmlns:android`, `xmlns:app`, `android:*`, `app:*`, `tools:*`) and their
 * exact declaration order are preserved across Code <-> Design round-trips.
 */
object LayoutXmlEngine {

    private val uidCounter = AtomicLong(1L)

    fun nextUid(): String = "node_${uidCounter.getAndIncrement()}"

    fun isAndroidLayoutFile(file: IdeFile?): Boolean {
        if (file == null || file.isDirectory) return false
        val normalized = file.path.replace('\\', '/').lowercase()
        val isXml = file.name.endsWith(".xml", ignoreCase = true)
        return isXml && (normalized.contains("/res/layout") || normalized.startsWith("res/layout"))
    }

    fun isContainerTag(tagName: String): Boolean {
        val simple = tagName.substringAfterLast('.')
        return simple in CONTAINER_SIMPLE_NAMES ||
            simple.endsWith("Layout") ||
            simple.endsWith("Group") ||
            simple.contains("ScrollView") ||
            simple.contains("CardView") ||
            simple.contains("DrawerLayout") ||
            simple.contains("ViewPager")
    }

    private val CONTAINER_SIMPLE_NAMES = setOf(
        "LinearLayout",
        "FrameLayout",
        "RelativeLayout",
        "ConstraintLayout",
        "CoordinatorLayout",
        "ScrollView",
        "HorizontalScrollView",
        "NestedScrollView",
        "CardView",
        "MaterialCardView",
        "RadioGroup",
        "TableLayout",
        "TableRow",
        "GridLayout",
        "Toolbar",
        "MaterialToolbar",
        "AppBarLayout",
        "CollapsingToolbarLayout",
        "SwipeRefreshLayout"
    )

    fun parse(xml: String): LayoutParseResult {
        val trimmed = xml.trim()
        val hasXmlDecl = trimmed.startsWith("<?xml")
        if (trimmed.isEmpty()) {
            return LayoutParseResult.Empty(hasXmlDecl)
        }

        return try {
            val factory = XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = false
            }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            val stack = ArrayDeque<MutableNode>()
            var root: MutableNode? = null

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val attrs = LinkedHashMap<String, String>(parser.attributeCount)
                        for (i in 0 until parser.attributeCount) {
                            val name = parser.getAttributeName(i)
                            val value = parser.getAttributeValue(i) ?: ""
                            attrs[name] = value
                        }
                        val node = MutableNode(
                            uid = nextUid(),
                            tagName = parser.name,
                            attributes = attrs,
                            sourceLine = parser.lineNumber.coerceAtLeast(1)
                        )
                        if (stack.isEmpty()) {
                            if (root != null) {
                                return LayoutParseResult.Error(
                                    message = "Multiple root elements found in layout XML.",
                                    line = parser.lineNumber.coerceAtLeast(1),
                                    column = parser.columnNumber.coerceAtLeast(1)
                                )
                            }
                            root = node
                        } else {
                            stack.last().children.add(node)
                        }
                        stack.addLast(node)
                    }
                    XmlPullParser.END_TAG -> {
                        if (stack.isEmpty()) {
                            return LayoutParseResult.Error(
                                message = "Unexpected closing tag </${parser.name}>.",
                                line = parser.lineNumber.coerceAtLeast(1),
                                column = parser.columnNumber.coerceAtLeast(1)
                            )
                        }
                        val top = stack.removeLast()
                        if (top.tagName != parser.name) {
                            return LayoutParseResult.Error(
                                message = "Mismatched tag: expected </${top.tagName}>, found </${parser.name}>.",
                                line = parser.lineNumber.coerceAtLeast(1),
                                column = parser.columnNumber.coerceAtLeast(1)
                            )
                        }
                    }
                }
                eventType = parser.next()
            }

            if (stack.isNotEmpty()) {
                val unclosed = stack.last()
                return LayoutParseResult.Error(
                    message = "Unclosed element <${unclosed.tagName}>.",
                    line = unclosed.sourceLine,
                    column = 1
                )
            }

            val finalRoot = root?.toImmutable()
            if (finalRoot == null) {
                LayoutParseResult.Empty(hasXmlDecl)
            } else {
                LayoutParseResult.Success(finalRoot, hasXmlDecl)
            }
        } catch (e: Exception) {
            val rawMsg = e.message?.substringBefore('\n')?.trim().orEmpty()
                .ifBlank { "Invalid XML syntax." }
            val lineMatch = Regex("""line[:\s]+(\d+)""", RegexOption.IGNORE_CASE).find(rawMsg)
            val colMatch = Regex("""column[:\s]+(\d+)""", RegexOption.IGNORE_CASE).find(rawMsg)
            LayoutParseResult.Error(
                message = rawMsg,
                line = lineMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1,
                column = colMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1
            )
        }
    }

    /**
     * Serializes a [LayoutNode] tree back to cleanly formatted Android XML.
     * Automatically ensures `xmlns:android` exists on the root element and `xmlns:app`
     * is added if any descendant uses an `app:` attribute.
     */
    fun serialize(root: LayoutNode, includeXmlDeclaration: Boolean = true): String {
        val sb = StringBuilder()
        if (includeXmlDeclaration) {
            sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        }
        val usesAppNs = hasAttributePrefix(root, "app:")
        val usesToolsNs = hasAttributePrefix(root, "tools:")

        val rootAttrs = LinkedHashMap<String, String>()
        if (!root.attributes.containsKey("xmlns:android")) {
            rootAttrs["xmlns:android"] = "http://schemas.android.com/apk/res/android"
        }
        root.attributes.forEach { (k, v) -> rootAttrs[k] = v }
        if (usesAppNs && !rootAttrs.containsKey("xmlns:app")) {
            rootAttrs["xmlns:app"] = "http://schemas.android.com/apk/res-auto"
        }
        if (usesToolsNs && !rootAttrs.containsKey("xmlns:tools")) {
            rootAttrs["xmlns:tools"] = "http://schemas.android.com/tools"
        }

        val normalizedRoot = root.copy(attributes = rootAttrs)
        writeNode(sb, normalizedRoot, indentLevel = 0)
        sb.append('\n')
        return sb.toString()
    }

    private fun hasAttributePrefix(node: LayoutNode, prefix: String): Boolean {
        if (node.attributes.keys.any { it.startsWith(prefix) }) return true
        return node.children.any { hasAttributePrefix(it, prefix) }
    }

    private fun writeNode(sb: StringBuilder, node: LayoutNode, indentLevel: Int) {
        val indent = "    ".repeat(indentLevel)
        val attrIndent = "$indent    "

        sb.append(indent).append('<').append(node.tagName)

        if (node.attributes.isNotEmpty()) {
            val entries = node.attributes.entries.toList()
            entries.forEachIndexed { index, (key, value) ->
                sb.append('\n')
                    .append(attrIndent)
                    .append(key)
                    .append("=\"")
                    .append(escapeXmlAttr(value))
                    .append('"')
                if (index == entries.lastIndex) {
                    // Closing bracket handled below
                }
            }
        }

        if (node.children.isEmpty()) {
            sb.append(" />")
        } else {
            sb.append(">\n")
            node.children.forEachIndexed { idx, child ->
                writeNode(sb, child, indentLevel + 1)
                sb.append('\n')
                if (idx != node.children.lastIndex) {
                    // Single blank line between sibling elements for readability
                    sb.append('\n')
                }
            }
            sb.append(indent).append("</").append(node.tagName).append('>')
        }
    }

    fun escapeXmlAttr(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> append(ch)
            }
        }
    }

    fun escapeXmlText(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                else -> append(ch)
            }
        }
    }

    fun createStarterRoot(tagName: String = "LinearLayout"): LayoutNode {
        val attrs = LinkedHashMap<String, String>().apply {
            put("xmlns:android", "http://schemas.android.com/apk/res/android")
            put("android:layout_width", "match_parent")
            put("android:layout_height", "match_parent")
            if (tagName == "LinearLayout") {
                put("android:orientation", "vertical")
            }
            put("android:padding", "16dp")
        }
        return LayoutNode(uid = nextUid(), tagName = tagName, attributes = attrs)
    }

    // ---- Tree mutation helpers (immutable) ----

    fun findByUid(root: LayoutNode?, uid: String?): LayoutNode? {
        if (root == null || uid == null) return null
        if (root.uid == uid) return root
        for (child in root.children) {
            findByUid(child, uid)?.let { return it }
        }
        return null
    }

    fun findParentOf(root: LayoutNode?, targetUid: String): LayoutNode? {
        if (root == null) return null
        if (root.children.any { it.uid == targetUid }) return root
        for (child in root.children) {
            findParentOf(child, targetUid)?.let { return it }
        }
        return null
    }

    fun collectAllIds(root: LayoutNode?): Set<String> {
        val ids = mutableSetOf<String>()
        fun walk(n: LayoutNode) {
            if (n.cleanId.isNotBlank()) ids.add(n.cleanId)
            n.children.forEach(::walk)
        }
        if (root != null) walk(root)
        return ids
    }

    fun generateUniqueId(base: String, existingIds: Set<String>): String {
        val sanitized = base.substringAfterLast('.')
            .replace(Regex("[^A-Za-z0-9_]"), "")
            .replaceFirstChar { it.lowercaseChar() }
            .ifBlank { "view" }
        var index = 1
        while (existingIds.contains("${sanitized}_$index")) {
            index++
        }
        return "${sanitized}_$index"
    }

    fun updateNode(root: LayoutNode, targetUid: String, transform: (LayoutNode) -> LayoutNode): LayoutNode {
        if (root.uid == targetUid) return transform(root)
        if (root.children.isEmpty()) return root
        val nextChildren = root.children.map { updateNode(it, targetUid, transform) }
        return if (nextChildren == root.children) root else root.copy(children = nextChildren)
    }

    fun deleteNode(root: LayoutNode, targetUid: String): LayoutNode {
        if (root.uid == targetUid) return root // Root node is protected from accidental deletion
        val filtered = root.children.filterNot { it.uid == targetUid }.map { deleteNode(it, targetUid) }
        return if (filtered == root.children) root else root.copy(children = filtered)
    }

    fun moveSibling(root: LayoutNode, targetUid: String, delta: Int): LayoutNode {
        val idx = root.children.indexOfFirst { it.uid == targetUid }
        if (idx >= 0) {
            val newIdx = (idx + delta).coerceIn(0, root.children.lastIndex)
            if (newIdx == idx) return root
            val mutable = root.children.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(newIdx, item)
            return root.copy(children = mutable)
        }
        val nextChildren = root.children.map { moveSibling(it, targetUid, delta) }
        return if (nextChildren == root.children) root else root.copy(children = nextChildren)
    }

    fun duplicateNode(root: LayoutNode, targetUid: String): Pair<LayoutNode, String?> {
        val existingIds = collectAllIds(root).toMutableSet()
        var duplicatedUid: String? = null

        fun cloneWithUniqueIds(node: LayoutNode): LayoutNode {
            val newUid = nextUid()
            val nextAttrs = LinkedHashMap(node.attributes)
            val oldId = node.cleanId
            if (oldId.isNotBlank()) {
                val base = oldId.replace(Regex("""_\d+$"""), "")
                val freshId = generateUniqueId(base, existingIds)
                existingIds.add(freshId)
                nextAttrs["android:id"] = "@+id/$freshId"
            }
            return LayoutNode(
                uid = newUid,
                tagName = node.tagName,
                attributes = nextAttrs,
                children = node.children.map(::cloneWithUniqueIds),
                sourceLine = node.sourceLine
            )
        }

        fun insertAfter(node: LayoutNode): LayoutNode {
            val idx = node.children.indexOfFirst { it.uid == targetUid }
            if (idx >= 0) {
                val cloned = cloneWithUniqueIds(node.children[idx])
                duplicatedUid = cloned.uid
                val mutable = node.children.toMutableList()
                mutable.add(idx + 1, cloned)
                return node.copy(children = mutable)
            }
            return node.copy(children = node.children.map(::insertAfter))
        }

        return insertAfter(root) to duplicatedUid
    }

    fun upsertStringResource(xmlContent: String, key: String, value: String): String {
        val escaped = escapeXmlText(value)
        val existingRegex = Regex("""<string\s+name=["']${Regex.escape(key)}["'][^>]*>.*?</string>""", RegexOption.DOT_MATCHES_ALL)
        val newTag = "<string name=\"$key\">$escaped</string>"
        return when {
            existingRegex.containsMatchIn(xmlContent) -> xmlContent.replace(existingRegex, newTag)
            xmlContent.contains("</resources>") -> xmlContent.replace("</resources>", "    $newTag\n</resources>")
            else -> "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n    $newTag\n</resources>\n"
        }
    }

    fun upsertColorResource(xmlContent: String, key: String, hexValue: String): String {
        val normalizedHex = if (hexValue.startsWith("#")) hexValue else "#$hexValue"
        val existingRegex = Regex("""<color\s+name=["']${Regex.escape(key)}["'][^>]*>.*?</color>""", RegexOption.DOT_MATCHES_ALL)
        val newTag = "<color name=\"$key\">$normalizedHex</color>"
        return when {
            existingRegex.containsMatchIn(xmlContent) -> xmlContent.replace(existingRegex, newTag)
            xmlContent.contains("</resources>") -> xmlContent.replace("</resources>", "    $newTag\n</resources>")
            else -> "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n    $newTag\n</resources>\n"
        }
    }

    private class MutableNode(
        val uid: String,
        val tagName: String,
        val attributes: LinkedHashMap<String, String>,
        val sourceLine: Int,
        val children: MutableList<MutableNode> = mutableListOf()
    ) {
        fun toImmutable(): LayoutNode = LayoutNode(
            uid = uid,
            tagName = tagName,
            attributes = LinkedHashMap(attributes),
            children = children.map { it.toImmutable() },
            sourceLine = sourceLine
        )
    }
}

/**
 * Resolves `@string/`, `@color/`, `@dimen/`, and dimension literals for live preview rendering.
 */
object LayoutResourceResolver {

    private val stringRegex = Regex("""<string\s+name=["']([^"']+)["'][^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
    private val colorRegex = Regex("""<color\s+name=["']([^"']+)["'][^>]*>\s*([^<\s]+)\s*</color>""")
    private val dimenRegex = Regex("""<dimen\s+name=["']([^"']+)["'][^>]*>\s*([^<\s]+)\s*</dimen>""")
    private val numericRegex = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*(dp|dip|sp|px)?\s*$""", RegexOption.IGNORE_CASE)

    fun buildContext(projectName: String, files: List<IdeFile>): LayoutResourceContext {
        val strings = linkedMapOf<String, String>()
        val colors = linkedMapOf<String, String>()
        val dimens = linkedMapOf<String, String>()
        val drawables = linkedSetOf<String>()
        var isDarkDefault = false

        for (file in files) {
            if (file.isDirectory) continue
            val path = file.path.replace('\\', '/').lowercase()
            when {
                path.contains("/res/values") && file.name.endsWith(".xml", ignoreCase = true) -> {
                    val isNightValues = path.contains("values-night")
                    if (!isNightValues) {
                        stringRegex.findAll(file.content).forEach { m ->
                            strings[m.groupValues[1]] = unescapeXml(m.groupValues[2].trim())
                        }
                        colorRegex.findAll(file.content).forEach { m ->
                            colors[m.groupValues[1]] = m.groupValues[2].trim()
                        }
                        dimenRegex.findAll(file.content).forEach { m ->
                            dimens[m.groupValues[1]] = m.groupValues[2].trim()
                        }
                        if (file.name.contains("theme", ignoreCase = true) &&
                            file.content.contains("Theme.Material", ignoreCase = true) &&
                            !file.content.contains("Light", ignoreCase = true)
                        ) {
                            isDarkDefault = true
                        }
                    }
                }
                (path.contains("/res/drawable") || path.contains("/res/mipmap")) -> {
                    drawables.add(file.name.substringBeforeLast('.'))
                }
            }
        }

        return LayoutResourceContext(
            appName = strings["app_name"] ?: projectName,
            strings = strings,
            colors = colors,
            dimens = dimens,
            drawables = drawables,
            isDarkThemeDefault = isDarkDefault
        )
    }

    fun resolveString(raw: String?, ctx: LayoutResourceContext): String {
        if (raw.isNullOrEmpty()) return ""
        return if (raw.startsWith("@string/")) {
            val key = raw.removePrefix("@string/")
            ctx.strings[key] ?: "[$key]"
        } else {
            unescapeXml(raw)
        }
    }

    fun resolveColor(raw: String?, ctx: LayoutResourceContext, fallback: Color): Color {
        if (raw.isNullOrBlank()) return fallback
        val value = raw.trim()
        return when {
            value.startsWith("@color/") -> {
                val key = value.removePrefix("@color/")
                val resolved = ctx.colors[key] ?: return fallback
                parseHexColor(resolved, fallback)
            }
            value.startsWith("@android:color/") -> when (value.removePrefix("@android:color/")) {
                "white" -> Color.White
                "black" -> Color.Black
                "transparent" -> Color.Transparent
                "darker_gray" -> Color(0xFFAAAAAA)
                "holo_blue_light" -> Color(0xFF33B5E5)
                "holo_blue_dark" -> Color(0xFF0099CC)
                "holo_green_light" -> Color(0xFF99CC00)
                "holo_red_light" -> Color(0xFFFF4444)
                else -> fallback
            }
            value.startsWith("#") -> parseHexColor(value, fallback)
            else -> fallback
        }
    }

    fun resolveDimensionDp(raw: String?, ctx: LayoutResourceContext, fallback: Float = 0f): Float {
        if (raw.isNullOrBlank()) return fallback
        val candidate = if (raw.startsWith("@dimen/")) {
            val key = raw.removePrefix("@dimen/")
            ctx.dimens[key] ?: return fallback
        } else {
            raw
        }
        val match = numericRegex.find(candidate) ?: return fallback
        val number = match.groupValues[1].toFloatOrNull() ?: return fallback
        val unit = match.groupValues[2].lowercase()
        return if (unit == "px") number / 2.5f else number
    }

    private fun unescapeXml(text: String): String = text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}

package com.omnidroid.ide.compiler

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full Android Binary XML (`RES_XML_TYPE` 0x0003) Compiler for layouts, drawables,
 * vector graphics, adaptive icons, menus, and `AndroidManifest.xml`.
 *
 * Encodes `ResStringPool` (UTF-8), `ResXmlResourceMap` (`android.R.attr.*`),
 * sorted attribute entries, typed references (`@string/`, `@color/`, `@style/`,
 * `@drawable/`, `@mipmap/`, `@+id/`, `@android:*`), dimensions (`dp`/`sp`/`px`),
 * colors (`#AARRGGBB`), floats, booleans, and enum/flag bitmasks.
 */
object AndroidBinaryXmlCompiler {

    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private const val AUTO_NS = "http://schemas.android.com/apk/res-auto"

    private const val TYPE_REFERENCE = 0x01
    private const val TYPE_STRING = 0x03
    private const val TYPE_FLOAT = 0x04
    private const val TYPE_DIMENSION = 0x05
    private const val TYPE_INT_DEC = 0x10
    private const val TYPE_INT_HEX = 0x11
    private const val TYPE_INT_BOOLEAN = 0x12
    private const val TYPE_INT_COLOR_ARGB8 = 0x1c

    // Exact android.R.attr constants verified against SDK android.jar
    private val ANDROID_ATTR_IDS: Map<String, Int> = mapOf(
        "theme" to 0x01010000,
        "label" to 0x01010001,
        "icon" to 0x01010002,
        "name" to 0x01010003,
        "debuggable" to 0x0101000f,
        "exported" to 0x01010010,
        "enabled" to 0x0101000e,
        "screenOrientation" to 0x0101001e,
        "configChanges" to 0x0101001f,
        "value" to 0x01010024,
        "windowBackground" to 0x01010054,
        "windowNoTitle" to 0x01010056,
        "textSize" to 0x01010095,
        "typeface" to 0x01010096,
        "textStyle" to 0x01010097,
        "textColor" to 0x01010098,
        "textColorHint" to 0x0101009a,
        "ellipsize" to 0x010100ab,
        "gravity" to 0x010100af,
        "layout_gravity" to 0x010100b3,
        "orientation" to 0x010100c4,
        "id" to 0x010100d0,
        "tag" to 0x010100d1,
        "background" to 0x010100d4,
        "padding" to 0x010100d5,
        "paddingLeft" to 0x010100d6,
        "paddingTop" to 0x010100d7,
        "paddingRight" to 0x010100d8,
        "paddingBottom" to 0x010100d9,
        "focusable" to 0x010100da,
        "visibility" to 0x010100dc,
        "fitsSystemWindows" to 0x010100dd,
        "scrollbars" to 0x010100de,
        "clickable" to 0x010100e5,
        "clipToPadding" to 0x010100eb,
        "layout_width" to 0x010100f4,
        "layout_height" to 0x010100f5,
        "layout_margin" to 0x010100f6,
        "layout_marginLeft" to 0x010100f7,
        "layout_marginTop" to 0x010100f8,
        "layout_marginRight" to 0x010100f9,
        "layout_marginBottom" to 0x010100fa,
        "checked" to 0x01010106,
        "foreground" to 0x01010109,
        "src" to 0x01010119,
        "scaleType" to 0x0101011d,
        "adjustViewBounds" to 0x0101011e,
        "maxWidth" to 0x0101011f,
        "maxHeight" to 0x01010120,
        "tint" to 0x01010121,
        "weightSum" to 0x01010128,
        "divider" to 0x01010129,
        "dividerHeight" to 0x0101012a,
        "minWidth" to 0x0101013f,
        "minHeight" to 0x01010140,
        "text" to 0x0101014f,
        "hint" to 0x01010150,
        "maxLines" to 0x01010153,
        "height" to 0x01010155,
        "width" to 0x01010159,
        "singleLine" to 0x0101015d,
        "fillViewport" to 0x0101017a,
        "layout_weight" to 0x01010181,
        "layout_toLeftOf" to 0x01010182,
        "layout_toRightOf" to 0x01010183,
        "layout_above" to 0x01010184,
        "layout_below" to 0x01010185,
        "layout_alignParentLeft" to 0x0101018b,
        "layout_alignParentTop" to 0x0101018c,
        "layout_alignParentRight" to 0x0101018d,
        "layout_alignParentBottom" to 0x0101018e,
        "layout_centerInParent" to 0x0101018f,
        "layout_centerHorizontal" to 0x01010190,
        "layout_centerVertical" to 0x01010191,
        "drawable" to 0x01010199,
        "shape" to 0x0101019a,
        "startColor" to 0x0101019d,
        "endColor" to 0x0101019e,
        "angle" to 0x010101a0,
        "color" to 0x010101a5,
        "radius" to 0x010101a8,
        "topLeftRadius" to 0x010101a9,
        "topRightRadius" to 0x010101aa,
        "bottomLeftRadius" to 0x010101ab,
        "bottomRightRadius" to 0x010101ac,
        "centerColor" to 0x0101020b,
        "minSdkVersion" to 0x0101020c,
        "lineSpacingExtra" to 0x01010217,
        "versionCode" to 0x0101021b,
        "versionName" to 0x0101021c,
        "inputType" to 0x01010220,
        "targetSdkVersion" to 0x01010270,
        "allowBackup" to 0x01010280,
        "windowActionBar" to 0x010102cd,
        "showAsAction" to 0x010102d9,
        "orderInCategory" to 0x010101df,
        "title" to 0x010101e1,
        "contentDescription" to 0x01010273,
        "indeterminate" to 0x01010139,
        "max" to 0x01010136,
        "progress" to 0x01010137,
        "alpha" to 0x0101031f,
        "rowCount" to 0x01010375,
        "columnCount" to 0x01010377,
        "textAllCaps" to 0x0101038c,
        "supportsRtl" to 0x010103af,
        "fontFamily" to 0x010103ac,
        "paddingStart" to 0x010103b3,
        "paddingEnd" to 0x010103b4,
        "layout_marginStart" to 0x010103b5,
        "layout_marginEnd" to 0x010103b6,
        "layout_toStartOf" to 0x010103b7,
        "layout_toEndOf" to 0x010103b8,
        "layout_alignParentStart" to 0x010103bb,
        "layout_alignParentEnd" to 0x010103bc,
        "viewportWidth" to 0x01010402,
        "viewportHeight" to 0x01010403,
        "fillColor" to 0x01010404,
        "pathData" to 0x01010405,
        "strokeColor" to 0x01010406,
        "strokeWidth" to 0x01010407,
        "colorPrimary" to 0x01010433,
        "colorPrimaryDark" to 0x01010434,
        "colorAccent" to 0x01010435,
        "elevation" to 0x01010440,
        "statusBarColor" to 0x01010451,
        "navigationBarColor" to 0x01010452,
        "progressTint" to 0x01010463,
        "indeterminateTint" to 0x01010469,
        "backgroundTint" to 0x0101046b,
        "buttonTint" to 0x0101046f,
        "letterSpacing" to 0x010104b6,
        "roundIcon" to 0x0101052c,
        "layout_marginHorizontal" to 0x0101053b,
        "layout_marginVertical" to 0x0101053c,
        "paddingHorizontal" to 0x0101053d,
        "paddingVertical" to 0x0101053e
    )

    internal val ANDROID_STYLE_IDS: Map<String, Int> = mapOf(
        "Theme.Material" to 0x01030224,
        "Theme.Material.NoActionBar" to 0x0103022e,
        "Theme.Material.Light" to 0x01030237,
        "Theme.Material.Light.NoActionBar" to 0x01030241,
        "Theme.Material.Light.DarkActionBar" to 0x01030240,
        "Theme.DeviceDefault" to 0x01030128,
        "Theme.DeviceDefault.NoActionBar" to 0x01030129,
        "Theme.DeviceDefault.Light" to 0x0103012b,
        "Theme.DeviceDefault.Light.NoActionBar" to 0x0103012c,
        "Theme.DeviceDefault.DayNight" to 0x010302e3,
        "Theme.Holo.NoActionBar" to 0x010300f0,
        "Theme.Holo.Light.NoActionBar" to 0x010300f1
    )

    internal val ANDROID_COLOR_IDS: Map<String, Int> = mapOf(
        "white" to 0x0106000b,
        "black" to 0x0106000c,
        "transparent" to 0x0106000d
    )

    private val ANDROID_ATTR_TO_ID_SELF: Map<String, Int> = mapOf(
        "selectableItemBackground" to 0x0101030e,
        "selectableItemBackgroundBorderless" to 0x0101045c,
        "actionBarSize" to 0x010102eb
    )

    private val FLOAT_ATTRS = setOf(
        "viewportWidth", "viewportHeight", "alpha", "layout_weight", "strokeWidth", "letterSpacing", "angle"
    )

    private data class CompiledAttr(
        val sortKey: Long,
        val nsIdx: Int,
        val nameIdx: Int,
        val rawValueIdx: Int,
        val dataType: Int,
        val data: Int
    )

    fun compileResourceXml(
        xmlContent: String,
        resourceIdMap: Map<String, Int>,
        stringFallbacks: Map<String, String> = emptyMap()
    ): ByteArray {
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
        }.newDocumentBuilder().parse(InputSource(StringReader(xmlContent)))
        val root = doc.documentElement ?: return ByteArray(0)
        return encodeDocumentToBinaryXml(
            doc = doc,
            root = root,
            resourceIdMap = resourceIdMap,
            stringFallbacks = stringFallbacks
        )
    }

    private fun encodeDocumentToBinaryXml(
        doc: Document,
        root: Element,
        resourceIdMap: Map<String, Int>,
        stringFallbacks: Map<String, String>
    ): ByteArray {
        // 1. Collect all `android:` attribute names used in this XML so resource-mapped slots come first (0..N-1)
        val usedAndroidAttrs = LinkedHashMap<String, Int>()
        collectUsedAndroidAttrs(root, usedAndroidAttrs)

        val poolList = mutableListOf<String>()
        val poolIndex = HashMap<String, Int>()
        fun intern(s: String): Int = poolIndex.getOrPut(s) {
            val idx = poolList.size
            poolList.add(s)
            idx
        }

        val orderedAttrs = usedAndroidAttrs.entries.sortedBy { it.value.toLong() and 0xFFFFFFFFL }
        val androidAttrNameIdxMap = HashMap<String, Int>()
        val resIds = IntArray(orderedAttrs.size)
        orderedAttrs.forEachIndexed { idx, (attrName, resId) ->
            androidAttrNameIdxMap[attrName] = intern(attrName)
            resIds[idx] = resId
        }

        val hasAutoNs = hasNamespacePrefix(root, "app:") || hasNamespacePrefix(root, "ads:")
        val androidPrefixIdx = intern("android")
        val androidNsIdx = intern(ANDROID_NS)
        val autoPrefixIdx = if (hasAutoNs) intern("app") else -1
        val autoNsIdx = if (hasAutoNs) intern(AUTO_NS) else -1

        val body = ByteArrayOutputStream()
        var lineCounter = 1
        body.write(axmlNamespaceChunk(0x0100, lineCounter++, androidPrefixIdx, androidNsIdx))
        if (hasAutoNs) {
            body.write(axmlNamespaceChunk(0x0100, lineCounter++, autoPrefixIdx, autoNsIdx))
        }

        fun writeElementRecursive(el: Element) {
            val tagName = el.tagName
            val tagIdx = intern(tagName)
            val compiledAttrs = mutableListOf<CompiledAttr>()

            val namedAttrs = el.attributes
            for (i in 0 until namedAttrs.length) {
                val node = namedAttrs.item(i)
                val attrFullName = node.nodeName
                val attrVal = node.nodeValue ?: ""

                // Skip xmlns declarations (handled via START_NAMESPACE chunk)
                if (attrFullName == "xmlns" || attrFullName.startsWith("xmlns:")) continue

                when {
                    attrFullName.startsWith("android:") -> {
                        val localName = attrFullName.removePrefix("android:")
                        val resId = ANDROID_ATTR_IDS[localName]
                        val nameIdx = if (resId != null) {
                            androidAttrNameIdxMap.getValue(localName)
                        } else {
                            intern(localName)
                        }
                        val (dt, d) = encodeAttributeValue(
                            localName = localName,
                            rawVal = attrVal,
                            resourceIdMap = resourceIdMap,
                            stringFallbacks = stringFallbacks,
                            intern = ::intern
                        )
                        val rawIdx = if (dt == TYPE_STRING) d else -1
                        compiledAttrs.add(
                            CompiledAttr(
                                sortKey = if (resId != null) (resId.toLong() and 0xFFFFFFFFL) else Long.MAX_VALUE - 1,
                                nsIdx = androidNsIdx,
                                nameIdx = nameIdx,
                                rawValueIdx = rawIdx,
                                dataType = dt,
                                data = d
                            )
                        )
                    }
                    attrFullName.startsWith("app:") || attrFullName.startsWith("ads:") -> {
                        val localName = attrFullName.substringAfter(':')
                        val nameIdx = intern(localName)
                        val ns = if (autoNsIdx >= 0) autoNsIdx else -1
                        val valIdx = intern(attrVal)
                        compiledAttrs.add(
                            CompiledAttr(
                                sortKey = Long.MAX_VALUE,
                                nsIdx = ns,
                                nameIdx = nameIdx,
                                rawValueIdx = valIdx,
                                dataType = TYPE_STRING,
                                data = valIdx
                            )
                        )
                    }
                    else -> {
                        val nameIdx = intern(attrFullName)
                        val (dt, d) = encodeAttributeValue(
                            localName = attrFullName,
                            rawVal = attrVal,
                            resourceIdMap = resourceIdMap,
                            stringFallbacks = stringFallbacks,
                            intern = ::intern
                        )
                        val rawIdx = if (dt == TYPE_STRING) d else -1
                        compiledAttrs.add(
                            CompiledAttr(
                                sortKey = Long.MAX_VALUE,
                                nsIdx = -1,
                                nameIdx = nameIdx,
                                rawValueIdx = rawIdx,
                                dataType = dt,
                                data = d
                            )
                        )
                    }
                }
            }

            compiledAttrs.sortBy { it.sortKey }
            body.write(axmlStartTagChunk(lineCounter++, -1, tagIdx, compiledAttrs))

            val children = el.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i)
                if (child.nodeType == Node.ELEMENT_NODE) {
                    writeElementRecursive(child as Element)
                }
            }

            body.write(axmlEndTagChunk(lineCounter++, -1, tagIdx))
        }

        writeElementRecursive(root)

        if (hasAutoNs) {
            body.write(axmlNamespaceChunk(0x0101, lineCounter, autoPrefixIdx, autoNsIdx))
        }
        body.write(axmlNamespaceChunk(0x0101, lineCounter, androidPrefixIdx, androidNsIdx))

        val stringPoolBytes = encodeUtf8StringPool(poolList)
        val resMapSize = 8 + resIds.size * 4
        val resMapBuf = ByteBuffer.allocate(resMapSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0180.toShort()) // RES_XML_RESOURCE_MAP_TYPE
            putShort(8.toShort())
            putInt(resMapSize)
            resIds.forEach { putInt(it) }
        }.array()

        val bodyBytes = body.toByteArray()
        val totalSize = 8 + stringPoolBytes.size + resMapSize + bodyBytes.size
        return ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0003.toShort()) // RES_XML_TYPE
            putShort(8.toShort())
            putInt(totalSize)
            put(stringPoolBytes)
            put(resMapBuf)
            put(bodyBytes)
        }.array()
    }

    private fun collectUsedAndroidAttrs(el: Element, out: LinkedHashMap<String, Int>) {
        val attrs = el.attributes
        for (i in 0 until attrs.length) {
            val n = attrs.item(i).nodeName
            if (n.startsWith("android:")) {
                val local = n.removePrefix("android:")
                val resId = ANDROID_ATTR_IDS[local]
                if (resId != null) {
                    out[local] = resId
                }
            }
        }
        val children = el.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE) {
                collectUsedAndroidAttrs(child as Element, out)
            }
        }
    }

    private fun hasNamespacePrefix(el: Element, prefix: String): Boolean {
        val attrs = el.attributes
        for (i in 0 until attrs.length) {
            if (attrs.item(i).nodeName.startsWith(prefix)) return true
        }
        val children = el.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE && hasNamespacePrefix(child as Element, prefix)) return true
        }
        return false
    }

    private fun encodeAttributeValue(
        localName: String,
        rawVal: String,
        resourceIdMap: Map<String, Int>,
        stringFallbacks: Map<String, String>,
        intern: (String) -> Int
    ): Pair<Int, Int> {
        val v = rawVal.trim()

        // 1. @+id/foo or @id/foo
        if (v.startsWith("@+id/") || v.startsWith("@id/")) {
            val idName = v.substringAfter('/')
            val resId = resourceIdMap["id/$idName"]
            if (resId != null) return TYPE_REFERENCE to resId
        }

        // 2. @android:* references
        if (v.startsWith("@android:")) {
            val spec = v.removePrefix("@android:")
            val type = spec.substringBefore('/')
            val name = spec.substringAfter('/')
            when (type) {
                "color" -> ANDROID_COLOR_IDS[name]?.let { return TYPE_REFERENCE to it }
                "style" -> ANDROID_STYLE_IDS[name]?.let { return TYPE_REFERENCE to it }
                "attr" -> ANDROID_ATTR_TO_ID_SELF[name]?.let { return TYPE_REFERENCE to it }
            }
        }

        // 3. Project @string/, @color/, @drawable/, @mipmap/, @style/, @layout/, @dimen/, @menu/
        if (v.startsWith("@")) {
            val slash = v.indexOf('/')
            if (slash > 1) {
                val resType = v.substring(1, slash)
                val resName = v.substring(slash + 1).replace('.', '_')
                val direct = resourceIdMap["$resType/$resName"]
                    ?: resourceIdMap["$resType/${v.substring(slash + 1)}"]
                if (direct != null) return TYPE_REFERENCE to direct
                // Soft fallback for @string if omitted from map
                if (resType == "string") {
                    stringFallbacks[resName]?.let { return TYPE_STRING to intern(it) }
                }
            }
        }

        // 4. Special layout size keywords
        if (v == "match_parent" || v == "fill_parent") return TYPE_INT_DEC to -1
        if (v == "wrap_content") return TYPE_INT_DEC to -2

        // 5. Booleans
        if (v.equals("true", ignoreCase = true) && localName != "text" && localName != "hint" && localName != "pathData") {
            return TYPE_INT_BOOLEAN to -1
        }
        if (v.equals("false", ignoreCase = true) && localName != "text" && localName != "hint" && localName != "pathData") {
            return TYPE_INT_BOOLEAN to 0
        }

        // 6. Colors #RGB / #ARGB / #RRGGBB / #AARRGGBB
        if (v.startsWith("#")) {
            parseHexColorArgb(v)?.let { argb ->
                return TYPE_INT_COLOR_ARGB8 to argb
            }
        }

        // 7. Dimensions (dp, dip, sp, px, pt, in, mm)
        parseDimension(v)?.let { dimData ->
            return TYPE_DIMENSION to dimData
        }

        // 8. Enum & flag attributes
        parseEnumOrFlagValue(localName, v)?.let { enumVal ->
            return TYPE_INT_DEC to enumVal
        }

        // 9. Float attributes
        if (localName in FLOAT_ATTRS) {
            v.toFloatOrNull()?.let { f ->
                return TYPE_FLOAT to java.lang.Float.floatToIntBits(f)
            }
        }

        // 10. Numeric integer attributes (skip pathData/text/hint/label)
        if (localName !in setOf("text", "hint", "title", "label", "pathData", "value", "versionName")) {
            v.toIntOrNull()?.let { intVal ->
                return TYPE_INT_DEC to intVal
            }
        }

        // 11. Default string
        return TYPE_STRING to intern(rawVal)
    }

    internal fun parseHexColorArgb(raw: String): Int? {
        val hex = raw.trim().removePrefix("#")
        return when (hex.length) {
            3 -> {
                val r = hex[0].digitToIntOrNull(16) ?: return null
                val g = hex[1].digitToIntOrNull(16) ?: return null
                val b = hex[2].digitToIntOrNull(16) ?: return null
                (0xFF shl 24) or ((r * 17) shl 16) or ((g * 17) shl 8) or (b * 17)
            }
            4 -> {
                val a = hex[0].digitToIntOrNull(16) ?: return null
                val r = hex[1].digitToIntOrNull(16) ?: return null
                val g = hex[2].digitToIntOrNull(16) ?: return null
                val b = hex[3].digitToIntOrNull(16) ?: return null
                ((a * 17) shl 24) or ((r * 17) shl 16) or ((g * 17) shl 8) or (b * 17)
            }
            6 -> {
                val rgb = hex.toLongOrNull(16) ?: return null
                (0xFF000000L or rgb).toInt()
            }
            8 -> {
                hex.toLongOrNull(16)?.toInt()
            }
            else -> null
        }
    }

    internal fun parseDimension(raw: String): Int? {
        val m = Regex("""^(-?\d+(?:\.\d+)?)(dp|dip|sp|px|pt|in|mm)$""").matchEntire(raw.trim().lowercase())
            ?: return null
        val number = m.groupValues[1].toFloatOrNull() ?: return null
        val unit = when (m.groupValues[2]) {
            "px" -> 0
            "dp", "dip" -> 1
            "sp" -> 2
            "pt" -> 3
            "in" -> 4
            "mm" -> 5
            else -> 1
        }
        return encodeComplexDimension(number, unit)
    }

    private fun encodeComplexDimension(value: Float, unit: Int): Int {
        // AOSP TypedValue: radix=0 (23p0 integer), radix=1 (16p7), radix=2 (8p15), radix=3 (0p23)
        val roundedInt = value.roundToInt().toFloat()
        if (abs(value - roundedInt) < 1e-4f && abs(value) <= 8_388_607f) {
            val mantissa = value.roundToInt() and 0xFFFFFF
            return (mantissa shl 8) or (0 shl 4) or (unit and 0xF)
        }
        val scaled16p7 = (value * (1 shl 7)).roundToInt()
        if (abs(scaled16p7) <= 8_388_607) {
            return ((scaled16p7 and 0xFFFFFF) shl 8) or (1 shl 4) or (unit and 0xF)
        }
        val scaled8p15 = (value * (1 shl 15)).roundToInt()
        return ((scaled8p15 and 0xFFFFFF) shl 8) or (2 shl 4) or (unit and 0xF)
    }

    private fun parseEnumOrFlagValue(attrName: String, value: String): Int? {
        return when (attrName) {
            "orientation" -> when (value) {
                "horizontal" -> 0
                "vertical" -> 1
                else -> null
            }
            "visibility" -> when (value) {
                "visible" -> 0
                "invisible" -> 1
                "gone" -> 2
                else -> null
            }
            "gravity", "layout_gravity" -> parsePipeFlags(value) { tok ->
                when (tok) {
                    "top" -> 0x30
                    "bottom" -> 0x50
                    "left" -> 0x03
                    "right" -> 0x05
                    "center_vertical" -> 0x10
                    "center_horizontal" -> 0x01
                    "center" -> 0x11
                    "start" -> 0x00800003
                    "end" -> 0x00800005
                    "fill_vertical" -> 0x70
                    "fill_horizontal" -> 0x07
                    "fill" -> 0x77
                    else -> null
                }
            }
            "textStyle" -> parsePipeFlags(value) { tok ->
                when (tok) {
                    "normal" -> 0
                    "bold" -> 1
                    "italic" -> 2
                    else -> null
                }
            }
            "scaleType" -> when (value) {
                "matrix" -> 0
                "fitXY" -> 1
                "fitStart" -> 2
                "fitCenter" -> 3
                "fitEnd" -> 4
                "center" -> 5
                "centerCrop" -> 6
                "centerInside" -> 7
                else -> null
            }
            "ellipsize" -> when (value) {
                "none" -> 0
                "start" -> 1
                "middle" -> 2
                "end" -> 3
                "marquee" -> 4
                else -> null
            }
            "shape" -> when (value) {
                "rectangle" -> 0
                "oval" -> 1
                "line" -> 2
                "ring" -> 3
                else -> null
            }
            "scrollbars" -> parsePipeFlags(value) { tok ->
                when (tok) {
                    "none" -> 0
                    "horizontal" -> 0x00000100
                    "vertical" -> 0x00000200
                    else -> null
                }
            }
            "inputType" -> parsePipeFlags(value) { tok ->
                when (tok) {
                    "none" -> 0x00000000
                    "text" -> 0x00000001
                    "textCapCharacters" -> 0x00001001
                    "textCapWords" -> 0x00002001
                    "textCapSentences" -> 0x00004001
                    "textMultiLine" -> 0x00020001
                    "textEmailAddress" -> 0x00000021
                    "textPassword" -> 0x00000081
                    "textVisiblePassword" -> 0x00000091
                    "number" -> 0x00000002
                    "numberSigned" -> 0x00001002
                    "numberDecimal" -> 0x00002002
                    "phone" -> 0x00000003
                    else -> null
                }
            }
            "showAsAction" -> parsePipeFlags(value) { tok ->
                when (tok) {
                    "never" -> 0
                    "ifRoom" -> 1
                    "always" -> 2
                    "withText" -> 4
                    "collapseActionView" -> 8
                    else -> null
                }
            }
            "screenOrientation" -> when (value) {
                "unspecified" -> -1
                "landscape" -> 0
                "portrait" -> 1
                "user" -> 2
                "behind" -> 3
                "sensor" -> 4
                "nosensor" -> 5
                "sensorLandscape" -> 6
                "sensorPortrait" -> 7
                else -> null
            }
            "configChanges" -> parsePipeFlags(value) { tok ->
                when (tok) {
                    "mcc" -> 0x0001
                    "mnc" -> 0x0002
                    "locale" -> 0x0004
                    "touchscreen" -> 0x0008
                    "keyboard" -> 0x0010
                    "keyboardHidden" -> 0x0020
                    "navigation" -> 0x0040
                    "orientation" -> 0x0080
                    "screenLayout" -> 0x0100
                    "uiMode" -> 0x0200
                    "screenSize" -> 0x0400
                    "smallestScreenSize" -> 0x0800
                    "density" -> 0x1000
                    "fontScale" -> 0x40000000
                    else -> null
                }
            }
            else -> null
        }
    }

    private fun parsePipeFlags(raw: String, mapper: (String) -> Int?): Int? {
        val parts = raw.split('|').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        var acc = 0
        for (p in parts) {
            val mapped = mapper(p) ?: return null
            acc = acc or mapped
        }
        return acc
    }

    private fun encodeUtf8StringPool(strings: List<String>): ByteArray {
        val headerSize = 28
        val offsets = IntArray(strings.size)
        val poolData = ByteArrayOutputStream()
        strings.forEachIndexed { i, str ->
            offsets[i] = poolData.size()
            val utf8 = str.toByteArray(Charsets.UTF_8)
            val charLen = str.length
            if (charLen >= 0x80) {
                poolData.write(((charLen shr 8) and 0x7F) or 0x80)
                poolData.write(charLen and 0xFF)
            } else {
                poolData.write(charLen)
            }
            val byteLen = utf8.size
            if (byteLen >= 0x80) {
                poolData.write(((byteLen shr 8) and 0x7F) or 0x80)
                poolData.write(byteLen and 0xFF)
            } else {
                poolData.write(byteLen)
            }
            poolData.write(utf8)
            poolData.write(0)
        }
        while ((headerSize + offsets.size * 4 + poolData.size()) % 4 != 0) {
            poolData.write(0)
        }
        val stringsStart = headerSize + offsets.size * 4
        val totalSize = stringsStart + poolData.size()
        return ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0001.toShort()) // RES_STRING_POOL_TYPE
            putShort(headerSize.toShort())
            putInt(totalSize)
            putInt(strings.size)
            putInt(0)
            putInt(1 shl 8) // UTF8_FLAG
            putInt(stringsStart)
            putInt(0)
            offsets.forEach { putInt(it) }
            put(poolData.toByteArray())
        }.array()
    }

    private fun axmlNamespaceChunk(type: Int, line: Int, prefixIdx: Int, uriIdx: Int): ByteArray {
        return ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(type.toShort())
            putShort(16.toShort())
            putInt(24)
            putInt(line)
            putInt(-1)
            putInt(prefixIdx)
            putInt(uriIdx)
        }.array()
    }

    private fun axmlStartTagChunk(
        line: Int,
        nsIdx: Int,
        nameIdx: Int,
        attrs: List<CompiledAttr>
    ): ByteArray {
        val size = 36 + attrs.size * 20
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0102.toShort()) // RES_XML_START_ELEMENT_TYPE
            putShort(16.toShort())
            putInt(size)
            putInt(line)
            putInt(-1)
            putInt(nsIdx)
            putInt(nameIdx)
            putShort(20.toShort())
            putShort(20.toShort())
            putShort(attrs.size.toShort())
            putShort(0.toShort())
            putShort(0.toShort())
            putShort(0.toShort())
            attrs.forEach { attr ->
                putInt(attr.nsIdx)
                putInt(attr.nameIdx)
                putInt(attr.rawValueIdx)
                putShort(8.toShort())
                put(0.toByte())
                put(attr.dataType.toByte())
                putInt(attr.data)
            }
        }.array()
    }

    private fun axmlEndTagChunk(line: Int, nsIdx: Int, nameIdx: Int): ByteArray {
        return ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0103.toShort())
            putShort(16.toShort())
            putInt(24)
            putInt(line)
            putInt(-1)
            putInt(nsIdx)
            putInt(nameIdx)
        }.array()
    }
}

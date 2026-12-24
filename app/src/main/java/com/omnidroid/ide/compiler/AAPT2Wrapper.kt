package com.omnidroid.ide.compiler

import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.ErrorHandler
import org.xml.sax.InputSource
import org.xml.sax.SAXParseException
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.xml.parsers.DocumentBuilderFactory

data class AaptResult(
    val success: Boolean,
    val generatedRJava: String,
    val logs: List<String>,
    val resourceTableSize: Int,
    val arscBytes: ByteArray = ByteArray(0),
    val resourceIdMap: Map<String, Int> = emptyMap(),
    val stringValues: Map<String, String> = emptyMap()
)

object AAPT2Wrapper {

    private data class StyleItemDef(val attrName: String, val rawValue: String)
    private data class StyleDef(
        val name: String,
        val parent: String,
        val items: List<StyleItemDef>
    )

    private fun parseXmlDocument(content: String): Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        factory.isValidating = false
        val builder = factory.newDocumentBuilder()
        builder.setErrorHandler(object : ErrorHandler {
            override fun warning(exception: SAXParseException) {}
            override fun error(exception: SAXParseException) {
                throw exception
            }
            override fun fatalError(exception: SAXParseException) {
                throw exception
            }
        })
        return builder.parse(InputSource(StringReader(content)))
    }

    fun validateXmlSyntax(filePath: String, content: String): String? {
        if (content.isBlank()) {
            return "$filePath:1:1: Empty XML file is not valid"
        }
        return try {
            val doc = parseXmlDocument(content)
            if (doc.documentElement == null) {
                "$filePath:1:1: Missing root XML element"
            } else {
                null
            }
        } catch (e: SAXParseException) {
            val line = e.lineNumber.takeIf { it > 0 } ?: 1
            val col = e.columnNumber.takeIf { it > 0 } ?: 1
            "$filePath:$line:$col: ${e.message ?: "Malformed XML"}"
        } catch (e: Exception) {
            "$filePath:1:1: ${e.message ?: "XML parsing failed"}"
        }
    }

    fun compileAndLinkResourcesToDirs(
        files: List<IdeFile>,
        project: IdeProject,
        dirs: BuildDirManager.BuildDirectories
    ): AaptResult {
        val result = compileAndLinkResources(files, project.packageName)
        if (!result.success) return result

        val resFiles = files.filter { !it.isDirectory && it.path.contains("res/") }
        resFiles.forEach { resFile ->
            val flatName = resFile.path.substringAfter("res/").replace("/", "_") + ".flat"
            val flatFile = File(dirs.compiledResDir, flatName)
            val payload = "AAPT2_FLAT_V1:${resFile.path}\n${resFile.content}".toByteArray()
            flatFile.writeBytes(payload)
        }

        val rJavaFile = File(dirs.generatedRDir, "R.java")
        rJavaFile.parentFile?.mkdirs()
        rJavaFile.writeText(result.generatedRJava)

        val arscFile = File(dirs.linkedResDir, "resources.arsc")
        arscFile.writeBytes(result.arscBytes)

        val extraLogs = result.logs.toMutableList()
        extraLogs.add("[AAPT2] Emitted ${resFiles.size} .flat files -> ${dirs.compiledResDir.relativeTo(dirs.projectRootDir).path}")
        extraLogs.add("[AAPT2] Emitted R.java -> ${rJavaFile.relativeTo(dirs.projectRootDir).path}")
        extraLogs.add("[AAPT2] Emitted resources.arsc (${result.arscBytes.size} bytes, ${result.resourceIdMap.size} IDs) -> ${arscFile.relativeTo(dirs.projectRootDir).path}")

        return result.copy(logs = extraLogs)
    }

    fun compileAndLinkResources(files: List<IdeFile>, packageName: String): AaptResult {
        val logs = mutableListOf<String>()
        logs.add("[AAPT2] Initializing DOM XML resource validator for $packageName...")

        val fileRes = files.filter {
            !it.isDirectory && (it.path.contains("res/drawable") || it.path.contains("res/mipmap"))
        }
        for (df in fileRes) {
            val baseName = df.name.substringBeforeLast(".")
            if (baseName.contains(Regex("[^a-z0-9_]")) || baseName.firstOrNull()?.isDigit() == true) {
                val err = "[AAPT2 ERROR] ${df.path}:1:1: Invalid file-based resource name '$baseName'. AAPT2 only allows [a-z0-9_] and must not start with a digit."
                logs.add(err)
                IdeLogBus.log(LogLevel.ERROR, "AAPT2", err)
                return AaptResult(false, "", logs, 0)
            }
        }

        // Validate every XML resource file in res/ using DOM XML parser
        val xmlResourceFiles = files.filter {
            !it.isDirectory && it.name.endsWith(".xml", ignoreCase = true) && it.path.contains("res/")
        }
        for (xf in xmlResourceFiles) {
            val xmlErr = validateXmlSyntax(xf.path.ifBlank { xf.name }, xf.content)
            if (xmlErr != null) {
                val msg = "[AAPT2 ERROR] $xmlErr"
                logs.add(msg)
                IdeLogBus.log(LogLevel.ERROR, "AAPT2", msg)
                return AaptResult(false, "", logs, 0)
            }
        }

        // Validate AndroidManifest.xml with DOM XML parser
        val manifestIdeFile = files.find { it.name == "AndroidManifest.xml" }
        val manifestContent = manifestIdeFile?.content ?: ""
        if (manifestContent.isNotBlank()) {
            val manifestPath = manifestIdeFile?.path?.ifBlank { "AndroidManifest.xml" } ?: "AndroidManifest.xml"
            val manifestXmlErr = validateXmlSyntax(manifestPath, manifestContent)
            if (manifestXmlErr != null) {
                val msg = "[AAPT2 ERROR] $manifestXmlErr"
                logs.add(msg)
                IdeLogBus.log(LogLevel.ERROR, "AAPT2", msg)
                return AaptResult(false, "", logs, 0)
            }
            if (!manifestContent.contains("<manifest") || !manifestContent.contains("package=")) {
                val msg = "[AAPT2 ERROR] $manifestPath:1:1: missing root <manifest> or package attribute"
                logs.add(msg)
                IdeLogBus.log(LogLevel.ERROR, "AAPT2", msg)
                return AaptResult(false, "", logs, 0)
            }
        } else {
            val msg = "[AAPT2 ERROR] AndroidManifest.xml:1:1: missing AndroidManifest.xml"
            logs.add(msg)
            IdeLogBus.log(LogLevel.ERROR, "AAPT2", msg)
            return AaptResult(false, "", logs, 0)
        }

        // Collect values resources
        val valuesFiles = files.filter { !it.isDirectory && it.path.contains("res/values") && it.name.endsWith(".xml") }
        val dayValuesFiles = valuesFiles.filter { !it.path.contains("values-night") }
        val nightValuesFiles = valuesFiles.filter { it.path.contains("values-night") }

        val stringMap = LinkedHashMap<String, String>()
        dayValuesFiles.forEach { parseStringMap(it.content, stringMap) }
        valuesFiles.forEach { parseStringMap(it.content, stringMap) }
        if (stringMap.isEmpty()) stringMap["app_name"] = "App"
        val stringEntries = stringMap.keys.toList()

        val colorMap = LinkedHashMap<String, String>()
        dayValuesFiles.forEach { parseColorMap(it.content, colorMap) }
        valuesFiles.forEach { parseColorMap(it.content, colorMap) }
        val colorEntries = colorMap.keys.toList()

        val dimenMap = LinkedHashMap<String, String>()
        valuesFiles.forEach { parseDimenMap(it.content, dimenMap) }
        val dimenEntries = dimenMap.keys.toList()

        val dayStyleMap = LinkedHashMap<String, StyleDef>()
        dayValuesFiles.forEach { parseStyleMap(it.content, dayStyleMap) }
        val nightStyleMap = LinkedHashMap<String, StyleDef>()
        nightValuesFiles.forEach { parseStyleMap(it.content, nightStyleMap) }
        val allStyleNames = (dayStyleMap.keys + nightStyleMap.keys).distinct()

        // Collect file-based resources separating drawables, mipmaps, layouts, menus
        val layoutFiles = files.filter { !it.isDirectory && it.path.contains("res/layout") && it.name.endsWith(".xml") }
        val layoutNames = layoutFiles.map { it.name.substringBeforeLast(".") }.distinct()

        val menuFiles = files.filter { !it.isDirectory && it.path.contains("res/menu") && it.name.endsWith(".xml") }
        val menuNames = menuFiles.map { it.name.substringBeforeLast(".") }.distinct()

        val drawableFiles = files.filter { !it.isDirectory && it.path.contains("res/drawable") }
        val drawableNames = drawableFiles.map { it.name.substringBeforeLast(".") }.distinct()

        val mipmapFiles = files.filter { !it.isDirectory && it.path.contains("res/mipmap") }
        val mipmapNames = mipmapFiles.map { it.name.substringBeforeLast(".") }.distinct()

        val viewIds = (layoutFiles + menuFiles).flatMap { parseViewIds(it.content) }.distinct()

        logs.add(
            "[AAPT2] Extracted ${stringEntries.size} <string>, ${colorEntries.size} <color>, " +
                "${allStyleNames.size} <style>, ${drawableNames.size} drawable, ${mipmapNames.size} mipmap, " +
                "${layoutNames.size} layout, ${viewIds.size} view ID(s)."
        )

        // Assign contiguous type IDs 1..K for non-empty types so resources.arsc and R.java match 100%
        val typeOrder = mutableListOf<Pair<String, List<String>>>()
        if (stringEntries.isNotEmpty()) typeOrder.add("string" to stringEntries)
        if (layoutNames.isNotEmpty()) typeOrder.add("layout" to layoutNames)
        val effectiveIds = viewIds.ifEmpty { listOf("tvTitle", "tvStatus", "btnAction") }
        typeOrder.add("id" to effectiveIds)
        if (colorEntries.isNotEmpty()) typeOrder.add("color" to colorEntries)
        if (allStyleNames.isNotEmpty()) typeOrder.add("style" to allStyleNames)
        if (drawableNames.isNotEmpty()) typeOrder.add("drawable" to drawableNames)
        if (mipmapNames.isNotEmpty()) typeOrder.add("mipmap" to mipmapNames)
        if (menuNames.isNotEmpty()) typeOrder.add("menu" to menuNames)
        if (dimenEntries.isNotEmpty()) typeOrder.add("dimen" to dimenEntries)

        val typeIdByName = HashMap<String, Int>()
        val resourceIdMap = LinkedHashMap<String, Int>()
        typeOrder.forEachIndexed { idx, (typeName, names) ->
            val typeId = idx + 1
            typeIdByName[typeName] = typeId
            names.forEachIndexed { entryIdx, resName ->
                val hexId = (0x7f shl 24) or (typeId shl 16) or entryIdx
                val javaName = resName.replace('.', '_')
                resourceIdMap["$typeName/$resName"] = hexId
                resourceIdMap["$typeName/$javaName"] = hexId
            }
        }

        val rJavaCode = buildRJava(
            pkg = packageName,
            typeOrder = typeOrder,
            typeIdByName = typeIdByName
        )

        val arscBytes = buildFullBinaryResourceTable(
            packageName = packageName,
            typeOrder = typeOrder,
            typeIdByName = typeIdByName,
            resourceIdMap = resourceIdMap,
            stringMap = stringMap,
            colorMap = colorMap,
            dimenMap = dimenMap,
            dayStyleMap = dayStyleMap,
            nightStyleMap = nightStyleMap,
            layoutFiles = layoutFiles,
            menuFiles = menuFiles,
            drawableFiles = drawableFiles,
            mipmapFiles = mipmapFiles
        )

        logs.add("[AAPT2] Linked resources.arsc binary table (${arscBytes.size} bytes, ${resourceIdMap.size} mapped IDs)...")
        logs.add("[AAPT2 SUCCESS] Resource validation and linking completed.")
        IdeLogBus.log(LogLevel.INFO, "AAPT2", "Linked ${xmlResourceFiles.size} XML files -> R.java & resources.arsc (${arscBytes.size}B)")

        return AaptResult(
            success = true,
            generatedRJava = rJavaCode,
            logs = logs,
            resourceTableSize = arscBytes.size,
            arscBytes = arscBytes,
            resourceIdMap = resourceIdMap,
            stringValues = stringMap
        )
    }

    private fun buildFullBinaryResourceTable(
        packageName: String,
        typeOrder: List<Pair<String, List<String>>>,
        typeIdByName: Map<String, Int>,
        resourceIdMap: Map<String, Int>,
        stringMap: Map<String, String>,
        colorMap: Map<String, String>,
        dimenMap: Map<String, String>,
        dayStyleMap: Map<String, StyleDef>,
        nightStyleMap: Map<String, StyleDef>,
        layoutFiles: List<IdeFile>,
        menuFiles: List<IdeFile>,
        drawableFiles: List<IdeFile>,
        mipmapFiles: List<IdeFile>
    ): ByteArray {
        val valueStrings = mutableListOf<String>()
        val valueIndex = HashMap<String, Int>()
        fun internValue(s: String): Int = valueIndex.getOrPut(s) {
            val idx = valueStrings.size
            valueStrings.add(s)
            idx
        }

        val typeStrings = typeOrder.map { it.first }
        val keyStrings = mutableListOf<String>()
        val keyIndex = HashMap<String, Int>()
        fun internKey(s: String): Int = keyIndex.getOrPut(s) {
            val idx = keyStrings.size
            keyStrings.add(s)
            idx
        }

        // Pre-intern every resource key and string/path value
        typeOrder.forEach { (_, names) -> names.forEach { internKey(it) } }
        stringMap.values.forEach { internValue(it) }

        fun apkResPath(f: IdeFile): String = "res/" + f.path.substringAfter("res/").trimStart('/')

        val layoutPathByName = layoutFiles.associate {
            it.name.substringBeforeLast('.') to internValue(apkResPath(it))
        }
        val menuPathByName = menuFiles.associate {
            it.name.substringBeforeLast('.') to internValue(apkResPath(it))
        }

        // Pick best default fallback and v26 adaptive paths for drawable & mipmap
        val defaultDrawablePathByName = LinkedHashMap<String, Int>()
        drawableFiles.sortedBy { if (it.path.contains("-v")) 1 else 0 }.forEach { df ->
            val name = df.name.substringBeforeLast('.')
            defaultDrawablePathByName.putIfAbsent(name, internValue(apkResPath(df)))
        }
        val v24DrawablePathByName = LinkedHashMap<String, Int>()
        drawableFiles.filter { it.path.contains("-v24") }.forEach { df ->
            val name = df.name.substringBeforeLast('.')
            v24DrawablePathByName[name] = internValue(apkResPath(df))
        }

        // For mipmaps: default config uses bitmap PNG/WEBP (prefer xhdpi -> hdpi -> mdpi), v26 config uses adaptive-icon XML
        val defaultMipmapPathByName = LinkedHashMap<String, Int>()
        mipmapFiles
            .filter { !it.path.contains("anydpi") }
            .sortedBy {
                when {
                    it.path.contains("xhdpi") -> 0
                    it.path.contains("xxhdpi") -> 1
                    it.path.contains("hdpi") -> 2
                    it.path.contains("xxxhdpi") -> 3
                    else -> 4
                }
            }
            .forEach { mf ->
                val name = mf.name.substringBeforeLast('.')
                defaultMipmapPathByName.putIfAbsent(name, internValue(apkResPath(mf)))
            }
        mipmapFiles.forEach { mf ->
            val name = mf.name.substringBeforeLast('.')
            defaultMipmapPathByName.putIfAbsent(name, internValue(apkResPath(mf)))
        }
        val anydpiV26MipmapPathByName = LinkedHashMap<String, Int>()
        mipmapFiles.filter { it.path.contains("anydpi-v26") }.forEach { mf ->
            val name = mf.name.substringBeforeLast('.')
            anydpiV26MipmapPathByName[name] = internValue(apkResPath(mf))
        }

        val packageBodyChunks = ByteArrayOutputStream()

        // Emit TypeSpec + Type chunks for every resource type
        for ((typeName, names) in typeOrder) {
            val typeId = typeIdByName.getValue(typeName)
            val flags = IntArray(names.size)
            if (typeName == "style" && nightStyleMap.isNotEmpty()) {
                names.forEachIndexed { idx, sName ->
                    if (sName in nightStyleMap) flags[idx] = flags[idx] or 0x00000200 // CONFIG_UI_MODE
                }
            }
            if (typeName == "mipmap" && anydpiV26MipmapPathByName.isNotEmpty()) {
                names.forEachIndexed { idx, mName ->
                    if (mName in anydpiV26MipmapPathByName) flags[idx] = flags[idx] or 0x00001100 // CONFIG_DENSITY | CONFIG_VERSION
                }
            }
            packageBodyChunks.write(encodeTypeSpecChunk(typeId, flags))

            when (typeName) {
                "string" -> {
                    val entries = names.map { resName ->
                        val strIdx = internValue(stringMap[resName] ?: "")
                        encodeSimpleEntry(internKey(resName), dataType = 0x03, data = strIdx)
                    }
                    packageBodyChunks.write(encodeTypeChunk(typeId, entries, config = createDefaultConfig()))
                }
                "layout" -> {
                    val entries = names.map { resName ->
                        val pIdx = layoutPathByName[resName] ?: internValue("res/layout/$resName.xml")
                        encodeSimpleEntry(internKey(resName), dataType = 0x03, data = pIdx)
                    }
                    packageBodyChunks.write(encodeTypeChunk(typeId, entries, config = createDefaultConfig()))
                }
                "menu" -> {
                    val entries = names.map { resName ->
                        val pIdx = menuPathByName[resName] ?: internValue("res/menu/$resName.xml")
                        encodeSimpleEntry(internKey(resName), dataType = 0x03, data = pIdx)
                    }
                    packageBodyChunks.write(encodeTypeChunk(typeId, entries, config = createDefaultConfig()))
                }
                "id" -> {
                    val entries = names.map { resName ->
                        encodeSimpleEntry(internKey(resName), dataType = 0x12, data = 0)
                    }
                    packageBodyChunks.write(encodeTypeChunk(typeId, entries, config = createDefaultConfig()))
                }
                "color" -> {
                    val entries = names.map { resName ->
                        val argb = AndroidBinaryXmlCompiler.parseHexColorArgb(colorMap[resName] ?: "#FF000000")
                            ?: 0xFF000000.toInt()
                        encodeSimpleEntry(internKey(resName), dataType = 0x1c, data = argb)
                    }
                    packageBodyChunks.write(encodeTypeChunk(typeId, entries, config = createDefaultConfig()))
                }
                "dimen" -> {
                    val entries = names.map { resName ->
                        val dim = AndroidBinaryXmlCompiler.parseDimension(dimenMap[resName] ?: "16dp") ?: 0x00001001
                        encodeSimpleEntry(internKey(resName), dataType = 0x05, data = dim)
                    }
                    packageBodyChunks.write(encodeTypeChunk(typeId, entries, config = createDefaultConfig()))
                }
                "drawable" -> {
                    val defaultEntries = names.map { resName ->
                        val pIdx = defaultDrawablePathByName[resName] ?: internValue("res/drawable/$resName.xml")
                        encodeSimpleEntry(internKey(resName), dataType = 0x03, data = pIdx)
                    }
                    packageBodyChunks.write(encodeTypeChunk(typeId, defaultEntries, config = createDefaultConfig()))
                    if (v24DrawablePathByName.isNotEmpty()) {
                        val v24Entries = names.map { resName ->
                            val pIdx = v24DrawablePathByName[resName]
                            if (pIdx != null) encodeSimpleEntry(internKey(resName), dataType = 0x03, data = pIdx) else null
                        }
                        packageBodyChunks.write(
                            encodeTypeChunk(typeId, v24Entries, config = createVersionConfig(sdkVersion = 24))
                        )
                    }
                }
                "mipmap" -> {
                    val defaultEntries = names.map { resName ->
                        val pIdx = defaultMipmapPathByName[resName] ?: internValue("res/mipmap-xhdpi/$resName.png")
                        encodeSimpleEntry(internKey(resName), dataType = 0x03, data = pIdx)
                    }
                    packageBodyChunks.write(encodeTypeChunk(typeId, defaultEntries, config = createDefaultConfig()))

                    if (anydpiV26MipmapPathByName.isNotEmpty()) {
                        val v26Entries = names.map { resName ->
                            val pIdx = anydpiV26MipmapPathByName[resName]
                            if (pIdx != null) encodeSimpleEntry(internKey(resName), dataType = 0x03, data = pIdx) else null
                        }
                        packageBodyChunks.write(
                            encodeTypeChunk(
                                typeId,
                                v26Entries,
                                config = createVersionDensityConfig(sdkVersion = 26, density = 0xfffe)
                            )
                        )
                    }
                }
                "style" -> {
                    val defaultEntries = names.map { styleName ->
                        val def = dayStyleMap[styleName] ?: nightStyleMap[styleName]
                        encodeStyleMapEntry(internKey(styleName), def, resourceIdMap)
                    }
                    packageBodyChunks.write(encodeTypeChunk(typeId, defaultEntries, config = createDefaultConfig()))

                    if (nightStyleMap.isNotEmpty()) {
                        val nightEntries = names.map { styleName ->
                            val def = nightStyleMap[styleName]
                            if (def != null) encodeStyleMapEntry(internKey(styleName), def, resourceIdMap) else null
                        }
                        packageBodyChunks.write(
                            encodeTypeChunk(typeId, nightEntries, config = createNightConfig())
                        )
                    }
                }
            }
        }

        val globalValuePoolBytes = encodeArscUtf8StringPool(valueStrings)
        val typeStringsBytes = encodeArscUtf8StringPool(typeStrings)
        val keyStringsBytes = encodeArscUtf8StringPool(keyStrings)
        val bodyBytes = packageBodyChunks.toByteArray()

        val pkgHeaderSize = 288
        val typeStringsOffset = pkgHeaderSize
        val keyStringsOffset = pkgHeaderSize + typeStringsBytes.size
        val pkgTotalSize = pkgHeaderSize + typeStringsBytes.size + keyStringsBytes.size + bodyBytes.size

        val pkgBuf = ByteBuffer.allocate(pkgTotalSize).order(ByteOrder.LITTLE_ENDIAN)
        pkgBuf.putShort(0x0200.toShort()) // RES_TABLE_PACKAGE_TYPE
        pkgBuf.putShort(pkgHeaderSize.toShort())
        pkgBuf.putInt(pkgTotalSize)
        pkgBuf.putInt(0x7f)
        val pkgChars = packageName.toCharArray()
        for (idx in 0 until 128) {
            pkgBuf.putShort((if (idx < pkgChars.size) pkgChars[idx] else '\u0000').code.toShort())
        }
        pkgBuf.putInt(typeStringsOffset)
        pkgBuf.putInt(typeStrings.size) // lastPublicType
        pkgBuf.putInt(keyStringsOffset)
        pkgBuf.putInt(keyStrings.size) // lastPublicKey
        pkgBuf.putInt(0) // typeIdOffset
        pkgBuf.put(typeStringsBytes)
        pkgBuf.put(keyStringsBytes)
        pkgBuf.put(bodyBytes)

        val pkgBytes = pkgBuf.array()
        val tableHeaderSize = 12
        val totalTableSize = tableHeaderSize + globalValuePoolBytes.size + pkgBytes.size

        val tableBuf = ByteBuffer.allocate(totalTableSize).order(ByteOrder.LITTLE_ENDIAN)
        tableBuf.putShort(0x0002.toShort()) // RES_TABLE_TYPE
        tableBuf.putShort(tableHeaderSize.toShort())
        tableBuf.putInt(totalTableSize)
        tableBuf.putInt(1) // packageCount
        tableBuf.put(globalValuePoolBytes)
        tableBuf.put(pkgBytes)
        return tableBuf.array()
    }

    private fun encodeSimpleEntry(keyIdx: Int, dataType: Int, data: Int): ByteArray {
        return ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(8.toShort()) // ResTable_entry size
            putShort(0x0002.toShort()) // FLAG_PUBLIC
            putInt(keyIdx)
            putShort(8.toShort()) // Res_value size
            put(0.toByte()) // res0
            put(dataType.toByte())
            putInt(data)
        }.array()
    }

    private fun encodeStyleMapEntry(
        keyIdx: Int,
        def: StyleDef?,
        resourceIdMap: Map<String, Int>
    ): ByteArray {
        val parentIdent = resolveStyleParentIdent(def?.parent.orEmpty(), resourceIdMap)
        val resolvedItems = mutableListOf<Triple<Int, Int, Int>>()
        def?.items?.forEach { item ->
            val attrNameClean = item.attrName.removePrefix("android:")
            val attrId = ANDROID_ATTR_FOR_STYLE[attrNameClean]
            if (attrId != null) {
                val (dt, d) = resolveStyleItemValue(item.rawValue, resourceIdMap)
                if (dt != null && d != null) {
                    resolvedItems.add(Triple(attrId, dt, d))
                }
            }
        }
        val size = 16 + resolvedItems.size * 12
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(16.toShort()) // ResTable_map_entry size
            putShort(0x0003.toShort()) // FLAG_COMPLEX | FLAG_PUBLIC
            putInt(keyIdx)
            putInt(parentIdent)
            putInt(resolvedItems.size)
            resolvedItems.forEach { (attrId, dt, d) ->
                putInt(attrId)
                putShort(8.toShort())
                put(0.toByte())
                put(dt.toByte())
                putInt(d)
            }
        }.array()
    }

    private fun resolveStyleParentIdent(rawParent: String, resourceIdMap: Map<String, Int>): Int {
        val p = rawParent.trim()
        if (p.isBlank()) return 0
        if (p.startsWith("android:")) {
            val styleName = p.removePrefix("android:").removePrefix("@style/").removePrefix("style/")
            return AndroidBinaryXmlCompiler.ANDROID_STYLE_IDS[styleName]
                ?: AndroidBinaryXmlCompiler.ANDROID_STYLE_IDS["Theme.Material.Light.NoActionBar"]
                ?: 0
        }
        if (p.startsWith("@android:style/")) {
            val styleName = p.removePrefix("@android:style/")
            return AndroidBinaryXmlCompiler.ANDROID_STYLE_IDS[styleName] ?: 0
        }
        if (p.startsWith("@style/")) {
            val styleName = p.removePrefix("@style/")
            return resourceIdMap["style/$styleName"] ?: 0
        }
        return resourceIdMap["style/$p"]
            ?: AndroidBinaryXmlCompiler.ANDROID_STYLE_IDS[p]
            ?: 0
    }

    private fun resolveStyleItemValue(rawVal: String, resourceIdMap: Map<String, Int>): Pair<Int?, Int?> {
        val v = rawVal.trim()
        if (v.startsWith("@android:color/")) {
            val cName = v.removePrefix("@android:color/")
            val cid = AndroidBinaryXmlCompiler.ANDROID_COLOR_IDS[cName]
            if (cid != null) return 0x01 to cid
        }
        if (v.startsWith("@")) {
            val slash = v.indexOf('/')
            if (slash > 1) {
                val resType = v.substring(1, slash)
                val resName = v.substring(slash + 1)
                val id = resourceIdMap["$resType/$resName"]
                if (id != null) return 0x01 to id
            }
        }
        if (v.startsWith("#")) {
            AndroidBinaryXmlCompiler.parseHexColorArgb(v)?.let { return 0x1c to it }
        }
        if (v == "true") return 0x12 to -1
        if (v == "false") return 0x12 to 0
        return null to null
    }

    private val ANDROID_ATTR_FOR_STYLE: Map<String, Int> = mapOf(
        "windowBackground" to 0x01010054,
        "windowNoTitle" to 0x01010056,
        "windowActionBar" to 0x010102cd,
        "colorPrimary" to 0x01010433,
        "colorPrimaryDark" to 0x01010434,
        "colorPrimaryVariant" to 0x01010434,
        "colorAccent" to 0x01010435,
        "colorSecondary" to 0x01010435,
        "statusBarColor" to 0x01010451,
        "navigationBarColor" to 0x01010452
    )

    private fun encodeTypeSpecChunk(typeId: Int, flags: IntArray): ByteArray {
        val headerSize = 16
        val totalSize = headerSize + flags.size * 4
        return ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0202.toShort()) // RES_TABLE_TYPE_SPEC_TYPE
            putShort(headerSize.toShort())
            putInt(totalSize)
            put(typeId.toByte())
            put(0.toByte())
            putShort(0.toShort())
            putInt(flags.size)
            flags.forEach { putInt(it) }
        }.array()
    }

    private fun encodeTypeChunk(typeId: Int, entries: List<ByteArray?>, config: ByteArray): ByteArray {
        val headerSize = 20 + config.size
        val offsets = IntArray(entries.size)
        val entriesData = ByteArrayOutputStream()
        entries.forEachIndexed { idx, entryBytes ->
            if (entryBytes == null) {
                offsets[idx] = -1
            } else {
                offsets[idx] = entriesData.size()
                entriesData.write(entryBytes)
            }
        }
        while (entriesData.size() % 4 != 0) {
            entriesData.write(0)
        }
        val entriesStart = headerSize + entries.size * 4
        val totalSize = entriesStart + entriesData.size()
        return ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0201.toShort()) // RES_TABLE_TYPE_TYPE
            putShort(headerSize.toShort())
            putInt(totalSize)
            put(typeId.toByte())
            put(0.toByte())
            putShort(0.toShort())
            putInt(entries.size)
            putInt(entriesStart)
            put(config)
            offsets.forEach { putInt(it) }
            put(entriesData.toByteArray())
        }.array()
    }

    private fun createDefaultConfig(): ByteArray {
        return ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(56)
        }.array()
    }

    private fun createVersionConfig(sdkVersion: Int): ByteArray {
        val cfg = createDefaultConfig()
        ByteBuffer.wrap(cfg).order(ByteOrder.LITTLE_ENDIAN).putShort(24, sdkVersion.toShort())
        return cfg
    }

    private fun createVersionDensityConfig(sdkVersion: Int, density: Int): ByteArray {
        val cfg = createDefaultConfig()
        val buf = ByteBuffer.wrap(cfg).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(14, density.toShort())
        buf.putShort(24, sdkVersion.toShort())
        return cfg
    }

    private fun createNightConfig(): ByteArray {
        val cfg = createDefaultConfig()
        cfg[29] = 0x20.toByte() // UI_MODE_NIGHT_YES
        return cfg
    }

    private fun encodeArscUtf8StringPool(strings: List<String>): ByteArray {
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
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0x0001.toShort()) // RES_STRING_POOL_TYPE
        buf.putShort(headerSize.toShort())
        buf.putInt(totalSize)
        buf.putInt(strings.size)
        buf.putInt(0) // styleCount
        buf.putInt(1 shl 8) // UTF8_FLAG
        buf.putInt(stringsStart)
        buf.putInt(0) // stylesStart
        offsets.forEach { buf.putInt(it) }
        buf.put(poolData.toByteArray())
        return buf.array()
    }

    private fun parseStringMap(xml: String, out: LinkedHashMap<String, String>) {
        if (xml.isBlank()) return
        runCatching {
            val doc = parseXmlDocument(xml)
            val nodes = doc.getElementsByTagName("string")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val name = el.getAttribute("name").trim().replace('.', '_')
                if (name.isNotBlank()) {
                    out[name] = el.textContent ?: ""
                }
            }
        }
    }

    private fun parseColorMap(xml: String, out: LinkedHashMap<String, String>) {
        if (xml.isBlank()) return
        runCatching {
            val doc = parseXmlDocument(xml)
            val nodes = doc.getElementsByTagName("color")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val name = el.getAttribute("name").trim().replace('.', '_')
                val value = el.textContent?.trim().orEmpty()
                if (name.isNotBlank() && value.isNotBlank()) {
                    out[name] = value
                }
            }
        }
    }

    private fun parseDimenMap(xml: String, out: LinkedHashMap<String, String>) {
        if (xml.isBlank()) return
        runCatching {
            val doc = parseXmlDocument(xml)
            val nodes = doc.getElementsByTagName("dimen")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val name = el.getAttribute("name").trim().replace('.', '_')
                val value = el.textContent?.trim().orEmpty()
                if (name.isNotBlank() && value.isNotBlank()) {
                    out[name] = value
                }
            }
        }
    }

    private fun parseStyleMap(xml: String, out: LinkedHashMap<String, StyleDef>) {
        if (xml.isBlank()) return
        runCatching {
            val doc = parseXmlDocument(xml)
            val nodes = doc.getElementsByTagName("style")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val name = el.getAttribute("name").trim()
                if (name.isBlank()) continue
                val parent = el.getAttribute("parent").trim()
                val items = mutableListOf<StyleItemDef>()
                val children = el.childNodes
                for (j in 0 until children.length) {
                    val child = children.item(j)
                    if (child.nodeType == Node.ELEMENT_NODE && child.nodeName == "item") {
                        val itemEl = child as Element
                        val attr = itemEl.getAttribute("name").trim()
                        val rawVal = itemEl.textContent?.trim().orEmpty()
                        if (attr.isNotBlank() && rawVal.isNotBlank()) {
                            items.add(StyleItemDef(attr, rawVal))
                        }
                    }
                }
                out[name] = StyleDef(name = name, parent = parent, items = items)
            }
        }
    }

    internal fun parseStringResources(xml: String): List<String> = parseNamedResources(xml, "string")

    internal fun parseNamedResources(xml: String, tagName: String): List<String> {
        if (xml.isBlank()) return emptyList()
        val names = mutableListOf<String>()
        runCatching {
            val doc = parseXmlDocument(xml)
            val nodes = doc.getElementsByTagName(tagName)
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val nameAttr = el.getAttribute("name")
                if (nameAttr.isNotBlank()) {
                    names.add(nameAttr.trim().replace('.', '_'))
                }
            }
        }
        return names.distinct()
    }

    private fun parseViewIds(xml: String): List<String> {
        if (xml.isBlank()) return emptyList()
        val ids = mutableListOf<String>()
        runCatching {
            val doc = parseXmlDocument(xml)
            val nodes = doc.getElementsByTagName("*")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val idAttr = el.getAttribute("android:id")
                if (idAttr.isNotBlank() && idAttr.contains("@+id/")) {
                    val cleanId = idAttr.substringAfter("@+id/").trim()
                    if (cleanId.isNotBlank()) ids.add(cleanId)
                }
            }
        }
        return ids.distinct()
    }

    private fun buildRJava(
        pkg: String,
        typeOrder: List<Pair<String, List<String>>>,
        typeIdByName: Map<String, Int>
    ): String {
        val allTypes = listOf("string", "color", "style", "drawable", "mipmap", "layout", "menu", "dimen", "id")
        val namesByType = typeOrder.toMap()

        val sb = StringBuilder()
        sb.append("package $pkg;\n\n")
        sb.append("/* AUTO-GENERATED FILE. DO NOT MODIFY. */\n")
        sb.append("public final class R {\n")

        for (typeName in allTypes) {
            val typeId = typeIdByName[typeName] ?: 0
            val names = namesByType[typeName].orEmpty()
            sb.append("    public static final class $typeName {\n")
            names.forEachIndexed { idx, resName ->
                val javaField = resName.replace('.', '_')
                val hex = (0x7f shl 24) or (typeId shl 16) or idx
                sb.append("        public static final int $javaField = 0x${Integer.toHexString(hex)};\n")
            }
            sb.append("    }\n\n")
        }

        sb.append("}\n")
        return sb.toString()
    }
}

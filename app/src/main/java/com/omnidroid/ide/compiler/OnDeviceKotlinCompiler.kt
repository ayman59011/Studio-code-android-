package com.omnidroid.ide.compiler

import com.omnidroid.ide.model.IdeFile
import java.io.File

/**
 * On-Device Kotlin-to-JVM Source Lowering Compiler for OmniDroid Studio.
 *
 * Translates Android/JVM Kotlin `.kt` source files into valid Java 8 (`.java`) compilation units
 * under `build/generated/source/kotlin_compat/<variant>/` so Eclipse JDT (`ecj`) compiles Kotlin
 * classes, interfaces, enums, data classes, ViewBinding properties, lambdas, and Activities into
 * real `.class` bytecode files -> `classes.dex` via D8/R8.
 *
 * Includes `/* @kt:<path>:<line> */` source-mapping markers so ECJ diagnostics map back
 * directly to the originating `.kt` file and line.
 */
object OnDeviceKotlinCompiler {

    data class LoweredUnit(
        val originalPath: String,
        val outputJavaFile: File,
        val javaSource: String
    )

    data class KotlinLoweringResult(
        val units: List<LoweredUnit>,
        val logs: List<String>
    )

    private data class FieldInfo(
        val name: String,
        val javaType: String,
        val isMutable: Boolean
    )

    fun lowerKotlinFilesToJava(
        ktFiles: List<IdeFile>,
        outputRootDir: File,
        defaultPackage: String
    ): KotlinLoweringResult {
        if (!outputRootDir.exists()) outputRootDir.mkdirs()
        val logs = mutableListOf<String>()
        val units = mutableListOf<LoweredUnit>()

        // Index known class names across Kotlin files so constructor calls (`Intent(...)`) know `new`
        val knownClasses = mutableSetOf(
            "Intent", "Bundle", "Handler", "Looper", "Paint", "Rect", "RectF", "Path", "Matrix",
            "Thread", "Runnable", "ArrayList", "HashMap", "HashSet", "LinkedHashMap", "StringBuilder",
            "LinearLayout.LayoutParams", "FrameLayout.LayoutParams", "RelativeLayout.LayoutParams", "ViewGroup.LayoutParams",
            "LinearLayout", "FrameLayout", "RelativeLayout", "ScrollView", "HorizontalScrollView",
            "TextView", "Button", "EditText", "ImageView", "CheckBox", "Switch", "SeekBar", "ProgressBar",
            "View", "Toast", "AlertDialog", "GradientDrawable", "ColorDrawable", "ValueAnimator",
            "ObjectAnimator", "AccelerateDecelerateInterpolator", "DecelerateInterpolator", "Exception",
            "RuntimeException", "SimpleDateFormat", "Date", "Canvas", "Bitmap"
        )
        ktFiles.forEach { f ->
            Regex("""\b(?:class|data\s+class|enum\s+class|interface|object)\s+([A-Za-z0-9_]+)""")
                .findAll(f.content)
                .forEach { knownClasses.add(it.groupValues[1]) }
        }

        for (file in ktFiles) {
            val origPath = file.path.ifBlank { file.name }
            val loweredUnits = lowerSingleFile(
                source = file.content,
                originalPath = origPath,
                fileName = file.name,
                outputRootDir = outputRootDir,
                defaultPackage = defaultPackage,
                knownClasses = knownClasses
            )
            units.addAll(loweredUnits)
            logs.add("  -> [kotlinc] Lowered ${file.name} -> ${loweredUnits.size} Java compilation unit(s)")
        }

        return KotlinLoweringResult(units = units, logs = logs)
    }

    private fun lowerSingleFile(
        source: String,
        originalPath: String,
        fileName: String,
        outputRootDir: File,
        defaultPackage: String,
        knownClasses: Set<String>
    ): List<LoweredUnit> {
        val lines = source.lines()
        var pkg = defaultPackage
        val imports = mutableListOf<String>()
        val bodyLines = mutableListOf<Pair<Int, String>>()

        var i = 0
        while (i < lines.size) {
            val raw = lines[i]
            val trimmed = raw.trim()
            val lineNo = i + 1
            when {
                trimmed.startsWith("package ") -> {
                    pkg = trimmed.removePrefix("package").trim().removeSuffix(";")
                }
                trimmed.startsWith("import ") -> {
                    val imp = trimmed.removePrefix("import").trim().removeSuffix(";")
                    if (!isKotlinOnlyImport(imp)) {
                        imports.add(translateImport(imp))
                    }
                }
                else -> {
                    bodyLines.add(lineNo to raw)
                }
            }
            i++
        }

        val pkgDir = File(outputRootDir, pkg.replace('.', '/')).apply { mkdirs() }
        val topBlocks = splitTopLevelDeclarations(bodyLines)
        val resultUnits = mutableListOf<LoweredUnit>()

        if (topBlocks.isEmpty()) {
            val baseCls = fileName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_]"), "_")
            val outFile = File(pkgDir, "$baseCls.java")
            val javaSrc = buildString {
                appendLine("package $pkg;")
                appendLine()
                appendLine("public class $baseCls {}")
            }
            outFile.writeText(javaSrc)
            resultUnits.add(LoweredUnit(originalPath, outFile, javaSrc))
            return resultUnits
        }

        topBlocks.forEachIndexed { idx, block ->
            val clsName = block.typeName.ifBlank {
                if (idx == 0) fileName.substringBeforeLast('.') else "${fileName.substringBeforeLast('.')}_$idx"
            }
            val outFile = File(pkgDir, "$clsName.java")
            val translatedBody = when (block.kind) {
                "enum" -> translateEnumDeclaration(block, knownClasses, originalPath)
                "interface" -> translateInterfaceDeclaration(block, knownClasses, originalPath)
                "object" -> translateObjectDeclaration(block, knownClasses, originalPath)
                else -> translateClassDeclaration(block, pkg, knownClasses, originalPath)
            }
            val javaSource = buildString {
                appendLine("/* @kt:$originalPath:1 */")
                appendLine("package $pkg;")
                appendLine()
                imports.distinct().forEach { imp ->
                    appendLine("import $imp;")
                }
                if (imports.isNotEmpty()) appendLine()
                appendLine(translatedBody)
            }
            outFile.writeText(javaSource)
            resultUnits.add(LoweredUnit(originalPath, outFile, javaSource))
        }

        return resultUnits
    }

    private fun isKotlinOnlyImport(imp: String): Boolean {
        return imp.startsWith("kotlin.") || imp.startsWith("kotlinx.")
    }

    private fun translateImport(imp: String): String {
        return when (imp) {
            "android.graphics.Color" -> "android.graphics.Color"
            else -> imp
        }
    }

    private data class TopLevelBlock(
        val kind: String, // class, enum, interface, object
        val typeName: String,
        val headerLineNo: Int,
        val headerText: String,
        val bodyLines: List<Pair<Int, String>>
    )

    private fun splitTopLevelDeclarations(lines: List<Pair<Int, String>>): List<TopLevelBlock> {
        val blocks = mutableListOf<TopLevelBlock>()
        var idx = 0
        while (idx < lines.size) {
            val (lineNo, raw) = lines[idx]
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("/*") || trimmed.startsWith("*")) {
                idx++
                continue
            }

            // Collect full declaration header until opening '{' (at brace depth 0) or next top-level line
            val headerSb = StringBuilder(trimmed)
            var scanIdx = idx
            var foundBrace = hasTopLevelChar(headerSb.toString(), '{')
            while (!foundBrace && scanIdx + 1 < lines.size) {
                val nextTrim = lines[scanIdx + 1].second.trim()
                if (nextTrim.startsWith("class ") || nextTrim.startsWith("data class ") ||
                    nextTrim.startsWith("enum class ") || nextTrim.startsWith("interface ") ||
                    nextTrim.startsWith("object ") || nextTrim.startsWith("fun ")
                ) {
                    if (!headerSb.toString().endsWith(",") && !headerSb.toString().endsWith(":")) {
                        break
                    }
                }
                scanIdx++
                headerSb.append(" ").append(nextTrim)
                foundBrace = hasTopLevelChar(headerSb.toString(), '{')
            }

            val fullHeader = headerSb.toString().trim()
            val declMatch = Regex("""\b(data\s+class|enum\s+class|sealed\s+class|abstract\s+class|open\s+class|class|fun\s+interface|interface|object)\s+([A-Za-z0-9_]+)""")
                .find(fullHeader)

            if (declMatch == null) {
                idx = scanIdx + 1
                continue
            }

            val kindRaw = declMatch.groupValues[1].replace(Regex("\\s+"), " ")
            val kind = when {
                kindRaw.startsWith("enum") -> "enum"
                kindRaw.endsWith("interface") -> "interface"
                kindRaw == "object" -> "object"
                else -> "class"
            }
            val typeName = declMatch.groupValues[2]

            if (!foundBrace) {
                blocks.add(TopLevelBlock(kind, typeName, lineNo, fullHeader, emptyList()))
                idx = scanIdx + 1
                continue
            }

            // Collect lines inside braces
            val headerBeforeBrace = fullHeader.substringBefore('{').trim()
            val afterFirstBrace = fullHeader.substringAfter('{')
            var depth = countNetBraces(fullHeader)
            val collectedBody = mutableListOf<Pair<Int, String>>()
            if (afterFirstBrace.isNotBlank() && depth > 0) {
                collectedBody.add(lines[scanIdx].first to afterFirstBrace)
            } else if (afterFirstBrace.isNotBlank() && depth == 0) {
                val inner = afterFirstBrace.substringBeforeLast('}')
                if (inner.isNotBlank()) collectedBody.add(lines[scanIdx].first to inner)
            }

            var endIdx = scanIdx
            while (depth > 0 && endIdx + 1 < lines.size) {
                endIdx++
                val (ln, lText) = lines[endIdx]
                val prevDepth = depth
                depth += countNetBraces(lText)
                if (depth <= 0 && prevDepth > 0) {
                    val beforeClose = lText.substringBeforeLast('}')
                    if (beforeClose.isNotBlank()) collectedBody.add(ln to beforeClose)
                    break
                } else {
                    collectedBody.add(ln to lText)
                }
            }

            blocks.add(TopLevelBlock(kind, typeName, lineNo, headerBeforeBrace, collectedBody))
            idx = endIdx + 1
        }
        return blocks
    }

    private fun translateEnumDeclaration(
        block: TopLevelBlock,
        knownClasses: Set<String>,
        originalPath: String
    ): String {
        val header = block.headerText
        val afterName = header.substringAfter(block.typeName).trim()
        val ctorParams = if (afterName.startsWith("(")) {
            extractBalancedParensContent(afterName).orEmpty()
        } else ""
        val parsedParams = parseParameterList(ctorParams)

        val entries = mutableListOf<String>()
        val memberLines = mutableListOf<Pair<Int, String>>()
        var pastSemicolon = false
        for ((ln, raw) in block.bodyLines) {
            val t = raw.trim()
            if (t.isEmpty()) continue
            if (!pastSemicolon) {
                if (t.contains(';')) {
                    val before = t.substringBefore(';').trim().trimEnd(',')
                    if (before.isNotEmpty()) entries.add(before)
                    val after = t.substringAfter(';').trim()
                    if (after.isNotEmpty()) memberLines.add(ln to after)
                    pastSemicolon = true
                } else if (t.startsWith("fun ") || t.startsWith("val ") || t.startsWith("var ") || t.startsWith("companion ")) {
                    pastSemicolon = true
                    memberLines.add(ln to t)
                } else {
                    t.splitTopLevel(',').forEach { e ->
                        val ce = e.trim().trimEnd(',')
                        if (ce.isNotEmpty()) entries.add(ce)
                    }
                }
            } else {
                memberLines.add(ln to raw)
            }
        }

        val sb = StringBuilder()
        sb.appendLine("/* @kt:$originalPath:${block.headerLineNo} */")
        sb.appendLine("public enum ${block.typeName} {")
        if (entries.isNotEmpty()) {
            entries.forEachIndexed { idx, entry ->
                val sep = if (idx == entries.lastIndex) ";" else ","
                sb.appendLine("    $entry$sep")
            }
        } else {
            sb.appendLine("    ;")
        }
        parsedParams.forEach { p ->
            sb.appendLine("    public final ${p.javaType} ${p.name};")
        }
        if (parsedParams.isNotEmpty()) {
            val sig = parsedParams.joinToString(", ") { "${it.javaType} ${it.name}" }
            sb.appendLine("    ${block.typeName}($sig) {")
            parsedParams.forEach { p ->
                sb.appendLine("        this.${p.name} = ${p.name};")
            }
            sb.appendLine("    }")
        }
        if (memberLines.isNotEmpty()) {
            val emptyFields = LinkedHashMap<String, FieldInfo>()
            sb.appendLine(translateClassMembers(block.typeName, emptyList(), memberLines, knownClasses, originalPath, emptyFields))
        }
        sb.appendLine("}")
        return sb.toString()
    }

    private fun translateInterfaceDeclaration(
        block: TopLevelBlock,
        knownClasses: Set<String>,
        originalPath: String
    ): String {
        val sb = StringBuilder()
        sb.appendLine("/* @kt:$originalPath:${block.headerLineNo} */")
        sb.appendLine("public interface ${block.typeName} {")
        for ((ln, raw) in block.bodyLines) {
            val t = raw.trim()
            if (t.startsWith("fun ")) {
                val afterFun = t.removePrefix("fun ").trim()
                val mName = afterFun.substringBefore('(').trim()
                val paramsRaw = extractBalancedParensContent(afterFun).orEmpty()
                val afterParams = afterFun.substringAfter(")").trim()
                val retType = if (afterParams.startsWith(":")) {
                    mapKotlinType(afterParams.removePrefix(":").substringBefore("{").substringBefore("=").trim())
                } else "void"
                val javaParams = parseParameterList(paramsRaw).joinToString(", ") { "${it.javaType} ${it.name}" }
                sb.appendLine("    /* @kt:$originalPath:$ln */ $retType $mName($javaParams);")
            }
        }
        sb.appendLine("}")
        return sb.toString()
    }

    private fun translateObjectDeclaration(
        block: TopLevelBlock,
        knownClasses: Set<String>,
        originalPath: String
    ): String {
        val fieldTable = LinkedHashMap<String, FieldInfo>()
        val members = translateClassMembers(block.typeName, emptyList(), block.bodyLines, knownClasses, originalPath, fieldTable, forceStatic = true)
        return buildString {
            appendLine("/* @kt:$originalPath:${block.headerLineNo} */")
            appendLine("public class ${block.typeName} {")
            appendLine("    public static final ${block.typeName} INSTANCE = new ${block.typeName}();")
            append(members)
            appendLine("}")
        }
    }

    private fun translateClassDeclaration(
        block: TopLevelBlock,
        pkg: String,
        knownClasses: Set<String>,
        originalPath: String
    ): String {
        val header = block.headerText
        val afterName = header.substringAfter(block.typeName).trim()
        var ctorRaw = ""
        var afterCtor = afterName
        if (afterName.startsWith("(") || afterName.startsWith("private constructor(")) {
            val parenStart = afterName.indexOf('(')
            val content = extractBalancedParensContent(afterName.substring(parenStart)).orEmpty()
            ctorRaw = content
            afterCtor = afterName.substring(parenStart + content.length + 2).trim()
        }

        val superTypes = if (afterCtor.startsWith(":")) {
            afterCtor.removePrefix(":").splitTopLevel(',').map { it.trim() }.filter { it.isNotEmpty() }
        } else emptyList()

        var superCall: String? = null
        var extendsCls: String? = null
        val implementsList = mutableListOf<String>()

        for (st in superTypes) {
            val parenIdx = st.indexOf('(')
            if (parenIdx >= 0) {
                extendsCls = st.substring(0, parenIdx).trim()
                val argsRaw = extractBalancedParensContent(st.substring(parenIdx)).orEmpty()
                superCall = if (argsRaw.isBlank()) "super();" else "super(${translateExpr(argsRaw, knownClasses, emptyMap())});"
            } else {
                val cleanIface = st.trim()
                if (extendsCls == null && cleanIface.endsWith("Activity")) {
                    extendsCls = cleanIface
                } else {
                    implementsList.add(cleanIface)
                }
            }
        }

        val isAbstract = header.contains("abstract class")
        val ctorParams = parseParameterList(ctorRaw)
        val fieldTable = LinkedHashMap<String, FieldInfo>()
        ctorParams.forEach { p ->
            if (p.isProperty) {
                fieldTable[p.name] = FieldInfo(p.name, p.javaType, isMutable = p.isVar)
            }
        }

        val initStatements = mutableListOf<String>()
        val bodyWithoutInit = extractInitBlocksAndScanFields(block.bodyLines, initStatements, fieldTable, knownClasses)

        val membersJava = translateClassMembers(
            className = block.typeName,
            ctorParams = ctorParams,
            lines = bodyWithoutInit,
            knownClasses = knownClasses,
            originalPath = originalPath,
            fieldTable = fieldTable
        )

        return buildString {
            append("/* @kt:$originalPath:${block.headerLineNo} */\n")
            append("public ")
            if (isAbstract) append("abstract ")
            append("class ${block.typeName}")
            if (extendsCls != null) append(" extends $extendsCls")
            if (implementsList.isNotEmpty()) append(" implements ${implementsList.joinToString(", ")}")
            appendLine(" {")

            // Emit primary constructor fields
            ctorParams.filter { it.isProperty }.forEach { p ->
                appendLine("    public ${p.javaType} ${p.name};")
            }

            // Constructor if params, superCall, or init block exists
            if (ctorParams.isNotEmpty() || superCall != null || initStatements.isNotEmpty()) {
                val sig = ctorParams.joinToString(", ") { "${it.javaType} ${it.name}" }
                appendLine("    public ${block.typeName}($sig) {")
                if (superCall != null) appendLine("        $superCall")
                ctorParams.filter { it.isProperty }.forEach { p ->
                    appendLine("        this.${p.name} = ${p.name};")
                }
                initStatements.forEach { stmt ->
                    appendLine("        $stmt")
                }
                appendLine("    }")
            }

            append(membersJava)
            appendLine("}")
        }
    }

    private fun extractInitBlocksAndScanFields(
        lines: List<Pair<Int, String>>,
        initOut: MutableList<String>,
        fieldTable: LinkedHashMap<String, FieldInfo>,
        knownClasses: Set<String>
    ): List<Pair<Int, String>> {
        val remaining = mutableListOf<Pair<Int, String>>()
        var i = 0
        while (i < lines.size) {
            val (ln, raw) = lines[i]
            val t = raw.trim()
            if (t == "init {" || t.startsWith("init {")) {
                val blockBody = mutableListOf<Pair<Int, String>>()
                val after = t.substringAfter('{')
                var depth = countNetBraces(t)
                if (after.isNotBlank() && depth > 0) blockBody.add(ln to after)
                while (depth > 0 && i + 1 < lines.size) {
                    i++
                    val (cln, craw) = lines[i]
                    val prev = depth
                    depth += countNetBraces(craw)
                    if (depth <= 0 && prev > 0) {
                        val bef = craw.substringBeforeLast('}')
                        if (bef.isNotBlank()) blockBody.add(cln to bef)
                        break
                    } else {
                        blockBody.add(cln to craw)
                    }
                }
                initOut.addAll(translateStatementLines(blockBody, knownClasses, fieldTable))
                i++
                continue
            }
            remaining.add(ln to raw)
            i++
        }
        return remaining
    }

    private fun translateClassMembers(
        className: String,
        ctorParams: List<ParamInfo>,
        lines: List<Pair<Int, String>>,
        knownClasses: Set<String>,
        originalPath: String,
        fieldTable: LinkedHashMap<String, FieldInfo>,
        forceStatic: Boolean = false
    ): String {
        val sb = StringBuilder()
        var idx = 0
        while (idx < lines.size) {
            val (lineNo, raw) = lines[idx]
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("/*") || trimmed.startsWith("*")) {
                idx++
                continue
            }

            // Skip Kotlin-only annotations lines like @Suppress / @OptIn, convert @Volatile
            var lineWork = trimmed
            var isVolatile = forceStatic
            if (lineWork.contains("@Volatile")) {
                isVolatile = true
                lineWork = lineWork.replace("@Volatile", "").trim()
            }
            lineWork = lineWork.replace(Regex("""@(?:JvmStatic|Suppress|OptIn)\([^)]*\)"""), "").trim()
            if (lineWork.isEmpty() || lineWork.startsWith("@")) {
                idx++
                continue
            }

            // Handle companion object { ... }
            if (lineWork.startsWith("companion object")) {
                val compLines = mutableListOf<Pair<Int, String>>()
                var depth = countNetBraces(lineWork)
                while (depth == 0 && idx + 1 < lines.size) {
                    idx++
                    depth += countNetBraces(lines[idx].second)
                }
                while (depth > 0 && idx + 1 < lines.size) {
                    idx++
                    val (cln, craw) = lines[idx]
                    val prev = depth
                    depth += countNetBraces(craw)
                    if (depth <= 0 && prev > 0) {
                        val bef = craw.substringBeforeLast('}')
                        if (bef.isNotBlank()) compLines.add(cln to bef)
                        break
                    } else {
                        compLines.add(cln to craw)
                    }
                }
                sb.append(translateClassMembers(className, emptyList(), compLines, knownClasses, originalPath, fieldTable, forceStatic = true))
                idx++
                continue
            }

            // Handle nested interface / class / enum
            if (lineWork.contains(Regex("""\b(?:fun\s+)?interface\s+""")) || lineWork.contains(Regex("""\b(?:data\s+|enum\s+)?class\s+"""))) {
                val nestedLines = mutableListOf<Pair<Int, String>>()
                var depth = countNetBraces(lineWork)
                val firstHeader = lineWork.substringBefore('{').trim()
                val afterFirst = lineWork.substringAfter('{', "")
                if (afterFirst.isNotBlank() && depth > 0) nestedLines.add(lineNo to afterFirst)
                while (depth > 0 && idx + 1 < lines.size) {
                    idx++
                    val (cln, craw) = lines[idx]
                    val prev = depth
                    depth += countNetBraces(craw)
                    if (depth <= 0 && prev > 0) {
                        val bef = craw.substringBeforeLast('}')
                        if (bef.isNotBlank()) nestedLines.add(cln to bef)
                        break
                    } else {
                        nestedLines.add(cln to craw)
                    }
                }
                val typeM = Regex("""\b(?:interface|class)\s+([A-Za-z0-9_]+)""").find(firstHeader)
                val nestedName = typeM?.groupValues?.get(1) ?: "Nested"
                val nestedKind = when {
                    firstHeader.contains("enum") -> "enum"
                    firstHeader.contains("interface") -> "interface"
                    else -> "class"
                }
                val nestedBlock = TopLevelBlock(nestedKind, nestedName, lineNo, firstHeader, nestedLines)
                val translatedNested = when (nestedKind) {
                    "enum" -> translateEnumDeclaration(nestedBlock, knownClasses, originalPath)
                    "interface" -> translateInterfaceDeclaration(nestedBlock, knownClasses, originalPath)
                    else -> translateClassDeclaration(nestedBlock, "", knownClasses, originalPath)
                }
                sb.appendLine(translatedNested.replace("public class ", "public static class ").replace("public interface ", "public static interface ").prependIndent("    "))
                idx++
                continue
            }

            // Function declaration (`fun ` / `override fun ` / `private fun `)
            if (lineWork.contains(Regex("""(?:override\s+|private\s+|protected\s+|public\s+|open\s+|inline\s+)*fun\s+"""))) {
                val funcSb = StringBuilder(lineWork)
                var hasOpenBrace = lineWork.contains('{')
                var hasSingleExprEq = !hasOpenBrace && lineWork.substringAfter(')').contains('=')
                var depth = countNetBraces(lineWork)

                // Collect multi-line signature
                while (!hasOpenBrace && !hasSingleExprEq && idx + 1 < lines.size) {
                    idx++
                    val nextTrim = lines[idx].second.trim()
                    funcSb.append(" ").append(nextTrim)
                    if (nextTrim.contains('{')) {
                        hasOpenBrace = true
                        depth = countNetBraces(funcSb.toString())
                    } else if (nextTrim.contains('=')) {
                        hasSingleExprEq = true
                    }
                }

                val sigHeader = funcSb.toString()
                val funcBodyLines = mutableListOf<Pair<Int, String>>()
                if (hasOpenBrace) {
                    val afterBrace = sigHeader.substringAfter('{')
                    if (afterBrace.isNotBlank() && depth > 0) {
                        funcBodyLines.add(lineNo to afterBrace)
                    } else if (afterBrace.isNotBlank() && depth == 0) {
                        val inlineInner = afterBrace.substringBeforeLast('}')
                        if (inlineInner.isNotBlank()) funcBodyLines.add(lineNo to inlineInner)
                    }
                    while (depth > 0 && idx + 1 < lines.size) {
                        idx++
                        val (bln, braw) = lines[idx]
                        val prev = depth
                        depth += countNetBraces(braw)
                        if (depth <= 0 && prev > 0) {
                            val bef = braw.substringBeforeLast('}')
                            if (bef.isNotBlank()) funcBodyLines.add(bln to bef)
                            break
                        } else {
                            funcBodyLines.add(bln to braw)
                        }
                    }
                }

                sb.appendLine(
                    translateFunctionDeclaration(
                        header = sigHeader,
                        bodyLines = funcBodyLines,
                        lineNo = lineNo,
                        originalPath = originalPath,
                        knownClasses = knownClasses,
                        fieldTable = fieldTable,
                        forceStatic = forceStatic
                    )
                )
                idx++
                continue
            }

            // Property declaration (`val` / `var` / `const val` / `lateinit var`)
            if (lineWork.contains(Regex("""\b(?:const\s+)?(?:lateinit\s+)?(?:val|var)\s+"""))) {
                // Collect multi-line field initializer (e.g. `Paint().apply { ... }` or multi-line expression)
                val propSb = StringBuilder(lineWork)
                var depth = countNetBraces(lineWork)
                var parenDepth = countNetParens(lineWork)
                while ((depth > 0 || parenDepth > 0 || propSb.toString().trimEnd().endsWith("=")) && idx + 1 < lines.size) {
                    idx++
                    val nextLine = lines[idx].second.trim()
                    propSb.append("\n").append(nextLine)
                    depth += countNetBraces(nextLine)
                    parenDepth += countNetParens(nextLine)
                }

                // Check getter-only property (`val foo: Boolean get() = ...`)
                var nextGetterLine: String? = null
                if (!propSb.toString().contains("=") && idx + 1 < lines.size && lines[idx + 1].second.trim().startsWith("get()")) {
                    idx++
                    nextGetterLine = lines[idx].second.trim()
                }

                sb.appendLine(
                    translateFieldDeclaration(
                        declText = propSb.toString(),
                        getterLine = nextGetterLine,
                        lineNo = lineNo,
                        originalPath = originalPath,
                        knownClasses = knownClasses,
                        fieldTable = fieldTable,
                        isVolatile = isVolatile && !forceStatic,
                        forceStatic = forceStatic
                    )
                )
                idx++
                continue
            }

            idx++
        }
        return sb.toString()
    }

    private fun translateFieldDeclaration(
        declText: String,
        getterLine: String?,
        lineNo: Int,
        originalPath: String,
        knownClasses: Set<String>,
        fieldTable: LinkedHashMap<String, FieldInfo>,
        isVolatile: Boolean,
        forceStatic: Boolean
    ): String {
        val normalized = declText.replace('\n', ' ').trim()
        val isConst = normalized.contains(Regex("""\bconst\s+"""))
        val isPrivate = normalized.contains(Regex("""\bprivate\s+"""))
        val isVar = normalized.contains(Regex("""\bvar\s+"""))
        val clean = normalized
            .replace(Regex("""\b(?:private|protected|public|const|lateinit|override|open)\b"""), "")
            .trim()

        val afterKeyword = if (clean.startsWith("val ")) clean.removePrefix("val ").trim()
        else clean.removePrefix("var ").trim()

        val eqIdx = findTopLevelCharIndex(afterKeyword, '=')
        val lhs = (if (eqIdx >= 0) afterKeyword.substring(0, eqIdx) else afterKeyword).trim()
        val rhsRaw = (if (eqIdx >= 0) afterKeyword.substring(eqIdx + 1) else "").trim()

        val colonIdx = lhs.indexOf(':')
        val fieldName = (if (colonIdx >= 0) lhs.substring(0, colonIdx) else lhs).trim()
        val explicitTypeRaw = if (colonIdx >= 0) lhs.substring(colonIdx + 1).trim() else null

        if (getterLine != null) {
            val getterExpr = getterLine.substringAfter("=").trim()
            val retType = explicitTypeRaw?.let(::mapKotlinType) ?: inferJavaTypeFromExpr(getterExpr, knownClasses, fieldTable)
            val vis = if (isPrivate) "private " else "public "
            val stat = if (forceStatic) "static " else ""
            val cap = fieldName.replaceFirstChar { it.uppercase() }
            return "    /* @kt:$originalPath:$lineNo */ $vis$stat$retType get$cap() { return ${translateExpr(getterExpr, knownClasses, fieldTable)}; }"
        }

        // Check `.apply { ... }` on field initialization -> translate as static/helper or block expression
        if (rhsRaw.contains(".apply") && rhsRaw.contains("{")) {
            val ctorPart = rhsRaw.substringBefore(".apply").trim()
            val javaType = explicitTypeRaw?.let(::mapKotlinType) ?: inferJavaTypeFromExpr(ctorPart, knownClasses, fieldTable)
            val applyBody = rhsRaw.substringAfter(".apply").trim().removePrefix("{").removeSuffix("}").trim()
            fieldTable[fieldName] = FieldInfo(fieldName, javaType, isMutable = isVar)
            val vis = if (isPrivate) "private " else "public "
            val stat = if (forceStatic || isConst) "static " else ""
            val helperMethod = "__init_$fieldName"
            val initBody = applyBody.split(Regex("[;\n]")).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ") { stmt ->
                val tr = translateStatementLine(stmt, knownClasses, fieldTable + mapOf("__target" to FieldInfo("v", javaType, true)))
                if (tr.startsWith("set")) "v.$tr" else "v.${prefixReceiverForMember(tr, javaType)}"
            }
            return """
                /* @kt:$originalPath:$lineNo */
                $vis$stat$javaType $fieldName = $helperMethod();
                private $stat$javaType $helperMethod() {
                    $javaType v = ${translateExpr(ctorPart, knownClasses, fieldTable)};
                    $initBody
                    return v;
                }
            """.trimIndent().prependIndent("    ")
        }

        val javaType = explicitTypeRaw?.let(::mapKotlinType)
            ?: inferJavaTypeFromExpr(rhsRaw, knownClasses, fieldTable)

        fieldTable[fieldName] = FieldInfo(fieldName, javaType, isMutable = isVar)

        val mods = mutableListOf<String>()
        mods.add(if (isPrivate) "private" else "public")
        if (forceStatic || isConst) mods.add("static")
        if (!isVar && eqIdx >= 0 && !isVolatile) mods.add("final")
        if (isVolatile) mods.add("volatile")

        val declPrefix = "    /* @kt:$originalPath:$lineNo */ ${mods.joinToString(" ")} $javaType $fieldName"
        return if (rhsRaw.isNotEmpty()) {
            "$declPrefix = ${translateExpr(rhsRaw, knownClasses, fieldTable)};"
        } else {
            "$declPrefix;"
        }
    }

    private fun prefixReceiverForMember(stmt: String, targetType: String): String {
        val clean = stmt.trim()
        return when {
            clean.startsWith("color =") -> "setColor(${clean.substringAfter('=').trim().removeSuffix(";")});"
            clean.startsWith("textSize =") -> "setTextSize(${clean.substringAfter('=').trim().removeSuffix(";")});"
            clean.startsWith("isAntiAlias =") -> "setAntiAlias(${clean.substringAfter('=').trim().removeSuffix(";")});"
            clean.startsWith("style =") -> "setStyle(${clean.substringAfter('=').trim().removeSuffix(";")});"
            clean.startsWith("strokeWidth =") -> "setStrokeWidth(${clean.substringAfter('=').trim().removeSuffix(";")});"
            clean.startsWith("alpha =") -> "setAlpha(${clean.substringAfter('=').trim().removeSuffix(";")});"
            else -> clean
        }
    }

    private fun translateFunctionDeclaration(
        header: String,
        bodyLines: List<Pair<Int, String>>,
        lineNo: Int,
        originalPath: String,
        knownClasses: Set<String>,
        fieldTable: LinkedHashMap<String, FieldInfo>,
        forceStatic: Boolean
    ): String {
        val isOverride = header.contains(Regex("""\boverride\b"""))
        val isPrivate = header.contains(Regex("""\bprivate\b"""))
        val afterFun = header.substringAfter("fun ").trim()
        val funcName = afterFun.substringBefore('(').trim()
        val paramsRaw = extractBalancedParensContent(afterFun).orEmpty()
        val parsedParams = parseParameterList(paramsRaw)

        val afterParens = afterFun.substring(afterFun.indexOf(')') + 1).trim()
        val beforeBody = afterParens.substringBefore('{').trim()

        val isSingleExpr = bodyLines.isEmpty() && beforeBody.contains('=')
        val exprText = if (isSingleExpr) beforeBody.substringAfter('=').trim() else null

        val returnTypePart = beforeBody.substringBefore('=').trim()
        val retType = if (returnTypePart.startsWith(":")) {
            mapKotlinType(returnTypePart.removePrefix(":").trim())
        } else if (isSingleExpr && exprText != null) {
            inferJavaTypeFromExpr(exprText, knownClasses, fieldTable)
        } else {
            "void"
        }

        val localScope = LinkedHashMap<String, FieldInfo>(fieldTable)
        parsedParams.forEach { p ->
            localScope[p.name] = FieldInfo(p.name, p.javaType, isMutable = false)
        }

        val sb = StringBuilder()
        sb.appendLine("    /* @kt:$originalPath:$lineNo */")
        if (isOverride) sb.appendLine("    @Override")
        val vis = if (isPrivate && !isOverride) "private" else "public"
        val stat = if (forceStatic) " static" else ""
        val javaParams = parsedParams.joinToString(", ") { "${it.javaType} ${it.name}" }
        sb.appendLine("    $vis$stat $retType $funcName($javaParams) {")

        if (isSingleExpr && exprText != null) {
            val translated = translateExpr(exprText, knownClasses, localScope)
            if (retType == "void") {
                sb.appendLine("        $translated;")
            } else {
                sb.appendLine("        return $translated;")
            }
        } else {
            val translatedStmts = translateStatementLines(bodyLines, knownClasses, localScope)
            translatedStmts.forEach { s ->
                sb.appendLine("        $s")
            }
        }
        sb.append("    }")
        return sb.toString()
    }

    private fun translateStatementLines(
        lines: List<Pair<Int, String>>,
        knownClasses: Set<String>,
        scope: MutableMap<String, FieldInfo>
    ): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < lines.size) {
            val (ln, raw) = lines[i]
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("//")) {
                i++
                continue
            }

            // Collect multi-line statements when lambdas/parens/braces span multiple lines
            val stmtSb = StringBuilder(trimmed)
            var braceDepth = countNetBraces(trimmed)
            var parenDepth = countNetParens(trimmed)
            while ((braceDepth > 0 || parenDepth > 0) && i + 1 < lines.size) {
                i++
                stmtSb.append("\n").append(lines[i].second)
                braceDepth += countNetBraces(lines[i].second)
                parenDepth += countNetParens(lines[i].second)
            }

            val fullStmt = stmtSb.toString().trim()
            out.addAll(translateMultiOrSingleStatement(fullStmt, ln, knownClasses, scope))
            i++
        }
        return out
    }

    private fun translateMultiOrSingleStatement(
        stmt: String,
        lineNo: Int,
        knownClasses: Set<String>,
        scope: MutableMap<String, FieldInfo>
    ): List<String> {
        val result = mutableListOf<String>()

        // 1. Handle trailing block calls: `.setOnClickListener { ... }`, `postDelayed({ ... }, 1800)`, `Runnable { ... }`
        val singleLine = stmt.lines().joinToString(" ") { it.trim() }.trim()

        // `when (expr) { ... }` block
        if (singleLine.startsWith("when")) {
            val translatedWhen = translateWhenStatement(stmt, knownClasses, scope)
            if (translatedWhen != null) {
                result.add(translatedWhen)
                return result
            }
        }

        // `if (...) { ... } else { ... }` block
        if (singleLine.startsWith("if ") || singleLine.startsWith("if(")) {
            val translatedIf = translateBlockControlStatement("if", stmt, knownClasses, scope)
            if (translatedIf != null) {
                result.add(translatedIf)
                return result
            }
        }

        // `while (...) { ... }` block
        if (singleLine.startsWith("while ") || singleLine.startsWith("while(")) {
            val translatedWhile = translateBlockControlStatement("while", stmt, knownClasses, scope)
            if (translatedWhile != null) {
                result.add(translatedWhile)
                return result
            }
        }

        // `for (x in ...)` block
        if (singleLine.startsWith("for ") || singleLine.startsWith("for(")) {
            val translatedFor = translateForStatement(stmt, knownClasses, scope)
            if (translatedFor != null) {
                result.add(translatedFor)
                return result
            }
        }

        // `try { ... } catch (...) { ... } finally { ... }`
        if (singleLine.startsWith("try ") || singleLine.startsWith("try{")) {
            result.add(translateTryCatchBlock(stmt, knownClasses, scope))
            return result
        }

        // Handler.postDelayed({ ... }, 1800) or postDelayed({ ... }, 1800L)
        val postDelayedMatch = Regex("""^([\s\S]*?)\.postDelayed\s*\(\s*\{([\s\S]*)\}\s*,\s*([^)]+)\)$""").matchEntire(stmt)
        if (postDelayedMatch != null) {
            val recvRaw = postDelayedMatch.groupValues[1].lines().joinToString(" ") { it.trim() }.trim()
            val recv = translateExpr(recvRaw, knownClasses, scope)
            val bodyRaw = postDelayedMatch.groupValues[2].trim()
            val delayRaw = postDelayedMatch.groupValues[3].lines().joinToString(" ") { it.trim() }.trim()
            val delayArg = translateExpr(delayRaw, knownClasses, scope)
            val bodyStmts = splitBodyStatements(bodyRaw, knownClasses, scope)
            result.add("$recv.postDelayed(() -> { ${bodyStmts.joinToString(" ")} }, $delayArg);")
            return result
        }

        // Trailing lambda `target.method(args) { param -> ... }` or `target.method { ... }`
        val trailingLambdaMatch = Regex("""^([^{]+?)\s*\{([\s\S]*)\}$""").matchEntire(stmt)
        if (trailingLambdaMatch != null && !singleLine.startsWith("synchronized")) {
            val prefix = trailingLambdaMatch.groupValues[1].lines().joinToString(" ") { it.trim() }.trim()
            val bodyContent = trailingLambdaMatch.groupValues[2].trim()
            if (!prefix.startsWith("val ") && !prefix.startsWith("var ") && !prefix.startsWith("return ")) {
                val (lambdaParam, bodyClean) = extractLambdaParam(bodyContent)
                val childScope = HashMap(scope)
                if (lambdaParam != null && lambdaParam != "_") {
                    childScope[lambdaParam] = FieldInfo(lambdaParam, "android.view.View", false)
                }
                val bodyStmts = splitBodyStatements(bodyClean, knownClasses, childScope)
                val paramStr = if (lambdaParam != null && lambdaParam != "_") "($lambdaParam)" else if (prefix.contains("setOnClickListener") || prefix.contains("setOnItemClickListener") || prefix.contains("setOnCheckedChangeListener")) "(v)" else "()"
                val javaPrefix = translateExpr(prefix, knownClasses, scope)
                val callStr = if (javaPrefix.endsWith(")")) {
                    val beforeClose = javaPrefix.dropLast(1).trimEnd()
                    if (beforeClose.endsWith("(")) "$beforeClose$paramStr -> { ${bodyStmts.joinToString(" ")} })"
                    else "$beforeClose, $paramStr -> { ${bodyStmts.joinToString(" ")} })"
                } else {
                    "$javaPrefix($paramStr -> { ${bodyStmts.joinToString(" ")} })"
                }
                result.add("$callStr;")
                return result
            }
        }

        // Local variable declaration `val x = ...` or `var y: Type = ...`
        if (singleLine.startsWith("val ") || singleLine.startsWith("var ")) {
            val isVar = singleLine.startsWith("var ")
            val rest = singleLine.removePrefix(if (isVar) "var " else "val ").trim()
            val eqIdx = findTopLevelCharIndex(rest, '=')
            if (eqIdx >= 0) {
                val lhs = rest.substring(0, eqIdx).trim()
                val rhsRaw = rest.substring(eqIdx + 1).trim()
                val colonIdx = lhs.indexOf(':')
                val varName = (if (colonIdx >= 0) lhs.substring(0, colonIdx) else lhs).trim()
                val explicitType = if (colonIdx >= 0) mapKotlinType(lhs.substring(colonIdx + 1).trim()) else null

                val translatedRhs = translateExpr(rhsRaw, knownClasses, scope)
                val inferredType = explicitType ?: inferJavaTypeFromExpr(rhsRaw, knownClasses, scope)
                scope[varName] = FieldInfo(varName, inferredType, isVar)
                result.add("$inferredType $varName = $translatedRhs;")
                return result
            }
        }

        result.add(translateStatementLine(singleLine, knownClasses, scope))
        return result
    }

    private fun splitBodyStatements(
        bodyRaw: String,
        knownClasses: Set<String>,
        scope: MutableMap<String, FieldInfo>
    ): List<String> {
        val lines = bodyRaw.lines().mapIndexed { idx, l -> (idx + 1) to l }
        return translateStatementLines(lines, knownClasses, scope)
    }

    private fun extractLambdaParam(body: String): Pair<String?, String> {
        val arrowIdx = body.indexOf("->")
        if (arrowIdx in 1..40) {
            val before = body.substring(0, arrowIdx).trim()
            if (before.matches(Regex("""[A-Za-z0-9_,\s()]+""")) && !before.contains('\n')) {
                val param = before.trim().removeSurrounding("(", ")").split(',').first().trim()
                return param to body.substring(arrowIdx + 2).trim()
            }
        }
        return null to body
    }

    private fun translateStatementLine(
        line: String,
        knownClasses: Set<String>,
        scope: Map<String, FieldInfo>
    ): String {
        val t = line.trim().removeSuffix(";")
        if (t.isEmpty()) return ""
        if (t == "return") return "return;"
        if (t.startsWith("return ")) {
            val rest = t.removePrefix("return ").trim()
            return "return ${translateExpr(rest, knownClasses, scope)};"
        }
        if (t == "break" || t == "continue") return "$t;"

        // Handle assignment `lhs = rhs` or `lhs += rhs`
        val compoundOps = listOf("+=", "-=", "*=", "/=")
        for (op in compoundOps) {
            val opIdx = findTopLevelTokenIndex(t, op)
            if (opIdx > 0) {
                val lhs = translateExpr(t.substring(0, opIdx).trim(), knownClasses, scope)
                val rhs = translateExpr(t.substring(opIdx + op.length).trim(), knownClasses, scope)
                return "$lhs $op $rhs;"
            }
        }

        val eqIdx = findTopLevelAssignIndex(t)
        if (eqIdx > 0) {
            val lhs = t.substring(0, eqIdx).trim()
            val rhs = translateExpr(t.substring(eqIdx + 1).trim(), knownClasses, scope)
            val setterCall = tryTranslatePropertySetter(lhs, rhs, knownClasses, scope)
            if (setterCall != null) return "$setterCall;"
            val javaLhs = translateExpr(lhs, knownClasses, scope)
            return "$javaLhs = $rhs;"
        }

        return "${translateExpr(t, knownClasses, scope)};"
    }

    private fun tryTranslatePropertySetter(
        lhs: String,
        rhsJava: String,
        knownClasses: Set<String>,
        scope: Map<String, FieldInfo>
    ): String? {
        val setterProps = mapOf(
            "text" to "setText",
            "hint" to "setHint",
            "visibility" to "setVisibility",
            "isEnabled" to "setEnabled",
            "isChecked" to "setChecked",
            "alpha" to "setAlpha",
            "translationX" to "setTranslationX",
            "translationY" to "setTranslationY",
            "scaleX" to "setScaleX",
            "scaleY" to "setScaleY",
            "color" to "setColor",
            "textSize" to "setTextSize",
            "isAntiAlias" to "setAntiAlias",
            "duration" to "setDuration",
            "title" to "setTitle",
            "backgroundColor" to "setBackgroundColor",
            "textColor" to "setTextColor",
            "progress" to "setProgress",
            "max" to "setMax",
            "inputType" to "setInputType",
            "gravity" to "setGravity",
            "orientation" to "setOrientation",
            "contentDescription" to "setContentDescription",
            "cornerRadius" to "setCornerRadius",
            "background" to "setBackground",
            "layoutParams" to "setLayoutParams",
            "elevation" to "setElevation"
        )
        val dotIdx = lhs.lastIndexOf('.')
        if (dotIdx > 0) {
            val recv = lhs.substring(0, dotIdx).trim()
            val prop = lhs.substring(dotIdx + 1).trim()
            val setter = setterProps[prop]
            if (setter != null) {
                val javaRecv = translateExpr(recv, knownClasses, scope)
                return "$javaRecv.$setter($rhsJava)"
            }
        } else {
            // Standalone inside apply or View subclass (e.g. inside Activity `title = ...`)
            val setter = setterProps[lhs]
            if (setter != null && lhs !in scope) {
                return "$setter($rhsJava)"
            }
        }
        return null
    }

    private fun translateExpr(
        expr: String,
        knownClasses: Set<String>,
        scope: Map<String, FieldInfo>
    ): String {
        var s = expr.trim()
        if (s.isEmpty()) return ""

        // 1. Protect string literals and interpolate Kotlin `$var` / `${expr}`
        val placeholders = ArrayList<String>()
        s = protectAndInterpolateStrings(s, placeholders, knownClasses, scope)

        // 2. Class literals `MainActivity::class.java` -> `MainActivity.class`
        s = s.replace(Regex("""([A-Za-z0-9_.]+)::class\.java"""), "$1.class")

        // 3. `.toInt()`, `.toFloat()`, etc. on hex/numeric literals
        s = s.replace(Regex("""(0x[0-9A-Fa-f_]+)\.toInt\(\)""")) { m ->
            "((int) ${m.groupValues[1].replace("_", "")}L)"
        }
        s = s.replace(Regex("""([A-Za-z0-9_().]+)\.toInt\(\)"""), "((int) ($1))")
        s = s.replace(Regex("""([A-Za-z0-9_().]+)\.toFloat\(\)"""), "((float) ($1))")
        s = s.replace(Regex("""([A-Za-z0-9_().]+)\.toLong\(\)"""), "((long) ($1))")
        s = s.replace(Regex("""([A-Za-z0-9_().]+)\.toDouble\(\)"""), "((double) ($1))")
        s = s.replace(Regex("""\b([A-Za-z0-9_]+)\.toString\(\)""")) { m ->
            val name = m.groupValues[1]
            val jt = scope[name]?.javaType
            if (jt == "int" || jt == "long" || jt == "float" || jt == "double" || jt == "boolean") {
                "String.valueOf($name)"
            } else {
                m.value
            }
        }

        // 4. `findViewById<TextView>(R.id.x)` -> `((TextView) findViewById(R.id.x))`
        s = s.replace(Regex("""findViewById<([A-Za-z0-9_.]+)>\(([^)]+)\)""")) { m ->
            "((${mapKotlinType(m.groupValues[1])}) findViewById(${m.groupValues[2]}))"
        }

        // 5. Elvis operator `a ?: b`
        val elvisIdx = findTopLevelTokenIndex(s, "?:")
        if (elvisIdx > 0) {
            val left = translateExpr(restorePlaceholders(s.substring(0, elvisIdx).trim(), placeholders), knownClasses, scope)
            val right = translateExpr(restorePlaceholders(s.substring(elvisIdx + 2).trim(), placeholders), knownClasses, scope)
            return "(($left) != null ? ($left) : ($right))"
        }

        // 5b. Inline `if (cond) a else b` ternary expressions anywhere inside expression/arguments
        s = translateInlineIfExpressions(s, placeholders, knownClasses, scope)

        // 6. Collections & Kotlin stdlib functions
        s = s.replace(Regex("""\bmutableListOf<[^>]+>\(\)"""), "new java.util.ArrayList<>()")
        s = s.replace(Regex("""\barrayListOf<[^>]+>\(\)"""), "new java.util.ArrayList<>()")
        s = s.replace(Regex("""\bemptyList<[^>]+>\(\)"""), "java.util.Collections.emptyList()")
        s = s.replace(Regex("""\blistOf\(([^)]*)\)"""), "java.util.Arrays.asList($1)")
        s = s.replace(Regex("""\bmutableListOf\(([^)]*)\)""")) { m ->
            val args = m.groupValues[1].trim()
            if (args.isEmpty()) "new java.util.ArrayList<>()" else "new java.util.ArrayList<>(java.util.Arrays.asList($args))"
        }

        // 7. Kotlin `is` / `as` operators
        s = s.replace(Regex("""\bis\s+([A-Za-z0-9_.]+)"""), "instanceof $1")
        s = s.replace(Regex("""([A-Za-z0-9_.()]+)\s+as\s+([A-Za-z0-9_.]+)"""), "(($2) ($1))")

        // 8. Android Kotlin property sugar getters (idempotent for recursive translateExpr)
        s = s.replace(Regex("""\bthis\.resources\b(?!\s*\()"""), "this.getResources()")
        if (!scope.containsKey("layoutInflater")) {
            s = s.replace(Regex("""(?<!\.)\blayoutInflater\b(?!\s*\()"""), "getLayoutInflater()")
        }
        if (!scope.containsKey("applicationContext")) {
            s = s.replace(Regex("""(?<!\.)\bapplicationContext\b(?!\s*\()"""), "getApplicationContext()")
        }
        if (!scope.containsKey("supportActionBar")) {
            s = s.replace(Regex("""(?<!\.)\bsupportActionBar\b(?!\s*\()"""), "getActionBar()")
        }
        if (!scope.containsKey("resources")) {
            s = s.replace(Regex("""(?<!\.)\bresources\b(?![.(])"""), "getResources()")
        }
        if (!scope.containsKey("intent")) {
            s = s.replace(Regex("""(?<!\.)\bintent\b(?![.(])"""), "getIntent()")
            s = s.replace(Regex("""(?<!\.)\bintent\.get"""), "getIntent().get")
        }
        if (!scope.containsKey("window")) {
            s = s.replace(Regex("""(?<!\.)\bwindow\b\."""), "getWindow().")
        }
        s = s.replace(Regex("""\bholder\.surface\.isValid\b(?!\s*\()"""), "getHolder().getSurface().isValid()")
        s = s.replace(Regex("""\bholder\.lockCanvas\("""), "getHolder().lockCanvas(")
        s = s.replace(Regex("""\bholder\.unlockCanvasAndPost\("""), "getHolder().unlockCanvasAndPost(")
        s = s.replace(Regex("""\bevent\.action\b(?!\s*\()"""), "event.getAction()")
        s = s.replace(Regex("""\bevent\.x\b(?!\s*\()"""), "event.getX()")
        s = s.replace(Regex("""\bevent\.y\b(?!\s*\()"""), "event.getY()")
        s = s.replace(Regex("""\.root\b(?!\s*\()"""), ".getRoot()")
        s = s.replace(Regex("""\.text\.toString\(\)"""), ".getText().toString()")
        s = s.replace(Regex("""\.text\.trim\(\)"""), ".getText().toString().trim()")
        s = s.replace(Regex("""\.isChecked\b(?!\s*[=(])"""), ".isChecked()")
        s = s.replace(Regex("""\.isSelected\b(?!\s*[=(])"""), ".isSelected()")
        s = s.replace(Regex("""\.progress\b(?!\s*[=(])"""), ".getProgress()")
        s = s.replace(Regex("""\.isEmpty\(\)"""), ".isEmpty()")
        s = s.replace(Regex("""\.isNotEmpty\(\)"""), "!= null && !.isEmpty()") // guarded below
        s = s.replace(Regex("""([A-Za-z0-9_.()]+)!=\s*null\s*&&\s*!\.isEmpty\(\)"""), "(!$1.isEmpty())")
        s = s.replace(Regex("""\.isBlank\(\)"""), ".trim().isEmpty()")
        s = s.replace(Regex("""\.isNotBlank\(\)"""), ".trim().length() > 0")
        s = s.replace(Regex("""\.length\b(?!\s*\()"""), ".length()")

        // Safe calls `a?.b` -> `a.b`
        s = s.replace("?.", ".")
        s = s.replace("!!", "")

        // 9. Insert `new ` before known constructor invocations not preceded by `.`, `new `, `class `, `fun `
        knownClasses.forEach { cls ->
            val pattern = Regex("""(?<![.\w])${Regex.escape(cls)}\s*(?:<[^>]*>)?\s*\(""")
            s = pattern.replace(s) { m ->
                val beforeIdx = m.range.first
                val preceding = s.substring(0, beforeIdx).trimEnd()
                if (preceding.endsWith("new") || preceding.endsWith("class") || preceding.endsWith(".")) {
                    m.value
                } else {
                    "new ${m.value}"
                }
            }
        }

        return restorePlaceholders(s, placeholders)
    }

    private fun protectAndInterpolateStrings(
        input: String,
        placeholders: MutableList<String>,
        knownClasses: Set<String>,
        scope: Map<String, FieldInfo>
    ): String {
        val sb = StringBuilder()
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '"') {
                if (i + 2 < input.length && input[i + 1] == '"' && input[i + 2] == '"') {
                    val endIdx = input.indexOf("\"\"\"", i + 3)
                    val content = if (endIdx >= 0) input.substring(i + 3, endIdx) else input.substring(i + 3)
                    val javaStr = convertKotlinStringTemplate(content, isRaw = true, knownClasses = knownClasses, scope = scope)
                    val token = "__KSTR_${placeholders.size}__"
                    placeholders.add(javaStr)
                    sb.append(token)
                    i = if (endIdx >= 0) endIdx + 3 else input.length
                    continue
                } else {
                    val endIdx = findClosingQuote(input, i + 1, '"')
                    val content = input.substring(i + 1, endIdx)
                    val javaStr = convertKotlinStringTemplate(content, isRaw = false, knownClasses = knownClasses, scope = scope)
                    val token = "__KSTR_${placeholders.size}__"
                    placeholders.add(javaStr)
                    sb.append(token)
                    i = endIdx + 1
                    continue
                }
            }
            if (ch == '\'') {
                val endIdx = findClosingQuote(input, i + 1, '\'')
                val lit = input.substring(i, minOf(endIdx + 1, input.length))
                val token = "__KSTR_${placeholders.size}__"
                placeholders.add(lit)
                sb.append(token)
                i = endIdx + 1
                continue
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    private fun convertKotlinStringTemplate(
        rawContent: String,
        isRaw: Boolean,
        knownClasses: Set<String>,
        scope: Map<String, FieldInfo>
    ): String {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0

        fun flushLit() {
            if (cur.isNotEmpty()) {
                val escaped = if (isRaw) {
                    cur.toString().replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
                } else {
                    cur.toString()
                }
                parts.add("\"$escaped\"")
                cur.setLength(0)
            }
        }

        while (i < rawContent.length) {
            val ch = rawContent[i]
            if (ch == '\\' && i + 1 < rawContent.length && !isRaw) {
                if (rawContent[i + 1] == '$') {
                    cur.append('$')
                    i += 2
                    continue
                }
                cur.append(ch).append(rawContent[i + 1])
                i += 2
                continue
            }
            if (ch == '$' && i + 1 < rawContent.length) {
                val next = rawContent[i + 1]
                if (next == '{') {
                    val close = findMatchingBrace(rawContent, i + 1)
                    val inner = rawContent.substring(i + 2, close)
                    flushLit()
                    parts.add("(${translateExpr(inner, knownClasses, scope)})")
                    i = close + 1
                    continue
                } else if (next.isLetter() || next == '_') {
                    var end = i + 2
                    while (end < rawContent.length && (rawContent[end].isLetterOrDigit() || rawContent[end] == '_')) {
                        end++
                    }
                    val varName = rawContent.substring(i + 1, end)
                    flushLit()
                    parts.add("($varName)")
                    i = end
                    continue
                }
            }
            cur.append(ch)
            i++
        }
        flushLit()
        if (parts.isEmpty()) return "\"\""
        val joined = parts.joinToString(" + ")
        return if (parts.size == 1 && parts[0].startsWith("\"")) parts[0] else "($joined)"
    }

    private fun restorePlaceholders(text: String, placeholders: List<String>): String {
        var out = text
        placeholders.forEachIndexed { idx, value ->
            out = out.replace("__KSTR_${idx}__", value)
        }
        return out
    }

    private fun translateWhenStatement(
        stmt: String,
        knownClasses: Set<String>,
        scope: MutableMap<String, FieldInfo>
    ): String? {
        val openParen = stmt.indexOf('(')
        val openBrace = stmt.indexOf('{')
        if (openParen < 0 || openBrace < 0 || openParen > openBrace) return null
        val targetRaw = extractBalancedParensContent(stmt.substring(openParen)).orEmpty()
        val targetJava = translateExpr(targetRaw, knownClasses, scope)
        val body = stmt.substring(openBrace + 1, stmt.lastIndexOf('}')).trim()
        val branches = parseWhenBranches(body)
        if (branches.isEmpty()) return null

        val sb = StringBuilder()
        branches.forEachIndexed { idx, (condRaw, actionRaw) ->
            val prefix = if (idx == 0) "if" else if (condRaw == "else") "else" else "else if"
            val actionStmts = if (actionRaw.trim().startsWith("{")) {
                val inner = actionRaw.trim().removePrefix("{").removeSuffix("}").trim()
                splitBodyStatements(inner, knownClasses, scope).joinToString(" ")
            } else {
                translateStatementLine(actionRaw.trim(), knownClasses, scope)
            }
            if (condRaw == "else") {
                sb.append(" else { $actionStmts }")
            } else {
                val conds = condRaw.splitTopLevel(',').joinToString(" || ") { c ->
                    val ce = translateExpr(c.trim(), knownClasses, scope)
                    "java.util.Objects.equals($targetJava, $ce)"
                }
                sb.append("$prefix ($conds) { $actionStmts }")
            }
        }
        return sb.toString()
    }

    private fun parseWhenBranches(body: String): List<Pair<String, String>> {
        val branches = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i < body.length) {
            while (i < body.length && body[i].isWhitespace()) i++
            if (i >= body.length) break
            val arrowIdx = body.indexOf("->", i)
            if (arrowIdx < 0) break
            val cond = body.substring(i, arrowIdx).trim()
            var j = arrowIdx + 2
            while (j < body.length && body[j].isWhitespace()) j++
            if (j < body.length && body[j] == '{') {
                val close = findMatchingBrace(body, j)
                val action = body.substring(j, close + 1)
                branches.add(cond to action)
                i = close + 1
            } else {
                val nl = body.indexOf('\n', j).let { if (it < 0) body.length else it }
                val action = body.substring(j, nl).trim()
                branches.add(cond to action)
                i = nl + 1
            }
        }
        return branches
    }

    private fun translateBlockControlStatement(
        keyword: String,
        stmt: String,
        knownClasses: Set<String>,
        scope: MutableMap<String, FieldInfo>
    ): String? {
        val openParen = stmt.indexOf('(')
        if (openParen < 0) return null
        val condRaw = extractBalancedParensContent(stmt.substring(openParen)).orEmpty()
        val condJava = translateExpr(condRaw, knownClasses, scope)
        val afterParen = stmt.substring(openParen + condRaw.length + 2).trim()
        if (!afterParen.startsWith("{")) {
            val elseIdx = if (keyword == "if") findTopLevelKeywordIndex(afterParen, "else") else -1
            return if (elseIdx > 0) {
                val thenPart = translateStatementLine(afterParen.substring(0, elseIdx).trim(), knownClasses, scope)
                val elsePartRaw = afterParen.substring(elseIdx + 4).trim()
                val elsePart = if (elsePartRaw.startsWith("if")) {
                    translateBlockControlStatement("if", elsePartRaw, knownClasses, scope)
                        ?: translateStatementLine(elsePartRaw, knownClasses, scope)
                } else if (elsePartRaw.startsWith("{")) {
                    val inner = elsePartRaw.removePrefix("{").removeSuffix("}").trim()
                    "{ ${splitBodyStatements(inner, knownClasses, scope).joinToString(" ")} }"
                } else {
                    translateStatementLine(elsePartRaw, knownClasses, scope)
                }
                "$keyword ($condJava) $thenPart else $elsePart"
            } else {
                val single = translateStatementLine(afterParen, knownClasses, scope)
                "$keyword ($condJava) $single"
            }
        }
        val firstClose = findMatchingBrace(afterParen, 0)
        val ifInner = afterParen.substring(1, firstClose).trim()
        val ifStmts = splitBodyStatements(ifInner, knownClasses, scope).joinToString(" ")
        val rest = afterParen.substring(firstClose + 1).trim()
        val sb = StringBuilder("$keyword ($condJava) { $ifStmts }")
        if (rest.startsWith("else")) {
            val afterElse = rest.removePrefix("else").trim()
            if (afterElse.startsWith("if")) {
                val chained = translateBlockControlStatement("if", afterElse, knownClasses, scope)
                if (chained != null) sb.append(" else ").append(chained)
            } else if (afterElse.startsWith("{")) {
                val closeElse = findMatchingBrace(afterElse, 0)
                val elseInner = afterElse.substring(1, closeElse).trim()
                val elseStmts = splitBodyStatements(elseInner, knownClasses, scope).joinToString(" ")
                sb.append(" else { $elseStmts }")
            }
        }
        return sb.toString()
    }

    private fun translateForStatement(
        stmt: String,
        knownClasses: Set<String>,
        scope: MutableMap<String, FieldInfo>
    ): String? {
        val openParen = stmt.indexOf('(')
        val openBrace = stmt.indexOf('{')
        if (openParen < 0 || openBrace < 0) return null
        val spec = extractBalancedParensContent(stmt.substring(openParen)).orEmpty().trim()
        val bodyRaw = stmt.substring(openBrace + 1, stmt.lastIndexOf('}')).trim()
        val bodyStmts = splitBodyStatements(bodyRaw, knownClasses, scope).joinToString(" ")

        val untilM = Regex("""^([A-Za-z0-9_]+)\s+in\s+(.+?)\s+until\s+(.+)$""").matchEntire(spec)
        if (untilM != null) {
            val v = untilM.groupValues[1]
            val start = translateExpr(untilM.groupValues[2], knownClasses, scope)
            val end = translateExpr(untilM.groupValues[3], knownClasses, scope)
            return "for (int $v = $start; $v < ($end); $v++) { $bodyStmts }"
        }
        val rangeM = Regex("""^([A-Za-z0-9_]+)\s+in\s+(.+?)\.\.(.+)$""").matchEntire(spec)
        if (rangeM != null) {
            val v = rangeM.groupValues[1]
            val start = translateExpr(rangeM.groupValues[2], knownClasses, scope)
            val end = translateExpr(rangeM.groupValues[3], knownClasses, scope)
            return "for (int $v = $start; $v <= ($end); $v++) { $bodyStmts }"
        }
        val inM = Regex("""^([A-Za-z0-9_]+)\s+in\s+(.+)$""").matchEntire(spec)
        if (inM != null) {
            val v = inM.groupValues[1]
            val iter = translateExpr(inM.groupValues[2], knownClasses, scope)
            return "for (Object $v : $iter) { $bodyStmts }"
        }
        return null
    }

    private fun translateTryCatchBlock(
        stmt: String,
        knownClasses: Set<String>,
        scope: MutableMap<String, FieldInfo>
    ): String {
        val tryBrace = stmt.indexOf('{')
        if (tryBrace < 0) return stmt
        val tryClose = findMatchingBrace(stmt, tryBrace)
        val tryInner = stmt.substring(tryBrace + 1, tryClose).trim()
        val tryJava = splitBodyStatements(tryInner, knownClasses, scope).joinToString(" ")

        val sb = StringBuilder("try { $tryJava }")
        var rest = stmt.substring(tryClose + 1).trim()
        while (rest.isNotEmpty()) {
            if (rest.startsWith("catch")) {
                val openP = rest.indexOf('(')
                val paramRaw = if (openP >= 0) extractBalancedParensContent(rest.substring(openP)).orEmpty() else ""
                val afterP = if (openP >= 0) rest.substring(openP + paramRaw.length + 2).trim() else ""
                if (!afterP.startsWith("{")) break
                val closeB = findMatchingBrace(afterP, 0)
                val catchInner = afterP.substring(1, closeB).trim()
                val catchJava = splitBodyStatements(catchInner, knownClasses, scope).joinToString(" ")
                val parts = paramRaw.split(':')
                val varRaw = parts.getOrNull(0)?.trim().orEmpty()
                val varName = if (varRaw == "_" || varRaw.isEmpty()) "ignored" else varRaw
                val exType = mapKotlinType(parts.getOrNull(1)?.trim().orEmpty().ifEmpty { "Exception" })
                sb.append(" catch ($exType $varName) { $catchJava }")
                rest = afterP.substring(closeB + 1).trim()
            } else if (rest.startsWith("finally")) {
                val openB = rest.indexOf('{')
                if (openB < 0) break
                val closeB = findMatchingBrace(rest, openB)
                val finInner = rest.substring(openB + 1, closeB).trim()
                val finJava = splitBodyStatements(finInner, knownClasses, scope).joinToString(" ")
                sb.append(" finally { $finJava }")
                rest = rest.substring(closeB + 1).trim()
            } else {
                break
            }
        }
        return sb.toString()
    }

    private data class ParamInfo(
        val name: String,
        val javaType: String,
        val isProperty: Boolean,
        val isVar: Boolean
    )

    private fun parseParameterList(raw: String): List<ParamInfo> {
        if (raw.isBlank()) return emptyList()
        return raw.splitTopLevel(',').mapNotNull { item ->
            val t = item.trim().removeSuffix(",").trim()
            if (t.isEmpty()) return@mapNotNull null
            val isVar = t.startsWith("var ") || t.contains(" var ")
            val isVal = t.startsWith("val ") || t.contains(" val ")
            val clean = t
                .replace(Regex("""\b(?:val|var|override|private|public)\b"""), "")
                .trim()
            val eqCleaned = clean.substringBefore('=').trim()
            val name = eqCleaned.substringBefore(':').trim()
            val ktType = eqCleaned.substringAfter(':', "Object").trim()
            ParamInfo(
                name = name,
                javaType = mapKotlinType(ktType),
                isProperty = isVar || isVal,
                isVar = isVar
            )
        }
    }

    private fun mapKotlinType(kt: String): String {
        val t = kt.trim().removeSuffix("?")
        if (t.contains('<')) {
            val outer = t.substringBefore('<').trim()
            val innerRaw = t.substringAfter('<').substringBeforeLast('>').trim()
            if (outer == "Array") {
                return "${mapKotlinType(innerRaw)}[]"
            }
            val inner = innerRaw.splitTopLevel(',').joinToString(", ") {
                mapKotlinGenericArg(it.trim())
            }
            val javaOuter = when (outer) {
                "List", "MutableList" -> "java.util.List"
                "ArrayList" -> "java.util.ArrayList"
                "Map", "MutableMap" -> "java.util.Map"
                "HashMap" -> "java.util.HashMap"
                "Set", "MutableSet" -> "java.util.Set"
                else -> outer
            }
            return "$javaOuter<$inner>"
        }
        return when (t) {
            "Int" -> "int"
            "Long" -> "long"
            "Float" -> "float"
            "Double" -> "double"
            "Boolean" -> "boolean"
            "Byte" -> "byte"
            "Short" -> "short"
            "Char" -> "char"
            "Unit" -> "void"
            "Any" -> "Object"
            "CharSequence" -> "CharSequence"
            "String" -> "String"
            "Array" -> "Object[]"
            else -> t
        }
    }

    private fun mapKotlinGenericArg(arg: String): String {
        return when (arg.trim().removeSuffix("?")) {
            "Int" -> "Integer"
            "Long" -> "Long"
            "Float" -> "Float"
            "Double" -> "Double"
            "Boolean" -> "Boolean"
            "Any" -> "Object"
            else -> mapKotlinType(arg)
        }
    }

    private fun inferJavaTypeFromExpr(
        expr: String,
        knownClasses: Set<String>,
        scope: Map<String, FieldInfo>
    ): String {
        val e = expr.trim()
        if (e.isEmpty()) return "Object"
        if (e == "true" || e == "false" || e.contains(" == ") || e.contains(" != ")) return "boolean"
        if (e.startsWith("\"")) return "String"
        if (e.matches(Regex("""-?\d+[fF]"""))) return "float"
        if (e.matches(Regex("""-?\d+\.[0-9]+[fF]"""))) return "float"
        if (e.matches(Regex("""-?\d+\.[0-9]+"""))) return "double"
        if (e.matches(Regex("""-?\d+[lL]"""))) return "long"
        if (e.matches(Regex("""-?\d+""")) || e.contains(".toInt()")) return "int"
        if (e.startsWith("0x") && e.contains(".toInt()")) return "int"
        val findViewM = Regex("""findViewById<([A-Za-z0-9_.]+)>""").find(e)
        if (findViewM != null) return mapKotlinType(findViewM.groupValues[1])
        if (e.startsWith("ActivityMainBinding.inflate")) return "ActivityMainBinding"
        if (e.startsWith("listOf(") || e.startsWith("mutableListOf")) return "java.util.List<String>"
        val ctorM = Regex("""^(?:new\s+)?([A-Z][A-Za-z0-9_]*)\s*\(""").find(e)
        if (ctorM != null) return ctorM.groupValues[1]
        if (e.startsWith("holder.lockCanvas")) return "Canvas"
        if (e.contains(".lockCanvas(")) return "Canvas"
        if (e.contains("getStringExtra(") || e.contains(".text.toString()")) return "String"
        if (e in scope) return scope[e]!!.javaType
        if (e.contains('"')) return "String"
        return "Object"
    }

    private fun String.splitTopLevel(delimiter: Char): List<String> {
        val parts = mutableListOf<String>()
        var parens = 0
        var brackets = 0
        var braces = 0
        var angles = 0
        var inStr = false
        var start = 0
        for (idx in indices) {
            val c = this[idx]
            if (c == '"' && (idx == 0 || this[idx - 1] != '\\')) inStr = !inStr
            if (inStr) continue
            when (c) {
                '(' -> parens++
                ')' -> parens--
                '[' -> brackets++
                ']' -> brackets--
                '{' -> braces++
                '}' -> braces--
                '<' -> if (delimiter != '<') angles++
                '>' -> if (delimiter != '>' && angles > 0) angles--
                delimiter -> if (parens == 0 && brackets == 0 && braces == 0 && angles == 0) {
                    parts.add(substring(start, idx))
                    start = idx + 1
                }
            }
        }
        if (start <= length) parts.add(substring(start))
        return parts
    }

    private fun hasTopLevelChar(s: String, target: Char): Boolean {
        var inStr = false
        var inChar = false
        for (i in s.indices) {
            val c = s[i]
            if (c == '"' && !inChar && (i == 0 || s[i - 1] != '\\')) inStr = !inStr
            else if (c == '\'' && !inStr && (i == 0 || s[i - 1] != '\\')) inChar = !inChar
            else if (!inStr && !inChar && c == target) return true
        }
        return false
    }

    private fun countNetBraces(line: String): Int = countNetDelimiters(line, '{', '}')
    private fun countNetParens(line: String): Int = countNetDelimiters(line, '(', ')')

    private fun countNetDelimiters(line: String, open: Char, close: Char): Int {
        var net = 0
        var inStr = false
        var inChar = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            val n = if (i + 1 < line.length) line[i + 1] else '\u0000'
            if (!inStr && !inChar && c == '/' && n == '/') break
            if (c == '"' && !inChar && (i == 0 || line[i - 1] != '\\')) inStr = !inStr
            else if (c == '\'' && !inStr && (i == 0 || line[i - 1] != '\\')) inChar = !inChar
            else if (!inStr && !inChar) {
                if (c == open) net++
                else if (c == close) net--
            }
            i++
        }
        return net
    }

    private fun extractBalancedParensContent(textStartingWithParen: String): String? {
        val start = textStartingWithParen.indexOf('(')
        if (start < 0) return null
        var depth = 0
        var inStr = false
        for (i in start until textStartingWithParen.length) {
            val c = textStartingWithParen[i]
            if (c == '"' && (i == 0 || textStartingWithParen[i - 1] != '\\')) inStr = !inStr
            if (inStr) continue
            if (c == '(') depth++
            else if (c == ')') {
                depth--
                if (depth == 0) return textStartingWithParen.substring(start + 1, i)
            }
        }
        return textStartingWithParen.substring(start + 1)
    }

    private fun findMatchingBrace(text: String, openIdx: Int): Int {
        var depth = 0
        var inStr = false
        for (i in openIdx until text.length) {
            val c = text[i]
            if (c == '"' && (i == 0 || text[i - 1] != '\\')) inStr = !inStr
            if (inStr) continue
            if (c == '{') depth++
            else if (c == '}') {
                depth--
                if (depth == 0) return i
            }
        }
        return text.length - 1
    }

    private fun findClosingQuote(text: String, start: Int, quote: Char): Int {
        var i = start
        while (i < text.length) {
            if (text[i] == '\\') {
                i += 2
                continue
            }
            if (text[i] == quote) return i
            i++
        }
        return text.length - 1
    }

    private fun findTopLevelCharIndex(s: String, target: Char): Int {
        var parens = 0
        var braces = 0
        var inStr = false
        for (i in s.indices) {
            val c = s[i]
            if (c == '"' && (i == 0 || s[i - 1] != '\\')) inStr = !inStr
            if (inStr) continue
            when (c) {
                '(' -> parens++
                ')' -> parens--
                '{' -> braces++
                '}' -> braces--
                target -> if (parens == 0 && braces == 0) return i
            }
        }
        return -1
    }

    private fun findTopLevelAssignIndex(s: String): Int {
        var parens = 0
        var braces = 0
        var inStr = false
        for (i in s.indices) {
            val c = s[i]
            if (c == '"' && (i == 0 || s[i - 1] != '\\')) inStr = !inStr
            if (inStr) continue
            when (c) {
                '(' -> parens++
                ')' -> parens--
                '{' -> braces++
                '}' -> braces--
                '=' -> if (parens == 0 && braces == 0) {
                    val prev = if (i > 0) s[i - 1] else ' '
                    val next = if (i + 1 < s.length) s[i + 1] else ' '
                    if (prev !in setOf('=', '!', '<', '>') && next != '=') return i
                }
            }
        }
        return -1
    }

    private fun findTopLevelTokenIndex(s: String, token: String): Int {
        var parens = 0
        var braces = 0
        var inStr = false
        for (i in 0..(s.length - token.length)) {
            val c = s[i]
            if (c == '"' && (i == 0 || s[i - 1] != '\\')) inStr = !inStr
            if (inStr) continue
            when (c) {
                '(' -> parens++
                ')' -> parens--
                '{' -> braces++
                '}' -> braces--
                else -> if (parens == 0 && braces == 0 && s.startsWith(token, i)) return i
            }
        }
        return -1
    }

    private fun findTopLevelKeywordIndex(s: String, keyword: String): Int {
        var parens = 0
        var braces = 0
        var inStr = false
        for (i in 0..(s.length - keyword.length)) {
            val c = s[i]
            if (c == '"' && (i == 0 || s[i - 1] != '\\')) inStr = !inStr
            if (inStr) continue
            when (c) {
                '(' -> parens++
                ')' -> if (parens > 0) parens-- else return -1
                '{' -> braces++
                '}' -> if (braces > 0) braces-- else return -1
                else -> if (parens == 0 && braces == 0 && s.startsWith(keyword, i)) {
                    val prevOk = i == 0 || (!s[i - 1].isLetterOrDigit() && s[i - 1] != '_')
                    val endIdx = i + keyword.length
                    val nextOk = endIdx >= s.length || (!s[endIdx].isLetterOrDigit() && s[endIdx] != '_')
                    if (prevOk && nextOk) return i
                }
            }
        }
        return -1
    }

    private fun translateInlineIfExpressions(
        input: String,
        placeholders: List<String>,
        knownClasses: Set<String>,
        scope: Map<String, FieldInfo>
    ): String {
        var cur = input
        var guard = 0
        while (guard++ < 16) {
            val m = Regex("""\bif\s*\(""").find(cur) ?: break
            val ifStart = m.range.first
            val openParen = cur.indexOf('(', ifStart)
            val condRaw = extractBalancedParensContent(cur.substring(openParen)) ?: break
            val afterCondIdx = openParen + condRaw.length + 2
            if (afterCondIdx >= cur.length) break
            val tail = cur.substring(afterCondIdx)
            val elseIdx = findTopLevelKeywordIndex(tail, "else")
            if (elseIdx <= 0) break
            val thenRaw = tail.substring(0, elseIdx).trim().removeSurrounding("{", "}").trim()
            val afterElseStart = elseIdx + 4
            var parens = 0
            var braces = 0
            var endElseRel = tail.length
            for (j in afterElseStart until tail.length) {
                when (tail[j]) {
                    '(' -> parens++
                    ')' -> if (parens == 0 && braces == 0) { endElseRel = j; break } else parens--
                    '{' -> braces++
                    '}' -> if (braces == 0 && parens == 0) { endElseRel = j; break } else braces--
                    ',' -> if (parens == 0 && braces == 0) { endElseRel = j; break }
                    ';' -> if (parens == 0 && braces == 0) { endElseRel = j; break }
                }
            }
            val elseRaw = tail.substring(afterElseStart, endElseRel).trim().removeSurrounding("{", "}").trim()
            val condJava = translateExpr(restorePlaceholders(condRaw, placeholders), knownClasses, scope)
            val thenJava = translateExpr(restorePlaceholders(thenRaw, placeholders), knownClasses, scope)
            val elseJava = translateExpr(restorePlaceholders(elseRaw, placeholders), knownClasses, scope)
            val replacement = "(($condJava) ? ($thenJava) : ($elseJava))"
            cur = cur.substring(0, ifStart) + replacement + tail.substring(endElseRel)
        }
        return cur
    }
}

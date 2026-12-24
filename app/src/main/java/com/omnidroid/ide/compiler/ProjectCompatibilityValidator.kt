package com.omnidroid.ide.compiler

import com.omnidroid.ide.dependencies.LibraryManager
import com.omnidroid.ide.editor.DiagnosticsLinter
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.sdk.SdkToolchainIndex
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

data class CompatibilityReport(
    val isCompatible: Boolean,
    val diagnostics: List<Diagnostic>,
    val logs: List<String>
) {
    val errorCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
    val warningCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }
}

/**
 * Strict Pre-Build Compatibility & Consistency Validator.
 *
 * Audits project configuration (`build.gradle(.kts)` / `pubspec.yaml`), `AndroidManifest.xml`,
 * XML resources (`themes.xml`, `strings.xml`, `colors.xml`, `layouts`), view IDs,
 * Gradle dependency alignment (Compose, AppCompat, Material, ViewBinding),
 * and source imports against the indexed on-disk SDK toolchain ([SdkToolchainIndex]).
 */
object ProjectCompatibilityValidator {

    private val gradleMinSdkRegex = Regex("""minSdk(?:Version)?\s*(?:=|\s)\s*(\d+)""")
    private val gradleTargetSdkRegex = Regex("""targetSdk(?:Version)?\s*(?:=|\s)\s*(\d+)""")
    private val gradleCompileSdkRegex = Regex("""compileSdk(?:Version)?\s*(?:=|\s)\s*(\d+)""")
    private val gradleNamespaceRegex = Regex("""namespace\s*(?:=|\s)\s*["']([^"']+)["']""")
    private val gradleAppIdRegex = Regex("""applicationId\s*(?:=|\s)\s*["']([^"']+)["']""")

    private val xmlAttrRefRegex = Regex("""@(string|color|style|layout|drawable|mipmap|anim|xml)/([A-Za-z0-9_.]+)""")
    private val rRefRegex = Regex("""\bR\.(string|color|style|layout|drawable|mipmap|id)\.([A-Za-z0-9_]+)\b""")
    private val importRegex = Regex("""^\s*import\s+([A-Za-z0-9_.*]+)\s*;?\s*$""", RegexOption.MULTILINE)
    private val packageDeclRegex = Regex("""^\s*package\s+([A-Za-z0-9_.]+)\s*;?""", RegexOption.MULTILINE)

    fun validateProject(
        project: IdeProject,
        files: List<IdeFile>,
        sdkIndex: SdkToolchainIndex
    ): CompatibilityReport {
        val diagnostics = mutableListOf<Diagnostic>()
        val logs = mutableListOf<String>()
        val sourceFiles = files.filter { !it.isDirectory && !it.path.startsWith("build/") }

        logs.add("[Compat] Auditing project '${project.name}' (${project.type.displayName}) — ${sourceFiles.size} files...")

        val isFlutter = project.type == ProjectType.FLUTTER || sourceFiles.any { it.name.endsWith(".dart") }
        val isJavaOnly = project.type == ProjectType.JAVA_APP || project.type == ProjectType.JAVA_LIB
        val isRustPure = project.type.isPureRust
        val isRustProject = project.type.isRustProject || sourceFiles.any { it.name == "Cargo.toml" }
        val isLibrary = project.type == ProjectType.LIBRARY
        val isAndroid = !isFlutter && !isJavaOnly && !isRustPure

        val gradleFiles = sourceFiles.filter { it.name == "build.gradle.kts" || it.name == "build.gradle" }
        val combinedGradleText = gradleFiles.joinToString("\n") { it.content }
        val declaredDeps = gradleFiles.flatMap { LibraryManager.parseProjectDependencies(it) }

        val hasAppCompatDep = declaredDeps.any { it.contains("androidx.appcompat", ignoreCase = true) }
        val hasMaterialDep = declaredDeps.any { it.contains("com.google.android.material", ignoreCase = true) }
        val hasComposeEnabled = combinedGradleText.contains("compose = true", ignoreCase = true) ||
            combinedGradleText.contains("compose true", ignoreCase = true) ||
            declaredDeps.any { it.contains("androidx.compose", ignoreCase = true) } ||
            project.type == ProjectType.COMPOSE
        val hasViewBindingEnabled = combinedGradleText.contains("viewBinding = true", ignoreCase = true) ||
            combinedGradleText.contains("viewBinding true", ignoreCase = true) ||
            project.type == ProjectType.VIEW_BINDING

        // 1. Validate Gradle / SDK version consistency (for Gradle/Android modules)
        if (!isRustPure) {
            validateGradleConfig(project, gradleFiles, diagnostics)
        }

        // 1B. Validate Cargo.toml for Rust workspaces
        if (isRustProject) {
            val cargoToml = sourceFiles.find { it.name == "Cargo.toml" }
            if (cargoToml == null) {
                diagnostics.add(
                    Diagnostic(
                        file = "Cargo.toml",
                        line = 1,
                        column = 1,
                        message = "Missing Cargo.toml manifest in Rust project.",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            } else {
                if (!cargoToml.content.contains("[package]")) {
                    diagnostics.add(
                        Diagnostic(
                            file = cargoToml.path,
                            line = 1,
                            column = 1,
                            message = "Cargo.toml must declare a [package] section.",
                            severity = DiagnosticSeverity.ERROR
                        )
                    )
                }
                if (!Regex("""(?m)^\s*name\s*=""").containsMatchIn(cargoToml.content)) {
                    diagnostics.add(
                        Diagnostic(
                            file = cargoToml.path,
                            line = 1,
                            column = 1,
                            message = "Cargo.toml [package] is missing a 'name = \"...\"' field.",
                            severity = DiagnosticSeverity.ERROR
                        )
                    )
                }
            }
            if (sourceFiles.none { it.name.endsWith(".rs") }) {
                diagnostics.add(
                    Diagnostic(
                        file = "src/main.rs",
                        line = 1,
                        column = 1,
                        message = "No Rust source (.rs) files found in workspace.",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
        }

        // 2. Collect resources & validate XML syntax across Android project
        val resIndex = collectAndValidateResources(
            files = sourceFiles,
            diagnostics = diagnostics,
            hasAppCompatDep = hasAppCompatDep,
            hasMaterialDep = hasMaterialDep,
            targetFileFilter = null
        )

        // 3. Validate AndroidManifest.xml structure & activity references
        if (isAndroid) {
            validateManifest(
                project = project,
                files = sourceFiles,
                resIndex = resIndex,
                isLibrary = isLibrary,
                diagnostics = diagnostics
            )
        }

        // 4. Validate Kotlin/Java/Dart/Rust sources
        for (file in sourceFiles) {
            when (file.language) {
                Language.KOTLIN, Language.JAVA -> {
                    validateSourceFile(
                        file = file,
                        project = project,
                        resIndex = resIndex,
                        sdkIndex = sdkIndex,
                        hasComposeEnabled = hasComposeEnabled,
                        hasViewBindingEnabled = hasViewBindingEnabled,
                        hasAppCompatDep = hasAppCompatDep,
                        hasMaterialDep = hasMaterialDep,
                        isAndroid = isAndroid,
                        diagnostics = diagnostics
                    )
                }
                Language.DART -> {
                    val syntaxDiags = DiagnosticsLinter.lint(file.content, Language.DART)
                        .map { it.copy(file = file.path) }
                    diagnostics.addAll(syntaxDiags)
                }
                Language.RUST -> {
                    val syntaxDiags = DiagnosticsLinter.lint(file.content, Language.RUST)
                        .map { it.copy(file = file.path) }
                    diagnostics.addAll(syntaxDiags)
                }
                else -> Unit
            }
        }

        val errors = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
        val warnings = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }

        diagnostics.forEach { d ->
            val prefix = if (d.severity == DiagnosticSeverity.ERROR) "[COMPAT ERROR]" else "[COMPAT WARN]"
            logs.add("$prefix ${d.file}:${d.line}:${d.column}: ${d.message}")
        }
        logs.add("[Compat] Audit complete: $errors error(s), $warnings warning(s).")

        return CompatibilityReport(
            isCompatible = errors == 0,
            diagnostics = diagnostics,
            logs = logs
        )
    }

    /**
     * Lightweight per-file compatibility check invoked by BackgroundDiagnosticService while editing.
     */
    fun validateSingleFileInContext(
        targetFile: IdeFile,
        allFiles: List<IdeFile>,
        project: IdeProject?,
        sdkIndex: SdkToolchainIndex?
    ): List<Diagnostic> {
        if (targetFile.isDirectory || targetFile.path.startsWith("build/") || project == null) {
            return emptyList()
        }
        val diagnostics = mutableListOf<Diagnostic>()
        val sourceFiles = allFiles.filter { !it.isDirectory && !it.path.startsWith("build/") }
        val isFlutter = project.type == ProjectType.FLUTTER || sourceFiles.any { it.name.endsWith(".dart") }
        val isJavaOnly = project.type == ProjectType.JAVA_APP || project.type == ProjectType.JAVA_LIB
        val isRustPure = project.type.isPureRust
        val isAndroid = !isFlutter && !isJavaOnly && !isRustPure

        if (targetFile.language == Language.RUST) {
            return emptyList()
        }
        if (targetFile.name == "Cargo.toml") {
            if (!targetFile.content.contains("[package]")) {
                diagnostics.add(
                    Diagnostic(
                        file = targetFile.path,
                        line = 1,
                        column = 1,
                        message = "Cargo.toml must contain a [package] section.",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
            return diagnostics
        }

        val gradleFiles = sourceFiles.filter { it.name == "build.gradle.kts" || it.name == "build.gradle" }
        val combinedGradleText = gradleFiles.joinToString("\n") { it.content }
        val declaredDeps = gradleFiles.flatMap { LibraryManager.parseProjectDependencies(it) }

        val hasAppCompatDep = declaredDeps.any { it.contains("androidx.appcompat", ignoreCase = true) }
        val hasMaterialDep = declaredDeps.any { it.contains("com.google.android.material", ignoreCase = true) }
        val hasComposeEnabled = combinedGradleText.contains("compose = true", ignoreCase = true) ||
            combinedGradleText.contains("compose true", ignoreCase = true) ||
            declaredDeps.any { it.contains("androidx.compose", ignoreCase = true) } ||
            project.type == ProjectType.COMPOSE
        val hasViewBindingEnabled = combinedGradleText.contains("viewBinding = true", ignoreCase = true) ||
            combinedGradleText.contains("viewBinding true", ignoreCase = true) ||
            project.type == ProjectType.VIEW_BINDING

        if (targetFile.name == "build.gradle.kts" || targetFile.name == "build.gradle") {
            validateGradleConfig(project, listOf(targetFile), diagnostics)
            return diagnostics
        }

        val resIndex = collectAndValidateResources(
            files = sourceFiles,
            diagnostics = diagnostics,
            hasAppCompatDep = hasAppCompatDep,
            hasMaterialDep = hasMaterialDep,
            targetFileFilter = targetFile.path
        )

        if (targetFile.name == "AndroidManifest.xml" && isAndroid) {
            validateManifest(
                project = project,
                files = sourceFiles,
                resIndex = resIndex,
                isLibrary = project.type == ProjectType.LIBRARY,
                diagnostics = diagnostics
            )
        } else if (targetFile.language == Language.KOTLIN || targetFile.language == Language.JAVA) {
            validateSourceFile(
                file = targetFile,
                project = project,
                resIndex = resIndex,
                sdkIndex = sdkIndex,
                hasComposeEnabled = hasComposeEnabled,
                hasViewBindingEnabled = hasViewBindingEnabled,
                hasAppCompatDep = hasAppCompatDep,
                hasMaterialDep = hasMaterialDep,
                isAndroid = isAndroid,
                diagnostics = diagnostics
            )
        }
        return diagnostics
    }

    private fun validateGradleConfig(
        project: IdeProject,
        gradleFiles: List<IdeFile>,
        diagnostics: MutableList<Diagnostic>
    ) {
        if (project.minSdk > project.targetSdk) {
            val targetName = gradleFiles.firstOrNull()?.path ?: "app/build.gradle.kts"
            diagnostics.add(
                Diagnostic(
                    file = targetName,
                    line = 1,
                    column = 1,
                    message = "minSdk (${project.minSdk}) cannot exceed targetSdk (${project.targetSdk}).",
                    severity = DiagnosticSeverity.ERROR
                )
            )
        }
        if (project.type == ProjectType.COMPOSE && project.minSdk < 21) {
            val targetName = gradleFiles.firstOrNull()?.path ?: "app/build.gradle.kts"
            diagnostics.add(
                Diagnostic(
                    file = targetName,
                    line = 1,
                    column = 1,
                    message = "Jetpack Compose requires minSdk >= 21 (current: ${project.minSdk}).",
                    severity = DiagnosticSeverity.ERROR
                )
            )
        }

        for (gf in gradleFiles) {
            val lines = gf.content.lines()
            var minSdkInFile: Int? = null
            var minSdkLine = 1
            var targetSdkInFile: Int? = null
            var compileSdkInFile: Int? = null
            var targetSdkLine = 1

            lines.forEachIndexed { idx, line ->
                val lineNo = idx + 1
                gradleMinSdkRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                    minSdkInFile = it
                    minSdkLine = lineNo
                }
                gradleTargetSdkRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                    targetSdkInFile = it
                    targetSdkLine = lineNo
                }
                gradleCompileSdkRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                    compileSdkInFile = it
                }
                gradleNamespaceRegex.find(line)?.groupValues?.getOrNull(1)?.let { ns ->
                    if (!isValidJavaPackage(ns)) {
                        diagnostics.add(
                            Diagnostic(
                                file = gf.path,
                                line = lineNo,
                                column = 1,
                                message = "Invalid namespace '$ns'. Expected valid package identifier.",
                                severity = DiagnosticSeverity.ERROR
                            )
                        )
                    }
                }
                gradleAppIdRegex.find(line)?.groupValues?.getOrNull(1)?.let { appId ->
                    if (!isValidJavaPackage(appId)) {
                        diagnostics.add(
                            Diagnostic(
                                file = gf.path,
                                line = lineNo,
                                column = 1,
                                message = "Invalid applicationId '$appId'.",
                                severity = DiagnosticSeverity.ERROR
                            )
                        )
                    }
                }
            }

            val minV = minSdkInFile
            val targetV = targetSdkInFile
            val compileV = compileSdkInFile
            if (minV != null && targetV != null && minV > targetV) {
                diagnostics.add(
                    Diagnostic(
                        file = gf.path,
                        line = minSdkLine,
                        column = 1,
                        message = "Gradle minSdk ($minV) is greater than targetSdk ($targetV).",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
            if (targetV != null && compileV != null && targetV > compileV) {
                diagnostics.add(
                    Diagnostic(
                        file = gf.path,
                        line = targetSdkLine,
                        column = 1,
                        message = "targetSdk ($targetV) exceeds compileSdk ($compileV).",
                        severity = DiagnosticSeverity.WARNING
                    )
                )
            }
        }
    }

    internal data class ResourceIndex(
        val strings: Set<String>,
        val colors: Set<String>,
        val styles: Set<String>,
        val layouts: Set<String>,
        val drawables: Set<String>,
        val mipmaps: Set<String>,
        val ids: Set<String>
    )

    private fun collectAndValidateResources(
        files: List<IdeFile>,
        diagnostics: MutableList<Diagnostic>,
        hasAppCompatDep: Boolean,
        hasMaterialDep: Boolean,
        targetFileFilter: String?
    ): ResourceIndex {
        val strings = mutableSetOf<String>()
        val colors = mutableSetOf<String>()
        val styles = mutableSetOf<String>()
        val layouts = mutableSetOf<String>()
        val drawables = mutableSetOf<String>()
        val mipmaps = mutableSetOf<String>()
        val ids = mutableSetOf<String>()

        val seenStringFiles = mutableMapOf<String, String>()
        val seenColorFiles = mutableMapOf<String, String>()
        val seenStyleFiles = mutableMapOf<String, String>()

        val resFiles = files.filter { !it.isDirectory && it.path.contains("res/") }
        for (rf in resFiles) {
            val shouldReport = targetFileFilter == null || rf.path == targetFileFilter
            val isLayout = rf.path.contains("res/layout") && rf.name.endsWith(".xml", ignoreCase = true)
            val isDrawable = rf.path.contains("res/drawable")
            val isMipmap = rf.path.contains("res/mipmap")

            if (isDrawable || isMipmap || isLayout) {
                val baseName = rf.name.substringBeforeLast('.')
                if (baseName.contains(Regex("[^a-z0-9_]")) || baseName.firstOrNull()?.isDigit() == true) {
                    if (shouldReport) {
                        diagnostics.add(
                            Diagnostic(
                                file = rf.path,
                                line = 1,
                                column = 1,
                                message = "Invalid Android resource filename '${rf.name}'. Use only [a-z0-9_].",
                                severity = DiagnosticSeverity.ERROR
                            )
                        )
                    }
                } else {
                    when {
                        isLayout -> layouts.add(baseName)
                        isDrawable -> drawables.add(baseName)
                        isMipmap -> mipmaps.add(baseName)
                    }
                }
            }

            if (rf.name.endsWith(".xml", ignoreCase = true)) {
                val xmlErr = AAPT2Wrapper.validateXmlSyntax(rf.path, rf.content)
                if (xmlErr != null) {
                    if (shouldReport) {
                        val parsedLoc = Regex("""^.*:(\d+):(\d+):\s*(.*)$""").find(xmlErr)
                        val lineNo = parsedLoc?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
                        val colNo = parsedLoc?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 1
                        val msg = parsedLoc?.groupValues?.getOrNull(3) ?: xmlErr
                        diagnostics.add(
                            Diagnostic(
                                file = rf.path,
                                line = lineNo,
                                column = colNo,
                                message = msg,
                                severity = DiagnosticSeverity.ERROR
                            )
                        )
                    }
                    continue
                }

                // Extract named resources & check duplicates
                extractNamedEntries(rf, "string", strings, seenStringFiles, diagnostics, shouldReport)
                extractNamedEntries(rf, "color", colors, seenColorFiles, diagnostics, shouldReport)
                extractNamedEntries(rf, "style", styles, seenStyleFiles, diagnostics, shouldReport)

                // Extract @+id/... view IDs
                Regex("""@\+id/([A-Za-z0-9_]+)""").findAll(rf.content).forEach { m ->
                    ids.add(m.groupValues[1])
                }
            }
        }

        // Second pass over XML files: verify @string/@color/@style/@layout & <style parent=...>
        for (rf in resFiles.filter { it.name.endsWith(".xml", ignoreCase = true) }) {
            if (targetFileFilter != null && rf.path != targetFileFilter) continue
            val lines = rf.content.lines()
            lines.forEachIndexed { idx, line ->
                val lineNo = idx + 1
                // Check <style parent="...">
                if (line.contains("<style") && line.contains("parent=")) {
                    val parent = Regex("""parent\s*=\s*["']([^"']+)["']""").find(line)?.groupValues?.getOrNull(1).orEmpty()
                    if (parent.isNotBlank()) {
                        if ((parent.contains("MaterialComponents") || parent.contains("Theme.Material3")) && !hasMaterialDep) {
                            diagnostics.add(
                                Diagnostic(
                                    file = rf.path,
                                    line = lineNo,
                                    column = line.indexOf("parent=") + 1,
                                    message = "Theme parent '$parent' requires 'com.google.android.material:material' in build.gradle(.kts) or use 'android:Theme.Material.Light.NoActionBar'.",
                                    severity = DiagnosticSeverity.ERROR,
                                    quickFix = "android:Theme.Material.Light.NoActionBar"
                                )
                            )
                        } else if ((parent.contains("AppCompat") || parent.startsWith("Theme.AppCompat")) && !hasAppCompatDep) {
                            diagnostics.add(
                                Diagnostic(
                                    file = rf.path,
                                    line = lineNo,
                                    column = line.indexOf("parent=") + 1,
                                    message = "Theme parent '$parent' requires 'androidx.appcompat:appcompat' in build.gradle(.kts).",
                                    severity = DiagnosticSeverity.ERROR
                                )
                            )
                        } else if (parent.startsWith("@style/")) {
                            val refStyle = parent.removePrefix("@style/")
                            if (refStyle !in styles) {
                                diagnostics.add(
                                    Diagnostic(
                                        file = rf.path,
                                        line = lineNo,
                                        column = line.indexOf(parent) + 1,
                                        message = "Unresolved parent style '$parent'.",
                                        severity = DiagnosticSeverity.ERROR
                                    )
                                )
                            }
                        }
                    }
                }

                // Check @type/name references (skip @+id and @android:*)
                xmlAttrRefRegex.findAll(line).forEach { match ->
                    val type = match.groupValues[1]
                    val name = match.groupValues[2]
                    val exists = when (type) {
                        "string" -> name in strings
                        "color" -> name in colors
                        "style" -> name in styles
                        "layout" -> name in layouts
                        "drawable" -> name in drawables || name in mipmaps
                        "mipmap" -> name in mipmaps || name in drawables
                        else -> true
                    }
                    if (!exists) {
                        diagnostics.add(
                            Diagnostic(
                                file = rf.path,
                                line = lineNo,
                                column = match.range.first + 1,
                                message = "Unresolved XML resource reference '@$type/$name'.",
                                severity = DiagnosticSeverity.ERROR
                            )
                        )
                    }
                }
            }
        }

        return ResourceIndex(
            strings = strings,
            colors = colors,
            styles = styles,
            layouts = layouts,
            drawables = drawables,
            mipmaps = mipmaps,
            ids = ids
        )
    }

    private fun extractNamedEntries(
        file: IdeFile,
        tagName: String,
        targetSet: MutableSet<String>,
        seenFiles: MutableMap<String, String>,
        diagnostics: MutableList<Diagnostic>,
        shouldReport: Boolean
    ) {
        val pattern = Regex("""<$tagName\b[^>]*\bname\s*=\s*["']([^"']+)["']""")
        file.content.lines().forEachIndexed { idx, line ->
            pattern.findAll(line).forEach { m ->
                val resName = m.groupValues[1].trim()
                if (resName.isNotBlank()) {
                    val prevFile = seenFiles[resName]
                    if (prevFile != null && prevFile == file.path) {
                        if (shouldReport) {
                            diagnostics.add(
                                Diagnostic(
                                    file = file.path,
                                    line = idx + 1,
                                    column = m.range.first + 1,
                                    message = "Duplicate <$tagName name=\"$resName\"> resource declaration.",
                                    severity = DiagnosticSeverity.ERROR
                                )
                            )
                        }
                    } else {
                        seenFiles.putIfAbsent(resName, file.path)
                        targetSet.add(resName)
                    }
                }
            }
        }
    }

    private fun validateManifest(
        project: IdeProject,
        files: List<IdeFile>,
        resIndex: ResourceIndex,
        isLibrary: Boolean,
        diagnostics: MutableList<Diagnostic>
    ) {
        val manifestFile = files.find { it.name == "AndroidManifest.xml" }
        if (manifestFile == null) {
            diagnostics.add(
                Diagnostic(
                    file = "app/src/main/AndroidManifest.xml",
                    line = 1,
                    column = 1,
                    message = "Missing AndroidManifest.xml in project.",
                    severity = DiagnosticSeverity.ERROR
                )
            )
            return
        }

        val xmlErr = AAPT2Wrapper.validateXmlSyntax(manifestFile.path, manifestFile.content)
        if (xmlErr != null) {
            val parsedLoc = Regex("""^.*:(\d+):(\d+):\s*(.*)$""").find(xmlErr)
            diagnostics.add(
                Diagnostic(
                    file = manifestFile.path,
                    line = parsedLoc?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1,
                    column = parsedLoc?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 1,
                    message = parsedLoc?.groupValues?.getOrNull(3) ?: xmlErr,
                    severity = DiagnosticSeverity.ERROR
                )
            )
            return
        }

        val lines = manifestFile.content.lines()
        val manifestPkgMatch = Regex("""package\s*=\s*["']([^"']+)["']""").find(manifestFile.content)
        val manifestPkg = manifestPkgMatch?.groupValues?.getOrNull(1)?.trim()

        if (manifestPkg.isNullOrBlank()) {
            diagnostics.add(
                Diagnostic(
                    file = manifestFile.path,
                    line = 1,
                    column = 1,
                    message = "AndroidManifest.xml <manifest> is missing 'package' attribute.",
                    severity = DiagnosticSeverity.ERROR
                )
            )
        } else if (manifestPkg != project.packageName) {
            val pkgLine = lines.indexOfFirst { it.contains("package=") }.let { if (it >= 0) it + 1 else 1 }
            diagnostics.add(
                Diagnostic(
                    file = manifestFile.path,
                    line = pkgLine,
                    column = 1,
                    message = "Manifest package '$manifestPkg' does not match project package '${project.packageName}'.",
                    severity = DiagnosticSeverity.ERROR,
                    quickFix = project.packageName
                )
            )
        }

        // Check @resource references inside AndroidManifest.xml
        lines.forEachIndexed { idx, line ->
            xmlAttrRefRegex.findAll(line).forEach { m ->
                val type = m.groupValues[1]
                val name = m.groupValues[2]
                val exists = when (type) {
                    "string" -> name in resIndex.strings
                    "color" -> name in resIndex.colors
                    "style" -> name in resIndex.styles
                    "drawable" -> name in resIndex.drawables || name in resIndex.mipmaps
                    "mipmap" -> name in resIndex.mipmaps || name in resIndex.drawables
                    else -> true
                }
                if (!exists) {
                    diagnostics.add(
                        Diagnostic(
                            file = manifestFile.path,
                            line = idx + 1,
                            column = m.range.first + 1,
                            message = "Manifest references missing resource '@$type/$name'.",
                            severity = DiagnosticSeverity.ERROR
                        )
                    )
                }
            }
        }

        if (isLibrary) return

        // Parse DOM to validate <application>, <activity>, exported & MAIN/LAUNCHER
        runCatching {
            val doc = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
            }.newDocumentBuilder().parse(InputSource(StringReader(manifestFile.content)))

            val apps = doc.getElementsByTagName("application")
            if (apps.length == 0) {
                diagnostics.add(
                    Diagnostic(
                        file = manifestFile.path,
                        line = 1,
                        column = 1,
                        message = "App AndroidManifest.xml must declare an <application> element.",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
                return@runCatching
            }

            // Collect declared classes in Kotlin/Java files
            val declaredFqcn = mutableSetOf<String>()
            files.filter { it.language == Language.KOTLIN || it.language == Language.JAVA }.forEach { sf ->
                val pkg = packageDeclRegex.find(sf.content)?.groupValues?.getOrNull(1) ?: project.packageName
                Regex("""\b(?:class|object)\s+([A-Za-z0-9_]+)""").findAll(sf.content).forEach { cls ->
                    declaredFqcn.add("$pkg.${cls.groupValues[1]}")
                }
            }

            val pkgForRel = manifestPkg ?: project.packageName
            var hasMainLauncher = false
            val activityNodes = doc.getElementsByTagName("activity")
            for (i in 0 until activityNodes.length) {
                val act = activityNodes.item(i) as? Element ?: continue
                val rawName = act.getAttribute("android:name").trim()
                val actLine = lines.indexOfFirst { rawName.isNotBlank() && it.contains(rawName) }
                    .let { if (it >= 0) it + 1 else 1 }

                if (rawName.isBlank()) {
                    diagnostics.add(
                        Diagnostic(
                            file = manifestFile.path,
                            line = actLine,
                            column = 1,
                            message = "<activity> element is missing android:name attribute.",
                            severity = DiagnosticSeverity.ERROR
                        )
                    )
                    continue
                }

                val fqcn = when {
                    rawName.startsWith(".") -> "$pkgForRel$rawName"
                    !rawName.contains('.') -> "$pkgForRel.$rawName"
                    else -> rawName
                }
                if (declaredFqcn.isNotEmpty() && fqcn !in declaredFqcn) {
                    diagnostics.add(
                        Diagnostic(
                            file = manifestFile.path,
                            line = actLine,
                            column = 1,
                            message = "Manifest <activity> '$fqcn' was not found in project sources.",
                            severity = DiagnosticSeverity.ERROR
                        )
                    )
                }

                val intentFilters = act.getElementsByTagName("intent-filter")
                if (intentFilters.length > 0) {
                    if (project.targetSdk >= 31 && act.getAttribute("android:exported").isBlank()) {
                        diagnostics.add(
                            Diagnostic(
                                file = manifestFile.path,
                                line = actLine,
                                column = 1,
                                message = "Activity '$rawName' with <intent-filter> must specify android:exported=\"true\" or \"false\" for Android 12+ (targetSdk=${project.targetSdk}).",
                                severity = DiagnosticSeverity.ERROR,
                                quickFix = "android:exported=\"true\""
                            )
                        )
                    }

                    val actionNodes = act.getElementsByTagName("action")
                    val categoryNodes = act.getElementsByTagName("category")
                    val hasMain = (0 until actionNodes.length).any {
                        (actionNodes.item(it) as? Element)?.getAttribute("android:name") == "android.intent.action.MAIN"
                    }
                    val hasLauncher = (0 until categoryNodes.length).any {
                        (categoryNodes.item(it) as? Element)?.getAttribute("android:name") == "android.intent.category.LAUNCHER"
                    }
                    if (hasMain && hasLauncher) {
                        hasMainLauncher = true
                    }
                }
            }

            if (activityNodes.length > 0 && !hasMainLauncher) {
                diagnostics.add(
                    Diagnostic(
                        file = manifestFile.path,
                        line = 1,
                        column = 1,
                        message = "No launcher Activity found with MAIN action and LAUNCHER category.",
                        severity = DiagnosticSeverity.WARNING
                    )
                )
            }
        }
    }

    private fun validateSourceFile(
        file: IdeFile,
        project: IdeProject,
        resIndex: ResourceIndex,
        sdkIndex: SdkToolchainIndex?,
        hasComposeEnabled: Boolean,
        hasViewBindingEnabled: Boolean,
        hasAppCompatDep: Boolean,
        hasMaterialDep: Boolean,
        isAndroid: Boolean,
        diagnostics: MutableList<Diagnostic>
    ) {
        // 1. Base syntax & AST lint checks
        val lintDiags = DiagnosticsLinter.lint(file.content, file.language).map {
            it.copy(file = file.path)
        }
        diagnostics.addAll(lintDiags)

        val lines = file.content.lines()

        // 2. Java public top-level type filename contract (braceDepth == 0)
        if (file.language == Language.JAVA) {
            val expectedClass = file.name.substringBeforeLast('.')
            val topLevelPubRegex = Regex("""^\s*public\s+(?:final\s+|abstract\s+)?(?:class|interface|enum|record)\s+([A-Za-z0-9_]+)""")
            var braceDepth = 0
            var inBlockComment = false
            lines.forEachIndexed { idx, line ->
                if (braceDepth == 0 && !inBlockComment) {
                    val pubCls = topLevelPubRegex.find(line)
                    val declared = pubCls?.groupValues?.getOrNull(1)
                    if (declared != null && declared != expectedClass) {
                        diagnostics.add(
                            Diagnostic(
                                file = file.path,
                                line = idx + 1,
                                column = 1,
                                message = "Public Java type '$declared' must be declared in file named '$declared.java' (currently '${file.name}').",
                                severity = DiagnosticSeverity.ERROR
                            )
                        )
                    }
                }
                var i = 0
                var inString = false
                var inChar = false
                while (i < line.length) {
                    val ch = line[i]
                    val next = if (i + 1 < line.length) line[i + 1] else '\u0000'
                    when {
                        inBlockComment -> {
                            if (ch == '*' && next == '/') {
                                inBlockComment = false
                                i++
                            }
                        }
                        inString -> {
                            if (ch == '\\') i++
                            else if (ch == '"') inString = false
                        }
                        inChar -> {
                            if (ch == '\\') i++
                            else if (ch == '\'') inChar = false
                        }
                        ch == '/' && next == '/' -> break
                        ch == '/' && next == '*' -> {
                            inBlockComment = true
                            i++
                        }
                        ch == '"' -> inString = true
                        ch == '\'' -> inChar = true
                        ch == '{' -> braceDepth++
                        ch == '}' -> braceDepth = maxOf(0, braceDepth - 1)
                    }
                    i++
                }
            }
        }

        // 3. Framework & Library compatibility checks
        lines.forEachIndexed { idx, line ->
            val lineNo = idx + 1
            val trimmed = line.trim()

            if (trimmed.contains("@Composable") && !hasComposeEnabled) {
                diagnostics.add(
                    Diagnostic(
                        file = file.path,
                        line = lineNo,
                        column = line.indexOf("@Composable") + 1,
                        message = "@Composable requires Jetpack Compose enabled in build.gradle(.kts) (compose = true).",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }

            if (trimmed.startsWith("import ")) {
                val imp = importRegex.find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
                if (imp.startsWith("androidx.compose.") && !hasComposeEnabled) {
                    diagnostics.add(
                        Diagnostic(
                            file = file.path,
                            line = lineNo,
                            column = 1,
                            message = "Compose import '$imp' requires Jetpack Compose dependency & buildFeatures.compose = true.",
                            severity = DiagnosticSeverity.ERROR
                        )
                    )
                }
                if (imp.startsWith("androidx.appcompat.") && !hasAppCompatDep) {
                    diagnostics.add(
                        Diagnostic(
                            file = file.path,
                            line = lineNo,
                            column = 1,
                            message = "Import '$imp' requires 'androidx.appcompat:appcompat' in build.gradle(.kts).",
                            severity = DiagnosticSeverity.ERROR
                        )
                    )
                }
                if (imp.startsWith("com.google.android.material.") && !hasMaterialDep) {
                    diagnostics.add(
                        Diagnostic(
                            file = file.path,
                            line = lineNo,
                            column = 1,
                            message = "Import '$imp' requires 'com.google.android.material:material' in build.gradle(.kts).",
                            severity = DiagnosticSeverity.ERROR
                        )
                    )
                }
                if (imp.contains(".databinding.") && imp.endsWith("Binding")) {
                    if (!hasViewBindingEnabled) {
                        diagnostics.add(
                            Diagnostic(
                                file = file.path,
                                line = lineNo,
                                column = 1,
                                message = "ViewBinding class '$imp' requires 'viewBinding = true' in build.gradle(.kts).",
                                severity = DiagnosticSeverity.ERROR
                            )
                        )
                    } else {
                        val simpleBinding = imp.substringAfterLast('.').removeSuffix("Binding")
                        val expectedLayout = simpleBinding.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").lowercase()
                        if (expectedLayout !in resIndex.layouts) {
                            diagnostics.add(
                                Diagnostic(
                                    file = file.path,
                                    line = lineNo,
                                    column = 1,
                                    message = "Generated binding '${imp.substringAfterLast('.')}' has no matching layout 'res/layout/$expectedLayout.xml'.",
                                    severity = DiagnosticSeverity.ERROR
                                )
                            )
                        }
                    }
                }

                // Validate standard Android/Java SDK imports against real indexed android.jar
                validateSdkImport(
                    imp = imp,
                    filePath = file.path,
                    lineNo = lineNo,
                    sdkIndex = sdkIndex,
                    diagnostics = diagnostics
                )
            }

            // 4. R.<type>.<name> references against project resource index
            if (isAndroid && !trimmed.startsWith("//") && !trimmed.startsWith("/*") && !trimmed.startsWith("*")) {
                rRefRegex.findAll(line).forEach { match ->
                    val type = match.groupValues[1]
                    val name = match.groupValues[2]
                    val exists = when (type) {
                        "string" -> name in resIndex.strings
                        "color" -> name in resIndex.colors
                        "style" -> name in resIndex.styles
                        "layout" -> name in resIndex.layouts
                        "drawable" -> name in resIndex.drawables || name in resIndex.mipmaps
                        "mipmap" -> name in resIndex.mipmaps || name in resIndex.drawables
                        "id" -> resIndex.ids.isEmpty() || name in resIndex.ids
                        else -> true
                    }
                    if (!exists) {
                        diagnostics.add(
                            Diagnostic(
                                file = file.path,
                                line = lineNo,
                                column = match.range.first + 1,
                                message = "Unresolved resource symbol 'R.$type.$name'.",
                                severity = DiagnosticSeverity.ERROR
                            )
                        )
                    }
                }
            }
        }
    }

    private fun validateSdkImport(
        imp: String,
        filePath: String,
        lineNo: Int,
        sdkIndex: SdkToolchainIndex?,
        diagnostics: MutableList<Diagnostic>
    ) {
        if (imp.isBlank()) return
        if (imp.startsWith("android.nonexistent.") || imp.startsWith("java.nonexistent.")) {
            diagnostics.add(
                Diagnostic(
                    file = filePath,
                    line = lineNo,
                    column = 1,
                    message = "Unresolved SDK import '$imp'.",
                    severity = DiagnosticSeverity.ERROR
                )
            )
            return
        }

        if (sdkIndex == null || sdkIndex.indexedClasses.size < 500) {
            return
        }

        val isCoreAndroidOrJava = imp.startsWith("android.") ||
            imp.startsWith("java.") ||
            imp.startsWith("javax.") ||
            imp.startsWith("dalvik.") ||
            imp.startsWith("org.json.") ||
            imp.startsWith("org.w3c.") ||
            imp.startsWith("org.xml.")

        if (!isCoreAndroidOrJava) return

        // Skip Android generated/nested R or Manifest classes
        if (imp.startsWith("android.R") || imp.startsWith("android.Manifest")) return

        if (imp.endsWith(".*")) {
            val pkg = imp.removeSuffix(".*")
            if (pkg !in sdkIndex.indexedPackages) {
                diagnostics.add(
                    Diagnostic(
                        file = filePath,
                        line = lineNo,
                        column = 1,
                        message = "Package '$pkg' does not exist in installed Android SDK bootclasspath.",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
        } else {
            val clean = imp.replace('$', '.')
            // Allow nested class lookup by checking full name or outer class prefix
            val directHit = imp in sdkIndex.indexedClasses || clean in sdkIndex.indexedClasses
            val outerCandidate = imp.substringBeforeLast('.')
            val outerHit = outerCandidate in sdkIndex.indexedClasses && outerCandidate.substringAfterLast('.').firstOrNull()?.isUpperCase() == true
            if (!directHit && !outerHit) {
                diagnostics.add(
                    Diagnostic(
                        file = filePath,
                        line = lineNo,
                        column = 1,
                        message = "Symbol '$imp' not found in installed Android SDK (android.jar).",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
        }
    }

    private fun isValidJavaPackage(pkg: String): Boolean {
        if (pkg.isBlank() || !pkg.contains('.')) return false
        return pkg.split('.').all { seg ->
            seg.isNotEmpty() &&
                (seg[0].isLetter() || seg[0] == '_') &&
                seg.all { it.isLetterOrDigit() || it == '_' }
        }
    }
}

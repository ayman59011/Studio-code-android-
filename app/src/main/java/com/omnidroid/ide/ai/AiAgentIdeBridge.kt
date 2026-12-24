package com.omnidroid.ide.ai

import com.omnidroid.ide.dependencies.LibraryManager
import com.omnidroid.ide.editor.DiagnosticsLinter
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.terminal.BuildLogViewModel
import com.omnidroid.ide.terminal.ConsoleViewModel
import com.omnidroid.ide.ui.IDEViewModel
import com.omnidroid.ide.ui.theme.AppAccentColor
import com.omnidroid.ide.ui.theme.AppThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Bridge connecting the OpenRouter AI Agent directly to every live IDE subsystem:
 * Files/Folders, Diagnostics/Issues, Terminal/Build Logs/Logcat, Libraries,
 * Resource Manager (strings/colors/XML), Theme/Appearance, and Build Runner.
 */
interface AiAgentIdeBridge {
    val currentProject: IdeProject?
    val currentFiles: List<IdeFile>
    val activeFile: IdeFile?
    val diagnostics: List<Diagnostic>
    val projectDiagnostics: Map<String, List<Diagnostic>>

    fun listProjectFiles(filter: String = ""): String
    fun readFile(filePath: String): String
    fun editFile(edit: AiCodeEdit): Pair<Boolean, String>
    fun createOrOverwriteFile(path: String, content: String): Pair<Boolean, String>
    fun createFolder(folderPath: String): Pair<Boolean, String>
    fun deleteFile(filePath: String): Pair<Boolean, String>
    fun getDiagnosticsSummary(): String
    fun getTerminalAndBuildLogs(maxLines: Int = 55): String
    fun runTerminalCommand(command: String): Pair<Boolean, String>
    fun searchLibraries(query: String): String
    fun addLibrary(coordinate: String): Pair<Boolean, String>
    fun updateLibraryVersion(artifact: String, newVersion: String): Pair<Boolean, String>
    fun removeLibrary(artifact: String): Pair<Boolean, String>
    fun listResources(): String
    fun upsertStringResource(name: String, value: String): Pair<Boolean, String>
    fun upsertColorResource(name: String, hexValue: String): Pair<Boolean, String>
    fun getAppearanceInfo(): String
    fun updateAppearance(
        themeMode: String? = null,
        accentColor: String? = null,
        customAccentHex: String? = null,
        customBgHex: String? = null,
        editorColorScheme: String? = null,
        editorFontSize: Int? = null
    ): Pair<Boolean, String>
    fun triggerBuild(buildType: BuildType = BuildType.DEBUG_APK): Pair<Boolean, String>
}

class IdeViewModelAgentBridge(
    private val viewModel: IDEViewModel,
    private val consoleViewModel: ConsoleViewModel,
    private val buildLogViewModel: BuildLogViewModel,
    private val coroutineScope: CoroutineScope
) : AiAgentIdeBridge {

    override val currentProject: IdeProject?
        get() = viewModel.currentProject.value

    override val currentFiles: List<IdeFile>
        get() = viewModel.currentFiles.value

    override val activeFile: IdeFile?
        get() = viewModel.activeFile.value

    override val diagnostics: List<Diagnostic>
        get() = viewModel.diagnostics.value

    override val projectDiagnostics: Map<String, List<Diagnostic>>
        get() = viewModel.projectDiagnosticsByFile.value

    override fun listProjectFiles(filter: String): String {
        val files = currentFiles.filter { !it.isDirectory && !it.path.startsWith(".git/") }
        val filtered = if (filter.isBlank()) files else files.filter {
            it.path.contains(filter.trim(), ignoreCase = true) ||
                it.name.contains(filter.trim(), ignoreCase = true)
        }
        if (filtered.isEmpty()) {
            return "لا توجد ملفات مطابقة في المشروع الحالي."
        }
        return buildString {
            appendLine("Project: ${currentProject?.name ?: "Workspace"} (${filtered.size} files)")
            filtered.take(120).forEach { f ->
                appendLine("- ${f.path} (${f.language.name}, ${f.content.lines().size} lines)")
            }
        }
    }

    override fun readFile(filePath: String): String {
        val target = resolveFile(filePath)
            ?: return "خطأ: الملف '$filePath' غير موجود في المشروع الحالي."
        val header = "File: ${target.path} (${target.language.name}, ${target.content.lines().size} lines)\n"
        return header + target.content.take(14_000)
    }

    override fun editFile(edit: AiCodeEdit): Pair<Boolean, String> {
        val ok = viewModel.applyAiEdit(edit)
        return if (ok) {
            true to "تم تعديل ${edit.filePath} بنجاح."
        } else {
            false to "تعذر مطابقة المقطع الأصلي في ${edit.filePath}. تأكد من قراءة الملف أولاً ثم إعادة التعديل."
        }
    }

    override fun createOrOverwriteFile(path: String, content: String): Pair<Boolean, String> {
        return viewModel.upsertFileByPath(path, content)
    }

    override fun createFolder(folderPath: String): Pair<Boolean, String> {
        val clean = folderPath.trim().trimStart('/').trimEnd('/')
        if (clean.isBlank()) return false to "مسار المجلد فارغ."
        viewModel.createFolder(clean)
        return true to "تم إنشاء المجلد $clean"
    }

    override fun deleteFile(filePath: String): Pair<Boolean, String> {
        val target = resolveFile(filePath)
            ?: return false to "الملف '$filePath' غير موجود."
        viewModel.deleteFile(target)
        return true to "تم حذف الملف ${target.path}"
    }

    override fun getDiagnosticsSummary(): String {
        val allIssues = mutableListOf<String>()
        currentFiles.filter { !it.isDirectory }.forEach { f ->
            val diags = DiagnosticsLinter.lint(f.content, f.language)
            diags.forEach { d ->
                allIssues.add("[${d.severity}] ${f.path}:${d.line}:${d.column} -> ${d.message}")
            }
        }
        val buildError = viewModel.buildOrchestrator.buildState.value.errorMessage
        return buildString {
            if (!buildError.isNullOrBlank()) {
                appendLine("Last Build Error: $buildError")
            }
            if (allIssues.isEmpty()) {
                appendLine("Diagnostics: 0 syntax/lint issues found.")
            } else {
                appendLine("Diagnostics (${allIssues.size} issues):")
                allIssues.take(40).forEach { appendLine("- $it") }
            }
        }
    }

    override fun getTerminalAndBuildLogs(maxLines: Int): String {
        val term = consoleViewModel.terminalLines.value.takeLast(maxLines)
        val build = buildLogViewModel.logEntries.value.takeLast(maxLines)
        val logcatErrs = consoleViewModel.logcatEntries.value
            .filter { it.level.ordinal >= com.omnidroid.ide.terminal.LogLevel.WARN.ordinal }
            .takeLast(20)
        return buildString {
            appendLine("=== TERMINAL OUTPUT (last ${term.size}) ===")
            term.forEach { appendLine(it) }
            appendLine("\n=== BUILD LOGS (last ${build.size}) ===")
            build.forEach { appendLine("[${it.level.label}] ${it.message}") }
            if (logcatErrs.isNotEmpty()) {
                appendLine("\n=== LOGCAT WARN/ERROR (last ${logcatErrs.size}) ===")
                logcatErrs.forEach { appendLine("${it.level.short}/${it.tag}: ${it.message}") }
            }
        }
    }

    override fun runTerminalCommand(command: String): Pair<Boolean, String> {
        val clean = command.trim()
        if (clean.isBlank()) return false to "الأمر فارغ."
        val beforeCount = consoleViewModel.terminalLines.value.size
        consoleViewModel.executeCommand(
            cmd = clean,
            currentProject = currentProject,
            currentFiles = currentFiles,
            buildOrchestrator = viewModel.buildOrchestrator,
            onNavigateToFileLine = { file, line -> viewModel.navigateToFileLine(file, line) }
        )
        val afterLines = consoleViewModel.terminalLines.value.drop(beforeCount)
        val output = if (afterLines.isEmpty()) "تم تنفيذ الأمر '$clean' في الطرفية." else afterLines.joinToString("\n")
        return true to output.take(4000)
    }

    override fun searchLibraries(query: String): String {
        val isFlutter = currentProject?.type == ProjectType.FLUTTER
        val isRust = currentProject?.type?.isRustProject == true
        val matches = LibraryManager.searchLibraries(query, isFlutterProject = isFlutter, isRustProject = isRust)
        val buildFile = currentFiles.find {
            it.name == "build.gradle.kts" || it.name == "build.gradle" || it.name == "pubspec.yaml" || it.name == "Cargo.toml"
        }
        val installed = buildFile?.let { LibraryManager.parseProjectDependencies(it) }.orEmpty()
        return buildString {
            appendLine("Installed Dependencies (${installed.size}):")
            installed.forEach { appendLine("- $it") }
            appendLine("\nMatching Catalog Libraries (${matches.size}):")
            matches.take(25).forEach { lib ->
                appendLine("- ${lib.coordinate} — ${lib.description} [${lib.category}]")
            }
        }
    }

    override fun addLibrary(coordinate: String): Pair<Boolean, String> {
        val isFlutter = currentProject?.type == ProjectType.FLUTTER
        val isRust = currentProject?.type?.isRustProject == true
        val clean = coordinate.trim()
        val artifact = LibraryManager.POPULAR_LIBRARIES.find {
            it.coordinate.equals(clean, ignoreCase = true) ||
                it.artifactId.equals(clean, ignoreCase = true)
        } ?: LibraryManager.createCustomArtifact(clean, isRustProject = isRust)
            ?: if (isFlutter && clean.isNotBlank()) {
                com.omnidroid.ide.dependencies.MavenArtifact(
                    groupId = "flutter",
                    artifactId = clean.substringBefore(":"),
                    version = clean.substringAfter(":", "1.0.0").removePrefix("^"),
                    description = "Flutter package added by AI Agent",
                    category = "Flutter",
                    isFlutter = true
                )
            } else null

        if (artifact == null) {
            return false to "صيغة المكتبة غير صالحة. استخدم group:artifact:version أو crate:version"
        }
        val ok = viewModel.injectDependency(artifact)
        return if (ok) {
            consoleViewModel.appendTerminalLine("[AI-DEP] Added ${artifact.coordinate}")
            true to "تمت إضافة المكتبة ${artifact.coordinate} إلى ملف البناء."
        } else {
            false to "تعذر إضافة المكتبة ${artifact.coordinate} (قد تكون موجودة مسبقاً أو ملف البناء غير متاح)."
        }
    }

    override fun updateLibraryVersion(artifact: String, newVersion: String): Pair<Boolean, String> {
        val ok = viewModel.updateDependencyVersion(artifact.trim(), newVersion.trim())
        return if (ok) true to "تم تحديث $artifact إلى الإصدار $newVersion"
        else false to "تعذر تحديث المكتبة $artifact"
    }

    override fun removeLibrary(artifact: String): Pair<Boolean, String> {
        val ok = viewModel.removeDependency(artifact.trim())
        return if (ok) true to "تمت إزالة المكتبة $artifact"
        else false to "تعذر إزالة المكتبة $artifact"
    }

    override fun listResources(): String {
        val resFiles = currentFiles.filter { it.path.contains("res/") }
        if (resFiles.isEmpty()) return "لا توجد ملفات موارد (res/) في هذا المشروع."
        val stringRegex = Regex("""<string\s+name=["']([^"']+)["'][^>]*>(.*?)</string>""")
        val colorRegex = Regex("""<color\s+name=["']([^"']+)["'][^>]*>(#[0-9A-Fa-f]{6,8})</color>""")
        return buildString {
            appendLine("Resource Files (${resFiles.size}):")
            resFiles.forEach { appendLine("- ${it.path}") }
            val strings = resFiles.filter { it.path.contains("values") }.flatMap { f ->
                stringRegex.findAll(f.content).map { "${it.groupValues[1]}=${it.groupValues[2]}" }.toList()
            }
            if (strings.isNotEmpty()) {
                appendLine("\nStrings:")
                strings.take(30).forEach { appendLine("- $it") }
            }
            val colors = resFiles.filter { it.path.contains("values") }.flatMap { f ->
                colorRegex.findAll(f.content).map { "${it.groupValues[1]}=${it.groupValues[2]}" }.toList()
            }
            if (colors.isNotEmpty()) {
                appendLine("\nColors:")
                colors.take(30).forEach { appendLine("- $it") }
            }
        }
    }

    override fun upsertStringResource(name: String, value: String): Pair<Boolean, String> {
        return viewModel.upsertXmlResource("string", name, value)
    }

    override fun upsertColorResource(name: String, hexValue: String): Pair<Boolean, String> {
        return viewModel.upsertXmlResource("color", name, hexValue)
    }

    override fun getAppearanceInfo(): String {
        val s = viewModel.settingsManager.settings.value
        return buildString {
            appendLine("Current Appearance:")
            appendLine("- themeMode: ${s.themeMode} (options: ${AppThemeMode.entries.joinToString { it.name }})")
            appendLine("- accentColor: ${s.accentColor} (options: ${AppAccentColor.entries.joinToString { it.name }})")
            appendLine("- customBgHex: ${s.customBgHex.ifBlank { "none" }}")
            appendLine("- customAccentHex: ${s.customAccentHex.ifBlank { "none" }}")
            appendLine("- editorColorScheme: ${s.editorColorScheme} (AMOLED Dark, Dracula, Monokai Pro)")
            appendLine("- editorFontSize: ${s.editorFontSize}sp")
        }
    }

    override fun updateAppearance(
        themeMode: String?,
        accentColor: String?,
        customAccentHex: String?,
        customBgHex: String?,
        editorColorScheme: String?,
        editorFontSize: Int?
    ): Pair<Boolean, String> {
        viewModel.settingsManager.updateSettings { s ->
            s.copy(
                themeMode = themeMode?.takeIf { it.isNotBlank() } ?: s.themeMode,
                accentColor = accentColor?.takeIf { it.isNotBlank() } ?: s.accentColor,
                customAccentHex = customAccentHex ?: s.customAccentHex,
                customBgHex = customBgHex ?: s.customBgHex,
                editorColorScheme = editorColorScheme?.takeIf { it.isNotBlank() } ?: s.editorColorScheme,
                editorFontSize = editorFontSize?.coerceIn(10, 28) ?: s.editorFontSize
            )
        }
        return true to "تم تحديث مظهر البيئة والثيم بنجاح."
    }

    override fun triggerBuild(buildType: BuildType): Pair<Boolean, String> {
        val proj = currentProject ?: return false to "لا يوجد مشروع مفتوح للبناء."
        val files = currentFiles
        val buildProjectId = proj.id
        if (viewModel.settingsManager.settings.value.autoClearBuildLogsBeforeBuild) {
            buildLogViewModel.clearLogs()
        }
        buildLogViewModel.setIsBuilding(true, targetProjectId = buildProjectId)
        coroutineScope.launch {
            viewModel.buildOrchestrator.runBuild(
                project = proj,
                files = files,
                buildType = buildType,
                onLogEmitted = { log ->
                    consoleViewModel.appendTerminalLine(log, targetProjectId = buildProjectId)
                    if (log.contains("[ERROR]") || log.contains("[FATAL]") || log.contains("[STDERR]") || log.contains("Exception") || log.contains("FAILED") || log.contains("error:", ignoreCase = true)) {
                        buildLogViewModel.captureStderr(log, targetProjectId = buildProjectId)
                    } else {
                        buildLogViewModel.captureStdout(log, targetProjectId = buildProjectId)
                    }
                }
            )
            buildLogViewModel.setIsBuilding(false, targetProjectId = buildProjectId)
        }
        return true to "تم تشغيل عملية بناء ${buildType.name} للمشروع ${proj.name}."
    }

    private fun resolveFile(filePath: String): IdeFile? {
        val clean = filePath.trim().replace('\\', '/').trimStart('/')
        return currentFiles.find { it.path.equals(clean, ignoreCase = true) }
            ?: currentFiles.find { it.path.endsWith("/$clean", ignoreCase = true) }
            ?: currentFiles.find { it.name.equals(clean.substringAfterLast('/'), ignoreCase = true) }
    }
}

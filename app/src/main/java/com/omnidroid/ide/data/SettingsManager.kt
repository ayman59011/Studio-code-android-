package com.omnidroid.ide.data

import android.content.Context
import android.content.SharedPreferences
import com.omnidroid.ide.editor.EditorTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSettings(
    // General
    val enableAppLogs: Boolean = false,

    // App Visual Theme & Customization
    val themeMode: String = "MIDNIGHT_SLATE",    // MIDNIGHT_SLATE, GRAPHITE_OBSIDIAN, DEEP_NORDIC, WARM_ESPRESSO, AMOLED_DARK, NAVY_NIGHT, CYBER_CHARCOAL, CUSTOM
    val accentColor: String = "CYAN",            // CYAN, ELECTRIC_INDIGO, NORDIC_TEAL, EMERALD, PEACH, PURPLE, ROSE, GOLD, CRIMSON, VIOLET, AMBER, TEAL, CUSTOM
    val customAccentHex: String = "",            // Custom hex color (e.g. #FF3366)
    val customBgHex: String = "",                // Custom background hex color (e.g. #0B0E14)
    val appFont: String = "SYSTEM",              // SYSTEM, CAIRO, JETBRAINS_MONO, INTER, POPPINS, READEX_PRO, BANGERS, PERMANENT_MARKER, PRESS_START_2P, RUBIK_GLITCH, BLACK_OPS_ONE, LALEZAR, AREF_RUQAA, AMIRI, RAKKAS, CHANGA_ONE
    val appTextScale: Float = 1.0f,              // 0.85f, 1.0f, 1.15f, 1.30f
    val templatesViewMode: String = "GRID",      // GRID, GLASS_CAROUSEL
    val customSyntaxKeywordHex: String = "#FF7B72",
    val customSyntaxFunctionHex: String = "#D2A8FF",
    val customSyntaxStringHex: String = "#A5D6FF",
    val customSyntaxCommentHex: String = "#8B949E",
    val customSyntaxNumberHex: String = "#79C0FF",
    val customKeymapBindings: String = "",

    // Build & Run
    val autoInstallApk: Boolean = true,
    val verboseBuildLogs: Boolean = true,
    val enableAaptCrunching: Boolean = false,
    val parallelThreads: Int = 4,
    val heapSizeMb: Int = 1024,
    val autoOpenTerminalOnBuild: Boolean = true,
    val autoClearBuildLogsBeforeBuild: Boolean = true,
    val enableIncrementalBuildCache: Boolean = true,
    val enableDependencyConflictCheck: Boolean = true,
    val offlineMavenOnly: Boolean = false,

    // Compiler - Java
    val javaErrorHighlighting: Boolean = true,
    val javaCodeCompletion: Boolean = true,
    val javaCaseInsensitive: Boolean = false,
    val javaTargetVersion: String = "1.8",

    // Compiler - Kotlin
    val kotlinErrorHighlighting: Boolean = true,
    val kotlinCodeCompletion: Boolean = true,
    val useLegacyKotlinLsp: Boolean = false,
    val maxKotlinSuggestions: Int = 50,

    // Compiler - Rust / Dart / XML
    val rustErrorHighlighting: Boolean = true,
    val rustCodeCompletion: Boolean = true,
    val dartCodeCompletion: Boolean = true,
    val xmlCodeCompletion: Boolean = true,

    // Compiler - Advanced
    val fastJarFs: Boolean = true,
    val readPsiClasses: Boolean = true,
    val enableFirK2: Boolean = true,

    // Project
    val customProjectLocation: String = "/storage/emulated/0/OmniDroidProjects",
    val enableCustomIndexer: Boolean = false,

    // Editor
    val editorFontSize: Int = 14,
    val isTextWrapEnabled: Boolean = false,
    val autoTrimWhitespace: Boolean = true,
    val autoSaveOnExit: Boolean = true,
    val showDiagnosticsOverlay: Boolean = true,
    val editorColorScheme: String = "AMOLED Dark",
    val showFolderForNonUniqueTabs: Boolean = true,
    val editorTabSize: Int = 4,
    val showLineNumbers: Boolean = true,
    val autoCloseBrackets: Boolean = true,
    val highlightCurrentLine: Boolean = true,
    val editorKeymap: String = "DEFAULT", // DEFAULT, VIM, INTELLIJ, VSCODE
    val enableWorkspaceAutocomplete: Boolean = true,
    val acceptCompletionOnEnter: Boolean = true,
    val smartAutoIndent: Boolean = true,
    val showSymbolBar: Boolean = true,
    val persistEditorCursorState: Boolean = true,

    // Terminal
    val terminalFontSize: Int = 12,
    val terminalBufferLimit: Int = 1000,
    val autoScrollLogs: Boolean = true,

    // Git
    val gitUserName: String = "",
    val gitUserEmail: String = "",
    val gitCloneDepth: Int = 1,

    // Diagnostics, Security & Privacy
    val enableLocalCrashLogger: Boolean = true,
    val offlineOnlyMode: Boolean = false,

    // Language & Accessibility
    val appLanguage: String = "SYSTEM", // SYSTEM, AR, EN
    val reduceAnimations: Boolean = false,

    // AI & OpenRouter Agent
    val aiSelectedModelId: String = "openrouter/free",
    val aiAutoRoutingMode: Boolean = true,
    val aiMaxTokensPerResponse: Int = 2048,
    val aiMonthlyTokenBudget: Long = 256_000L,
    val aiTemperature: Float = 0.3f,
    val aiSystemPrompt: String = "",
    val aiPermissionMode: String = "ASK_APPROVAL",
    val aiWebSearchEnabledByDefault: Boolean = false
)

class SettingsManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("omnidroid_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private fun loadSettings(): UserSettings {
        return UserSettings(
            enableAppLogs = prefs.getBoolean("enableAppLogs", false),

            themeMode = prefs.getString("themeMode", "MIDNIGHT_SLATE") ?: "MIDNIGHT_SLATE",
            accentColor = prefs.getString("accentColor", "CYAN") ?: "CYAN",
            customAccentHex = prefs.getString("customAccentHex", "") ?: "",
            customBgHex = prefs.getString("customBgHex", "") ?: "",
            appFont = prefs.getString("appFont", "SYSTEM") ?: "SYSTEM",
            appTextScale = prefs.getFloat("appTextScale", 1.0f),
            templatesViewMode = prefs.getString("templatesViewMode", "GRID") ?: "GRID",
            customSyntaxKeywordHex = prefs.getString("customSyntaxKeywordHex", "#FF7B72") ?: "#FF7B72",
            customSyntaxFunctionHex = prefs.getString("customSyntaxFunctionHex", "#D2A8FF") ?: "#D2A8FF",
            customSyntaxStringHex = prefs.getString("customSyntaxStringHex", "#A5D6FF") ?: "#A5D6FF",
            customSyntaxCommentHex = prefs.getString("customSyntaxCommentHex", "#8B949E") ?: "#8B949E",
            customSyntaxNumberHex = prefs.getString("customSyntaxNumberHex", "#79C0FF") ?: "#79C0FF",
            customKeymapBindings = prefs.getString("customKeymapBindings", "") ?: "",

            autoInstallApk = prefs.getBoolean("autoInstallApk", true),
            verboseBuildLogs = prefs.getBoolean("verboseBuildLogs", true),
            enableAaptCrunching = prefs.getBoolean("enableAaptCrunching", false),
            parallelThreads = prefs.getInt("parallelThreads", 4),
            heapSizeMb = prefs.getInt("heapSizeMb", 1024),
            autoOpenTerminalOnBuild = prefs.getBoolean("autoOpenTerminalOnBuild", true),
            autoClearBuildLogsBeforeBuild = prefs.getBoolean("autoClearBuildLogsBeforeBuild", true),
            enableIncrementalBuildCache = prefs.getBoolean("enableIncrementalBuildCache", true),
            enableDependencyConflictCheck = prefs.getBoolean("enableDependencyConflictCheck", true),
            offlineMavenOnly = prefs.getBoolean("offlineMavenOnly", false),

            javaErrorHighlighting = prefs.getBoolean("javaErrorHighlighting", true),
            javaCodeCompletion = prefs.getBoolean("javaCodeCompletion", true),
            javaCaseInsensitive = prefs.getBoolean("javaCaseInsensitive", false),
            javaTargetVersion = prefs.getString("javaTargetVersion", "1.8") ?: "1.8",

            kotlinErrorHighlighting = prefs.getBoolean("kotlinErrorHighlighting", true),
            kotlinCodeCompletion = prefs.getBoolean("kotlinCodeCompletion", true),
            useLegacyKotlinLsp = prefs.getBoolean("useLegacyKotlinLsp", false),
            maxKotlinSuggestions = prefs.getInt("maxKotlinSuggestions", 50),

            rustErrorHighlighting = prefs.getBoolean("rustErrorHighlighting", true),
            rustCodeCompletion = prefs.getBoolean("rustCodeCompletion", true),
            dartCodeCompletion = prefs.getBoolean("dartCodeCompletion", true),
            xmlCodeCompletion = prefs.getBoolean("xmlCodeCompletion", true),

            fastJarFs = prefs.getBoolean("fastJarFs", true),
            readPsiClasses = prefs.getBoolean("readPsiClasses", true),
            enableFirK2 = prefs.getBoolean("enableFirK2", true),

            customProjectLocation = prefs.getString("customProjectLocation", "/storage/emulated/0/OmniDroidProjects") ?: "/storage/emulated/0/OmniDroidProjects",
            enableCustomIndexer = prefs.getBoolean("enableCustomIndexer", false),

            editorFontSize = prefs.getInt("editorFontSize", 14),
            isTextWrapEnabled = prefs.getBoolean("isTextWrapEnabled", false),
            autoTrimWhitespace = prefs.getBoolean("autoTrimWhitespace", true),
            autoSaveOnExit = prefs.getBoolean("autoSaveOnExit", true),
            showDiagnosticsOverlay = prefs.getBoolean("showDiagnosticsOverlay", true),
            editorColorScheme = prefs.getString("editorColorScheme", "AMOLED Dark") ?: "AMOLED Dark",
            showFolderForNonUniqueTabs = prefs.getBoolean("showFolderForNonUniqueTabs", true),
            editorTabSize = prefs.getInt("editorTabSize", 4),
            showLineNumbers = prefs.getBoolean("showLineNumbers", true),
            autoCloseBrackets = prefs.getBoolean("autoCloseBrackets", true),
            highlightCurrentLine = prefs.getBoolean("highlightCurrentLine", true),
            editorKeymap = prefs.getString("editorKeymap", "DEFAULT") ?: "DEFAULT",
            enableWorkspaceAutocomplete = prefs.getBoolean("enableWorkspaceAutocomplete", true),
            acceptCompletionOnEnter = prefs.getBoolean("acceptCompletionOnEnter", true),
            smartAutoIndent = prefs.getBoolean("smartAutoIndent", true),
            showSymbolBar = prefs.getBoolean("showSymbolBar", true),
            persistEditorCursorState = prefs.getBoolean("persistEditorCursorState", true),

            terminalFontSize = prefs.getInt("terminalFontSize", 12),
            terminalBufferLimit = prefs.getInt("terminalBufferLimit", 1000),
            autoScrollLogs = prefs.getBoolean("autoScrollLogs", true),

            gitUserName = prefs.getString("gitUserName", "") ?: "",
            gitUserEmail = prefs.getString("gitUserEmail", "") ?: "",
            gitCloneDepth = prefs.getInt("gitCloneDepth", 1),

            enableLocalCrashLogger = prefs.getBoolean("enableLocalCrashLogger", true),
            offlineOnlyMode = prefs.getBoolean("offlineOnlyMode", false),

            appLanguage = prefs.getString("appLanguage", "SYSTEM") ?: "SYSTEM",
            reduceAnimations = prefs.getBoolean("reduceAnimations", false),

            aiSelectedModelId = prefs.getString("aiSelectedModelId", "openrouter/free") ?: "openrouter/free",
            aiAutoRoutingMode = prefs.getBoolean("aiAutoRoutingMode", true),
            aiMaxTokensPerResponse = prefs.getInt("aiMaxTokensPerResponse", 2048),
            aiMonthlyTokenBudget = prefs.getLong("aiMonthlyTokenBudget", 256_000L),
            aiTemperature = prefs.getFloat("aiTemperature", 0.3f),
            aiSystemPrompt = prefs.getString("aiSystemPrompt", "") ?: "",
            aiPermissionMode = prefs.getString("aiPermissionMode", "ASK_APPROVAL") ?: "ASK_APPROVAL",
            aiWebSearchEnabledByDefault = prefs.getBoolean("aiWebSearchEnabledByDefault", false)
        )
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.edit().apply {
            putBoolean("enableAppLogs", updated.enableAppLogs)

            putString("themeMode", updated.themeMode)
            putString("accentColor", updated.accentColor)
            putString("customAccentHex", updated.customAccentHex)
            putString("customBgHex", updated.customBgHex)
            putString("appFont", updated.appFont)
            putFloat("appTextScale", updated.appTextScale)
            putString("templatesViewMode", updated.templatesViewMode)
            putString("customSyntaxKeywordHex", updated.customSyntaxKeywordHex)
            putString("customSyntaxFunctionHex", updated.customSyntaxFunctionHex)
            putString("customSyntaxStringHex", updated.customSyntaxStringHex)
            putString("customSyntaxCommentHex", updated.customSyntaxCommentHex)
            putString("customSyntaxNumberHex", updated.customSyntaxNumberHex)
            putString("customKeymapBindings", updated.customKeymapBindings)

            putBoolean("autoInstallApk", updated.autoInstallApk)
            putBoolean("verboseBuildLogs", updated.verboseBuildLogs)
            putBoolean("enableAaptCrunching", updated.enableAaptCrunching)
            putInt("parallelThreads", updated.parallelThreads)
            putInt("heapSizeMb", updated.heapSizeMb)
            putBoolean("autoOpenTerminalOnBuild", updated.autoOpenTerminalOnBuild)
            putBoolean("autoClearBuildLogsBeforeBuild", updated.autoClearBuildLogsBeforeBuild)
            putBoolean("enableIncrementalBuildCache", updated.enableIncrementalBuildCache)
            putBoolean("enableDependencyConflictCheck", updated.enableDependencyConflictCheck)
            putBoolean("offlineMavenOnly", updated.offlineMavenOnly)

            putBoolean("javaErrorHighlighting", updated.javaErrorHighlighting)
            putBoolean("javaCodeCompletion", updated.javaCodeCompletion)
            putBoolean("javaCaseInsensitive", updated.javaCaseInsensitive)
            putString("javaTargetVersion", updated.javaTargetVersion)

            putBoolean("kotlinErrorHighlighting", updated.kotlinErrorHighlighting)
            putBoolean("kotlinCodeCompletion", updated.kotlinCodeCompletion)
            putBoolean("useLegacyKotlinLsp", updated.useLegacyKotlinLsp)
            putInt("maxKotlinSuggestions", updated.maxKotlinSuggestions)

            putBoolean("rustErrorHighlighting", updated.rustErrorHighlighting)
            putBoolean("rustCodeCompletion", updated.rustCodeCompletion)
            putBoolean("dartCodeCompletion", updated.dartCodeCompletion)
            putBoolean("xmlCodeCompletion", updated.xmlCodeCompletion)

            putBoolean("fastJarFs", updated.fastJarFs)
            putBoolean("readPsiClasses", updated.readPsiClasses)
            putBoolean("enableFirK2", updated.enableFirK2)

            putString("customProjectLocation", updated.customProjectLocation)
            putBoolean("enableCustomIndexer", updated.enableCustomIndexer)

            putInt("editorFontSize", updated.editorFontSize)
            putBoolean("isTextWrapEnabled", updated.isTextWrapEnabled)
            putBoolean("autoTrimWhitespace", updated.autoTrimWhitespace)
            putBoolean("autoSaveOnExit", updated.autoSaveOnExit)
            putBoolean("showDiagnosticsOverlay", updated.showDiagnosticsOverlay)
            putString("editorColorScheme", updated.editorColorScheme)
            putBoolean("showFolderForNonUniqueTabs", updated.showFolderForNonUniqueTabs)
            putInt("editorTabSize", updated.editorTabSize)
            putBoolean("showLineNumbers", updated.showLineNumbers)
            putBoolean("autoCloseBrackets", updated.autoCloseBrackets)
            putBoolean("highlightCurrentLine", updated.highlightCurrentLine)
            putString("editorKeymap", updated.editorKeymap)
            putBoolean("enableWorkspaceAutocomplete", updated.enableWorkspaceAutocomplete)
            putBoolean("acceptCompletionOnEnter", updated.acceptCompletionOnEnter)
            putBoolean("smartAutoIndent", updated.smartAutoIndent)
            putBoolean("showSymbolBar", updated.showSymbolBar)
            putBoolean("persistEditorCursorState", updated.persistEditorCursorState)

            putInt("terminalFontSize", updated.terminalFontSize)
            putInt("terminalBufferLimit", updated.terminalBufferLimit)
            putBoolean("autoScrollLogs", updated.autoScrollLogs)

            putString("gitUserName", updated.gitUserName)
            putString("gitUserEmail", updated.gitUserEmail)
            putInt("gitCloneDepth", updated.gitCloneDepth)

            putBoolean("enableLocalCrashLogger", updated.enableLocalCrashLogger)
            putBoolean("offlineOnlyMode", updated.offlineOnlyMode)

            putString("appLanguage", updated.appLanguage)
            putBoolean("reduceAnimations", updated.reduceAnimations)

            putString("aiSelectedModelId", updated.aiSelectedModelId)
            putBoolean("aiAutoRoutingMode", updated.aiAutoRoutingMode)
            putInt("aiMaxTokensPerResponse", updated.aiMaxTokensPerResponse)
            putLong("aiMonthlyTokenBudget", updated.aiMonthlyTokenBudget)
            putFloat("aiTemperature", updated.aiTemperature)
            putString("aiSystemPrompt", updated.aiSystemPrompt)
            putString("aiPermissionMode", updated.aiPermissionMode)
            putBoolean("aiWebSearchEnabledByDefault", updated.aiWebSearchEnabledByDefault)
            apply()
        }
    }

    fun resetToDefaults() {
        prefs.edit().clear().apply()
        _settings.value = UserSettings()
    }

    fun getEditorTheme(): EditorTheme {
        return when (_settings.value.editorColorScheme) {
            "Dracula" -> EditorTheme.Dracula
            "Monokai Pro" -> EditorTheme.MonokaiPro
            else -> EditorTheme.AmoledStudio
        }
    }

    companion object {
        @Volatile
        private var instance: SettingsManager? = null

        fun getInstance(context: Context): SettingsManager {
            return instance ?: synchronized(this) {
                instance ?: SettingsManager(context.applicationContext).also { instance = it }
            }
        }
    }
}

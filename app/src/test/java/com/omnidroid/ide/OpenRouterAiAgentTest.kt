package com.omnidroid.ide

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.font.FontFamily
import androidx.test.core.app.ApplicationProvider
import com.omnidroid.ide.ai.AiActionStatus
import com.omnidroid.ide.ai.AiAgentIdeBridge
import com.omnidroid.ide.ai.AiAssistantModal
import com.omnidroid.ide.ai.AiChatMessage
import com.omnidroid.ide.ai.AiChatSessionStore
import com.omnidroid.ide.ai.AiCodeAssistant
import com.omnidroid.ide.ai.AiCodeEdit
import com.omnidroid.ide.ai.AiMessageRole
import com.omnidroid.ide.ai.AiOperationLogEntry
import com.omnidroid.ide.ai.AiSkillsRepository
import com.omnidroid.ide.ai.AiUsageTracker
import com.omnidroid.ide.ai.AiWebSearchEngine
import com.omnidroid.ide.ai.IdeViewModelAgentBridge
import com.omnidroid.ide.ai.OpenRouterCatalog
import com.omnidroid.ide.ai.OpenRouterClient
import com.omnidroid.ide.ai.OpenRouterKeyStorage
import com.omnidroid.ide.ai.SkillIconCatalog
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.terminal.BuildLogViewModel
import com.omnidroid.ide.terminal.ConsoleViewModel
import com.omnidroid.ide.ui.IDEViewModel
import com.omnidroid.ide.ui.screens.AiSettingsSubScreen
import com.omnidroid.ide.ui.screens.AiSkillsSettingsSubScreen
import com.omnidroid.ide.ui.theme.AppThemeColors
import com.omnidroid.ide.ui.theme.AppThemeMode
import com.omnidroid.ide.ui.theme.LocalAppFontFamily
import com.omnidroid.ide.ui.theme.LocalAppTextScale
import com.omnidroid.ide.ui.theme.LocalAppTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpenRouterAiAgentTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun testThemeColors(): AppThemeColors {
        val mode = AppThemeMode.entries.first()
        return AppThemeColors(
            background = mode.bg,
            surface = mode.surface,
            cardBackground = mode.card,
            cardBorder = mode.border,
            accent = Color(0xFF4CAF50),
            accentDark = Color(0xFF388E3C),
            accentContent = Color(0xFF14100C),
            textPrimary = Color(0xFFFFF8F0),
            textSecondary = Color(0xFFA89989),
            textTertiary = Color(0xFF7A6E60),
            divider = mode.border,
            switchInactive = mode.card
        )
    }

    private fun setThemedContent(content: @Composable () -> Unit) {
        val colors = testThemeColors()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppTheme provides colors,
                LocalAppFontFamily provides FontFamily.Default,
                LocalAppTextScale provides 1.0f
            ) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Surface {
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun openRouterCatalog_excludesAllGoogleAndGeminiModels() {
        val sampleModelsJson = """
            {
              "data": [
                {
                  "id": "google/gemini-2.0-flash-exp:free",
                  "name": "Google Gemini 2.0 Flash (free)",
                  "description": "Google model",
                  "context_length": 1000000,
                  "pricing": { "prompt": "0", "completion": "0" },
                  "architecture": { "modality": "text+image->text" }
                },
                {
                  "id": "google/gemma-3-27b-it:free",
                  "name": "Gemma 3 27B (free)",
                  "description": "Google gemma",
                  "context_length": 131072,
                  "pricing": { "prompt": "0", "completion": "0" },
                  "architecture": { "modality": "text->text" }
                },
                {
                  "id": "qwen/qwen-2.5-coder-32b-instruct:free",
                  "name": "Qwen 2.5 Coder 32B Instruct (free)",
                  "description": "Coding model",
                  "context_length": 32768,
                  "pricing": { "prompt": "0", "completion": "0" },
                  "architecture": { "modality": "text->text" }
                },
                {
                  "id": "anthropic/claude-3.7-sonnet",
                  "name": "Claude 3.7 Sonnet (paid)",
                  "description": "Paid model",
                  "context_length": 200000,
                  "pricing": { "prompt": "0.000003", "completion": "0.000015" },
                  "architecture": { "modality": "text+image->text" }
                }
              ]
            }
        """.trimIndent()

        val parsed = OpenRouterClient.parseFreeModelsJson(sampleModelsJson)
        assertTrue(parsed.any { it.id == OpenRouterCatalog.AUTO_FREE_MODEL_ID })
        assertTrue(parsed.any { it.id == "qwen/qwen-2.5-coder-32b-instruct:free" })
        assertFalse(
            "Google models must be strictly excluded",
            parsed.any { it.id.startsWith("google/", ignoreCase = true) }
        )
        assertFalse(
            "Gemini models must be strictly excluded",
            parsed.any { it.id.contains("gemini", ignoreCase = true) || it.name.contains("gemini", ignoreCase = true) }
        )
        assertFalse(
            "Paid models must be strictly excluded",
            parsed.any { it.id == "anthropic/claude-3.7-sonnet" }
        )
        assertFalse(
            "Fallback catalog must contain zero Google/Gemini models",
            OpenRouterCatalog.FALLBACK_FREE_MODELS.any {
                it.id.startsWith("google/", ignoreCase = true) || it.id.contains("gemini", ignoreCase = true)
            }
        )
    }

    @Test
    fun openRouterClient_parsesKeyInfoAndToolCallResponses() {
        val keyJson = """
            {
              "data": {
                "label": "sk-or-test-key",
                "is_free_tier": true,
                "usage": 0.0,
                "usage_daily": 0.0,
                "usage_monthly": 0.0,
                "limit": 0.0,
                "limit_remaining": 0.0,
                "rate_limit": { "requests": 20, "interval": "10s" }
              }
            }
        """.trimIndent()
        val keyStatus = OpenRouterClient.parseKeyInfoJson(keyJson)
        assertTrue(keyStatus.isConnected)
        assertEquals("sk-or-test-key", keyStatus.label)
        assertTrue(keyStatus.isFreeTier)
        assertEquals(20, keyStatus.rateLimitRequests)
        assertEquals("10s", keyStatus.rateLimitInterval)

        val toolResponseJson = """
            {
              "model": "qwen/qwen-2.5-coder-32b-instruct:free",
              "choices": [{
                "message": {
                  "role": "assistant",
                  "content": "سأقرأ ملف MainActivity.kt أولاً",
                  "tool_calls": [{
                    "id": "call_1",
                    "type": "function",
                    "function": {
                      "name": "read_file",
                      "arguments": "{\"filePath\":\"app/src/main/java/MainActivity.kt\"}"
                    }
                  }]
                }
              }],
              "usage": {
                "prompt_tokens": 1200,
                "completion_tokens": 350,
                "total_tokens": 1550
              }
            }
        """.trimIndent()

        val parsed = OpenRouterClient.parseChatCompletionResponse(toolResponseJson, "openrouter/free")
        assertEquals("qwen/qwen-2.5-coder-32b-instruct:free", parsed.modelUsed)
        assertEquals(1200, parsed.promptTokens)
        assertEquals(350, parsed.completionTokens)
        assertEquals(1550, parsed.totalTokens)
        assertEquals(1, parsed.toolCalls.size)
        assertEquals("read_file", parsed.toolCalls.first().name)

        // Fallback XML <tool_call> tag parser
        val xmlToolResponse = """
            {
              "model": "meta-llama/llama-3.3-70b-instruct:free",
              "choices": [{
                "message": {
                  "role": "assistant",
                  "content": "<tool_call>{\"name\":\"list_files\",\"arguments\":{\"filter\":\"kt\"}}</tool_call>\nجارٍ الفحص"
                }
              }],
              "usage": { "prompt_tokens": 500, "completion_tokens": 100, "total_tokens": 600 }
            }
        """.trimIndent()
        val xmlParsed = OpenRouterClient.parseChatCompletionResponse(xmlToolResponse, "openrouter/free")
        assertEquals(1, xmlParsed.toolCalls.size)
        assertEquals("list_files", xmlParsed.toolCalls.first().name)
        assertEquals("جارٍ الفحص", xmlParsed.content)
    }

    @Test
    fun keyStorageAndUsageTracker_persistApiKeyTokensAndLogs() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val storage = OpenRouterKeyStorage(app)
        storage.clearApiKey()
        assertNull(storage.currentKey())

        storage.saveApiKey("sk-or-v1-sample-secret-123456")
        assertEquals("sk-or-v1-sample-secret-123456", storage.currentKey())

        val reloadedStorage = OpenRouterKeyStorage(app)
        assertEquals("sk-or-v1-sample-secret-123456", reloadedStorage.currentKey())

        val tracker = AiUsageTracker(app)
        tracker.clearLogs()
        tracker.recordOperation(
            AiOperationLogEntry(
                projectId = "p1",
                projectName = "DemoApp",
                operationType = "تحليل وإصلاح البناء",
                modelId = "openrouter/free",
                promptSummary = "Fix Missing Manifest Exported",
                promptTokens = 20_000,
                completionTokens = 5_600,
                totalTokens = 25_600,
                webSearchUsed = true,
                toolsUsed = listOf("read_file", "edit_file"),
                durationMs = 840L,
                success = true
            )
        )

        val snap = tracker.usage.value
        assertTrue(snap.totalTokensUsed >= 25_600L)
        assertEquals(25_600, snap.lastRequestTotalTokens)
        assertEquals(1, tracker.logs.value.size)
        assertEquals("DemoApp", tracker.logs.value.first().projectName)
        assertTrue(tracker.logs.value.first().webSearchUsed)

        // Check percentage calculation against 256K monthly free budget
        val percent = ((snap.totalTokensUsed.toFloat() / 256_000f) * 100f)
        assertTrue(percent >= 10f)
    }

    @Test
    fun skillsRepository_hasBuiltIns30IconsImportExportAndToggle() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("Skill icon catalog must provide 30 built-in icons", 30, SkillIconCatalog.ICONS.size)

        val repo = AiSkillsRepository(app)
        val initial = repo.skills.value
        assertTrue(initial.any { it.id == "builtin_java_android" })
        assertTrue(initial.any { it.id == "builtin_kotlin_coroutines" })
        assertTrue(initial.any { it.id == "builtin_flutter_dart" })
        assertTrue(initial.any { it.id == "builtin_libraries_deps" })
        assertTrue(initial.any { it.id == "builtin_material3_compose" })

        val javaSkill = initial.first { it.id == "builtin_java_android" }
        repo.toggleSkill("builtin_java_android", !javaSkill.isEnabled)
        assertEquals(!javaSkill.isEnabled, repo.skills.value.first { it.id == "builtin_java_android" }.isEnabled)
        repo.toggleSkill("builtin_java_android", true)

        val custom = repo.createSkill(
            name = "Clean Architecture",
            description = "Enforce repository pattern",
            instructions = "Separate data sources from ViewModels.",
            iconKey = "architecture"
        )
        assertTrue(repo.skills.value.any { it.id == custom.id })

        val exportedJson = repo.exportSkillJson(custom)
        assertTrue(exportedJson.contains("Clean Architecture"))

        val mdImport = """
            # Compose Navigation Expert
            Always use type-safe Navigation routes and Material 3 Scaffolds.
        """.trimIndent()
        val imported = repo.importSkillFromText(mdImport)
        assertTrue(imported.isSuccess)
        assertEquals("Compose Navigation Expert", imported.getOrThrow().name)
        assertTrue(repo.skills.value.any { it.name == "Compose Navigation Expert" })

        val sysBlock = repo.buildActiveSkillsSystemBlock()
        assertTrue(sysBlock.contains("Compose Navigation Expert"))
    }

    @Test
    fun chatSessionStore_managesHistoryRenameDeleteAndActionUpdates() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = AiChatSessionStore(app)
        val s1 = store.createNewSession("proj_1", "AlphaApp", "محادثة أولى")
        val s2 = store.createNewSession("proj_2", "BetaApp", "محادثة ثانية")

        assertEquals(s2.id, store.activeSessionId.value)
        store.selectSession(s1.id)
        assertEquals(s1.id, store.activeSessionId.value)

        store.renameSession(s1.id, "إصلاح شاشة البداية", markAutoTitled = true)
        val renamed = store.sessions.value.first { it.id == s1.id }
        assertEquals("إصلاح شاشة البداية", renamed.title)
        assertTrue(renamed.isAutoTitled)

        val msg = AiChatMessage(
            role = AiMessageRole.ASSISTANT,
            content = "إليك التعديل المقترح",
            proposedActions = listOf(
                com.omnidroid.ide.ai.AiProposedAction(
                    id = "act_1",
                    toolName = "edit_file",
                    title = "تعديل Main.kt",
                    description = "تحديث الدالة الرئيسية",
                    argumentsJson = "{}",
                    status = AiActionStatus.PENDING
                )
            )
        )
        store.appendMessage(s1.id, msg)
        store.updateProposedActionStatus(s1.id, msg.id, "act_1", AiActionStatus.APPROVED, "تم التنفيذ")
        val updatedMsg = store.sessions.value.first { it.id == s1.id }.messages.first()
        assertEquals(AiActionStatus.APPROVED, updatedMsg.proposedActions.first().status)

        store.deleteSession(s2.id, "proj_1", "AlphaApp")
        assertFalse(store.sessions.value.any { it.id == s2.id })
    }

    @Test
    fun webSearchEngine_parsesDuckDuckGoHtmlAndStripsHtml() {
        val html = """
            <html><body>
              <div class="result">
                <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fopenrouter.ai%2Fdocs">OpenRouter Docs</a>
                <a class="result__snippet">Official OpenRouter API &amp; Free Models reference.</a>
              </div>
              <script>console.log('ignore')</script>
            </body></html>
        """.trimIndent()
        val hits = AiWebSearchEngine.parseDuckDuckGoHtml(html, 5)
        assertEquals(1, hits.size)
        assertEquals("OpenRouter Docs", hits.first().title)
        assertEquals("https://openrouter.ai/docs", hits.first().url)
        assertEquals("Official OpenRouter API & Free Models reference.", hits.first().snippet)

        val plain = AiWebSearchEngine.stripHtmlToReadableText(html)
        assertFalse(plain.contains("console.log"))
        assertTrue(plain.contains("OpenRouter Docs"))
    }

    @Test
    fun ideViewModelAgentBridge_readsEditsFilesResourcesAndLibraries() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = IDEViewModel(app)
        val consoleVm = ConsoleViewModel(app)
        val buildLogVm = BuildLogViewModel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        val proj = IdeProject(
            id = "bridge_proj_1",
            name = "BridgeTestApp",
            packageName = "com.example.bridge",
            type = ProjectType.EMPTY_ACTIVITY
        )
        val stringsFile = IdeFile(
            id = "f_strings",
            projectId = proj.id,
            name = "strings.xml",
            path = "app/src/main/res/values/strings.xml",
            content = """<resources><string name="app_name">Demo</string></resources>""",
            language = Language.XML
        )
        viewModel.createAndSaveProject(proj, listOf(stringsFile))

        val bridge = IdeViewModelAgentBridge(viewModel, consoleVm, buildLogVm, scope)
        val listOut = bridge.listProjectFiles()
        assertTrue(listOut.contains("strings.xml"))

        val (okStr, msgStr) = bridge.upsertStringResource("welcome_msg", "Hello Agent")
        assertTrue(msgStr, okStr)
        val stringsContent = bridge.readFile("app/src/main/res/values/strings.xml")
        assertTrue(stringsContent.contains("welcome_msg"))
        assertTrue(stringsContent.contains("Hello Agent"))

        val libs = bridge.searchLibraries("okhttp")
        assertTrue(libs.contains("com.squareup.okhttp3"))
    }

    @Test
    fun aiAssistantModal_displaysFullScreenControlsHistoryComposerAndZeroGoogleModels() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val assistant = AiCodeAssistant(app)
        assistant.disconnectApiKey()

        val project = IdeProject(
            id = "p_ui",
            name = "AgentApp",
            packageName = "com.example.agent",
            type = ProjectType.EMPTY_ACTIVITY
        )
        val activeFile = IdeFile(
            id = "f_ui",
            projectId = project.id,
            name = "MainActivity.kt",
            path = "app/src/main/java/com/example/agent/MainActivity.kt",
            content = "package com.example.agent\nclass MainActivity",
            language = Language.KOTLIN
        )
        val fakeBridge = object : AiAgentIdeBridge {
            override val currentProject: IdeProject? = project
            override val currentFiles: List<IdeFile> = listOf(activeFile)
            override val activeFile: IdeFile? = activeFile
            override val diagnostics: List<Diagnostic> = emptyList()
            override val projectDiagnostics: Map<String, List<Diagnostic>> = emptyMap()
            override fun listProjectFiles(filter: String) = "MainActivity.kt"
            override fun readFile(filePath: String) = activeFile.content
            override fun editFile(edit: AiCodeEdit) = true to "ok"
            override fun createOrOverwriteFile(path: String, content: String) = true to "ok"
            override fun createFolder(folderPath: String) = true to "ok"
            override fun deleteFile(filePath: String) = true to "ok"
            override fun getDiagnosticsSummary() = "0 issues"
            override fun getTerminalAndBuildLogs(maxLines: Int) = ""
            override fun runTerminalCommand(command: String) = true to "ok"
            override fun searchLibraries(query: String) = ""
            override fun addLibrary(coordinate: String) = true to "ok"
            override fun updateLibraryVersion(artifact: String, newVersion: String) = true to "ok"
            override fun removeLibrary(artifact: String) = true to "ok"
            override fun listResources() = ""
            override fun upsertStringResource(name: String, value: String) = true to "ok"
            override fun upsertColorResource(name: String, hexValue: String) = true to "ok"
            override fun getAppearanceInfo() = ""
            override fun updateAppearance(
                themeMode: String?,
                accentColor: String?,
                customAccentHex: String?,
                customBgHex: String?,
                editorColorScheme: String?,
                editorFontSize: Int?
            ) = true to "ok"
            override fun triggerBuild(buildType: BuildType) = true to "ok"
        }

        setThemedContent {
            AiAssistantModal(
                assistant = assistant,
                bridge = fakeBridge,
                project = project,
                activeFile = activeFile,
                allFiles = listOf(activeFile),
                diagnostics = emptyList(),
                buildErrorLog = null,
                onDismiss = {}
            )
        }
        composeTestRule.waitForIdle()

        // Full-screen top bar & bottom composer verification
        composeTestRule.onNodeWithTag("ai_assistant_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_history_drawer_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_diagnose_and_fix_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_explain_file_picker_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_close_fullscreen_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_composer_dock").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_chat_input_field").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_send_message_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_attach_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_web_search_toggle_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_skills_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_model_picker_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_permissions_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_tokens_pill_btn").assertIsDisplayed()

        // Open Model Picker & confirm Auto + free OpenRouter models without Google/Gemini
        composeTestRule.onNodeWithTag("ai_model_picker_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_model_picker_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("model_option_${OpenRouterCatalog.AUTO_FREE_MODEL_ID}").assertIsDisplayed()
        assertFalse(
            assistant.freeModels.value.any {
                it.id.startsWith("google/", ignoreCase = true) || it.id.contains("gemini", ignoreCase = true)
            }
        )
        assertTrue(
            composeTestRule.onAllNodes(
                androidx.compose.ui.test.hasAnyAncestor(
                    androidx.compose.ui.test.hasTestTag("ai_model_picker_dialog")
                ) and androidx.compose.ui.test.hasText("Gemini", substring = true, ignoreCase = true)
            ).fetchSemanticsNodes().isEmpty()
        )

        // Dismiss model picker and open Quick Skills dialog with + button
        composeTestRule.onNodeWithTag("model_option_${OpenRouterCatalog.AUTO_FREE_MODEL_ID}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_skills_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_quick_skills_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_add_skill_plus_btn").assertIsDisplayed()
    }

    @Test
    fun aiSettingsAndSkillsScreens_renderUsageProgressAnd30IconsPicker() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val settingsManager = SettingsManager(app)
        val showSkillsState = androidx.compose.runtime.mutableStateOf(false)

        setThemedContent {
            if (!showSkillsState.value) {
                AiSettingsSubScreen(
                    settingsManager = settingsManager,
                    onBack = {},
                    onOpenSkillsScreen = { showSkillsState.value = true },
                    onOpenLogsScreen = {}
                )
            } else {
                AiSkillsSettingsSubScreen(onBack = { showSkillsState.value = false })
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("openrouter_api_key_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("openrouter_connect_key_btn").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ai_settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("ai_monthly_token_progress"))
        composeTestRule.onNodeWithTag("ai_usage_percent_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_monthly_token_progress").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ai_settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("max_tokens_chip_1000"))
        composeTestRule.onNodeWithTag("max_tokens_chip_1000").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ai_settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_open_ai_skills_row"))
        composeTestRule.onNodeWithTag("settings_open_ai_skills_row").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_new_skill_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("skill_editor_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("skill_30_icons_grid").assertIsDisplayed()
        SkillIconCatalog.ICONS.forEach { iconOption ->
            composeTestRule.onNodeWithTag("skill_30_icons_grid")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("skill_icon_option_${iconOption.key}"))
            composeTestRule.onNodeWithTag("skill_icon_option_${iconOption.key}").assertExists()
        }
    }
}

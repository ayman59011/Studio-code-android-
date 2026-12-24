package com.omnidroid.ide

import android.app.Application
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.sdk.SdkPackageManager
import com.omnidroid.ide.templates.TemplateManager
import com.omnidroid.ide.terminal.BuildLogViewModel
import com.omnidroid.ide.terminal.ConsoleViewModel
import com.omnidroid.ide.ui.IDEHomeScreen
import com.omnidroid.ide.ui.IDEViewModel
import com.omnidroid.ide.ui.theme.AppThemeColors
import com.omnidroid.ide.ui.theme.AppThemeMode
import com.omnidroid.ide.ui.theme.LocalAppFontFamily
import com.omnidroid.ide.ui.theme.LocalAppTextScale
import com.omnidroid.ide.ui.theme.LocalAppTheme
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkspaceCrashReproTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @org.junit.Before
    fun resetDatabase() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            com.omnidroid.ide.data.AppDatabase.getDatabase(app).clearAllTables()
        }
    }

    private fun renderIdeHome(
        ideViewModel: IDEViewModel,
        consoleViewModel: ConsoleViewModel,
        buildLogViewModel: BuildLogViewModel,
        currentUserId: String? = null,
        currentUserEmail: String? = null
    ) {
        val theme = AppThemeMode.entries.first()
        val colors = AppThemeColors(
            background = theme.bg,
            surface = theme.surface,
            cardBackground = theme.card,
            cardBorder = theme.border,
            accent = androidx.compose.ui.graphics.Color(0xFF4CAF50),
            accentDark = androidx.compose.ui.graphics.Color(0xFF388E3C),
            accentContent = androidx.compose.ui.graphics.Color(0xFF14100C),
            textPrimary = androidx.compose.ui.graphics.Color(0xFFFFF8F0),
            textSecondary = androidx.compose.ui.graphics.Color(0xFFA89989),
            textTertiary = androidx.compose.ui.graphics.Color(0xFF7A6E60),
            divider = theme.border,
            switchInactive = theme.card
        )
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppTheme provides colors,
                LocalAppFontFamily provides androidx.compose.ui.text.font.FontFamily.Default,
                LocalAppTextScale provides 1.0f
            ) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Surface {
                        IDEHomeScreen(
                            viewModel = ideViewModel,
                            consoleViewModel = consoleViewModel,
                            buildLogViewModel = buildLogViewModel,
                            currentUserId = currentUserId,
                            currentUserEmail = currentUserEmail
                        )
                    }
                }
            }
        }
    }

    private fun createJarWithDummyClasses(target: File, entries: List<String>) {
        target.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            for (entry in entries) {
                zos.putNextEntry(ZipEntry(entry))
                zos.write(byteArrayOf(0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte()))
                zos.closeEntry()
            }
        }
    }

    @Test
    fun openingExistingProject_entersWorkspaceAndDrawsEditorWithoutCrash() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = IDEViewModel(app)
        val consoleVm = ConsoleViewModel(app)
        val buildLogVm = BuildLogViewModel()

        val (proj, files) = TemplateManager.createProject(
            name = "ExistingApp",
            packageName = "com.test.existing",
            templateId = "compose",
            language = "Kotlin"
        )
        vm.createAndSaveProject(proj, files)
        vm.closeCurrentProject()

        renderIdeHome(vm, consoleVm, buildLogVm)

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("project_item_ExistingApp").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("project_item_ExistingApp").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("workspace_build_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("code_editor_text_field").assertIsDisplayed()

        // Open file tree drawer and inspect
        composeTestRule.onNodeWithTag("workspace_menu_drawer_button").performClick()
        composeTestRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("drawer_tab_files").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "ar-rSA-ldrtl-w360dp-h640dp")
    fun signedInArabicRtlNarrowPhone_vscodeKeymapAndInstalledSdk_openExistingAndCreateNew() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val sdkMgr = SdkPackageManager.getInstance(app)
        val tmpSdkRoot = File(app.cacheDir, "repro_sdk")
        val kotlinJar = File(tmpSdkRoot, "kotlin-stdlib.jar")
        val androidJar = File(tmpSdkRoot, "android.jar")
        createJarWithDummyClasses(kotlinJar, listOf("kotlin/Unit.class", "kotlin/collections/CollectionsKt.class"))
        createJarWithDummyClasses(androidJar, listOf("android/app/Activity.class", "android/os/Bundle.class"))
        sdkMgr.importLocalSdkArchive("kotlin_compiler", "Kotlin 2.0.20", kotlinJar)
        sdkMgr.importLocalSdkArchive("android_sdk", "Android API 35", androidJar)

        val vm = IDEViewModel(app)
        vm.settingsManager.updateSettings {
            it.copy(
                editorKeymap = "VSCODE",
                showLineNumbers = true,
                showDiagnosticsOverlay = true
            )
        }
        val consoleVm = ConsoleViewModel(app)
        val buildLogVm = BuildLogViewModel()

        val (proj, files) = TemplateManager.createProject(
            name = "ViewBindingProject",
            packageName = "com.my.viewbinding",
            templateId = "view_binding",
            language = "Kotlin"
        )
        vm.createAndSaveProject(proj, files)
        vm.closeCurrentProject()

        renderIdeHome(
            ideViewModel = vm,
            consoleViewModel = consoleVm,
            buildLogViewModel = buildLogVm,
            currentUserId = "uid_ayman_123",
            currentUserEmail = "ayman59011@gmail.com"
        )

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("project_item_ViewBindingProject").fetchSemanticsNodes().isNotEmpty()
        }

        // Open existing ViewBinding project while signed-in, RTL, narrow phone, SDK installed
        composeTestRule.onNodeWithTag("project_item_ViewBindingProject").performScrollTo().performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("workspace_build_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("code_editor_text_field").assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_symbol_shortcut_bar").assertIsDisplayed()

        // Open file tree drawer, close drawer, verify drawer dismissed
        composeTestRule.onNodeWithTag("workspace_menu_drawer_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching { composeTestRule.onNodeWithTag("drawer_tab_files").assertIsDisplayed(); true }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("drawer_close_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching { composeTestRule.onNodeWithTag("drawer_tab_files").assertIsNotDisplayed(); true }.getOrDefault(false)
        }

        // Return to Projects via More -> Exit
        composeTestRule.onNodeWithTag("workspace_more_menu_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            composeTestRule.onAllNodesWithTag("workspace_exit_menu_item").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("workspace_exit_menu_item").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Now create a new Compose project from Templates
        composeTestRule.onNodeWithText("Templates").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("template_card_compose").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("template_app_name_input").performScrollTo().performTextInput("PulseApp")
        composeTestRule.onNodeWithTag("template_package_name_input").performScrollTo().performTextInput("com.acme.pulse")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("confirm_create_template_project").performClick()

        composeTestRule.waitUntil(timeoutMillis = 8000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("workspace_build_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("code_editor_text_field").assertIsDisplayed()
        assertNotNull(vm.currentProject.value)
    }

    @Test
    fun creatingNewProjectFromTemplate_entersWorkspaceWithoutCrash() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = IDEViewModel(app)
        val consoleVm = ConsoleViewModel(app)
        val buildLogVm = BuildLogViewModel()

        renderIdeHome(vm, consoleVm, buildLogVm)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Templates").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("template_card_compose").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("template_app_name_input").performScrollTo().performTextInput("PulseApp")
        composeTestRule.onNodeWithTag("template_package_name_input").performScrollTo().performTextInput("com.acme.pulse")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("confirm_create_template_project").performClick()

        composeTestRule.waitUntil(timeoutMillis = 8000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("workspace_build_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("code_editor_text_field").assertIsDisplayed()
    }

    @Test
    fun launchingMainActivityDirectly_doesNotCrash() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity)
            }
        }
    }

    @Test
    fun syntaxHighlighter_longStringsAndComments_doNotStackOverflow() {
        val longLiteral = "a".repeat(25_000)
        val longEscaped = "\\\"abc".repeat(5_000)
        val kotlinCode = buildString {
            appendLine("package com.test.stress")
            appendLine("/* ${"block comment ".repeat(1_500)} */")
            appendLine("val s1 = \"$longLiteral\"")
            appendLine("val s2 = \"$longEscaped\"")
            appendLine("val s3 = \"\"\"${"multi line\n".repeat(1_500)}\"\"\"")
        }
        val highlightedKt = com.omnidroid.ide.editor.SyntaxHighlighter.highlight(
            kotlinCode,
            com.omnidroid.ide.model.Language.KOTLIN
        )
        assertNotNull(highlightedKt)

        val xmlDoc = "<LinearLayout>\n<!-- ${"xml comment ".repeat(2_000)} -->\n<TextView android:text=\"$longLiteral\"/>\n</LinearLayout>"
        val highlightedXml = com.omnidroid.ide.editor.SyntaxHighlighter.highlight(
            xmlDoc,
            com.omnidroid.ide.model.Language.XML
        )
        assertNotNull(highlightedXml)
    }

    @Test
    fun enteringAllTemplatesAndKeymaps_rendersWorkspaceSafely() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = IDEViewModel(app)
        val consoleVm = ConsoleViewModel(app)
        val buildLogVm = BuildLogViewModel()

        renderIdeHome(vm, consoleVm, buildLogVm)

        val templates = listOf("compose", "view_binding", "androidx", "empty", "java_app", "libgdx", "flutter")
        val keymaps = listOf("VIM", "INTELLIJ", "VSCODE", "DEFAULT")

        templates.forEachIndexed { idx, tpl ->
            val keymap = keymaps[idx % keymaps.size]
            vm.settingsManager.updateSettings { it.copy(editorKeymap = keymap) }
            val (proj, files) = TemplateManager.createProject(
                name = "Proj_$tpl",
                packageName = "com.test.$tpl",
                templateId = tpl,
                language = if (tpl == "java_app") "Java" else if (tpl == "flutter") "Dart" else "Kotlin"
            )
            vm.createAndSaveProject(proj, files)
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("project_item_Proj_$tpl").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("project_item_Proj_$tpl").performScrollTo().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("code_editor_text_field").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("workspace_more_menu_button").performClick()
            composeTestRule.waitUntil(timeoutMillis = 3000) {
                composeTestRule.onAllNodesWithTag("workspace_exit_menu_item").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("workspace_exit_menu_item").performScrollTo().performClick()
            composeTestRule.waitForIdle()
        }
    }
}

package com.omnidroid.ide

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.font.FontFamily
import androidx.test.core.app.ApplicationProvider
import com.omnidroid.ide.compiler.APKInstaller
import com.omnidroid.ide.compiler.ApkInspector
import com.omnidroid.ide.compiler.BuildManager
import com.omnidroid.ide.compiler.ProjectCompatibilityValidator
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.dependencies.LibraryManager
import com.omnidroid.ide.dependencies.RealDependencyResolver
import com.omnidroid.ide.editor.CodeCompletionEngine
import com.omnidroid.ide.editor.DiagnosticsLinter
import com.omnidroid.ide.editor.SyntaxHighlighter
import com.omnidroid.ide.model.BuildStatus
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.sdk.SdkPackageManager
import com.omnidroid.ide.templates.ProjectTemplatesViewModel
import com.omnidroid.ide.templates.TemplateManager
import com.omnidroid.ide.ui.screens.SettingsScreen
import com.omnidroid.ide.ui.screens.SettingsSubScreen
import com.omnidroid.ide.ui.screens.TemplatesScreen
import com.omnidroid.ide.ui.theme.AppThemeColors
import com.omnidroid.ide.ui.theme.AppThemeMode
import com.omnidroid.ide.ui.theme.LocalAppFontFamily
import com.omnidroid.ide.ui.theme.LocalAppTextScale
import com.omnidroid.ide.ui.theme.LocalAppTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RustAndGlassCarouselTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun testThemeColors(): AppThemeColors {
        val mode = AppThemeMode.entries.first()
        return AppThemeColors(
            background = mode.bg,
            surface = mode.surface,
            cardBackground = mode.card,
            cardBorder = mode.border,
            accent = Color(0xFFDEA584),
            accentDark = Color(0xFF9A3412),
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
    fun rustTemplates_createCleanPureAndHybridProjects() {
        val vm = ProjectTemplatesViewModel()
        assertTrue(vm.categories.contains("Rust"))
        val rustTemplates = vm.allTemplates.filter { it.category == "Rust" }
        assertEquals(3, rustTemplates.size)

        val (cliProj, cliFiles) = TemplateManager.createProject("cli_demo", "com.rust.cli", "rust_cli", "Rust")
        assertEquals(ProjectType.RUST_CLI, cliProj.type)
        assertTrue(cliFiles.any { it.name == "Cargo.toml" })
        assertTrue(cliFiles.any { it.name == "main.rs" })
        assertFalse(cliFiles.any { it.name == "AndroidManifest.xml" })

        val (libProj, libFiles) = TemplateManager.createProject("crate_demo", "com.rust.crate", "rust_lib", "Rust")
        assertEquals(ProjectType.RUST_LIB, libProj.type)
        assertTrue(libFiles.any { it.name == "lib.rs" })
        assertTrue(libFiles.any { it.name == "integration_test.rs" })
        assertFalse(libFiles.any { it.name == "build.gradle.kts" })

        val (androidProj, androidFiles) = TemplateManager.createProject("rust_app", "com.rust.jni", "rust_android", "Rust + Kotlin")
        assertEquals(ProjectType.RUST_ANDROID, androidProj.type)
        assertTrue(androidFiles.any { it.path == "rust/Cargo.toml" })
        assertTrue(androidFiles.any { it.path == "rust/src/lib.rs" })
        assertTrue(androidFiles.any { it.name == "MainActivity.kt" })
        assertTrue(androidFiles.any { it.name == "AndroidManifest.xml" })
    }

    @Test
    fun rustSyntaxHighlighting_linting_andCompletion_handleLifetimesMacrosAndDiagnostics() {
        val sampleRust = """
            #[derive(Debug, Clone)]
            pub struct Buffer<'a> {
                data: &'a str,
            }

            pub fn greet_user<'a>(buf: &Buffer<'a>) -> String {
                let raw_tag = r#"<ok>"#;
                println!("Hello {} {}", buf.data, raw_tag);
                format!("{}", buf.data)
            }
        """.trimIndent()

        // Highlighter covers Rust keywords, attributes, lifetimes, and Cargo.toml sections cleanly
        val highlightedRust = SyntaxHighlighter.highlight(sampleRust, Language.RUST)
        assertTrue(highlightedRust.spanStyles.size > 5)
        val cargoTomlText = "[package]\nname = \"demo\"\n[dependencies]\nserde = \"1.0.217\"\n"
        val highlightedToml = SyntaxHighlighter.highlight(cargoTomlText, Language.OTHER)
        assertTrue(highlightedToml.spanStyles.size > 2)

        // Lifetime `'a` and raw string `r#"..."#` must NOT trigger bogus unclosed quote/brace errors
        val cleanDiagnostics = DiagnosticsLinter.lint(sampleRust, Language.RUST)
        assertTrue(
            "Expected no errors on valid Rust code with lifetimes, got: $cleanDiagnostics",
            cleanDiagnostics.none { it.severity == DiagnosticSeverity.ERROR }
        )

        // Deliberate broken syntax must be caught accurately
        val brokenRust = "fn main() {\n    let x = 10;\n"
        val errorDiagnostics = DiagnosticsLinter.lint(brokenRust, Language.RUST)
        assertTrue(errorDiagnostics.any { it.severity == DiagnosticSeverity.ERROR })

        // Completion suggests both builtins and declared document symbols
        val suggestions = CodeCompletionEngine.getSuggestions(sampleRust + "\ngreet", (sampleRust + "\ngreet").length, Language.RUST)
        assertTrue(suggestions.any { it.insertText.contains("greet_user") })

        val macroSuggestions = CodeCompletionEngine.getSuggestions("fn main() { print", "fn main() { print".length, Language.RUST)
        assertTrue(macroSuggestions.any { it.label.startsWith("println!") })
    }

    @Test
    fun cargoTomlDependencyManager_andCratesIoJsonParser_workCleanly() {
        val rustSearch = LibraryManager.searchLibraries("serde", isRustProject = true)
        assertTrue(rustSearch.any { it.artifactId == "serde" && it.isRust })

        val initialCargo = IdeFile(
            id = "cargo_toml",
            projectId = "test_proj",
            name = "Cargo.toml",
            path = "Cargo.toml",
            content = "[package]\nname = \"hello_rust\"\nversion = \"0.1.0\"\nedition = \"2021\"\n\n[dependencies]\n",
            language = Language.OTHER
        )

        val serde = rustSearch.first { it.artifactId == "serde" }
        val (injectedFile, injectedOk) = LibraryManager.injectDependency(initialCargo, serde)
        assertTrue(injectedOk)
        assertTrue(injectedFile.content.contains("serde = { version ="))

        val parsed = LibraryManager.parseInstalledDependenciesWithVersions(injectedFile)
        assertEquals(1, parsed.size)
        assertEquals("crates.io", parsed.first().group)
        assertEquals("serde", parsed.first().artifact)

        val updated = LibraryManager.updateDependencyVersion(injectedFile, "serde", "1.0.219")
        assertTrue(updated.content.contains("1.0.219"))

        val removed = LibraryManager.removeDependency(updated, "serde")
        assertTrue(LibraryManager.parseInstalledDependenciesWithVersions(removed).isEmpty())

        // Verify crates.io JSON parser handles real crates.io payload format
        val sampleJson = """{"crate":{"max_stable_version":"1.0.217","max_version":"1.0.217"},"versions":[{"num":"1.0.217","yanked":false},{"num":"1.0.216","yanked":true}]}"""
        val (latest, versions) = RealDependencyResolver.parseCratesIoJson("serde", sampleJson)
        assertEquals("1.0.217", latest)
        assertTrue("1.0.217" in versions)
        assertFalse("1.0.216" in versions)
    }

    @Test
    fun rustBuildPipeline_validatesAndPackagesCargoBundle_andHybridAndroidApk() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val sdkMgr = SdkPackageManager.getInstance(context)
        if (!sdkMgr.isPackageInstalled("rust_toolchain")) {
            val stubTarGz = File(context.cacheDir, "rust-1.84.1-aarch64-linux-android.tar.gz")
            java.util.zip.GZIPOutputStream(stubTarGz.outputStream()).use { gz ->
                gz.write("rustc 1.84.1 / cargo 1.84.1 stub archive\n".toByteArray())
            }
            val res = sdkMgr.importLocalSdkArchive("rust_toolchain", "Rust 1.84.1", stubTarGz)
            assertTrue("Expected rust_toolchain import success: ${res.exceptionOrNull()}", res.isSuccess)
            stubTarGz.delete()
        }

        // Ensure Cargo crate builds cleanly into a verified CARGO_BUNDLE zip archive
        val sdkIndex = sdkMgr.buildSdkToolchainIndex()
        val (cliProj, cliFiles) = TemplateManager.createProject("RustCliTool", "com.test.rustcli", "rust_cli", "Rust")
        val validation = ProjectCompatibilityValidator.validateProject(cliProj, cliFiles, sdkIndex)
        assertFalse(
            "Pure Rust CLI template should have no validation errors: ${validation.diagnostics}",
            validation.diagnostics.any { it.severity == DiagnosticSeverity.ERROR }
        )

        val buildManager = BuildManager(context)
        val bundleArtifact = buildManager.runBuild(cliProj, cliFiles, BuildType.DEBUG_APK)
        assertNotNull("Expected CARGO_BUNDLE artifact: ${buildManager.buildState.value.errorMessage}", bundleArtifact)
        assertEquals(BuildStatus.SUCCESS, buildManager.buildState.value.status)

        val bundleFile = File(bundleArtifact!!.filePath)
        assertTrue(bundleFile.exists())
        val inspection = ApkInspector.inspectFile(bundleFile).getOrThrow()
        assertEquals("CARGO_BUNDLE", inspection.format)

        val summary = APKInstaller(context).verifyBuiltArtifact(bundleArtifact, cliProj.packageName, 0, 0)
        assertTrue(summary.isVerified)
        assertFalse(summary.isInstallableApk)

        // Also verify SDK catalog contains Rust packages
        val sdkDefs = SdkPackageManager.getInstance(context).definitions.value
        assertTrue(sdkDefs.any { it.id == "rust_toolchain" })
        assertTrue(sdkDefs.any { it.id == "rust_android_targets" })
    }

    @Test
    fun settingsAndTemplates_switchBetweenGridAnd3DGlassCarousel_andOpenDetails() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val settingsManager = SettingsManager(app)
        settingsManager.resetToDefaults()
        assertEquals("GRID", settingsManager.settings.value.templatesViewMode)

        // Switch via SettingsScreen UI to Glass Carousel
        setThemedContent {
            SettingsScreen(
                settingsManager = settingsManager,
                onBackToHome = {},
                initialSubScreen = SettingsSubScreen.APP
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_app_list").performScrollToNode(hasTestTag("templates_view_glass_btn"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("templates_view_glass_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals("GLASS_CAROUSEL", settingsManager.settings.value.templatesViewMode)

        // Also verify Compiler settings exposes Rust toggles cleanly
        assertTrue(settingsManager.settings.value.rustErrorHighlighting)
        assertTrue(settingsManager.settings.value.rustCodeCompletion)
    }

    @Test
    fun templatesScreen_glassCarouselMode_rendersCardsDetailsDialogAndNavigatesToSetup() {
        var createdModeSwitch = ""
        setThemedContent {
            TemplatesScreen(
                templatesViewMode = "GLASS_CAROUSEL",
                onChangeTemplatesViewMode = { createdModeSwitch = it },
                onProjectCreated = { _, _ -> },
                onBack = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("templates_glass_pager").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("المميزات والتفاصيل").let { nodes ->
            assertTrue(nodes.fetchSemanticsNodes().isNotEmpty())
        }

        // Filter to Rust category so Rust CLI card is first in the glass pager
        composeTestRule.onNodeWithTag("template_category_Rust").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("glass_template_card_rust_cli").assertIsDisplayed()
        composeTestRule.onNodeWithTag("glass_details_template_rust_cli").performClick()
        composeTestRule.waitForIdle()

        // Details dialog shows included Cargo features
        composeTestRule.onNodeWithText("المميزات والملفات المضمنة:").assertIsDisplayed()
        composeTestRule.onNodeWithText("إغلاق").performClick()
        composeTestRule.waitForIdle()

        // Clicking Create transitions into Step 2 with Rust language selected cleanly
        composeTestRule.onNodeWithTag("glass_create_template_rust_cli").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_create_template_project").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("template_language_field").assertCountEquals(1)

        // Mode callback check on clean fresh render
        assertEquals("", createdModeSwitch)
    }
}

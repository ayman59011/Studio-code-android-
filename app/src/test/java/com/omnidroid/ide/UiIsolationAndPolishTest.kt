package com.omnidroid.ide

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.font.FontFamily
import androidx.test.core.app.ApplicationProvider
import com.omnidroid.ide.compiler.BuildManager
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.model.BuildStatus
import com.omnidroid.ide.templates.TemplateManager
import com.omnidroid.ide.terminal.BuildLogLevel
import com.omnidroid.ide.terminal.BuildLogViewModel
import com.omnidroid.ide.terminal.ConsoleViewModel
import com.omnidroid.ide.ui.components.IosBottomNavigationBar
import com.omnidroid.ide.ui.components.IosNavTab
import com.omnidroid.ide.ui.screens.ProjectsScreen
import com.omnidroid.ide.ui.screens.SettingsScreen
import com.omnidroid.ide.ui.screens.SettingsSubScreen
import com.omnidroid.ide.ui.screens.TemplatesScreen
import com.omnidroid.ide.ui.theme.AppThemeColors
import com.omnidroid.ide.ui.theme.AppThemeMode
import com.omnidroid.ide.ui.theme.LocalAppFontFamily
import com.omnidroid.ide.ui.theme.LocalAppTextScale
import com.omnidroid.ide.ui.theme.LocalAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UiIsolationAndPolishTest {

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
    fun terminalBuildLogsAndBuildState_areStrictlyIsolatedPerProject() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val consoleVm = ConsoleViewModel(app)
        val buildLogVm = BuildLogViewModel()
        val buildManager = BuildManager(app)

        // Open Project A and emit terminal + build log output + failed build state
        consoleVm.switchProject("proj-a", "AlphaApp")
        consoleVm.appendTerminalLine("[ALPHA] Running custom build...", targetProjectId = "proj-a")

        buildLogVm.switchProject("proj-a")
        buildLogVm.setIsBuilding(true, targetProjectId = "proj-a")
        buildLogVm.appendLog("Alpha failure log", BuildLogLevel.ERROR, targetProjectId = "proj-a")

        buildManager.switchProject("proj-a")
        // Exit Project A back to Hub
        consoleVm.clearActiveSession()
        buildLogVm.clearActiveSession()
        buildManager.clearActiveProject()

        // Background log targeted at proj-a while user is out or inside proj-b must NOT leak into proj-b
        consoleVm.switchProject("proj-b", "BetaApp")
        buildLogVm.switchProject("proj-b")
        buildManager.switchProject("proj-b")

        consoleVm.appendTerminalLine("[ALPHA] Late background line", targetProjectId = "proj-a")
        buildLogVm.appendLog("Late alpha error", BuildLogLevel.ERROR, targetProjectId = "proj-a")

        val betaLines = consoleVm.terminalLines.value
        assertTrue(betaLines.any { it.contains("BetaApp") })
        assertFalse(betaLines.any { it.contains("[ALPHA]") })

        assertEquals(0, buildLogVm.errorCount.value)
        assertFalse(buildLogVm.isBuilding.value)
        assertFalse(buildLogVm.logEntries.value.any { it.message.contains("Alpha") })

        assertEquals("proj-b", buildManager.buildState.value.projectId)
        assertEquals(BuildStatus.IDLE, buildManager.buildState.value.status)

        // Switching back to Project A restores Project A's session including background lines
        consoleVm.switchProject("proj-a", "AlphaApp")
        buildLogVm.switchProject("proj-a")
        val alphaLines = consoleVm.terminalLines.value
        assertTrue(alphaLines.any { it.contains("[ALPHA] Running custom build...") })
        assertTrue(alphaLines.any { it.contains("[ALPHA] Late background line") })
        assertEquals(2, buildLogVm.errorCount.value)
    }

    @Test
    fun projectsScreen_searchIconExpandsToPillInput_andFiltersProjects() {
        val (proj1, _) = TemplateManager.createProject("AlphaWeather", "com.test.alpha", "empty", "Kotlin")
        val (proj2, _) = TemplateManager.createProject("BetaNotes", "com.test.beta", "empty", "Kotlin")

        setThemedContent {
            ProjectsScreen(
                projects = listOf(proj1, proj2),
                onSelectProject = {},
                onNavigateToTemplates = {},
                onNavigateToGitClone = {},
                onNavigateToImport = {},
                onDeleteProject = {}
            )
        }
        composeTestRule.waitForIdle()

        // Search input is collapsed initially behind toggle icon
        composeTestRule.onAllNodesWithTag("search_projects_input").assertCountEquals(0)
        composeTestRule.onNodeWithTag("projects_search_toggle_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("search_projects_input").assertIsDisplayed().performTextInput("Beta")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("project_item_BetaNotes").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("project_item_AlphaWeather").assertCountEquals(0)
    }

    @Test
    fun templatesScreen_step1HasNoExitAndExpandableSearch_step2HasNoPreviousAndCanonicalPath() {
        setThemedContent {
            TemplatesScreen(
                onProjectCreated = { _, _ -> },
                onBack = {}
            )
        }
        composeTestRule.waitForIdle()

        // Step 1: no "خروج" button, expandable pill search works
        composeTestRule.onAllNodesWithText("خروج").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("templates_search_input").assertCountEquals(0)
        composeTestRule.onNodeWithTag("templates_search_toggle_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("templates_search_input").assertIsDisplayed()

        // Close search and pick Compose template
        composeTestRule.onNodeWithTag("templates_search_close_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("template_card_compose").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Step 2: no "السابق" button, "إنشاء" button visible directly under fields, no double slash in path
        composeTestRule.onAllNodesWithText("السابق").assertCountEquals(0)
        composeTestRule.onNodeWithTag("confirm_create_template_project").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("//", substring = true).assertCountEquals(0)
    }

    @Test
    fun floatingBottomNavigationBar_displaysAllTabsAndSwitchesSelection() {
        setThemedContent {
            var currentTab by remember { mutableStateOf(IosNavTab.PROJECTS) }
            IosBottomNavigationBar(
                currentTab = currentTab,
                onTabSelected = { currentTab = it }
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ios_bottom_navigation_bar").assertIsDisplayed()
        IosNavTab.entries.forEach { tab ->
            composeTestRule.onNodeWithTag("nav_tab_${tab.name.lowercase()}").assertIsDisplayed()
        }
        composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_templates").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun settingsManagerAndSubScreens_updateNewIdePreferencesAndResetCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val settingsManager = SettingsManager(app)
        settingsManager.resetToDefaults()

        setThemedContent {
            SettingsScreen(
                settingsManager = settingsManager,
                onBackToHome = {},
                initialSubScreen = SettingsSubScreen.COMPILER
            )
        }
        composeTestRule.waitForIdle()

        // Switch Java bytecode target to 17
        composeTestRule.onNodeWithTag("java_target_17").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("17", settingsManager.settings.value.javaTargetVersion)

        // Reset defaults programmatically and verify
        settingsManager.updateSettings {
            it.copy(
                autoOpenTerminalOnBuild = false,
                autoClearBuildLogsBeforeBuild = false,
                highlightCurrentLine = false,
                autoSaveOnExit = false
            )
        }
        assertFalse(settingsManager.settings.value.autoOpenTerminalOnBuild)
        assertFalse(settingsManager.settings.value.highlightCurrentLine)

        settingsManager.resetToDefaults()
        assertEquals("1.8", settingsManager.settings.value.javaTargetVersion)
        assertTrue(settingsManager.settings.value.autoOpenTerminalOnBuild)
        assertTrue(settingsManager.settings.value.autoClearBuildLogsBeforeBuild)
        assertTrue(settingsManager.settings.value.highlightCurrentLine)
        assertTrue(settingsManager.settings.value.autoSaveOnExit)
    }
}

package com.omnidroid.ide

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.BuildConfig
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.terminal.ConsoleViewModel
import com.omnidroid.ide.ui.TerminalConsoleSheet
import com.omnidroid.ide.ui.formatTerminalLine
import com.omnidroid.ide.ui.theme.AppAccentColor
import com.omnidroid.ide.ui.theme.AppThemeColors
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.LocalAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TerminalAndThemeUnificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createApp(): Application = ApplicationProvider.getApplicationContext()

    private val sampleProject = IdeProject(
        id = "proj_test_term",
        name = "DemoRust",
        packageName = "com.example.demorust",
        type = ProjectType.RUST_CLI
    )

    private val sampleFiles = listOf(
        IdeFile(
            id = "f1",
            projectId = "proj_test_term",
            name = "Cargo.toml",
            path = "Cargo.toml",
            content = "[package]\nname = \"demo\"\nversion = \"0.1.0\"\n"
        ),
        IdeFile(
            id = "f2",
            projectId = "proj_test_term",
            name = "main.rs",
            path = "src/main.rs",
            content = "fn main() {\n    println!(\"hello\");\n}\n",
            language = Language.RUST
        )
    )

    @Test
    fun terminalAliases_resolveProperlyAndKeepOriginalInHistory() {
        val vm = ConsoleViewModel(createApp())
        vm.switchProject(sampleProject.id, sampleProject.name)

        assertEquals("build", vm.resolveCommandAlias("b"))
        assertEquals("build --release", vm.resolveCommandAlias("br"))
        assertEquals("build --aab", vm.resolveCommandAlias("ba"))
        assertEquals("clean", vm.resolveCommandAlias("c"))
        assertEquals("clear", vm.resolveCommandAlias("cls"))
        assertEquals("lint", vm.resolveCommandAlias("l"))
        assertEquals("deps", vm.resolveCommandAlias("d"))
        assertEquals("sdk status", vm.resolveCommandAlias("s"))
        assertEquals("tree", vm.resolveCommandAlias("ls"))
        assertEquals("help", vm.resolveCommandAlias("h"))
        assertEquals("help", vm.resolveCommandAlias("?"))
        assertEquals("cargo check", vm.resolveCommandAlias("cc"))
        assertEquals("cargo test", vm.resolveCommandAlias("ct"))
        assertEquals("cargo build", vm.resolveCommandAlias("cb"))

        vm.executeCommand("h", sampleProject, sampleFiles, null)
        assertTrue(vm.terminalLines.value.any { it.contains("Shortcuts (Aliases)") })
        assertEquals(listOf("h"), vm.commandHistory.value)

        vm.executeCommand("ls", sampleProject, sampleFiles, null)
        assertTrue(vm.terminalLines.value.any { it.contains("Cargo.toml") })

        vm.executeCommand("ver", sampleProject, sampleFiles, null)
        assertTrue(vm.terminalLines.value.any { it.contains(BuildConfig.VERSION_NAME) })

        vm.executeCommand("whoami", sampleProject, sampleFiles, null)
        assertTrue(vm.terminalLines.value.any { it.contains("DemoRust") })

        vm.executeCommand("pwd", null, emptyList(), null)
        assertTrue(vm.terminalLines.value.any { it.contains("/workspace") })

        vm.executeCommand("cls", sampleProject, sampleFiles, null)
        assertEquals(listOf("OmniDroid Shell [Cleared]"), vm.terminalLines.value)
    }

    @Test
    fun terminalHistory_isIsolatedPerProjectAndCanBeCleared() {
        val vm = ConsoleViewModel(createApp())
        vm.switchProject("p1", "ProjectOne")
        vm.executeCommand("ver", sampleProject.copy(id = "p1", name = "ProjectOne"), emptyList(), null)
        assertEquals(listOf("ver"), vm.commandHistory.value)

        vm.switchProject("p2", "ProjectTwo")
        assertTrue(vm.commandHistory.value.isEmpty())
        vm.executeCommand("whoami", sampleProject.copy(id = "p2", name = "ProjectTwo"), emptyList(), null)
        assertEquals(listOf("whoami"), vm.commandHistory.value)

        vm.clearCommandHistory()
        assertTrue(vm.commandHistory.value.isEmpty())

        vm.switchProject("p1", "ProjectOne")
        assertEquals(listOf("ver"), vm.commandHistory.value)
    }

    @Test
    fun terminalSearchAndAutoScrollAndRustHighlightingWork() {
        val vm = ConsoleViewModel(createApp())
        assertTrue(vm.isTerminalAutoScroll.value)
        vm.toggleTerminalAutoScroll()
        assertFalse(vm.isTerminalAutoScroll.value)

        vm.setTerminalSearchQuery("Cargo")
        assertEquals("Cargo", vm.terminalSearchQuery.value)

        val rustErr = formatTerminalLine("error[E0308]: mismatched types in src/main.rs:12:5", "E0308")
        assertTrue(rustErr.spanStyles.any { it.item.color == Color(0xFFFF5252) })
        assertTrue(rustErr.spanStyles.any { it.item.background == Color(0xFFFFD54F) })

        val clickable = vm.parseClickableError("src/main.rs:42:9: error: expected `;`")
        assertNotNull(clickable)
        assertEquals("main.rs", clickable?.fileName)
        assertEquals(42, clickable?.line)
        assertEquals(9, clickable?.column)
    }

    @Test
    fun terminalConsoleSheet_exposesSearchHistoryCopyAndAccessibleTouchTargets() {
        val vm = ConsoleViewModel(createApp())
        vm.switchProject(sampleProject.id, sampleProject.name)
        vm.executeCommand("ver", sampleProject, sampleFiles, null)
        vm.executeCommand("ls", sampleProject, sampleFiles, null)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            TerminalConsoleSheet(
                viewModel = vm,
                currentProject = sampleProject,
                currentFiles = sampleFiles,
                diagnostics = emptyList(),
                buildOrchestrator = null,
                onNavigateToFileLine = { _, _ -> }
            )
        }
        composeTestRule.mainClock.advanceTimeBy(300)

        // Key toolbar buttons satisfy 48.dp touch target guideline
        fun SemanticsNodeInteraction.assertMinTouch(min: Dp = 48.dp) {
            val minPx = with(composeTestRule.density) { min.toPx() } - 1f
            val touch = fetchSemanticsNode().touchBoundsInRoot
            assertTrue("Expected touch height >= ${min.value}dp, got ${touch.height}px (min=${minPx}px)", touch.height >= minPx)
            assertTrue("Expected touch width >= ${min.value}dp, got ${touch.width}px (min=${minPx}px)", touch.width >= minPx)
        }
        composeTestRule.onNodeWithTag("terminal_search_toggle").assertIsDisplayed().assertMinTouch()
        composeTestRule.onNodeWithTag("terminal_history_button").assertIsDisplayed().assertMinTouch()
        composeTestRule.onNodeWithTag("copy_terminal_button").assertIsDisplayed().assertMinTouch()
        composeTestRule.onNodeWithTag("terminal_autoscroll_button").assertIsDisplayed().assertMinTouch()
        composeTestRule.onNodeWithTag("clear_terminal_button").assertIsDisplayed().assertMinTouch()
        composeTestRule.onNodeWithTag("terminal_send_button").assertIsDisplayed().assertMinTouch()

        // Toggle instant search bar and filter output
        composeTestRule.onNodeWithTag("terminal_search_toggle").performClick()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.onNodeWithTag("terminal_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("terminal_search_input").performTextInput("NO_MATCH_TOKEN_XYZ")
        composeTestRule.mainClock.advanceTimeBy(300)
        composeTestRule.onNodeWithText("لا توجد نتائج مطابقة").assertIsDisplayed()
        composeTestRule.onNodeWithTag("terminal_search_clear").performClick()
        composeTestRule.mainClock.advanceTimeBy(300)

        // Toggle command history panel and clear history
        composeTestRule.onNodeWithTag("terminal_history_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.onNodeWithTag("terminal_history_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("terminal_history_clear").performClick()
        composeTestRule.mainClock.advanceTimeBy(300)
        assertTrue(vm.commandHistory.value.isEmpty())
    }

    @Test
    fun accentContentToken_adaptsToDarkAndLightAccents() {
        var violetInk = Color.Unspecified
        var peachInk = Color.Unspecified

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppTheme provides AppThemeColors(
                    background = Color(0xFF0E0C0A),
                    surface = Color(0xFF171410),
                    cardBackground = Color(0xFF1E1914),
                    cardBorder = Color(0xFF332A20),
                    accent = AppAccentColor.VIOLET.color,
                    accentDark = AppAccentColor.VIOLET.darkColor,
                    accentContent = AppAccentColor.VIOLET.contentColor
                )
            ) {
                violetInk = IosColors.AccentContent
            }
            CompositionLocalProvider(
                LocalAppTheme provides AppThemeColors(
                    background = Color(0xFF0E0C0A),
                    surface = Color(0xFF171410),
                    cardBackground = Color(0xFF1E1914),
                    cardBorder = Color(0xFF332A20),
                    accent = AppAccentColor.PEACH.color,
                    accentDark = AppAccentColor.PEACH.darkColor,
                    accentContent = AppAccentColor.PEACH.contentColor
                )
            ) {
                peachInk = IosColors.AccentContent
            }
        }

        assertEquals(Color.White, violetInk)
        assertEquals(Color(0xFF1A1208), peachInk)
    }
}

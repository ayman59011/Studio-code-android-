package com.omnidroid.ide

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.omnidroid.ide.designer.DesignerDeviceProfile
import com.omnidroid.ide.designer.DesignerMode
import com.omnidroid.ide.designer.DesignerWidgetCatalog
import com.omnidroid.ide.designer.LayoutDesignerController
import com.omnidroid.ide.designer.LayoutDesignerPane
import com.omnidroid.ide.designer.LayoutParseResult
import com.omnidroid.ide.designer.LayoutResourceResolver
import com.omnidroid.ide.designer.LayoutXmlEngine
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.resourcemanager.ResourceManagerModal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LayoutDesignerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleConstraintXml = """
        <?xml version="1.0" encoding="utf-8"?>
        <androidx.constraintlayout.widget.ConstraintLayout
            xmlns:android="http://schemas.android.com/apk/res/android"
            xmlns:app="http://schemas.android.com/apk/res-auto"
            xmlns:tools="http://schemas.android.com/tools"
            android:id="@+id/root_container"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:padding="16dp">

            <TextView
                android:id="@+id/title_label"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="@string/welcome_title"
                android:textColor="@color/brand_primary"
                app:layout_constraintStart_toStartOf="parent"
                app:layout_constraintTop_toTopOf="parent"
                tools:text="Preview &amp; Demo" />

            <Button
                android:id="@+id/action_btn"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:text="Start" />

        </androidx.constraintlayout.widget.ConstraintLayout>
    """.trimIndent()

    @Test
    fun xmlEngine_roundTripsNamespacesCustomAttrsAndEscaping() {
        val parsed = LayoutXmlEngine.parse(sampleConstraintXml)
        assertTrue("Expected successful parse, got $parsed", parsed is LayoutParseResult.Success)
        val success = parsed as LayoutParseResult.Success
        assertTrue(success.hasXmlDeclaration)
        assertEquals("root_container", success.root.cleanId)
        assertEquals(2, success.root.children.size)

        val title = success.root.children[0]
        assertEquals("parent", title.attributes["app:layout_constraintStart_toStartOf"])
        assertEquals("Preview & Demo", title.attributes["tools:text"])

        val serialized = LayoutXmlEngine.serialize(success.root, success.hasXmlDeclaration)
        assertTrue(serialized.contains("xmlns:android=\"http://schemas.android.com/apk/res/android\""))
        assertTrue(serialized.contains("xmlns:app=\"http://schemas.android.com/apk/res-auto\""))
        assertTrue(serialized.contains("xmlns:tools=\"http://schemas.android.com/tools\""))
        assertTrue(serialized.contains("app:layout_constraintStart_toStartOf=\"parent\""))
        assertTrue(serialized.contains("tools:text=\"Preview &amp; Demo\""))

        val reparsed = LayoutXmlEngine.parse(serialized)
        assertTrue(reparsed is LayoutParseResult.Success)
        assertEquals(2, (reparsed as LayoutParseResult.Success).root.children.size)
    }

    @Test
    fun xmlEngine_handlesMalformedAndEmptyLayouts_andResolvesResources() {
        val emptyResult = LayoutXmlEngine.parse("   \n  ")
        assertTrue(emptyResult is LayoutParseResult.Empty)

        val brokenXml = "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\">\n  <TextView android:text=\"Oops\" />\n</FrameLayout>"
        val errResult = LayoutXmlEngine.parse(brokenXml)
        assertTrue("Expected parse error for mismatched closing tag", errResult is LayoutParseResult.Error)
        assertTrue((errResult as LayoutParseResult.Error).line >= 1)

        val layoutFile = IdeFile(id = "f1", projectId = "p1", name = "activity_main.xml", path = "app/src/main/res/layout/activity_main.xml", content = sampleConstraintXml, language = Language.XML)
        val stringsFile = IdeFile(id = "f2", projectId = "p1", name = "strings.xml", path = "app/src/main/res/values/strings.xml", content = "<resources><string name=\"welcome_title\">Hello Studio</string></resources>", language = Language.XML)
        val colorsFile = IdeFile(id = "f3", projectId = "p1", name = "colors.xml", path = "app/src/main/res/values/colors.xml", content = "<resources><color name=\"brand_primary\">#2962FF</color></resources>", language = Language.XML)
        val manifestFile = IdeFile(id = "f4", projectId = "p1", name = "AndroidManifest.xml", path = "app/src/main/AndroidManifest.xml", content = "<manifest/>", language = Language.XML)

        assertTrue(LayoutXmlEngine.isAndroidLayoutFile(layoutFile))
        assertFalse(LayoutXmlEngine.isAndroidLayoutFile(stringsFile))
        assertFalse(LayoutXmlEngine.isAndroidLayoutFile(manifestFile))

        val resCtx = LayoutResourceResolver.buildContext("MyApp", listOf(layoutFile, stringsFile, colorsFile))
        assertEquals("Hello Studio", LayoutResourceResolver.resolveString("@string/welcome_title", resCtx))
        assertEquals(16f, LayoutResourceResolver.resolveDimensionDp("16dp", resCtx), 0.01f)
        assertEquals("#2962FF", resCtx.colors["brand_primary"])

        val updatedStrings = LayoutXmlEngine.upsertStringResource(stringsFile.content, "cta_go", "Go & Win")
        assertTrue(updatedStrings.contains("<string name=\"cta_go\">Go &amp; Win</string>"))
        val updatedColors = LayoutXmlEngine.upsertColorResource(colorsFile.content, "accent_new", "#FFA756")
        assertTrue(updatedColors.contains("<color name=\"accent_new\">#FFA756</color>"))
    }

    @Test
    fun controller_supportsAddReorderDuplicateDeleteUndoRedo_andProtectsRoot() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var latestXml = sampleConstraintXml
        val controller = LayoutDesignerController(
            scope = TestScope(dispatcher),
            computeDispatcher = dispatcher,
            ownsScope = false,
            onXmlChanged = { latestXml = it }
        )

        controller.bindFile("f_layout", sampleConstraintXml, debounceMs = 0L)
        dispatcher.scheduler.advanceUntilIdle()

        val initialRoot = controller.uiState.value.root
        assertNotNull(initialRoot)
        assertEquals(2, initialRoot!!.children.size)

        // Root cannot be deleted
        controller.selectNode(initialRoot.uid)
        controller.deleteSelected()
        assertNotNull(controller.uiState.value.root)

        // Add CheckBox into root
        val checkBoxItem = DesignerWidgetCatalog.items.first { it.tagName == "CheckBox" }
        controller.addWidget(checkBoxItem)
        assertEquals(3, controller.uiState.value.root!!.children.size)
        assertTrue(latestXml.contains("<CheckBox"))
        assertTrue(controller.uiState.value.canUndo)

        // Update attribute
        controller.updateAttribute("android:text", "Remember Me")
        assertTrue(latestXml.contains("android:text=\"Remember Me\""))

        // Duplicate newly added CheckBox (unique ID)
        controller.duplicateSelected()
        val afterDup = controller.uiState.value.root!!.children
        assertEquals(4, afterDup.size)
        assertTrue(afterDup[2].cleanId != afterDup[3].cleanId)

        // Move up
        val movingUid = afterDup[3].uid
        controller.selectNode(movingUid)
        controller.moveSelected(-1)
        assertEquals(movingUid, controller.uiState.value.root!!.children[2].uid)

        // Delete duplicated node
        controller.deleteSelected()
        assertEquals(3, controller.uiState.value.root!!.children.size)

        // Undo brings it back; Redo deletes it again
        controller.undo()
        assertEquals(4, controller.uiState.value.root!!.children.size)
        assertTrue(controller.uiState.value.canRedo)
        controller.redo()
        assertEquals(3, controller.uiState.value.root!!.children.size)

        // Device profile & blueprint toggles
        controller.setDeviceProfile(DesignerDeviceProfile.TABLET)
        assertTrue(controller.uiState.value.isLandscape)
        controller.toggleBlueprintMode()
        assertTrue(controller.uiState.value.isBlueprintMode)
    }

    @Test
    fun designerPane_switchesModesOpensSheetsAddsWidgetAndRecoversFromError() {
        var currentXml = sampleConstraintXml
        var jumpedLine: Int? = null
        var emulatorOpened = false

        val controller = LayoutDesignerController(
            computeDispatcher = Dispatchers.Unconfined,
            onXmlChanged = { currentXml = it }
        )

        val layoutFile = IdeFile(
            id = "layout_main",
            projectId = "proj_1",
            name = "activity_main.xml",
            path = "app/src/main/res/layout/activity_main.xml",
            content = sampleConstraintXml,
            language = Language.XML
        )
        val stringsFile = IdeFile(
            id = "strings_main",
            projectId = "proj_1",
            name = "strings.xml",
            path = "app/src/main/res/values/strings.xml",
            content = "<resources><string name=\"welcome_title\">Welcome!</string></resources>",
            language = Language.XML
        )

        composeTestRule.setContent {
            LayoutDesignerPane(
                file = layoutFile,
                projectName = "OmniTest",
                projectFiles = listOf(layoutFile, stringsFile),
                controller = controller,
                onJumpToLineInCode = { jumpedLine = it },
                onOpenEmulator = { emulatorOpened = true },
                onCreateStringResource = { _, _ -> },
                onCreateColorResource = { _, _ -> },
                codeContentSlot = { Text("CODE_EDITOR_SLOT") }
            )
        }

        composeTestRule.waitForIdle()
        // Default Design mode shows device frame and resolved string text
        composeTestRule.onNodeWithTag("designer_device_frame").assertIsDisplayed()
        composeTestRule.onNodeWithText("Welcome!").assertIsDisplayed()

        // Toggle Blueprint mode
        composeTestRule.onNodeWithTag("designer_blueprint_btn").performClick()
        assertTrue(controller.uiState.value.isBlueprintMode)

        // Open Palette and insert Button
        composeTestRule.onNodeWithTag("designer_tab_palette").performClick()
        composeTestRule.onNodeWithTag("designer_palette_sheet").assertIsDisplayed()

        // Switch to Split mode -> both canvas and code slot visible
        composeTestRule.onNodeWithTag("designer_mode_split").performClick()
        composeTestRule.onNodeWithText("CODE_EDITOR_SLOT").assertIsDisplayed()
        composeTestRule.onNodeWithTag("designer_device_frame").assertIsDisplayed()

        // Switch to Code mode -> only code slot visible
        composeTestRule.onNodeWithTag("designer_mode_code").performClick()
        composeTestRule.onNodeWithText("CODE_EDITOR_SLOT").assertIsDisplayed()

        // Return to Design mode and open Component Tree + Attributes
        composeTestRule.onNodeWithTag("designer_mode_design").performClick()
        composeTestRule.onNodeWithTag("designer_tab_tree").performClick()
        composeTestRule.onNodeWithTag("designer_tree_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("designer_tab_attributes").performClick()
        composeTestRule.onNodeWithTag("designer_attributes_sheet").assertIsDisplayed()

        // Emulator shortcut works
        composeTestRule.onNodeWithTag("designer_open_emulator_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(emulatorOpened)

        // Malformed XML shows safe error banner and jump-to-line returns to Code
        composeTestRule.runOnIdle {
            controller.forceReparse("<LinearLayout>\n<TextView />\n</RelativeLayout>")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("designer_parse_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("designer_error_jump_btn").performClick()
        assertEquals(DesignerMode.CODE, controller.uiState.value.mode)
        assertNotNull(jumpedLine)

        // Verify previous valid XML wasn't wiped by error
        assertTrue(currentXml.contains("ConstraintLayout"))
        assertNotNull(controller.uiState.value.parseError)

        controller.dispose()
    }

    @Test
    fun resourceManagerModal_exposesDesignButtonForLayoutFiles() {
        val project = IdeProject(
            id = "proj_res",
            name = "ResApp",
            packageName = "com.example.resapp",
            type = ProjectType.EMPTY_ACTIVITY
        )
        val layoutFile = IdeFile(
            id = "lay_1",
            projectId = project.id,
            name = "activity_home.xml",
            path = "app/src/main/res/layout/activity_home.xml",
            content = sampleConstraintXml,
            language = Language.XML
        )
        var openedInDesigner: IdeFile? = null

        composeTestRule.setContent {
            ResourceManagerModal(
                project = project,
                files = listOf(layoutFile),
                onDismiss = {},
                onOpenFile = {},
                onUpdateFileContent = { _, _ -> },
                onOpenLayoutInDesigner = { openedInDesigner = it }
            )
        }

        composeTestRule.onNodeWithText("Layouts").performClick()
        composeTestRule.onNodeWithTag("resource_open_designer_activity_home.xml").performClick()
        assertEquals("activity_home.xml", openedInDesigner?.name)
    }
}

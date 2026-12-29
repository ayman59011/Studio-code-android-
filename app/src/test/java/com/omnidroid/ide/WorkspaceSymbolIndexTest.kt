package com.omnidroid.ide.editor

import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceSymbolIndexTest {

    @Test
    fun indexSymbols_extractsCrossFileKotlinJavaAndXmlResources() {
        val files = listOf(
            IdeFile(
                id = "main_kt",
                projectId = "p1",
                name = "MainActivity.kt",
                path = "app/src/main/java/com/demo/MainActivity.kt",
                content = "class MainActivity { val localOnly = 1 }",
                language = Language.KOTLIN
            ),
            IdeFile(
                id = "helper_java",
                projectId = "p1",
                name = "FormatHelper.java",
                path = "app/src/main/java/com/demo/FormatHelper.java",
                content = "public class FormatHelper { public static String formatTitle(String s) { return s; } }",
                language = Language.JAVA
            ),
            IdeFile(
                id = "layout_xml",
                projectId = "p1",
                name = "activity_main.xml",
                path = "app/src/main/res/layout/activity_main.xml",
                content = "<LinearLayout><TextView android:id=\"@+id/titleLabel\" /></LinearLayout>",
                language = Language.XML
            ),
            IdeFile(
                id = "strings_xml",
                projectId = "p1",
                name = "strings.xml",
                path = "app/src/main/res/values/strings.xml",
                content = "<resources><string name=\"welcome_msg\">Hi</string><color name=\"brand_blue\">#2196F3</color></resources>",
                language = Language.XML
            ),
            IdeFile(
                id = "binary_jar",
                projectId = "p1",
                name = "lib.jar",
                path = "app/libs/lib.jar",
                content = "class ShouldIgnoreBinary {}",
                language = Language.OTHER
            )
        )

        val ktWorkspace = WorkspaceSymbolIndex.indexSymbols(files, Language.KOTLIN, excludeFileId = "main_kt")
        assertFalse(ktWorkspace.any { it.label == "localOnly" })
        assertFalse(ktWorkspace.any { it.label == "ShouldIgnoreBinary" })
        assertTrue(ktWorkspace.any { it.label == "FormatHelper" })
        assertTrue(ktWorkspace.any { it.label == "R.layout.activity_main" })
        assertTrue(ktWorkspace.any { it.label == "R.id.titleLabel" })
        assertTrue(ktWorkspace.any { it.label == "R.string.welcome_msg" })
        assertTrue(ktWorkspace.any { it.label == "R.color.brand_blue" })

        val xmlWorkspace = WorkspaceSymbolIndex.indexSymbols(files, Language.XML)
        assertTrue(xmlWorkspace.any { it.label == "@id/titleLabel" })
        assertTrue(xmlWorkspace.any { it.label == "@string/welcome_msg" })
        assertTrue(xmlWorkspace.any { it.label == "@color/brand_blue" })
        assertTrue(xmlWorkspace.any { it.label == "@layout/activity_main" })
    }

    @Test
    fun getSuggestions_ranksLocalAboveWorkspaceAboveBuiltin() {
        val code = "val rememberLocal = 1\nval x = remember"
        val workspace = listOf(
            CodeCompletionItem("rememberWorkspace", "rememberWorkspace", "from Repo.kt", CompletionItemKind.FUNCTION)
        )
        val suggestions = CodeCompletionEngine.getSuggestions(code, code.length, Language.KOTLIN, workspace)
        assertTrue(suggestions.size >= 2)
        assertEquals("rememberLocal", suggestions[0].label)
        assertEquals("rememberWorkspace", suggestions[1].label)
    }

    @Test
    fun applyAutoPair_handlesBracketsQuotesAndEdgeCases() {
        val paren = EditorSmartEditing.applyAutoPair("fun test", 8, '(')
        assertEquals("fun test()" to 9, paren)

        val quote = EditorSmartEditing.applyAutoPair("val s = ", 8, '"')
        assertEquals("val s = \"\"" to 9, quote)

        // Do not auto-pair apostrophe after identifier character
        assertNull(EditorSmartEditing.applyAutoPair("don", 3, '\''))

        // Do not duplicate closing quote when cursor is right before one
        assertNull(EditorSmartEditing.applyAutoPair("\"\"", 1, '"'))
    }

    @Test
    fun applySmartNewline_preservesAndExpandsIndentation() {
        val split = EditorSmartEditing.applySmartNewline("    fun a() {}", 13)
        assertEquals("    fun a() {\n        \n    }" to 22, split)

        val open = EditorSmartEditing.applySmartNewline("  if (ok) {", 11)
        assertEquals("  if (ok) {\n      " to 18, open)

        val plain = EditorSmartEditing.applySmartNewline("    val x = 1", 13)
        assertEquals("    val x = 1\n    " to 18, plain)
    }

    @Test
    fun editorViewStateStore_persistsAndEvictsOldest() {
        EditorViewStateStore.clear()
        EditorViewStateStore.put("fileA", EditorViewStateStore.State(cursorIndex = 42, verticalScroll = 120))
        val loaded = EditorViewStateStore.get("fileA")
        assertNotNull(loaded)
        assertEquals(42, loaded!!.cursorIndex)
        assertEquals(120, loaded.verticalScroll)

        repeat(70) { i ->
            EditorViewStateStore.put("f_$i", EditorViewStateStore.State(cursorIndex = i))
        }
        assertNull(EditorViewStateStore.get("fileA"))
        assertNotNull(EditorViewStateStore.get("f_69"))
    }
}

package com.omnidroid.ide.editor

import com.omnidroid.ide.model.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeCompletionEngineTest {

    @Test
    fun dartSuggestions_includeFlutterWidgetsAndDocumentSymbols() {
        val code = """
            class ProfileCard extends StatelessWidget {
              final String userName = "Ali";
              void refreshData() {}
              Widget build(BuildContext context) {
                return Scaff
              }
            }
        """.trimIndent()

        val cursor = code.indexOf("Scaff") + "Scaff".length
        val suggestions = CodeCompletionEngine.getSuggestions(code, cursor, Language.DART)
        assertTrue(suggestions.any { it.label.startsWith("Scaffold") })

        val docSymbols = CodeCompletionEngine.extractDocumentSymbols(code, Language.DART)
        assertTrue(docSymbols.any { it.label == "ProfileCard" && it.kind == CompletionItemKind.CLASS })
        assertTrue(docSymbols.any { it.label == "userName" && it.kind == CompletionItemKind.VARIABLE })
        assertTrue(docSymbols.any { it.label.startsWith("refreshData") && it.kind == CompletionItemKind.FUNCTION })
    }

    @Test
    fun xmlPrefixAndSuggestions_supportTagsAttributesAndResources() {
        val xml = """
            <LinearLayout>
                <string name="app_title">Hello</string>
                <TextView android:id="@+id/titleView" android:lay
            </LinearLayout>
        """.trimIndent()

        val (start, prefix) = CodeCompletionEngine.computePrefixRange("    <TextView", Language.XML)
        assertEquals(4, start)
        assertEquals("<TextView", prefix)

        val (resStart, resPrefix) = CodeCompletionEngine.computePrefixRange("android:text=\"@str", Language.XML)
        assertEquals("@str", resPrefix)
        assertEquals("android:text=\"".length, resStart)

        val cursor = xml.indexOf("android:lay") + "android:lay".length
        val suggestions = CodeCompletionEngine.getSuggestions(xml, cursor, Language.XML)
        assertTrue(suggestions.any { it.label.startsWith("android:layout_width") })

        val docSymbols = CodeCompletionEngine.extractDocumentSymbols(xml, Language.XML)
        assertTrue(docSymbols.any { it.label == "@+id/titleView" })
        assertTrue(docSymbols.any { it.label == "@string/app_title" })
    }

    @Test
    fun rustSuggestions_supportMacrosAttributesAndLocalSymbols() {
        val code = """
            pub struct Counter { value: i32 }
            pub fn increment(c: &mut Counter) {
                let next_val = c.value + 1;
                printl
            }
        """.trimIndent()

        val cursor = code.indexOf("printl") + "printl".length
        val suggestions = CodeCompletionEngine.getSuggestions(code, cursor, Language.RUST)
        assertTrue(suggestions.any { it.label.startsWith("println!") })

        val (_, attrPrefix) = CodeCompletionEngine.computePrefixRange("#[der", Language.RUST)
        assertEquals("#[der", attrPrefix)

        val symbols = CodeCompletionEngine.extractDocumentSymbols(code, Language.RUST)
        assertTrue(symbols.any { it.label == "Counter" })
        assertTrue(symbols.any { it.label == "next_val" })
        assertTrue(symbols.any { it.label.startsWith("fn increment") })
    }

    @Test
    fun kotlinAndJavaSuggestions_prioritizeExactPrefixAndLocalSymbols() {
        val ktCode = """
            // val ignoredComment = 1
            val myCounter = 0
            fun myHelper(x: Int) {}
            val a = my
        """.trimIndent()
        val ktCursor = ktCode.length
        val ktItems = CodeCompletionEngine.getSuggestions(ktCode, ktCursor, Language.KOTLIN)
        assertTrue(ktItems.isNotEmpty())
        assertTrue(ktItems.first().label.startsWith("my"))
        assertFalse(ktItems.any { it.label == "ignoredComment" })

        val javaCode = "public class Demo { void test() { findV } }"
        val javaCursor = javaCode.indexOf("findV") + "findV".length
        val javaItems = CodeCompletionEngine.getSuggestions(javaCode, javaCursor, Language.JAVA)
        assertTrue(javaItems.any { it.label.startsWith("findViewById") })
    }

    @Test
    fun gradleAndJsonSuggestions_areAvailable() {
        val gradleItems = CodeCompletionEngine.getSuggestions("imple", 5, Language.GRADLE_KTS)
        assertTrue(gradleItems.any { it.label.startsWith("implementation") })

        val jsonItems = CodeCompletionEngine.getSuggestions("ver", 3, Language.JSON)
        assertTrue(jsonItems.any { it.label.contains("version") })
    }

    @Test
    fun resolveSnippet_stripsPlaceholdersAndPlacesCursorAtFirstPlaceholder() {
        val (clean, offset) = CodeCompletionEngine.resolveSnippet("Text(text = \"\$1\")")
        assertEquals("Text(text = \"\")", clean)
        assertEquals("Text(text = \"".length, offset)

        val (rustClean, rustOffset) = CodeCompletionEngine.resolveSnippet("pub fn \$1() -> \$2 {\n    \$3\n}")
        assertFalse(rustClean.contains("\$1"))
        assertFalse(rustClean.contains("\$2"))
        assertFalse(rustClean.contains("\$3"))
        assertEquals("pub fn ".length, rustOffset)
    }

    @Test
    fun getSuggestions_clampsOutOfBoundsCursorSafely() {
        val items = CodeCompletionEngine.getSuggestions("val x = 1", 999, Language.KOTLIN)
        assertTrue(items.isNotEmpty())
        val zeroItems = CodeCompletionEngine.getSuggestions("val x = 1", -5, Language.KOTLIN)
        assertTrue(zeroItems.isNotEmpty())
    }
}

package com.example

import com.omnidroid.ide.compiler.AAPT2Wrapper
import com.omnidroid.ide.compiler.D8R8Dexer
import com.omnidroid.ide.dependencies.LibraryManager
import com.omnidroid.ide.editor.DiagnosticsLinter
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.templates.TemplateManager
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun testTemplateManagerCreatesComposeFiles() {
    val (project, files) = TemplateManager.createProject("TestApp", "com.example.test", "compose")
    assertEquals("TestApp", project.name)
    assertTrue(files.any { it.name == "MainActivity.kt" })
    assertTrue(files.any { it.name == "AndroidManifest.xml" })
  }

  @Test
  fun testTemplateManagerCreatesLibgdxFiles() {
    val (project, files) = TemplateManager.createProject("MyGame", "com.example.game", "libgdx")
    assertEquals("MyGame", project.name)
    assertTrue(files.any { it.name == "MyGdxGame.java" })
    assertTrue(files.any { it.name == "AndroidManifest.xml" })
  }

  @Test
  fun testAllElevenTemplatesGenerateFiles() {
    val templateIds = listOf(
      "empty", "androidx", "viewbinding", "compose", "admob",
      "splash", "game", "libgdx", "library", "java_app", "java_lib"
    )
    for (tid in templateIds) {
      val (project, files) = TemplateManager.createProject("App_$tid", "com.test.$tid", tid)
      assertTrue("Files for $tid should not be empty", files.isNotEmpty())
    }
  }

  @Test
  fun testAapt2WrapperParsesStrings() {
    val (project, files) = TemplateManager.createProject("TestApp", "com.example.test", "compose")
    val aaptResult = AAPT2Wrapper.compileAndLinkResources(files, project.packageName)
    assertTrue(aaptResult.success)
    assertTrue(aaptResult.generatedRJava.contains("public static final class string"))
  }

  @Test
  fun testD8R8DexerProducesValidDex() {
    val (project, files) = TemplateManager.createProject("TestApp", "com.example.test", "compose")
    val dexResult = D8R8Dexer.compileToDex(files, false, BuildType.DEBUG_APK)
    assertTrue(dexResult.success)
    assertTrue(dexResult.dexBytes.size > 112)
    // Check DEX magic 'dex\n035\0'
    assertEquals(0x64.toByte(), dexResult.dexBytes[0])
    assertEquals(0x65.toByte(), dexResult.dexBytes[1])
    assertEquals(0x78.toByte(), dexResult.dexBytes[2])
  }

  @Test
  fun testDiagnosticsLinterDetectsUnclosedBracket() {
    val code = "fun main() { val x = 1"
    val diagnostics = DiagnosticsLinter.lint(code, Language.KOTLIN)
    assertTrue(diagnostics.any { it.message.contains("Unclosed bracket") })
  }

  @Test
  fun testDiagnosticsLinterPassesCleanCode() {
    val code = "fun main() { val x = 1 }"
    val diagnostics = DiagnosticsLinter.lint(code, Language.KOTLIN)
    assertTrue(diagnostics.isEmpty())
  }

  @Test
  fun testDiagnosticsLinterDetectsUnmatchedClosingBracket() {
    val code = "fun main() { val x = 1 } }"
    val diagnostics = DiagnosticsLinter.lint(code, Language.KOTLIN)
    assertTrue(diagnostics.any { it.message.contains("Unmatched closing bracket") })
  }

  @Test
  fun testLibraryManagerSearch() {
    val results = LibraryManager.searchLibraries("compose")
    assertTrue(results.isNotEmpty())
  }

  @Test
  fun testUserSettingsDefaults() {
    val settings = com.omnidroid.ide.data.UserSettings()
    assertTrue(settings.autoInstallApk)
    assertEquals(14, settings.editorFontSize)
    assertTrue(settings.kotlinErrorHighlighting)
  }

  @Test
  fun testAppFontFamilyHasAllFonts() {
    val fonts = com.omnidroid.ide.ui.theme.AppFontFamily.values()
    assertTrue(fonts.size >= 16)
    assertTrue(fonts.any { it.key == "BANGERS" })
    assertTrue(fonts.any { it.key == "PERMANENT_MARKER" })
    assertTrue(fonts.any { it.key == "LALEZAR" })
    assertTrue(fonts.any { it.key == "RUBIK_GLITCH" })
  }

  @Test
  fun testCustomHexColorParsing() {
    val color = com.omnidroid.ide.ui.theme.parseHexColor("#FF0055", androidx.compose.ui.graphics.Color.Black)
    assertNotEquals(androidx.compose.ui.graphics.Color.Black, color)
    val fallback = com.omnidroid.ide.ui.theme.parseHexColor("invalid", androidx.compose.ui.graphics.Color.Cyan)
    assertEquals(androidx.compose.ui.graphics.Color.Cyan, fallback)
  }

  @Test
  fun testSdkVersionOptionFormatSize() {
    val optMb = com.omnidroid.ide.sdk.SdkVersionOption("v1", "http://x", 75_400_000L)
    assertEquals("75.4 MB", optMb.formatSize())
    val optGb = com.omnidroid.ide.sdk.SdkVersionOption("v2", "http://x", 1_180_000_000L)
    assertEquals("1.18 GB", optGb.formatSize())
  }
}

package com.omnidroid.ide

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.omnidroid.ide.compiler.BuildDirManager
import com.omnidroid.ide.compiler.ProjectCompatibilityValidator
import com.omnidroid.ide.editor.EditorTheme
import com.omnidroid.ide.editor.SyntaxHighlighter
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.sdk.SdkPackageManager
import com.omnidroid.ide.templates.ProjectTemplatesViewModel
import com.omnidroid.ide.templates.TemplateManager
import com.omnidroid.ide.ui.IDEViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import java.io.File

@RunWith(RobolectricTestRunner::class)
class UiAndTemplateIntegrityTest {

    @Test
    fun all20BuiltInTemplates_embedCustomNameAndPackage_andPassCompatibilityValidation() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)
        val sdkIndex = SdkPackageManager.getInstance(context).buildSdkToolchainIndex()

        val customAppName = "ShopPulse"
        val customPkg = "com.acme.shoppulse"
        val customPkgSlashes = customPkg.replace('.', '/')

        val templatesViewModel = ProjectTemplatesViewModel()
        assertEquals(20, templatesViewModel.allTemplates.size)

        val allFailures = mutableListOf<String>()

        for (tpl in templatesViewModel.allTemplates) {
            val languages = templatesViewModel.supportedLanguages(tpl)
            assertTrue("Template ${tpl.id} must have at least one supported language", languages.isNotEmpty())

            for (lang in languages) {
                val (project, files) = TemplateManager.createProject(
                    name = customAppName,
                    packageName = customPkg,
                    templateId = tpl.id,
                    language = lang,
                    minSdk = tpl.minSdk,
                    targetSdk = 36
                )

                assertEquals(customAppName, project.name)
                assertEquals(customPkg, project.packageName)

                // No leftover template placeholder tokens in text files
                files.filter { !it.name.endsWith(".jar") && !it.name.endsWith(".aar") && !it.name.endsWith(".so") && !it.name.endsWith(".png") }
                    .forEach { file ->
                        if (file.content.contains("\$packagename")) {
                            allFailures.add("${tpl.id}($lang)/${file.path}: unresolved \$packagename")
                        }
                        if (file.content.contains("\$appname")) {
                            allFailures.add("${tpl.id}($lang)/${file.path}: unresolved \$appname")
                        }
                    }

                if (tpl.id !in listOf("java_app", "java_lib", "rust_cli", "rust_lib")) {
                    val manifest = files.find { it.name == "AndroidManifest.xml" }
                    assertNotNull("Expected AndroidManifest.xml in ${tpl.id}($lang)", manifest)
                    if (!manifest!!.content.contains("package=\"$customPkg\"")) {
                        allFailures.add("${tpl.id}($lang): Manifest package mismatch")
                    }
                }

                if (tpl.id.startsWith("rust")) {
                    val cargoToml = files.find { it.name == "Cargo.toml" }
                    if (cargoToml == null) {
                        allFailures.add("${tpl.id}($lang): Missing Cargo.toml")
                    } else if (!cargoToml.content.contains(customAppName.lowercase())) {
                        allFailures.add("${tpl.id}($lang): Cargo.toml missing crate name for $customAppName")
                    }
                    val rustSources = files.filter { it.language == Language.RUST }
                    if (rustSources.isEmpty()) {
                        allFailures.add("${tpl.id}($lang): no Rust source files generated")
                    }
                    if (tpl.id == "rust_android") {
                        val ktFiles = files.filter { it.language == Language.KOTLIN }
                        if (ktFiles.isEmpty() || !ktFiles.all { it.path.contains(customPkgSlashes) && it.content.contains("package $customPkg") }) {
                            allFailures.add("${tpl.id}($lang): Kotlin JNI host activity missing $customPkg")
                        }
                    }
                }

                if (lang == "Kotlin" || lang == "Java") {
                    val codeFiles = files.filter { it.language == Language.KOTLIN || it.language == Language.JAVA }
                    if (codeFiles.isEmpty()) {
                        allFailures.add("${tpl.id}($lang): no code files generated")
                    }
                    if (!codeFiles.all { it.path.contains(customPkgSlashes) }) {
                        allFailures.add("${tpl.id}($lang): code files not under $customPkgSlashes")
                    }
                    if (!codeFiles.all { it.content.contains("package $customPkg") }) {
                        allFailures.add("${tpl.id}($lang): code files missing package $customPkg")
                    }
                }

                val report = ProjectCompatibilityValidator.validateProject(project, files, sdkIndex)
                val errors = report.diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }
                errors.forEach { err ->
                    allFailures.add("${tpl.id}($lang) -> ${err.file}:${err.line}: ${err.message}")
                }
            }
        }

        assertEquals("Template compatibility failures:\n${allFailures.joinToString("\n")}", 0, allFailures.size)
    }

    @Test
    fun projectTemplatesViewModel_filtersLanguages_andEnforcesManualEmptyInputs() {
        val vm = ProjectTemplatesViewModel()

        // Step 2 inputs must start blank and never prefill or overwrite packageName automatically
        assertEquals("", vm.appName.value)
        assertEquals("", vm.packageName.value)
        vm.setAppName("MyAwesomeApp")
        assertEquals("", vm.packageName.value)

        // Language filtering per template
        val composeTpl = vm.allTemplates.first { it.id == "compose" }
        assertEquals(listOf("Kotlin"), vm.supportedLanguages(composeTpl))

        val bottomNavTpl = vm.allTemplates.first { it.id == "bottom_nav" }
        assertEquals(listOf("Kotlin", "Java"), vm.supportedLanguages(bottomNavTpl))

        val navDrawerTpl = vm.allTemplates.first { it.id == "nav_drawer" }
        assertEquals(listOf("Kotlin", "Java"), vm.supportedLanguages(navDrawerTpl))

        val libgdxTpl = vm.allTemplates.first { it.id == "libgdx" }
        assertEquals(listOf("Java"), vm.supportedLanguages(libgdxTpl))

        val flutterTpl = vm.allTemplates.first { it.id == "flutter" }
        assertEquals(listOf("Dart"), vm.supportedLanguages(flutterTpl))

        val emptyTpl = vm.allTemplates.first { it.id == "empty" }
        assertEquals(listOf("Kotlin", "Java"), vm.supportedLanguages(emptyTpl))

        vm.selectTemplate(composeTpl)
        assertEquals("Kotlin", vm.language.value)
        vm.selectTemplate(libgdxTpl)
        assertEquals("Java", vm.language.value)
        vm.selectTemplate(flutterTpl)
        assertEquals("Dart", vm.language.value)

        // Validation rules
        assertNotNull(ProjectTemplatesViewModel.validateAppName(""))
        assertNotNull(ProjectTemplatesViewModel.validateAppName("A"))
        assertNull(ProjectTemplatesViewModel.validateAppName("ShopPulse"))

        assertNotNull(ProjectTemplatesViewModel.validatePackageName(""))
        assertNotNull(ProjectTemplatesViewModel.validatePackageName("invalid"))
        assertNotNull(ProjectTemplatesViewModel.validatePackageName("com.123bad.app"))
        assertNotNull(ProjectTemplatesViewModel.validatePackageName("com.class.app"))
        assertNull(ProjectTemplatesViewModel.validatePackageName("com.acme.shop_pulse"))
    }

    @Test
    fun ideViewModel_resolveNewFileTarget_computesCanonicalPathAndSubpackages() {
        val (ktPath, ktPkg) = IDEViewModel.resolveNewFileTarget(
            projectPackage = "com.acme.shop",
            fileName = "UserRepo.kt",
            requestedPath = "app/src/main/java"
        )
        assertEquals("app/src/main/java/com/acme/shop/UserRepo.kt", ktPath)
        assertEquals("com.acme.shop", ktPkg)

        val (subPath, subPkg) = IDEViewModel.resolveNewFileTarget(
            projectPackage = "com.acme.shop",
            fileName = "NetworkClient.java",
            requestedPath = "app/src/main/java/com/acme/shop/data/remote"
        )
        assertEquals("app/src/main/java/com/acme/shop/data/remote/NetworkClient.java", subPath)
        assertEquals("com.acme.shop.data.remote", subPkg)

        val (rootPath, rootPkg) = IDEViewModel.resolveNewFileTarget(
            projectPackage = "com.acme.shop",
            fileName = "Helper.kt",
            requestedPath = ""
        )
        assertEquals("app/src/main/java/com/acme/shop/Helper.kt", rootPath)
        assertEquals("com.acme.shop", rootPkg)
    }

    @Test
    fun ideViewModel_projectSwitchIsolatesFiles_andInjectsPackageIntoNewAndUploadedFiles() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = IDEViewModel(app)

        val (projA, filesA) = TemplateManager.createProject("FirstApp", "com.first.app", "viewbinding", "Kotlin")
        val (projB, filesB) = TemplateManager.createProject("SecondApp", "com.second.app", "androidx", "Kotlin")

        vm.createAndSaveProject(projA, filesA)
        awaitCondition {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.currentProject.value?.id == projA.id && vm.currentFiles.value.size == filesA.size
        }

        vm.createAndSaveProject(projB, filesB)
        awaitCondition {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.currentProject.value?.id == projB.id &&
                vm.currentFiles.value.size == filesB.size &&
                vm.currentFiles.value.none { it.projectId == projA.id }
        }

        val manifestB = vm.currentFiles.value.first { it.name == "AndroidManifest.xml" }
        assertTrue(manifestB.content.contains("package=\"com.second.app\""))
        assertFalse(manifestB.content.contains("com.first.app"))

        // Workspace staging directory clean sync check
        val dirManager = BuildDirManager(app)
        val dirsA = dirManager.prepareBuildDirectories(projA, BuildType.DEBUG_APK, cleanIntermediates = true)
        dirManager.syncSourcesToWorkspace(dirsA, filesA)
        val staleFile = File(dirsA.srcStagingDir, "app/src/main/java/StaleGhost.kt").apply {
            parentFile?.mkdirs()
            writeText("package ghost")
        }
        assertTrue(staleFile.exists())
        dirManager.syncSourcesToWorkspace(dirsA, filesA)
        assertFalse("Stale file in srcStagingDir must be purged on workspace sync", staleFile.exists())

        // Create file inside root source folder -> gets package declaration automatically
        val beforeCount = vm.currentFiles.value.size
        vm.createFile("OrderViewModel.kt", "app/src/main/java")
        awaitCondition {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.currentFiles.value.size == beforeCount + 1
        }
        val created = vm.currentFiles.value.first { it.name == "OrderViewModel.kt" }
        assertEquals("app/src/main/java/com/second/app/OrderViewModel.kt", created.path)
        assertTrue(created.content.startsWith("package com.second.app\n"))

        // Upload Java file without package header -> auto-prepends project package
        vm.uploadFile("app/src/main/java", "LegacyHelper.java", "public class LegacyHelper {}")
        awaitCondition {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.currentFiles.value.size == beforeCount + 2
        }
        val uploaded = vm.currentFiles.value.first { it.name == "LegacyHelper.java" }
        assertEquals("app/src/main/java/com/second/app/LegacyHelper.java", uploaded.path)
        assertTrue(uploaded.content.startsWith("package com.second.app;\n"))
    }

    @Test
    fun syntaxHighlighter_cachesRepeatedHighlights_andInvalidatesOnThemeChange() {
        val sample = """
            package com.example.demo
            import android.os.Bundle
            class Demo {
                fun greet(): String = "Hello"
            }
        """.trimIndent()

        val first = SyntaxHighlighter.highlight(sample, Language.KOTLIN, EditorTheme.AmoledStudio)
        val second = SyntaxHighlighter.highlight(sample, Language.KOTLIN, EditorTheme.AmoledStudio)
        assertSame("Identical cached highlight call should return cached AnnotatedString", first, second)
        assertEquals(sample, first.text)

        val dracula = SyntaxHighlighter.highlight(sample, Language.KOTLIN, EditorTheme.Dracula)
        assertEquals(sample, dracula.text)
        assertTrue(dracula.spanStyles.isNotEmpty())
        assertFalse(first === dracula)
    }

    private suspend fun awaitCondition(timeoutMs: Long = 5000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(25L)
        }
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
    }
}

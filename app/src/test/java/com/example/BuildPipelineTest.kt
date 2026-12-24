package com.example

import androidx.test.core.app.ApplicationProvider
import com.omnidroid.ide.SdkTestFixture
import com.omnidroid.ide.compiler.*
import com.omnidroid.ide.model.BuildStatus
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.templates.TemplateManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
class BuildPipelineTest {

    @Test
    fun testBuildDirManagerCreatesFullArchitecture() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val manager = BuildDirManager(context)
        val (project, files) = TemplateManager.createProject("ArchApp", "com.test.arch", "compose")

        val dirs = manager.prepareBuildDirectories(project, BuildType.DEBUG_APK, cleanIntermediates = true)
        assertTrue(dirs.intermediatesDir.exists())
        assertTrue(dirs.generatedDir.exists())
        assertTrue(dirs.apkDebugDir.exists())
        assertTrue(dirs.tmpDir.exists())
        assertTrue(dirs.tmpDexWorkDir.exists())

        val synced = manager.syncSourcesToWorkspace(dirs, files)
        assertTrue(synced > 0)
        assertTrue(dirs.srcStagingDir.exists())
    }

    @Test
    fun testToolchainManagerEnforcesReadOnlyPermissions() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val toolchainManager = ToolchainManager(context)
        val env = toolchainManager.prepareToolchainEnvironment(requireAndroidBootClasspath = true)

        assertTrue("Expected real SDK JAR artifacts", env.artifacts.isNotEmpty())
        assertNotNull("Expected android.jar bootclasspath", env.androidBootClasspathJar)
        env.artifacts.forEach { artifact ->
            assertTrue("${artifact.name} must exist", artifact.file.exists())
            assertTrue("${artifact.name} must be strictly read-only (mode 0444)", toolchainManager.isStrictlyReadOnly(artifact.file))
            assertTrue(artifact.isReadOnly)
        }
    }

    @Test
    fun testPluginLoaderLoadsComposePluginAndRegistrarContract() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val toolchainManager = ToolchainManager(context)
        val env = toolchainManager.prepareToolchainEnvironment(requireAndroidBootClasspath = true)
        val pluginLoader = PluginLoader(toolchainManager)

        pluginLoader.loadCompilerPlugins(env, enableComposePlugin = true).use { pluginCtx ->
            assertTrue("Compose registrar should load from kotlin-compose-compiler-plugin JAR", pluginCtx.composeIrEnabled)
            assertTrue(pluginCtx.registeredPlugins.any { it.id == "androidx.compose.compiler" })
            val loadedBase = pluginCtx.classLoader.loadClass("org.jetbrains.kotlin.compiler.plugin.AbstractCliPluginRegistrar")
            assertNotNull(loadedBase)
        }
    }

    @Test
    fun testEndToEndBuildManagerProducesValidApkInOutputsDebug() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val buildManager = BuildManager(context)
        val (project, files) = SdkTestFixture.createCleanJavaAndroidProject("com.omnidroid.demo", "JavaDemo")

        val emittedLogs = mutableListOf<String>()
        val artifact = buildManager.runBuild(
            project = project,
            files = files,
            buildType = BuildType.DEBUG_APK,
            onLogEmitted = { emittedLogs.add(it) }
        )

        assertNotNull("Expected verified BuildArtifact: ${buildManager.buildState.value.errorMessage}", artifact)
        assertEquals(BuildStatus.SUCCESS, buildManager.buildState.value.status)

        val verification = buildManager.buildState.value.verificationSummary
        assertNotNull("Verification summary must be attached on success", verification)
        assertTrue(verification!!.isVerified)
        assertTrue(verification.isInstallableApk)
        assertTrue(verification.signatureVerified)
        assertTrue(verification.dexClassCount >= 1)

        val apkFile = File(artifact!!.filePath)
        assertTrue("APK must exist in build/outputs/apk/debug/", apkFile.exists())
        assertTrue(apkFile.absolutePath.contains("build/outputs/apk/debug"))

        // Verify Binary Manifest, DEX, ARSC, and real apksig v1/v2/v3 Signature inside generated APK
        ZipFile(apkFile).use { zip ->
            assertNotNull(zip.getEntry("AndroidManifest.xml"))
            assertNotNull(zip.getEntry("classes.dex"))
            assertNotNull(zip.getEntry("resources.arsc"))
            assertNotNull(zip.getEntry("META-INF/MANIFEST.MF"))
            val entryNames = zip.entries().asSequence().map { it.name }.toList()
            assertTrue("Expected META-INF/*.SF signature file", entryNames.any { it.startsWith("META-INF/") && it.endsWith(".SF") })
            assertTrue("Expected META-INF/*.RSA certificate file", entryNames.any { it.startsWith("META-INF/") && (it.endsWith(".RSA") || it.endsWith(".DSA") || it.endsWith(".EC")) })
        }

        // Verify intermediate & generated files exist
        val buildRoot = buildManager.buildDirManager.getBuildRootDir(project)
        assertTrue(File(buildRoot, "intermediates/compiled_classes/debug/classes.jar").exists())
        assertTrue(File(buildRoot, "intermediates/dex/debug/classes.dex").exists())
        assertTrue(File(buildRoot, "outputs/apk/debug/output-metadata.json").exists())
        assertTrue(File(buildRoot, "outputs/logs/build-log.txt").exists())
    }

    @Test
    fun testBuildManagerLogsRedErrorWithPathOnSyntaxFailure() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val buildManager = BuildManager(context)
        val (project, files) = SdkTestFixture.createCleanJavaAndroidProject("com.omnidroid.broken", "BrokenApp")

        val brokenFiles = files.map { f ->
            if (f.name == "MainActivity.java") {
                f.copy(
                    content = """
                    package com.omnidroid.broken;
                    import android.app.Activity;
                    public class MainActivity extends Activity {
                        public void broken() { int x = "wrong_type"; }
                    }
                    """.trimIndent()
                )
            } else {
                f
            }
        }

        val logs = mutableListOf<String>()
        val artifact = buildManager.runBuild(
            project = project,
            files = brokenFiles,
            buildType = BuildType.DEBUG_APK,
            onLogEmitted = { logs.add(it) }
        )

        assertNull(artifact)
        assertEquals(BuildStatus.FAILED, buildManager.buildState.value.status)
        assertNull("Verification summary must remain null when build fails", buildManager.buildState.value.verificationSummary)
        assertTrue(
            "Expected structured diagnostic pointing to MainActivity.java",
            buildManager.buildState.value.diagnostics.any { it.file.contains("MainActivity.java") }
        )
        assertTrue(logs.any { it.contains("MainActivity.java") && (it.contains("[ERROR]") || it.contains("[ecj]")) })
        assertTrue(logs.any { it.contains("[FATAL]") })
    }

    @Test
    fun testEmptyJavaTemplateBuildsFullApkWithoutErrors() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val sdkMgr = com.omnidroid.ide.sdk.SdkPackageManager.getInstance(context)
        val sdkRoot = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME") ?: "/opt/android/sdk"
        val realAndroidJar = listOf(
            File(sdkRoot, "platforms/android-36/android.jar"),
            File(sdkRoot, "platforms/android-35/android.jar"),
            File(sdkRoot, "platforms/android-34/android.jar")
        ).firstOrNull { it.isFile }
        if (realAndroidJar != null) {
            sdkMgr.importLocalSdkArchive("android_sdk", "API 35 (Android 15)", realAndroidJar)
        }

        val buildManager = BuildManager(context)
        val (project, files) = TemplateManager.createProject(
            name = "ayman",
            packageName = "com.ayman.app",
            templateId = "empty",
            language = "Java",
            minSdk = 21
        )

        val logs = mutableListOf<String>()
        val artifact = buildManager.runBuild(
            project = project,
            files = files,
            buildType = BuildType.DEBUG_APK,
            onLogEmitted = { logs.add(it) }
        )

        assertNotNull(
            "Empty Java project build failed: ${buildManager.buildState.value.errorMessage}\n${logs.joinToString("\n")}",
            artifact
        )
        assertEquals(BuildStatus.SUCCESS, buildManager.buildState.value.status)
        assertTrue(buildManager.buildState.value.verificationSummary?.isInstallableApk == true)
    }

    @Test
    fun testEcjCompilesUsingBundledJavaxCompatWhenPlatformCompilerModuleAbsent() {
        val classpathEntries = System.getProperty("java.class.path")
            ?.split(File.pathSeparator)
            ?.map(::File)
            ?: emptyList()
        val ecjJar = classpathEntries.firstOrNull { it.name.startsWith("ecj-") && it.name.endsWith(".jar") }
            ?: return
        val compatJar = classpathEntries.firstOrNull {
            it.name.contains("java-compiler-compat") && it.name.endsWith(".jar")
        } ?: listOf(
            File("../java-compiler-compat/build/libs/java-compiler-compat.jar"),
            File("java-compiler-compat/build/libs/java-compiler-compat.jar")
        ).firstOrNull { it.isFile }

        assertNotNull("Expected compiled java-compiler-compat JAR on classpath or build output", compatJar)

        // parent = null mirrors Android ART (excludes JDK platform java.compiler module)
        java.net.URLClassLoader(arrayOf(ecjJar.toURI().toURL(), compatJar!!.toURI().toURL()), null).use { isolatedLoader ->
            val sourceVersionCls = isolatedLoader.loadClass("javax.lang.model.SourceVersion")
            assertEquals("RELEASE_12", sourceVersionCls.getMethod("valueOf", String::class.java).invoke(null, "RELEASE_12")?.toString())
            assertEquals(compatJar.toURI().toURL(), sourceVersionCls.protectionDomain?.codeSource?.location)

            // Triggers FileSystem.<clinit> which previously crashed with NoClassDefFoundError at 70%
            val fsCls = Class.forName("org.eclipse.jdt.internal.compiler.batch.FileSystem", true, isolatedLoader)
            assertNotNull(fsCls)

            // Also verify javax.tools & annotation processing interfaces resolve in isolated ART-like loader
            isolatedLoader.loadClass("javax.tools.StandardLocation")
            isolatedLoader.loadClass("javax.tools.ForwardingJavaFileObject")
            isolatedLoader.loadClass("javax.annotation.processing.Processor")
            isolatedLoader.loadClass("javax.lang.model.type.TypeKind").getField("MODULE").get(null)

            val tempDir = File(System.getProperty("java.io.tmpdir"), "ecj_compat_test_${System.nanoTime()}").apply { mkdirs() }
            try {
                val srcFile = File(tempDir, "HelloCompat.java").apply {
                    writeText("package com.ayman.app; public class HelloCompat { public int answer() { return 42; } }")
                }
                val outDir = File(tempDir, "classes").apply { mkdirs() }
                val mainCls = Class.forName("org.eclipse.jdt.internal.compiler.batch.Main", true, isolatedLoader)
                val compileMethod = mainCls.getMethod(
                    "compile",
                    Array<String>::class.java,
                    java.io.PrintWriter::class.java,
                    java.io.PrintWriter::class.java,
                    Class.forName("org.eclipse.jdt.core.compiler.CompilationProgress", true, isolatedLoader)
                )
                val outWriter = java.io.PrintWriter(java.io.StringWriter())
                val errStr = java.io.StringWriter()
                val errWriter = java.io.PrintWriter(errStr)
                val args = arrayOf("-1.8", "-proc:none", "-noExit", "-d", outDir.absolutePath, srcFile.absolutePath)
                val compiledOk = compileMethod.invoke(null, args, outWriter, errWriter, null) as Boolean
                assertTrue("Isolated ECJ compilation failed: $errStr", compiledOk)
                assertTrue(File(outDir, "com/ayman/app/HelloCompat.class").exists())
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    @Test
    fun testAllInteractiveAndroidTemplatesBuildRunnableSignedApks() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val sdkMgr = com.omnidroid.ide.sdk.SdkPackageManager.getInstance(context)
        val sdkRoot = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME") ?: "/opt/android/sdk"
        val realAndroidJar = listOf(
            File(sdkRoot, "platforms/android-36/android.jar"),
            File(sdkRoot, "platforms/android-35/android.jar"),
            File(sdkRoot, "platforms/android-34/android.jar")
        ).firstOrNull { it.isFile }
        if (realAndroidJar != null) {
            sdkMgr.importLocalSdkArchive("android_sdk", "API 35 (Android 15)", realAndroidJar)
        }

        val buildManager = BuildManager(context)

        data class TemplateCase(
            val id: String,
            val langs: List<String>,
            val expectedDexDescriptors: List<String>,
            val hasXmlLayout: Boolean = true
        )

        val matrix = listOf(
            TemplateCase("splash", listOf("Kotlin", "Java"), listOf("LSplashActivity;", "LMainActivity;")),
            TemplateCase("empty", listOf("Kotlin", "Java"), listOf("LMainActivity;")),
            TemplateCase("androidx", listOf("Kotlin", "Java"), listOf("LMainActivity;")),
            TemplateCase("viewbinding", listOf("Kotlin", "Java"), listOf("LMainActivity;", "ActivityMainBinding;")),
            TemplateCase("compose", listOf("Kotlin"), listOf("LMainActivity;"), hasXmlLayout = false),
            TemplateCase("bottom_nav", listOf("Kotlin", "Java"), listOf("LMainActivity;")),
            TemplateCase("nav_drawer", listOf("Kotlin", "Java"), listOf("LMainActivity;")),
            TemplateCase("tabs_pager", listOf("Kotlin", "Java"), listOf("LMainActivity;")),
            TemplateCase("login_auth", listOf("Kotlin", "Java"), listOf("LLoginActivity;", "LMainActivity;")),
            TemplateCase("settings_app", listOf("Kotlin", "Java"), listOf("LMainActivity;")),
            TemplateCase("admob", listOf("Kotlin", "Java"), listOf("LMainActivity;", "LGoogleMobileAdsConsentManager;")),
            TemplateCase("game", listOf("Kotlin", "Java"), listOf("LAndroidLauncher;", "LGameSuperClass;"), hasXmlLayout = false)
        )

        for (case in matrix) {
            for (lang in case.langs) {
                val pkg = "com.verify.${case.id}.${lang.lowercase()}"
                val pkgDescriptorPrefix = "L" + pkg.replace('.', '/') + "/"
                val (project, files) = TemplateManager.createProject(
                    name = "Verify${case.id}$lang",
                    packageName = pkg,
                    templateId = case.id,
                    language = lang,
                    minSdk = 21,
                    targetSdk = 35
                )

                val logs = mutableListOf<String>()
                val artifact = buildManager.runBuild(
                    project = project,
                    files = files,
                    buildType = BuildType.DEBUG_APK,
                    onLogEmitted = { logs.add(it) }
                )

                assertNotNull(
                    "Build failed for ${case.id}($lang): ${buildManager.buildState.value.errorMessage}\n${logs.takeLast(15).joinToString("\n")}",
                    artifact
                )
                assertEquals(BuildStatus.SUCCESS, buildManager.buildState.value.status)

                val apkFile = File(artifact!!.filePath)
                assertTrue("Missing APK for ${case.id}($lang)", apkFile.isFile && apkFile.length() > 1024L)

                // Verify apksig v1/v2/v3 verification
                val verifyResult = com.android.apksig.ApkVerifier.Builder(apkFile).build().verify()
                assertTrue("Signature verify failed for ${case.id}($lang): ${verifyResult.errors}", verifyResult.isVerified)

                ZipFile(apkFile).use { zip ->
                    // 1. Binary AndroidManifest.xml (RES_XML_TYPE 0x0003)
                    val manifestEntry = zip.getEntry("AndroidManifest.xml")
                    assertNotNull("Missing AndroidManifest.xml in ${case.id}($lang)", manifestEntry)
                    val manifestBytes = zip.getInputStream(manifestEntry).readBytes()
                    assertTrue("AndroidManifest.xml too small", manifestBytes.size > 12)
                    assertEquals("Manifest must be Binary XML (0x03 0x00)", 0x03.toByte(), manifestBytes[0])
                    assertEquals("Manifest must be Binary XML (0x03 0x00)", 0x00.toByte(), manifestBytes[1])

                    // 2. Binary Layout XML if applicable
                    if (case.hasXmlLayout) {
                        val mainLayoutEntry = zip.getEntry("res/layout/activity_main.xml")
                        assertNotNull("Missing res/layout/activity_main.xml in ${case.id}($lang)", mainLayoutEntry)
                        val layoutBytes = zip.getInputStream(mainLayoutEntry).readBytes()
                        assertEquals("Layout must be Binary XML", 0x03.toByte(), layoutBytes[0])
                        assertEquals("Layout must be Binary XML", 0x00.toByte(), layoutBytes[1])
                    }

                    // 3. Binary resources.arsc (RES_TABLE_TYPE 0x0002)
                    val arscEntry = zip.getEntry("resources.arsc")
                    assertNotNull("Missing resources.arsc in ${case.id}($lang)", arscEntry)
                    val arscBytes = zip.getInputStream(arscEntry).readBytes()
                    assertTrue("resources.arsc too small (${arscBytes.size}B)", arscBytes.size > 64)
                    assertEquals("resources.arsc must start with RES_TABLE_TYPE", 0x02.toByte(), arscBytes[0])
                    assertEquals("resources.arsc must start with RES_TABLE_TYPE", 0x00.toByte(), arscBytes[1])

                    // 4. Genuine PNG launcher icon
                    val iconEntry = zip.getEntry("res/mipmap-xxhdpi/ic_launcher.png")
                        ?: zip.getEntry("res/mipmap-hdpi/ic_launcher.png")
                    assertNotNull("Missing PNG launcher icon in ${case.id}($lang)", iconEntry)
                    val iconBytes = zip.getInputStream(iconEntry).readBytes()
                    assertTrue("Launcher icon too small", iconBytes.size > 8)
                    assertEquals(0x89.toByte(), iconBytes[0])
                    assertEquals(0x50.toByte(), iconBytes[1])
                    assertEquals(0x4E.toByte(), iconBytes[2])
                    assertEquals(0x47.toByte(), iconBytes[3])

                    // 5. Compiled Dalvik classes.dex contains every expected Activity/ViewBinding class
                    val dexEntry = zip.getEntry("classes.dex")
                    assertNotNull("Missing classes.dex in ${case.id}($lang)", dexEntry)
                    val dexBytes = zip.getInputStream(dexEntry).readBytes()
                    val dexAscii = String(dexBytes, Charsets.ISO_8859_1)
                    for (suffix in case.expectedDexDescriptors) {
                        val expectedDesc = if (suffix.startsWith("L")) {
                            pkgDescriptorPrefix + suffix.removePrefix("L")
                        } else {
                            "L" + pkg.replace('.', '/') + "/databinding/" + suffix
                        }
                        assertTrue(
                            "Expected compiled Dalvik class '$expectedDesc' inside classes.dex of ${case.id}($lang)",
                            dexAscii.contains(expectedDesc)
                        )
                    }
                }
            }
        }
    }

    @Test
    fun testNavDrawerVisibilityGoneEncodesEnumIndex2Not8() {
        val sampleXml = """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent"
                android:layout_height="match_parent"
                android:visibility="gone" />
        """.trimIndent()
        val compiled = AndroidBinaryXmlCompiler.compileResourceXml(sampleXml, emptyMap())
        val buf = java.nio.ByteBuffer.wrap(compiled).order(java.nio.ByteOrder.LITTLE_ENDIAN)

        // Walk binary XML chunks looking for RES_XML_START_ELEMENT_TYPE (0x0102)
        assertEquals(0x0003.toShort(), buf.getShort(0))
        var offset = buf.getShort(2).toInt()
        var foundVisibilityValue: Int? = null
        while (offset + 8 <= compiled.size) {
            val chunkType = buf.getShort(offset).toInt() and 0xFFFF
            val chunkSize = buf.getInt(offset + 4)
            if (chunkSize <= 0) break
            if (chunkType == 0x0102) {
                val attrStart = buf.getShort(offset + 24).toInt() and 0xFFFF
                val attrSize = buf.getShort(offset + 26).toInt() and 0xFFFF
                val attrCount = buf.getShort(offset + 28).toInt() and 0xFFFF
                val headerSize = buf.getShort(offset + 2).toInt() and 0xFFFF
                val attrsBase = offset + headerSize + attrStart
                for (i in 0 until attrCount) {
                    val aOff = attrsBase + i * attrSize
                    val dataType = (buf.get(aOff + 15).toInt() and 0xFF)
                    val data = buf.getInt(aOff + 16)
                    // 0x10 = TYPE_INT_DEC for visibility attribute
                    if (dataType == 0x10 && (data == 2 || data == 8)) {
                        foundVisibilityValue = data
                    }
                }
            }
            offset += chunkSize
        }
        assertEquals(
            "android:visibility=\"gone\" must encode XML enum index 2 (not View.GONE integer 8)",
            2,
            foundVisibilityValue
        )
    }

    @Test
    fun testSplashTemplateHasFiveSecondDelayAndWhiteSuccessScreen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)
        val buildManager = BuildManager(context)

        for (lang in listOf("Kotlin", "Java")) {
            val (project, files) = TemplateManager.createProject(
                name = "SplashCheck",
                packageName = "com.verify.splash5s.${lang.lowercase()}",
                templateId = "splash",
                language = lang,
                minSdk = 21,
                targetSdk = 35
            )
            val splashSrc = files.first { it.name.startsWith("SplashActivity.") }.content
            val mainSrc = files.first { it.name.startsWith("MainActivity.") }.content
            val mainXml = files.first { it.name == "activity_main.xml" }.content

            assertTrue("SplashActivity ($lang) should use 5000L delay", splashSrc.contains("5000L"))
            assertFalse("MainActivity ($lang) must not self-loop startActivity", mainSrc.contains("startActivity("))
            assertTrue("activity_main.xml ($lang) must be white", mainXml.contains("#FFFFFFFF"))
            assertTrue("activity_main.xml ($lang) must display Success", mainXml.contains("android:text=\"Success\""))

            val artifact = buildManager.runBuild(project, files, BuildType.DEBUG_APK)
            assertNotNull("Splash ($lang) build failed: ${buildManager.buildState.value.errorMessage}", artifact)
            assertEquals(BuildStatus.SUCCESS, buildManager.buildState.value.status)
        }
    }

    @Test
    fun testAndroidLibraryBuildsVerifiedAarAndBlocksDirectInstall() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)
        val buildManager = BuildManager(context)
        val apkInstaller = APKInstaller(context)

        for (lang in listOf("Kotlin", "Java")) {
            val (project, files) = TemplateManager.createProject(
                name = "CoolLib",
                packageName = "com.verify.lib.${lang.lowercase()}",
                templateId = "library",
                language = lang,
                minSdk = 21,
                targetSdk = 35
            )
            val artifact = buildManager.runBuild(project, files, BuildType.DEBUG_APK)
            assertNotNull("Library ($lang) build failed: ${buildManager.buildState.value.errorMessage}", artifact)
            assertEquals(BuildStatus.SUCCESS, buildManager.buildState.value.status)
            assertEquals("AAR", artifact!!.fileType)
            assertTrue(artifact.fileName.endsWith(".aar"))

            val summary = buildManager.buildState.value.verificationSummary!!
            assertTrue(summary.isVerified)
            assertFalse("AAR must not be marked installable APK", summary.isInstallableApk)

            ZipFile(File(artifact.filePath)).use { zip ->
                assertNotNull(zip.getEntry("AndroidManifest.xml"))
                assertNotNull(zip.getEntry("classes.jar"))
                assertNotNull(zip.getEntry("R.txt"))
            }

            val installRes = apkInstaller.installApk(artifact)
            assertTrue("Direct install on AAR must return Failed", installRes is APKInstaller.InstallResult.Failed)
        }
    }

    @Test
    fun testJavaAppAndJavaLibBuildVerifiedJarsInKotlinAndJava() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)
        val buildManager = BuildManager(context)

        for (tplId in listOf("java_app", "java_lib")) {
            for (lang in listOf("Kotlin", "Java")) {
                val (project, files) = TemplateManager.createProject(
                    name = "JvmModule",
                    packageName = "com.verify.$tplId.${lang.lowercase()}",
                    templateId = tplId,
                    language = lang,
                    minSdk = 24,
                    targetSdk = 35
                )
                val artifact = buildManager.runBuild(project, files, BuildType.DEBUG_APK)
                assertNotNull("$tplId($lang) build failed: ${buildManager.buildState.value.errorMessage}", artifact)
                assertEquals(BuildStatus.SUCCESS, buildManager.buildState.value.status)
                assertEquals("JAR", artifact!!.fileType)
                assertTrue(artifact.fileName.endsWith(".jar"))
                assertFalse(buildManager.buildState.value.verificationSummary!!.isInstallableApk)

                ZipFile(File(artifact.filePath)).use { zip ->
                    val mf = zip.getEntry("META-INF/MANIFEST.MF")
                    assertNotNull(mf)
                    val mfText = zip.getInputStream(mf).readBytes().decodeToString()
                    if (tplId == "java_app") {
                        assertTrue("Executable JAR must declare Main-Class", mfText.contains("Main-Class: ${project.packageName}.App"))
                    } else {
                        assertFalse("Library JAR must not force Main-Class", mfText.contains("Main-Class:"))
                    }
                    assertTrue(zip.entries().asSequence().any { it.name.endsWith(".class") })
                }
            }
        }
    }

    @Test
    fun testFlutterTemplateSkipsSdkDependencyAndBuildsVerifiedBundle() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val sdkMgr = com.omnidroid.ide.sdk.SdkPackageManager.getInstance(context)
        val tmpZip = File(context.cacheDir, "flutter_test_sdk.zip")
        try {
            java.util.zip.ZipOutputStream(tmpZip.outputStream()).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("flutter/version"))
                zos.write("3.24.4".toByteArray())
                zos.closeEntry()
            }
            val importRes = sdkMgr.importLocalSdkArchive("flutter_dart", "Flutter 3.24.4 + Dart 3.5", tmpZip)
            assertTrue("Failed to stage flutter_dart: ${importRes.exceptionOrNull()}", importRes.isSuccess)

            val (project, files) = TemplateManager.createProject(
                name = "FlutterDemo",
                packageName = "com.verify.flutter",
                templateId = "flutter",
                language = "Dart",
                minSdk = 21,
                targetSdk = 35
            )
            val pubspecFile = files.first { it.name == "pubspec.yaml" }
            val parsedDeps = com.omnidroid.ide.dependencies.LibraryManager.parseProjectDependencies(pubspecFile)
            assertFalse("Nested `sdk: flutter` must not become a pub package coordinate", parsedDeps.any { it.startsWith("sdk:") })

            val buildManager = BuildManager(context)
            val artifact = buildManager.runBuild(project, files, BuildType.DEBUG_APK)
            assertNotNull("Flutter build failed: ${buildManager.buildState.value.errorMessage}", artifact)
            assertEquals(BuildStatus.SUCCESS, buildManager.buildState.value.status)
            assertEquals("FLUTTER_BUNDLE", artifact!!.fileType)
            assertTrue(artifact.fileName.endsWith("-flutter.zip"))
            assertFalse(buildManager.buildState.value.verificationSummary!!.isInstallableApk)

            ZipFile(File(artifact.filePath)).use { zip ->
                assertNotNull(zip.getEntry("pubspec.yaml"))
                assertNotNull(zip.getEntry("lib/main.dart"))
            }
        } finally {
            tmpZip.delete()
        }
    }

    @Test
    fun testLibgdxTemplateHasRealAssetsAndDexerSignerPackageProgramJarsAssetsAndElfSo() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val (project, files) = TemplateManager.createProject(
            name = "GdxGame",
            packageName = "com.verify.gdxgame",
            templateId = "libgdx",
            language = "Java",
            minSdk = 21,
            targetSdk = 35
        )
        assertFalse("Fake app/libs/*.jar placeholders must be removed", files.any { it.path.contains("app/libs/") })
        assertFalse("Fake ELF stub files must be removed", files.any { it.path.contains("jniLibs/") })
        val badlogic = files.firstOrNull { it.path == "app/src/main/assets/badlogic.jpg" }
        assertNotNull("Expected app/src/main/assets/badlogic.jpg asset", badlogic)
        val decodedAsset = PngIconGenerator.decodeOrGenerateBinaryResource("assets/badlogic.jpg", badlogic!!.content)
        assertEquals(0x89.toByte(), decodedAsset[0])
        assertEquals(0x50.toByte(), decodedAsset[1])

        val gradle = files.first { it.path == "app/build.gradle" }.content
        assertTrue(gradle.contains("com.badlogicgames.gdx:gdx:1.12.1"))
        assertTrue(gradle.contains("com.badlogicgames.gdx:gdx-backend-android:1.12.1"))

        // Build a synthetic external JAR with a real .class + dex it via programJars
        val dirMgr = BuildDirManager(context)
        val dirs = dirMgr.prepareBuildDirectories(project, BuildType.DEBUG_APK, cleanIntermediates = true)
        val tmpRoot = File(dirs.tmpDir, "gdx_unit_${System.nanoTime()}").apply { mkdirs() }
        try {
            val depSrc = File(tmpRoot, "com/badlogic/gdx/SampleDep.java").apply {
                parentFile?.mkdirs()
                writeText("package com.badlogic.gdx; public class SampleDep { public int tick() { return 7; } }")
            }
            val appSrc = File(tmpRoot, "com/verify/gdxgame/MainStub.java").apply {
                parentFile?.mkdirs()
                writeText("package com.verify.gdxgame; public class MainStub { public int call() { return new com.badlogic.gdx.SampleDep().tick(); } }")
            }
            val depClsDir = File(tmpRoot, "dep_cls").apply { mkdirs() }
            val ecjArgsDep = arrayOf("-1.8", "-proc:none", "-noExit", "-d", depClsDir.absolutePath, depSrc.absolutePath)
            val errWriter = java.io.PrintWriter(java.io.StringWriter())
            assertTrue(
                org.eclipse.jdt.internal.compiler.batch.Main.compile(
                    ecjArgsDep,
                    java.io.PrintWriter(java.io.StringWriter()),
                    errWriter,
                    null
                )
            )
            val depJar = File(tmpRoot, "gdx-sample.jar")
            java.util.zip.ZipOutputStream(depJar.outputStream()).use { zos ->
                val cls = File(depClsDir, "com/badlogic/gdx/SampleDep.class")
                zos.putNextEntry(java.util.zip.ZipEntry("com/badlogic/gdx/SampleDep.class"))
                zos.write(cls.readBytes())
                zos.closeEntry()
            }

            val ecjArgsApp = arrayOf(
                "-1.8", "-proc:none", "-noExit",
                "-cp", depJar.absolutePath,
                "-d", dirs.compiledClassesDir.absolutePath,
                appSrc.absolutePath
            )
            assertTrue(
                org.eclipse.jdt.internal.compiler.batch.Main.compile(
                    ecjArgsApp,
                    java.io.PrintWriter(java.io.StringWriter()),
                    errWriter,
                    null
                )
            )

            val dexRes = D8R8Dexer.compileIntermediatesToDex(
                dirs = dirs,
                files = files,
                isRelease = false,
                buildType = BuildType.DEBUG_APK,
                programJars = listOf(depJar)
            )
            assertTrue("D8 dexer with programJars failed: ${dexRes.logs}", dexRes.success)
            val dexAscii = String(dexRes.dexBytes, Charsets.ISO_8859_1)
            assertTrue("Expected external dependency descriptor in classes.dex", dexAscii.contains("Lcom/badlogic/gdx/SampleDep;"))

            // Prepare linked resources + merged manifest and test native .so + assets packaging
            val resOut = AAPT2Wrapper.compileAndLinkResources(files, project.packageName)
            dirs.linkedResDir.mkdirs()
            File(dirs.linkedResDir, "resources.arsc").writeBytes(resOut.arscBytes)
            dirs.mergedManifestDir.mkdirs()
            File(dirs.mergedManifestDir, "AndroidManifest.xml").writeText(files.first { it.name == "AndroidManifest.xml" }.content)

            val validElfBytes = ByteArray(128).apply {
                this[0] = 0x7F
                this[1] = 'E'.code.toByte()
                this[2] = 'L'.code.toByte()
                this[3] = 'F'.code.toByte()
            }
            val signRes = APKSigner.packageAndSignFromBuildDirs(
                context = context,
                project = project,
                files = files,
                dirs = dirs,
                buildType = BuildType.DEBUG_APK,
                extraNativeEntries = mapOf("lib/arm64-v8a/libgdx.so" to validElfBytes)
            )
            assertTrue("APKSigner failed: ${signRes.logs}", signRes.success)
            ZipFile(File(signRes.artifact!!.filePath)).use { apkZip ->
                assertNotNull("Expected packaged assets/badlogic.jpg", apkZip.getEntry("assets/badlogic.jpg"))
                assertNotNull("Expected packaged lib/arm64-v8a/libgdx.so", apkZip.getEntry("lib/arm64-v8a/libgdx.so"))
            }
        } finally {
            tmpRoot.deleteRecursively()
        }
    }
}



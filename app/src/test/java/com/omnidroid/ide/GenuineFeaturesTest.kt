package com.omnidroid.ide

import androidx.test.core.app.ApplicationProvider
import com.omnidroid.ide.compiler.AAPT2Wrapper
import com.omnidroid.ide.compiler.APKInstaller
import com.omnidroid.ide.compiler.BuildManager
import com.omnidroid.ide.compiler.ProjectCompatibilityValidator
import com.omnidroid.ide.dependencies.RealDependencyResolver
import com.omnidroid.ide.git.GitChangeType
import com.omnidroid.ide.git.GitManager
import com.omnidroid.ide.model.BuildArtifact
import com.omnidroid.ide.model.BuildStatus
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.sdk.SdkPackageManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class GenuineFeaturesTest {

    @Test
    fun aapt2Wrapper_rejectsMalformedXml_andAcceptsValidXml() {
        val validErr = AAPT2Wrapper.validateXmlSyntax(
            "res/values/strings.xml",
            """<resources><string name="app_name">OmniDroid</string></resources>"""
        )
        assertNull("Valid XML should return null error", validErr)

        val brokenErr = AAPT2Wrapper.validateXmlSyntax(
            "res/layout/activity_main.xml",
            """<LinearLayout><TextView android:text="broken"></LinearLayout>"""
        )
        assertNotNull("Malformed unclosed XML tag must fail validation", brokenErr)
    }

    @Test
    fun gitManager_tracksRealSha1ModificationsStagingAndDeletion() {
        val project = IdeProject(
            id = "git_proj_1",
            name = "GitTest",
            packageName = "com.test.git",
            type = ProjectType.EMPTY_ACTIVITY
        )
        val initialFile = IdeFile(
            id = "f1",
            projectId = project.id,
            name = "Main.kt",
            path = "app/src/main/java/Main.kt",
            content = "fun main() = println(1)",
            language = Language.KOTLIN
        )
        val gm = GitManager()
        val gitMeta = gm.initRepository(project, listOf(initialFile), "Ayman", "ayman@test.com")
        val trackedSet = listOf(initialFile) + gitMeta

        // Initially clean working tree
        val (staged0, unstaged0) = gm.getWorkingStatus(trackedSet)
        assertTrue(staged0.isEmpty())
        assertTrue(unstaged0.isEmpty())

        // Modify existing file -> MODIFIED; add new file -> UNTRACKED
        val modifiedMain = initialFile.copy(content = "fun main() = println(2)")
        val newUtil = IdeFile(
            id = "f2",
            projectId = project.id,
            name = "Util.kt",
            path = "app/src/main/java/Util.kt",
            content = "object Util",
            language = Language.KOTLIN
        )
        val updatedSet = listOf(modifiedMain, newUtil) + gitMeta

        val (_, unstaged1) = gm.getWorkingStatus(updatedSet)
        assertEquals(GitChangeType.MODIFIED, unstaged1.first { it.path == modifiedMain.path }.status)
        assertEquals(GitChangeType.UNTRACKED, unstaged1.first { it.path == newUtil.path }.status)

        // Stage & Commit -> working tree becomes clean again
        gm.stageAll(updatedSet)
        val commit = gm.commitChanges("Update main and add Util", "Ayman", "ayman@test.com", updatedSet)
        assertNotNull(commit)
        val (staged2, unstaged2) = gm.getWorkingStatus(updatedSet)
        assertTrue(staged2.isEmpty())
        assertTrue(unstaged2.isEmpty())

        // Deleting tracked file -> DELETED
        val afterDeleteSet = listOf(modifiedMain) + gitMeta
        val (_, unstaged3) = gm.getWorkingStatus(afterDeleteSet)
        assertEquals(GitChangeType.DELETED, unstaged3.first { it.path == newUtil.path }.status)
    }

    @Test
    fun gitManager_resolveArchiveUrl_parsesHttpsAndRejectsSsh() {
        val gh = GitManager.resolveArchiveUrl("https://github.com/octocat/Hello-World.git", "main")
        assertTrue(gh.isSuccess)
        assertEquals(
            "https://github.com/octocat/Hello-World/archive/refs/heads/main.zip",
            gh.getOrThrow().first
        )
        assertEquals("Hello-World", gh.getOrThrow().second)

        val ssh = GitManager.resolveArchiveUrl("git@github.com:octocat/Hello-World.git", "main")
        assertTrue("SSH URLs must be rejected cleanly", ssh.isFailure)
    }

    @Test
    fun realDependencyResolver_rejectsNonexistentMavenArtifactHonestly() = runBlocking {
        val fakeDepBuildGradle = IdeFile(
            id = "bg1",
            projectId = "p_dep",
            name = "build.gradle.kts",
            path = "app/build.gradle.kts",
            content = """
                dependencies {
                    implementation("com.nonexistent.fakeorg:does-not-exist-xyz:99.99.99")
                }
            """.trimIndent(),
            language = Language.GRADLE
        )
        val report = RealDependencyResolver.verifyProjectDependencies(listOf(fakeDepBuildGradle))
        assertFalse("Fake/nonexistent Maven dependency MUST fail verification", report.isAllVerified)
        assertEquals(1, report.failed.size)
        assertTrue(report.verified.isEmpty())
    }

    @Test
    fun buildManager_abortsAtStep1WhenSdkPackagesAreMissing() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.uninstallAllTestSdkPackages(context)

        val manager = BuildManager(context)
        val (project, files) = SdkTestFixture.createCleanJavaAndroidProject("com.test.nosdk", "NoSdkApp")

        val artifact = manager.runBuild(project, files, BuildType.DEBUG_APK)
        assertNull("Build must abort when required SDK packages are not installed", artifact)
        assertEquals(BuildStatus.FAILED, manager.buildState.value.status)
        assertTrue(
            "Missing SDK packages must include android_sdk",
            manager.buildState.value.missingSdkPackages.contains("android_sdk")
        )
        assertNull(manager.buildState.value.verificationSummary)
    }

    @Test
    fun buildManager_abortsAtStep3WhenDependencyFailsVerification() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val manager = BuildManager(context)
        val (project, baseFiles) = SdkTestFixture.createCleanJavaAndroidProject("com.test.brokendep", "BrokenDepApp")
        val files = baseFiles.map { f ->
            if (f.name == "build.gradle.kts") {
                f.copy(
                    content = """
                        plugins { id("com.android.application") }
                        android {
                            namespace = "com.test.brokendep"
                            compileSdk = 35
                            defaultConfig { applicationId = "com.test.brokendep"; minSdk = 24; targetSdk = 35 }
                        }
                        dependencies {
                            implementation("com.invalid.nonexistent:missing-lib-abc:0.0.1-nope")
                        }
                    """.trimIndent()
                )
            } else f
        }

        val artifact = manager.runBuild(project, files, BuildType.DEBUG_APK)
        assertNull("Build must abort and return null when dependency fails", artifact)
        assertEquals(BuildStatus.FAILED, manager.buildState.value.status)
        assertEquals(1, manager.buildState.value.failedDepsCount)
    }

    @Test
    fun projectCompatibilityValidator_detectsThemeResourceManifestAndGradleMismatches() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)
        val sdkIndex = SdkPackageManager.getInstance(context).buildSdkToolchainIndex()
        val (project, baseFiles) = SdkTestFixture.createCleanJavaAndroidProject("com.test.compat", "CompatApp")

        // Break themes.xml (Material3 theme without material dep), AndroidManifest.xml (missing exported & missing string),
        // and build.gradle.kts (minSdk > targetSdk)
        val brokenFiles = baseFiles.map { f ->
            when (f.name) {
                "themes.xml" -> f.copy(
                    content = """<resources><style name="AppTheme" parent="Theme.Material3.DayNight.NoActionBar" /></resources>"""
                )
                "AndroidManifest.xml" -> f.copy(
                    content = """
                        <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.test.compat">
                            <application android:label="@string/missing_app_name" android:theme="@style/AppTheme">
                                <activity android:name=".MainActivity">
                                    <intent-filter>
                                        <action android:name="android.intent.action.MAIN" />
                                        <category android:name="android.intent.category.LAUNCHER" />
                                    </intent-filter>
                                </activity>
                            </application>
                        </manifest>
                    """.trimIndent()
                )
                "build.gradle.kts" -> f.copy(
                    content = """
                        android {
                            namespace = "com.test.compat"
                            compileSdk = 35
                            defaultConfig { minSdk = 36; targetSdk = 35 }
                        }
                    """.trimIndent()
                )
                else -> f
            }
        }

        val report = ProjectCompatibilityValidator.validateProject(project, brokenFiles, sdkIndex)
        assertFalse("Compatibility report must fail with multiple errors", report.isCompatible)
        val errorMessages = report.diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }.map { it.message }
        assertTrue(errorMessages.any { it.contains("Material3", ignoreCase = true) || it.contains("com.google.android.material") })
        assertTrue(errorMessages.any { it.contains("missing_app_name") })
        assertTrue(errorMessages.any { it.contains("android:exported") })
        assertTrue(errorMessages.any { it.contains("minSdk") && it.contains("targetSdk") })
    }

    @Test
    fun apkInstaller_rejectsAabAndCorruptApkSafely() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val installer = APKInstaller(context)

        val dummyAab = File(context.cacheDir, "test_bundle.aab").apply { writeText("not-an-apk") }
        val aabArtifact = BuildArtifact(
            fileName = "test_bundle.aab",
            fileType = "AAB",
            sizeBytes = dummyAab.length(),
            filePath = dummyAab.absolutePath,
            buildType = BuildType.AAB_BUNDLE
        )
        val aabResult = installer.installApk(aabArtifact)
        assertTrue("AAB must never launch system APK installer", aabResult is APKInstaller.InstallResult.Failed)

        val corruptApk = File(context.cacheDir, "corrupt_pkg.apk").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val corruptArtifact = BuildArtifact(
            fileName = "corrupt_pkg.apk",
            fileType = "APK",
            sizeBytes = corruptApk.length(),
            filePath = corruptApk.absolutePath,
            buildType = BuildType.DEBUG_APK
        )
        val corruptResult = installer.installApk(corruptArtifact)
        assertTrue("Corrupt APK must be rejected before intent dispatch", corruptResult is APKInstaller.InstallResult.Failed)
    }

    @Test
    fun projectExporterAndImporter_roundTripAndBlockZipSlip() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val (project, baseFiles) = com.omnidroid.ide.templates.TemplateManager.createProject(
            "ZipRoundTrip",
            "com.test.ziprt",
            "empty"
        )
        val buildIntermediate = IdeFile(
            id = "ignored_build_out",
            projectId = project.id,
            name = "temp.txt",
            path = "build/intermediates/temp.txt",
            content = "should-be-excluded",
            language = Language.OTHER
        )
        val outZip = File(context.cacheDir, "zip_roundtrip_test.zip")
        val report = com.omnidroid.ide.importer.ProjectExporter.exportProjectToFile(
            project = project,
            files = baseFiles + buildIntermediate,
            targetFile = outZip,
            includeBuildOutputs = false
        )
        assertTrue(outZip.exists())
        assertTrue(report.compressedBytes > 0)
        assertEquals(64, report.sha256Hex.length)

        val entries = com.omnidroid.ide.importer.ProjectImporter.inspectZip(outZip)
        assertFalse("build/ outputs should be filtered out by default", entries.any { it.path.startsWith("build/") })
        assertTrue(entries.any { it.path == ".omnidroid-project.json" })

        val extractDir = File(context.cacheDir, "zip_roundtrip_extract")
        extractDir.deleteRecursively()
        val imported = com.omnidroid.ide.importer.ProjectImporter.extractAndImportZip(outZip, extractDir, "RestoredZip")
        assertTrue(imported.files.any { it.name == "MainActivity.kt" || it.name == "AndroidManifest.xml" })

        // Verify Zip-Slip protection
        val maliciousBytes = java.io.ByteArrayOutputStream().apply {
            java.util.zip.ZipOutputStream(this).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("../../evil.txt"))
                zos.write("pwn".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()
        var blocked = false
        try {
            com.omnidroid.ide.importer.ProjectImporter.extractAndImportZipStream(
                inputStream = java.io.ByteArrayInputStream(maliciousBytes),
                archiveDisplayName = "evil.zip",
                targetDir = extractDir
            )
        } catch (_: SecurityException) {
            blocked = true
        }
        assertTrue("Zip-Slip traversal entry must throw SecurityException", blocked)
    }

    @Test
    fun releaseKeystoreManager_signsReleaseApk_andApkInspectorVerifiesSignatureAndDex() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        SdkTestFixture.ensureSdkPackagesInstalled(context)

        val created = com.omnidroid.ide.compiler.KeystoreManager.createReleaseKeystore(
            context = context,
            keystoreFileName = "test-release",
            alias = "test-alias",
            storePassword = "password123",
            keyPassword = "password123",
            commonName = "Ayman Tester",
            organization = "OmniDroid QA"
        )
        assertTrue("Release keystore creation should succeed: ${created.exceptionOrNull()}", created.isSuccess)
        val ksInfo = created.getOrThrow()
        assertEquals(64, ksInfo.sha256Fingerprint.replace(":", "").length)

        val verifyCreds = com.omnidroid.ide.compiler.KeystoreManager.verifyKeystoreCredentials(
            context = context,
            fileName = ksInfo.fileName,
            alias = "test-alias",
            storePassword = "password123",
            keyPassword = "password123"
        )
        assertTrue(verifyCreds.isSuccess)

        val (project, files) = SdkTestFixture.createCleanJavaAndroidProject("com.omnidroid.signed", "SignedReleaseDemo")
        val buildManager = BuildManager(context)
        val artifact = buildManager.runBuild(project, files, BuildType.RELEASE_APK)
        assertNotNull("Release APK build should succeed: ${buildManager.buildState.value.errorMessage}", artifact)

        val verification = buildManager.buildState.value.verificationSummary
        assertNotNull(verification)
        assertTrue(verification!!.isVerified)
        assertTrue(verification.isInstallableApk)

        val inspectRes = com.omnidroid.ide.compiler.ApkInspector.inspectFile(File(artifact!!.filePath))
        assertTrue("APK inspection should succeed: ${inspectRes.exceptionOrNull()}", inspectRes.isSuccess)
        val report = inspectRes.getOrThrow()
        assertEquals("APK", report.format)
        assertTrue(report.dexFilesCount >= 1)
        assertTrue(
            "Expected genuine Dalvik DEX 03x header, got ${report.dexVersionLabel}",
            report.dexVersionLabel?.startsWith("DEX 03") == true
        )
        assertTrue(report.hasResourcesArscOrPb)
        assertTrue("Signature should verify cryptographically against SIGNER.CER", report.signatureReport.signatureVerifiedWithCert)
        assertEquals(ksInfo.sha256Fingerprint, report.signatureReport.certSha256)
        assertTrue(report.signatureReport.signerSubject?.contains("Ayman Tester") == true)
    }

    @Test
    fun aiCodeAssistant_buildsDiffAndAppliesEditSafely() {
        val orig = "val a = 1\nval b = 2\nval c = 3"
        val edit = com.omnidroid.ide.ai.AiCodeEdit(
            filePath = "MainActivity.kt",
            originalSnippet = "val b = 2",
            replacementSnippet = "val b = 42",
            rationale = "Fix constant"
        )
        val diff = com.omnidroid.ide.ai.AiCodeAssistant.buildLineDiff(edit.originalSnippet, edit.replacementSnippet)
        assertTrue(diff.any { it.prefix == '-' && it.text == "val b = 2" })
        assertTrue(diff.any { it.prefix == '+' && it.text == "val b = 42" })

        val updated = com.omnidroid.ide.ai.AiCodeAssistant.applyEditToContent(orig, edit)
        assertEquals("val a = 1\nval b = 42\nval c = 3", updated)
    }

    @Test
    fun sdkPackageManager_providesCompleteCatalogAndExtractsAarToToolchainIndex() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val sdkMgr = SdkPackageManager.getInstance(context)
        val defs = sdkMgr.definitions.value
        val ids = defs.map { it.id }.toSet()

        assertTrue(ids.containsAll(listOf(
            "android_sdk", "android_build_tools", "androidx_core_bundle", "compose_runtime",
            "java_jdk", "kotlin_compiler", "kotlin_extensions", "xml_tools",
            "dex_signing_tools", "gradle_dist", "android_platform_tools", "android_cmdline_tools",
            "android_ndk", "flutter_dart", "dart_sdk"
        )))

        val androidSdkDef = defs.first { it.id == "android_sdk" }
        assertTrue(androidSdkDef.versions.size >= 10)

        // Create a real AAR archive containing classes.jar with androidx.appcompat.app.AppCompatActivity
        val workDir = File(context.cacheDir, "aar_test_gen").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val javaSrc = File(workDir, "androidx/appcompat/app/AppCompatActivity.java").apply {
                parentFile?.mkdirs()
                writeText("package androidx.appcompat.app; public class AppCompatActivity {}")
            }
            val clsDir = File(workDir, "cls").apply { mkdirs() }
            val compiledOk = org.eclipse.jdt.internal.compiler.batch.Main.compile(
                arrayOf("-1.8", "-proc:none", "-noExit", "-nowarn", "-d", clsDir.absolutePath, javaSrc.absolutePath),
                java.io.PrintWriter(java.io.ByteArrayOutputStream(), true),
                java.io.PrintWriter(java.io.ByteArrayOutputStream(), true),
                null
            )
            assertTrue("ECJ must compile sample AppCompatActivity", compiledOk)

            val classesJar = File(workDir, "classes.jar")
            java.io.FileOutputStream(classesJar).use { fos ->
                java.util.zip.ZipOutputStream(fos).use { zos ->
                    zos.putNextEntry(java.util.zip.ZipEntry("androidx/appcompat/app/AppCompatActivity.class"))
                    zos.write(File(clsDir, "androidx/appcompat/app/AppCompatActivity.class").readBytes())
                    zos.closeEntry()
                }
            }
            val aarFile = File(workDir, "appcompat-1.7.0.aar")
            java.io.FileOutputStream(aarFile).use { fos ->
                java.util.zip.ZipOutputStream(fos).use { zos ->
                    zos.putNextEntry(java.util.zip.ZipEntry("classes.jar"))
                    zos.write(classesJar.readBytes())
                    zos.closeEntry()
                }
            }

            val importRes = sdkMgr.importLocalSdkArchive("androidx_core_bundle", "AndroidX Bundle 2024.10", aarFile)
            assertTrue("AAR import must succeed", importRes.isSuccess)

            val diskDetails = sdkMgr.inspectPackageDiskDetails("androidx_core_bundle")
            assertNotNull(diskDetails)
            assertTrue(diskDetails!!.actualBytes > 0L)
            assertTrue(diskDetails.jarCount >= 1)

            val index = sdkMgr.buildSdkToolchainIndex()
            assertTrue(
                "Extracted AAR classes.jar should be indexed in SdkToolchainIndex",
                index.indexedClasses.contains("androidx.appcompat.app.AppCompatActivity")
            )
            assertTrue(index.extraSdkJars.any { it.name == "appcompat-1.7.0.jar" })
        } finally {
            workDir.deleteRecursively()
        }
    }

    @Test
    fun sdkPackageManager_catalogHasValidUrlsAndExtractsZipCleanly() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val sdkMgr = SdkPackageManager.getInstance(context)
        val defs = sdkMgr.definitions.value

        val deprecated404Urls = setOf(
            "build-tools_r35-linux.zip",
            "platform-34_r03.zip",
            "platform-33_r04.zip",
            "android-24_r02.zip",
            "/lifecycle-viewmodel/2.8.6/lifecycle-viewmodel-2.8.6.aar"
        )

        defs.forEach { def ->
            assertTrue("Package ${def.id} must have versions", def.versions.isNotEmpty())
            assertTrue(
                "Package ${def.id} defaultVersion '${def.defaultVersion}' must exist in versions",
                def.versions.any { it.version == def.defaultVersion }
            )
            def.versions.forEach { ver ->
                val allUrls = listOf(ver.downloadUrl) + ver.additionalUrls
                allUrls.forEach { url ->
                    assertTrue("URL must use HTTPS: $url", url.startsWith("https://"))
                    deprecated404Urls.forEach { broken ->
                        assertFalse("Broken 404 URL found in ${def.id}: $url", url.contains(broken))
                    }
                }
                if (def.id == "java_jdk") {
                    assertTrue(
                        "java_jdk primary downloadUrl must point to reliable direct release host, not api.adoptium.net: ${ver.downloadUrl}",
                        ver.downloadUrl.startsWith("https://github.com/adoptium/")
                    )
                    assertTrue("java_jdk must provide fallbackUrls mirrors", ver.fallbackUrls.isNotEmpty())
                }
            }
        }

        val workDir = File(context.cacheDir, "zip_sdk_extract_test").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val zipFile = File(workDir, "build-tools_r35.0.1_linux.zip")
            java.io.FileOutputStream(zipFile).use { fos ->
                java.util.zip.ZipOutputStream(fos).use { zos ->
                    zos.putNextEntry(java.util.zip.ZipEntry("android-15/"))
                    zos.closeEntry()
                    zos.putNextEntry(java.util.zip.ZipEntry("/android-15/lib/d8.jar"))
                    // Minimal valid zip payload so ZipFile check passes if needed
                    java.util.zip.ZipOutputStream(zos).apply {
                        putNextEntry(java.util.zip.ZipEntry("com/android/tools/r8/D8.class"))
                        write(byteArrayOf(0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte()))
                        closeEntry()
                        finish()
                    }
                    zos.closeEntry()
                }
            }
            val res = sdkMgr.importLocalSdkArchive("android_build_tools", "Build-Tools 35.0.1", zipFile)
            assertTrue("Build-Tools ZIP import must succeed: ${res.exceptionOrNull()}", res.isSuccess)
            val details = sdkMgr.inspectPackageDiskDetails("android_build_tools")
            assertNotNull(details)
            assertTrue(details!!.jarCount >= 1)
            assertFalse(
                "Temporary ZIP archive should be removed after extraction",
                File(details.path, "build-tools_r35.0.1_linux.zip").exists()
            )
        } finally {
            workDir.deleteRecursively()
        }
    }
}

package com.omnidroid.ide.compiler

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.omnidroid.ide.sdk.SdkPackageManager
import com.omnidroid.ide.sdk.SdkToolchainIndex
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.util.zip.ZipFile

/**
 * Manages verified on-device compiler toolchain JARs & classpath libraries in a secure
 * read-only directory to comply with Android 14+ (API 34+) W^X dynamic code restrictions.
 *
 * Strictly uses real JARs installed by [SdkPackageManager] (e.g., `android.jar`,
 * `kotlin-stdlib.jar`, JAR files under `libs`, cached Maven JARs). Never fabricates empty/stub JARs.
 */
class ToolchainManager(private val context: Context) {

    data class ToolchainArtifact(
        val name: String,
        val file: File,
        val isReadOnly: Boolean,
        val sizeBytes: Long,
        val fromAssets: Boolean
    )

    data class ToolchainEnvironment(
        val libsDir: File,
        val artifacts: List<ToolchainArtifact>,
        val classpathJars: List<File>,
        val pluginJars: List<File>,
        val androidBootClasspathJar: File?,
        val kotlinVersion: String,
        val javaVersion: String,
        val toolchainIndex: SdkToolchainIndex? = null
    )

    private val toolchainRootDir: File
        get() = File(context.filesDir, "toolchain").apply { if (!exists()) mkdirs() }

    private val libsDir: File
        get() = File(toolchainRootDir, "libs").apply { if (!exists()) mkdirs() }

    private val pluginsDir: File
        get() = File(toolchainRootDir, "plugins").apply { if (!exists()) mkdirs() }

    /**
     * Stages real SDK & project dependency JARs into `filesDir/toolchain/`, locks them
     * strictly read-only (`0444`), and returns verified paths for ECJ, D8/R8, and [PluginLoader].
     */
    fun prepareToolchainEnvironment(
        onLog: (String) -> Unit = {},
        extraProjectJarFiles: List<File> = emptyList(),
        requireAndroidBootClasspath: Boolean = false
    ): ToolchainEnvironment {
        val sdkManager = SdkPackageManager.getInstance(context)
        val installed = sdkManager.installedPackages.value
        val kotlinVer = installed["kotlin_compiler"]?.version ?: "Not Installed"
        val javaVer = installed["java_jdk"]?.version ?: "ECJ 3.33 (On-Device Java 17)"

        val index = sdkManager.buildSdkToolchainIndex(extraProjectJarFiles)

        val artifacts = mutableListOf<ToolchainArtifact>()
        val classpathJars = mutableListOf<File>()
        val pluginJars = mutableListOf<File>()
        var androidBootJar: File? = null

        onLog("[Toolchain] Securing real SDK classpath directory: ${libsDir.absolutePath}")

        val rawAndroidJar = index.androidJarFile
        if (rawAndroidJar != null && isValidArchive(rawAndroidJar)) {
            val lockedAndroidJar = stageReadOnlyJar(libsDir, "android.jar", rawAndroidJar)
            androidBootJar = lockedAndroidJar
            artifacts.add(
                ToolchainArtifact(
                    name = "android.jar",
                    file = lockedAndroidJar,
                    isReadOnly = isStrictlyReadOnly(lockedAndroidJar),
                    sizeBytes = lockedAndroidJar.length(),
                    fromAssets = false
                )
            )
            onLog("  ✓ android.jar (bootclasspath, mode=0444, ${lockedAndroidJar.length() / 1024} KB)")
        } else if (requireAndroidBootClasspath) {
            throw IllegalStateException(
                "حزمة Android SDK (android.jar) غير مثبّتة أو تالفة. قم بتثبيتها من مدير SDK أولاً."
            )
        } else {
            onLog("  ! android.jar not present in SDK packages (pure JVM mode)")
        }

        // Stage real Kotlin SDK JARs
        index.kotlinStdlibJars.forEach { srcJar ->
            if (!isValidArchive(srcJar)) return@forEach
            val isPlugin = srcJar.name.contains("compose", ignoreCase = true) ||
                srcJar.name.contains("scripting", ignoreCase = true) ||
                srcJar.name.contains("compiler", ignoreCase = true)
            val targetDir = if (isPlugin) pluginsDir else libsDir
            val staged = stageReadOnlyJar(targetDir, srcJar.name, srcJar)
            artifacts.add(
                ToolchainArtifact(
                    name = srcJar.name,
                    file = staged,
                    isReadOnly = isStrictlyReadOnly(staged),
                    sizeBytes = staged.length(),
                    fromAssets = false
                )
            )
            if (isPlugin) {
                pluginJars.add(staged)
            } else {
                classpathJars.add(staged)
            }
            onLog("  ✓ ${srcJar.name} -> mode=0444 (${staged.length() / 1024} KB)")
        }

        // Stage extra installed SDK bundle JARs (AndroidX, Material, Compose, Kotlinx)
        index.extraSdkJars.forEach { sdkJar ->
            if (!isValidArchive(sdkJar)) return@forEach
            val staged = stageReadOnlyJar(libsDir, sdkJar.name, sdkJar)
            artifacts.add(
                ToolchainArtifact(
                    name = sdkJar.name,
                    file = staged,
                    isReadOnly = isStrictlyReadOnly(staged),
                    sizeBytes = staged.length(),
                    fromAssets = false
                )
            )
            classpathJars.add(staged)
            onLog("  ✓ sdk:${sdkJar.name} -> mode=0444 (${staged.length() / 1024} KB)")
        }

        // Stage Maven-cached & workspace app/libs JARs
        index.customProjectLibs.forEach { libJar ->
            if (!isValidArchive(libJar)) return@forEach
            val staged = stageReadOnlyJar(libsDir, libJar.name, libJar)
            artifacts.add(
                ToolchainArtifact(
                    name = libJar.name,
                    file = staged,
                    isReadOnly = isStrictlyReadOnly(staged),
                    sizeBytes = staged.length(),
                    fromAssets = false
                )
            )
            classpathJars.add(staged)
            onLog("  ✓ dep:${libJar.name} -> mode=0444 (${staged.length() / 1024} KB)")
        }

        onLog(
            "[Toolchain] Engines: ECJ=${if (index.ecjAvailable) "READY" else "UNAVAILABLE"}, " +
                "D8/R8=${if (index.r8Available) "READY" else "UNAVAILABLE"}, " +
                "ApkSigner=${if (index.apksigAvailable) "READY" else "UNAVAILABLE"} | " +
                "Indexed SDK classes=${index.indexedClasses.size}"
        )

        return ToolchainEnvironment(
            libsDir = libsDir,
            artifacts = artifacts,
            classpathJars = classpathJars.distinctBy { it.absolutePath },
            pluginJars = pluginJars.distinctBy { it.absolutePath },
            androidBootClasspathJar = androidBootJar,
            kotlinVersion = kotlinVer,
            javaVersion = javaVer,
            toolchainIndex = index
        )
    }

    /**
     * Enforces strict read-only permissions (0444) on a JAR/DEX file to avoid `SecurityException`
     * on Android 14+ (API 34+) when passed to a dynamic ClassLoader.
     */
    fun enforceReadOnlyPermissions(file: File): Boolean {
        if (!file.exists()) return false
        return try {
            val ownerCleared = file.setWritable(false, false)
            val roSet = file.setReadOnly()
            val readable = file.setReadable(true, false)
            (ownerCleared || roSet) && readable && isStrictlyReadOnly(file)
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Verifies whether a file has all write permissions stripped (mode 0444).
     */
    fun isStrictlyReadOnly(file: File): Boolean {
        if (!file.exists()) return false
        if (!file.canWrite()) return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            hasNoPosixWritePermissions(file)
        } else {
            !file.canWrite()
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun hasNoPosixWritePermissions(file: File): Boolean {
        return try {
            val perms = Files.getPosixFilePermissions(file.toPath())
            !perms.contains(PosixFilePermission.OWNER_WRITE) &&
                !perms.contains(PosixFilePermission.GROUP_WRITE) &&
                !perms.contains(PosixFilePermission.OTHERS_WRITE)
        } catch (_: Throwable) {
            !file.canWrite()
        }
    }

    private fun stageReadOnlyJar(targetDir: File, jarName: String, sourceJar: File): File {
        val targetFile = File(targetDir, jarName)
        if (targetFile.exists() &&
            targetFile.length() == sourceJar.length() &&
            isValidArchive(targetFile) &&
            isStrictlyReadOnly(targetFile)
        ) {
            return targetFile
        }
        if (targetFile.exists()) {
            targetFile.setWritable(true, true)
        }
        sourceJar.copyTo(targetFile, overwrite = true)
        if (!enforceReadOnlyPermissions(targetFile)) {
            throw SecurityException(
                "Toolchain security violation: failed to lock '${targetFile.absolutePath}' as read-only."
            )
        }
        return targetFile
    }

    /**
     * Extracts a bundled, clean-room helper JAR from `app/src/main/assets/sdk/<assetName>`
     * into [destFile] and verifies it is a valid ZIP archive.
     */
    fun extractBundledSdkAsset(assetName: String, destFile: File): File? {
        if (assetName.contains('/') || assetName.contains('\\') || assetName.contains("..")) return null
        return runCatching {
            if (destFile.isFile && destFile.length() > 128L && isValidArchive(destFile)) {
                return@runCatching destFile
            }
            destFile.parentFile?.mkdirs()
            val tmp = File(destFile.parentFile, ".${destFile.name}.tmp")
            context.assets.open("sdk/$assetName").use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (tmp.length() > 128L && isValidArchive(tmp)) {
                if (destFile.exists()) destFile.delete()
                tmp.renameTo(destFile)
                destFile
            } else {
                tmp.delete()
                null
            }
        }.getOrNull()
    }

    private fun isValidArchive(file: File): Boolean {
        if (!file.exists() || file.length() < 22L) return false
        return runCatching {
            ZipFile(file).use { zip -> zip.entries().hasMoreElements() }
        }.getOrDefault(false)
    }
}

package com.omnidroid.ide.compiler

import android.content.Context
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.ProjectType
import java.io.File

/**
 * CodeAssist-Pro-aligned Build Directory Architecture Manager.
 *
 * Manages the entire lifecycle and stage-to-stage directory contract inside:
 * `<filesDir>/projects/<projectId>/build/`
 *
 * Directory Hierarchy:
 * - build/intermediates/
 *     ├── merged_manifest/        (AndroidManifest.xml after manifest merger)
 *     ├── res_compiled/           (AAPT2 .flat resource intermediates)
 *     ├── res_linked/             (resources.arsc binary resource table)
 *     ├── compiled_classes/       (Kotlin/Java compiled .class files + classes.jar)
 *     ├── dex/debug|release/      (D8/R8 generated classes.dex)
 *     └── incremental/            (incremental build cache metadata)
 * - build/generated/
 *     ├── source/r/<pkg>/         (AAPT2 generated R.java)
 *     ├── source/buildConfig/     (BuildConfig.java per variant)
 *     └── source/viewBinding/     (Generated ViewBinding classes)
 * - build/outputs/
 *     ├── apk/debug/              (Final signed debug APK + output-metadata.json)
 *     ├── apk/release/            (Final signed release APK + output-metadata.json)
 *     ├── aar/debug|release/      (Android Library .aar archives + output-metadata.json)
 *     ├── jar/debug|release/      (Pure JVM .jar archives + output-metadata.json)
 *     ├── flutter/debug|release/  (Flutter bundle .zip archives + output-metadata.json)
 *     ├── bundle/release/         (Final signed AAB bundle)
 *     └── logs/                   (build-log.txt & diagnostic reports)
 * - build/tmp/
 *     ├── dex_work/               (D8/R8 staging directory)
 *     ├── compose_ir/             (Jetpack Compose compiler plugin IR staging)
 *     └── zipalign/               (APK packaging & signing staging)
 */
class BuildDirManager(private val context: Context) {

    data class BuildDirectories(
        val projectRootDir: File,
        val srcStagingDir: File,
        val buildRootDir: File,
        // Intermediates
        val intermediatesDir: File,
        val mergedManifestDir: File,
        val compiledResDir: File,
        val linkedResDir: File,
        val compiledClassesDir: File,
        val dexOutDir: File,
        val incrementalDir: File,
        // Generated
        val generatedDir: File,
        val generatedRDir: File,
        val generatedBuildConfigDir: File,
        val generatedViewBindingDir: File,
        // Outputs
        val outputsDir: File,
        val apkDebugDir: File,
        val apkReleaseDir: File,
        val aarDebugDir: File,
        val aarReleaseDir: File,
        val jarDebugDir: File,
        val jarReleaseDir: File,
        val flutterOutDir: File,
        val rustOutDir: File,
        val bundleReleaseDir: File,
        val logsDir: File,
        // Temp
        val tmpDir: File,
        val tmpDexWorkDir: File,
        val tmpComposeIrDir: File,
        val tmpZipAlignDir: File
    ) {
        fun activeOutputDir(buildType: BuildType): File = when (buildType) {
            BuildType.DEBUG_APK -> apkDebugDir
            BuildType.RELEASE_APK -> apkReleaseDir
            BuildType.AAB_BUNDLE -> bundleReleaseDir
        }

        fun activeOutputDir(buildType: BuildType, projectType: ProjectType): File = when (projectType) {
            ProjectType.LIBRARY -> if (buildType == BuildType.DEBUG_APK) aarDebugDir else aarReleaseDir
            ProjectType.JAVA_APP, ProjectType.JAVA_LIB -> if (buildType == BuildType.DEBUG_APK) jarDebugDir else jarReleaseDir
            ProjectType.FLUTTER -> flutterOutDir
            ProjectType.RUST_CLI, ProjectType.RUST_LIB -> rustOutDir
            else -> activeOutputDir(buildType)
        }

        fun variantName(buildType: BuildType): String = when (buildType) {
            BuildType.DEBUG_APK -> "debug"
            BuildType.RELEASE_APK -> "release"
            BuildType.AAB_BUNDLE -> "release"
        }

        fun allStageDirs(): List<File> = listOf(
            projectRootDir,
            srcStagingDir,
            buildRootDir,
            intermediatesDir,
            mergedManifestDir,
            compiledResDir,
            linkedResDir,
            compiledClassesDir,
            dexOutDir,
            incrementalDir,
            generatedDir,
            generatedRDir,
            generatedBuildConfigDir,
            generatedViewBindingDir,
            outputsDir,
            apkDebugDir,
            apkReleaseDir,
            aarDebugDir,
            aarReleaseDir,
            jarDebugDir,
            jarReleaseDir,
            flutterOutDir,
            rustOutDir,
            bundleReleaseDir,
            logsDir,
            tmpDir,
            tmpDexWorkDir,
            tmpComposeIrDir,
            tmpZipAlignDir
        )
    }

    fun getProjectRootDir(project: IdeProject): File {
        val safeId = project.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(File(context.filesDir, "projects"), safeId)
    }

    fun getBuildRootDir(project: IdeProject): File {
        return File(getProjectRootDir(project), "build")
    }

    /**
     * Dynamically initializes all required build subdirectories for the given project & buildType.
     * Optionally cleans stale tmp/intermediates while preserving directory contract.
     */
    fun prepareBuildDirectories(
        project: IdeProject,
        buildType: BuildType,
        cleanIntermediates: Boolean = false
    ): BuildDirectories {
        val projectRoot = getProjectRootDir(project)
        val srcStaging = File(projectRoot, "src_workspace")
        val buildRoot = File(projectRoot, "build")

        if (cleanIntermediates && buildRoot.exists()) {
            File(buildRoot, "tmp").deleteRecursively()
            File(buildRoot, "intermediates").deleteRecursively()
            File(buildRoot, "generated").deleteRecursively()
        }

        val variant = when (buildType) {
            BuildType.DEBUG_APK -> "debug"
            BuildType.RELEASE_APK -> "release"
            BuildType.AAB_BUNDLE -> "release"
        }
        val pkgPath = project.packageName.replace('.', '/')

        val intermediates = File(buildRoot, "intermediates")
        val generated = File(buildRoot, "generated")
        val outputs = File(buildRoot, "outputs")
        val tmp = File(buildRoot, "tmp")

        val dirs = BuildDirectories(
            projectRootDir = projectRoot,
            srcStagingDir = srcStaging,
            buildRootDir = buildRoot,
            intermediatesDir = intermediates,
            mergedManifestDir = File(intermediates, "merged_manifest/$variant"),
            compiledResDir = File(intermediates, "res_compiled/$variant"),
            linkedResDir = File(intermediates, "res_linked/$variant"),
            compiledClassesDir = File(intermediates, "compiled_classes/$variant"),
            dexOutDir = File(intermediates, "dex/$variant"),
            incrementalDir = File(intermediates, "incremental/$variant"),
            generatedDir = generated,
            generatedRDir = File(generated, "source/r/$variant/$pkgPath"),
            generatedBuildConfigDir = File(generated, "source/buildConfig/$variant/$pkgPath"),
            generatedViewBindingDir = File(generated, "source/viewBinding/$variant/$pkgPath"),
            outputsDir = outputs,
            apkDebugDir = File(outputs, "apk/debug"),
            apkReleaseDir = File(outputs, "apk/release"),
            aarDebugDir = File(outputs, "aar/debug"),
            aarReleaseDir = File(outputs, "aar/release"),
            jarDebugDir = File(outputs, "jar/debug"),
            jarReleaseDir = File(outputs, "jar/release"),
            flutterOutDir = File(outputs, "flutter/$variant"),
            rustOutDir = File(outputs, "rust/$variant"),
            bundleReleaseDir = File(outputs, "bundle/release"),
            logsDir = File(outputs, "logs"),
            tmpDir = tmp,
            tmpDexWorkDir = File(tmp, "dex_work"),
            tmpComposeIrDir = File(tmp, "compose_ir"),
            tmpZipAlignDir = File(tmp, "zipalign")
        )

        dirs.allStageDirs().forEach { dir ->
            if (!dir.exists() && !dir.mkdirs()) {
                throw IllegalStateException("Failed to create build directory: ${dir.absolutePath}")
            }
        }

        // Always clear tmp staging folders before a new run
        dirs.tmpDexWorkDir.listFiles()?.forEach { it.deleteRecursively() }
        dirs.tmpComposeIrDir.listFiles()?.forEach { it.deleteRecursively() }
        dirs.tmpZipAlignDir.listFiles()?.forEach { it.deleteRecursively() }

        return dirs
    }

    /**
     * Materializes the in-memory/Room project source files onto the physical workspace directory
     * so each compiler stage operates on real disk paths.
     */
    fun syncSourcesToWorkspace(dirs: BuildDirectories, files: List<IdeFile>): Int {
        if (dirs.srcStagingDir.exists()) {
            dirs.srcStagingDir.deleteRecursively()
        }
        dirs.srcStagingDir.mkdirs()

        var syncedCount = 0
        files.filter { !it.isDirectory && !it.path.startsWith("build/") }.forEach { ideFile ->
            val cleanRelPath = ideFile.path.trimStart('/')
            if (cleanRelPath.isNotBlank()) {
                val targetFile = File(dirs.srcStagingDir, cleanRelPath)
                targetFile.parentFile?.mkdirs()
                if (PngIconGenerator.isBase64BinaryContent(ideFile.content)) {
                    targetFile.writeBytes(
                        PngIconGenerator.decodeOrGenerateBinaryResource(cleanRelPath, ideFile.content)
                    )
                } else {
                    targetFile.writeText(ideFile.content)
                }
                syncedCount++
            }
        }
        return syncedCount
    }

    /**
     * Cleans the project's entire `build/` directory.
     */
    fun cleanBuildDirectory(project: IdeProject): Boolean {
        val buildRoot = getBuildRootDir(project)
        return if (buildRoot.exists()) buildRoot.deleteRecursively() else true
    }

    /**
     * Lists relative paths of all generated files under `build/` for diagnostics or UI sync.
     */
    fun collectBuildArtifactsPaths(dirs: BuildDirectories): List<String> {
        if (!dirs.buildRootDir.exists()) return emptyList()
        val rootPath = dirs.projectRootDir.absolutePath.trimEnd('/') + "/"
        return dirs.buildRootDir.walkTopDown()
            .filter { it.isFile }
            .map { it.absolutePath.removePrefix(rootPath) }
            .sorted()
            .toList()
    }
}

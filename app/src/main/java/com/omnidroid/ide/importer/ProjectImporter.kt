package com.omnidroid.ide.importer

import android.content.Context
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.*
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ZipEntryInfo(
    val path: String,
    val name: String,
    val size: Long,
    val compressedSize: Long,
    val isDirectory: Boolean
)

data class ImportResult(
    val project: IdeProject,
    val files: List<IdeFile>,
    val summaryMessage: String,
    val totalFilesExtracted: Int
)

object ProjectImporter {

    private val TEXT_EXTENSIONS = setOf(
        "kt", "java", "xml", "gradle", "kts", "dart", "rs", "toml", "lock", "yaml", "yml",
        "json", "md", "txt", "properties", "pro", "html", "css", "js", "cpp", "h"
    )

    private val IGNORED_DIRS = setOf(
        ".git", ".gradle", ".idea", "build", ".dart_tool", "target", "captures",
        "intermediates", "transforms", ".kotlin"
    )

    /**
     * Inspects a ZIP archive and lists all contained entries without extracting.
     */
    suspend fun inspectZip(zipFile: File): List<ZipEntryInfo> = withContext(Dispatchers.IO) {
        if (!zipFile.exists() || !zipFile.canRead()) {
            throw FileNotFoundException("ملف ZIP غير موجود أو تعذر الوصول إليه: ${zipFile.absolutePath}")
        }
        FileInputStream(zipFile).use { fis ->
            inspectZipStream(fis)
        }
    }

    private const val MAX_ZIP_ENTRIES = 5_000
    private const val MAX_SINGLE_ENTRY_BYTES = 32L * 1024L * 1024L
    private const val MAX_TOTAL_EXTRACTED_BYTES = 150L * 1024L * 1024L

    suspend fun inspectZipStream(inputStream: InputStream): List<ZipEntryInfo> = withContext(Dispatchers.IO) {
        val entries = mutableListOf<ZipEntryInfo>()
        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                if (entries.size >= MAX_ZIP_ENTRIES) {
                    throw SecurityException("ملف ZIP يتجاوز الحد الأقصى المسموح به من الملفات ($MAX_ZIP_ENTRIES).")
                }
                val cleanPath = entry.name.replace("\\", "/")
                val name = cleanPath.trimEnd('/').substringAfterLast('/')
                entries.add(
                    ZipEntryInfo(
                        path = cleanPath,
                        name = name.ifBlank { cleanPath },
                        size = entry.size.coerceAtLeast(0),
                        compressedSize = entry.compressedSize.coerceAtLeast(0),
                        isDirectory = entry.isDirectory
                    )
                )
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        entries
    }

    /**
     * Extracts a ZIP file into a destination directory and imports it as an IdeProject.
     */
    suspend fun extractAndImportZip(
        zipFile: File,
        targetDir: File,
        customName: String? = null
    ): ImportResult = withContext(Dispatchers.IO) {
        if (!zipFile.exists() || !zipFile.canRead()) {
            throw FileNotFoundException("ملف ZIP غير موجود: ${zipFile.absolutePath}")
        }
        FileInputStream(zipFile).use { fis ->
            extractAndImportZipStream(
                inputStream = fis,
                archiveDisplayName = zipFile.nameWithoutExtension,
                targetDir = targetDir,
                customName = customName
            )
        }
    }

    suspend fun extractAndImportZipStream(
        inputStream: InputStream,
        archiveDisplayName: String,
        targetDir: File,
        customName: String? = null
    ): ImportResult = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }

        val destCanonicalPath = targetDir.canonicalPath
        var extractedCount = 0
        var totalEntriesSeen = 0
        var totalBytesExtracted = 0L
        val buffer = ByteArray(8192)

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                totalEntriesSeen++
                if (totalEntriesSeen > MAX_ZIP_ENTRIES) {
                    throw SecurityException("تم إيقاف الاستخراج: ملف ZIP يتجاوز الحد الأقصى للملفات ($MAX_ZIP_ENTRIES).")
                }
                val targetFile = File(targetDir, entry.name)
                val targetCanonicalPath = targetFile.canonicalPath

                // Zip slip vulnerability protection
                if (!targetCanonicalPath.startsWith(destCanonicalPath + File.separator) &&
                    targetCanonicalPath != destCanonicalPath) {
                    throw SecurityException("محاولة استخراج غير آمنة خارج المجلد المستهدف: ${entry.name}")
                }

                if (entry.isDirectory) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    var entryBytes = 0L
                    FileOutputStream(targetFile).use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            entryBytes += read
                            totalBytesExtracted += read
                            if (entryBytes > MAX_SINGLE_ENTRY_BYTES || totalBytesExtracted > MAX_TOTAL_EXTRACTED_BYTES) {
                                throw SecurityException("تم إيقاف الاستخراج: حجم ملف ZIP بعد فك الضغط يتجاوز الحد الآمن.")
                            }
                            fos.write(buffer, 0, read)
                        }
                    }
                    extractedCount++
                }

                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val projectName = customName
            ?: archiveDisplayName.removeSuffix(".zip").ifBlank { "ImportedZipProject" }
        importDirectory(targetDir, projectName, extractedCount)
    }

    /**
     * Scans an existing directory and imports its source and resource files.
     */
    suspend fun importDirectory(
        directory: File,
        customName: String? = null,
        initialCount: Int = 0
    ): ImportResult = withContext(Dispatchers.IO) {
        if (!directory.exists() || !directory.isDirectory) {
            throw IllegalArgumentException("المسار المحدد ليس مجلداً صالحاً: ${directory.absolutePath}")
        }

        val projectName = customName ?: directory.name.ifBlank { "ImportedProject" }
        val allFiles = mutableListOf<File>()

        fun walkDir(dir: File) {
            val children = dir.listFiles() ?: return
            for (file in children) {
                if (file.isDirectory) {
                    if (file.name !in IGNORED_DIRS) {
                        walkDir(file)
                    }
                } else {
                    allFiles.add(file)
                }
            }
        }

        walkDir(directory)

        // Detect project type
        val hasFlutter = allFiles.any { it.name == "pubspec.yaml" }
        val cargoTomlFile = allFiles.find { it.name == "Cargo.toml" }
        val hasCargoToml = cargoTomlFile != null
        val hasManifest = allFiles.any { it.name == "AndroidManifest.xml" }
        val hasCompose = allFiles.any { file ->
            file.name.endsWith(".gradle.kts") || file.name.endsWith(".gradle")
        } && allFiles.any { file ->
            if (file.extension in listOf("kt", "kts", "gradle")) {
                try {
                    file.readText().contains("compose", ignoreCase = true)
                } catch (e: Exception) { false }
            } else false
        }

        val projectType = when {
            hasFlutter -> ProjectType.FLUTTER
            hasCargoToml && hasManifest -> ProjectType.RUST_ANDROID
            hasCargoToml -> {
                val tomlText = runCatching { cargoTomlFile?.readText().orEmpty() }.getOrDefault("")
                if (tomlText.contains("[lib]") || allFiles.any { it.name == "lib.rs" }) ProjectType.RUST_LIB
                else ProjectType.RUST_CLI
            }
            hasCompose -> ProjectType.COMPOSE
            hasManifest -> ProjectType.EMPTY_ACTIVITY
            else -> ProjectType.EMPTY_ACTIVITY
        }

        // Detect package name
        var detectedPkg = "com.omnidroid.${projectName.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
        val manifestFile = allFiles.find { it.name == "AndroidManifest.xml" }
        if (manifestFile != null) {
            try {
                val content = manifestFile.readText()
                val pkgRegex = Regex("""package\s*=\s*"([^"]+)"""")
                val match = pkgRegex.find(content)
                if (match != null) {
                    detectedPkg = match.groupValues[1]
                }
            } catch (_: Exception) {}
        }

        if (detectedPkg.isBlank()) {
            val sourceFile = allFiles.find { it.extension == "kt" || it.extension == "java" }
            if (sourceFile != null) {
                try {
                    val firstLines = sourceFile.useLines { lines ->
                        lines.take(10).toList()
                    }
                    val pkgLine = firstLines.find { it.trim().startsWith("package ") }
                    if (pkgLine != null) {
                        detectedPkg = pkgLine.removePrefix("package").removeSuffix(";").trim()
                    }
                } catch (_: Exception) {}
            }
        }

        val projectId = UUID.randomUUID().toString()
        val ideFiles = mutableListOf<IdeFile>()

        for (file in allFiles) {
            if (file.extension.lowercase() in TEXT_EXTENSIONS && file.length() < 1024 * 1024) { // max 1MB per source file
                try {
                    val relativePath = file.relativeTo(directory).path.replace("\\", "/")
                    val content = file.readText(Charsets.UTF_8)
                    val lang = Language.fromFileName(file.name)

                    ideFiles.add(
                        IdeFile(
                            id = UUID.randomUUID().toString(),
                            projectId = projectId,
                            name = file.name,
                            path = relativePath,
                            content = content,
                            language = lang
                        )
                    )
                } catch (_: Exception) {}
            }
        }

        // If no text files were found, inject basic starting manifest/code
        if (ideFiles.isEmpty()) {
            ideFiles.add(
                IdeFile(
                    id = UUID.randomUUID().toString(),
                    projectId = projectId,
                    name = "README.md",
                    path = "README.md",
                    content = "# $projectName\n\nتم استيراد هذا المشروع بنجاح من: ${directory.absolutePath}\n",
                    language = Language.MARKDOWN
                )
            )
        }

        val ideProject = IdeProject(
            id = projectId,
            name = projectName,
            packageName = detectedPkg,
            type = projectType,
            createdAt = System.currentTimeMillis()
        )

        ImportResult(
            project = ideProject,
            files = ideFiles,
            summaryMessage = "تم استيراد المشروع '$projectName' بنجاح (${ideFiles.size} ملفات كود وموارد)",
            totalFilesExtracted = if (initialCount > 0) initialCount else allFiles.size
        )
    }

    /**
     * Generates a sample project ZIP file in cache for easy testing and demonstration.
     */
    suspend fun createDemoProjectZip(context: Context): File = withContext(Dispatchers.IO) {
        val zipFile = File(context.cacheDir, "DemoComposeProject.zip")
        if (zipFile.exists()) {
            zipFile.delete()
        }

        val sampleFiles = mapOf(
            "app/src/main/AndroidManifest.xml" to """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.demo.importedapp">
    <application
        android:label="Demo Imported App"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>""",
            "app/src/main/java/com/demo/importedapp/MainActivity.kt" to """package com.demo.importedapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Text("مرحباً من المشروع المستورد في OmniDroid!")
            }
        }
    }
}""",
            "app/build.gradle.kts" to """plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.demo.importedapp"
    compileSdk = 35
}
dependencies {
    implementation(libs.androidx.core.ktx)
}""",
            "README.md" to "# Demo Compose Project\n\nمشروع أندرويد تجريبي لاختبار فك الضغط والاستيراد المباشر."
        )

        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
            for ((path, content) in sampleFiles) {
                val entry = ZipEntry(path)
                zos.putNextEntry(entry)
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }

        zipFile
    }
}

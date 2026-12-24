package com.omnidroid.ide.importer

import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ProjectZipExportReport(
    val archiveName: String,
    val fileCount: Int,
    val compressedBytes: Long,
    val sha256Hex: String,
    val outputPath: String? = null
)

object ProjectExporter {

    private val EXCLUDED_ROOT_PREFIXES = listOf("build/", ".gradle/", ".kotlin/")

    fun suggestedArchiveName(project: IdeProject): String {
        val clean = project.name
            .replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            .trim('_')
            .ifBlank { "OmniDroidProject" }
        return "$clean.zip"
    }

    suspend fun exportProjectToStream(
        project: IdeProject,
        files: List<IdeFile>,
        outputStream: OutputStream,
        archiveName: String = suggestedArchiveName(project),
        includeBuildOutputs: Boolean = false
    ): ProjectZipExportReport = withContext(Dispatchers.IO) {
        val bufferStream = ByteArrayOutputStream()
        val digest = MessageDigest.getInstance("SHA-256")
        val exportFiles = files.filter { file ->
            !file.isDirectory && (
                includeBuildOutputs ||
                    EXCLUDED_ROOT_PREFIXES.none { prefix ->
                        file.path.startsWith(prefix) || file.path.contains("/$prefix")
                    }
                )
        }

        var count = 0
        DigestOutputStream(bufferStream, digest).use { dos ->
            ZipOutputStream(BufferedOutputStream(dos)).use { zos ->
                // Write deterministic project manifest descriptor
                val metaJson = """
                    {
                      "name": "${project.name.replace("\"", "'")}",
                      "packageName": "${project.packageName}",
                      "type": "${project.type.name}",
                      "minSdk": ${project.minSdk},
                      "targetSdk": ${project.targetSdk},
                      "exportedAt": ${System.currentTimeMillis()}
                    }
                """.trimIndent()
                zos.putNextEntry(ZipEntry(".omnidroid-project.json"))
                zos.write(metaJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                count++

                val seenPaths = mutableSetOf(".omnidroid-project.json")
                for (f in exportFiles) {
                    val cleanPath = f.path.trimStart('/').replace("\\", "/")
                    if (cleanPath.isBlank() || !seenPaths.add(cleanPath)) continue
                    zos.putNextEntry(ZipEntry(cleanPath))
                    zos.write(f.content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                    count++
                }
            }
        }

        val zipBytes = bufferStream.toByteArray()
        outputStream.use { os ->
            os.write(zipBytes)
            os.flush()
        }

        val shaHex = digest.digest().joinToString("") { "%02x".format(it) }
        ProjectZipExportReport(
            archiveName = archiveName,
            fileCount = count,
            compressedBytes = zipBytes.size.toLong(),
            sha256Hex = shaHex
        )
    }

    suspend fun exportProjectToFile(
        project: IdeProject,
        files: List<IdeFile>,
        targetFile: File,
        includeBuildOutputs: Boolean = false
    ): ProjectZipExportReport = withContext(Dispatchers.IO) {
        targetFile.parentFile?.mkdirs()
        val report = FileOutputStream(targetFile).use { fos ->
            exportProjectToStream(
                project = project,
                files = files,
                outputStream = fos,
                archiveName = targetFile.name,
                includeBuildOutputs = includeBuildOutputs
            )
        }
        report.copy(outputPath = targetFile.absolutePath)
    }
}

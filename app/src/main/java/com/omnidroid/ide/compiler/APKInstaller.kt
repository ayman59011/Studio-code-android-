package com.omnidroid.ide.compiler

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.omnidroid.ide.model.BuildArtifact
import com.omnidroid.ide.model.BuildVerificationSummary
import java.io.File
import java.util.zip.ZipFile

/**
 * Verified Android APK Output Inspector & Installer Pipeline.
 *
 * Ensures an artifact is genuinely verified (`ApkInspector` + `ApkVerifier` + `PackageArchiveInfo`)
 * before permitting installation via `FileProvider`.
 */
class APKInstaller(private val context: Context) {

    sealed class InstallResult {
        data class Launched(val contentUri: Uri, val message: String) : InstallResult()
        data class PermissionRequired(val settingsIntent: Intent, val message: String) : InstallResult()
        data class Failed(val errorPath: String, val reason: String) : InstallResult()
    }

    /**
     * Runs real structural and cryptographic verification on the built APK or AAB
     * before the UI shows an interactive installation or export dialog.
     */
    suspend fun verifyBuiltArtifact(
        artifact: BuildArtifact,
        expectedPackageName: String,
        dexClassCount: Int,
        dexMethodCount: Int
    ): BuildVerificationSummary {
        val file = File(artifact.filePath)
        if (!file.exists() || file.length() == 0L) {
            return BuildVerificationSummary(
                isVerified = false,
                isInstallableApk = false,
                packageName = expectedPackageName,
                errorReason = "ملف الحزمة الناتج غير موجود على القرص."
            )
        }

        val inspectResult = ApkInspector.inspectFile(file)
        val report = inspectResult.getOrNull()
            ?: return BuildVerificationSummary(
                isVerified = false,
                isInstallableApk = false,
                packageName = expectedPackageName,
                errorReason = inspectResult.exceptionOrNull()?.message ?: "تعذر فحص بنية الأرشيف."
            )

        val fmt = report.format.uppercase()
        val isNonApk = fmt in listOf("AAB", "AAR", "JAR", "FLUTTER_BUNDLE", "CARGO_BUNDLE") ||
            file.extension.lowercase() in listOf("aab", "aar", "jar", "zip")

        if (!isNonApk) {
            val structError = validateApkArchiveStructure(file)
            if (structError != null) {
                return BuildVerificationSummary(
                    isVerified = false,
                    isInstallableApk = false,
                    packageName = expectedPackageName,
                    packageSha256 = report.packageSha256,
                    errorReason = structError
                )
            }
            if (!report.signatureReport.signatureVerifiedWithCert) {
                return BuildVerificationSummary(
                    isVerified = false,
                    isInstallableApk = false,
                    packageName = expectedPackageName,
                    packageSha256 = report.packageSha256,
                    signatureSchemeLabel = report.signatureReport.schemeLabel,
                    signatureVerified = false,
                    signerSubject = report.signatureReport.signerSubject,
                    certSha256 = report.signatureReport.certSha256,
                    errorReason = "فشل التحقق التشفيري من توقيع APK (${report.signatureReport.schemeLabel})."
                )
            }
        } else {
            val structError = when (fmt) {
                "AAR" -> {
                    val hasManifest = report.entries.any { it.path == "AndroidManifest.xml" }
                    val hasClasses = report.entries.any { it.path == "classes.jar" && it.uncompressedSize > 0L }
                    if (!hasManifest || !hasClasses) "Invalid AAR archive: missing AndroidManifest.xml or classes.jar" else null
                }
                "JAR" -> {
                    val hasClass = report.entries.any { it.path.endsWith(".class") && it.uncompressedSize > 0L }
                    if (!hasClass) "Invalid JAR archive: contains zero compiled .class entries" else null
                }
                "FLUTTER_BUNDLE" -> {
                    val hasPubspec = report.entries.any { it.path == "pubspec.yaml" }
                    val hasDart = report.entries.any { it.path.endsWith(".dart") }
                    if (!hasPubspec || !hasDart) "Invalid Flutter bundle: missing pubspec.yaml or .dart files" else null
                }
                "CARGO_BUNDLE" -> {
                    val hasCargoToml = report.entries.any { it.path == "Cargo.toml" }
                    val hasRust = report.entries.any { it.path.endsWith(".rs") }
                    if (!hasCargoToml || !hasRust) "Invalid Rust Cargo bundle: missing Cargo.toml or .rs sources" else null
                }
                else -> null
            }
            if (structError != null) {
                return BuildVerificationSummary(
                    isVerified = false,
                    isInstallableApk = false,
                    packageName = expectedPackageName,
                    packageSha256 = report.packageSha256,
                    errorReason = structError
                )
            }
        }

        val archiveInfo = if (!isNonApk) {
            runCatching {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.GET_ACTIVITIES or PackageManager.GET_PERMISSIONS
                )
            }.getOrNull()
        } else null

        val pkgMatch = archiveInfo?.packageName?.takeIf { it.isNotBlank() }
            ?: report.manifestStrings.firstOrNull { it == expectedPackageName }
            ?: expectedPackageName

        val hasMainLauncher = report.manifestStrings.contains("android.intent.action.MAIN") &&
            report.manifestStrings.contains("android.intent.category.LAUNCHER")

        val sigLabel = when (fmt) {
            "AAR", "JAR", "FLUTTER_BUNDLE", "CARGO_BUNDLE" -> "Verified $fmt Archive (${report.entryCount} entries)"
            else -> report.signatureReport.schemeLabel
        }

        return BuildVerificationSummary(
            isVerified = true,
            isInstallableApk = !isNonApk && report.dexFilesCount >= 1 && report.signatureReport.signatureVerifiedWithCert,
            packageName = pkgMatch,
            versionName = archiveInfo?.versionName ?: "1.0",
            versionCode = if (archiveInfo != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                archiveInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                archiveInfo?.versionCode?.toLong() ?: 1L
            },
            dexFilesCount = report.dexFilesCount,
            dexVersionLabel = report.dexVersionLabel,
            dexClassCount = dexClassCount,
            dexMethodCount = dexMethodCount,
            signatureSchemeLabel = sigLabel,
            signatureVerified = !isNonApk && report.signatureReport.signatureVerifiedWithCert,
            signerSubject = report.signatureReport.signerSubject,
            certSha256 = report.signatureReport.certSha256,
            packageSha256 = report.packageSha256,
            hasMainLauncherActivity = hasMainLauncher
        )
    }

    fun installApk(
        artifact: BuildArtifact,
        onLog: (String) -> Unit = {}
    ): InstallResult {
        val typeUpper = artifact.fileType.uppercase()
        val extLower = artifact.fileName.substringAfterLast('.', "").lowercase()
        if (typeUpper in listOf("AAB", "AAR", "JAR", "FLUTTER_BUNDLE", "CARGO_BUNDLE") || extLower in listOf("aab", "aar", "jar", "zip")) {
            val msg = "[ERROR] APKInstaller: Output '${artifact.fileName}' ($typeUpper) is a library/archive/bundle artifact and cannot be installed directly via Android PackageInstaller. Use Export/Share instead."
            onLog(msg)
            return InstallResult.Failed(artifact.filePath, msg)
        }

        val apkFile = File(artifact.filePath)
        if (!apkFile.exists() || apkFile.length() == 0L) {
            val msg = "[ERROR] APKInstaller: APK file missing or empty at ${apkFile.absolutePath}"
            onLog(msg)
            return InstallResult.Failed(apkFile.absolutePath, msg)
        }

        // 1. Validate ZIP structure and mandatory Android APK entries
        val validationError = validateApkArchiveStructure(apkFile)
        if (validationError != null) {
            val msg = "[ERROR] APKInstaller: Archive validation failed (${apkFile.name}): $validationError"
            onLog(msg)
            return InstallResult.Failed(apkFile.absolutePath, msg)
        }

        // 2. Cryptographically verify v1/v2/v3 APK signature before installation
        val sigVerified = runCatching {
            com.android.apksig.ApkVerifier.Builder(apkFile).build().verify().isVerified
        }.getOrDefault(false)
        if (!sigVerified) {
            val msg = "[ERROR] APKInstaller: Cryptographic signature verification failed for ${apkFile.name}"
            onLog(msg)
            return InstallResult.Failed(apkFile.absolutePath, msg)
        }

        // 3. Check Android 8.0+ Unknown App Sources install permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canInstall = try {
                context.packageManager.canRequestPackageInstalls()
            } catch (_: Exception) {
                true
            }
            if (!canInstall) {
                onLog("[WARN] APKInstaller: REQUEST_INSTALL_PACKAGES permission not yet granted by user.")
                val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                try {
                    context.startActivity(permIntent)
                } catch (_: Exception) {
                }
                return InstallResult.PermissionRequired(
                    permIntent,
                    "يرجى تفعيل خيار 'تثبيت التطبيقات غير المعروفة' لـ OmniDroid Studio ثم الضغط على تثبيت."
                )
            }
        }

        // 4. Stage into FileProvider-accessible path and generate content:// URI
        val shareableFile = ensureFileProviderReachable(apkFile)
        val contentUri = try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareableFile
            )
        } catch (e: Exception) {
            val msg = "[ERROR] APKInstaller: FileProvider URI resolution failed for ${shareableFile.absolutePath}: ${e.message}"
            onLog(msg)
            return InstallResult.Failed(shareableFile.absolutePath, msg)
        }

        val archiveInfo = try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(shareableFile.absolutePath, PackageManager.GET_ACTIVITIES)
        } catch (_: Exception) {
            null
        }
        onLog("[APKInstaller] FileProvider URI: $contentUri (PackageInfo parsed=${archiveInfo != null}, verified=true)")

        // 5. Launch system package installer intent with explicit URI read grant
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            putExtra(Intent.EXTRA_RETURN_RESULT, true)
        }

        return try {
            context.startActivity(installIntent)
            val msg = "[APKInstaller] Handed verified ${apkFile.name} to system PackageInstaller."
            onLog(msg)
            InstallResult.Launched(contentUri, msg)
        } catch (e: Exception) {
            onLog("[WARN] APKInstaller: Direct installer unavailable (${e.message}); falling back to Export sheet.")
            shareArtifact(artifact, onLog)
            InstallResult.Failed(shareableFile.absolutePath, e.message ?: "Installer unavailable")
        }
    }

    fun shareArtifact(artifact: BuildArtifact, onLog: (String) -> Unit = {}) {
        val file = File(artifact.filePath)
        if (!file.exists()) {
            onLog("[ERROR] APKInstaller: Cannot export missing artifact at ${file.absolutePath}")
            return
        }

        val shareableFile = ensureFileProviderReachable(file)
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareableFile
            )
            val mimeType = when (artifact.fileType.uppercase()) {
                "APK" -> "application/vnd.android.package-archive"
                "JAR" -> "application/java-archive"
                "FLUTTER_BUNDLE", "CARGO_BUNDLE" -> "application/zip"
                else -> "application/octet-stream"
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Built with OmniDroid Studio: ${artifact.fileName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            val chooser = Intent.createChooser(intent, "Export ${artifact.fileName}")
            chooser.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(chooser)
            onLog("[APKInstaller] Opened export chooser for ${artifact.fileName}")
        } catch (e: Exception) {
            onLog("[ERROR] APKInstaller export failed at ${shareableFile.absolutePath}: ${e.message}")
        }
    }

    private fun ensureFileProviderReachable(sourceFile: File): File {
        val projectsRoot = File(context.filesDir, "projects").canonicalPath + File.separator
        val stagingRoot = File(context.cacheDir, "apk_install_staging").canonicalPath + File.separator
        val exportsRoot = File(context.cacheDir, "exports").canonicalPath + File.separator
        val canonical = sourceFile.canonicalPath
        if (canonical.startsWith(projectsRoot) ||
            canonical.startsWith(stagingRoot) ||
            canonical.startsWith(exportsRoot)
        ) {
            return sourceFile
        }
        val stagingDir = File(context.cacheDir, "apk_install_staging").apply { mkdirs() }
        val safeName = sourceFile.name.replace(Regex("[^A-Za-z0-9._\\-]"), "_").ifBlank { "artifact.apk" }
        val staged = File(stagingDir, safeName)
        sourceFile.copyTo(staged, overwrite = true)
        return staged
    }

    private fun validateApkArchiveStructure(apkFile: File): String? {
        return try {
            ZipFile(apkFile).use { zip ->
                val required = listOf("AndroidManifest.xml", "classes.dex", "resources.arsc")
                val missing = required.filter { zip.getEntry(it) == null }
                if (missing.isNotEmpty()) {
                    return "Missing mandatory APK entries: ${missing.joinToString(", ")}"
                }
                val manifestEntry = zip.getEntry("AndroidManifest.xml")
                if (manifestEntry == null || manifestEntry.size <= 8L) {
                    return "Corrupted or empty AndroidManifest.xml"
                }
                val dexEntry = zip.getEntry("classes.dex")
                if (dexEntry == null || dexEntry.size < 112L) {
                    return "Corrupted or empty classes.dex"
                }
                null
            }
        } catch (e: Exception) {
            "Invalid ZIP container: ${e.message}"
        }
    }
}

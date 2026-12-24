package com.omnidroid.ide.sdk

import java.io.File
import java.util.Locale

enum class SdkPackageType(val displayName: String, val arabicName: String) {
    ANDROID_SDK("Android SDK Platforms", "منصات Android SDK (android.jar)"),
    ANDROID_TOOLS("Android Build & Platform Tools", "أدوات البناء والمنصة (Build-Tools / ADB)"),
    ANDROIDX_JETPACK("AndroidX & Jetpack Libraries", "مكتبات AndroidX و Material و Compose"),
    JAVA_JDK("Java OpenJDK", "بيئة تشغيل ومترجم Java"),
    KOTLIN_COMPILER("Kotlin Compiler & K2", "مترجم Kotlin ومحرك K2 والمكتبات"),
    NATIVE_NDK("Android NDK & CMake", "أدوات التطوير الأصلية (C/C++ NDK)"),
    GRADLE("Gradle Distribution", "نظام ومحرك البناء Gradle"),
    FLUTTER_DART("Flutter & Dart SDK", "حزم Flutter ولغة Dart"),
    RUST_TOOLCHAIN("Rust & Cargo Toolchain", "مترجم Rust وأدوات Cargo وحزم Android NDK"),
    XML_TOOLS("Resource, AAPT2 & DEX Tools", "أدوات AAPT2 و D8/R8 والتوقيع")
}

enum class SdkInstallStatus {
    NOT_INSTALLED,
    DOWNLOADING,
    EXTRACTING,
    INSTALLED,
    UPDATE_AVAILABLE,
    FAILED
}

data class SdkVersionOption(
    val version: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val isRecommended: Boolean = false,
    val releaseNotes: String = "",
    val additionalUrls: List<String> = emptyList(),
    val fallbackUrls: List<String> = emptyList()
) {
    fun formatSize(): String {
        return when {
            sizeBytes >= 1_000_000_000L -> String.format(Locale.US, "%.2f GB", sizeBytes / 1_000_000_000.0)
            sizeBytes >= 1_000_000L -> String.format(Locale.US, "%.1f MB", sizeBytes / 1_000_000.0)
            sizeBytes >= 1_000L -> "${sizeBytes / 1_000} KB"
            else -> "$sizeBytes B"
        }
    }
}

data class SdkPackageDefinition(
    val id: String,
    val name: String,
    val arabicTitle: String,
    val type: SdkPackageType,
    val description: String,
    val officialWebsite: String,
    val versions: List<SdkVersionOption>,
    val defaultVersion: String,
    val isEssentialForBuild: Boolean = false
)

data class InstalledPackageRecord(
    val id: String,
    val version: String,
    val installPath: String,
    val sizeBytes: Long,
    val installTimestamp: Long,
    val customUrlUsed: String? = null,
    val fileCount: Int = 0,
    val jarCount: Int = 0
)

data class PackageDiskDetails(
    val packageId: String,
    val path: String,
    val actualBytes: Long,
    val fileCount: Int,
    val jarCount: Int,
    val hasAndroidJar: Boolean
)

data class SdkDownloadProgress(
    val packageId: String,
    val version: String,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val progress: Float = 0f,
    val statusText: String = "",
    val isExtracting: Boolean = false
)

/**
 * Classpath and symbol index extracted directly from real SDK JAR/ZIP archives on disk.
 */
data class SdkToolchainIndex(
    val androidJarFile: File?,
    val kotlinStdlibJars: List<File>,
    val customProjectLibs: List<File>,
    val ecjAvailable: Boolean,
    val r8Available: Boolean,
    val apksigAvailable: Boolean,
    val indexedClasses: Set<String>,
    val indexedPackages: Set<String>,
    val diskSizeBytes: Long,
    val extraSdkJars: List<File> = emptyList(),
    val installedPackageCount: Int = 0
)

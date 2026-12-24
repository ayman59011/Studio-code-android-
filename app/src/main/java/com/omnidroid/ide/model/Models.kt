package com.omnidroid.ide.model

import androidx.compose.ui.graphics.Color

enum class Language(val extension: String, val displayName: String, val iconColor: Color) {
    KOTLIN("kt", "Kotlin", Color(0xFFB388FF)),      // 🟣 Purple
    XML("xml", "XML", Color(0xFFFF9E80)),          // 🟠 Orange
    JAVA("java", "Java", Color(0xFFD7CCC8)),        // 🟤 Brownish
    DART("dart", "Flutter/Dart", Color(0xFF80D8FF)),// 🔵 Cyan/Blue
    RUST("rs", "Rust", Color(0xFFDEA584)),          // 🦀 Terracotta / Rust
    GRADLE("gradle", "Gradle", Color(0xFF80CBC4)),
    GRADLE_KTS("gradle.kts", "Gradle KTS", Color(0xFF80CBC4)),
    JSON("json", "JSON", Color(0xFFFFE082)),
    MARKDOWN("md", "Markdown", Color(0xFFCFD8DC)),
    OTHER("txt", "Text", Color(0xFF90A4AE));

    companion object {
        fun fromFileName(name: String): Language {
            val lower = name.lowercase()
            return when {
                lower.endsWith(".kt") -> KOTLIN
                lower.endsWith(".xml") -> XML
                lower.endsWith(".java") -> JAVA
                lower.endsWith(".dart") -> DART
                lower.endsWith(".rs") -> RUST
                lower.endsWith(".gradle.kts") -> GRADLE_KTS
                lower.endsWith(".gradle") -> GRADLE
                lower.endsWith(".json") -> JSON
                lower.endsWith(".md") -> MARKDOWN
                else -> OTHER
            }
        }
    }
}

enum class ProjectType(val displayName: String, val iconEmoji: String) {
    COMPOSE("Jetpack Compose App", "🚀"),
    EMPTY_ACTIVITY("Empty Activity", "📱"),
    FLUTTER("Flutter Cross-Platform", "🦋"),
    BOTTOM_NAV("Bottom Navigation App", "🧭"),
    NAV_DRAWER("Navigation Drawer App", "🗂️"),
    TABS_PAGER("Tabbed Dashboard", "📑"),
    LOGIN_AUTH("Login & Dashboard", "🔐"),
    SETTINGS_APP("Notes & Settings", "⚙️"),
    ADMOB("Admob Banner", "💰"),
    GAME("Android Game", "🎮"),
    LIBRARY("Android Library", "📚"),
    ANDROIDX("AndroidX Project", "⚡"),
    JAVA_APP("Java Application", "☕"),
    JAVA_LIB("Java Library", "📦"),
    LIBGDX("Libgdx 2D Game", "👾"),
    SPLASH("Splash Screen", "✨"),
    VIEW_BINDING("ViewBinding", "🔗"),
    RUST_CLI("Rust CLI App", "🦀"),
    RUST_LIB("Rust Library Crate", "📦"),
    RUST_ANDROID("Rust Android JNI", "🦀");

    val isPureRust: Boolean
        get() = this == RUST_CLI || this == RUST_LIB

    val isRustProject: Boolean
        get() = this == RUST_CLI || this == RUST_LIB || this == RUST_ANDROID

    companion object {
        fun fromTemplateId(id: String): ProjectType = when (id.lowercase()) {
            "admob" -> ADMOB
            "compose" -> COMPOSE
            "bottom_nav" -> BOTTOM_NAV
            "nav_drawer" -> NAV_DRAWER
            "tabs_pager" -> TABS_PAGER
            "login_auth" -> LOGIN_AUTH
            "settings_app" -> SETTINGS_APP
            "library" -> LIBRARY
            "game" -> GAME
            "empty" -> EMPTY_ACTIVITY
            "androidx" -> ANDROIDX
            "java_lib" -> JAVA_LIB
            "java_app" -> JAVA_APP
            "viewbinding" -> VIEW_BINDING
            "splash" -> SPLASH
            "libgdx" -> LIBGDX
            "flutter" -> FLUTTER
            "rust_cli" -> RUST_CLI
            "rust_lib" -> RUST_LIB
            "rust_android" -> RUST_ANDROID
            else -> EMPTY_ACTIVITY
        }
    }
}

data class IdeFile(
    val id: String,
    val projectId: String,
    val name: String,
    val path: String,
    val content: String,
    val isDirectory: Boolean = false,
    val language: Language = Language.fromFileName(name)
)

data class IdeProject(
    val id: String,
    val name: String,
    val packageName: String,
    val type: ProjectType,
    val createdAt: Long = System.currentTimeMillis(),
    val targetSdk: Int = 34,
    val minSdk: Int = 24
)

enum class DiagnosticSeverity {
    ERROR, WARNING, INFO
}

data class Diagnostic(
    val line: Int,
    val column: Int,
    val message: String,
    val severity: DiagnosticSeverity,
    val quickFix: String? = null,
    val file: String = ""
)

enum class BuildType {
    DEBUG_APK,
    RELEASE_APK,
    AAB_BUNDLE
}

enum class BuildStatus {
    IDLE,
    BUILDING,
    SUCCESS,
    FAILED
}

data class BuildStep(
    val name: String,
    val description: String,
    val durationMs: Long = 0,
    val status: BuildStepStatus = BuildStepStatus.PENDING
)

enum class BuildStepStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    FAILED
}

data class BuildArtifact(
    val fileName: String,
    val fileType: String,
    val sizeBytes: Long,
    val filePath: String,
    val buildType: BuildType,
    val timestamp: Long = System.currentTimeMillis()
)

data class BuildVerificationSummary(
    val isVerified: Boolean,
    val packageName: String? = null,
    val versionName: String? = null,
    val versionCode: Long = 1L,
    val dexFilesCount: Int = 0,
    val dexVersionLabel: String? = null,
    val dexClassCount: Int = 0,
    val dexMethodCount: Int = 0,
    val signatureSchemeLabel: String = "",
    val signatureVerified: Boolean = false,
    val signerSubject: String? = null,
    val certSha256: String? = null,
    val packageSha256: String = "",
    val hasMainLauncherActivity: Boolean = false,
    val isInstallableApk: Boolean = false,
    val errorReason: String? = null
)

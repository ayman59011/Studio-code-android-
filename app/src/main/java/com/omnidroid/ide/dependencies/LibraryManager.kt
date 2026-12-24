package com.omnidroid.ide.dependencies

import com.omnidroid.ide.model.IdeFile

data class MavenArtifact(
    val groupId: String,
    val artifactId: String,
    val version: String,
    val description: String,
    val category: String,
    val isFlutter: Boolean = false,
    val isRust: Boolean = false,
    val cargoFeatures: String = ""
) {
    val coordinate: String get() = "$groupId:$artifactId:$version"
    val gradleImplementation: String get() = "implementation(\"$coordinate\")"
    val pubspecEntry: String get() = "  $artifactId: ^$version"
    val cargoTomlEntry: String
        get() = if (cargoFeatures.isNotBlank()) {
            "$artifactId = { version = \"$version\", features = [$cargoFeatures] }"
        } else {
            "$artifactId = \"$version\""
        }
}

object LibraryManager {

    val POPULAR_LIBRARIES: List<MavenArtifact> = listOf(
        // Jetpack Compose & UI
        MavenArtifact("androidx.compose.material3", "material3", "1.2.1", "Material Design 3 Compose components", "Compose UI"),
        MavenArtifact("androidx.compose.ui", "ui", "1.6.4", "Core Compose UI rendering library", "Compose UI"),
        MavenArtifact("androidx.navigation", "navigation-compose", "2.7.7", "Type-safe Jetpack Navigation for Compose", "Compose UI"),
        MavenArtifact("io.coil-kt", "coil-compose", "2.6.0", "Asynchronous image loader for Compose", "Compose UI"),
        MavenArtifact("com.google.android.material", "material", "1.11.0", "Android Material Components library", "Classic UI"),
        MavenArtifact("androidx.appcompat", "appcompat", "1.6.1", "AndroidX AppCompat backwards compatibility", "Classic UI"),
        MavenArtifact("androidx.constraintlayout", "constraintlayout", "2.1.4", "ConstraintLayout flexible layout manager", "Classic UI"),

        // Google Ads & Monetization
        MavenArtifact("com.google.android.gms", "play-services-ads", "23.0.0", "Google Mobile Ads (AdMob) SDK", "Google Services"),
        MavenArtifact("com.google.android.ump", "user-messaging-platform", "2.2.0", "Google Consent Management Platform (UMP)", "Google Services"),

        // LibGDX Game Engine
        MavenArtifact("com.badlogicgames.gdx", "gdx", "1.12.1", "LibGDX Core 2D/3D Game Development Framework", "Game Engine"),
        MavenArtifact("com.badlogicgames.gdx", "gdx-backend-android", "1.12.1", "LibGDX Android Backend for OpenGL ES", "Game Engine"),
        MavenArtifact("com.badlogicgames.gdx", "gdx-box2d", "1.12.1", "LibGDX Box2D 2D Physics Engine", "Game Engine"),

        // Firebase & Analytics
        MavenArtifact("com.google.firebase", "firebase-analytics-ktx", "21.6.1", "Firebase Analytics Kotlin SDK", "Firebase"),
        MavenArtifact("com.google.firebase", "firebase-firestore-ktx", "24.11.0", "Firebase Cloud Firestore database", "Firebase"),
        MavenArtifact("com.google.firebase", "firebase-auth-ktx", "22.3.1", "Firebase Authentication SDK", "Firebase"),

        // Architecture & Coroutines
        MavenArtifact("androidx.lifecycle", "lifecycle-viewmodel-compose", "2.7.0", "ViewModel utilities for Compose", "Architecture"),
        MavenArtifact("androidx.lifecycle", "lifecycle-runtime-ktx", "2.7.0", "Lifecycle coroutines and scope", "Architecture"),
        MavenArtifact("androidx.work", "work-runtime-ktx", "2.9.0", "Android WorkManager background jobs", "Architecture"),
        MavenArtifact("org.jetbrains.kotlinx", "kotlinx-coroutines-android", "1.8.0", "Kotlin Coroutines for Android UI thread", "Architecture"),
        MavenArtifact("org.jetbrains.kotlinx", "kotlinx-serialization-json", "1.6.3", "Kotlin multiplatform JSON serialization", "Architecture"),

        // Networking & API
        MavenArtifact("com.squareup.retrofit2", "retrofit", "2.11.0", "Type-safe HTTP client for Android and Java", "Networking"),
        MavenArtifact("com.squareup.retrofit2", "converter-gson", "2.11.0", "Retrofit Gson JSON converter", "Networking"),
        MavenArtifact("com.google.code.gson", "gson", "2.10.1", "Google Gson JSON serialization/deserialization", "Networking"),
        MavenArtifact("com.squareup.okhttp3", "okhttp", "4.12.0", "Fast HTTP & WebSocket client", "Networking"),
        MavenArtifact("com.squareup.okhttp3", "logging-interceptor", "4.12.0", "OkHttp request/response HTTP logging", "Networking"),

        // Local Storage & Database
        MavenArtifact("androidx.room", "room-runtime", "2.6.1", "Room SQLite database abstraction layer", "Database"),
        MavenArtifact("androidx.room", "room-ktx", "2.6.1", "Room Kotlin extensions and Coroutine Flow support", "Database"),
        MavenArtifact("androidx.datastore", "datastore-preferences", "1.0.0", "Modern replacement for SharedPreferences", "Database"),

        // Flutter Packages
        MavenArtifact("flutter", "provider", "6.1.2", "State management wrapper for Flutter widgets", "Flutter", isFlutter = true),
        MavenArtifact("flutter", "http", "1.2.1", "Composable, multi-platform HTTP requests for Dart", "Flutter", isFlutter = true),
        MavenArtifact("flutter", "shared_preferences", "2.2.2", "Flutter persistent key-value storage", "Flutter", isFlutter = true),
        MavenArtifact("flutter", "flutter_bloc", "8.1.5", "Predictable state management library for Dart", "Flutter", isFlutter = true),
        MavenArtifact("flutter", "cached_network_image", "3.3.1", "Flutter image caching library", "Flutter", isFlutter = true),

        // Rust Crates (crates.io)
        MavenArtifact("crates.io", "serde", "1.0.217", "Generic serialization/deserialization framework for Rust", "Serialization", isRust = true, cargoFeatures = "\"derive\""),
        MavenArtifact("crates.io", "serde_json", "1.0.135", "Strongly typed JSON parsing and serialization in Rust", "Serialization", isRust = true),
        MavenArtifact("crates.io", "toml", "0.8.19", "Native TOML encoder and decoder for Rust", "Serialization", isRust = true),
        MavenArtifact("crates.io", "chrono", "0.4.39", "Date and time handling library for Rust", "Serialization", isRust = true),
        MavenArtifact("crates.io", "tokio", "1.43.0", "Event-driven non-blocking asynchronous I/O runtime", "Async & Web", isRust = true, cargoFeatures = "\"full\""),
        MavenArtifact("crates.io", "reqwest", "0.12.12", "Ergonomic async and blocking HTTP client", "Async & Web", isRust = true, cargoFeatures = "\"json\""),
        MavenArtifact("crates.io", "axum", "0.8.1", "Ergonomic and modular web application framework", "Async & Web", isRust = true),
        MavenArtifact("crates.io", "futures", "0.3.31", "Zero-cost futures and streams abstractions", "Async & Web", isRust = true),
        MavenArtifact("crates.io", "rayon", "1.10.0", "Simple work-stealing data parallelism for Rust", "Async & Web", isRust = true),
        MavenArtifact("crates.io", "anyhow", "1.0.95", "Flexible trait-object Result error handling", "CLI & Errors", isRust = true),
        MavenArtifact("crates.io", "thiserror", "2.0.11", "Derive macros for idiomatic custom Error enums", "CLI & Errors", isRust = true),
        MavenArtifact("crates.io", "clap", "4.5.27", "Command Line Argument Parser with derive macros", "CLI & Errors", isRust = true, cargoFeatures = "\"derive\""),
        MavenArtifact("crates.io", "log", "0.4.25", "Lightweight logging facade for Rust libraries & binaries", "CLI & Errors", isRust = true),
        MavenArtifact("crates.io", "rand", "0.8.5", "Random number generators and probability distributions", "CLI & Errors", isRust = true),
        MavenArtifact("crates.io", "jni", "0.21.1", "Safe Rust bindings to the Java Native Interface (Android)", "Android JNI", isRust = true),
        MavenArtifact("crates.io", "ndk", "0.9.0", "Safe Rust bindings to Android NDK system libraries", "Android JNI", isRust = true),
        MavenArtifact("crates.io", "android_logger", "0.14.1", "Logging backend directing Rust logs to Android logcat", "Android JNI", isRust = true)
    )

    fun createCustomArtifact(coordinate: String, isRustProject: Boolean = false): MavenArtifact? {
        val raw = coordinate.trim()
        if (isRustProject) {
            val cleaned = raw.replace("\"", "").replace("'", "")
            val (name, ver) = when {
                cleaned.contains("=") -> {
                    val left = cleaned.substringBefore("=").trim()
                    val right = cleaned.substringAfter("=").trim().ifBlank { "*" }
                    left to right
                }
                cleaned.contains(":") -> {
                    val parts = cleaned.split(":")
                    val crateName = if (parts.size >= 3 && parts[0] == "crates.io") parts[1].trim() else parts[0].trim()
                    val crateVer = if (parts.size >= 3 && parts[0] == "crates.io") parts[2].trim() else parts.getOrNull(1)?.trim().orEmpty()
                    crateName to crateVer
                }
                else -> return null
            }
            if (name.isBlank() || ver.isBlank()) return null
            return MavenArtifact("crates.io", name, ver, "User-added crates.io dependency", "Custom", isRust = true)
        }
        val parts = raw.split(":")
        if (parts.size < 3) return null
        val group = parts[0].trim()
        val artifact = parts[1].trim()
        val version = parts[2].trim()
        if (group.isBlank() || artifact.isBlank() || version.isBlank()) return null
        return MavenArtifact(group, artifact, version, "User-added custom dependency", "Custom")
    }

    fun appendImplementationLibraryJson(currentJson: String, artifact: MavenArtifact): String {
        return try {
            val entry = """{"group":"${artifact.groupId}","name":"${artifact.artifactId}","version":"${artifact.version}"}"""
            val trimmed = currentJson.trim()
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                val inner = trimmed.substring(1, trimmed.length - 1).trim()
                if (inner.isBlank()) "[\n  $entry\n]"
                else "[\n  $inner,\n  $entry\n]"
            } else {
                "[\n  $entry\n]"
            }
        } catch (_: Exception) {
            currentJson
        }
    }

    fun searchLibraries(
        query: String,
        isFlutterProject: Boolean = false,
        isRustProject: Boolean = false
    ): List<MavenArtifact> {
        val baseList = POPULAR_LIBRARIES.filter {
            when {
                isRustProject -> it.isRust
                isFlutterProject -> it.isFlutter
                else -> !it.isFlutter && !it.isRust
            }
        }
        if (query.isBlank()) return baseList

        val q = query.lowercase().trim()
        return baseList.filter {
            it.groupId.lowercase().contains(q) ||
                it.artifactId.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.category.lowercase().contains(q)
        }
    }

    fun injectDependency(
        buildFile: IdeFile,
        artifact: MavenArtifact
    ): Pair<IdeFile, Boolean> {
        val content = buildFile.content

        if (artifact.isRust || buildFile.name == "Cargo.toml") {
            if (Regex("""^\s*${Regex.escape(artifact.artifactId)}\s*=""", RegexOption.MULTILINE).containsMatchIn(content)) {
                return Pair(buildFile, false)
            }
            val depSectionRegex = Regex("""(?m)^\s*\[dependencies\]\s*$""")
            val match = depSectionRegex.find(content)
            val newContent = if (match != null) {
                val insertPos = match.range.last + 1
                val prefix = content.substring(0, insertPos)
                val suffix = content.substring(insertPos)
                val sep = if (prefix.endsWith("\n")) "" else "\n"
                val tailSep = if (suffix.startsWith("\n") || suffix.isEmpty()) "" else "\n"
                "$prefix$sep${artifact.cargoTomlEntry}\n${suffix.removePrefix("\n")}".let {
                    if (suffix.startsWith("\n") && tailSep.isEmpty()) it else it
                }
            } else {
                val sep = if (content.endsWith("\n") || content.isEmpty()) "" else "\n"
                "$content$sep\n[dependencies]\n${artifact.cargoTomlEntry}\n"
            }
            return Pair(buildFile.copy(content = newContent), true)
        } else if (artifact.isFlutter || buildFile.name == "pubspec.yaml") {
            if (content.contains("dependencies:")) {
                if (Regex("""^\s*${Regex.escape(artifact.artifactId)}\s*:""", RegexOption.MULTILINE).containsMatchIn(content)) {
                    return Pair(buildFile, false)
                }
                val newContent = content.replace(
                    "dependencies:\n",
                    "dependencies:\n  ${artifact.artifactId}: ^${artifact.version}\n"
                )
                return Pair(buildFile.copy(content = newContent), true)
            }
        } else {
            val depsRegex = Regex("""dependencies\s*\{""")
            val match = depsRegex.find(content)
            if (match != null) {
                if (content.contains("${artifact.groupId}:${artifact.artifactId}") || content.contains(artifact.artifactId)) {
                    return Pair(buildFile, false)
                }
                val injection = "\n    implementation(\"${artifact.coordinate}\")"
                val newContent = content.replaceRange(match.range, match.value + injection)
                return Pair(buildFile.copy(content = newContent), true)
            }
        }

        return Pair(buildFile, false)
    }

    fun parseProjectDependencies(buildFile: IdeFile): List<String> {
        val content = buildFile.content
        val results = mutableListOf<String>()

        if (buildFile.name == "Cargo.toml" || buildFile.name.endsWith(".toml")) {
            var currentSection = ""
            for (rawLine in content.lines()) {
                val stripped = rawLine.substringBefore("#").trim()
                if (stripped.isEmpty()) continue
                if (stripped.startsWith("[") && stripped.endsWith("]")) {
                    currentSection = stripped.removeSurrounding("[", "]").trim().lowercase()
                    continue
                }
                if (currentSection == "dependencies" || currentSection == "dev-dependencies" || currentSection == "build-dependencies") {
                    val eqIdx = stripped.indexOf('=')
                    if (eqIdx <= 0) continue
                    val crateName = stripped.substring(0, eqIdx).trim().removeSurrounding("\"").removeSurrounding("'")
                    val rhs = stripped.substring(eqIdx + 1).trim()
                    if (crateName.isBlank()) continue
                    val version = when {
                        rhs.startsWith("\"") || rhs.startsWith("'") -> {
                            rhs.trim().trim('"', '\'')
                        }
                        rhs.startsWith("{") -> {
                            val verMatch = Regex("""\bversion\s*=\s*["']([^"']+)["']""").find(rhs)
                            when {
                                verMatch != null -> verMatch.groupValues[1].trim()
                                Regex("""\bpath\s*=""").containsMatchIn(rhs) -> "path:local"
                                Regex("""\bgit\s*=""").containsMatchIn(rhs) -> "git:remote"
                                Regex("""\bworkspace\s*=\s*true""").containsMatchIn(rhs) -> "workspace"
                                else -> "*"
                            }
                        }
                        else -> rhs
                    }
                    results.add("$crateName: $version")
                }
            }
        } else if (buildFile.name.endsWith(".dart") || buildFile.name == "pubspec.yaml") {
            val lines = content.lines()
            var inDeps = false
            var depsIndent = -1
            var pkgIndent = -1
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                val indent = line.indexOfFirst { it != ' ' && it != '\t' }.let { if (it < 0) 0 else it }
                if (trimmed == "dependencies:") {
                    inDeps = true
                    depsIndent = indent
                    pkgIndent = -1
                    continue
                }
                if (inDeps) {
                    if (indent <= depsIndent) {
                        inDeps = false
                        continue
                    }
                    if (pkgIndent == -1) {
                        pkgIndent = indent
                    }
                    if (indent > pkgIndent) {
                        continue
                    }
                    if (trimmed.contains(":")) {
                        val pkgKey = trimmed.substringBefore(":").trim()
                        val pkgVal = trimmed.substringAfter(":", "").trim()
                        if (pkgKey.isNotEmpty() && pkgKey != "sdk") {
                            results.add("$pkgKey: $pkgVal")
                        }
                    }
                }
            }
        } else {
            val patterns = listOf(
                Regex("""\b(?:implementation|api|compileOnly|runtimeOnly|testImplementation)\s*\(\s*(?:platform\s*\(\s*)?["']([^"']+)["']\s*\)?\s*\)"""),
                Regex("""\b(?:implementation|api|compileOnly|runtimeOnly|testImplementation)\s+(?:platform\s*\(\s*)?["']([^"']+)["']\s*\)?""")
            )
            for (regex in patterns) {
                for (match in regex.findAll(content)) {
                    val coord = match.groupValues[1].trim()
                    if (coord.isNotBlank() && coord !in results) {
                        results.add(coord)
                    }
                }
            }
        }
        return results
    }

    data class InstalledDependency(
        val rawCoordinate: String,
        val group: String,
        val artifact: String,
        val currentVersion: String,
        val availableVersions: List<String>,
        val isFlutter: Boolean = false,
        val isRust: Boolean = false
    )

    fun parseInstalledDependenciesWithVersions(buildFile: IdeFile): List<InstalledDependency> {
        val rawList = parseProjectDependencies(buildFile)
        val isFlutter = buildFile.name == "pubspec.yaml" || buildFile.name.endsWith(".dart")
        val isRust = buildFile.name == "Cargo.toml" || buildFile.name.endsWith(".toml")
        return rawList.mapNotNull { raw ->
            when {
                isRust -> {
                    val crateName = raw.substringBefore(":").trim()
                    val constraint = raw.substringAfter(":", "").trim()
                    if (crateName.isBlank()) return@mapNotNull null
                    val ver = constraint.ifBlank { "*" }
                    InstalledDependency(
                        rawCoordinate = raw,
                        group = "crates.io",
                        artifact = crateName,
                        currentVersion = ver,
                        availableVersions = listOf(ver),
                        isFlutter = false,
                        isRust = true
                    )
                }
                isFlutter -> {
                    val pkg = raw.substringBefore(":").trim()
                    val constraint = raw.substringAfter(":", "").trim()
                    if (pkg.isBlank() || pkg == "flutter" || constraint.contains("sdk:")) return@mapNotNull null
                    val ver = constraint.removePrefix("^").removePrefix(">=").trim().ifBlank { "latest" }
                    InstalledDependency(
                        rawCoordinate = raw,
                        group = "flutter",
                        artifact = pkg,
                        currentVersion = ver,
                        availableVersions = listOf(ver),
                        isFlutter = true
                    )
                }
                else -> {
                    val parts = raw.split(":")
                    if (parts.size >= 2) {
                        val group = parts[0].trim()
                        val artifact = parts[1].trim()
                        val version = if (parts.size >= 3) parts[2].trim() else "BOM-managed"
                        InstalledDependency(
                            rawCoordinate = raw,
                            group = group,
                            artifact = artifact,
                            currentVersion = version,
                            availableVersions = listOf(version),
                            isFlutter = false
                        )
                    } else null
                }
            }
        }
    }

    fun updateDependencyVersion(buildFile: IdeFile, artifact: String, newVersion: String): IdeFile {
        var content = buildFile.content
        if (buildFile.name == "Cargo.toml") {
            val inlineTableRegex = Regex("""(?m)^(\s*${Regex.escape(artifact)}\s*=\s*\{[^}]*\bversion\s*=\s*["'])([^"']+)(["'][^}]*\})""")
            if (inlineTableRegex.containsMatchIn(content)) {
                content = inlineTableRegex.replace(content) { match ->
                    "${match.groupValues[1]}$newVersion${match.groupValues[3]}"
                }
            } else {
                val simpleRegex = Regex("""(?m)^(\s*${Regex.escape(artifact)}\s*=\s*)["'][^"']*["'](.*)$""")
                content = simpleRegex.replace(content) { match ->
                    "${match.groupValues[1]}\"$newVersion\"${match.groupValues[2]}"
                }
            }
            return buildFile.copy(content = content)
        }
        if (buildFile.name == "pubspec.yaml") {
            val regex = Regex("""^(\s*${Regex.escape(artifact)}\s*:\s*).*$""", RegexOption.MULTILINE)
            content = regex.replace(content) { match ->
                "${match.groupValues[1]}^$newVersion"
            }
            return buildFile.copy(content = content)
        }
        val kotlinDslRegex = Regex("""(implementation|api|compileOnly|runtimeOnly|testImplementation)\((["'])([^"':]+):(${Regex.escape(artifact)}):([^"':]+)(["'])\)""")
        content = kotlinDslRegex.replace(content) { match ->
            val cfg = match.groupValues[1]
            val quote = match.groupValues[2]
            val group = match.groupValues[3]
            val endQuote = match.groupValues[6]
            "$cfg($quote$group:$artifact:$newVersion$endQuote)"
        }
        val groovyRegex = Regex("""(implementation|api|compileOnly|runtimeOnly|testImplementation)\s+(["'])([^"':]+):(${Regex.escape(artifact)}):([^"':]+)(["'])""")
        content = groovyRegex.replace(content) { match ->
            val cfg = match.groupValues[1]
            val quote = match.groupValues[2]
            val group = match.groupValues[3]
            val endQuote = match.groupValues[6]
            "$cfg $quote$group:$artifact:$newVersion$endQuote"
        }
        return buildFile.copy(content = content)
    }

    fun removeDependency(buildFile: IdeFile, artifact: String): IdeFile {
        val lines = buildFile.content.lines()
        val filtered = when (buildFile.name) {
            "Cargo.toml" -> lines.filterNot { Regex("""^\s*${Regex.escape(artifact)}\s*=""").containsMatchIn(it) }
            "pubspec.yaml" -> lines.filterNot { Regex("""^\s*${Regex.escape(artifact)}\s*:""").containsMatchIn(it) }
            else -> lines.filterNot {
                it.contains(":$artifact:") ||
                    it.contains(":$artifact\"") ||
                    it.contains(":$artifact'") ||
                    it.contains("\"$artifact\"") ||
                    it.contains("'$artifact'")
            }
        }
        return buildFile.copy(content = filtered.joinToString("\n"))
    }
}

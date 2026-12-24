package com.omnidroid.ide.templates

import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import java.util.UUID

object TemplateManager {

    data class TemplateInfo(
        val id: String,
        val name: String,
        val minSdk: Int,
        val supportsJava: Boolean,
        val supportsKotlin: Boolean,
        val projectType: ProjectType
    )

    val TEMPLATES: List<TemplateInfo> = listOf(
        TemplateInfo("admob", "Admob Banner", 21, supportsJava = true, supportsKotlin = true, ProjectType.ADMOB),
        TemplateInfo("compose", "Jetpack Compose", 21, supportsJava = false, supportsKotlin = true, ProjectType.COMPOSE),
        TemplateInfo("bottom_nav", "Bottom Navigation App", 21, supportsJava = true, supportsKotlin = true, ProjectType.BOTTOM_NAV),
        TemplateInfo("nav_drawer", "Navigation Drawer", 21, supportsJava = true, supportsKotlin = true, ProjectType.NAV_DRAWER),
        TemplateInfo("tabs_pager", "Tabbed Dashboard", 21, supportsJava = true, supportsKotlin = true, ProjectType.TABS_PAGER),
        TemplateInfo("login_auth", "Login & Dashboard", 21, supportsJava = true, supportsKotlin = true, ProjectType.LOGIN_AUTH),
        TemplateInfo("settings_app", "Notes & Settings", 21, supportsJava = true, supportsKotlin = true, ProjectType.SETTINGS_APP),
        TemplateInfo("library", "Android Library", 21, supportsJava = true, supportsKotlin = true, ProjectType.LIBRARY),
        TemplateInfo("game", "Android Game", 21, supportsJava = true, supportsKotlin = true, ProjectType.GAME),
        TemplateInfo("empty", "Empty Project", 21, supportsJava = true, supportsKotlin = true, ProjectType.EMPTY_ACTIVITY),
        TemplateInfo("androidx", "AndroidX Project", 21, supportsJava = true, supportsKotlin = true, ProjectType.ANDROIDX),
        TemplateInfo("java_lib", "Java Library", 21, supportsJava = true, supportsKotlin = true, ProjectType.JAVA_LIB),
        TemplateInfo("java_app", "Java Application", 21, supportsJava = true, supportsKotlin = true, ProjectType.JAVA_APP),
        TemplateInfo("viewbinding", "ViewBinding", 21, supportsJava = true, supportsKotlin = true, ProjectType.VIEW_BINDING),
        TemplateInfo("splash", "Splash Screen", 21, supportsJava = true, supportsKotlin = true, ProjectType.SPLASH),
        TemplateInfo("libgdx", "Libgdx 2D Game", 19, supportsJava = true, supportsKotlin = false, ProjectType.LIBGDX),
        TemplateInfo("flutter", "Basic Flutter", 21, supportsJava = false, supportsKotlin = false, ProjectType.FLUTTER),
        TemplateInfo("rust_cli", "Rust CLI App", 21, supportsJava = false, supportsKotlin = false, ProjectType.RUST_CLI),
        TemplateInfo("rust_lib", "Rust Library Crate", 21, supportsJava = false, supportsKotlin = false, ProjectType.RUST_LIB),
        TemplateInfo("rust_android", "Rust Android JNI", 24, supportsJava = false, supportsKotlin = true, ProjectType.RUST_ANDROID)
    )

    fun createProject(
        name: String,
        packageName: String,
        templateId: String = "empty",
        language: String = "Kotlin",
        minSdk: Int = 24,
        targetSdk: Int = 34
    ): Pair<IdeProject, List<IdeFile>> {
        val normalizedInput = if (templateId.equals("view_binding", ignoreCase = true)) "viewbinding" else templateId
        val tplInfo = TEMPLATES.find { it.id.equals(normalizedInput, ignoreCase = true) }
            ?: TEMPLATES.first { it.id == "empty" }
        val resolvedId = tplInfo.id

        val isPureRust = resolvedId in listOf("rust_cli", "rust_lib")
        val isKotlin = when {
            resolvedId == "flutter" || language.equals("Dart", ignoreCase = true) -> false
            isPureRust || language.equals("Rust", ignoreCase = true) -> false
            !tplInfo.supportsKotlin -> false
            !tplInfo.supportsJava -> true
            else -> true
        }
        val effectiveIsKotlin = when {
            resolvedId == "flutter" || language.equals("Dart", ignoreCase = true) -> false
            isPureRust || language.equals("Rust", ignoreCase = true) -> false
            !tplInfo.supportsKotlin -> false
            !tplInfo.supportsJava -> true
            else -> language.equals("Kotlin", ignoreCase = true)
        }
        val cleanPkg = packageName.trim().lowercase().replace('-', '_')
        val cleanName = name.trim().ifBlank { "MyApplication" }
        val effectiveMinSdk = if (minSdk < tplInfo.minSdk) tplInfo.minSdk else minSdk

        val projectId = UUID.randomUUID().toString()
        val project = IdeProject(
            id = projectId,
            name = cleanName,
            packageName = cleanPkg,
            type = tplInfo.projectType,
            targetSdk = targetSdk,
            minSdk = effectiveMinSdk
        )

        val files = mutableListOf<IdeFile>()

        // 1. Gradle and wrapper files (skipped for pure Cargo/Rust workspaces)
        if (!isPureRust) {
            val wrapperFiles = TemplateResources.getStandardGradleWrapperFiles(projectId)
            if (resolvedId in listOf("java_app", "java_lib")) {
                // Java App / Lib has 6 gradle wrapper files: app/build.gradle, gradlew, gradlew.bat, settings.gradle, wrapper props, wrapper jar
                files.addAll(wrapperFiles.filter { it.name in listOf("gradlew", "gradlew.bat", "gradle-wrapper.properties", "gradle-wrapper.jar") })
                files.add(TemplateResources.getSettingsGradle(projectId, cleanName))
                files.add(TemplateResources.getAppBuildGradle(projectId, resolvedId, effectiveIsKotlin, effectiveMinSdk, targetSdk))
                // Other: .gitignore and app/.gitignore
                files.addAll(wrapperFiles.filter { it.name == ".gitignore" })
            } else {
                files.addAll(wrapperFiles)
                files.add(TemplateResources.getRootBuildGradle(projectId, effectiveIsKotlin))
                files.add(TemplateResources.getSettingsGradle(projectId, cleanName))
                files.add(TemplateResources.getAppBuildGradle(projectId, resolvedId, effectiveIsKotlin, effectiveMinSdk, targetSdk))
            }
        }

        // 2 & 3. Android Manifest & Resources (not applicable to pure JVM java_app / java_lib or pure Rust modules)
        if (resolvedId !in listOf("java_app", "java_lib", "rust_cli", "rust_lib")) {
            files.add(TemplateResources.getAndroidManifest(projectId, resolvedId, effectiveIsKotlin))

            val includeNight = resolvedId in listOf(
                "admob", "androidx", "splash", "viewbinding",
                "nav_drawer", "bottom_nav", "tabs_pager", "login_auth", "settings_app"
            )
            val hasLayout = resolvedId !in listOf("game", "library", "libgdx", "compose")
            val resFiles = TemplateResources.getStandardResourceFiles(projectId, resolvedId, includeNight, hasLayout)
            files.addAll(resFiles)
        }

        // 4. Source Files (Real code, NO .java in Kotlin, NO .kt in Java)
        val sources = TemplateFileSources.getSources(projectId, resolvedId, effectiveIsKotlin, cleanPkg, cleanName)
        files.addAll(sources)

        // 5. Template-specific dependency metadata
        if (resolvedId == "libgdx") {
            files.add(
                IdeFile(
                    id = "${projectId}_libraries_json",
                    projectId = projectId,
                    name = "libraries.json",
                    path = "app/libraries.json",
                    content = "{\n  \"scope\": \"implementation\",\n  \"libraries\": [\n    \"com.badlogicgames.gdx:gdx:1.12.1\",\n    \"com.badlogicgames.gdx:gdx-backend-android:1.12.1\",\n    \"com.badlogicgames.gdx:gdx-box2d:1.12.1\"\n  ]\n}\n",
                    language = Language.JSON
                )
            )
        }

        // 6. Complete Placeholders Replacement across all text files
        val processedFiles = files.map { file ->
            if (isBinaryFile(file.name) || com.omnidroid.ide.compiler.PngIconGenerator.isBase64BinaryContent(file.content)) {
                file
            } else {
                val replacedContent = file.content
                    .replace("\$packagename", cleanPkg)
                    .replace("\$appname", cleanName)
                    .replace("\${targetSdkVersion}", targetSdk.toString())
                    .replace("\${minSdkVersion}", effectiveMinSdk.toString())
                    .replace("\${'$'}{targetSdkVersion}", targetSdk.toString())
                    .replace("\${'$'}{minSdkVersion}", effectiveMinSdk.toString())

                file.copy(content = replacedContent)
            }
        }

        return Pair(project, processedFiles)
    }

    // Overload for backwards compatibility
    fun createProject(name: String, packageName: String, type: ProjectType): Pair<IdeProject, List<IdeFile>> {
        val tplId = when (type) {
            ProjectType.COMPOSE -> "compose"
            ProjectType.BOTTOM_NAV -> "bottom_nav"
            ProjectType.NAV_DRAWER -> "nav_drawer"
            ProjectType.TABS_PAGER -> "tabs_pager"
            ProjectType.LOGIN_AUTH -> "login_auth"
            ProjectType.SETTINGS_APP -> "settings_app"
            ProjectType.EMPTY_ACTIVITY -> "empty"
            ProjectType.ADMOB -> "admob"
            ProjectType.GAME -> "game"
            ProjectType.LIBRARY -> "library"
            ProjectType.ANDROIDX -> "androidx"
            ProjectType.JAVA_APP -> "java_app"
            ProjectType.JAVA_LIB -> "java_lib"
            ProjectType.LIBGDX -> "libgdx"
            ProjectType.SPLASH -> "splash"
            ProjectType.VIEW_BINDING -> "viewbinding"
            ProjectType.FLUTTER -> "flutter"
            ProjectType.RUST_CLI -> "rust_cli"
            ProjectType.RUST_LIB -> "rust_lib"
            ProjectType.RUST_ANDROID -> "rust_android"
            else -> "empty"
        }
        val defaultLang = when {
            type == ProjectType.LIBGDX -> "Java"
            type == ProjectType.FLUTTER -> "Dart"
            type.isPureRust -> "Rust"
            type == ProjectType.RUST_ANDROID -> "Rust + Kotlin"
            else -> "Kotlin"
        }
        return createProject(name, packageName, tplId, defaultLang)
    }

    data class CustomTemplate(
        val id: String = UUID.randomUUID().toString(),
        val title: String,
        val description: String,
        val type: ProjectType,
        val baseTemplateId: String = "compose",
        val defaultLanguage: String = "Kotlin",
        val minSdk: Int = 24,
        val tags: List<String> = listOf("Custom", "User Created"),
        val createdAt: Long = System.currentTimeMillis()
    )

    private val _customTemplates = mutableListOf<CustomTemplate>()

    fun getCustomTemplates(): List<CustomTemplate> = _customTemplates.toList()

    fun saveCustomTemplate(template: CustomTemplate) {
        _customTemplates.removeAll { it.id == template.id }
        _customTemplates.add(0, template)
    }

    fun deleteCustomTemplate(id: String) {
        _customTemplates.removeAll { it.id == id }
    }

    private fun isBinaryFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in listOf("jar", "aar", "so", "webp", "png", "jpg", "jpeg", "ico")
    }
}

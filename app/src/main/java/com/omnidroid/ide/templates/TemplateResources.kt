package com.omnidroid.ide.templates

import com.omnidroid.ide.compiler.PngIconGenerator
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.Language

object TemplateResources {

    fun getStandardGradleWrapperFiles(projectId: String): List<IdeFile> {
        return listOf(
            IdeFile(
                id = "${projectId}_gradlew",
                projectId = projectId,
                name = "gradlew",
                path = "gradlew",
                content = "#!/usr/bin/env sh\nexec gradle \"$@\"\n",
                language = Language.OTHER
            ),
            IdeFile(
                id = "${projectId}_gradlew_bat",
                projectId = projectId,
                name = "gradlew.bat",
                path = "gradlew.bat",
                content = "@rem Gradle startup script for Windows\n@gradle %*\n",
                language = Language.OTHER
            ),
            IdeFile(
                id = "${projectId}_gradle_props",
                projectId = projectId,
                name = "gradle.properties",
                path = "gradle.properties",
                content = "org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8\nandroid.useAndroidX=true\nandroid.enableJetifier=true\n",
                language = Language.OTHER
            ),
            IdeFile(
                id = "${projectId}_root_gitignore",
                projectId = projectId,
                name = ".gitignore",
                path = ".gitignore",
                content = "*.iml\n.gradle\n/local.properties\n/.idea\n.DS_Store\n/build\n/captures\n.externalNativeBuild\n.cxx\n",
                language = Language.OTHER
            ),
            IdeFile(
                id = "${projectId}_app_gitignore",
                projectId = projectId,
                name = ".gitignore",
                path = "app/.gitignore",
                content = "/build\n",
                language = Language.OTHER
            ),
            IdeFile(
                id = "${projectId}_proguard_rules",
                projectId = projectId,
                name = "proguard-rules.pro",
                path = "app/proguard-rules.pro",
                content = "-keepattributes *Annotation*\n-dontwarn android.util.**\n",
                language = Language.OTHER
            )
        )
    }

    fun getRootBuildGradle(projectId: String, isKotlin: Boolean): IdeFile {
        val kotlinPlugin = if (isKotlin) "    id 'org.jetbrains.kotlin.android' version '1.9.22' apply false\n" else ""
        val content = """
            // Top-level build file
            plugins {
                id 'com.android.application' version '8.2.2' apply false
                id 'com.android.library' version '8.2.2' apply false
            $kotlinPlugin}
        """.trimIndent()

        return IdeFile(
            id = "${projectId}_root_build_gradle",
            projectId = projectId,
            name = "build.gradle",
            path = "build.gradle",
            content = content,
            language = Language.GRADLE
        )
    }

    fun getSettingsGradle(projectId: String, appName: String): IdeFile {
        return IdeFile(
            id = "${projectId}_settings_gradle",
            projectId = projectId,
            name = "settings.gradle",
            path = "settings.gradle",
            content = "pluginManagement {\n    repositories {\n        google()\n        mavenCentral()\n        gradlePluginPortal()\n    }\n}\ndependencyResolutionManagement {\n    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)\n    repositories {\n        google()\n        mavenCentral()\n    }\n}\nrootProject.name = \"$appName\"\ninclude ':app'\n",
            language = Language.GRADLE
        )
    }

    fun getAppBuildGradle(
        projectId: String,
        templateId: String,
        isKotlin: Boolean,
        minSdk: Int,
        targetSdk: Int
    ): IdeFile {
        val pluginsBlock = when {
            templateId == "library" && isKotlin -> "    id 'com.android.library'\n    id 'org.jetbrains.kotlin.android'"
            templateId == "library" -> "    id 'com.android.library'"
            templateId in listOf("java_app", "java_lib") && isKotlin -> "    id 'org.jetbrains.kotlin.jvm' version '1.9.22'\n    id 'application'"
            templateId in listOf("java_app", "java_lib") -> "    id 'java'\n    id 'application'"
            templateId == "rust_android" -> "    id 'com.android.application'\n    id 'org.jetbrains.kotlin.android'"
            isKotlin -> "    id 'com.android.application'\n    id 'org.jetbrains.kotlin.android'"
            else -> "    id 'com.android.application'"
        }

        val extraBuildFeatures = when (templateId) {
            "compose" -> "    buildFeatures {\n        compose true\n    }\n"
            "viewbinding" -> "    buildFeatures {\n        viewBinding true\n    }\n"
            else -> ""
        }

        val dependenciesBlock = when (templateId) {
            "java_app", "java_lib" -> "    // Standard JVM library\n"
            "libgdx" -> "    implementation(\"com.badlogicgames.gdx:gdx:1.12.1\")\n    implementation(\"com.badlogicgames.gdx:gdx-backend-android:1.12.1\")\n    implementation(\"com.badlogicgames.gdx:gdx-box2d:1.12.1\")\n"
            "rust_android" -> "    // Kotlin host UI + Cargo JNI crate bridge (Cargo.toml)\n"
            else -> "    // Pure Android SDK framework components — zero missing AAR runtime crashes\n"
        }

        val kotlinOptions = if (isKotlin) "    kotlinOptions {\n        jvmTarget = '17'\n    }\n" else ""
        val isJavaOnlyModule = templateId in listOf("java_app", "java_lib")

        val content = if (isJavaOnlyModule) {
            """
                plugins {
                $pluginsBlock
                }

                repositories {
                    mavenCentral()
                }

                dependencies {
                $dependenciesBlock}

                application {
                    mainClass = '${'$'}packagename.App'
                }
            """.trimIndent()
        } else {
            """
                plugins {
                $pluginsBlock
                }

                android {
                    namespace '${'$'}packagename'
                    compileSdk ${'$'}{targetSdkVersion}

                    defaultConfig {
                        ${if (templateId != "library") "applicationId '${'$'}packagename'" else ""}
                        minSdk ${'$'}{minSdkVersion}
                        targetSdk ${'$'}{targetSdkVersion}
                        versionCode 1
                        versionName "1.0"
                    }

                    buildTypes {
                        release {
                            minifyEnabled false
                            proguardFiles getDefaultProguardFile('proguard-android-optimize.txt'), 'proguard-rules.pro'
                        }
                    }
                    compileOptions {
                        sourceCompatibility JavaVersion.VERSION_17
                        targetCompatibility JavaVersion.VERSION_17
                    }
                $kotlinOptions$extraBuildFeatures}

                dependencies {
                $dependenciesBlock}
            """.trimIndent()
        }

        return IdeFile(
            id = "${projectId}_app_build_gradle",
            projectId = projectId,
            name = "build.gradle",
            path = "app/build.gradle",
            content = content,
            language = Language.GRADLE
        )
    }

    fun getAndroidManifest(projectId: String, templateId: String, isKotlin: Boolean): IdeFile {
        val extraPermissions = when (templateId) {
            "admob" -> "<uses-permission android:name=\"android.permission.INTERNET\"/>\n    <uses-permission android:name=\"android.permission.ACCESS_NETWORK_STATE\"/>"
            else -> "<uses-permission android:name=\"android.permission.INTERNET\"/>"
        }

        val admobMeta = if (templateId == "admob") {
            "\n        <meta-data\n            android:name=\"com.google.android.gms.ads.APPLICATION_ID\"\n            android:value=\"ca-app-pub-3940256099942544~3347511713\"/>"
        } else ""

        val activitiesBlock = when (templateId) {
            "splash" -> """
                <activity
                    android:name=".SplashActivity"
                    android:exported="true"
                    android:theme="@style/Theme.SplashScreen">
                    <intent-filter>
                        <action android:name="android.intent.action.MAIN" />
                        <category android:name="android.intent.category.LAUNCHER" />
                    </intent-filter>
                </activity>
                <activity
                    android:name=".MainActivity"
                    android:exported="false" />
            """.trimIndent()
            "login_auth" -> """
                <activity
                    android:name=".LoginActivity"
                    android:exported="true">
                    <intent-filter>
                        <action android:name="android.intent.action.MAIN" />
                        <category android:name="android.intent.category.LAUNCHER" />
                    </intent-filter>
                </activity>
                <activity
                    android:name=".MainActivity"
                    android:exported="false" />
            """.trimIndent()
            "game" -> """
                <activity
                    android:name=".AndroidLauncher"
                    android:exported="true"
                    android:screenOrientation="landscape"
                    android:configChanges="keyboard|keyboardHidden|navigation|orientation|screenSize|screenLayout">
                    <intent-filter>
                        <action android:name="android.intent.action.MAIN" />
                        <category android:name="android.intent.category.LAUNCHER" />
                    </intent-filter>
                </activity>
            """.trimIndent()
            "libgdx" -> """
                <activity
                    android:name=".MainActivity"
                    android:exported="true"
                    android:screenOrientation="landscape"
                    android:configChanges="keyboard|keyboardHidden|navigation|orientation|screenSize|screenLayout">
                    <intent-filter>
                        <action android:name="android.intent.action.MAIN" />
                        <category android:name="android.intent.category.LAUNCHER" />
                    </intent-filter>
                </activity>
            """.trimIndent()
            "library" -> ""
            else -> """
                <activity
                    android:name=".MainActivity"
                    android:exported="true">
                    <intent-filter>
                        <action android:name="android.intent.action.MAIN" />
                        <category android:name="android.intent.category.LAUNCHER" />
                    </intent-filter>
                </activity>
            """.trimIndent()
        }

        val manifestContent = if (templateId == "library") {
            """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="${'$'}packagename">
</manifest>"""
        } else {
            """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="${'$'}packagename">

    $extraPermissions

    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/Theme.App">$admobMeta
        $activitiesBlock
    </application>
</manifest>"""
        }

        return IdeFile(
            id = "${projectId}_manifest",
            projectId = projectId,
            name = "AndroidManifest.xml",
            path = "app/src/main/AndroidManifest.xml",
            content = manifestContent,
            language = Language.XML
        )
    }

    fun getStandardResourceFiles(
        projectId: String,
        templateId: String,
        includeNight: Boolean,
        hasLayout: Boolean
    ): List<IdeFile> {
        val files = mutableListOf<IdeFile>()

        // 1. Strings.xml
        files.add(
            IdeFile(
                id = "${projectId}_res_strings",
                projectId = projectId,
                name = "strings.xml",
                path = "app/src/main/res/values/strings.xml",
                content = """
<resources>
    <string name="app_name">${'$'}appname</string>
    <string name="hello_world">Welcome to ${'$'}appname</string>
    <string name="action_continue">Continue</string>
</resources>
                """.trimIndent() + "\n",
                language = Language.XML
            )
        )

        if (templateId == "library") {
            return files
        }

        // 2. Colors.xml (Per-template tailored palette)
        val (primaryHex, darkHex, accentHex) = templatePalette(templateId)
        files.add(
            IdeFile(
                id = "${projectId}_res_colors",
                projectId = projectId,
                name = "colors.xml",
                path = "app/src/main/res/values/colors.xml",
                content = """
<resources>
    <color name="brand_primary">$primaryHex</color>
    <color name="brand_primary_dark">$darkHex</color>
    <color name="brand_accent">$accentHex</color>
    <color name="splash_bg">$darkHex</color>
    <color name="surface_bg">#FFF5F7FB</color>
    <color name="card_bg">#FFFFFFFF</color>
    <color name="text_primary">#FF0F172A</color>
    <color name="text_secondary">#FF475569</color>
    <color name="black">#FF000000</color>
    <color name="white">#FFFFFFFF</color>
</resources>
                """.trimIndent() + "\n",
                language = Language.XML
            )
        )

        // 3. Themes.xml (Pure Android framework Material Light / Dark themes — works on 100% of devices)
        val themeStyleName = if (templateId == "libgdx") "styles.xml" else "themes.xml"
        val dayThemeContent = """
<resources>
    <style name="Theme.App" parent="android:Theme.Material.Light.NoActionBar">
        <item name="android:colorPrimary">@color/brand_primary</item>
        <item name="android:colorPrimaryDark">@color/brand_primary_dark</item>
        <item name="android:colorAccent">@color/brand_accent</item>
        <item name="android:statusBarColor">@color/brand_primary_dark</item>
        <item name="android:navigationBarColor">@color/surface_bg</item>
        <item name="android:windowBackground">@color/surface_bg</item>
    </style>
    <style name="Theme.SplashScreen" parent="android:Theme.Material.NoActionBar">
        <item name="android:statusBarColor">@color/splash_bg</item>
        <item name="android:navigationBarColor">@color/splash_bg</item>
        <item name="android:windowBackground">@color/splash_bg</item>
    </style>
</resources>
        """.trimIndent() + "\n"

        files.add(
            IdeFile(
                id = "${projectId}_res_themes",
                projectId = projectId,
                name = themeStyleName,
                path = "app/src/main/res/values/$themeStyleName",
                content = dayThemeContent,
                language = Language.XML
            )
        )

        // 4. Night theme
        if (includeNight) {
            val nightThemeContent = """
<resources>
    <style name="Theme.App" parent="android:Theme.Material.NoActionBar">
        <item name="android:colorPrimary">@color/brand_accent</item>
        <item name="android:colorPrimaryDark">@color/brand_primary_dark</item>
        <item name="android:colorAccent">@color/brand_accent</item>
        <item name="android:statusBarColor">@color/brand_primary_dark</item>
    </style>
    <style name="Theme.SplashScreen" parent="android:Theme.Material.NoActionBar">
        <item name="android:statusBarColor">@color/splash_bg</item>
        <item name="android:windowBackground">@color/splash_bg</item>
    </style>
</resources>
            """.trimIndent() + "\n"
            files.add(
                IdeFile(
                    id = "${projectId}_res_themes_night",
                    projectId = projectId,
                    name = "themes.xml",
                    path = "app/src/main/res/values-night/themes.xml",
                    content = nightThemeContent,
                    language = Language.XML
                )
            )
        }

        // 5. Shared Drawables for rich cards, pills & gradients
        files.add(
            IdeFile(
                id = "${projectId}_bg_header_gradient",
                projectId = projectId,
                name = "bg_header_gradient.xml",
                path = "app/src/main/res/drawable/bg_header_gradient.xml",
                content = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <gradient
        android:startColor="$primaryHex"
        android:endColor="$darkHex"
        android:angle="135" />
    <corners
        android:bottomLeftRadius="24dp"
        android:bottomRightRadius="24dp" />
</shape>""",
                language = Language.XML
            )
        )
        files.add(
            IdeFile(
                id = "${projectId}_bg_card_surface",
                projectId = projectId,
                name = "bg_card_surface.xml",
                path = "app/src/main/res/drawable/bg_card_surface.xml",
                content = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="#FFFFFFFF" />
    <corners android:radius="18dp" />
</shape>""",
                language = Language.XML
            )
        )
        files.add(
            IdeFile(
                id = "${projectId}_bg_primary_btn",
                projectId = projectId,
                name = "bg_primary_btn.xml",
                path = "app/src/main/res/drawable/bg_primary_btn.xml",
                content = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="$primaryHex" />
    <corners android:radius="14dp" />
</shape>""",
                language = Language.XML
            )
        )
        files.add(
            IdeFile(
                id = "${projectId}_bg_soft_chip",
                projectId = projectId,
                name = "bg_soft_chip.xml",
                path = "app/src/main/res/drawable/bg_soft_chip.xml",
                content = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="#FFE8EEF9" />
    <corners android:radius="12dp" />
</shape>""",
                language = Language.XML
            )
        )

        // 6. Layouts per template
        if (hasLayout) {
            files.addAll(buildTemplateLayouts(projectId, templateId, primaryHex, darkHex))
        }

        // 7. Adaptive Launcher Drawables (Vector)
        files.add(
            IdeFile(
                id = "${projectId}_ic_bg",
                projectId = projectId,
                name = "ic_launcher_background.xml",
                path = "app/src/main/res/drawable/ic_launcher_background.xml",
                content = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="$primaryHex"
        android:pathData="M0,0h108v108h-108z"/>
</vector>""",
                language = Language.XML
            )
        )
        files.add(
            IdeFile(
                id = "${projectId}_ic_fg",
                projectId = projectId,
                name = "ic_launcher_foreground.xml",
                path = "app/src/main/res/drawable-v24/ic_launcher_foreground.xml",
                content = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M54,28L76,41v26L54,80L32,67V41z"/>
</vector>""",
                language = Language.XML
            )
        )

        // 8. Adaptive Mipmap XMLs (API 26+)
        files.add(
            IdeFile(
                id = "${projectId}_ic_launcher_xml",
                projectId = projectId,
                name = "ic_launcher.xml",
                path = "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
                content = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>""",
                language = Language.XML
            )
        )
        files.add(
            IdeFile(
                id = "${projectId}_ic_launcher_round_xml",
                projectId = projectId,
                name = "ic_launcher_round.xml",
                path = "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml",
                content = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>""",
                language = Language.XML
            )
        )

        // 9. Genuine PNG Raster Mipmaps across all densities
        val primaryRgb = parseHexColorInt(primaryHex)
        val darkRgb = parseHexColorInt(darkHex)
        val densitySizes = listOf(
            "mdpi" to 48,
            "hdpi" to 72,
            "xhdpi" to 96,
            "xxhdpi" to 144,
            "xxxhdpi" to 192
        )
        for ((density, pxSize) in densitySizes) {
            val squareB64 = PngIconGenerator.encodeAsIdeContent(
                PngIconGenerator.generateLauncherIconPng(pxSize, isRound = false, accentColorArgb = primaryRgb, darkColorArgb = darkRgb)
            )
            val roundB64 = PngIconGenerator.encodeAsIdeContent(
                PngIconGenerator.generateLauncherIconPng(pxSize, isRound = true, accentColorArgb = primaryRgb, darkColorArgb = darkRgb)
            )
            files.add(
                IdeFile(
                    id = "${projectId}_mipmap_$density",
                    projectId = projectId,
                    name = "ic_launcher.png",
                    path = "app/src/main/res/mipmap-$density/ic_launcher.png",
                    content = squareB64,
                    language = Language.OTHER
                )
            )
            files.add(
                IdeFile(
                    id = "${projectId}_mipmap_round_$density",
                    projectId = projectId,
                    name = "ic_launcher_round.png",
                    path = "app/src/main/res/mipmap-$density/ic_launcher_round.png",
                    content = roundB64,
                    language = Language.OTHER
                )
            )
        }

        // LibGDX assets & drawable icons (valid PNGs)
        if (templateId == "libgdx") {
            val gdxPng = PngIconGenerator.encodeAsIdeContent(
                PngIconGenerator.generateLauncherIconPng(128, isRound = false, accentColorArgb = primaryRgb, darkColorArgb = darkRgb)
            )
            files.add(IdeFile("${projectId}_badlogic_asset", projectId, "badlogic.jpg", "app/src/main/assets/badlogic.jpg", gdxPng, language = Language.OTHER))
            files.add(IdeFile("${projectId}_icon_png", projectId, "icon.png", "app/src/main/res/drawable/icon.png", gdxPng, language = Language.OTHER))
            files.add(IdeFile("${projectId}_logo_png", projectId, "logo.png", "app/src/main/res/drawable/logo.png", gdxPng, language = Language.OTHER))
        }

        return files
    }

    private fun buildTemplateLayouts(
        projectId: String,
        templateId: String,
        primaryHex: String,
        darkHex: String
    ): List<IdeFile> {
        val layouts = mutableListOf<IdeFile>()

        when (templateId) {
            "splash" -> {
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_splash",
                        projectId = projectId,
                        name = "activity_splash.xml",
                        path = "app/src/main/res/layout/activity_splash.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<RelativeLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/splashRoot"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/splash_bg"
    android:padding="28dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_centerInParent="true"
        android:gravity="center"
        android:orientation="vertical">

        <ImageView
            android:id="@+id/splashLogo"
            android:layout_width="112dp"
            android:layout_height="112dp"
            android:contentDescription="@string/app_name"
            android:src="@mipmap/ic_launcher" />

        <TextView
            android:id="@+id/splashTitle"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="20dp"
            android:text="@string/app_name"
            android:textColor="@color/white"
            android:textSize="28sp"
            android:textStyle="bold" />

        <TextView
            android:id="@+id/splashSubtitle"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="8dp"
            android:text="Launching workspace..."
            android:textColor="#CBD5E1"
            android:textSize="14sp" />
    </LinearLayout>

    <ProgressBar
        android:id="@+id/splashProgress"
        android:layout_width="40dp"
        android:layout_height="40dp"
        android:layout_alignParentBottom="true"
        android:layout_centerHorizontal="true"
        android:layout_marginBottom="36dp"
        android:indeterminate="true"
        android:indeterminateTint="@color/white" />
</RelativeLayout>""",
                        language = Language.XML
                    )
                )
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_main",
                        projectId = projectId,
                        name = "activity_main.xml",
                        path = "app/src/main/res/layout/activity_main.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#FFFFFFFF">

    <TextView
        android:id="@+id/successText"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:layout_gravity="center"
        android:text="Success"
        android:textColor="#FF111827"
        android:textSize="28sp"
        android:textStyle="bold" />
</FrameLayout>""",
                        language = Language.XML
                    )
                )
            }

            "viewbinding" -> {
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_main",
                        projectId = projectId,
                        name = "activity_main.xml",
                        path = "app/src/main/res/layout/activity_main.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<ScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface_bg"
    android:fillViewport="true">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:background="@drawable/bg_header_gradient"
            android:orientation="vertical"
            android:padding="24dp">

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="TYPE-SAFE VIEWBINDING"
                android:textColor="#DDD6FE"
                android:textSize="12sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/bindingTitleText"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="6dp"
                android:text="@string/hello_world"
                android:textColor="@color/white"
                android:textSize="24sp"
                android:textStyle="bold" />
        </LinearLayout>

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_margin="16dp"
            android:background="@drawable/bg_card_surface"
            android:elevation="4dp"
            android:orientation="vertical"
            android:padding="20dp">

            <TextView
                android:id="@+id/bindingCounterText"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="Binding Taps: 0"
                android:textColor="@color/text_primary"
                android:textSize="18sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/bindingSubtitleText"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="6dp"
                android:text="Every view below is strongly bound via ActivityMainBinding."
                android:textColor="@color/text_secondary"
                android:textSize="14sp" />

            <EditText
                android:id="@+id/bindingInput"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="14dp"
                android:background="@drawable/bg_soft_chip"
                android:hint="Type a custom greeting..."
                android:padding="12dp"
                android:singleLine="true"
                android:textColor="@color/text_primary"
                android:textColorHint="@color/text_secondary" />

            <Button
                android:id="@+id/bindingActionBtn"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="14dp"
                android:background="@drawable/bg_primary_btn"
                android:text="Update Bound Views"
                android:textColor="@color/white"
                android:textStyle="bold" />

            <Button
                android:id="@+id/bindingResetBtn"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="10dp"
                android:background="@drawable/bg_soft_chip"
                android:text="Reset Counter"
                android:textColor="@color/brand_primary"
                android:textStyle="bold" />
        </LinearLayout>
    </LinearLayout>
</ScrollView>""",
                        language = Language.XML
                    )
                )
            }

            "nav_drawer" -> {
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_main",
                        projectId = projectId,
                        name = "activity_main.xml",
                        path = "app/src/main/res/layout/activity_main.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface_bg">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:orientation="vertical">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="60dp"
            android:background="$primaryHex"
            android:gravity="center_vertical"
            android:orientation="horizontal"
            android:paddingStart="12dp"
            android:paddingEnd="16dp">

            <Button
                android:id="@+id/btnMenu"
                android:layout_width="48dp"
                android:layout_height="48dp"
                android:background="$darkHex"
                android:text="="
                android:textColor="@color/white"
                android:textSize="22sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/toolbarTitle"
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_marginStart="14dp"
                android:layout_weight="1"
                android:text="@string/app_name"
                android:textColor="@color/white"
                android:textSize="20sp"
                android:textStyle="bold" />
        </LinearLayout>

        <ScrollView
            android:layout_width="match_parent"
            android:layout_height="0dp"
            android:layout_weight="1"
            android:fillViewport="true">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:padding="16dp">

                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:background="@drawable/bg_card_surface"
                    android:elevation="4dp"
                    android:orientation="vertical"
                    android:padding="20dp">

                    <TextView
                        android:id="@+id/pageHeading"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Home Overview"
                        android:textColor="@color/text_primary"
                        android:textSize="22sp"
                        android:textStyle="bold" />

                    <TextView
                        android:id="@+id/pageBody"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout_marginTop="10dp"
                        android:text="Tap the top-left menu button to slide open the Navigation Drawer and switch between sections."
                        android:textColor="@color/text_secondary"
                        android:textSize="15sp" />

                    <Button
                        android:id="@+id/btnOpenDrawerCard"
                        android:layout_width="match_parent"
                        android:layout_height="48dp"
                        android:layout_marginTop="16dp"
                        android:background="@drawable/bg_primary_btn"
                        android:text="Open Side Menu"
                        android:textColor="@color/white"
                        android:textStyle="bold" />
                </LinearLayout>
            </LinearLayout>
        </ScrollView>
    </LinearLayout>

    <View
        android:id="@+id/drawerScrim"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:background="#88000000"
        android:visibility="gone" />

    <LinearLayout
        android:id="@+id/drawerPanel"
        android:layout_width="280dp"
        android:layout_height="match_parent"
        android:background="@color/white"
        android:elevation="12dp"
        android:orientation="vertical"
        android:visibility="gone">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:background="$darkHex"
            android:orientation="vertical"
            android:padding="20dp">

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="@string/app_name"
                android:textColor="@color/white"
                android:textSize="20sp"
                android:textStyle="bold" />

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="4dp"
                android:text="Navigation Drawer Menu"
                android:textColor="#CCFBF1"
                android:textSize="13sp" />
        </LinearLayout>

        <Button
            android:id="@+id/navHome"
            android:layout_width="match_parent"
            android:layout_height="52dp"
            android:background="@color/white"
            android:gravity="center_vertical"
            android:paddingStart="20dp"
            android:text="Home"
            android:textColor="@color/text_primary"
            android:textSize="15sp" />

        <Button
            android:id="@+id/navGallery"
            android:layout_width="match_parent"
            android:layout_height="52dp"
            android:background="@color/white"
            android:gravity="center_vertical"
            android:paddingStart="20dp"
            android:text="Gallery"
            android:textColor="@color/text_primary"
            android:textSize="15sp" />

        <Button
            android:id="@+id/navMessages"
            android:layout_width="match_parent"
            android:layout_height="52dp"
            android:background="@color/white"
            android:gravity="center_vertical"
            android:paddingStart="20dp"
            android:text="Messages"
            android:textColor="@color/text_primary"
            android:textSize="15sp" />

        <Button
            android:id="@+id/navSettings"
            android:layout_width="match_parent"
            android:layout_height="52dp"
            android:background="@color/white"
            android:gravity="center_vertical"
            android:paddingStart="20dp"
            android:text="Settings"
            android:textColor="@color/text_primary"
            android:textSize="15sp" />
    </LinearLayout>
</FrameLayout>""",
                        language = Language.XML
                    )
                )
            }

            "bottom_nav" -> {
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_main",
                        projectId = projectId,
                        name = "activity_main.xml",
                        path = "app/src/main/res/layout/activity_main.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface_bg"
    android:orientation="vertical">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:background="@drawable/bg_header_gradient"
        android:orientation="vertical"
        android:padding="20dp">

        <TextView
            android:id="@+id/topBarTitle"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="@string/app_name"
            android:textColor="@color/white"
            android:textSize="22sp"
            android:textStyle="bold" />

        <TextView
            android:id="@+id/topBarSubtitle"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="4dp"
            android:text="Bottom Navigation Bar Ready"
            android:textColor="#BAE6FD"
            android:textSize="13sp" />
    </LinearLayout>

    <ScrollView
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:fillViewport="true">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:padding="16dp">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:background="@drawable/bg_card_surface"
                android:elevation="4dp"
                android:orientation="vertical"
                android:padding="20dp">

                <TextView
                    android:id="@+id/tabTitleText"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="Home Feed"
                    android:textColor="@color/text_primary"
                    android:textSize="22sp"
                    android:textStyle="bold" />

                <TextView
                    android:id="@+id/tabDescriptionText"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="8dp"
                    android:text="Welcome to the Home tab. Use the bottom navigation bar below to switch tabs instantly."
                    android:textColor="@color/text_secondary"
                    android:textSize="15sp" />

                <Button
                    android:id="@+id/tabActionBtn"
                    android:layout_width="match_parent"
                    android:layout_height="48dp"
                    android:layout_marginTop="16dp"
                    android:background="@drawable/bg_primary_btn"
                    android:text="Interact in Home"
                    android:textColor="@color/white"
                    android:textStyle="bold" />
            </LinearLayout>
        </LinearLayout>
    </ScrollView>

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="64dp"
        android:background="@color/white"
        android:elevation="8dp"
        android:orientation="horizontal"
        android:padding="6dp">

        <Button
            android:id="@+id/btnTabHome"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="$primaryHex"
            android:text="Home"
            android:textColor="@color/white"
            android:textStyle="bold" />

        <Button
            android:id="@+id/btnTabExplore"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="@color/white"
            android:text="Explore"
            android:textColor="@color/text_secondary"
            android:textStyle="bold" />

        <Button
            android:id="@+id/btnTabProfile"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="@color/white"
            android:text="Profile"
            android:textColor="@color/text_secondary"
            android:textStyle="bold" />
    </LinearLayout>
</LinearLayout>""",
                        language = Language.XML
                    )
                )
            }

            "tabs_pager" -> {
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_main",
                        projectId = projectId,
                        name = "activity_main.xml",
                        path = "app/src/main/res/layout/activity_main.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface_bg"
    android:orientation="vertical">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:background="$primaryHex"
        android:orientation="vertical"
        android:padding="18dp">

        <TextView
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="@string/app_name"
            android:textColor="@color/white"
            android:textSize="22sp"
            android:textStyle="bold" />

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="48dp"
            android:layout_marginTop="14dp"
            android:background="$darkHex"
            android:orientation="horizontal"
            android:padding="4dp">

            <Button
                android:id="@+id/tabOverview"
                android:layout_width="0dp"
                android:layout_height="match_parent"
                android:layout_weight="1"
                android:background="@color/white"
                android:text="Overview"
                android:textColor="$primaryHex"
                android:textSize="13sp"
                android:textStyle="bold" />

            <Button
                android:id="@+id/tabStats"
                android:layout_width="0dp"
                android:layout_height="match_parent"
                android:layout_weight="1"
                android:background="$darkHex"
                android:text="Analytics"
                android:textColor="@color/white"
                android:textSize="13sp"
                android:textStyle="bold" />

            <Button
                android:id="@+id/tabActivity"
                android:layout_width="0dp"
                android:layout_height="match_parent"
                android:layout_weight="1"
                android:background="$darkHex"
                android:text="Activity"
                android:textColor="@color/white"
                android:textSize="13sp"
                android:textStyle="bold" />
        </LinearLayout>
    </LinearLayout>

    <ScrollView
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:fillViewport="true">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:padding="16dp">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:background="@drawable/bg_card_surface"
                android:elevation="4dp"
                android:orientation="vertical"
                android:padding="20dp">

                <TextView
                    android:id="@+id/tabPanelTitle"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="Project Overview"
                    android:textColor="@color/text_primary"
                    android:textSize="20sp"
                    android:textStyle="bold" />

                <TextView
                    android:id="@+id/tabPanelContent"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="10dp"
                    android:text="All systems online. Switch between top tabs to view live analytics and recent logs."
                    android:textColor="@color/text_secondary"
                    android:textSize="15sp" />

                <Button
                    android:id="@+id/btnRefreshTab"
                    android:layout_width="match_parent"
                    android:layout_height="48dp"
                    android:layout_marginTop="16dp"
                    android:background="@drawable/bg_primary_btn"
                    android:text="Refresh Tab Data"
                    android:textColor="@color/white"
                    android:textStyle="bold" />
            </LinearLayout>
        </LinearLayout>
    </ScrollView>
</LinearLayout>""",
                        language = Language.XML
                    )
                )
            }

            "login_auth" -> {
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_login",
                        projectId = projectId,
                        name = "activity_login.xml",
                        path = "app/src/main/res/layout/activity_login.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<ScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface_bg"
    android:fillViewport="true">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center"
        android:orientation="vertical"
        android:padding="24dp">

        <ImageView
            android:layout_width="76dp"
            android:layout_height="76dp"
            android:contentDescription="@string/app_name"
            android:src="@mipmap/ic_launcher" />

        <TextView
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="14dp"
            android:text="@string/app_name"
            android:textColor="@color/text_primary"
            android:textSize="26sp"
            android:textStyle="bold" />

        <TextView
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="4dp"
            android:text="Sign in to open your dashboard"
            android:textColor="@color/text_secondary"
            android:textSize="14sp" />

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="24dp"
            android:background="@drawable/bg_card_surface"
            android:elevation="4dp"
            android:orientation="vertical"
            android:padding="20dp">

            <EditText
                android:id="@+id/etEmail"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:background="@drawable/bg_soft_chip"
                android:hint="Email address"
                android:padding="12dp"
                android:singleLine="true"
                android:textColor="@color/text_primary"
                android:textColorHint="@color/text_secondary" />

            <EditText
                android:id="@+id/etPassword"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="12dp"
                android:background="@drawable/bg_soft_chip"
                android:hint="Password (min 4 chars)"
                android:padding="12dp"
                android:singleLine="true"
                android:textColor="@color/text_primary"
                android:textColorHint="@color/text_secondary" />

            <Button
                android:id="@+id/btnSignIn"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="18dp"
                android:background="@drawable/bg_primary_btn"
                android:text="Sign In"
                android:textColor="@color/white"
                android:textStyle="bold" />

            <Button
                android:id="@+id/btnDemoFill"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="10dp"
                android:background="@drawable/bg_soft_chip"
                android:text="Continue as Guest"
                android:textColor="@color/brand_primary"
                android:textStyle="bold" />
        </LinearLayout>
    </LinearLayout>
</ScrollView>""",
                        language = Language.XML
                    )
                )
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_main",
                        projectId = projectId,
                        name = "activity_main.xml",
                        path = "app/src/main/res/layout/activity_main.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface_bg"
    android:orientation="vertical">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:background="@drawable/bg_header_gradient"
        android:orientation="vertical"
        android:padding="24dp">

        <TextView
            android:id="@+id/welcomeUserTitle"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="Signed In Dashboard"
            android:textColor="@color/white"
            android:textSize="24sp"
            android:textStyle="bold" />

        <TextView
            android:id="@+id/welcomeUserEmail"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="6dp"
            android:text="Active session verified"
            android:textColor="#DBEAFE"
            android:textSize="14sp" />
    </LinearLayout>

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_margin="16dp"
        android:background="@drawable/bg_card_surface"
        android:elevation="4dp"
        android:orientation="vertical"
        android:padding="20dp">

        <TextView
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="Session Controls"
            android:textColor="@color/text_primary"
            android:textSize="18sp"
            android:textStyle="bold" />

        <Button
            android:id="@+id/btnSignOut"
            android:layout_width="match_parent"
            android:layout_height="48dp"
            android:layout_marginTop="16dp"
            android:background="@drawable/bg_primary_btn"
            android:text="Sign Out to Login Screen"
            android:textColor="@color/white"
            android:textStyle="bold" />
    </LinearLayout>
</LinearLayout>""",
                        language = Language.XML
                    )
                )
            }

            "settings_app" -> {
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_main",
                        projectId = projectId,
                        name = "activity_main.xml",
                        path = "app/src/main/res/layout/activity_main.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<ScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface_bg"
    android:fillViewport="true">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:background="@drawable/bg_header_gradient"
            android:orientation="vertical"
            android:padding="24dp">

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="@string/app_name"
                android:textColor="@color/white"
                android:textSize="24sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/notesCountSummary"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="4dp"
                android:text="0 saved notes • Notifications ON"
                android:textColor="#CCFBF1"
                android:textSize="14sp" />
        </LinearLayout>

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_margin="16dp"
            android:background="@drawable/bg_card_surface"
            android:elevation="4dp"
            android:orientation="vertical"
            android:padding="18dp">

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="Quick Task / Note"
                android:textColor="@color/text_primary"
                android:textSize="17sp"
                android:textStyle="bold" />

            <EditText
                android:id="@+id/etNewNote"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="10dp"
                android:background="@drawable/bg_soft_chip"
                android:hint="Write a note or reminder..."
                android:padding="12dp"
                android:singleLine="true"
                android:textColor="@color/text_primary"
                android:textColorHint="@color/text_secondary" />

            <Button
                android:id="@+id/btnAddNote"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="10dp"
                android:background="@drawable/bg_primary_btn"
                android:text="Add Note"
                android:textColor="@color/white"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/tvNotesList"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="12dp"
                android:text="No notes added yet."
                android:textColor="@color/text_secondary"
                android:textSize="14sp" />
        </LinearLayout>

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginStart="16dp"
            android:layout_marginEnd="16dp"
            android:layout_marginBottom="20dp"
            android:background="@drawable/bg_card_surface"
            android:elevation="4dp"
            android:orientation="vertical"
            android:padding="18dp">

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="Preferences"
                android:textColor="@color/text_primary"
                android:textSize="17sp"
                android:textStyle="bold" />

            <Switch
                android:id="@+id/switchNotifications"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="8dp"
                android:checked="true"
                android:text="Enable Smart Reminders"
                android:textColor="@color/text_primary" />

            <CheckBox
                android:id="@+id/checkAutoSave"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:checked="true"
                android:text="Auto-save new entries locally"
                android:textColor="@color/text_primary" />
        </LinearLayout>
    </LinearLayout>
</ScrollView>""",
                        language = Language.XML
                    )
                )
            }

            "admob" -> {
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_main",
                        projectId = projectId,
                        name = "activity_main.xml",
                        path = "app/src/main/res/layout/activity_main.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<RelativeLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface_bg">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_centerInParent="true"
        android:layout_margin="20dp"
        android:background="@drawable/bg_card_surface"
        android:elevation="4dp"
        android:orientation="vertical"
        android:padding="24dp">

        <TextView
            android:id="@+id/tvTitle"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="@string/hello_world"
            android:textColor="@color/text_primary"
            android:textSize="22sp"
            android:textStyle="bold" />

        <TextView
            android:id="@+id/tvConsentStatus"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="8dp"
            android:text="Ad &amp; Consent Slot Ready"
            android:textColor="@color/text_secondary"
            android:textSize="14sp" />

        <Button
            android:id="@+id/btnRefreshAd"
            android:layout_width="match_parent"
            android:layout_height="48dp"
            android:layout_marginTop="16dp"
            android:background="@drawable/bg_primary_btn"
            android:text="Simulate Ad Refresh"
            android:textColor="@color/white"
            android:textStyle="bold" />
    </LinearLayout>

    <LinearLayout
        android:id="@+id/adBannerContainer"
        android:layout_width="match_parent"
        android:layout_height="60dp"
        android:layout_alignParentBottom="true"
        android:background="$darkHex"
        android:gravity="center"
        android:orientation="vertical">

        <TextView
            android:id="@+id/adBannerLabel"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="AD BANNER (320x50) • READY"
            android:textColor="@color/white"
            android:textSize="13sp"
            android:textStyle="bold" />
    </LinearLayout>
</RelativeLayout>""",
                        language = Language.XML
                    )
                )
            }

            else -> { // empty, androidx, compose fallback layout
                layouts.add(
                    IdeFile(
                        id = "${projectId}_layout_main",
                        projectId = projectId,
                        name = "activity_main.xml",
                        path = "app/src/main/res/layout/activity_main.xml",
                        content = """<?xml version="1.0" encoding="utf-8"?>
<ScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface_bg"
    android:fillViewport="true">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:background="@drawable/bg_header_gradient"
            android:orientation="vertical"
            android:padding="24dp">

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="ANDROID WORKSPACE"
                android:textColor="#D1FAE5"
                android:textSize="12sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/tvAppTitle"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="6dp"
                android:text="@string/app_name"
                android:textColor="@color/white"
                android:textSize="26sp"
                android:textStyle="bold" />
        </LinearLayout>

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_margin="16dp"
            android:background="@drawable/bg_card_surface"
            android:elevation="4dp"
            android:orientation="vertical"
            android:padding="20dp">

            <TextView
                android:id="@+id/tvWelcome"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="@string/hello_world"
                android:textColor="@color/text_primary"
                android:textSize="20sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/tvCounter"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="8dp"
                android:text="Counter: 0"
                android:textColor="@color/text_secondary"
                android:textSize="16sp" />

            <EditText
                android:id="@+id/etMessage"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="14dp"
                android:background="@drawable/bg_soft_chip"
                android:hint="Enter a custom message..."
                android:padding="12dp"
                android:singleLine="true"
                android:textColor="@color/text_primary"
                android:textColorHint="@color/text_secondary" />

            <Button
                android:id="@+id/btnAction"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="14dp"
                android:background="@drawable/bg_primary_btn"
                android:text="Tap to Increment"
                android:textColor="@color/white"
                android:textStyle="bold" />

            <Button
                android:id="@+id/btnReset"
                android:layout_width="match_parent"
                android:layout_height="48dp"
                android:layout_marginTop="10dp"
                android:background="@drawable/bg_soft_chip"
                android:text="Reset"
                android:textColor="@color/brand_primary"
                android:textStyle="bold" />
        </LinearLayout>
    </LinearLayout>
</ScrollView>""",
                        language = Language.XML
                    )
                )
            }
        }

        return layouts
    }

    private fun templatePalette(templateId: String): Triple<String, String, String> = when (templateId) {
        "splash" -> Triple("#FF4F46E5", "#FF312E81", "#FFF59E0B")
        "nav_drawer" -> Triple("#FF059669", "#FF065F46", "#FF2DD4BF")
        "bottom_nav" -> Triple("#FF0284C7", "#FF0C4A6E", "#FF38BDF8")
        "tabs_pager" -> Triple("#FF7C3AED", "#FF4C1D95", "#FFF472B6")
        "login_auth" -> Triple("#FF1D4ED8", "#FF1E3A8A", "#FF34D399")
        "settings_app" -> Triple("#FF0F766E", "#FF134E4A", "#FFFBBF24")
        "viewbinding" -> Triple("#FF6D28D9", "#FF4C1D95", "#FF60A5FA")
        "compose" -> Triple("#FF7E22CE", "#FF581C87", "#FF14B8A6")
        "admob" -> Triple("#FFEA580C", "#FF9A3412", "#FFFACC15")
        "game", "libgdx" -> Triple("#FFE11D48", "#FF881337", "#FFFDE047")
        else -> Triple("#FF3949AB", "#FF1A237E", "#FF3DDC84")
    }

    private fun parseHexColorInt(hex: String): Int {
        val clean = hex.trim().removePrefix("#")
        return when (clean.length) {
            8 -> clean.toLong(16).toInt()
            6 -> (0xFF000000L or clean.toLong(16)).toInt()
            else -> 0xFF3949AB.toInt()
        }
    }
}

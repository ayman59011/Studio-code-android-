<div align="center">

<img src="./app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" alt="OmniDroid Studio Logo" width="112" height="112" />

# OmniDroid Studio

**On-device Android IDE for building Android, Kotlin, Java, Flutter, and Rust projects directly from your phone**

<p>
  <a href="./README.md">العربية</a> •
  <a href="./README.en.md"><strong>English</strong></a>
</p>

<p>
  <img src="https://img.shields.io/badge/Version-2.6.1%20(build%2027)-00BFA5?style=for-the-badge&logo=android&logoColor=white" alt="Version 2.6.1" />
  <img src="https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Min SDK 24" />
  <img src="https://img.shields.io/badge/Target%20SDK-36-1976D2?style=for-the-badge&logo=android&logoColor=white" alt="Target SDK 36" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.2.10" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.09.00-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/AGP-9.1.1-2E7D32?style=for-the-badge&logo=gradle&logoColor=white" alt="AGP 9.1.1" />
  <img src="https://img.shields.io/badge/Rust%20%26%20Cargo-1.84.0-DEA584?style=for-the-badge&logo=rust&logoColor=black" alt="Rust and Cargo" />
</p>

<p>
  <a href="#-overview">Overview</a> •
  <a href="#-key-features">Features</a> •
  <a href="#-supported-languages--file-types">Languages</a> •
  <a href="#-project-templates-20">Templates (20)</a> •
  <a href="#-terminal-commands--aliases">Terminal</a> •
  <a href="#-internal-sdk--toolchain-packages">SDK Packages</a> •
  <a href="#-installation--building-from-source">Install</a> •
  <a href="./builds/VERSIONS.md">Changelog</a>
</p>

</div>

---

> [!NOTE]
> **Repository Links:** All internal links in this document use relative paths (`./...`) so they work immediately when pushed to any **GitHub** repository. Replace `<GITHUB_REPO_URL>` in the clone snippet below with your repository URL after publishing.

---

## Table of Contents

1. [Overview](#-overview)
2. [Architecture Overview](#-architecture-overview)
3. [Key Features](#-key-features)
4. [Supported Languages & File Types](#-supported-languages--file-types)
5. [Project Templates (20)](#-project-templates-20)
6. [Terminal Commands & Aliases](#-terminal-commands--aliases)
7. [Internal SDK & Toolchain Packages](#-internal-sdk--toolchain-packages)
8. [External Package Registries & APIs](#-external-package-registries--apis)
9. [Core Libraries Used by OmniDroid Studio](#-core-libraries-used-by-omnidroid-studio)
10. [Project Structure & Quick File Links](#-project-structure--quick-file-links)
11. [Installation & Building from Source](#-installation--building-from-source)
12. [Environment Secrets & Service Configuration](#-environment-secrets--service-configuration)
13. [Permissions, Security & Privacy](#-permissions-security--privacy)
14. [Contributing, Release History & License](#-contributing-release-history--license)

---

## 🔍 Overview

**OmniDroid Studio** is a full-featured **on-device Android IDE** that lets developers create projects, edit multi-language source code, visually design XML layouts with live preview, manage SDKs and external dependencies, run terminal commands and inspect logs, use an **OpenRouter**-powered coding assistant, sync with **GitHub**, and compile/sign **APK / AAB / AAR / JAR** outputs or export **Flutter** and **Rust/Cargo** bundles right on the device.

### Current Release Card

| Field | Value |
| --- | --- |
| **App Name** | `OmniDroid Studio` |
| **Application ID** | `com.aistudio.omnidroid.vktx` |
| **Current Version (`versionName`)** | `2.6.1` (`versionCode = 27`) |
| **Minimum Android (`minSdk`)** | `API 24` (Android 7.0 Nougat) |
| **Target Android (`targetSdk`)** | `API 36` |
| **Build Output Path** | Generated locally at `builds/debug/OmniDroid-Studio-v2.6.1-debug.apk` via `./gradlew :app:assembleDebug` (not committed to git) |
| **Full Changelog (Arabic)** | [`builds/VERSIONS.md`](./builds/VERSIONS.md) |

---

## 🏗 Architecture Overview

```text
┌────────────────────────────────────────────────────────────────────────────┐
│                         OmniDroid Studio (Android)                         │
│                    Kotlin 2.2.10  •  Jetpack Compose M3                    │
└─────────────────────────────────────┬──────────────────────────────────────┘
                                      │
        ┌─────────────────────────────┼─────────────────────────────┐
        ▼                             ▼                             ▼
┌───────────────────┐       ┌───────────────────────┐     ┌──────────────────┐
│  Workspace & UI   │       │  Built-In Dev Tools   │     │   Integrations   │
├───────────────────┤       ├───────────────────────┤     ├──────────────────┤
│ • Code Editor     │       │ • Terminal Shell      │     │ • GitHub API     │
│ • Visual XML IDE  │       │ • Logcat & Diagnostics│     │   (PAT / OAuth)  │
│ • Templates (20)  │       │ • Performance Profiler│     │ • OpenRouter AI  │
│   (Grid/3D Glass) │       │ • Test Runner         │     │   (Free & Auto)  │
│ • Resource Mgr    │       │ • Network Inspector   │     │ • Maven / Google │
│ • File Explorer   │       │ • Virtual Emulator    │     │ • pub.dev        │
│ • Global Search   │       │ • Room Local DB       │     │ • crates.io      │
└─────────┬─────────┘       └───────────┬───────────┘     └─────────┬────────┘
          │                             │                           │
          └─────────────────────────────┼───────────────────────────┘
                                        ▼
                   ┌──────────────────────────────────────────┐
                   │    On-Device Build & Signing Pipeline    │
                   ├──────────────────────────────────────────┤
                   │ 1. SDK Manager (android.jar / JDK / NDK) │
                   │ 2. Dependency Resolver (HTTPS + Cache)   │
                   │ 3. Resources (Binary XML / ARSC / R.java)│
                   │ 4. Compilers (Kotlin Lowering + ECJ)     │
                   │ 5. D8 / R8 Bytecode -> classes.dex (26+) │
                   │ 6. ApkSig (v1/v2/v3 APK, v1 AAB)         │
                   │ 7. Outputs: APK / AAB / AAR / JAR / ZIP  │
                   └──────────────────────────────────────────┘
```

---

## ✨ Key Features

| Area | Highlights |
| --- | --- |
| **Smart Code Editor** | Linear `O(n)` syntax highlighting for Kotlin, Java, XML, Dart, Rust, Gradle, JSON, and Markdown; live diagnostics & lint checks; autocomplete for keywords, macros, and project symbols; keyboard-tracking shortcut bar; undo/redo. |
| **Visual XML Layout Designer** | Lossless two-way XML parsing/generation preserving namespaces (`xmlns:android`, `xmlns:app`, `xmlns:tools`), **Code / Split / Design** modes, device frames with rotation, light/dark preview, **Blueprint** mode, Palette / Tree / Attributes sheets resolving `@string/`, `@color/`, and `@dimen/`, and 40-step independent Undo/Redo. |
| **Templates Hub (2 Display Modes)** | **20 ready-to-use templates** with a Settings toggle (and quick header switch) between **Classic Grid (`GRID`)** and **3D Glass Carousel (`GLASS_CAROUSEL`)** horizontal paging. |
| **Unified Terminal Console (`v2.6.1`)** | Fully theme-linked UI, instant search inside terminal, build logs, and Logcat with match counts/highlights, interactive command history (`↑`/`↓` + expandable panel + clear), one-tap clipboard copy, command aliases (`b`, `br`, `ba`, `cc`, `ct`, `cb`, etc.), Rust error highlighting (`error[E0xxx]`, `warning:`, `note:`), clickable `file:line` jumps, and `48.dp` accessible touch targets. |
| **Built-In Diagnostics & Tools** | Filterable `Logcat` (App / System / Stack Traces / Tags), Diagnostics view, lazily-initialized Performance Profiler (CPU/RAM), Test Execution Dashboard, and HTTP Network Traffic Inspector. |
| **Real Build & Signing Pipeline** | On-device Java/Kotlin compilation via `OnDeviceKotlinCompiler` source lowering + `ECJ` + `:java-compiler-compat` ART compatibility layer, binary XML & uncompressed `resources.arsc` (`STORED`) generation, genuine PNG icon generation, `D8/R8` dexing into `classes.dex` (requires Android 8.0 / API 26+ on device), `apksig` v1/v2/v3 APK signing (v1 for AAB), and pre-install package verification. |
| **In-App SDK & Dependency Manager** | Bundled clean-room helpers under `app/src/main/assets/sdk/` (`core-lambda-stubs.jar`, `jvm-core-stubs.jar`, `sdk-catalog.json`), SDK downloads, and live dependency lookup across `Maven Central`, `Google Maven`, `pub.dev`, and `crates.io` with offline `maven_cache` reuse. |
| **OpenRouter AI Assistant** | Full-screen assistant powered by **OpenRouter** (`Auto` and free models only), local `AndroidKeyStore (AES-256-GCM)` encrypted API key storage, customizable **AI Skills** (30 icons, JSON/Markdown import & export), file/image attachments, built-in web search (SSRF-guarded), build-error diagnosis & fix flow, and token usage logs. |
| **Full GitHub Integration** | Sign in with **Personal Access Token (`PAT`)** or **GitHub OAuth Device Flow**, clone public/private repos via URL or `owner/repo`, create & link repos, branch management, safe `Push`/`Pull` with Zip-Slip protection, and **Releases** management with direct `.apk`/`.aab` asset uploads. |
| **Performance, Caching & Unified UI** | GPU-accelerated animations via `graphicsLayer`, `16 MB` disk HTTP cache, TTL caches for AI models/fonts, per-project isolated terminal/build logs, and unified design tokens (`StudioShapes`, `StudioModalHeader`, `StudioEmptyState`, `48.dp` touch targets). |

---

## 💻 Supported Languages & File Types

| Language / Format | Extension | Syntax Highlighting | Lint & Completion | Build / Package Integration |
| --- | --- | :---: | :---: | --- |
| **Kotlin** | `.kt` | ✅ | ✅ | OnDeviceKotlinCompiler lowering + ECJ + D8 |
| **Java** | `.java` | ✅ | ✅ | ECJ + `:java-compiler-compat` + D8 / JAR |
| **XML** | `.xml` | ✅ | ✅ | Visual Layout Designer + `AndroidBinaryXmlCompiler` / `AAPT2Wrapper` |
| **Dart / Flutter** | `.dart` | ✅ | ✅ | `pubspec.yaml` validation + Flutter ZIP + `pub.dev` |
| **Rust** | `.rs` | ✅ | ✅ | Diagnostics + Rust Cargo `.zip` bundle + `crates.io` |
| **TOML (`Cargo.toml`)** | `.toml` | ✅ | ✅ | Rust crate dependency sync (`crates.io`) |
| **Gradle / KTS** | `.gradle`, `.gradle.kts` | ✅ | ✅ | Maven / Google Maven dependency sync |
| **JSON** | `.json` | ✅ | ✅ | Library metadata & AI Skills import/export |
| **Markdown** | `.md` | ✅ | — | Docs & AI Skills editing |

---

## 🧩 Project Templates (20)

Defined in [`TemplateManager.kt`](./app/src/main/java/com/omnidroid/ide/templates/TemplateManager.kt):

| # | Template ID | Display Name | Languages | `minSdk` | Output Format |
| :-: | --- | --- | --- | :-: | --- |
| 1 | `empty` | Empty Project | Kotlin / Java | 21 | APK / AAB |
| 2 | `androidx` | AndroidX Project | Kotlin / Java | 21 | APK / AAB |
| 3 | `compose` | Jetpack Compose | Kotlin | 21 | APK / AAB |
| 4 | `viewbinding` | ViewBinding | Kotlin / Java | 21 | APK / AAB |
| 5 | `bottom_nav` | Bottom Navigation App | Kotlin / Java | 21 | APK / AAB |
| 6 | `nav_drawer` | Navigation Drawer | Kotlin / Java | 21 | APK / AAB |
| 7 | `tabs_pager` | Tabbed Dashboard | Kotlin / Java | 21 | APK / AAB |
| 8 | `login_auth` | Login & Dashboard | Kotlin / Java | 21 | APK / AAB |
| 9 | `settings_app` | Notes & Settings | Kotlin / Java | 21 | APK / AAB |
| 10 | `splash` | Splash Screen | Kotlin / Java | 21 | APK / AAB |
| 11 | `admob` | Admob Banner | Kotlin / Java | 21 | APK / AAB |
| 12 | `game` | Android Game (`SurfaceView`) | Kotlin / Java | 21 | APK / AAB |
| 13 | `libgdx` | Libgdx 2D Game | Java | 19 | APK / AAB |
| 14 | `library` | Android Library | Kotlin / Java | 21 | `.aar` |
| 15 | `java_app` | Java Application | Kotlin / Java | 21 | Executable `.jar` |
| 16 | `java_lib` | Java Library | Kotlin / Java | 21 | `.jar` |
| 17 | `flutter` | Basic Flutter | Dart | 21 | Flutter `.zip` |
| 18 | `rust_cli` | Rust CLI App | Rust | 21 | Rust Cargo `.zip` |
| 19 | `rust_lib` | Rust Library Crate | Rust | 21 | Rust Cargo `.zip` |
| 20 | `rust_android` | Rust Android JNI | Rust + Kotlin | 24 | APK / AAB + JNI |

> [!TIP]
> Switch between **Classic Grid** and **3D Glass Carousel (HorizontalPager 3D)** in Settings or directly from the Templates header bar.

---

## ⌨️ Terminal Commands & Aliases

Implemented in [`ConsoleViewModel.kt`](./app/src/main/java/com/omnidroid/ide/terminal/ConsoleViewModel.kt) with isolated per-project sessions:

### Full Commands

| Command | Description |
| --- | --- |
| `help` | List all supported toolchain commands and aliases |
| `build [--debug\|--release\|--aab]` | Run real build pipeline with HTTPS dependency verification |
| `gradle [assembleDebug\|assembleRelease\|bundleRelease\|clean]` | Execute Gradle build or clean task |
| `sdk list` | Display all SDK/toolchain packages and on-disk status |
| `sdk status` | Check installed prerequisites and disk usage |
| `sdk install <pkg_id>` | Download & extract an official SDK package via HTTPS |
| `sdk uninstall <pkg_id>` | Remove an installed SDK package from disk |
| `kotlinc [file.kt]` | Run syntax & diagnostic checks on Kotlin files |
| `javac [file.java]` | Run syntax & diagnostic checks on Java files |
| `rustc [file.rs\|--version]` | Analyze Rust files or display compiler version |
| `cargo [check\|build [--release]\|test\|clean\|--version]` | Run Cargo check, build, tests, or clean |
| `lint` | Run AST diagnostics across the active project |
| `deps` | Verify `build.gradle(.kts)` / `pubspec.yaml` / `Cargo.toml` live over HTTPS |
| `aapt2` | Validate XML and link resources table |
| `dex` | Run D8 bytecode dexing pass |
| `tree` | Print workspace file hierarchy |
| `pwd` / `whoami` / `ver` | Show active path, project scope, and Studio version |
| `clean` | Purge the project's `build/` directory |
| `clear` | Clear terminal screen output |

### Short Aliases

| Alias | Expanded Command | Alias | Expanded Command |
| :---: | --- | :---: | --- |
| `b` | `build` | `l` | `lint` |
| `br` | `build --release` | `d` | `deps` |
| `ba` | `build --aab` | `s` | `sdk status` |
| `c` | `clean` | `ls` | `tree` |
| `cls` | `clear` | `h` or `?` | `help` |
| `cc` | `cargo check` | `ct` | `cargo test` |
| `cb` | `cargo build` | — | — |

---

## 📦 Internal SDK & Toolchain Packages

The in-app package manager ([`SdkPackageManager.kt`](./app/src/main/java/com/omnidroid/ide/sdk/SdkPackageManager.kt)) downloads and installs these official packages on demand (with DNS-over-HTTPS fallback):

| Package ID | Name | Essential? | Default Version | Official Source / Download |
| --- | --- | :---: | --- | --- |
| `android_sdk` | Android SDK Platforms (`android.jar`) | ✅ | API 35 (API 24–36) | [Android SDK Platforms](https://developer.android.com/studio/releases/platforms) · [platform-35_r02.zip](https://dl.google.com/android/repository/platform-35_r02.zip) |
| `android_build_tools` | Android SDK Build-Tools (`aapt2`, `d8`, `zipalign`, `aidl`) | ✅ | Build-Tools 35.0.1 | [Build-Tools Releases](https://developer.android.com/tools/releases/build-tools) · [r35.0.1 Linux](https://dl.google.com/android/repository/build-tools_r35.0.1_linux.zip) |
| `androidx_core_bundle` | AndroidX, AppCompat & Material Bundle | ✅ | Bundle 2024.10 | [AndroidX Versions](https://developer.android.com/jetpack/androidx/versions) · [Google Maven](https://dl.google.com/dl/android/maven2/androidx/appcompat/appcompat/1.7.0/appcompat-1.7.0.aar) |
| `compose_runtime` | Jetpack Compose & Material 3 Libraries | Optional | Compose BOM 2024.10.00 | [Compose Releases](https://developer.android.com/jetpack/androidx/releases/compose) · [ui-android-1.7.4.aar](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-android/1.7.4/ui-android-1.7.4.aar) |
| `java_jdk` | Java OpenJDK (Adoptium Temurin / Corretto) | ✅ | OpenJDK 17 LTS (8/11/17/21) | [Adoptium Temurin](https://adoptium.net/temurin/releases) · [GitHub Releases](https://github.com/adoptium/temurin17-binaries/releases) |
| `kotlin_compiler` | Kotlin Compiler & K2 Engine (`kotlinc`) | ✅ | Kotlin 2.0.21 (1.9.24–2.1.0) | [JetBrains/kotlin](https://github.com/JetBrains/kotlin/releases) · [kotlin-compiler-2.0.21.zip](https://github.com/JetBrains/kotlin/releases/download/v2.0.21/kotlin-compiler-2.0.21.zip) |
| `kotlin_extensions` | Kotlinx Coroutines & Serialization SDK | Optional | Coroutines 1.9.0 + Serialization 1.7.3 | [Kotlin/kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) · [Maven Central](https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.9.0/kotlinx-coroutines-core-jvm-1.9.0.jar) |
| `xml_tools` | Android Resource & XML Tools (`AAPT2`) | ✅ | AAPT2 8.7.2 (8.4.1–8.7.2) | [Google Maven AAPT2](https://maven.google.com/web/index.html#com.android.tools.build:aapt2) · [aapt2-8.7.2 Linux](https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/8.7.2-12006047/aapt2-8.7.2-12006047-linux.jar) |
| `dex_signing_tools` | D8 / R8 Dexer & ApkSigner (`apksig`) | Optional | R8 8.5.35 + ApkSig 8.5.2 | [Android D8 Docs](https://developer.android.com/tools/d8) · [r8-8.5.35.jar](https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar) |
| `gradle_dist` | Gradle Build System | Optional | Gradle 8.10.2 (8.7–8.10.2) | [Gradle Releases](https://gradle.org/releases) · [gradle-8.10.2-bin.zip](https://services.gradle.org/distributions/gradle-8.10.2-bin.zip) |
| `android_platform_tools` | Android SDK Platform-Tools (`adb`, `fastboot`) | Optional | Latest (37.0.3) | [Platform-Tools](https://developer.android.com/tools/releases/platform-tools) · [platform-tools Linux](https://dl.google.com/android/repository/platform-tools-latest-linux.zip) |
| `android_cmdline_tools` | Android SDK Command-Line Tools | Optional | Cmdline-Tools 16.0 (13.0/16.0) | [Android CLI Tools](https://developer.android.com/tools) · [commandlinetools 16.0](https://dl.google.com/android/repository/commandlinetools-linux-16111833_latest.zip) |
| `android_ndk` | Android NDK & CMake (C/C++ JNI) | Optional | NDK r27c LTS (r26d/r27c) | [Android NDK Downloads](https://developer.android.com/ndk/downloads) · [android-ndk-r27c](https://dl.google.com/android/repository/android-ndk-r27c-linux.zip) |
| `flutter_dart` | Flutter SDK (with Dart) | Optional | Flutter 3.24.4 + Dart 3.5 | [Flutter Install](https://docs.flutter.dev/get-started/install) · [flutter_linux_3.24.4](https://storage.googleapis.com/flutter_infra_release/releases/stable/linux/flutter_linux_3.24.4-stable.tar.xz) |
| `dart_sdk` | Dart SDK Standalone (ARM64) | Optional | Dart 3.5.4 (3.4.4/3.5.4) | [Dart SDK Archive](https://dart.dev/get-dart/archive) · [dartsdk-arm64-3.5.4](https://storage.googleapis.com/dart-archive/channels/stable/release/3.5.4/sdk/dartsdk-linux-arm64-release.zip) |
| `rust_toolchain` | Rust Toolchain (`rustc` + `cargo` + `std`) | Optional | Rust 1.84.0 (ARM64) | [Rust Install](https://www.rust-lang.org/tools/install) · [rustc-1.84.0 ARM64](https://static.rust-lang.org/dist/rustc-1.84.0-aarch64-unknown-linux-gnu.tar.gz) |
| `rust_android_targets` | Rust Android Targets (`aarch64` / `armv7`) | Optional | Android std 1.84.0 | [Rustup Cross-Compile](https://rust-lang.github.io/rustup/cross-compilation.html) · [rust-std aarch64-android](https://static.rust-lang.org/dist/rust-std-1.84.0-aarch64-linux-android.tar.gz) |

---

## 🌐 External Package Registries & APIs

| Registry / Service | Purpose | Official Link |
| --- | --- | --- |
| **Google Maven** | Resolve & download AndroidX, Material, Compose, and AAPT2 artifacts | [maven.google.com](https://maven.google.com) · [dl.google.com/dl/android/maven2](https://dl.google.com/dl/android/maven2) |
| **Maven Central** | Search & resolve Java/Kotlin/LibGDX dependencies | [repo1.maven.org/maven2](https://repo1.maven.org/maven2) |
| **pub.dev** | Query & inspect Dart/Flutter packages | [pub.dev](https://pub.dev) |
| **crates.io** | Live Rust crate search & `Cargo.toml` management | [crates.io](https://crates.io) |
| **OpenRouter API** | In-app AI coding assistant (free models & Auto mode) | [openrouter.ai](https://openrouter.ai) |
| **GitHub API / OAuth** | Auth, cloning, branches, sync & Releases management | [github.com](https://github.com) · [api.github.com](https://api.github.com) |

---

## ⚙️ Core Libraries Used by OmniDroid Studio

Directly sourced from [`gradle/libs.versions.toml`](./gradle/libs.versions.toml) and [`app/build.gradle.kts`](./app/build.gradle.kts):

| Category | Library / Tool | Version | Official Link |
| --- | --- | --- | --- |
| **Build System** | Android Gradle Plugin (`AGP`) | `9.1.1` | [developer.android.com/build](https://developer.android.com/build) |
| **Language** | Kotlin / KSP | `2.2.10` / `2.3.5` | [kotlinlang.org](https://kotlinlang.org) · [google/ksp](https://github.com/google/ksp) |
| **UI** | Jetpack Compose BOM + Material 3 | `2024.09.00` | [developer.android.com/compose](https://developer.android.com/compose) |
| **Local Persistence** | AndroidX Room (`runtime`, `ktx`, `compiler`) | `2.7.0` | [developer.android.com/training/data-storage/room](https://developer.android.com/training/data-storage/room) |
| **Concurrency** | Kotlinx Coroutines (`core`, `android`) | `1.10.2` | [Kotlin/kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) |
| **Networking** | OkHttp + Logging Interceptor / Retrofit | `4.10.0` / `2.12.0` | [square/okhttp](https://github.com/square/okhttp) · [square/retrofit](https://github.com/square/retrofit) |
| **JSON** | Moshi (`moshi-kotlin`, `codegen`) | `1.15.2` | [square/moshi](https://github.com/square/moshi) |
| **Compiler Engine** | Eclipse JDT (`ecj`) | `3.33.0` | [eclipse-jdt/eclipse.jdt.core](https://github.com/eclipse-jdt/eclipse.jdt.core) |
| **DEX Tooling** | Android R8 / D8 | `8.0.40` | [r8.googlesource.com](https://r8.googlesource.com/r8) |
| **APK Signing** | Android `apksig` | `8.11.1` | [developer.android.com/tools/apksigner](https://developer.android.com/tools/apksigner) |
| **Secrets** | Secrets Gradle Plugin | `2.0.1` | [google/secrets-gradle-plugin](https://github.com/google/secrets-gradle-plugin) |
| **Cloud & Auth (Optional)** | Firebase BoM (`firestore`, `auth`, `appcheck`) + Credentials | `34.17.0` / `1.5.0` | [firebase.google.com/docs/android](https://firebase.google.com/docs/android/setup) |
| **Testing** | JUnit 4 / Robolectric / Compose UI Test | `4.13.2` / `4.16.1` | [robolectric.org](https://robolectric.org) |

> [!NOTE]
> The repository includes the internal [`:java-compiler-compat`](./java-compiler-compat) module providing `javax.lang.model.*`, `javax.tools.*`, and `javax.annotation.processing.*` stubs required to run `ECJ 3.33.0` on Android ART without `NoClassDefFoundError`.

---

## 🗂 Project Structure & Quick File Links

```text
OmniDroid-Studio/
├── app/
│   ├── build.gradle.kts              # App config, versioning & archiveDebugApk task
│   ├── proguard-rules.pro            # ProGuard rules
│   └── src/main/
│       ├── AndroidManifest.xml       # Permissions, MainActivity & FileProvider
│       ├── res/                      # App icons, strings.xml & themes
│       └── java/com/omnidroid/ide/
│           ├── ai/                   # OpenRouter client, skills & usage logs
│           ├── compiler/             # Build pipeline, ECJ, AAPT2, D8/R8 & apksig
│           ├── data/                 # Room database & repositories
│           ├── dependencies/         # Maven / pub.dev / crates.io resolver
│           ├── designer/             # Visual XML layout designer & preview
│           ├── editor/               # Syntax highlighting, lint & completion
│           ├── emulator/             # Built-in virtual device emulator
│           ├── git/ & github/        # Git state, GitHub API & Releases
│           ├── keymap/               # Keyboard shortcuts configuration
│           ├── network/              # HTTP traffic inspector & disk cache
│           ├── profiler/             # CPU / RAM performance profiler
│           ├── resourcemanager/      # Resources manager (strings, colors, layouts)
│           ├── sdk/                  # SDK & toolchain download manager
│           ├── search/               # Global search & replace
│           ├── templates/            # 20 built-in templates & sources
│           ├── terminal/             # Shell engine, aliases & Logcat
│           ├── testing/              # Test execution dashboard
│           ├── theme/                # Theme customization
│           └── ui/                   # Compose screens & unified components
├── java-compiler-compat/             # ART compatibility layer for Java Compiler APIs
├── gradle/libs.versions.toml         # Version catalog for libraries & plugins
├── builds/
│   ├── VERSIONS.md                   # Detailed Arabic release archive
│   └── debug/                        # Rolling single latest APK archive
├── .env.example                      # Optional environment variable template
├── settings.gradle.kts               # Gradle modules & repositories
├── README.md                         # Primary Arabic documentation
└── README.en.md                      # Companion English documentation
```

### Quick Links

- [`builds/VERSIONS.md`](./builds/VERSIONS.md) — Full rolling release changelog and checksums.
- [`app/build.gradle.kts`](./app/build.gradle.kts) — Build config (`2.6.1`), `R8` release minification, and `archiveDebugApk` task.
- [`app/src/main/assets/sdk/sdk-catalog.json`](./app/src/main/assets/sdk/sdk-catalog.json) — Bundled offline helper toolchain catalog.
- [`gradle/libs.versions.toml`](./gradle/libs.versions.toml) — Dependency version catalog.
- [`app/src/main/AndroidManifest.xml`](./app/src/main/AndroidManifest.xml) — Manifest and permissions.
- [`app/src/main/res/values/strings.xml`](./app/src/main/res/values/strings.xml) — String resources.
- [`.env.example`](./.env.example) — Optional secrets template.
- [`settings.gradle.kts`](./settings.gradle.kts) — Gradle modules (`:app`, `:java-compiler-compat`).

---

## 🚀 Installation & Building from Source

### Option 1: Build and Install Locally

> [!NOTE]
> The prebuilt APK (`builds/debug/OmniDroid-Studio-v2.6.1-debug.apk`) is not committed to the repository; it is generated locally when you run `./gradlew :app:assembleDebug` (use `./gradlew :app:assembleRelease` for best Compose scrolling performance with `R8`).

1. Build the APK from source and install it on an Android device (Android 7.0+ to run; Android 8.0 / API 26+ required for in-app `D8/R8` dexing).
2. Allow installation from your file source and install the APK.
3. Open the **SDK Manager** inside the app to download required external toolchains (e.g. `android_sdk`) for your project type.

> [!IMPORTANT]
> `builds/debug/` keeps **only the latest release APK**; `archiveDebugApk` in [`app/build.gradle.kts`](./app/build.gradle.kts) atomically replaces older builds.

### Option 2: Build from Source

**Prerequisites:** JDK 17+, Android Studio / Android SDK (`API 36`, `Build-Tools`).

```bash
# 1. Clone the repository (replace with your GitHub repository URL)
git clone <GITHUB_REPO_URL>
cd OmniDroid-Studio

# 2. (Optional) Copy environment template for GitHub OAuth Device Flow
cp .env.example .env

# 3. Run local tests (Unit + Robolectric)
./gradlew :app:testDebugUnitTest

# 4. Run Android Lint
./gradlew :app:lintDebug

# 5. Build Debug APK (automatically archived under builds/debug/)
./gradlew :app:assembleDebug
```

---

## 🔑 Environment Secrets & Service Configuration

| Key / Setting | Location | Required? | Purpose |
| --- | --- | :---: | --- |
| `GITHUB_CLIENT_ID` | `.env` — see [`.env.example`](./.env.example) | Optional | Enables **GitHub OAuth Device Flow** (otherwise use a `PAT` directly) |
| **OpenRouter API Key** | Inside the app's **AI Settings** screen | Optional | Enables the AI assistant (free models & Auto mode); stored encrypted via `AndroidKeyStore (AES-256-GCM)` |
| **Git Identity (`user.name` / `user.email`)** | Inside the app's **Settings** screen | Optional | Authors commits pushed to GitHub |

> [!WARNING]
> Never commit `.env`, signing keystores (`*.jks` / `*.keystore`), or personal API tokens to a public GitHub repository.

---

## 🔐 Permissions, Security & Privacy

### Declared Permissions ([`AndroidManifest.xml`](./app/src/main/AndroidManifest.xml))

| Permission | Purpose |
| --- | --- |
| `android.permission.INTERNET` | Download SDK packages, verify Maven/`pub.dev`/`crates.io` deps, GitHub integration, and OpenRouter AI |
| `android.permission.ACCESS_NETWORK_STATE` | Check connectivity before downloads and sync |
| `android.permission.REQUEST_INSTALL_PACKAGES` | Launch Android's package installer for APKs built by the user |
| `android.permission.POST_NOTIFICATIONS` | Display build and download status notifications |

### Security Practices
- **GitHub** tokens and **OpenRouter** API keys are encrypted locally using **`AndroidKeyStore (AES-256-GCM)`**.
- `Authorization` headers are automatically redacted in the HTTP Network Inspector (`IdeNetworkTrafficRecorder`).
- Archive extraction (`Pull` / `SDK`) validates paths against `Zip-Slip` traversal.
- `.env`, signing keys, `build/`, and `.git/` are excluded automatically when pushing to GitHub.

---

## 🤝 Contributing, Release History & License

### Contributing
Contributions, bug reports, and feature ideas are welcome:
1. Fork the repository and create a feature branch (`git checkout -b feature/your-feature`).
2. Follow the modular architecture, theme-linked UI tokens, and `48.dp` accessible touch targets.
3. Run `./gradlew :app:testDebugUnitTest` and `./gradlew :app:lintDebug` before opening a **Pull Request**.
4. Include a clear summary and screenshots for UI changes.

### Release History
- Full release notes and SHA-256 checksums: [**`builds/VERSIONS.md`**](./builds/VERSIONS.md).
- Latest release: **`v2.6.1`** (upgraded theme-linked Terminal + unified design & `48.dp` targets across all modals/tools + `96/96` active tests passing).

### License
No `LICENSE` file is currently present in this repository. Before publishing publicly as open source, consider adding a `LICENSE` file (e.g., **MIT** or **Apache-2.0**) at the root while accounting for upstream licenses of bundled/downloaded tools (**ECJ**, **R8**, **OpenJDK**, **Kotlin**, and **Rust**).

---

<div align="center">
  Built for Android, Kotlin, Flutter & Rust developers • <strong>OmniDroid Studio v2.6.1</strong>
</div>

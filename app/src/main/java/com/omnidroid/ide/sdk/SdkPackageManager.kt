package com.omnidroid.ide.sdk

import android.content.Context
import android.content.SharedPreferences
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.network.IdeNetworkTrafficRecorder
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

class SdkPackageManager private constructor(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("omnidroid_sdk_packages_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val resilientDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return try {
                Dns.SYSTEM.lookup(hostname)
            } catch (sysErr: UnknownHostException) {
                val dohAddrs = resolveViaDoH(hostname)
                if (dohAddrs.isNotEmpty()) dohAddrs else throw sysErr
            }
        }

        private fun resolveViaDoH(hostname: String): List<InetAddress> {
            val encoded = runCatching { URLEncoder.encode(hostname, "UTF-8") }.getOrNull() ?: return emptyList()
            val endpoints = listOf(
                "https://8.8.8.8/resolve?name=$encoded&type=A",
                "https://1.1.1.1/dns-query?name=$encoded&type=A"
            )
            for (ep in endpoints) {
                val resolved = runCatching {
                    val conn = (URL(ep).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4000
                        readTimeout = 4000
                        setRequestProperty("Accept", "application/dns-json")
                    }
                    try {
                        if (conn.responseCode in 200..299) {
                            val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
                            val answers = JSONObject(jsonText).optJSONArray("Answer") ?: JSONArray()
                            buildList {
                                for (i in 0 until answers.length()) {
                                    val ans = answers.optJSONObject(i) ?: continue
                                    if (ans.optInt("type") == 1) {
                                        val ip = ans.optString("data").trim()
                                        if (ip.isNotEmpty()) add(InetAddress.getByName(ip))
                                    }
                                }
                            }
                        } else emptyList()
                    } finally {
                        conn.disconnect()
                    }
                }.getOrDefault(emptyList())
                if (resolved.isNotEmpty()) return resolved
            }
            return emptyList()
        }
    }

    private val downloadClient by lazy {
        IdeNetworkTrafficRecorder.client.newBuilder()
            .dns(resilientDns)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    val baseSdkDir: File
        get() = File(context.filesDir, "sdk_packages").apply { if (!exists()) mkdirs() }

    private val _definitions = MutableStateFlow<List<SdkPackageDefinition>>(defaultDefinitions())
    val definitions: StateFlow<List<SdkPackageDefinition>> = _definitions.asStateFlow()

    private val _installedPackages = MutableStateFlow<Map<String, InstalledPackageRecord>>(emptyMap())
    val installedPackages: StateFlow<Map<String, InstalledPackageRecord>> = _installedPackages.asStateFlow()

    private val _activeDownloads = MutableStateFlow<Map<String, SdkDownloadProgress>>(emptyMap())
    val activeDownloads: StateFlow<Map<String, SdkDownloadProgress>> = _activeDownloads.asStateFlow()

    private val _downloadErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val downloadErrors: StateFlow<Map<String, String>> = _downloadErrors.asStateFlow()

    @Volatile
    private var cachedToolchainIndex: SdkToolchainIndex? = null
    private val indexLock = Any()

    init {
        loadInstalledPackages()
    }

    private fun defaultDefinitions(): List<SdkPackageDefinition> = listOf(
        SdkPackageDefinition(
            id = "android_sdk",
            name = "Android SDK Platforms (android.jar)",
            arabicTitle = "منصات Android SDK الرسمية (API 24–36)",
            type = SdkPackageType.ANDROID_SDK,
            description = "ملف android.jar الأساسي وبيئة واجهات برمجة أندرويد (Bootclasspath) المطلوب لتجميع أي تطبيق أندرويد بدون أخطاء.",
            officialWebsite = "https://developer.android.com/studio/releases/platforms",
            isEssentialForBuild = true,
            defaultVersion = "API 35 (Android 15)",
            versions = listOf(
                SdkVersionOption(
                    version = "API 36 (Android 16)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-36_r02.zip",
                    sizeBytes = 65_878_410L,
                    isRecommended = false,
                    releaseNotes = "منصة Android 16 (Baklava)"
                ),
                SdkVersionOption(
                    version = "API 35 (Android 15)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-35_r02.zip",
                    sizeBytes = 64_273_788L,
                    isRecommended = true,
                    releaseNotes = "منصة Android 15 (Vanilla Ice Cream) — موصى بها للتجميع"
                ),
                SdkVersionOption(
                    version = "API 34 (Android 14)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-34-ext12_r01.zip",
                    sizeBytes = 63_559_957L,
                    isRecommended = false,
                    releaseNotes = "منصة Android 14 (Upside Down Cake)"
                ),
                SdkVersionOption(
                    version = "API 33 (Android 13)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-33-ext5_r01.zip",
                    sizeBytes = 67_581_187L,
                    isRecommended = false,
                    releaseNotes = "منصة Android 13 (Tiramisu)"
                ),
                SdkVersionOption(
                    version = "API 32 (Android 12L)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-32_r01.zip",
                    sizeBytes = 66_108_299L,
                    isRecommended = false,
                    releaseNotes = "منصة Android 12L للأجهزة اللوحية والشاشات الكبيرة"
                ),
                SdkVersionOption(
                    version = "API 31 (Android 12)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-31_r01.zip",
                    sizeBytes = 56_475_526L,
                    isRecommended = false,
                    releaseNotes = "منصة Android 12 (Snow Cone)"
                ),
                SdkVersionOption(
                    version = "API 30 (Android 11)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-30_r03.zip",
                    sizeBytes = 52_328_361L,
                    isRecommended = false,
                    releaseNotes = "منصة Android 11 (Red Velvet Cake)"
                ),
                SdkVersionOption(
                    version = "API 29 (Android 10)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-29_r05.zip",
                    sizeBytes = 78_293_913L,
                    isRecommended = false,
                    releaseNotes = "منصة Android 10 (Quince Tart)"
                ),
                SdkVersionOption(
                    version = "API 28 (Android 9.0)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-28_r06.zip",
                    sizeBytes = 75_565_084L,
                    isRecommended = false,
                    releaseNotes = "منصة Android 9 Pie"
                ),
                SdkVersionOption(
                    version = "API 26 (Android 8.0)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-26_r02.zip",
                    sizeBytes = 63_623_734L,
                    isRecommended = false,
                    releaseNotes = "منصة Android 8.0 Oreo"
                ),
                SdkVersionOption(
                    version = "API 24 (Android 7.0)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-24_r02.zip",
                    sizeBytes = 82_648_154L,
                    isRecommended = false,
                    releaseNotes = "الحد الأدنى لدعم الأجهزة القديمة (Nougat)"
                )
            )
        ),
        SdkPackageDefinition(
            id = "android_build_tools",
            name = "Android SDK Build-Tools (AAPT2, D8, Zipalign, AIDL)",
            arabicTitle = "أدوات بناء Android SDK Build-Tools",
            type = SdkPackageType.ANDROID_TOOLS,
            description = "حزمة Build-Tools الرسمية (aapt2 و d8 و zipalign و apksigner و aidl) اللازمة لتحزيم الموارد وملفات DEX.",
            officialWebsite = "https://developer.android.com/tools/releases/build-tools",
            isEssentialForBuild = true,
            defaultVersion = "Build-Tools 35.0.1",
            versions = listOf(
                SdkVersionOption(
                    version = "Build-Tools 35.0.1",
                    downloadUrl = "https://dl.google.com/android/repository/build-tools_r35.0.1_linux.zip",
                    sizeBytes = 61_959_297L,
                    isRecommended = true,
                    releaseNotes = "أحدث أدوات البناء المتوافقة مع Android 15 (API 35)"
                ),
                SdkVersionOption(
                    version = "Build-Tools 35.0.0",
                    downloadUrl = "https://dl.google.com/android/repository/build-tools_r35_linux.zip",
                    sizeBytes = 61_958_799L,
                    isRecommended = false,
                    releaseNotes = "أدوات البناء القياسية لـ Android 15 (API 35)"
                ),
                SdkVersionOption(
                    version = "Build-Tools 34.0.0",
                    downloadUrl = "https://dl.google.com/android/repository/build-tools_r34-linux.zip",
                    sizeBytes = 61_224_257L,
                    isRecommended = false,
                    releaseNotes = "متوافقة مع Android 14 (API 34)"
                ),
                SdkVersionOption(
                    version = "Build-Tools 33.0.3",
                    downloadUrl = "https://dl.google.com/android/repository/build-tools_r33.0.3-linux.zip",
                    sizeBytes = 56_003_317L,
                    isRecommended = false,
                    releaseNotes = "نسخة مستقرة لتطبيقات Android 13"
                ),
                SdkVersionOption(
                    version = "Build-Tools 30.0.3",
                    downloadUrl = "https://dl.google.com/android/repository/build-tools_r30.0.3-linux.zip",
                    sizeBytes = 53_134_793L,
                    isRecommended = false,
                    releaseNotes = "للمشاريع التراثية المتوافقة مع API 30"
                )
            )
        ),
        SdkPackageDefinition(
            id = "androidx_core_bundle",
            name = "AndroidX, AppCompat & Material Components Bundle",
            arabicTitle = "مكتبات AndroidX و AppCompat و Material",
            type = SdkPackageType.ANDROIDX_JETPACK,
            description = "تثبيت محلي مباشر لمكتبات AppCompatActivity و Material Components و Core-KTX و ConstraintLayout و Fragment و RecyclerView على Classpath المترجم.",
            officialWebsite = "https://developer.android.com/jetpack/androidx/versions",
            isEssentialForBuild = true,
            defaultVersion = "AndroidX Bundle 2024.10",
            versions = listOf(
                SdkVersionOption(
                    version = "AndroidX Bundle 2024.10",
                    downloadUrl = "https://dl.google.com/dl/android/maven2/androidx/appcompat/appcompat/1.7.0/appcompat-1.7.0.aar",
                    sizeBytes = 6_525_208L,
                    isRecommended = true,
                    releaseNotes = "AppCompat 1.7.0 + Material 1.12.0 + Core-KTX 1.13.1 + ConstraintLayout 2.1.4 + Activity + Fragment",
                    additionalUrls = listOf(
                        "https://dl.google.com/dl/android/maven2/androidx/appcompat/appcompat-resources/1.7.0/appcompat-resources-1.7.0.aar",
                        "https://dl.google.com/dl/android/maven2/androidx/core/core/1.13.1/core-1.13.1.aar",
                        "https://dl.google.com/dl/android/maven2/androidx/core/core-ktx/1.13.1/core-ktx-1.13.1.aar",
                        "https://dl.google.com/dl/android/maven2/androidx/activity/activity/1.9.2/activity-1.9.2.aar",
                        "https://dl.google.com/dl/android/maven2/androidx/fragment/fragment/1.8.3/fragment-1.8.3.aar",
                        "https://dl.google.com/dl/android/maven2/androidx/constraintlayout/constraintlayout/2.1.4/constraintlayout-2.1.4.aar",
                        "https://dl.google.com/dl/android/maven2/androidx/recyclerview/recyclerview/1.3.2/recyclerview-1.3.2.aar",
                        "https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-common/2.8.6/lifecycle-common-2.8.6.jar",
                        "https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-android/2.8.6/lifecycle-viewmodel-android-2.8.6.aar",
                        "https://dl.google.com/dl/android/maven2/com/google/android/material/material/1.12.0/material-1.12.0.aar"
                    )
                ),
                SdkVersionOption(
                    version = "AndroidX Bundle 1.6.1 (Classic)",
                    downloadUrl = "https://dl.google.com/dl/android/maven2/androidx/appcompat/appcompat/1.6.1/appcompat-1.6.1.aar",
                    sizeBytes = 4_752_079L,
                    isRecommended = false,
                    releaseNotes = "AppCompat 1.6.1 + Material 1.11.0 + Core 1.12.0",
                    additionalUrls = listOf(
                        "https://dl.google.com/dl/android/maven2/androidx/core/core/1.12.0/core-1.12.0.aar",
                        "https://dl.google.com/dl/android/maven2/com/google/android/material/material/1.11.0/material-1.11.0.aar"
                    )
                )
            )
        ),
        SdkPackageDefinition(
            id = "compose_runtime",
            name = "Jetpack Compose & Material 3 Libraries",
            arabicTitle = "مكتبات Jetpack Compose و Material 3",
            type = SdkPackageType.ANDROIDX_JETPACK,
            description = "حزم Compose UI و Material 3 و Runtime و Foundation و Activity-Compose من Google Maven لتجميع تطبيقات Compose.",
            officialWebsite = "https://developer.android.com/jetpack/androidx/releases/compose",
            isEssentialForBuild = false,
            defaultVersion = "Compose BOM 2024.10.00",
            versions = listOf(
                SdkVersionOption(
                    version = "Compose BOM 2024.10.00",
                    downloadUrl = "https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-android/1.7.4/ui-android-1.7.4.aar",
                    sizeBytes = 18_385_894L,
                    isRecommended = true,
                    releaseNotes = "Compose UI 1.7.4 + Material3 1.3.0 + Foundation 1.7.4 + Runtime 1.7.4",
                    additionalUrls = listOf(
                        "https://dl.google.com/dl/android/maven2/androidx/compose/material3/material3-android/1.3.0/material3-android-1.3.0.aar",
                        "https://dl.google.com/dl/android/maven2/androidx/compose/runtime/runtime-android/1.7.4/runtime-android-1.7.4.aar",
                        "https://dl.google.com/dl/android/maven2/androidx/compose/foundation/foundation-android/1.7.4/foundation-android-1.7.4.aar",
                        "https://dl.google.com/dl/android/maven2/androidx/activity/activity-compose/1.9.2/activity-compose-1.9.2.aar"
                    )
                )
            )
        ),
        SdkPackageDefinition(
            id = "java_jdk",
            name = "Java OpenJDK (Adoptium Temurin)",
            arabicTitle = "بيئة ومترجم Java OpenJDK",
            type = SdkPackageType.JAVA_JDK,
            description = "مترجم javac وبيئة تشغيل Java JDK (8/11/17/21) لتصريف شيفرة Java وتوليد ملفات البايت كود .class.",
            officialWebsite = "https://adoptium.net/temurin/releases",
            isEssentialForBuild = true,
            defaultVersion = "OpenJDK 17 LTS",
            versions = listOf(
                SdkVersionOption(
                    version = "OpenJDK 17 LTS",
                    downloadUrl = "https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.21%2B9/OpenJDK17U-jdk_aarch64_linux_hotspot_17.0.21_9.tar.gz",
                    sizeBytes = 192_336_814L,
                    isRecommended = true,
                    releaseNotes = "النسخة القياسية المعتمدة لأحدث إصدارات Gradle و Android Gradle Plugin",
                    fallbackUrls = listOf(
                        "https://corretto.aws/downloads/latest/amazon-corretto-17-aarch64-linux-jdk.tar.gz",
                        "https://api.adoptium.net/v3/binary/latest/17/ga/linux/aarch64/jdk/hotspot/normal/eclipse"
                    )
                ),
                SdkVersionOption(
                    version = "OpenJDK 21 LTS",
                    downloadUrl = "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13%2B9/OpenJDK21U-jdk_aarch64_linux_hotspot_21.0.13_9.tar.gz",
                    sizeBytes = 205_995_218L,
                    isRecommended = false,
                    releaseNotes = "أحدث إصدار طويل الأمد مع دعم كامل للـ Virtual Threads",
                    fallbackUrls = listOf(
                        "https://corretto.aws/downloads/latest/amazon-corretto-21-aarch64-linux-jdk.tar.gz",
                        "https://api.adoptium.net/v3/binary/latest/21/ga/linux/aarch64/jdk/hotspot/normal/eclipse"
                    )
                ),
                SdkVersionOption(
                    version = "OpenJDK 11 LTS",
                    downloadUrl = "https://github.com/adoptium/temurin11-binaries/releases/download/jdk-11.0.33%2B10/OpenJDK11U-jdk_aarch64_linux_hotspot_11.0.33_10.tar.gz",
                    sizeBytes = 192_407_458L,
                    isRecommended = false,
                    releaseNotes = "الإصدار الكلاسيكي المستقر",
                    fallbackUrls = listOf(
                        "https://corretto.aws/downloads/latest/amazon-corretto-11-aarch64-linux-jdk.tar.gz",
                        "https://api.adoptium.net/v3/binary/latest/11/ga/linux/aarch64/jdk/hotspot/normal/eclipse"
                    )
                ),
                SdkVersionOption(
                    version = "OpenJDK 8 LTS",
                    downloadUrl = "https://github.com/adoptium/temurin8-binaries/releases/download/jdk8u512-b09/OpenJDK8U-jdk_aarch64_linux_hotspot_8u512b09.tar.gz",
                    sizeBytes = 102_643_802L,
                    isRecommended = false,
                    releaseNotes = "متوافق مع المشاريع القديمة Java 1.8",
                    fallbackUrls = listOf(
                        "https://corretto.aws/downloads/latest/amazon-corretto-8-aarch64-linux-jdk.tar.gz",
                        "https://api.adoptium.net/v3/binary/latest/8/ga/linux/aarch64/jdk/hotspot/normal/eclipse"
                    )
                )
            )
        ),
        SdkPackageDefinition(
            id = "kotlin_compiler",
            name = "Kotlin Compiler & K2 Engine (kotlinc)",
            arabicTitle = "مترجم لغة Kotlin ومحرك K2",
            type = SdkPackageType.KOTLIN_COMPILER,
            description = "حزمة kotlinc و kotlin-stdlib.jar و Compose Compiler Plugin الرسمية لتصريف كود Kotlin و Jetpack Compose.",
            officialWebsite = "https://github.com/JetBrains/kotlin/releases",
            isEssentialForBuild = true,
            defaultVersion = "Kotlin 2.0.21",
            versions = listOf(
                SdkVersionOption(
                    version = "Kotlin 2.0.21",
                    downloadUrl = "https://github.com/JetBrains/kotlin/releases/download/v2.0.21/kotlin-compiler-2.0.21.zip",
                    sizeBytes = 85_822_011L,
                    isRecommended = true,
                    releaseNotes = "إصدار Kotlin 2.0.21 المستقر مع محرك K2 وإضافة Compose المدمجة"
                ),
                SdkVersionOption(
                    version = "Kotlin 2.0.20",
                    downloadUrl = "https://github.com/JetBrains/kotlin/releases/download/v2.0.20/kotlin-compiler-2.0.20.zip",
                    sizeBytes = 86_110_157L,
                    isRecommended = false,
                    releaseNotes = "محرك K2 فائق السرعة وتوافق كامل مع Jetpack Compose 1.7"
                ),
                SdkVersionOption(
                    version = "Kotlin 2.1.0",
                    downloadUrl = "https://github.com/JetBrains/kotlin/releases/download/v2.1.0/kotlin-compiler-2.1.0.zip",
                    sizeBytes = 86_409_360L,
                    isRecommended = false,
                    releaseNotes = "أحدث ميزات لغة Kotlin 2.1"
                ),
                SdkVersionOption(
                    version = "Kotlin 1.9.24",
                    downloadUrl = "https://github.com/JetBrains/kotlin/releases/download/v1.9.24/kotlin-compiler-1.9.24.zip",
                    sizeBytes = 91_056_044L,
                    isRecommended = false,
                    releaseNotes = "النسخة المستقرة الكلاسيكية للمشاريع القائمة"
                )
            )
        ),
        SdkPackageDefinition(
            id = "kotlin_extensions",
            name = "Kotlinx Coroutines & Serialization SDK",
            arabicTitle = "مكتبات Kotlinx Coroutines و Serialization",
            type = SdkPackageType.KOTLIN_COMPILER,
            description = "مكتبات البرمجة غير المتزامنة (Coroutines Android/Core) وتحويل البيانات (kotlinx-serialization-json) من Maven Central.",
            officialWebsite = "https://github.com/Kotlin/kotlinx.coroutines",
            isEssentialForBuild = false,
            defaultVersion = "Coroutines 1.9.0 + Serialization 1.7.3",
            versions = listOf(
                SdkVersionOption(
                    version = "Coroutines 1.9.0 + Serialization 1.7.3",
                    downloadUrl = "https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.9.0/kotlinx-coroutines-core-jvm-1.9.0.jar",
                    sizeBytes = 1_753_387L,
                    isRecommended = true,
                    releaseNotes = "kotlinx-coroutines-core + coroutines-android + serialization-json",
                    additionalUrls = listOf(
                        "https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-android/1.9.0/kotlinx-coroutines-android-1.9.0.jar",
                        "https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-serialization-json-jvm/1.7.3/kotlinx-serialization-json-jvm-1.7.3.jar"
                    )
                )
            )
        ),
        SdkPackageDefinition(
            id = "xml_tools",
            name = "Android Resource & XML Tools (AAPT2)",
            arabicTitle = "أدوات معالجة موارد XML و AAPT2",
            type = SdkPackageType.XML_TOOLS,
            description = "أداة AAPT2 الرسمية من Google Maven لتصريف ملفات الموارد والـ XML وتوليد R.java و resources.arsc.",
            officialWebsite = "https://maven.google.com/web/index.html#com.android.tools.build:aapt2",
            isEssentialForBuild = true,
            defaultVersion = "AAPT2 8.7.2",
            versions = listOf(
                SdkVersionOption(
                    version = "AAPT2 8.7.2",
                    downloadUrl = "https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/8.7.2-12006047/aapt2-8.7.2-12006047-linux.jar",
                    sizeBytes = 2_303_812L,
                    isRecommended = true,
                    releaseNotes = "أحدث أداة AAPT2 الرسمية من Google Maven"
                ),
                SdkVersionOption(
                    version = "AAPT2 8.5.2",
                    downloadUrl = "https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/8.5.2-11315950/aapt2-8.5.2-11315950-linux.jar",
                    sizeBytes = 2_174_058L,
                    isRecommended = false,
                    releaseNotes = "أداة AAPT2 المستقرة"
                ),
                SdkVersionOption(
                    version = "AAPT2 8.4.1",
                    downloadUrl = "https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/8.4.1-11315950/aapt2-8.4.1-11315950-linux.jar",
                    sizeBytes = 2_174_058L,
                    isRecommended = false,
                    releaseNotes = "إصدار متوافق سابق"
                )
            )
        ),
        SdkPackageDefinition(
            id = "dex_signing_tools",
            name = "D8 / R8 Dexer & ApkSigner Toolchain",
            arabicTitle = "أدوات D8 / R8 والتوقيع الرقمي (ApkSig)",
            type = SdkPackageType.XML_TOOLS,
            description = "محرك D8/R8 لتصريف بايت كود Java إلى Dalvik DEX وأداة ApkSigner للتوقيع الرقمي v1/v2/v3 من Google Maven.",
            officialWebsite = "https://developer.android.com/tools/d8",
            isEssentialForBuild = false,
            defaultVersion = "R8 8.5.35 + ApkSig 8.5.2",
            versions = listOf(
                SdkVersionOption(
                    version = "R8 8.5.35 + ApkSig 8.5.2",
                    downloadUrl = "https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar",
                    sizeBytes = 17_242_280L,
                    isRecommended = true,
                    releaseNotes = "حزمة D8/R8 و ApkSig القياسية",
                    additionalUrls = listOf(
                        "https://dl.google.com/dl/android/maven2/com/android/tools/build/apksig/8.5.2/apksig-8.5.2.jar"
                    )
                )
            )
        ),
        SdkPackageDefinition(
            id = "gradle_dist",
            name = "Gradle Build System",
            arabicTitle = "محرك تجميع وتوزيع Gradle",
            type = SdkPackageType.GRADLE,
            description = "محرك إدارة التبعيات والمكتبات وتجميع مشاريع Android و Kotlin تلقائياً عبر Gradle.",
            officialWebsite = "https://gradle.org/releases",
            isEssentialForBuild = false,
            defaultVersion = "Gradle 8.10.2 (Bin)",
            versions = listOf(
                SdkVersionOption(
                    version = "Gradle 8.10.2 (Bin)",
                    downloadUrl = "https://services.gradle.org/distributions/gradle-8.10.2-bin.zip",
                    sizeBytes = 136_715_430L,
                    isRecommended = true,
                    releaseNotes = "أحدث إصدار مستقر مع Configuration Cache وأداء محسّن"
                ),
                SdkVersionOption(
                    version = "Gradle 8.9 (Bin)",
                    downloadUrl = "https://services.gradle.org/distributions/gradle-8.9-bin.zip",
                    sizeBytes = 136_114_148L,
                    isRecommended = false,
                    releaseNotes = "دعم Java 21 و Kotlin 2.0"
                ),
                SdkVersionOption(
                    version = "Gradle 8.7 (Bin)",
                    downloadUrl = "https://services.gradle.org/distributions/gradle-8.7-bin.zip",
                    sizeBytes = 134_184_980L,
                    isRecommended = false,
                    releaseNotes = "إصدار مستقر"
                )
            )
        ),
        SdkPackageDefinition(
            id = "android_platform_tools",
            name = "Android SDK Platform-Tools (ADB, Fastboot)",
            arabicTitle = "أدوات منصة أندرويد (ADB و Fastboot)",
            type = SdkPackageType.ANDROID_TOOLS,
            description = "أدوات التصحيح والاتصال بالأجهزة ADB و Fastboot و SQLite3 الرسمية لتثبيت وفحص التطبيقات.",
            officialWebsite = "https://developer.android.com/tools/releases/platform-tools",
            isEssentialForBuild = false,
            defaultVersion = "Platform-Tools 37.0.3 (Latest)",
            versions = listOf(
                SdkVersionOption(
                    version = "Platform-Tools 37.0.3 (Latest)",
                    downloadUrl = "https://dl.google.com/android/repository/platform-tools-latest-linux.zip",
                    sizeBytes = 9_571_024L,
                    isRecommended = true,
                    releaseNotes = "أحدث إصدار رسمي من Google لأدوات ADB و Fastboot"
                )
            )
        ),
        SdkPackageDefinition(
            id = "android_cmdline_tools",
            name = "Android SDK Command-Line Tools",
            arabicTitle = "أدوات سطر أوامر Android SDK",
            type = SdkPackageType.ANDROID_TOOLS,
            description = "تتضمن sdkmanager و avdmanager و apkanalyzer و lint لإدارة المكونات وفحص الحزم.",
            officialWebsite = "https://developer.android.com/tools",
            isEssentialForBuild = false,
            defaultVersion = "Cmdline-Tools 16.0 (Latest)",
            versions = listOf(
                SdkVersionOption(
                    version = "Cmdline-Tools 16.0 (Latest)",
                    downloadUrl = "https://dl.google.com/android/repository/commandlinetools-linux-16111833_latest.zip",
                    sizeBytes = 181_052_239L,
                    isRecommended = true,
                    releaseNotes = "أحدث إصدار رسمي 16111833 لأدوات سطر الأوامر"
                ),
                SdkVersionOption(
                    version = "Cmdline-Tools 13.0",
                    downloadUrl = "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip",
                    sizeBytes = 153_607_504L,
                    isRecommended = false,
                    releaseNotes = "الإصدار المستقر السابق 11076708 لأدوات سطر الأوامر"
                )
            )
        ),
        SdkPackageDefinition(
            id = "android_ndk",
            name = "Android NDK & CMake (C/C++ Native JNI)",
            arabicTitle = "حزمة NDK وأدوات C/C++ الأصلية",
            type = SdkPackageType.NATIVE_NDK,
            description = "سلسلة أدوات C/C++ Clang و NDK و CMake لبناء مكتبات JNI الأصلية (.so) في تطبيقات أندرويد.",
            officialWebsite = "https://developer.android.com/ndk/downloads",
            isEssentialForBuild = false,
            defaultVersion = "NDK r27c (LTS)",
            versions = listOf(
                SdkVersionOption(
                    version = "NDK r27c (LTS)",
                    downloadUrl = "https://dl.google.com/android/repository/android-ndk-r27c-linux.zip",
                    sizeBytes = 663_987_688L,
                    isRecommended = true,
                    releaseNotes = "النسخة طويلة الأمد NDK r27c مع دعم أحجام صفحات 16KB"
                ),
                SdkVersionOption(
                    version = "NDK r26d (LTS)",
                    downloadUrl = "https://dl.google.com/android/repository/android-ndk-r26d-linux.zip",
                    sizeBytes = 668_556_491L,
                    isRecommended = false,
                    releaseNotes = "النسخة المستقرة السابقة NDK r26d"
                )
            )
        ),
        SdkPackageDefinition(
            id = "flutter_dart",
            name = "Flutter SDK (Multi-Platform + Dart)",
            arabicTitle = "حزمة Flutter الكاملة مع Dart",
            type = SdkPackageType.FLUTTER_DART,
            description = "أدوات تطوير وتجميع تطبيقات Flutter الشاملة مع محرك Dart SDK المدمج لبناء تطبيقات Android.",
            officialWebsite = "https://docs.flutter.dev/get-started/install",
            isEssentialForBuild = false,
            defaultVersion = "Flutter 3.24.4 + Dart 3.5",
            versions = listOf(
                SdkVersionOption(
                    version = "Flutter 3.24.4 + Dart 3.5",
                    downloadUrl = "https://storage.googleapis.com/flutter_infra_release/releases/stable/linux/flutter_linux_3.24.4-stable.tar.xz",
                    sizeBytes = 692_430_408L,
                    isRecommended = true,
                    releaseNotes = "حزمة فلاتر الشاملة المستقرة مع محرك دارت 3.5"
                ),
                SdkVersionOption(
                    version = "Flutter 3.22.2 + Dart 3.4",
                    downloadUrl = "https://storage.googleapis.com/flutter_infra_release/releases/stable/linux/flutter_linux_3.22.2-stable.tar.xz",
                    sizeBytes = 749_408_748L,
                    isRecommended = false,
                    releaseNotes = "إصدار Flutter 3.22 المستقر"
                )
            )
        ),
        SdkPackageDefinition(
            id = "dart_sdk",
            name = "Dart SDK Standalone (ARM64)",
            arabicTitle = "لغة وأدوات Dart SDK المستقلة",
            type = SdkPackageType.FLUTTER_DART,
            description = "محرك ومحلل لغة Dart المستقل (dartanalyzer / dart compile) لتطبيقات ومكتبات دارت على ARM64.",
            officialWebsite = "https://dart.dev/get-dart/archive",
            isEssentialForBuild = false,
            defaultVersion = "Dart SDK 3.5.4 (ARM64)",
            versions = listOf(
                SdkVersionOption(
                    version = "Dart SDK 3.5.4 (ARM64)",
                    downloadUrl = "https://storage.googleapis.com/dart-archive/channels/stable/release/3.5.4/sdk/dartsdk-linux-arm64-release.zip",
                    sizeBytes = 212_097_512L,
                    isRecommended = true,
                    releaseNotes = "حزمة Dart 3.5.4 الرسمية الخفيفة لمعمارية ARM64"
                ),
                SdkVersionOption(
                    version = "Dart SDK 3.4.4 (ARM64)",
                    downloadUrl = "https://storage.googleapis.com/dart-archive/channels/stable/release/3.4.4/sdk/dartsdk-linux-arm64-release.zip",
                    sizeBytes = 230_887_120L,
                    isRecommended = false,
                    releaseNotes = "إصدار Dart 3.4.4 المستقر"
                )
            )
        ),
        SdkPackageDefinition(
            id = "rust_toolchain",
            name = "Rust Toolchain (rustc + cargo)",
            arabicTitle = "مترجم Rust ومدير الحزم Cargo",
            type = SdkPackageType.RUST_TOOLCHAIN,
            description = "المترجم الرسمي للغة Rust ومدير الحزم Cargo ومكتبة std لمعمارية ARM64 (aarch64-unknown-linux-gnu).",
            officialWebsite = "https://www.rust-lang.org/tools/install",
            isEssentialForBuild = false,
            defaultVersion = "Rust 1.84.0 (ARM64)",
            versions = listOf(
                SdkVersionOption(
                    version = "Rust 1.84.0 (ARM64)",
                    downloadUrl = "https://static.rust-lang.org/dist/rustc-1.84.0-aarch64-unknown-linux-gnu.tar.gz",
                    sizeBytes = 104_857_600L,
                    isRecommended = true,
                    releaseNotes = "حزمة rustc + cargo 1.84.0 المستقرة لمعمارية ARM64",
                    additionalUrls = listOf(
                        "https://static.rust-lang.org/dist/cargo-1.84.0-aarch64-unknown-linux-gnu.tar.gz",
                        "https://static.rust-lang.org/dist/rust-std-1.84.0-aarch64-unknown-linux-gnu.tar.gz"
                    )
                ),
                SdkVersionOption(
                    version = "Rust 1.83.0 (ARM64)",
                    downloadUrl = "https://static.rust-lang.org/dist/rustc-1.83.0-aarch64-unknown-linux-gnu.tar.gz",
                    sizeBytes = 102_200_000L,
                    isRecommended = false,
                    releaseNotes = "إصدار Rust 1.83.0 المستقر"
                )
            )
        ),
        SdkPackageDefinition(
            id = "rust_android_targets",
            name = "Rust Android Targets (aarch64/armv7/x86_64) & std",
            arabicTitle = "أهداف Rust لنظام أندرويد (Android JNI Targets)",
            type = SdkPackageType.RUST_TOOLCHAIN,
            description = "مكتبات rust-std القياسية لبناء مكتبات JNI الأصلية (.so) لأندرويد ARM64 و ARMv7 عبر Cargo.",
            officialWebsite = "https://rust-lang.github.io/rustup/cross-compilation.html",
            isEssentialForBuild = false,
            defaultVersion = "Android std 1.84.0",
            versions = listOf(
                SdkVersionOption(
                    version = "Android std 1.84.0",
                    downloadUrl = "https://static.rust-lang.org/dist/rust-std-1.84.0-aarch64-linux-android.tar.gz",
                    sizeBytes = 46_137_344L,
                    isRecommended = true,
                    releaseNotes = "مكتبات rust-std المستقرة لأهداف aarch64-linux-android و armv7-linux-androideabi",
                    additionalUrls = listOf(
                        "https://static.rust-lang.org/dist/rust-std-1.84.0-armv7-linux-androideabi.tar.gz"
                    )
                )
            )
        )
    )

    fun computeActualDirectoryBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun inspectPackageDiskDetails(packageId: String): PackageDiskDetails? {
        val rec = _installedPackages.value[packageId] ?: return null
        val dir = File(rec.installPath)
        if (!dir.exists()) return null
        val files = dir.walkTopDown().filter { it.isFile }.toList()
        val actualBytes = files.sumOf { it.length() }
        val jarCount = files.count { it.extension.equals("jar", ignoreCase = true) }
        val hasAndroidJar = files.any { it.name.equals("android.jar", ignoreCase = true) }
        return PackageDiskDetails(
            packageId = packageId,
            path = dir.absolutePath,
            actualBytes = actualBytes,
            fileCount = files.size,
            jarCount = jarCount,
            hasAndroidJar = hasAndroidJar
        )
    }

    fun refreshInstalledDiskSizes() {
        val current = _installedPackages.value
        if (current.isEmpty()) return
        val refreshed = mutableMapOf<String, InstalledPackageRecord>()
        current.forEach { (id, rec) ->
            val dir = File(rec.installPath)
            if (dir.exists()) {
                val files = dir.walkTopDown().filter { it.isFile }.toList()
                val realBytes = files.sumOf { it.length() }
                if (realBytes > 0L) {
                    val jars = files.count { it.extension.equals("jar", ignoreCase = true) }
                    refreshed[id] = rec.copy(
                        sizeBytes = realBytes,
                        fileCount = files.size,
                        jarCount = jars
                    )
                }
            }
        }
        saveInstalledPackages(refreshed)
    }

    private fun loadInstalledPackages() {
        val jsonStr = prefs.getString("installed_packages_map", null)
        val map = mutableMapOf<String, InstalledPackageRecord>()
        var needsAsyncBackfill = false
        if (jsonStr != null) {
            try {
                val array = JSONArray(jsonStr)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.getString("id")
                    val version = obj.getString("version")
                    val path = obj.getString("installPath")
                    val dir = File(path)
                    if (dir.exists()) {
                        val savedBytes = obj.optLong("sizeBytes", 0L)
                        val savedFiles = obj.optInt("fileCount", 0)
                        val savedJars = obj.optInt("jarCount", 0)
                        val time = obj.optLong("installTimestamp", System.currentTimeMillis())
                        val customUrl = if (obj.has("customUrlUsed")) obj.getString("customUrlUsed") else null
                        if (savedBytes > 0L) {
                            map[id] = InstalledPackageRecord(
                                id = id,
                                version = version,
                                installPath = path,
                                sizeBytes = savedBytes,
                                installTimestamp = time,
                                customUrlUsed = customUrl,
                                fileCount = savedFiles,
                                jarCount = savedJars
                            )
                        } else if (dir.list()?.isNotEmpty() == true) {
                            // Legacy record missing sizeBytes: defer full disk walk off the Main thread
                            needsAsyncBackfill = true
                            map[id] = InstalledPackageRecord(
                                id = id,
                                version = version,
                                installPath = path,
                                sizeBytes = 1L,
                                installTimestamp = time,
                                customUrlUsed = customUrl,
                                fileCount = savedFiles,
                                jarCount = savedJars
                            )
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        _installedPackages.value = map
        if (needsAsyncBackfill) {
            scope.launch {
                runCatching { refreshInstalledDiskSizes() }
            }
        }
    }

    private fun saveInstalledPackages(map: Map<String, InstalledPackageRecord>) {
        val array = JSONArray()
        map.values.forEach { rec ->
            val obj = JSONObject().apply {
                put("id", rec.id)
                put("version", rec.version)
                put("installPath", rec.installPath)
                put("sizeBytes", rec.sizeBytes)
                put("installTimestamp", rec.installTimestamp)
                put("fileCount", rec.fileCount)
                put("jarCount", rec.jarCount)
                if (rec.customUrlUsed != null) {
                    put("customUrlUsed", rec.customUrlUsed)
                }
            }
            array.put(obj)
        }
        prefs.edit().putString("installed_packages_map", array.toString()).apply()
        synchronized(indexLock) {
            cachedToolchainIndex = null
        }
        _installedPackages.value = map
    }

    fun isPackageInstalled(packageId: String): Boolean {
        val rec = _installedPackages.value[packageId] ?: return false
        val dir = File(rec.installPath)
        if (!dir.exists()) return false
        if (rec.sizeBytes > 0L && (dir.isFile || dir.list()?.isNotEmpty() == true)) {
            return true
        }
        return computeActualDirectoryBytes(dir) > 0L
    }

    fun getInstalledPackage(packageId: String): InstalledPackageRecord? {
        return _installedPackages.value[packageId]
    }

    fun getTotalDiskUsageBytes(): Long {
        return _installedPackages.value.values.sumOf { rec ->
            val dir = File(rec.installPath)
            if (!dir.exists()) 0L
            else if (rec.sizeBytes > 0L) rec.sizeBytes
            else computeActualDirectoryBytes(dir)
        }
    }

    fun formatDiskSize(bytes: Long): String {
        return when {
            bytes >= 1_000_000_000L -> String.format(Locale.US, "%.2f GB", bytes / 1_000_000_000.0)
            bytes >= 1_000_000L -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
            bytes >= 1_000L -> "${bytes / 1_000} KB"
            else -> "$bytes B"
        }
    }

    /**
     * Installs an SDK package directly from a local archive file (.zip, .jar, or .aar) on disk
     * after verifying non-zero integrity.
     */
    fun importLocalSdkArchive(
        packageId: String,
        version: String,
        sourceArchive: File
    ): Result<InstalledPackageRecord> {
        return runCatching {
            val def = _definitions.value.find { it.id == packageId }
                ?: throw IllegalArgumentException("Unknown SDK package id: $packageId")
            if (!sourceArchive.exists() || sourceArchive.length() <= 0L) {
                throw IllegalArgumentException("Local archive missing or empty: ${sourceArchive.absolutePath}")
            }
            val safeVerFolder = version.replace(Regex("[^a-zA-Z0-9._-]"), "_").lowercase()
            val packageDir = File(baseSdkDir, "$packageId/$safeVerFolder").apply { mkdirs() }
            val destArchive = File(packageDir, sourceArchive.name)
            sourceArchive.copyTo(destArchive, overwrite = true)

            processDownloadedArchive(destArchive, packageDir)

            File(packageDir, "package_manifest.json").writeText(
                JSONObject().apply {
                    put("id", packageId)
                    put("name", def.name)
                    put("version", version)
                    put("installedAt", System.currentTimeMillis())
                    put("sourceUrl", "local://${sourceArchive.name}")
                    put("downloadedBytes", destArchive.length())
                }.toString(2)
            )

            val files = packageDir.walkTopDown().filter { it.isFile }.toList()
            val totalDiskBytes = files.sumOf { it.length() }
            val jarCount = files.count { it.extension.equals("jar", ignoreCase = true) }
            val record = InstalledPackageRecord(
                id = packageId,
                version = version,
                installPath = packageDir.absolutePath,
                sizeBytes = totalDiskBytes,
                installTimestamp = System.currentTimeMillis(),
                customUrlUsed = "local://${sourceArchive.name}",
                fileCount = files.size,
                jarCount = jarCount
            )
            val updated = _installedPackages.value.toMutableMap()
            updated[packageId] = record
            saveInstalledPackages(updated)
            record
        }
    }

    /**
     * Downloads and extracts a real SDK package (single archive or multi-artifact bundle)
     * manually requested by the user via OkHttp ([downloadClient]).
     */
    fun installPackage(
        packageId: String,
        selectedVersion: String,
        customUrl: String? = null,
        onStatusUpdated: (String) -> Unit = {}
    ) {
        val def = _definitions.value.find { it.id == packageId } ?: return
        val versionOption = def.versions.find { it.version == selectedVersion } ?: def.versions.first()
        val urlsToDownload = if (!customUrl.isNullOrBlank()) {
            listOf(customUrl.trim())
        } else {
            (listOf(versionOption.downloadUrl) + versionOption.additionalUrls).distinct()
        }
        val expectedSize = versionOption.sizeBytes

        scope.launch {
            _downloadErrors.value = _downloadErrors.value.toMutableMap().apply { remove(packageId) }
            _activeDownloads.value = _activeDownloads.value.toMutableMap().apply {
                this[packageId] = SdkDownloadProgress(
                    packageId = packageId,
                    version = selectedVersion,
                    bytesDownloaded = 0L,
                    totalBytes = expectedSize,
                    statusText = "جاري الاتصال عبر HTTPS..."
                )
            }

            withContext(Dispatchers.Main) {
                onStatusUpdated("بدء التحميل الفعلي لحزمة $packageId ($selectedVersion) من ${urlsToDownload.first()}")
            }
            IdeLogBus.log(LogLevel.INFO, "SdkManager", "Downloading $packageId ($selectedVersion): ${urlsToDownload.size} artifact(s)")

            val safeVerFolder = selectedVersion.replace(Regex("[^a-zA-Z0-9._-]"), "_").lowercase()
            val stageDir = File(baseSdkDir, "$packageId/${safeVerFolder}_staging").apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
            val packageDir = File(baseSdkDir, "$packageId/$safeVerFolder")
            val downloadedArchives = mutableListOf<File>()

            var aggregateDownloadedBytes = 0L
            val startTime = System.currentTimeMillis()

            try {
                urlsToDownload.forEachIndexed { idx, primaryUrl ->
                    val mirrorCandidates = if (idx == 0 && customUrl.isNullOrBlank()) {
                        (listOf(primaryUrl) + versionOption.fallbackUrls).distinct()
                    } else {
                        listOf(primaryUrl)
                    }

                    var lastMirrorError: Exception? = null
                    var downloadedForItem: File? = null

                    for ((mirrorIdx, targetUrl) in mirrorCandidates.withIndex()) {
                        val fileNameFromUrl = targetUrl.substringAfterLast('/').substringBefore('?')
                            .ifBlank { "package_${idx + 1}.archive" }
                        val archiveFile = File(stageDir, fileNameFromUrl)
                        val bytesBeforeAttempt = aggregateDownloadedBytes
                        try {
                            if (mirrorIdx > 0) {
                                _activeDownloads.value = _activeDownloads.value.toMutableMap().apply {
                                    this[packageId] = SdkDownloadProgress(
                                        packageId = packageId,
                                        version = selectedVersion,
                                        bytesDownloaded = aggregateDownloadedBytes,
                                        totalBytes = expectedSize,
                                        statusText = "تجربة الخادم البديل (${mirrorIdx + 1}/${mirrorCandidates.size})..."
                                    )
                                }
                            }

                            val request = Request.Builder()
                                .url(targetUrl)
                                .get()
                                .header("User-Agent", "OmniDroid-Studio/${com.example.BuildConfig.VERSION_NAME}")
                                .build()

                            downloadClient.newCall(request).execute().use { response ->
                                if (!response.isSuccessful) {
                                    throw IllegalStateException("HTTP ${response.code} ${response.message} أثناء تحميل $fileNameFromUrl")
                                }
                                val body = response.body
                                    ?: throw IllegalStateException("الرد فارغ من السيرفر عند تحميل $fileNameFromUrl")

                                val contentLength = body.contentLength()
                                val totalEstimate = if (urlsToDownload.size == 1 && contentLength > 0L) contentLength else expectedSize.coerceAtLeast(contentLength)

                                var fileBytes = 0L
                                body.byteStream().use { input ->
                                    BufferedOutputStream(FileOutputStream(archiveFile), 32 * 1024).use { output ->
                                        val buffer = ByteArray(32 * 1024)
                                        var read: Int
                                        var lastUiUpdate = System.currentTimeMillis()
                                        while (input.read(buffer).also { read = it } != -1) {
                                            output.write(buffer, 0, read)
                                            fileBytes += read
                                            aggregateDownloadedBytes += read

                                            val now = System.currentTimeMillis()
                                            if (now - lastUiUpdate >= 120) {
                                                val elapsedSec = ((now - startTime).coerceAtLeast(1L)) / 1000.0
                                                val speed = (aggregateDownloadedBytes / elapsedSec).toLong()
                                                val frac = if (totalEstimate > 0) {
                                                    (aggregateDownloadedBytes.toFloat() / totalEstimate).coerceIn(0.02f, 0.90f)
                                                } else 0.5f
                                                val stepLabel = if (urlsToDownload.size > 1) "(${idx + 1}/${urlsToDownload.size}) " else ""
                                                _activeDownloads.value = _activeDownloads.value.toMutableMap().apply {
                                                    this[packageId] = SdkDownloadProgress(
                                                        packageId = packageId,
                                                        version = selectedVersion,
                                                        bytesDownloaded = aggregateDownloadedBytes,
                                                        totalBytes = totalEstimate.coerceAtLeast(aggregateDownloadedBytes),
                                                        speedBytesPerSec = speed,
                                                        progress = frac,
                                                        statusText = "$stepLabel${formatDiskSize(aggregateDownloadedBytes)} / ${formatDiskSize(totalEstimate)}"
                                                    )
                                                }
                                                lastUiUpdate = now
                                            }
                                        }
                                    }
                                }

                                if (fileBytes <= 0L) {
                                    throw IllegalStateException("حجم الملف المحمل '$fileNameFromUrl' يساوي 0 بايت")
                                }
                            }
                            downloadedForItem = archiveFile
                            break
                        } catch (ex: Exception) {
                            aggregateDownloadedBytes = bytesBeforeAttempt
                            runCatching { archiveFile.delete() }
                            lastMirrorError = ex
                            IdeLogBus.log(LogLevel.WARN, "SdkManager", "Mirror failed ($targetUrl): ${ex.message}")
                        }
                    }

                    downloadedArchives.add(downloadedForItem ?: throw (lastMirrorError ?: IllegalStateException("تعذر التحميل من جميع الخوادم")))
                }

                _activeDownloads.value = _activeDownloads.value.toMutableMap().apply {
                    this[packageId] = SdkDownloadProgress(
                        packageId = packageId,
                        version = selectedVersion,
                        bytesDownloaded = aggregateDownloadedBytes,
                        totalBytes = aggregateDownloadedBytes,
                        progress = 0.94f,
                        statusText = "جاري فك ضغط وتجهيز ملفات SDK (${formatDiskSize(aggregateDownloadedBytes)})...",
                        isExtracting = true
                    )
                }

                downloadedArchives.forEach { archive ->
                    processDownloadedArchive(archive, stageDir)
                }

                val stagedFiles = stageDir.walkTopDown().filter { it.isFile }.toList()
                if (stagedFiles.isEmpty()) {
                    throw IllegalStateException("لم يتم العثور على ملفات صالحة بعد فك الضغط")
                }

                if (packageDir.exists()) packageDir.deleteRecursively()
                if (!stageDir.renameTo(packageDir)) {
                    packageDir.mkdirs()
                    stageDir.copyRecursively(packageDir, overwrite = true)
                    stageDir.deleteRecursively()
                }

                val manifest = File(packageDir, "package_manifest.json")
                manifest.writeText(
                    JSONObject().apply {
                        put("id", packageId)
                        put("name", def.name)
                        put("version", selectedVersion)
                        put("installedAt", System.currentTimeMillis())
                        put("sourceUrl", urlsToDownload.first())
                        put("artifactCount", downloadedArchives.size)
                        put("downloadedBytes", aggregateDownloadedBytes)
                    }.toString(2)
                )

                val diskFiles = packageDir.walkTopDown().filter { it.isFile }.toList()
                val totalDiskBytes = diskFiles.sumOf { it.length() }
                val jarCount = diskFiles.count { it.extension.equals("jar", ignoreCase = true) }

                val installedMap = _installedPackages.value.toMutableMap()
                installedMap[packageId] = InstalledPackageRecord(
                    id = packageId,
                    version = selectedVersion,
                    installPath = packageDir.absolutePath,
                    sizeBytes = totalDiskBytes,
                    installTimestamp = System.currentTimeMillis(),
                    customUrlUsed = customUrl,
                    fileCount = diskFiles.size,
                    jarCount = jarCount
                )
                saveInstalledPackages(installedMap)

                _activeDownloads.value = _activeDownloads.value.toMutableMap().apply { remove(packageId) }
                val doneMsg = "تم تحميل وتثبيت ${def.arabicTitle} (${formatDiskSize(totalDiskBytes)}، $jarCount JAR) بنجاح"
                IdeLogBus.log(LogLevel.INFO, "SdkManager", doneMsg)
                withContext(Dispatchers.Main) {
                    onStatusUpdated(doneMsg)
                }
            } catch (e: Exception) {
                runCatching { stageDir.deleteRecursively() }
                _activeDownloads.value = _activeDownloads.value.toMutableMap().apply { remove(packageId) }
                val errMsg = "فشل تثبيت ${def.arabicTitle}: ${e.message ?: e::class.java.simpleName}"
                _downloadErrors.value = _downloadErrors.value.toMutableMap().apply {
                    this[packageId] = errMsg
                }
                IdeLogBus.log(LogLevel.ERROR, "SdkManager", errMsg)
                withContext(Dispatchers.Main) {
                    onStatusUpdated(errMsg)
                }
            }
        }
    }

    private fun processDownloadedArchive(archiveFile: File, packageDir: File) {
        val lower = archiveFile.name.lowercase()
        when {
            lower.endsWith(".aar") -> {
                val libsOut = File(packageDir, "libs").apply { mkdirs() }
                val outJar = File(libsOut, "${archiveFile.nameWithoutExtension}.jar")
                val extractedCount = extractJarsFromAar(archiveFile, outJar, libsOut)
                if (extractedCount > 0) {
                    runCatching { archiveFile.delete() }
                }
            }
            lower.endsWith(".zip") || (!lower.endsWith(".jar") && isZipMagic(archiveFile)) -> {
                if (!lower.endsWith(".jar")) {
                    val extracted = extractZipSafely(archiveFile, packageDir)
                    if (extracted > 0) {
                        runCatching { archiveFile.delete() }
                    }
                }
            }
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || isGzipMagic(archiveFile) -> {
                // Verify GZIP archive header integrity without hanging on 50k+ JDK entries
                verifyGzipArchiveHeader(archiveFile)
            }
        }
    }

    private fun isZipMagic(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val hdr = ByteArray(2)
                fis.read(hdr) == 2 && hdr[0] == 0x50.toByte() && hdr[1] == 0x4B.toByte()
            }
        }.getOrDefault(false)
    }

    private fun isGzipMagic(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val hdr = ByteArray(2)
                fis.read(hdr) == 2 && hdr[0] == 0x1F.toByte() && hdr[1] == 0x8B.toByte()
            }
        }.getOrDefault(false)
    }

    private fun verifyGzipArchiveHeader(gzipFile: File) {
        GZIPInputStream(BufferedInputStream(FileInputStream(gzipFile))).use { gzis ->
            val probe = ByteArray(512)
            val n = gzis.read(probe)
            if (n <= 0) throw IllegalStateException("أرشيف GZIP فارغ أو تالف: ${gzipFile.name}")
        }
    }

    private fun extractJarsFromAar(aarFile: File, outMainJar: File, libsOut: File): Int {
        val destCanonical = libsOut.canonicalPath
        var extracted = 0
        ZipInputStream(BufferedInputStream(FileInputStream(aarFile), 32 * 1024)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name.replace('\\', '/').trimStart('/')
                if (!entry.isDirectory) {
                    val targetJar: File? = when {
                        entryName == "classes.jar" -> outMainJar
                        entryName.startsWith("libs/") && entryName.endsWith(".jar", ignoreCase = true) -> {
                            val subName = entryName.substringAfterLast('/')
                            File(libsOut, "${aarFile.nameWithoutExtension}__$subName")
                        }
                        else -> null
                    }
                    if (targetJar != null) {
                        val canonical = targetJar.canonicalPath
                        if (!canonical.startsWith(destCanonical + File.separator)) {
                            throw SecurityException("Invalid output jar path in AAR: $entryName")
                        }
                        BufferedOutputStream(FileOutputStream(targetJar), 32 * 1024).use { bos ->
                            zis.copyTo(bos)
                        }
                        if (targetJar.length() > 0L) {
                            extracted++
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return extracted
    }

    private fun extractZipSafely(zipFile: File, targetDir: File): Int {
        val destCanonical = targetDir.canonicalPath
        var extracted = 0
        val buffer = ByteArray(32 * 1024)
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile), 64 * 1024)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null && extracted < 250_000) {
                val cleanName = entry.name.replace('\\', '/').trimStart('/')
                if (cleanName.isNotBlank() && cleanName != ".") {
                    val outFile = File(targetDir, cleanName)
                    val outCanonical = outFile.canonicalPath
                    if (!outCanonical.startsWith(destCanonical + File.separator) && outCanonical != destCanonical) {
                        throw SecurityException("Zip slip detected in ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else if (outCanonical != destCanonical) {
                        outFile.parentFile?.mkdirs()
                        BufferedOutputStream(FileOutputStream(outFile), 32 * 1024).use { bos ->
                            var read: Int
                            while (zis.read(buffer).also { read = it } != -1) {
                                bos.write(buffer, 0, read)
                            }
                        }
                        extracted++
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        if (extracted == 0) {
            throw IllegalStateException("أرشيف ZIP فارغ أو لم يُستخرج منه أي ملف: ${zipFile.name}")
        }
        return extracted
    }

    fun uninstallPackage(packageId: String, onStatusUpdated: (String) -> Unit = {}) {
        val record = _installedPackages.value[packageId] ?: return
        scope.launch {
            runCatching {
                val dir = File(record.installPath)
                if (dir.exists()) dir.deleteRecursively()
            }
            val map = _installedPackages.value.toMutableMap()
            map.remove(packageId)
            saveInstalledPackages(map)
            _downloadErrors.value = _downloadErrors.value.toMutableMap().apply { remove(packageId) }
            withContext(Dispatchers.Main) {
                onStatusUpdated("تم حذف ملفات حزمة $packageId من القرص.")
            }
        }
    }

    fun addCustomPackage(
        id: String,
        name: String,
        arabicTitle: String,
        type: SdkPackageType,
        version: String,
        downloadUrl: String,
        sizeBytes: Long
    ) {
        val customDef = SdkPackageDefinition(
            id = id,
            name = name,
            arabicTitle = arabicTitle,
            type = type,
            description = "حزمة مخصصة تمت إضافتها من رابط خارجي بواسطة المستخدم",
            officialWebsite = downloadUrl,
            versions = listOf(SdkVersionOption(version, downloadUrl, sizeBytes, true, "إصدار مخصص")),
            defaultVersion = version,
            isEssentialForBuild = false
        )
        _definitions.value = _definitions.value + customDef
    }

    /**
     * Locates real JAR archives across all installed SDK packages (android.jar, Kotlin stdlib,
     * AndroidX/Material, Compose, Kotlinx Coroutines, etc.) and indexes their classes/packages.
     */
    fun buildSdkToolchainIndex(extraJarFiles: List<File> = emptyList()): SdkToolchainIndex {
        if (extraJarFiles.isEmpty()) {
            cachedToolchainIndex?.let { return it }
        }
        synchronized(indexLock) {
            if (extraJarFiles.isEmpty()) {
                cachedToolchainIndex?.let { return it }
            }

            val installed = _installedPackages.value
            val androidDir = installed["android_sdk"]?.let { File(it.installPath) }
            val androidJarFile = androidDir?.takeIf { it.exists() }?.walkTopDown()
                ?.firstOrNull { it.isFile && it.name.equals("android.jar", ignoreCase = true) && isValidZipArchive(it) }

            val excludedCompilerJarHints = listOf(
                "kotlin-compiler", "kotlin-daemon", "trove4j", "kotlin-scripting",
                "kotlin-annotation-processing", "kotlin-build-tools", "intellij", "jna"
            )
            val kotlinDir = installed["kotlin_compiler"]?.let { File(it.installPath) }
            val kotlinJars = kotlinDir?.takeIf { it.exists() }?.walkTopDown()
                ?.filter { file ->
                    file.isFile &&
                        file.extension.equals("jar", ignoreCase = true) &&
                        excludedCompilerJarHints.none { hint -> file.name.contains(hint, ignoreCase = true) } &&
                        file.length() <= 16L * 1024L * 1024L &&
                        isValidZipArchive(file)
                }
                ?.toList()
                ?: emptyList()

            // Collect JARs from library bundles only (skip heavy toolchain tools like r8, aapt2, jdk, cmdline, ndk)
            val nonLibraryPackages = setOf(
                "android_sdk", "android_build_tools", "kotlin_compiler", "gradle_dist",
                "flutter_dart", "dart_sdk", "rust_toolchain", "rust_android_targets",
                "java_jdk", "xml_tools", "dex_signing_tools",
                "android_cmdline_tools", "android_platform_tools", "android_ndk"
            )
            val extraSdkPackageIds = installed.keys.filter { it !in nonLibraryPackages }
            val extraSdkJars = extraSdkPackageIds.flatMap { pkgId ->
                val pkgDir = installed[pkgId]?.let { File(it.installPath) } ?: return@flatMap emptyList()
                if (!pkgDir.exists()) return@flatMap emptyList()
                pkgDir.walkTopDown()
                    .filter { it.isFile && it.extension.equals("jar", ignoreCase = true) && isValidZipArchive(it) }
                    .toList()
            }.distinctBy { it.absolutePath }

            val validCustomLibs = extraJarFiles.filter { it.exists() && it.isFile && isValidZipArchive(it) }

            val maxIndexedClasses = 25_000
            val classes = HashSet<String>(4096)
            val packages = HashSet<String>(512)

            fun indexJar(jarFile: File) {
                if (classes.size >= maxIndexedClasses) return
                runCatching {
                    ZipFile(jarFile).use { zip ->
                        val entries = zip.entries()
                        while (entries.hasMoreElements() && classes.size < maxIndexedClasses) {
                            val name = entries.nextElement().name
                            if (name.endsWith(".class") && !name.contains("$")) {
                                val fqcn = name.removeSuffix(".class").replace('/', '.')
                                classes.add(fqcn)
                                val pkg = fqcn.substringBeforeLast('.', "")
                                if (pkg.isNotBlank()) packages.add(pkg)
                            }
                        }
                    }
                }
            }

            androidJarFile?.let(::indexJar)
            kotlinJars.forEach(::indexJar)
            extraSdkJars.forEach(::indexJar)
            validCustomLibs.forEach(::indexJar)

            val ecjOk = runCatching {
                Class.forName("org.eclipse.jdt.internal.compiler.batch.Main")
                true
            }.getOrDefault(false)
            val r8Ok = runCatching {
                Class.forName("com.android.tools.r8.D8")
                true
            }.getOrDefault(false)
            val apksigOk = runCatching {
                Class.forName("com.android.apksig.ApkSigner")
                true
            }.getOrDefault(false)

            val built = SdkToolchainIndex(
                androidJarFile = androidJarFile,
                kotlinStdlibJars = kotlinJars,
                customProjectLibs = validCustomLibs,
                ecjAvailable = ecjOk,
                r8Available = r8Ok,
                apksigAvailable = apksigOk,
                indexedClasses = classes,
                indexedPackages = packages,
                diskSizeBytes = getTotalDiskUsageBytes(),
                extraSdkJars = extraSdkJars,
                installedPackageCount = installed.size
            )
            if (extraJarFiles.isEmpty()) {
                cachedToolchainIndex = built
            }
            return built
        }
    }

    private fun isValidZipArchive(file: File): Boolean {
        if (!file.exists() || file.length() < 22L) return false
        return runCatching {
            ZipFile(file).use { zip -> zip.entries().hasMoreElements() }
        }.getOrDefault(false)
    }

    fun validateBuildPrerequisites(): BuildPrerequisiteCheck {
        val installed = _installedPackages.value
        val downloadedDiskBytes = getTotalDiskUsageBytes()
        val missing = mutableListOf<String>()
        if (!isValidSdkPackageOnDisk("android_sdk", requireJarName = "android.jar")) {
            missing.add("android_sdk")
        }
        if (!isValidSdkPackageOnDisk("kotlin_compiler", requireAnyJar = true)) {
            missing.add("kotlin_compiler")
        }
        if (!isValidSdkPackageOnDisk("java_jdk")) {
            missing.add("java_jdk")
        }

        val details = buildString {
            appendLine("حزم SDK المثبتة على القرص (${installed.size}/${_definitions.value.size}) — الحجم الفعلي: ${formatDiskSize(downloadedDiskBytes)}")
            if (missing.isNotEmpty()) {
                appendLine("• حزم مفقودة أو غير مكتملة: ${missing.joinToString(", ")}")
            } else {
                installed.values.forEach { rec ->
                    appendLine("• ${rec.id}: ${rec.version} (${formatDiskSize(rec.sizeBytes)})")
                }
            }
        }.trim()

        return BuildPrerequisiteCheck(
            isReady = missing.isEmpty(),
            missingPackages = missing,
            statusSummary = details,
            installedPackageIds = installed.keys,
            sdkDiskBytes = downloadedDiskBytes
        )
    }

    /**
     * Strict project-aware prerequisite check. Never returns `isReady = true`
     * if the required SDK archives for the current project's language/platform
     * are missing or corrupted on disk.
     */
    fun validateBuildPrerequisitesForProject(
        project: IdeProject,
        files: List<IdeFile>
    ): BuildPrerequisiteCheck {
        val installed = _installedPackages.value
        val downloadedDiskBytes = getTotalDiskUsageBytes()
        val missing = mutableListOf<String>()

        val isFlutter = project.type == ProjectType.FLUTTER || files.any { !it.isDirectory && it.name.endsWith(".dart") }
        val isPureRust = project.type.isPureRust
        val isRustProject = project.type.isRustProject || files.any { !it.isDirectory && (it.name == "Cargo.toml" || it.name.endsWith(".rs")) }
        val isJavaOnlyModule = project.type == ProjectType.JAVA_APP || project.type == ProjectType.JAVA_LIB
        val isAndroidAppOrLib = !isFlutter && !isJavaOnlyModule && !isPureRust
        val hasKotlinSources = files.any { !it.isDirectory && it.name.endsWith(".kt") }
        val hasJavaSources = files.any { !it.isDirectory && it.name.endsWith(".java") }

        if (isAndroidAppOrLib && !isValidSdkPackageOnDisk("android_sdk", requireJarName = "android.jar")) {
            missing.add("android_sdk")
        }
        if (hasKotlinSources && !isValidSdkPackageOnDisk("kotlin_compiler", requireAnyJar = true)) {
            missing.add("kotlin_compiler")
        }
        if (hasJavaSources && !isValidSdkPackageOnDisk("java_jdk")) {
            missing.add("java_jdk")
        }
        if (isFlutter && !isValidSdkPackageOnDisk("flutter_dart") && !isValidSdkPackageOnDisk("dart_sdk")) {
            missing.add("flutter_dart")
        }
        if (isRustProject && !isValidSdkPackageOnDisk("rust_toolchain")) {
            missing.add("rust_toolchain")
        }

        val summary = buildString {
            appendLine("فحص حزم SDK على القرص: ${installed.size} حزم مثبّتة (${formatDiskSize(downloadedDiskBytes)})")
            if (missing.isEmpty()) {
                installed.values.forEach { rec ->
                    appendLine("✓ ${rec.id} [${rec.version}] (${formatDiskSize(rec.sizeBytes)})")
                }
            } else {
                appendLine("✗ الحزم المطلوبة المفقودة لبناء '${project.name}': ${missing.joinToString(", ")}")
            }
        }.trim()

        return BuildPrerequisiteCheck(
            isReady = missing.isEmpty(),
            missingPackages = missing,
            statusSummary = summary,
            installedPackageIds = installed.keys,
            sdkDiskBytes = downloadedDiskBytes
        )
    }

    private fun isValidSdkPackageOnDisk(
        packageId: String,
        requireJarName: String? = null,
        requireAnyJar: Boolean = false
    ): Boolean {
        val rec = _installedPackages.value[packageId] ?: return false
        val dir = File(rec.installPath)
        if (!dir.exists() || computeActualDirectoryBytes(dir) <= 0L) return false
        if (requireJarName != null) {
            val found = dir.walkTopDown().any {
                it.isFile && it.name.equals(requireJarName, ignoreCase = true) && isValidZipArchive(it)
            }
            if (!found) return false
        }
        if (requireAnyJar) {
            val found = dir.walkTopDown().any {
                it.isFile && it.extension.equals("jar", ignoreCase = true) && isValidZipArchive(it)
            }
            if (!found) return false
        }
        return true
    }

    companion object {
        @Volatile
        private var instance: SdkPackageManager? = null

        fun getInstance(context: Context): SdkPackageManager {
            return instance ?: synchronized(this) {
                instance ?: SdkPackageManager(context.applicationContext).also { instance = it }
            }
        }
    }
}

data class BuildPrerequisiteCheck(
    val isReady: Boolean,
    val missingPackages: List<String>,
    val statusSummary: String,
    val installedPackageIds: Set<String> = emptySet(),
    val sdkDiskBytes: Long = 0L
)

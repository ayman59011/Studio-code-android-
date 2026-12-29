<div align="center">

<img src="./app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" alt="شعار OmniDroid Studio" width="112" height="112" />

# OmniDroid Studio

**بيئة تطوير متكاملة (IDE) على أجهزة أندرويد لبناء مشاريع Android وKotlin وJava وFlutter وRust مباشرة من الهاتف**

<p>
  <a href="./README.md"><strong>العربية</strong></a> •
  <a href="./README.en.md">English</a>
</p>

<p>
  <img src="https://img.shields.io/badge/Version-2.6.1%20(build%2027)-00BFA5?style=for-the-badge&logo=android&logoColor=white" alt="الإصدار 2.6.1" />
  <img src="https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Min SDK 24" />
  <img src="https://img.shields.io/badge/Target%20SDK-36-1976D2?style=for-the-badge&logo=android&logoColor=white" alt="Target SDK 36" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.2.10" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.09.00-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/AGP-9.1.1-2E7D32?style=for-the-badge&logo=gradle&logoColor=white" alt="AGP 9.1.1" />
  <img src="https://img.shields.io/badge/Rust%20%26%20Cargo-1.84.0-DEA584?style=for-the-badge&logo=rust&logoColor=black" alt="Rust and Cargo" />
</p>

<p>
  <a href="#-نظرة-عامة">نظرة عامة</a> •
  <a href="#-الميزات-الرئيسية">الميزات</a> •
  <a href="#-اللغات-والملفات-المدعومة">اللغات</a> •
  <a href="#-جميع-القوالب-الجاهزة-20-قالباً">القوالب (20)</a> •
  <a href="#-أوامر-واختصارات-الطرفية">الطرفية</a> •
  <a href="#-الحزم-والأدوات-الداخلية-sdk--toolchains">الحزم الداخلية</a> •
  <a href="#-التثبيت-والبناء-من-المصدر">التثبيت</a> •
  <a href="./builds/VERSIONS.md">سجل الإصدارات</a>
</p>

</div>

---

> [!NOTE]
> **رابط المستودع:** جميع الروابط الداخلية في هذا الملف مكتوبة بصيغة نسبية (`./...`) بحيث تعمل تلقائياً بمجرد رفع المشروع إلى أي مستودع على **GitHub** دون الحاجة لتعديل أسماء المستخدمين. عند نشر النسخة الخاصة بك على GitHub يمكنك استبدال `<GITHUB_REPO_URL>` بأمر النسخ أدناه برابط مستودعك.

---

## فهرس المحتويات

1. [نظرة عامة](#-نظرة-عامة)
2. [المخطط المعماري العام](#-المخطط-المعماري-العام)
3. [الميزات الرئيسية](#-الميزات-الرئيسية)
4. [اللغات والملفات المدعومة](#-اللغات-والملفات-المدعومة)
5. [جميع القوالب الجاهزة (20 قالباً)](#-جميع-القوالب-الجاهزة-20-قالباً)
6. [أوامر واختصارات الطرفية](#-أوامر-واختصارات-الطرفية)
7. [الحزم والأدوات الداخلية (SDK & Toolchains)](#-الحزم-والأدوات-الداخلية-sdk--toolchains)
8. [مستودعات الحزم الخارجية التي يتصل بها التطبيق](#-مستودعات-الحزم-الخارجية-التي-يتصل-بها-التطبيق)
9. [مكتبات وتقنيات بناء التطبيق نفسه](#-مكتبات-وتقنيات-بناء-التطبيق-نفسه)
10. [بنية المشروع وروابط الملفات](#-بنية-المشروع-وروابط-الملفات)
11. [التثبيت والبناء من المصدر](#-التثبيت-والبناء-من-المصدر)
12. [إعداد المفاتيح البيئية والخدمات](#-إعداد-المفاتيح-البيئية-والخدمات)
13. [الصلاحيات والأمان والخصوصية](#-الصلاحيات-والأمان-والخصوصية)
14. [المساهمة وسجل الإصدارات والترخيص](#-المساهمة-وسجل-الإصدارات-والترخيص)

---

## 🔍 نظرة عامة

**OmniDroid Studio** هو تطبيق أندرويد متكامل يعمل كبيئة تطوير كاملة (**On-Device IDE**) تتيح للمطوّرين إنشاء المشاريع، تحرير الشيفرة متعددة اللغات، تصميم واجهات XML بصرياً مع معاينة حية، إدارة الحزم والمكتبات، تشغيل أوامر الطرفية وفحص السجلات، استخدام مساعد برمجي ذكي عبر **OpenRouter**، المزامنة مع **GitHub**، وتجميع وتوقيع حزم **APK / AAB / AAR / JAR** أو تصدير مشاريع **Flutter** و**Rust/Cargo** مباشرةً على الجهاز.

### بطاقة الإصدار الحالي

| البند | القيمة |
| --- | --- |
| **اسم التطبيق** | `OmniDroid Studio` |
| **معرّف الحزمة (`applicationId`)** | `com.aistudio.omnidroid.vktx` |
| **الإصدار الحالي (`versionName`)** | `2.6.1` (`versionCode = 27`) |
| **أدنى إصدار أندرويد (`minSdk`)** | `API 24` (Android 7.0 Nougat) |
| **الإصدار المستهدف (`targetSdk`)** | `API 36` |
| **ملف الحزمة المعتمد** | يُنشأ محلياً في `builds/debug/OmniDroid-Studio-v2.6.1-debug.apk` بعد تشغيل `./gradlew :app:assembleDebug` (غير مضمّن داخل المستودع) |
| **سجل الإصدارات الكامل** | [`builds/VERSIONS.md`](./builds/VERSIONS.md) |

---

## 🏗 المخطط المعماري العام

```text
┌────────────────────────────────────────────────────────────────────────────┐
│                         OmniDroid Studio (Android)                         │
│                    Kotlin 2.2.10  •  Jetpack Compose M3                    │
└─────────────────────────────────────┬──────────────────────────────────────┘
                                      │
        ┌─────────────────────────────┼─────────────────────────────┐
        ▼                             ▼                             ▼
┌───────────────────┐       ┌───────────────────────┐     ┌──────────────────┐
│  مساحة العمل والواجهة │       │  الأدوات والطرفية المدمجة │     │ التكاملات الخارجية │
├───────────────────┤       ├───────────────────────┤     ├──────────────────┤
│ • محرر الشيفرة       │       │ • Terminal Shell      │     │ • GitHub API     │
│ • مصمم XML المرئي   │       │ • Logcat & Diagnostics│     │   (PAT / OAuth)  │
│ • شاشة القوالب (20) │       │ • Performance Profiler│     │ • OpenRouter AI  │
│   (شبكة / زجاجي 3D) │       │ • Test Runner         │     │   (Free & Auto)  │
│ • مدير الموارد       │       │ • Network Inspector   │     │ • Maven / Google │
│ • مدير الملفات      │       │ • Virtual Emulator    │     │ • pub.dev        │
│ • البحث الشامل      │       │ • Room Local DB       │     │ • crates.io      │
└─────────┬─────────┘       └───────────┬───────────┘     └─────────┬────────┘
          │                             │                           │
          └─────────────────────────────┼───────────────────────────┘
                                        ▼
                   ┌──────────────────────────────────────────┐
                   │   خط البناء والتوقيع على الجهاز (Pipeline) │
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

## ✨ الميزات الرئيسية

| القسم | أبرز الإمكانيات |
| --- | --- |
| **محرر الشيفرة الذكي** | تلوين نحوي خطّي سريع `O(n)` لـ Kotlin وJava وXML وDart وRust وGradle وJSON وMarkdown، فحص فوري للأخطاء والتحذيرات، إكمال تلقائي للرموز والماكروز والكلمات المفتاحية، شريط اختصارات يتابع لوحة المفاتيح، وتراجع/إعادة. |
| **مصمم واجهات XML المرئي** | تحليل وتوليد XML ثنائي الاتجاه دون فقدان السمات والنطاقات (`xmlns:android`, `xmlns:app`, `xmlns:tools`)، أوضاع **الشيفرة / مقسّم / التصميم**، معاينة بمقاسات أجهزة متعددة مع التدوير والثيم الفاتح/الداكن ووضع **Blueprint**، لوحة عناصر وشجرة ومفتش خصائص مع حل مراجع `@string/` و`@color/` و`@dimen/`، وUndo/Redo حتى 40 خطوة. |
| **شاشة القوالب (وضعان للعرض)** | **20 قالباً جاهزاً** مع خيار في الإعدادات (وزر تبديل سريع) بين **الشبكة الكلاسيكية (`GRID`)** و**البطاقات الزجاجية ثلاثية الأبعاد (`GLASS_CAROUSEL`)** بالتمرير يميناً ويساراً. |
| **الطرفية ووحدة التحكم (`v2.6.1`)** | طرفية موحّدة الألوان مع الثيم النشط، بحث فوري داخل المخرجات وسجل البناء والـ Logcat مع تمييز وعدّاد نتائج، تاريخ أوامر (`↑`/`↓` + لوحة منبثقة + مسح)، نسخ المخرجات بضغطة واحدة، أوامر مختصرة (`b`, `br`, `ba`, `cc`, `ct`, `cb`...)، تلوين أخطاء Rust (`error[E0xxx]`, `warning:`, `note:`) وروابط `file:line` القابلة للنقر، ومساحات لمس `48.dp`. |
| **أدوات الفحص والتشخيص المدمجة** | عارض `Logcat` مفلتر (التطبيق / أحداث النظام / الاستثناءات / الوسوم)، تشخيصات المشروع، مراقب الأداء (CPU / RAM بوضع تحميل كسول عند فتح التبويب)، لوحة تشغيل الاختبارات، ومفتش حركة الشبكة (HTTP Inspector). |
| **خط بناء وتوقيع حقيقي** | تجميع بايت كود Java/Kotlin عبر `ECJ` وطبقة التوافق `:java-compiler-compat` لبيئة Android ART (مع تحويل مصدري `OnDeviceKotlinCompiler` لملفات Kotlin)، وتحزيم موارد XML الثنائية و`resources.arsc` (غير مضغوط `STORED`)، وتوليد أيقونات PNG ثنائية أصلية، وتصريف `classes.dex` عبر `D8/R8` (يتطلب Android 8.0 / API 26+ على الجهاز)، وتوقيع رقمي عبر `apksig`، وفحص الحزمة ومحتواها قبل التثبيت أو التصدير. |
| **مدير الحزم والمكتبات (`SDK` و`Deps`)** | حزم مساعدة مدمجة داخل `app/src/main/assets/sdk/` (`core-lambda-stubs.jar`, `jvm-core-stubs.jar`, `sdk-catalog.json`)، مع تنزيل وفك ضغط حزم Android SDK وباقي المكتبات، والبحث الحي وإدارة تبعيات `Maven Central` و`Google Maven` و`pub.dev` و`crates.io` مع دعم استخدام ذاكرة `maven_cache` المحلية دون اتصال. |
| **المساعد الذكي (OpenRouter)** | محادثة بملء الشاشة عبر **OpenRouter** (الوضع التلقائي `Auto` والنماذج المجانية فقط)، حفظ مفتاح API مشفّراً محلياً عبر `AndroidKeyStore (AES-256-GCM)`، نظام **مهارات (`AI Skills`)** مع 30 أيقونة واستيراد/تصدير JSON وMarkdown، إرفاق الصور والملفات، بحث ويب مدمج، تحليل وإصلاح أخطاء البناء، وسجل استهلاك التوكنز. |
| **تكامل GitHub الكامل** | تسجيل الدخول عبر **Personal Access Token (`PAT`)** أو **GitHub OAuth Device Flow**، استنساخ المستودعات العامة والخاصة عبر الرابط أو `owner/repo`، إنشاء وربط المستودعات، إدارة الفروع، `Push` و`Pull` آمنان ضد ثغرات Zip-Slip، واستعراض وإنشاء **Releases** مع إرفاق ملفات `.apk`/`.aab` مباشرةً. |
| **الأداء والتخزين المؤقت والتصميم** | حركات GPU خالصة عبر `graphicsLayer`، ذاكرة HTTP مؤقتة على القرص (`16 MB`)، ذاكرة مؤقتة لنماذج الذكاء الاصطناعي والخطوط، عزل سجلات الطرفية والبناء لكل مشروع، وتصميم موحّد بالكامل مع الثيم النشط وحواف ومكونات قياسية (`StudioShapes`, `StudioModalHeader`, `StudioEmptyState`). |

---

## 💻 اللغات والملفات المدعومة

| اللغة / الصيغة | الامتداد | التلوين النحوي | الفحص / الإكمال التلقائي | التكامل مع البناء / الحزم |
| --- | --- | :---: | :---: | --- |
| **Kotlin** | `.kt` | ✅ | ✅ | تحويل مصدري عبر `OnDeviceKotlinCompiler` ثم `ECJ` + `D8` |
| **Java** | `.java` | ✅ | ✅ | تصريف عبر ECJ + `:java-compiler-compat` + D8 أو JAR |
| **XML** | `.xml` | ✅ | ✅ | مصمم مرئي حي + `AndroidBinaryXmlCompiler` / `AAPT2Wrapper` |
| **Dart / Flutter** | `.dart` | ✅ | ✅ | تحليل `pubspec.yaml` + حزمة مصدر Flutter ZIP + `pub.dev` |
| **Rust** | `.rs` | ✅ | ✅ | تحليل صيغ/أخطاء + تصدير حزمة Rust `.zip` + `crates.io` |
| **TOML (`Cargo.toml`)** | `.toml` | ✅ | ✅ | مزامنة وإدارة مكتبات Rust (`crates.io`) |
| **Gradle / KTS** | `.gradle`, `.gradle.kts` | ✅ | ✅ | تحليل ومزامنة تبعيات Maven / Google Maven |
| **JSON** | `.json` | ✅ | ✅ | قراءة إعدادات المكتبات والمهارات واستيراد/تصدير البيانات |
| **Markdown** | `.md` | ✅ | — | استعراض وتحرير التوثيق ومهارات المساعد الذكي |

---

## 🧩 جميع القوالب الجاهزة (20 قالباً)

القوالب المضمّنة في [`TemplateManager.kt`](./app/src/main/java/com/omnidroid/ide/templates/TemplateManager.kt):

| # | معرّف القالب | اسم القالب | اللغات المدعومة | `minSdk` | نوع المخرج |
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
| 15 | `java_app` | Java Application | Kotlin / Java | 21 | `.jar` (تنفيذي) |
| 16 | `java_lib` | Java Library | Kotlin / Java | 21 | `.jar` |
| 17 | `flutter` | Basic Flutter | Dart | 21 | Flutter `.zip` |
| 18 | `rust_cli` | Rust CLI App | Rust | 21 | Rust Cargo `.zip` |
| 19 | `rust_lib` | Rust Library Crate | Rust | 21 | Rust Cargo `.zip` |
| 20 | `rust_android` | Rust Android JNI | Rust + Kotlin | 24 | APK / AAB + JNI |

> [!TIP]
> يمكنك التبديل بين **العرض الشبكي الكلاسيكي** و**البطاقات الزجاجية ثلاثية الأبعاد (HorizontalPager 3D)** من الإعدادات أو مباشرة من شريط ترويسة صفحة القوالب.

---

## ⌨️ أوامر واختصارات الطرفية

تدعم الطرفية المدمجة في [`ConsoleViewModel.kt`](./app/src/main/java/com/omnidroid/ide/terminal/ConsoleViewModel.kt) الأوامر الفعلية التالية مع عزل سجل كل مشروع على حدة:

### الأوامر الكاملة

| الأمر | الوصف |
| --- | --- |
| `help` | عرض قائمة الأوامر والاختصارات المتاحة |
| `build [--debug\|--release\|--aab]` | تشغيل خط البناء الفعلي مع التحقق من التبعيات عبر HTTPS |
| `gradle [assembleDebug\|assembleRelease\|bundleRelease\|clean]` | تنفيذ مهام البناء أو التنظيف عبر خط Gradle |
| `sdk list` | عرض سجل حزم SDK وسلاسل الأدوات وحالتها على القرص |
| `sdk status` | فحص متطلبات البناء المثبّتة وحجم التخزين |
| `sdk install <pkg_id>` | تنزيل وفك ضغط حزمة SDK رسمية عبر HTTPS |
| `sdk uninstall <pkg_id>` | حذف ملفات حزمة SDK من الجهاز |
| `kotlinc [file.kt]` | فحص الأخطاء النحوية والتشخيصات لملفات Kotlin |
| `javac [file.java]` | فحص الأخطاء النحوية والتشخيصات لملفات Java |
| `rustc [file.rs\|--version]` | تحليل ملفات Rust أو عرض إصدار المترجم |
| `cargo [check\|build [--release]\|test\|clean\|--version]` | تنفيذ فحص وبناء واختبارات وتنظيف مشاريع Rust/Cargo |
| `lint` | تشغيل تحليل AST والتشخيصات عبر كامل المشروع |
| `deps` | التحقق الحي من تبعيات `build.gradle(.kts)` / `pubspec.yaml` / `Cargo.toml` |
| `aapt2` | التحقق من ملفات XML وربط جدول الموارد |
| `dex` | تشغيل مرحلة توليد `classes.dex` عبر `D8` |
| `tree` | عرض شجرة ملفات المشروع الحالي |
| `pwd` / `whoami` / `ver` | عرض المسار النشط، نطاق المشروع، وإصدار الاستوديو |
| `clean` | مسح مجلد `build/` الوسيط والمخرجات على القرص |
| `clear` | مسح شاشة مخرجات الطرفية |

### الاختصارات السريعة (Aliases)

| الاختصار | الأمر المكافئ | الاختصار | الأمر المكافئ |
| :---: | --- | :---: | --- |
| `b` | `build` | `l` | `lint` |
| `br` | `build --release` | `d` | `deps` |
| `ba` | `build --aab` | `s` | `sdk status` |
| `c` | `clean` | `ls` | `tree` |
| `cls` | `clear` | `h` أو `?` | `help` |
| `cc` | `cargo check` | `ct` | `cargo test` |
| `cb` | `cargo build` | — | — |

---

## 📦 الحزم والأدوات الداخلية (SDK & Toolchains)

يقوم مدير الحزم داخل التطبيق ([`SdkPackageManager.kt`](./app/src/main/java/com/omnidroid/ide/sdk/SdkPackageManager.kt)) بتنزيل وتثبيت الحزم الرسمية التالية عند الطلب مباشرةً من خوادمها المعتمدة (مع دعم DNS الاحتياطي عبر DoH):

| معرّف الحزمة | الاسم | أساسي للبناء؟ | الإصدار الافتراضي | الموقع الرسمي / رابط الحزمة |
| --- | --- | :---: | --- | --- |
| `android_sdk` | Android SDK Platforms (`android.jar`) | ✅ | API 35 (متاح API 24–36) | [Android SDK Platforms](https://developer.android.com/studio/releases/platforms) · [platform-35_r02.zip](https://dl.google.com/android/repository/platform-35_r02.zip) |
| `android_build_tools` | Android SDK Build-Tools (`aapt2`, `d8`, `zipalign`, `aidl`) | ✅ | Build-Tools 35.0.1 | [Build-Tools Releases](https://developer.android.com/tools/releases/build-tools) · [r35.0.1 Linux](https://dl.google.com/android/repository/build-tools_r35.0.1_linux.zip) |
| `androidx_core_bundle` | AndroidX, AppCompat & Material Bundle | ✅ | Bundle 2024.10 | [AndroidX Versions](https://developer.android.com/jetpack/androidx/versions) · [Google Maven](https://dl.google.com/dl/android/maven2/androidx/appcompat/appcompat/1.7.0/appcompat-1.7.0.aar) |
| `compose_runtime` | Jetpack Compose & Material 3 Libraries | اختياري | Compose BOM 2024.10.00 | [Compose Releases](https://developer.android.com/jetpack/androidx/releases/compose) · [ui-android-1.7.4.aar](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-android/1.7.4/ui-android-1.7.4.aar) |
| `java_jdk` | Java OpenJDK (Adoptium Temurin / Corretto) | ✅ | OpenJDK 17 LTS (8/11/17/21) | [Adoptium Temurin](https://adoptium.net/temurin/releases) · [GitHub Releases](https://github.com/adoptium/temurin17-binaries/releases) |
| `kotlin_compiler` | Kotlin Compiler & K2 Engine (`kotlinc`) | ✅ | Kotlin 2.0.21 (1.9.24–2.1.0) | [JetBrains/kotlin](https://github.com/JetBrains/kotlin/releases) · [kotlin-compiler-2.0.21.zip](https://github.com/JetBrains/kotlin/releases/download/v2.0.21/kotlin-compiler-2.0.21.zip) |
| `kotlin_extensions` | Kotlinx Coroutines & Serialization SDK | اختياري | Coroutines 1.9.0 + Serialization 1.7.3 | [Kotlin/kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) · [Maven Central](https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.9.0/kotlinx-coroutines-core-jvm-1.9.0.jar) |
| `xml_tools` | Android Resource & XML Tools (`AAPT2`) | ✅ | AAPT2 8.7.2 (8.4.1–8.7.2) | [Google Maven AAPT2](https://maven.google.com/web/index.html#com.android.tools.build:aapt2) · [aapt2-8.7.2 Linux](https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/8.7.2-12006047/aapt2-8.7.2-12006047-linux.jar) |
| `dex_signing_tools` | D8 / R8 Dexer & ApkSigner (`apksig`) | اختياري | R8 8.5.35 + ApkSig 8.5.2 | [Android D8 Docs](https://developer.android.com/tools/d8) · [r8-8.5.35.jar](https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar) |
| `gradle_dist` | Gradle Build System | اختياري | Gradle 8.10.2 (8.7–8.10.2) | [Gradle Releases](https://gradle.org/releases) · [gradle-8.10.2-bin.zip](https://services.gradle.org/distributions/gradle-8.10.2-bin.zip) |
| `android_platform_tools` | Android SDK Platform-Tools (`adb`, `fastboot`) | اختياري | Latest (37.0.3) | [Platform-Tools](https://developer.android.com/tools/releases/platform-tools) · [platform-tools Linux](https://dl.google.com/android/repository/platform-tools-latest-linux.zip) |
| `android_cmdline_tools` | Android SDK Command-Line Tools | اختياري | Cmdline-Tools 16.0 (13.0/16.0) | [Android CLI Tools](https://developer.android.com/tools) · [commandlinetools 16.0](https://dl.google.com/android/repository/commandlinetools-linux-16111833_latest.zip) |
| `android_ndk` | Android NDK & CMake (C/C++ JNI) | اختياري | NDK r27c LTS (r26d/r27c) | [Android NDK Downloads](https://developer.android.com/ndk/downloads) · [android-ndk-r27c](https://dl.google.com/android/repository/android-ndk-r27c-linux.zip) |
| `flutter_dart` | Flutter SDK (مع Dart) | اختياري | Flutter 3.24.4 + Dart 3.5 | [Flutter Install](https://docs.flutter.dev/get-started/install) · [flutter_linux_3.24.4](https://storage.googleapis.com/flutter_infra_release/releases/stable/linux/flutter_linux_3.24.4-stable.tar.xz) |
| `dart_sdk` | Dart SDK Standalone (ARM64) | اختياري | Dart 3.5.4 (3.4.4/3.5.4) | [Dart SDK Archive](https://dart.dev/get-dart/archive) · [dartsdk-arm64-3.5.4](https://storage.googleapis.com/dart-archive/channels/stable/release/3.5.4/sdk/dartsdk-linux-arm64-release.zip) |
| `rust_toolchain` | Rust Toolchain (`rustc` + `cargo` + `std`) | اختياري | Rust 1.84.0 (ARM64) | [Rust Install](https://www.rust-lang.org/tools/install) · [rustc-1.84.0 ARM64](https://static.rust-lang.org/dist/rustc-1.84.0-aarch64-unknown-linux-gnu.tar.gz) |
| `rust_android_targets` | Rust Android Targets (`aarch64` / `armv7`) | اختياري | Android std 1.84.0 | [Rustup Cross-Compile](https://rust-lang.github.io/rustup/cross-compilation.html) · [rust-std aarch64-android](https://static.rust-lang.org/dist/rust-std-1.84.0-aarch64-linux-android.tar.gz) |

---

## 🌐 مستودعات الحزم الخارجية التي يتصل بها التطبيق

| الخدمة / المستودع | الغرض داخل التطبيق | الرابط الرسمي |
| --- | --- | --- |
| **Google Maven** | فحص وتنزيل مكتبات AndroidX وMaterial وJetpack Compose وAAPT2 | [maven.google.com](https://maven.google.com) · [dl.google.com/dl/android/maven2](https://dl.google.com/dl/android/maven2) |
| **Maven Central** | البحث عن تبعيات Java/Kotlin/LibGDX وتنزيلها | [repo1.maven.org/maven2](https://repo1.maven.org/maven2) |
| **pub.dev** | فحص وجلب بيانات حزم Dart وFlutter | [pub.dev](https://pub.dev) |
| **crates.io** | البحث الحي عن مكتبات Rust وإدارتها داخل `Cargo.toml` | [crates.io](https://crates.io) |
| **OpenRouter API** | تشغيل المساعد البرمجي الذكي (النماذج المجانية ووضع Auto) | [openrouter.ai](https://openrouter.ai) |
| **GitHub API / OAuth** | المصادقة والاستنساخ وإدارة الفروع ورفع الإصدارات | [github.com](https://github.com) · [api.github.com](https://api.github.com) |

---

## ⚙️ مكتبات وتقنيات بناء التطبيق نفسه

مستخلصة مباشرةً من [`gradle/libs.versions.toml`](./gradle/libs.versions.toml) و[`app/build.gradle.kts`](./app/build.gradle.kts):

| الفئة | المكتبة / الأداة | الإصدار | الرابط الرسمي |
| --- | --- | --- | --- |
| **نظام البناء** | Android Gradle Plugin (`AGP`) | `9.1.1` | [developer.android.com/build](https://developer.android.com/build) |
| **اللغة** | Kotlin / KSP | `2.2.10` / `2.3.5` | [kotlinlang.org](https://kotlinlang.org) · [google/ksp](https://github.com/google/ksp) |
| **الواجهة** | Jetpack Compose BOM + Material 3 | `2024.09.00` | [developer.android.com/compose](https://developer.android.com/compose) |
| **التخزين المحلي** | AndroidX Room (`runtime`, `ktx`, `compiler`) | `2.7.0` | [developer.android.com/training/data-storage/room](https://developer.android.com/training/data-storage/room) |
| **التزامن** | Kotlinx Coroutines (`core`, `android`) | `1.10.2` | [Kotlin/kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) |
| **الشبكات** | OkHttp + Logging Interceptor / Retrofit | `4.10.0` / `2.12.0` | [square/okhttp](https://github.com/square/okhttp) · [square/retrofit](https://github.com/square/retrofit) |
| **تحويل JSON** | Moshi (`moshi-kotlin`, `codegen`) | `1.15.2` | [square/moshi](https://github.com/square/moshi) |
| **المترجمات والتوقيع** | Eclipse JDT (`ecj`) | `3.33.0` | [eclipse-jdt/eclipse.jdt.core](https://github.com/eclipse-jdt/eclipse.jdt.core) |
| **التحويل إلى DEX** | Android R8 / D8 | `8.0.40` | [r8.googlesource.com](https://r8.googlesource.com/r8) |
| **توقيع الحزم** | Android `apksig` | `8.11.1` | [developer.android.com/tools/apksigner](https://developer.android.com/tools/apksigner) |
| **الأسرار البيئية** | Secrets Gradle Plugin | `2.0.1` | [google/secrets-gradle-plugin](https://github.com/google/secrets-gradle-plugin) |
| **السحابة والمصادقة (اختياري)** | Firebase BoM (`firestore`, `auth`, `appcheck`) + Credentials | `34.17.0` / `1.5.0` | [firebase.google.com/docs/android](https://firebase.google.com/docs/android/setup) |
| **الاختبارات** | JUnit 4 / Robolectric / Compose UI Test | `4.13.2` / `4.16.1` | [robolectric.org](https://robolectric.org) |

> [!NOTE]
> يتضمن المشروع وحدة التوافق الداخلية [`:java-compiler-compat`](./java-compiler-compat) لتوفير فئات `javax.lang.model.*` و`javax.tools.*` و`javax.annotation.processing.*` المطلوبة لتشغيل مترجم `ECJ 3.33.0` على بيئة Android ART بدون انهيارات `NoClassDefFoundError`.

---

## 🗂 بنية المشروع وروابط الملفات

```text
OmniDroid-Studio/
├── app/
│   ├── build.gradle.kts              # إعدادات البناء والإصدار وأرشفة الـ APK
│   ├── proguard-rules.pro            # قواعد ProGuard
│   └── src/main/
│       ├── AndroidManifest.xml       # الصلاحيات والنشاط الرئيسي وFileProvider
│       ├── res/                      # الأيقونات والنصوص (strings.xml) والثيمات
│       └── java/com/omnidroid/ide/
│           ├── ai/                   # مساعد OpenRouter والمهارات وسجلات التوكنز
│           ├── compiler/             # خط البناء وECJ وAAPT2 وD8/R8 والتوقيع
│           ├── data/                 # قاعدة Room والمستودعات المحلية
│           ├── dependencies/         # مدير المكتبات والتحقق من Maven/pub.dev/crates.io
│           ├── designer/             # المصمم المرئي التفاعلي لملفات XML
│           ├── editor/               # التلوين النحوي والفحص والإكمال التلقائي
│           ├── emulator/             # المحاكي الافتراضي المدمج
│           ├── git/ & github/        # إدارة Git والتكامل مع GitHub وReleases
│           ├── keymap/               # اختصارات لوحة المفاتيح
│           ├── network/              # مفتش حركة الشبكة وذاكرة HTTP المؤقتة
│           ├── profiler/             # مراقب الأداء (CPU / RAM)
│           ├── resourcemanager/      # مدير الموارد (strings, colors, layouts)
│           ├── sdk/                  # مدير تنزيل وتثبيت حزم SDK وToolchains
│           ├── search/               # البحث والاستبدال الشامل
│           ├── templates/            # القوالب الـ 20 ومصادر ملفاتها
│           ├── terminal/             # محرك الطرفية والاختصارات والـ Logcat
│           ├── testing/              # لوحة تشغيل الاختبارات
│           ├── theme/                # تخصيص الثيمات والمظهر
│           └── ui/                   # الشاشات والمكوّنات الموحّدة (Jetpack Compose)
├── java-compiler-compat/             # طبقة توافق واجهات Java Compiler لبيئة ART
├── gradle/libs.versions.toml         # فهرس إصدارات المكتبات والإضافات
├── builds/
│   ├── VERSIONS.md                   # سجل الإصدارات التفصيلي
│   └── debug/                        # أحدث حزمة APK فقط (Rolling Archive)
├── .env.example                      # قالب المتغيرات البيئية الاختيارية
├── settings.gradle.kts               # إعدادات الوحدات والمستودعات
├── README.md                         # التوثيق الرئيسي بالعربية
└── README.en.md                      # التوثيق الإنجليزي المرتبط
```

### روابط سريعة لملفات مرجعية

- [`builds/VERSIONS.md`](./builds/VERSIONS.md) — سجل الإصدارات الكامل والتغييرات وبصمات التحقق.
- [`app/build.gradle.kts`](./app/build.gradle.kts) — إعدادات الإصدار `2.6.1` ومهمة `archiveDebugApk` و`R8` للإصدار النهائي.
- [`app/src/main/assets/sdk/sdk-catalog.json`](./app/src/main/assets/sdk/sdk-catalog.json) — فهرس الحزم المساعدة المدمجة داخل التطبيق.
- [`gradle/libs.versions.toml`](./gradle/libs.versions.toml) — قائمة جميع المكتبات وإصداراتها.
- [`app/src/main/AndroidManifest.xml`](./app/src/main/AndroidManifest.xml) — قائمة الصلاحيات والإعدادات.
- [`app/src/main/res/values/strings.xml`](./app/src/main/res/values/strings.xml) — النصوص الأساسية للتطبيق.
- [`.env.example`](./.env.example) — قالب المتغيرات البيئية الاختيارية.
- [`settings.gradle.kts`](./settings.gradle.kts) — وحدات Gradle (`:app` و`:java-compiler-compat`).

---

## 🚀 التثبيت والبناء من المصدر

### الخيار 1: بناء حزمة APK محلياً ثم التثبيت

> [!NOTE]
> ملف الحزمة المجمّعة (`builds/debug/OmniDroid-Studio-v2.6.1-debug.apk`) غير محفوظ داخل المستودع؛ يتم توليده تلقائياً عند تشغيل `./gradlew :app:assembleDebug` (أو استخدام `./gradlew :app:assembleRelease` للحصول على أفضل أداء تمرير بفضل `R8`).

1. شغّل أمر البناء من جذر المشروع ثم ثبّت الحزمة الناتجة على جهاز أندرويد (Android 7.0+ للتشغيل، وAndroid 8.0 / API 26+ لتشغيل محرك `D8/R8` داخل التطبيق).
2. اسمح بتثبيت التطبيقات من مصدر الملف ثم ثبّت الحزمة.
3. من داخل التطبيق، افتح **مدير SDK** لتنزيل الحزم الأساسية المطلوبة لنوع مشروعك (مثل `android_sdk`).

> [!IMPORTANT]
> يعتمد مجلد `builds/debug/` سياسة الإبقاء على **آخر إصدار فقط**؛ حيث تقوم مهمة `archiveDebugApk` في [`app/build.gradle.kts`](./app/build.gradle.kts) تلقائياً بنقل الإصدار الجديد ذرياً وحذف الإصدارات الأقدم.

### الخيار 2: البناء من الكود المصدري

**المتطلبات:** JDK 17+، Android Studio / Android SDK (`API 36`، `Build-Tools`).

```bash
# 1. استنساخ المستودع (استبدل الرابط برابط مستودعك على GitHub)
git clone <GITHUB_REPO_URL>
cd OmniDroid-Studio

# 2. (اختياري) نسخ قالب المتغيرات البيئية لمصادقة GitHub OAuth
cp .env.example .env

# 3. تشغيل الاختبارات المحلية (Unit + Robolectric)
./gradlew :app:testDebugUnitTest

# 4. فحص الجودة عبر Android Lint
./gradlew :app:lintDebug

# 5. بناء حزمة Debug APK (تُحفظ تلقائياً في builds/debug/)
./gradlew :app:assembleDebug
```

---

## 🔑 إعداد المفاتيح البيئية والخدمات

| المفتاح / الإعداد | المكان | إلزامي؟ | الاستخدام |
| --- | --- | :---: | --- |
| `GITHUB_CLIENT_ID` | ملف `.env` (الأسرار البيئية) — انظر [`.env.example`](./.env.example) | اختياري | لتفعيل تسجيل الدخول عبر **GitHub OAuth Device Flow** (يمكنك استخدام `PAT` مباشرة بدونه) |
| **مفتاح OpenRouter API** | داخل **إعدادات الذكاء الاصطناعي** في التطبيق | اختياري | لتشغيل المساعد البرمجي الذكي (النماذج المجانية ووضع Auto)؛ يُحفظ مشفّراً محلياً عبر `AndroidKeyStore (AES-256-GCM)` |
| **هوية Git (`user.name` / `user.email`)** | داخل **إعدادات التطبيق** | اختياري | لتوثيق الالتزامات (Commits) عند الرفع إلى GitHub |

> [!WARNING]
> لا تقم أبداً برفع ملف `.env` أو أي مفاتيح توقيع (`*.jks` / `*.keystore`) أو رموز API شخصية إلى مستودع GitHub عام.

---

## 🔐 الصلاحيات والأمان والخصوصية

### الصلاحيات المُصرّح بها في [`AndroidManifest.xml`](./app/src/main/AndroidManifest.xml)

| الصلاحية | الغرض |
| --- | --- |
| `android.permission.INTERNET` | تنزيل حزم SDK، التحقق من تبعيات Maven/`pub.dev`/`crates.io`، التكامل مع GitHub، ومساعد OpenRouter |
| `android.permission.ACCESS_NETWORK_STATE` | التحقق من حالة الاتصال بالشبكة قبل التحميل والمزامنة |
| `android.permission.REQUEST_INSTALL_PACKAGES` | إطلاق مثبّت النظام لتثبيت ملفات APK التي يبنيها المستخدم من مشاريعه |
| `android.permission.POST_NOTIFICATIONS` | إظهار إشعارات حالة عمليات البناء والتنزيل في الخلفية |

### ضوابط الأمان
- تخزين رموز **GitHub** ومفتاح **OpenRouter** مشفّرة محلياً عبر **`AndroidKeyStore (AES-256-GCM)`**.
- حجب رموز التفويض (`Authorization`) تلقائياً داخل مفتش الشبكة (`IdeNetworkTrafficRecorder`).
- حماية عمليات استخراج الأرشيفات (`Pull` / `SDK`) ضد ثغرات `Zip-Slip`.
- استبعاد `.env` ومفاتيح التوقيع ومجلدات `build/` و`.git/` تلقائياً عند دفع الملفات إلى GitHub.

---

## 🤝 المساهمة وسجل الإصدارات والترخيص

### المساهمة (Contributing)
نرحب بالمساهمات والإبلاغ عن الأخطاء واقتراحات التحسين:
1. أنشئ **Fork** للمستودع ثم فرعاً جديداً للميزة أو الإصلاح (`git checkout -b feature/your-feature`).
2. حافظ على تنظيم الوحدات وتوافق التصميم مع الثيم النشط ومساحات اللمس المريحة (`48.dp`).
3. شغّل `./gradlew :app:testDebugUnitTest` و`./gradlew :app:lintDebug` وتأكد من نجاحهما قبل فتح **Pull Request**.
4. أرفق وصفاً واضحاً للتغيير ولقطات شاشة عند تعديل الواجهة.

### سجل الإصدارات
- للاطلاع على جميع التغييرات السابقة والحالية وبصمات التحقق: [**`builds/VERSIONS.md`**](./builds/VERSIONS.md).
- أحدث إصدار مستقر: **`v2.6.1`** (ترقية شاملة للطرفية + توحيد تصميم جميع النوافذ والأدوات + مساحات لمس `48.dp` + اجتياز `96/96` اختباراً).

### الترخيص (License)
لا يتضمن هذا المستودع ملف `LICENSE` محدد حالياً. إذا كنت صاحب المشروع وتعتزم نشره كمصدر مفتوح على GitHub، يُوصى بإضافة ملف `LICENSE` في جذر المستودع (مثل **MIT** أو **Apache-2.0**) مع الانتباه لتراخيص الحزم الخارجية المستخدَمة (مثل **ECJ**، **R8**، **OpenJDK**، **Kotlin**، و**Rust**) عند إعادة توزيعها.

---

<div align="center">
  صُنع بحب لمطوّري أندرويد وKotlin وFlutter وRust • <strong>OmniDroid Studio v2.6.1</strong>
</div>

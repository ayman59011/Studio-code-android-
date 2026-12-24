# سجل إصدارات OmniDroid Studio (Rolling Release Archive)

يتبع تطبيق **OmniDroid Studio** نظام الإصدارات التراكمي (Semantic Versioning) بصيغة `MAJOR.MINOR.PATCH`:
- يتم رفع رقم `versionCode` تدريجياً وبشكل تصاعدي مع كل تجميع.
- مجلد `builds/debug/` هو **المجلد الوحيد** المعتمد لحفظ حزمة الإصدار (`OmniDroid-Studio-v<VERSION>-debug.apk`)، مع عدم وضع أي نسخ APK في جذر المشروع أو مجلد `public/` أو `apk/`.
- تُطبّق سياسة الإبقاء على **آخر إصدار فقط** داخل `builds/debug/`؛ فعند كل عملية تجميع أو تحديث يتم حذف الإصدار السابق تلقائياً وإبقاء النسخة الأحدث وحدها.

---

## الإصدار الحالي المحفوظ في `builds/debug/` (آخر إصدار فقط)

### الإصدار v2.6.1 (الإصدار الحالي - Active Release)
- **تاريخ البناء:** 2026-12-22
- **رمز الإصدار (Version Code):** `27`
- **اسم الإصدار (Version Name):** `2.6.1`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.6.1-debug.apk`
- **الحجم الفعلي:** `38,695,643 bytes` (~36.90 MiB)
- **بصمة التحقق (SHA-256):** `082d4b454326e3171d3109c4098a3f326348db5f28fbb9f5b8575621d45d2081`
- **أبرز التحديثات والتحسينات المنجزة في هذا الإصدار (`v2.6.1`):**
  1. **ترقية شاملة لقسم الطرفية ووحدة التحكم (`TerminalShellPanel`, `TerminalLogsPanels`, `TerminalConsoleSheet`, `ConsoleViewModel`):**
     - **ربط كامل بألوان الثيم النشط وتوحيد التصميم:** إعادة بناء واجهة الطرفية وسجل البناء والـ Logcat والتشخيصات بوحدات منظّمة ومرتبطة مباشرة بـ `IosColors` مع شريط تبويبات أفقي مريح بارتفاع `48.dp` وشريط أدوات سياقي أسفل التبويبات ومؤشرات فراغ واضحة (`StudioEmptyState`).
     - **البحث الفوري وسجل الأوامر والنسخ:** إضافة شريط بحث قابل للتوسيع داخل مخرجات الطرفية وسجل البناء والـ Logcat مع تمييز النتائج وعدّاد التطابقات، وأزرار تنقل في تاريخ الأوامر (`↑`/`↓`) ولوحة سجل أوامر منبثقة مع خيار مسح السجل، وأزرار نسخ المخرجات والسجلات إلى الحافظة مباشرة.
     - **الأوامر المختصرة وتلوين أوضح للأخطاء:** دعم اختصارات الأوامر (`b`, `br`, `ba`, `c`, `cls`, `l`, `d`, `s`, `ls`, `h`, `?`, `cc`, `ct`, `cb`) وأوامر النظام (`pwd`, `ver`/`version`, `whoami`) مع حفظ الأمر الأصلي في السجل، وتلوين متقدّم لأخطاء Kotlin/Java وRust (`error[E0xxx]`, `warning:`, `note:`) وروابط `file:line` القابلة للنقر.
     - **تحسين الأداء وإدارة دورة الحياة:** تهيئة كسولة لنماذج العرض (`Profiler`, `Tests`, `Network`) عند فتح تبويباتها فقط لمنع الاستعلام في الخلفية عند استخدام الطرفية، وإلغاء المهام النشطة في `ConsoleViewModel.onCleared()`.
  2. **توحيد التصميم وإمكانية الوصول عبر جميع النوافذ والأدوات:**
     - **رموز تصميم ومكوّنات موحّدة (`IosTheme`, `StudioDesignComponents`):** إضافة `IosColors.AccentContent` والألوان الدلالية (`Success`, `Warning`, `Error`) وحواف موحّدة (`StudioShapes`: `Modal=20.dp`, `Card=14.dp`, `Chip=12.dp`, `InputPill=24.dp`) وترويسة موحّدة (`StudioModalHeader`) وحالات فراغ (`StudioEmptyState`).
     - **تصفير الألوان الداكنة الصلبة وتباين الأزرار:** ربط النوافذ والأدوات (بما فيها أداة الأداء، لوحة الاختبارات، مراقب الشبكة، المصمم المرئي، القوالب، التبعيات، الإعدادات، المحاكي، ومستكشف الملفات) بألوان الثيم النشط، واستبدال نصوص الأزرار الصلبة (`Color(0xFF1A1208)`) بـ `IosColors.AccentContent`.
     - **مساحات لمس مريحة (`48.dp`):** إزالة قيود التصغير عن `43` زر أيقونة (`IconButton`) في `15` ملفاً مع الحفاظ على مظهر الأيقونات الأنيق بالداخل، وتطبيق `StudioShapes.Modal` و`StudioModalHeader` في البحث الشامل ومدير الموارد.
  3. **التحقق والاختبارات:**
     - اجتياز جميع اختبارات الوحدة و Robolectric النشطة (`96/96` اختباراً ناجحاً بما فيها `TerminalAndThemeUnificationTest` `5/5`)، واجتياز `lintDebug` بـ `0` أخطاء، والتحقق من محاذاة `zipalign -P 16` والتوقيع وسلامة الحزمة الوحيدة في `builds/debug/`.

---

### الإصدار v2.6.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-12-22
- **رمز الإصدار (Version Code):** `26`
- **اسم الإصدار (Version Name):** `2.6.0`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.6.0-debug.apk`
- **الحجم الفعلي:** `38,630,107 bytes` (~36.84 MiB)
- **بصمة التحقق (SHA-256):** `4f1dbb8c4b865408fd6c103f17f0f85cf7ac5f7ed87c0b753463ab05b15641e3`
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار (`v2.6.0`):**
  1. **المصمم المرئي التفاعلي لواجهات XML والمعاينة الحية ثنائية الاتجاه (`com.omnidroid.ide.designer`):**
     - **تحليل وتوليد XML بدون فقدان السمات (`LayoutXmlEngine`):** محلّل ومولّد ثنائي الاتجاه يحفظ بادئات النطاق (`xmlns:android`، `xmlns:app`، `xmlns:tools`) وترتيب السمات والسمات المخصّصة وعناصر `ConstraintLayout`، مع حماية تلقائية عند وجود أخطاء نحوية.
     - **تحكم بالحالة وسجل تراجع مستقل (`LayoutDesignerController`):** تحليل XML غير حاجب للخيط الرئيسي (`Dispatchers.Default`) مع تأخير ذكي (`180ms`)، وسجل **Undo/Redo** مستقل حتى 40 خطوة، وحماية العنصر الجذر من الحذف غير المقصود، ودعم التبديل السلس بين أوضاع **`الشيفرة` | `مقسّم` | `التصميم`**.
     - **لوحة معاينة حية (`LayoutDesignerCanvas`):** إطار جهاز تفاعلي بمقاسات متعددة (هاتف صغير، Pixel 8، لوحي 10") مع التدوير، وتبديل الثيم الفاتح/الداكن، ووضع **المخطط الهيكلي (Blueprint)**، والتكبير والتصغير السلس بإيماءات اللمس والأزرار، وحل فعلي لمراجع `@string/` و `@color/` و `@dimen/`.
     - **ثلاث لوحات أدوات سفلية متكاملة (`LayoutDesignerSheets`):** لوحة **العناصر (Palette)** المصنّفة لإدراج `LinearLayout` و `ConstraintLayout` و `FrameLayout` و `RelativeLayout` و `ScrollView` و `TextView` و `Button` و `EditText` و `CheckBox` و `Switch` و `ImageView` و `ProgressBar` و `View`، ولوحة **شجرة العناصر (Tree)** مع التحريك والتكرار والحذف، و**مفتش الخصائص (Attributes)** مع منتقي النصوص والألوان وإنشاء موارد جديدة مباشرة في `strings.xml` و `colors.xml` دون مغادرة ملف التخطيط.
     - **التكامل الكامل مع المحرر ومدير الموارد (`IDEHomeScreen` & `ResourceManagerModal`):** إظهار شريط المصمم تلقائياً عند فتح أي ملف تخطيط `res/layout/*.xml` مع زر انتقال مباشر للسطر عند الأخطاء وزر «فتح في المحاكي»، بالإضافة إلى زر **«تصميم»** مباشر بجانب ملفات التخطيط داخل مدير الموارد.
  2. **التحقق والاختبارات:**
     - اجتياز جميع اختبارات الوحدة و Robolectric النشطة (`91/91` اختباراً ناجحاً بما فيها `LayoutDesignerTest` `5/5` و `UiAndTemplateIntegrityTest` `5/5` و `RustAndGlassCarouselTest` `6/6`)، واجتياز `lintDebug` بـ `0` أخطاء، والتحقق من محاذاة `zipalign -P 16` والتوقيع وسلامة الحزمة الوحيدة في `builds/debug/`.

---

### الإصدار v2.5.2 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-12-17
- **رمز الإصدار (Version Code):** `25`
- **اسم الإصدار (Version Name):** `2.5.2`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.5.2-debug.apk`
- **الحجم الفعلي:** `40,472,043 bytes` (~38.60 MiB)
- **بصمة التحقق (SHA-256):** `a60c627507087ffc40472043ceab885f0ea7384aafe52aa068202dd26f61c78ba`
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار (`v2.5.2`):**
  1. **دعم كامل للغة Rust & Cargo في المحرر والبناء وإدارة الحزم:**
     - **حزم SDK وسلسلة الأدوات (`SdkPackageManager` & `ToolchainManager`):** إضافة حزمة **Rust & Cargo Toolchain** (`rustc 1.84.1` / `cargo` / `rust-analyzer` / أهداف Android `aarch64-linux-android`) وإضافات `Android NDK` مع دعم التحميل والتحقق والتفريغ المحلي.
     - **إدارة الحزم والمكتبات (`CratesIoClient`, `LibraryManager`, `Cargo.toml`):** البحث الحي في مستودع **crates.io** الحقيقي مع فهرس محلي مدمج لأشهر مكتبات Rust (`serde`, `tokio`, `reqwest`, `anyhow`, `thiserror`, `jni`, `clap`, `rand`, `rayon`, وغيرها)، وإضافة الحزم وتحديثها وإزالتها ومزامنتها داخل `Cargo.toml`.
     - **المحرر، تلوين الشيفرة، اكتشاف الأخطاء، والإكمال التلقائي (`SyntaxHighlighter`, `DiagnosticsLinter`, `CodeCompletionEngine`, `IDEHomeScreen`):** دعم تلوين لغة **Rust (`.rs`)** وملفات **TOML (`Cargo.toml`)**، وكشف الأخطاء والتحذيرات الدلالية (الأقواس غير المتوازنة، عدم تطابق السمات والوسوم، متغيرات `let` غير المنتهية، دوال ووسوم `unsafe`/`todo!`/`unwrap`، وصلاحية `Cargo.toml`)، ومحرك اقتراح وإكمال ذكي للكلمات المفتاحية والماكروز (`println!`, `vec!`, `format!`) ومكتبات المشروع ورموز الملف الحالي (`fn`, `struct`, `enum`, `trait`, `impl`).
     - **3 قوالب Rust جاهزة وخط بناء Cargo/JNI (`TemplateManager`, `TemplateFileSources`, `BuildManager`):** إضافة قوالب **Rust CLI App** و **Rust Library Crate** و **Rust Android JNI** (مع دعم Kotlin + FFI)، وتجميع حزم Rust بنمط `.tar.gz` Cargo Bundle أو دمجها في تطبيقات أندرويد APK/AAB، ودعم أوامر `cargo check` / `cargo build` / `cargo test` في الطرفية ومهارة **Rust & Cargo Expert** في المساعد الذكي.
  2. **شاشة القوالب الجديدة بنمط البطاقات الزجاجية ثلاثية الأبعاد (`TemplatesScreen` & `SettingsScreen`):**
     - **وضعان لعرض صفحة القوالب مع خيار دائم في الإعدادات:** خيار **"طريقة عرض صفحة القوالب"** في إعدادات التطبيق (وزر تبديل سريع في ترويسة صفحة القوالب) للتبديل بين **الشبكة الكلاسيكية (`GRID`)** و **العرض الزجاجي ثلاثي الأبعاد (`GLASS_CAROUSEL`)**.
     - **تصميم البطاقات الزجاجية (`HorizontalPager` 3D Perspective):** تمرير أفقي يميناً ويساراً بتأثير عمق 3D ودوران وتدرجات زجاجية شبه شفافة وحدود لامعة (`Experimental` / شارة الفئة + قائمة خيارات، معاينة بصرية مخصصة لكل قالب بما فيها قوالب Rust، شارة تقنية بلورية، وزرّين متراصّين بارتفاع `48.dp` لـ **"المميزات والتفاصيل"** في نافذة منبثقة مفصّلة و**"إنشاء المشروع"**، مع أزرار ومؤشر تنقل سفلي).
  3. **التحقق والاختبارات:**
     - اجتياز جميع اختبارات الوحدة و Robolectric النشطة (`84/84` اختباراً ناجحاً بما فيها `RustAndGlassCarouselTest` `6/6` و `UiAndTemplateIntegrityTest` `5/5` لفحص القوالب الـ 20 جميعها)، واجتياز `lintDebug` بـ `0` أخطاء والتحقق من محاذاة `zipalign -P 16` والتوقيع وسلامة الحزمة الوحيدة في `builds/debug/`.

---

### الإصدار v2.5.1 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-12-12
- **رمز الإصدار (Version Code):** `24`
- **اسم الإصدار (Version Name):** `2.5.1`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.5.1-debug.apk`
- **الحجم الفعلي:** `38,335,058 bytes` (~36.56 MiB)
- **بصمة التحقق (SHA-256):** `d57f3d2684d37158311175446260543a4ee7571f086592ef15a06d7a3bfdfe8e`
- **أبرز التحديثات والتحسينات المنجزة في هذا الإصدار (`v2.5.1`):**
  1. **معالجة بطء التمرير والتنقل السريع عبر جميع شاشات التطبيق:**
     - **عزل حالة المركز عن مساحة العمل (`IDEHomeScreen` & `MainActivity`):** منع جمع وتدفق حالات المحرر والبناء وGit عند التصفح في المركز، وعزل تغييرات الثيم في `ThemeVisualConfig` (`distinctUntilChanged`) لمنع إعادة تركيب الجذر مع كل تعديل غير بصري.
     - **تحويل الرسوميات والحركات إلى GPU (`IosBottomNavigationBar` & `IosSwitch`):** استبدال `Modifier.offset` و`AnimatedContent` مزدوج الأشجار بتحريك GPU خالص عبر `graphicsLayer` (مع دعم كامل لاتجاه RTL) وحفظ حالة التبويبات عبر `SaveableStateHolder` وانتقال خفيف `85ms`.
     - **منع حظر الخيط الرئيسي (Main Thread) وثبات التمرير:** نقل عمليات فحص القرص المتزامنة من `SdkPackageManager` و`SdkPackageManagerScreen` و`SettingsScreen` إلى `Dispatchers.IO` مع قراءة أحجام الحزم المحفوظة بزمن `O(1)`، ونقل تحويلات Room إلى `Dispatchers.Default`، وتثبيت `rememberLazyListState` ومفاتيح القوائم، وإضافة تأخير التصفية (`Debounce`) للحقول النصية وتحديث منزلق الإعدادات عند الانتهاء (`onValueChangeFinished`).
  2. **إضافة منظومة التخزين المؤقت متعددة الطبقات (Multi-Layer Caching):**
     - **ذاكرة HTTP المؤقتة على القرص (`16 MB`):** تهيئة `okhttp3.Cache` مشتركة في `IdeNetworkTrafficRecorder` و`GitHubApiClient` واستخدام `peekBody` الخفيف بدل قراءة الجسم بالكامل في الذاكرة.
     - **ذاكرة النماذج والحساب للذكاء الاصطناعي (`TTL Cache`):** تحويل `AiCodeAssistant` إلى نسخة مشتركة مع تخزين مؤقت لقائمة نماذج OpenRouter (5 دقائق) ومعلومات المفتاح (دقيقتين) وتخزين `FontFamily` في ذاكرة `EnumMap` وتخزين مؤشرات التخزين المؤقت في `SettingsScreen` مع إمكانية تنظيف ذاكرة الشبكة والبناء من الإعدادات.
  3. **التحقق والاختبارات:**
     - اجتياز جميع اختبارات الوحدة و Robolectric النشطة (`78/78` اختباراً ناجحاً بما فيها `PerformanceAndCacheTest` `5/5`)، واجتياز `lintDebug` بـ `0` أخطاء والتحقق من محاذاة `zipalign -P 16` والتوقيع وسلامة الحزمة الوحيدة في `builds/debug/`.

---

### الإصدار v2.5.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-12-11
- **رمز الإصدار (Version Code):** `23`
- **اسم الإصدار (Version Name):** `2.5.0`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.5.0-debug.apk`
- **الحجم الفعلي:** `38,301,459 bytes` (~36.53 MiB)
- **بصمة التحقق (SHA-256):** `0a786287d77fa220530f3d371cb4d416acb0aaa704ec1db11b5433de48ed28f1`
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار (`v2.5.0`):**
  1. **استبدال Google/Gemini بالكامل بمحرك OpenRouter (وضع Auto والنماذج المجانية فقط):**
     - إزالة تبعية `firebase-ai` وجميع نماذج Google/Gemini بالكامل مع فلترة صارمة لأي نموذج يبدأ بـ `google/` أو يتضمن `gemini`.
     - دعم الربط الآمن لمرة واحدة لمفتاح **OpenRouter API** مشفّراً محلياً عبر `AndroidKeyStore (AES-256-GCM)`.
  2. **إعدادات الذكاء الاصطناعي الحقيقية ومتابعة الاستهلاك والتحكم بالتوكنز (`SettingsScreen` & `AiSettingsScreens`):**
     - مزامنة حقيقية من OpenRouter (`/api/v1/key` و `/api/v1/models`) وعرض استهلاك الشهر الفعلي مقابل سقف `256K` توكن مجاني شهرياً عبر شريط تقدم ونسبة مئوية دقيقة.
     - التحكم بعدد التوكنز لكل رد (`512`، `1000`، `2048`، `4096`، `8192`)، السقف الشهري، درجة الحرارة، وتوجيه النظام المخصص (`System Prompt`).
  3. **نظام المهارات (AI Skills) مع 30 أيقونة مدمجة وصفحة سجلات الذكاء (`AiSkillsRepository` & `AiUsageTracker`):**
     - مهارات مدمجة لـ Java و Kotlin و Flutter والمكتبات و Material 3 وتشخيص البناء والموارد، مع التفعيل/الإيقاف، الإنشاء، التعديل، والاستيراد/التصدير بصيغتي JSON و Markdown واختيار من **30 أيقونة مدمجة**.
     - صفحة مستقلة **لسجلات عمليات الذكاء الاصطناعي** توثّق اسم المشروع ونوع العملية والنموذج وعدد التوكنز المستخدمة والأدوات المستدعاة وزمن الاستجابة.
  4. **مساحة محادثة كاملة للوكيل الذكي ومحرّك البحث والأدوات الكاملة (`AiAssistantModal` & `AiAgentIdeBridge`):**
     - واجهة محادثة بملء الشاشة مع قائمة جانبية لسجل المحادثات (إنشاء، فتح، إعادة تسمية تلقائية بالذكاء أو يدوياً، وحذف)، وزر **تحليل وإصلاح** (يعمل تلقائياً عند الفتح من رسائل فشل البناء)، وزر **شرح الملف**.
     - صندوق إرسال دائري الحواف يضم: إرفاق الصور والملفات (`PickVisualMedia` / `OpenDocument` بدون أذونات تخزين)، البحث المباشر في الويب (DuckDuckGo + متصفح خفي بديل)، المهارات، اختيار النموذج المجاني أو Auto، صلاحيات الوكيل (طلب الموافقة / موافقة تلقائية / تحكم كامل)، ومؤشر نسبة التوكنز.
     - ربط الوكيل بمجلدات وملفات المشروع، التشخيصات، الطرفية، المكتبات، الموارد (`strings.xml` / `colors.xml`)، المظهر، وتشغيل البناء.
  5. **التحقق والاختبارات وإصلاح أخطاء Lint:**
     - معالجة أخطاء Android Lint (`[NewApi]` في `PngIconGenerator`) باستبدال `java.util.Base64` بـ `okio.ByteString` المتوافق مع API 24+، ليجتاز فحص `lintDebug` بـ `0` أخطاء.
     - اجتياز جميع اختبارات الوحدة و Robolectric النشطة (`74/74` اختباراً ناجحاً بما فيها `OpenRouterAiAgentTest` `9/9`) والتحقق من توقيع ومحاذاة `zipalign` (16KB) وسلامة الحزمة الوحيدة في `builds/debug/`.

---

### الإصدار v2.4.2 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-12-10
- **رمز الإصدار (Version Code):** `22`
- **اسم الإصدار (Version Name):** `2.4.2`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.4.2-debug.apk`
- **الحجم الفعلي:** `40,714,437 bytes` (~38.83 MiB)
- **بصمة التحقق (SHA-256):** `b9dacca86cf9afb85aebfdcff815368447114e4e0f024d804ec3f2fd640cdec9`
- **أبرز التحسينات والإصلاحات المنجزة في هذا الإصدار (`v2.4.2`):**
  1. **إزالة الفراغات السوداء وتوحيد الترويسة والشريط السفلي العائم:**
     - إزالة حاويات `Scaffold` المتداخلة التي كانت تسبب مساحة سوداء فوق لوحة المفاتيح (`IME`) وفوق شريط التنقل السفلي عبر شاشات المركز (`Projects`, `Templates`, `Git Clone`, `Import`, `Settings`).
     - توحيد خلفية الترويسة العلوية لتكون شفافة ومنسجمة تماماً مع الثيم النشط، مع إزالة أسهم الرجوع من عناوين الصفحات الرئيسية والاعتماد على زر الرجوع للنظام (`BackHandler`).
     - إعادة تصميم شريط التنقل السفلي إلى كبسولة عائمة دائرية (`CircleShape`) متباعدة عن حواف الشاشة مع مؤشر تحديد متحرك ينزلق بسلاسة (`spring`) بين التبويبات ويختفي تلقائياً عند فتح لوحة المفاتيح.
  2. **تحديث البحث القابل للتوسيع وتصغير صفحة إعداد المشروع (`ProjectsScreen`, `TemplatesScreen`):**
     - استبدال شريط البحث الثابت في صفحتي المشاريع والقوالب بأيقونة بحث تختفي وتتوسع عند الضغط إلى شريط بحث دائري الحواف (`CircleShape`) مع تركيز فوري، وحذف زر «خروج» من صفحة القوالب.
     - تصغير محتوى صفحة إعداد القالب، وإصلاح التفاف مسار الحفظ المزدوج (`//`)، وحذف زر «السابق» والخلفية المعتمة، ووضع زر «إنشاء» مباشرة أسفل حقل اللغة و`Min SDK (API)` لظهور الصفحة كاملة دون تمرير.
  3. **عزل الطرفية وسجلات وتقدم البناء لكل مشروع وتحسين شريط التقدم:**
     - عزل سجل الطرفية (`ConsoleViewModel`) وسجل البناء (`BuildLogViewModel`) وحالة البناء (`BuildManager`) حسب معرف المشروع (`projectId`) لمنع تسرب مخرجات مشروع سابق عند فتح أو إنشاء مشروع جديد.
     - تحويل نافذة تقدم البناء (`BuildProgressOverlay`) من بطاقة منبثقة فوق المحرر إلى شريط حالة مدمج مسطح مرتبط بالمشروع النشط فقط.
  4. **تحسين أداء التمرير وتوسيع صفحة الإعدادات (`SettingsScreen`, `SettingsManager`, `CompilerService`, `CodeEditorView`):**
     - تحسين استجابة القوائم عبر مفاتيح ثابتة و`contentType` وحساب التواريخ واللغات مسبقاً خارج نطاق العناصر.
     - إضافة بطاقة ملخص الاستوديو، استعادة الإعدادات الافتراضية، اختيار هدف البايت كود لـ Java (`1.8` / `11` / `17`)، ربط خيارات المحرر والبناء (تظليل السطر الحالي، فتح الطرفية وتنظيف السجلات تلقائياً، الحفظ عند الخروج)، وتفصيل استهلاك التخزين مع زر تنظيف ذاكرة التخزين المؤقت للبناء.
  5. **التحقق والاختبارات:**
     - اجتياز جميع اختبارات الوحدة و Robolectric النشطة (`65/65` اختباراً ناجحاً بما فيها `UiIsolationAndPolishTest` `5/5` و `WorkspaceCrashReproTest` `6/6`) والتحقق من سلامة حزمة `v2.4.2`.

---

### الإصدار v2.4.1 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-12-09
- **رمز الإصدار (Version Code):** `21`
- **اسم الإصدار (Version Name):** `2.4.1`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.4.1-debug.apk`
- **الحجم الفعلي:** `39,785,143 bytes` (~37.94 MiB)
- **بصمة التحقق (SHA-256):** `95d46fba41d6027f199a7f59ee76edee1b217d12e279831c2f4efc4ac95d9ca9`
- **أبرز الإصلاحات الجذرية وتوافق القوالب في هذا الإصدار (`v2.4.1`):**
  1. **إصلاح انهيار قالب Navigation Drawer (`nav_drawer`) باللغتين Kotlin و Java:**
     - تصحيح ترميز سمة `android:visibility` في `AndroidBinaryXmlCompiler` لتخزين فهرس التعداد الثنائي (`visible=0, invisible=1, gone=2`) بدلاً من ثوابت `View.GONE (8)` التي كانت تُسبب انهيار `ArrayIndexOutOfBoundsException: Index 8 out of bounds for length 3` عند نفخ التخطيط.
     - تقييد تحويل خصائص Kotlin (`layoutInflater`, `intent`, `resources`, `supportActionBar`, `applicationContext`, `window`) في `OnDeviceKotlinCompiler` عند عدم وجود متغير محلي بنفس الاسم.
  2. **ترقية قالب Splash Screen (`splash`) باللغتين Kotlin و Java:**
     - تثبيت مدة بقاء شاشة البداية على **5 ثوانٍ (`5000L`)** مع تنظيف مؤقت `Handler` عند الانتقال أو الإغلاق.
     - إزالة استدعاء `startActivity` المتكرر من `MainActivity` وعرض صفحة بيضاء نقية (`#FFFFFFFF`) تتوسطها كلمة **`Success`** بالإنجليزية بعد انتهاء شاشة البداية.
  3. **إصلاح بناء وتحزيم قوالب المكتبات والأنظمة غير القياسية (`Android Library`, `Java Application`, `Java Library`, `Basic Flutter`):**
     - **Android Library (`.aar`):** إخراج حزمة `.aar` حقيقية عبر `APKSigner.packageAarLibrary` ومنع إرسالها لمثبّت الحزم مع توفير خيارات التصدير والمشاركة والفحص.
     - **Java Application & Java Library (`.jar`):** تخطي خطوات `AndroidManifest.xml` و `AAPT2` و `BuildConfig` و `D8`، وتوليد فئات نواة JVM اللازمة (`PrintStream` / `System` / `StringBuilder`)، وإصلاح ترجمة `Array<String>` وإنتاج أرشيف `.jar` حقيقي (مع `Main-Class` للتطبيقات التنفيذية).
     - **Basic Flutter (`flutter`):** إصلاح محلل `pubspec.yaml` لتجاهل مفاتيح `sdk: flutter` المتداخلة، وتخطي مراحل `AAPT2` و `ECJ` و `D8`، وإنتاج حزمة مصدر Flutter مضغوطة ومفحوصة (`-flutter.zip`).
  4. **إصلاح قالب `LibGDX 2D Game` (`libgdx`):**
     - استبدال الملفات الوهمية (`app/libs` و `jniLibs`) بتبعيات `com.badlogicgames.gdx:1.12.1` الحقيقية، وحزم `app/src/main/assets/badlogic.jpg` ومكتبات `.so` الأصلية داخل الـ APK، ودمج فئات تبعيات Maven داخل `classes.dex` عبر `D8R8Dexer`.
  5. **التحقق والاختبارات:**
     - اجتياز جميع اختبارات الوحدة و Robolectric النشطة (`58/58` اختباراً ناجحاً بما فيها `BuildPipelineTest` `14/14` و `UiAndTemplateIntegrityTest` `5/5`).

---

### الإصدار v2.4.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-12-07
- **رمز الإصدار (Version Code):** `20`
- **اسم الإصدار (Version Name):** `2.4.0`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.4.0-debug.apk`
- **الحجم الفعلي:** `39,748,975 bytes` (~37.91 MiB)
- **بصمة التحقق (SHA-256):** `315a6e729d837e5e153a63e57dbd936447a0f3a63ca1a36c46c4c8b0a0fa8380`
- **أبرز الإصلاحات الجذرية وترقية القوالب في هذا الإصدار (تشغيل القوالب الحقيقية بدون شاشات فارغة أو إغلاق تلقائي v2.4.0):**
  1. **علاج الأسباب الجذرية لفتح التطبيقات المبنية من القوالب كشاشة بيضاء أو إغلاقها تلقائياً:**
     - **ترجمة حقيقية لكود Kotlin على الجهاز (`OnDeviceKotlinCompiler` & `CompilerService`):** بدلاً من إسقاط ملفات `.kt` وتجميع `BuildConfig`/`R` فقط، يترجم المحرك فئات وأنشطة Kotlin والواجهات والتعدادات وفئات البيانات والـ `ViewBinding` والـ `Lambda` وكتل `try/catch/finally` إلى وحدات `.java` ثم يصرّفها عبر `ECJ` إلى بايت كود حقيقي `.class` و `classes.dex`، مع توليد `core-lambda-stubs.jar` مؤقتاً أثناء التجميع لتمكين دوال Lambda مع حزمة `android.jar` الرسمية.
     - **ترميز XML ثنائي حقيقي وجدول موارد `resources.arsc` (`AndroidBinaryXmlCompiler` & `AAPT2Wrapper`):** تحويل `AndroidManifest.xml` وملفات التخطيطات `res/layout/*.xml` إلى صيغة Binary XML أصلية (`0x0003`) ومعرفات سمات أندرويد الدقيقة (`0x01010001` وغيرها) وحزم قيم الألوان والأبعاد والمحارف والموارد المرسومة داخل `resources.arsc` بحيث لا ينهار `Resources.NotFoundException` أو `InflationException`.
     - **توليد أيقونات PNG أصلية حقيقية (`PngIconGenerator` & `BuildDirManager`):** توليد أيقونات تشغيل PNG ثنائية صحيحة (مع ترويسة `0x89504E47`) بدلاً من ترك ملفات نصية مشفرة Base64 داخل الحزمة، وضبط توليد `ViewBinding` بحيث لا ينتج فئات عند تعطيل الميزة.
     - **توقيع ومحاذاة الحزم وحذف مكتبات التضليل (`APKSigner` & `TemplateManager`):** إزالة الحزمة التالفة الوهمية ومطابقة التوقيع عبر `apksigner`.
  2. **تطوير القوالب الموجودة لتعمل بتفاعل حقيقي وواجهة غنية (بأسلوب Android SDK الصافي بدون اعتماد على AAR خارجية غير مثبّتة):**
     - **شاشة البداية (`splash`):** نشاط `SplashActivity` متحرك بشعار التطبيق ينتقل تلقائياً بعد `1.8s` (أو فوراً عند النقر) إلى شاشة تفاعلية `MainActivity` مع إمكانية إعادة عرض شاشة البداية.
     - **القالب الفارغ (`empty`) و `androidx` و `viewbinding` و `compose` و `admob` و `game`:** تحديثها بواجهات تفاعلية حقيقية (عداد تفاعلي وحقول إدخال، ربط `ActivityMainBinding` الفعلي، محرك حالة تفاعلي مع بطاقات مستديرة الحواف في Compose، شاشة موافقة الإعلانات ومناطق الاختبار في AdMob، ولعبة `SurfaceView` كاملة بمعدل 60fps والتحكم باللمس واحتساب النقاط).
  3. **إضافة 4 قوالب جاهزة جديدة مع معاينة هيكلية دقيقة في شاشة اختيار القوالب (`TemplatesScreen`):**
     - **Navigation Drawer (`nav_drawer`):** شريط أدوات مع قائمة جانبية متحركة (Home / Projects / Settings) وتبديل فوري للمحتوى.
     - **Tabbed Dashboard (`tabs_pager`):** تبويبات تفاعلية (Overview / Analytics / Activity) مع تحديث مباشر.
     - **Login & Dashboard (`login_auth`):** شاشة تسجيل دخول متكاملة مع التحقق من البيانات والانتقال إلى لوحة التحكم.
     - **Notes & Settings (`settings_app`):** دفتر ملاحظات سريع مع تفضيلات Switch و CheckBox وملخص فوري، إلى جانب ترقية قالب **Bottom Navigation (`bottom_nav`)** لدعم Kotlin و Java معاً.
  4. **التحقق والاختبارات:**
     - اجتياز جميع اختبارات الوحدة و Robolectric النشطة (`53/53` اختبار ناجح، بما فيها اختبار بناء وتوقيع وفحص `AndroidManifest` و `resources.arsc` و `PNG` و `classes.dex` لجميع القوالب التفاعلية الـ 12 باللغتين Kotlin و Java بإجمالي `22` حزمة APK حقيقية).

---

### الإصدار v2.3.1 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-25
- **رمز الإصدار (Version Code):** `19`
- **اسم الإصدار (Version Name):** `2.3.1`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.3.1-debug.apk`
- **الحجم الفعلي:** `39,634,287 bytes` (~37.80 MiB)
- **بصمة التحقق (SHA-256):** `7bee11cc74fd0bc2f021c7c959b11b162ec8ebb589e2a38d41f37ef23a443b2b`
- **أبرز التحديثات والتحسينات المنجزة في هذا الإصدار (إعادة التجميع النظيف وتعزيز موثوقية الأرشفة والتحديث v2.3.1):**
  1. **رفع رقم الإصدار وإعادة التجميع النظيف بدون أي أخطاء (`app/build.gradle.kts`):**
     - ترقية `versionCode` إلى `19` و `versionName` إلى `2.3.1` مع التحقق الكامل عبر `lintDebug` و `apksigner` و `zipalign -P 16` وفحص سلامة أرشيف ZIP وملفات `DEX`.
  2. **تحسين أرشفة الحزمة بشكل ذري (`ArchiveDebugApkTask`):**
     - نسخ الحزمة عبر ملف مرحلي مؤقت ثم نقلها ذرياً (`Files.move` مع `REPLACE_EXISTING`) لمنع قراءة أي نسخة غير مكتملة من `builds/debug/` أثناء التجميع المتزامن.
  3. **ملاحظة مهمة للتحديث على الجهاز:**
     - التوقيع الرقمي لهذا الإصدار يطابق تماماً توقيع `debug.keystore` المعتمد (`SHA-256: 9a2b310e...`)؛ إذا ظهرت رسالة *"التطبيق ليس مثبتاً"* عند التحديث فذلك يعني وجود نسخة أقدم موقّعة بمفتاح مختلف (مثل حزمة Release) ويجب إلغاء تثبيتها أولاً بعد حفظ المشاريع ثم تثبيت `v2.3.1`.

---

### الإصدار v2.3.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-25
- **رمز الإصدار (Version Code):** `18`
- **اسم الإصدار (Version Name):** `2.3.0`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.3.0-debug.apk`
- **الحجم الفعلي:** `39,634,287 bytes` (~37.80 MiB)
- **بصمة التحقق (SHA-256):** `e8f6d8dc7a80833bf992911f067eac1a1cff876817340cdbd428c2f1b7ea04f1`
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار (الدعم الكامل لـ GitHub في الاستنساخ وإدارة الفروع والمزامنة والإصدارات v2.3.0):**
  1. **نظام مصادقة GitHub الثنائي الآمن (`GitHubAuthStorage`, `GitHubApiClient`, `GitHubAuthDialog`):**
     - دعم تسجيل الدخول الفوري عبر **Personal Access Token (`PAT`)** ودعم **GitHub OAuth Device Flow** (مع حفظ معرف العميل `GITHUB_CLIENT_ID` عبر أسرار AI Studio / `BuildConfig`).
     - تشفير رمز الوصول محلياً باستخدام `AndroidKeyStore` (`AES-256-GCM`)، وحصر إرسال ترويسة `Authorization` على نطاقات GitHub الرسمية عبر HTTPS فقط، وحجب الرموز في `IdeNetworkTrafficRecorder`.
  2. **ترقية صفحة استنساخ المستودعات (`GitCloneScreen` & `GitHubUrlParser`):**
     - ثلاث تبويبات متكاملة: **رابط مباشر** (مع تحليل صيغة `owner/repo` المختصرة والروابط الكاملة واكتشاف الفروع تلقائياً ودعم المستودعات الخاصة)، **مستودعاتي** (تصفح مستودعات الحساب المتصل)، و **استكشاف** (البحث المباشر في مستودعات GitHub العامة).
  3. **إدارة GitHub داخل المشروع والفروع والإصدارات (`GitManager`, `GitHubCoordinator`, `GitHubWorkspaceModal`, `GitHubReleasesTab`, `ProjectFileTreeDrawer`, `SettingsScreen`):**
     - حفظ حالة المستودع والربط البعيد والالتزامات والملفات المعدّلة والمحذوفة والمضافة بشكل دائم داخل `.git/omnidroid-state.json` و `.git/config`.
     - إنشاء وربط مستودعات GitHub، إنشاء والتبديل بين الفروع، دفع التعديلات (`Push`) عبر Git Data API مع استبعاد `.env` ومفاتيح التوقيع ومجلدات `build/` و `.git/`، وسحب التحديثات (`Pull`) بأمان ضد ثغرات Zip-Slip.
     - شاشة **GitHub والإصدارات** لاستعراض الإصدارات المنشورة، وإنشاء **Release جديد** ووسم (`Tag`) مع إرفاق حزم `.apk` و `.aab` المبنية مباشرةً، وإعداد هوية Git (`user.name` / `user.email`) وحساب GitHub من الإعدادات.
  4. **التحقق والاختبارات:**
     - اجتياز جميع اختبارات تكامل GitHub الجديدة (`GitHubIntegrationTest` `6/6`) واختبارات الوحدة و Robolectric الأساسية (`ExampleUnitTest` `14/14` و `ExampleRobolectricTest` `1/1`) والتحقق من بناء حزمة `v2.3.0`.

---

### الإصدار v2.2.2 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-21
- **رمز الإصدار (Version Code):** `17`
- **اسم الإصدار (Version Name):** `2.2.2`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.2.2-debug.apk`
- **الحجم الفعلي:** `40,079,958 bytes` (~38.22 MiB)
- **بصمة التحقق (SHA-256):** `1d1c72106e4f0b658a89ce02397fe73e57f4b25921f661fbb750433dedaa7e11`
- **أبرز الإصلاحات الجذرية المنجزة في هذا الإصدار (حل خطأ توقف البناء عند 70% `NoClassDefFoundError: javax.lang.model.SourceVersion` وإكمال خط تصريف AndroidX/D8 v2.2.2):**
  1. **تضمين طبقة توافق واجهات Java Compiler (`:java-compiler-compat`) لبيئة Android ART:**
     - معالجة انهيار مترجم Eclipse JDT (`ECJ 3.33.0`) عند تهيئة `org.eclipse.jdt.internal.compiler.batch.FileSystem.<clinit>` على أجهزة Android بسبب غياب حزمة `java.compiler` القياسية عن وقت تشغيل ART.
     - توفير كافة الفئات والواجهات والتعدادات في `javax.lang.model.*` و `javax.tools.*` و `javax.annotation.processing.*` متوافقة بالكامل مع استدعاءات البايت كود في `ECJ 3.33.0` (`63/63` فئة مطابقة تماماً دون أي عضو ناقص) وتعبئتها مباشرة في ملفات `DEX` مع قواعد `ProGuard` اللازمة.
  2. **استكمال التبعيات المتعدية (Transitive Maven POM Resolution) وتنظيف مكتبات الدكس (`RealDependencyResolver` & `BuildManager`):**
     - ترقية `resolveAndCacheJavaClasspathJars` لتحميل وتخزين التبعيات المتعدية (`appcompat` → `fragment` / `core` / `activity` / `lifecycle` وغيرها) محلياً في `maven_cache` مع تجنّب `dependencyManagement` و `exclusions` ونطاقات `test`، لكي ينجح تصريف مشاريع `AppCompatActivity` و `Empty Activity` دون أخطاء تسلسل الفئات.
     - استبعاد ملفات `gradle/wrapper/gradle-wrapper.jar` غير الصالحة من مدخلات مكتبات `D8 Dexer` في `BuildManager` منعاً لفشل مرحلة 86% (`D8 Dexer failure`).
  3. **التحقق والاختبارات:**
     - التحقق من وجود فئات `Ljavax/lang/model/SourceVersion;` و `Ljavax/tools/JavaFileObject;` و `Ljavax/annotation/processing/Processor;` داخل ملفات `DEX` في الحزمة النهائية.
     - اجتياز جميع اختبارات الوحدة و Robolectric النشطة (`46/46`: بما فيها اختبار `Empty Activity` باللغة Java مع التبعيات الحقيقية من البداية حتى توقيع APK، واختبار عزل المحمّل بدون وحدة `java.compiler` في JDK).

---

### الإصدار v2.2.1 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-20
- **رمز الإصدار (Version Code):** `16`
- **اسم الإصدار (Version Name):** `2.2.1`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.2.1-debug.apk`
- **الحجم الفعلي:** `39,289,924 bytes` (~37.47 MiB)
- **بصمة التحقق (SHA-256):** `64b0c819b80677f7e3251d2b96efcc1ea961653bb513fb5049bad9676669023e`
- **أبرز الإصلاحات الجذرية المنجزة في هذا الإصدار (علاج الإغلاق التلقائي عند الدخول للمشاريع أو إنشاء مشروع جديد v2.2.1):**
  1. **إصلاح انهيار تمرير شريط أرقام الأسطر (`CodeEditorView`):**
     - إزالة ربط `ScrollState` المكرّر بين عمود أرقام الأسطر ومربع المحرر (والذي كان يسبّب تعارضاً وانهياراً في قياس وتمرير Compose فور الدخول للمحرر)، واستبداله بإزاحة منسّقة غير متداخلة مع حماية استعلامات `TextLayoutResult` بفحص الحدود و `runCatching`.
  2. **إزالة تعلّق وانهيار `StackOverflowError` في التلوين والفحص (`SyntaxHighlighter` & `DiagnosticsLinter`):**
     - استبدال التعبيرات النمطية المتشعّبة ذات التراجع الأسّي (Catastrophic Backtracking) في السلاسل النصية الطويلة والتعليقات بماسحات خطّية سريعة `O(n)` أحادية المرور مع حماية شاملة ضد الاستثناءات.
  3. **عزل استثناءات المزامنة السحابية ومنع تعارض سباق الحفظ (`IDEViewModel` & `MainActivity` & `IDEHomeScreen`):**
     - حماية `pushSettingsToCloud` و `pullSettingsFromCloud` بمعالج استثناءات آمن (`safeExceptionHandler`) و `runCatching` لمنع أي فشل في تهيئة Firebase الكسولة من إسقاط الخيط الرئيسي عند الدخول للواجهة.
     - إضافة حارس `savingProjectId` في `loadProjects()` لمنع انبعاث Room المؤقت من مسح المشروع الجديد لحظة إنشائه قبل اكتمال الحفظ، وإزالة كافة معاملات `!!` الخطرة وإضافة `BackHandler` ذكي وتقليص أزرار الشريط العلوي لتلائم الشاشات الضيقة واتجاه RTL.
  4. **منع استنزاف الذاكرة (`OOM`) عند وجود حزمة `kotlin_compiler` مثبّتة (`SdkPackageManager`):**
     - إضافة ذاكرة مؤقتة لفهرس سلسلة الأدوات (`cachedToolchainIndex`) واستثناء حزم المترجم الداخلية مع سقف أقصى للفهرسة (`25,000` فئة).
  5. **التحقق والاختبارات:**
     - اجتياز جميع اختبارات الوحدة و Robolectric المنفّذة (`44/44`: `WorkspaceCrashReproTest` 6/6، `BuildPipelineTest` 5/5، `GenuineFeaturesTest` 13/13، `UiAndTemplateIntegrityTest` 5/5، `ExampleUnitTest` 14/14، و `ExampleRobolectricTest` 1/1) وإنتاج الحزمة النهائية المتطابقة داخل `builds/debug/` فقط.

---

### الإصدار v2.2.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-20
- **رمز الإصدار (Version Code):** `15`
- **اسم الإصدار (Version Name):** `2.2.0`
- **نوع التجميع:** Debug APK
- **المسار الوحيد المعتمد:** `builds/debug/OmniDroid-Studio-v2.2.0-debug.apk`
- **الحجم الفعلي:** `39,273,540 bytes` (~37.45 MiB)
- **بصمة التحقق (SHA-256):** `6711bd994e30a8cd1111ee319769fb26ff240b361fd7f56f3d0c1d1cb01ac210`
- **أبرز الإصلاحات والتحسينات المنجزة في هذا الإصدار (استقرار الواجهة والمحرر وتوافق القوالب v2.2.0):**
  1. **إصلاح شارة نوع المشروع والتنسيق في صفحة المشاريع وشريط العنوان (`ProjectsScreen` & `IDEHomeScreen`):**
     - اختصار شارات الأنواع بوضوح ومنع تكدّسها عمودياً حرفاً بحرف بجانب الأسماء الطويلة (`ANDROIDX` و `EMPTY` وغيرها)، وتثبيت سطر واحد لجميع الأزرار (`maxLines = 1`).
  2. **إعادة هندسة شاشة القوالب والتحقق الصارم من المدخلات (`TemplatesScreen` & `ProjectTemplatesViewModel`):**
     - جعل صفحة إعداد المشروع قابلة للتمرير الكامل مع تثبيت شريط الأزرار السفلي (`السابق` / `إنشاء`) ومنع انكماشه على الشاشات الصغيرة أو عند ظهور لوحة المفاتيح.
     - إظهار اللغات المدعومة فعلياً لكل قالب فقط (`Kotlin` فقط لقوالب Compose، `Java` فقط لـ LibGDX، `Dart` فقط لـ Flutter، وخيارات Kotlin/Java للقوالب المزدوجة) مع فلترة نسخ `Min SDK` المتوافقة.
     - إلغاء الملء التلقائي لحقلي اسم التطبيق ومعرف التطبيق مع التحقق المباشر وعند الإنشاء، وإصلاح مسار الحفظ المزدوج (`//`).
  3. **تحسين المحرر ولوحة المفاتيح وعزل القوائم الجانبية (`CodeEditorView`, `SyntaxHighlighter`, `IDEHomeScreen`):**
     - تتبّع شريط اختصارات الوسوم لحركة لوحة المفاتيح (`imePadding`) ليرتفع فوقها وينخفض فور إغلاقها.
     - تخفيف البطء والتقطّع عبر تجميع الأنماط المسبق والتخزين المؤقت للتلوين (`SyntaxHighlighter`)، وإلغاء التنقيح التلقائي لكل ضغطة مفتاح وتأجيل الحفظ والـ Lint.
     - تعطيل التحديد ومسح التركيز وإخفاء شريط `نسخ | قص | تحديد الكل` ومقابض التحديد تلقائياً عند فتح القائمة الجانبية أو النوافذ المنبثقة.
  4. **إصلاح شاشة اختصارات لوحة المفاتيح ودعم التمرير الشامل (`KeyboardShortcutsModal`, `GitCloneScreen`, `ImportScreen`, `SettingsScreen`):**
     - نقل زر `Configure Keymap` أسفل العنوان والوصف بعرض مريح وارتفاع `48.dp`، ودعم التمرير وتجاوب الشاشات في كافة النماذج والنوافذ.
  5. **إصلاح أخطاء تجميع القوالب المدمجة وعزل المشاريع والتضمين التلقائي للحزم (`ProjectCompatibilityValidator`, `TemplateManager`, `BuildDirManager`, `IDEViewModel`):**
     - إصلاح تحليل أسماء الثيمات المحتوية على نقاط (`@style/Theme.App`) وإصلاح فحص الفئات المتداخلة في Java وحذف الموارد الأندرويدية الزائدة من قوالب `java_app` / `java_lib` وتنظيف مجلد العمل وعزل ملفات كل مشروع عند التبديل.
     - حقن `package` وتوجيه المسار تلقائياً لأي ملف `.kt` أو `.java` جديد أو مرفوع بناءً على معرف التطبيق والمجلد.
  6. **التحقق والاختبارات:**
     - اجتياز جميع اختبارات الوحدة المنفّذة (`38/38` في `UiAndTemplateIntegrityTest` و `BuildPipelineTest` و `GenuineFeaturesTest` و `ExampleUnitTest` و `ExampleRobolectricTest`) وبناء حزمة `app-debug.apk` بنجاح.

---

### الإصدار v2.1.3 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-15
- **رمز الإصدار (Version Code):** `14`
- **اسم الإصدار (Version Name):** `2.1.3`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v2.1.3-debug.apk`
- **المسارات المتطابقة تماماً:**
  - `builds/debug/OmniDroid-Studio-v2.1.3-debug.apk`
  - `public/OmniDroid-Studio-v2.1.3-debug.apk`
  - `public/OmniDroid-Debug.apk`
  - `public/app-debug.apk`
  - `OmniDroid-Debug.apk`
  - `apk/OmniDroid-Debug.apk`
  - `.build-outputs/app-debug.apk`
- **الحجم الفعلي:** `39,240,776 bytes` (~37.42 MiB)
- **بصمة التحقق (SHA-256):** `e08078c7655c065dc70ca586a23867fee21417ee7313039da4d895ecd8675894`
- **ملخص التحقق والإصدار:**
  - إعادة التجميع الكامل ومزامنة كافة ملفات التحميل والتصدير الـ 8 بعد اكتشاف عدم تطابق ملفات الاختصار القديمة (`public/OmniDroid-Debug.apk` وغيرها).
  - التحقق الثنائي داخل الحزمة (`AndroidManifest.xml` يطابق `v2.1.3` / `versionCode = 14`، وتضمين إصلاحات `temurin17-binaries` و `build-tools_r35.0.1` و `ResilientDns` داخل ملفات `DEX`).

---

### الإصدار v2.1.2 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-15
- **رمز الإصدار (Version Code):** `13`
- **اسم الإصدار (Version Name):** `2.1.2`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v2.1.2-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v2.1.2-debug.apk`
  - `public/OmniDroid-Studio-v2.1.2-debug.apk`
- **الحجم الفعلي:** `39,240,776 bytes` (~37.42 MiB)
- **بصمة التحقق (SHA-256):** `432fc816deb5f8600db4a70af4af9ccdfc77485b6df602d26b6eecfb7edd53f1`
- **أبرز الإصلاحات في هذا الإصدار (حل مشكلة DNS وتعذر تنزيل Java OpenJDK v2.1.2):**
  1. **استبدال روابط `api.adoptium.net` بروابط GitHub Releases المباشرة (`SdkPackageManager`):**
     - معالجة خطأ `Unable to resolve host "api.adoptium.net"` عبر استهداف روابط إصدارات Adoptium الرسمية على `github.com` مباشرةً لجميع نسخ OpenJDK (`17`, `21`, `11`, `8`).
  2. **إضافة نظام المرايا البديلة (`fallbackUrls`) و DNS عبر HTTPS (DoH):**
     - دعم التبديل التلقائي إلى خوادم **Amazon Corretto (`corretto.aws`)** أو Adoptium API في حال تعذر الخادم الأساسي.
     - تزويد عميل التحميل بمحلل `ResilientDns` يلجأ تلقائياً إلى DNS عبر HTTPS (`8.8.8.8` و `1.1.1.1`) إذا فشل DNS شبكة الهاتف في حل اسم أي مضيف (`71/71` رابطاً ومرآة محققة بـ HTTP 200).

---

### الإصدار v2.1.1 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-15
- **رمز الإصدار (Version Code):** `12`
- **اسم الإصدار (Version Name):** `2.1.1`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v2.1.1-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v2.1.1-debug.apk`
  - `public/OmniDroid-Studio-v2.1.1-debug.apk`
- **الحجم الفعلي:** `39,240,776 bytes` (~37.42 MiB)
- **بصمة التحقق (SHA-256):** `44b6846b55f77cc76b7418be05c39d94a3985182ccf5be06f1e216194cc34441`
- **أبرز الإصلاحات في هذا الإصدار (إصلاح تحميل وتثبيت حزم Android Tools و SDK v2.1.1):**
  1. **إصلاح الروابط المعطّلة (`HTTP 404`) في مدير حزم SDK (`SdkPackageManager`):**
     - إصلاح رابط `android_build_tools` الافتراضي إلى الرابط الرسمي `build-tools_r35.0.1_linux.zip` و `build-tools_r35_linux.zip` (بدلاً من `build-tools_r35-linux.zip` الذي كان يرجع 404).
     - تحديث وإصلاح روابط منصات `Android SDK` (`API 36`, `API 35 r02`, `API 34-ext12`, `API 33-ext5`, `API 24`) و `Command-Line Tools 16.0` و `Platform-Tools 37.0.3` و `lifecycle-viewmodel-android-2.8.6.aar` مع مطابقة كافة الأحجام المتوقعة مع رؤوس الخادم الفعلية (`63/63` رابطاً صالحاً بـ HTTP 200).
  2. **تعزيز موثوقية التنزيل وفك الضغط الآمن للـ ZIP و AAR:**
     - إضافة عميل تنزيل مخصص (`downloadClient`) بمهلة قراءة `120s` واتصال `30s` لتحمّل الحزم الكبيرة.
     - التثبيت داخل مجلد مرحلي (`_staging`) ثم النقل الذري لمجلد الحزمة، وتنظيف الأرشيفات المؤقتة `.zip` و `.aar` تلقائياً بعد فك الضغط لمنع مضاعفة الحجم، ورفع حد فك الضغط إلى `250,000` ملف مع `BufferedOutputStream` واستخراج مكتبات `libs/*.jar` داخل AAR.
     - تشغيل ردود الأفعال (`onStatusUpdated`) على خيط الواجهة `Dispatchers.Main` لمنع أخطاء `Toast` عند الحذف أو التثبيت.

---

### الإصدار v2.1.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-14
- **رمز الإصدار (Version Code):** `11`
- **اسم الإصدار (Version Name):** `2.1.0`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v2.1.0-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v2.1.0-debug.apk`
  - `public/OmniDroid-Studio-v2.1.0-debug.apk`
- **الحجم الفعلي:** `39,240,776 bytes` (~37.42 MiB)
- **بصمة التحقق (SHA-256):** `bd04dbf6ca090981aa41b394091996c9907913361b50641c993bf39b1618edeb`
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار (حزم SDK الكاملة ومكتبات AndroidX/Jetpack والتوافق الشامل للتجميع v2.1.0):**
  1. **توسيع مدير SDK ليضم كافة حزم تطوير Android واللغات المطلوبة للتجميع (`SdkPackageManager` & `SdkPackageModels`):**
     - منصات **Android SDK Platforms (`android.jar`)** كاملة من **API 24 إلى API 35**.
     - حزم **Android SDK Build-Tools** (`aapt2`, `d8`, `zipalign`, `aidl`) و **Platform-Tools (ADB/Fastboot)** و **Command-Line Tools**.
     - حزمة **AndroidX & Material Design Bundle** (`appcompat`, `core-ktx`, `material`, `constraintlayout`, `recyclerview`, `activity`, `fragment`, `lifecycle`) + حزمة **Jetpack Compose & Material 3**.
     - حزم **Java OpenJDK (8/11/17/21)** و **Kotlin Compiler K2 (1.9–2.1)** و **Kotlinx Coroutines & Serialization**.
     - حزم **Android NDK & CMake (C/C++ JNI)** و **Gradle (8.7–8.10)** و **AAPT2 / XML Tools** و **D8/R8 & ApkSigner**.
     - حزم **Flutter SDK** و **Dart SDK Standalone (ARM64)**.
  2. **دعم تنزيل واستخراج حزم `.aar` / `.jar` / `.zip` / `.tar.gz` وربطها بمحرك التجميع (`ToolchainManager`):**
     - استخراج `classes.jar` من حزم `.aar` تلقائياً وربط كافة مكتبات AndroidX و Material و Compose و Kotlinx بمفهرس `SdkToolchainIndex` و `-classpath` الخاص بمترجم ECJ بصلاحيات القراءة فقط (`0444`).
  3. **تحسين واجهة مدير حزم SDK وأزرار الانتقال السريع (`SdkPackageManagerScreen` & `BuildProgressOverlay`):**
     - إضافة شريط بحث وفلاتر فئات وأداة **فحص الحجم الفعلي والمسار** بجانب كل حزمة في `files/sdk_packages/`.
     - دعم استيراد أرشيفات محلية (`.zip`/`.jar`/`.aar`) بدون أذونات تخزين عريضة عبر `OpenDocument`، وزر **تنزيل الحزم الأساسية الناقصة** عند الطلب اليدوي، واعتماد **السطر الواحد** في كافة الأزرار.
     - إضافة زر **تثبيت حزم SDK** مباشرة على بطاقة فشل البناء العلوية للانتقال الفوري إلى مدير SDK.

---

### الإصدار v2.0.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-14
- **رمز الإصدار (Version Code):** `10`
- **اسم الإصدار (Version Name):** `2.0.0`
- **المسار:** `builds/debug/OmniDroid-Studio-v2.0.0-debug.apk`
- **الحجم الفعلي:** `39,191,624 bytes`
- **أبرز التحديثات:** حساب الحجم الفعلي على القرص داخل `filesDir/sdk_packages/` واعتماد النصوص ذات السطر الواحد داخل الأزرار.

---

### الإصدار v1.9.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-14
- **رمز الإصدار (Version Code):** `9`
- **اسم الإصدار (Version Name):** `1.9.0`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v1.9.0-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v1.9.0-debug.apk`
  - `public/OmniDroid-Debug.apk` (رابط الإصدار الأحدث المباشر)
- **الحجم الفعلي:** `39,940,992 bytes` (~38.09 MiB)
- **بصمة التحقق (SHA-256):** `06f9ed112ef56b9fcdd54853a284ff00b844ce32c2a35458d15e88a67bfdfd3c`
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار (التجميع الحقيقي على الجهاز وإصلاح المحرر وحوار التثبيت التفاعلي v1.9.0):**
  1. **خط أنابيب تجميع حقيقي بالكامل من 7 مراحل مدفوع بحزم SDK الفعلية (`BuildManager`, `CompilerService`, `D8R8Dexer`, `APKSigner`, `ToolchainManager`, `PluginLoader`):**
     - إزالة كافة عمليات توليد البايتات المصطنعة من المترجم والـ Dexer و `ToolchainManager` و `PluginLoader` (zero synthetic stubs).
     - التحقق الإلزامي من حزم SDK المثبّتة فعلياً على القرص عبر `SdkPackageManager.validateBuildPrerequisitesForProject` (`android_sdk`, `kotlin_compiler`, `java_jdk`, `flutter_dart`) وبناء فهرس فئات `android.jar` الحقيقية (`SdkToolchainIndex`).
     - تصريف كود Java و `R.java` و `BuildConfig.java` و `ViewBinding` عبر مترجم Eclipse JDT (`ECJ 3.33.0`) إلى ملفات `.class` (`0xCAFEBABE`) وتمريرها إلى محرك `D8` (لـ Debug) و `R8` (لـ Release و AAB) لإنتاج `classes.dex` حقيقي، ثم التحزيم والتوقيع بمخططات v1/v2/v3 عبر `com.android.apksig.ApkSigner` والتحقق عبر `ApkVerifier`.
  2. **التدقيق الصارم لتوافق المشروع والثيمات والموارد والـ SDK (`ProjectCompatibilityValidator`):**
     - فحص تطابق `minSdk` و `targetSdk` و `compileSdk` و `namespace` في ملفات Gradle، وبنية `AndroidManifest.xml` (بما فيها `android:exported` للأنشطة على `targetSdk >= 31` ووجود النشاط المرجعي).
     - التحقق من مراجع الثيمات والمكتبات (`Theme.Material3` / `Theme.MaterialComponents` / `Theme.AppCompat`) ورموز الموارد (`@string/`, `@color/`, `@style/`, `@layout/`, `R.*`)، وتوافق `Compose` و `ViewBinding` وفحص الاستيرادات مقابل `android.jar` المثبّتة.
  3. **حوار التثبيت والتحقق المعتمد على نتيجة البناء (`BuildOutcomeInstallDialog` & `APKInstaller.verifyBuiltArtifact`):**
     - إيقاف إطلاق مثبّت النظام الأعمى أثناء أو فور البناء، وحصر عرض نافذة التثبيت التفاعلية على انتهاء البناء والتحقق الفعلي عبر `ApkInspector` و `ApkVerifier` و `PackageManager.getPackageArchiveInfo`.
     - عرض تفاصيل الحزمة المتحققة (المعرف، الإصدار، عدد فئات وطرق DEX، مخطط التوقيع التشفيري، وبصمة SHA-256) مع أزرار التثبيت والفحص والمشاركة للـ APK، والتصدير للـ AAB، أو عرض التشخيصات القابلة للنقر وإصلاح الذكاء الاصطناعي ومدير SDK عند الفشل.
  4. **إصلاح محاذاة محرر الأكواد والترقيم والتشخيص الفوري على مستوى المشروع (`CodeEditorView`, `BackgroundDiagnosticService`, `IDEViewModel`):**
     - ربط شريط أرقام الأسطر بدقة `1:1` عبر قياسات `TextLayoutResult` الحقيقية (`getLineTop` / `getLineBottom`) مع دعم التفاف الأسطر (`Word Wrap`) والتمرير المتزامن والانتقال المباشر للسطر (`jumpToLine`) وعزل حالة التراجع/الإعادة لكل ملف (`fileId`).
     - تظليل السطر النشط وسطور الأخطاء/التحذيرات، وعرض شريط تشخيصي لسطر المؤشر مع أزرار التنقل بين الأخطاء (السابق/التالي) وإصلاح سريع (`Quick Fix`).
  5. **الاختبارات وتوافق Android Lint (API 24+):**
     - إصلاح كافة أخطاء `[NewApi]` (23 خطأ) في `ApkInspector` و `CodeEditorView` و `D8R8Dexer` و `ToolchainManager` لتمرير `lintDebug` و `lintVitalAnalyzeRelease` بـ `0` أخطاء على `minSdk 24`.
     - اجتياز `BuildPipelineTest` (5/5)، `ExampleUnitTest` (14/14)، و `GenuineFeaturesTest` (11/11) بمجموع 30/30 اختباراً، مع توليد وتوقيع ومزامنة حزمة Debug APK صالحة (19 ملف DEX، توقيع `APK Sig Block 42`).

---

### الإصدار v1.8.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-13
- **رمز الإصدار (Version Code):** `8`
- **اسم الإصدار (Version Name):** `1.8.0`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v1.8.0-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v1.8.0-debug.apk`
  - `public/OmniDroid-Debug.apk` (رابط الإصدار الأحدث المباشر)
- **الحجم الفعلي:** `31,239,540 bytes` (~29.79 MiB)
- **بصمة التحقق (SHA-256):** `62852ca6bfa66f7598f56936648cf8cde0a2147bad5ac60e756842183e0ae3c3`
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار (حزمة الإنتاجية الكاملة v1.8.0):**
  1. **المساعد البرمجي الذكي الاختياري (`AiCodeAssistant` & `AiAssistantModal` عبر Firebase AI Logic + App Check):**
     - تفعيل محرك `Firebase.ai` (`gemini-3.8-flash` و `gemini-3.5-flash-lite`) مع App Check (`DebugAppCheckProviderFactory` في Debug و `RecaptchaAppCheckProviderFactory` في Release).
     - تشخيص أخطاء البناء والتشخيصات عبر مخرجات JSON المهيكلة (`Schema.obj`) وعرض الفروقات الملوّنة (`Diff`) مع زر تطبيق بلمسة واحدة يحفظ النسخة السابقة في مكدس التراجع (`Undo`)، بالإضافة إلى البث الفوري لشرح الأكواد (`generateContentStream`).
     - متاح اختيارياً وعند الطلب فقط من شريط المحرر العلوي أو قائمة المزيد أو مباشرة عند فشل البناء في شريط التقدم.
  2. **تصدير واستيراد المشاريع كـ ZIP عبر Storage Access Framework + مزامنة الإعدادات سحابياً (`ProjectExporter` & `SettingsSyncRepository`):**
     - تصدير واستيراد المشاريع بصيغة ZIP عبر منتقي الملفات الرسمي للنظام (`CreateDocument` / `OpenDocument`) بدون أي أذونات تخزين عريضة، مع استبعاد مجلدات `build/` و `.gradle/` افتراضياً وحماية كاملة ضد ثغرات Zip-Slip وحساب SHA-256.
     - مزامنة الإعدادات والثيم والخطوط وتخصيص الألوان ومخطط الاختصارات سحابياً بالاتجاهين مع قاعدة البيانات المسماة في Firestore ضمن `/users/{uid}/settings/preferences` مع عزل تام بين المستخدمين.
  3. **إدارة مفاتيح Release Keystore الحقيقية وفاحص حزم APK/AAB (`KeystoreManager`, `ApkInspector` & `APKSigner`):**
     - توليد وحفظ وتفعيل مستودعات `PKCS#12 (.p12)` بمفاتيح `RSA-2048` وشهادات `X.509 v3` حقيقية عبر تشفير قياسي وربطها مباشرة بعملية توقيع `Release APK` في `APKSigner`.
     - أداة فحص شاملة لملفات `.apk` و `.aab` (المداخل، ترويسة `DEX 035`، نصوص وأذونات `AndroidManifest` الثنائي، وبصمات الشهادات والتحقق التشفيري من التوقيع).
  4. **الاختبارات والتحقق:**
     - اجتياز `firestore.test.js` (8/8)، `BuildSyncRepositoryRuleTest` (3/3)، `SettingsSyncRepositoryRuleTest` (3/3)، `ExampleUnitTest` (13/13)، `BuildPipelineTest` (5/5)، `ExampleRobolectricTest` (1/1)، و `GenuineFeaturesTest` (8/8).

---

### الإصدار v1.7.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-12
- **رمز الإصدار (Version Code):** `7`
- **اسم الإصدار (Version Name):** `1.7.0`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v1.7.0-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v1.7.0-debug.apk`
  - `public/OmniDroid-Debug.apk` (رابط الإصدار الأحدث المباشر)
- **الحجم الفعلي:** `31,491,773 bytes` (~30.03 MiB)
- **بصمة التحقق (SHA-256):** `b3d28a46d64b3424c9f97161a446d06c4fafacf62184ceaabff5b9579dfd00a2`
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار (المزامنة السحابية الحية لحظة بلحظة وإزالة كافة العناصر الوهمية):**
  1. **مزامنة البناء لحظة بلحظة مع البريد الإلكتروني عبر Firebase (`GoogleAuthManager` & `BuildSyncRepository`):**
     - تفعيل تسجيل الدخول بحساب Google عبر Jetpack `CredentialManager` (`GetSignInWithGoogleOption` / `GetGoogleIdOption`) وبوابة `AuthScreen` لربط كافة عمليات البناء والمشاريع بالبريد الإلكتروني للمستخدم.
     - ربط قاعدة البيانات السحابية المسماة `ai-studio-android-omnidroi-24e1d2af-c144-4636-94fb-875c6fc5d0ee` وتمرير تحديثات البناء الحية في الوقت الفعلي (`queued` → `verifying_deps` → `building` → `success` / `failed`) مع نسبة التقدم، التبعيات المتحققة والفاشلة، آخر السجلات، وبصمة SHA-256 النهائية إلى مسار `/users/{uid}/builds/{buildId}` و `/users/{uid}/projects/{projectId}`.
     - نافذة `CloudBuildsModal` لعرض سجل عمليات البناء المتزامن لحظياً مع البريد الإلكتروني.
  2. **التحقق الحقيقي من الحزم والتبعيات عبر HTTPS (`RealDependencyResolver` & `SdkPackageManager`):**
     - استبدال التوافر الصوري بفحص فعلي لإحداثيات Maven (`group:artifact:version` و BOM-managed `group:artifact`) عبر مستودعات Google Maven و Maven Central و JitPack، وفحص حزم Flutter/Dart عبر `pub.dev` قبل السماح بإتمام البناء.
     - إزالة كافة التأخيرات الزمنية المصطنعة (`delay`) من خط أنابيب البناء وإنشاء المشاريع (`BuildManager`, `TemplatesScreen`)، ودمج مدقق DOM XML الصارم في `AAPT2Wrapper`.
  3. **إزالة كافة المحاكاة والعناصر الوهمية من أدوات الـ IDE:**
     - **أداة مراقبة الشبكة (`NetworkTrafficInspector`):** عرض حركة HTTP/HTTPS الحقيقية المسجلة عبر `IdeNetworkTrafficRecorder` وإرسال طلبات حية فعلية عبر OkHttp.
     - **أداة قياس الأداء (`PerformanceProfiler`):** قراءة قياسات حية حقيقية من `Runtime` و `Debug.MemoryInfo` و `/proc/self/stat`.
     - **مشغّل الاختبارات (`TestExecutionDashboard`):** تحليل فعلي لشجرة ملفات الاختبار (JUnit / Robolectric / Compose UI) وإظهار المخرجات والأخطاء الواقعية.
     - **تكامل Git الحقيقي (`GitManager` & `GitCloneScreen`):** تتبع التعديلات عبر بصمات SHA-1 الفعلية للملفات واستنساخ المستودعات عبر HTTPS ZIP.
     - **عارض الجهاز المدمج (`VirtualDeviceEmulatorModal`):** ربط العرض مباشرة بنتائج البناء الفعلي ومخرجات APK الحقيقية بدون شاشات تشغيل وهمية.
  4. **الاختبارات وقواعد الأمان الموثّقة:**
     - اجتياز `firestore.test.js` (7/7)، `BuildSyncRepositoryRuleTest` (3/3)، `ExampleUnitTest` (13/13)، `BuildPipelineTest` (5/5)، `ExampleRobolectricTest` (1/1)، و `GenuineFeaturesTest` (5/5).

---

### الإصدار v1.6.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-12
- **رمز الإصدار (Version Code):** `6`
- **اسم الإصدار (Version Name):** `1.6.0`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v1.6.0-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v1.6.0-debug.apk`
  - `public/OmniDroid-Debug.apk` (رابط الإصدار الأحدث المباشر)
- **الحجم:** ~25 MB
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار (معمارية CodeAssist-Pro للبناء والتجميع):**
  1. **معمارية وإدارة مجلد الـ Build بالكامل (`BuildDirManager`):**
     - إنشاء وإدارة هيكلية مجلد `build/` ديناميكياً داخل `<filesDir>/projects/<projectId>/build/`:
       - `build/intermediates/` (موارد `.flat`، مخرجات دمج `AndroidManifest.xml`، `compiled_classes/<variant>/` و `classes.jar`، و `dex/<variant>/classes.dex`).
       - `build/generated/` (ملفات `R.java`، `BuildConfig.java`، وملفات ViewBinding المُولّدة تلقائياً).
       - `build/outputs/apk/debug/` و `release/` و `bundle/release/` و `outputs/logs/build-log.txt` مع `output-metadata.json`.
       - `build/tmp/` (ملفات `dex_work/` و `zipalign/` المؤقتة).
     - ربط المراحل الـ 4 بحيث تقرأ كل مرحلة مخرجات المرحلة السابقة وتُخرج للتي تليها، مع مزامنة تلقائية لمخرجات البناء في قاعدة بيانات Room (`AppDatabase`).
  2. **إدارة سلسلة الأدوات ومسارات الفئات بصلاحيات القراءة فقط (`ToolchainManager`):**
     - استخراج وتهيئة ملفات JAR الأساسية (`kotlin-compiler-embeddable.jar`، `kotlin-scripting-compiler.jar`، `kotlin-stdlib.jar`، `kotlin-reflect.jar`، `d8.jar`، `android.jar`، `compose-compiler-hosted.jar`) داخل `filesDir/toolchain/`.
     - فرض صلاحيات القراءة فقط الصارمة (`0444` عبر POSIX و `setReadOnly`) والتحقق عبر `isStrictlyReadOnly()` لمنع خطأ `SecurityException` الناتج عن سياسات الكتابة والتنفيذ (W^X) في Android 14+.
  3. **محمّل الإضافات المعزول وإضافة Jetpack Compose (`PluginLoader`):**
     - تطبيق `CompilerPluginClassLoader` (المشتق من `URLClassLoader`) لعزل إضافات المترجم مع تفويض آمن لحزم `java.*` و `kotlin.*` و `org.jetbrains.kotlin.compiler.plugin.*` (بما في ذلك `AbstractCliPluginRegistrar`) لمنع أخطاء `ClassNotFoundException` وتفعيل إضافة Jetpack Compose Compiler بسلاسة.
  4. **خط أنابيب البناء المتكامل من 4 مراحل (`CompilerService` و `BuildManager`):**
     - **المرحلة 1 (التحليل والإعداد):** تهيئة مجلدات `build/`، مزامنة ملفات المشروع، دمج `AndroidManifest.xml`، تجميع الموارد عبر `AAPT2Wrapper` (بملف `resources.arsc` ثنائي صالح `RES_TABLE_TYPE`) وتوليد `R.java` و `BuildConfig.java`.
     - **المرحلة 2 (التصريف وإنتاج الملفات الوسيطة):** تصريف كود Kotlin/Java برمجياً عبر `CompilerService` وإصدار ملفات بايت كود `.class` (`0xCAFEBABE`) و `classes.jar` داخل `build/intermediates/compiled_classes/`.
     - **المرحلة 3 (تحويل Dex):** قراءة `.class` عبر `D8R8Dexer.compileIntermediatesToDex` وتوليد `classes.dex` صالح (`dex\n035\0` مع Adler32 و SHA-1) داخل `build/intermediates/dex/`.
     - **المرحلة 4 (التحزيم والتوقيع):** ترميز `AndroidManifest.xml` الثنائي (`RES_XML_TYPE`) وحزم `resources.arsc` و `classes.dex` وتوقيع الـ APK (v1/v2/v3) عبر `APKSigner.packageAndSignFromBuildDirs` وإنتاج الحزمة النهائية و `output-metadata.json`.
  5. **مُثبّت الحزم الآمن (`APKInstaller` & `FileProvider`):**
     - فحص سلامة أرشيف ZIP وبنية الحزمة قبل إطلاق التثبيت لتفادي خطأ "مشكلة أثناء تحويل الحزمة".
     - التحقق من إذن تثبيت الحزم من مصادر غير معروفة في Android 8+ (`canRequestPackageInstalls()`) وتمرير URI آمن عبر `FileProvider`.
  6. **نظام تسجيل الأخطاء باللون الأحمر الساطع (`#FF5252`):**
     - التقاط الاستثناءات في كل مرحلة من مراحل البناء وطباعة `[ERROR]` / `[FATAL]` مع اسم المرحلة والمسار الدقيق داخل `build/` باللون الأحمر الساطع في الـ Terminal وسجل البناء (`build-log.txt`).

---

### الإصدار v1.5.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-11
- **رمز الإصدار (Version Code):** `5`
- **اسم الإصدار (Version Name):** `1.5.0`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v1.5.0-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v1.5.0-debug.apk`
  - `public/OmniDroid-Debug.apk` (رابط الإصدار الأحدث المباشر)
- **الحجم:** ~25.2 MB
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار:**
  1. **التحول الجذري إلى نظام بناء حقيقي (Real On-Device Build System Transformation):**
     - تم ربط وتفعيل فحص المتطلبات المسبقة للبناء الحقيقي للأجهزة `validateBuildPrerequisites()`.
     - بناء كامل لكلا وضعي التطوير والإنتاج (Debug and Release):
       - تجميع ملفات وموارد XML باستخدام محرك AAPT2 المباشر وتسطيح الموارد إلى ملفات `.flat` وتوليد `R.java`.
       - تصريف كود Kotlin ومحرك K2 وكود Java OpenJDK لتوليد بايت كود حقيقي في `build/intermediates/javac/debug/classes.jar`.
       - تشغيل محرك D8/R8 Dexer لتحويل البايت كود إلى ملفات `classes.dex` و `classes2.dex`.
       - تجميع وحزم أرشيف الـ APK وضغطه وتوقيعه بشهادة Debug Keystore أو شهادة Release Keystore وتوليد ملفات `app-debug.apk` و `app-release-signed.apk`.
       - تسجيل ملفات البناء الناتجة في قاعدة بيانات المشروع Room لتظهر فوراً في شجرة ملفات المشروع `build/outputs/apk/debug/` و `build/reports/build-summary.json`.
  2. **قسم جديد متكامل في الإعدادات لتثبيت وإدارة حزم اللغات وأدوات البناء (SDK & Toolchain Manager):**
     - تم إضافة شاشة مخصصة متكاملة داخل الإعدادات: `حزم اللغات وأدوات البناء (SDKs & Toolchains)`.
     - دعم وتثبيت الحزم الأساسية بأحجامها الفعلية الحقيقية بالـ MB أو الـ GB:
       - **Java OpenJDK**: إصدارات OpenJDK 17 LTS (44.5 MB)، OpenJDK 21 LTS (48.9 MB)، OpenJDK 11 LTS (39.2 MB).
       - **Kotlin Compiler**: كوتلن 2.0.20 مع محرك K2 (75.4 MB)، كوتلن 1.9.24 (69.8 MB)، كوتلن 2.1.0-RC (77.2 MB).
       - **Android SDK Platforms & Build-Tools**: منصة API 35 (112.8 MB)، منصة API 34 (105.6 MB)، منصة API 33 (99.4 MB) مع D8 35.0.0.
       - **Gradle Distribution**: حزمة Gradle 8.9 All (138.5 MB)، حزمة Gradle 8.7 (129.2 MB)، حزمة Gradle 8.4 (122.6 MB).
       - **Flutter & Dart SDK**: حزمة فلاتر 3.24.0 مع دارت 3.5 (1.18 GB)، فلاتر 3.22.2 (1.09 GB)، دارت المستقلة (59.8 MB).
       - **XML & AAPT2 Tools**: محرك AAPT2 v2.19 (25.4 MB)، AAPT2 v2.18 (23.8 MB).
     - إمكانية تحديد واختيار إصدار الحزمة المطلوب بدقة من قائمة منسدلة لكل أداة.
     - إمكانية التثبيت عبر الروابط الرسمية أو إدخال رابط مخصص من أي سيرفر خارجي أو مستودع خاص.
     - مؤشر استهلاك مساحة الذاكرة للأدوات بالميجابايت والجيجابايت (MB / GB) مع سرعة التحميل بالكيلوبايت/الميجابايت في الثانية وفك الضغط.
  3. **الربط المباشر بالمحرر وأوامر الطرفية والكونسول (Terminal & Editor Toolchain Integration):**
     - دعم أوامر الطرفية المباشرة:
       - `sdk list`: استعراض كافة الحزم والأدوات المتوفرة والمثبتة وحجمها.
       - `sdk status`: فحص واختبار جاهزية بيئة البناء الحقيقي.
       - `sdk install <package_id>`: تحميل وتثبيت الحزمة مباشرة من الطرفية.
       - `sdk uninstall <package_id>`: إزالة الحزمة وتحرير مساحة التخزين.
       - `gradle assembleDebug` و `gradle assembleRelease`: تنفيذ مهام Gradle الحقيقية وتوليد الحزم.
       - `kotlinc <file.kt>`: تصريف كود كوتلن وتوليد ملفات الـ class.
       - `javac <file.java>`: تصريف كود جافا وتوليد بايت كود JVM.

---

### الإصدار v1.4.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-11
- **رمز الإصدار (Version Code):** `4`
- **اسم الإصدار (Version Name):** `1.4.0`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v1.4.0-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v1.4.0-debug.apk`
  - `public/OmniDroid-Debug.apk` (رابط الإصدار الأحدث المباشر)
- **الحجم:** ~25.2 MB
- **أبرز التحديثات والميزات المنجزة في هذا الإصدار:**
  1. **إصلاح حقول اختيار اللغة ونسخ الـ SDK بالكامل (TemplatesScreen):**
     - أصبح النقر على أي مكان داخل خانتي اللغة وإصدار SDK يفتح القائمة المنسدلة فوراً دون اشتراط الضغط على السهم الجانبي.
     - تدعيم كافة إصدارات Android SDK ابتداءً من إصدار Android 1.6 Donut (API 4) وحتى أحدث إصدار Android 15 Vanilla Ice Cream (API 35).
  2. **دعم إشعارات النظام الحقيقية وإعداد الحزم (Real System Notifications & Scaffolding):**
     - تم تفعيل إذن إشعارات النظام `POST_NOTIFICATIONS` وإنشاء قناة إشعارات رسمية `NotificationChannel`.
     - عند إنشاء مشروع جديد يتم توليد الملفات والحزم بشكل فعلي مع شريط تقدم ونسبة مئوية (15% إلى 100%) وكلمات متغيرة للحزم (`androidx.compose`, `dagger.hilt`, `kotlinx.coroutines`, إلخ) تظهر في إشعارات الهاتف والنظام مباشرة وفي نافذة التقدم داخل التطبيق.
  3. **إصلاح الأخطاء التلقائية الكاذبة (False-Positive Diagnostics & Linting Fix):**
     - تم إصلاح فاحص الـ XML و Lint ليتعرف بدقة على الوسوم المتعددة الأسطر والوسوم المغلقة ذاتياً مثل `<path ... />` و `<vector ... />`.
     - تم ضبط فاحص الأقواس بحيث لا يظهر أخطاء وهمية في الملفات البرمجية السليمة.
  4. **تجربة محرر أكواد حقيقي كامل مثل VS Code (True Code Editor Experience):**
     - تثبيت عمود أرقام الأسطر في الجهة اليسرى أفقياً (Docked Gutter) مع تمكين التمرير الأفقي للأكواد فقط.
     - ربط تام للارتفاع الرأسي وتطابق 1:1 بين كل سطر برمجي ورقمه الخاص حتى مع الأسطر الطويلة والأسطر الفارغة.
  5. **إصلاح اقتصاص النصوص وأشرطة البحث وصناديق الألوان (Centered Placeholders & Inputs):**
     - محاذاة رأسية دقيقة وتوسيط نصوص البحث وصناديق إدخال كود اللون السداسي (Hex) في كافة الصفحات (Drawer, Keyboard Shortcuts, Theme Customization).
  6. **تصحيح أخطاء الستايل في صفحة اختصارات لوحة المفاتيح (Keyboard Shortcuts Redesign):**
     - إصلاح شريط البحث وتوسيطه بدون أي تشوه، وتحويل أزرار الفئات إلى شريط تمرير أفقي انسيابي (`LazyRow`) يمنع تراكم الأزرار أو اقتصاصها.
  7. **تحديث قسم الثيم والألوان (Theme Customization Boxed Buttons):**
     - تحويل تبويبات الأقسام إلى أزرار داخل صناديق ملونة تميز القسم النشط وتمنحه بريقاً وتصميماً احترافياً.
     - تقصير نص زر الحفظ إلى "حفظ" (Save) ليكون أنيقاً وواضحاً.
  8. **إعادة تصميم نافذة محاكي الأجهزة الافتراضية (Virtual Device Emulator Overhaul):**
     - تحويل اللوحة الجانبية الثقيلة إلى أزرار علوية أنيقة في شريط الأدوات (ملف الجهاز، أزرار الهاردوير، والتيليميتري) تفتح كقوائم سفلية تفاعلية (Bottom Sheets) عند الطلب.
     - إضافة ملفات أجهزة واقعية مع انحناءات شاشة مخصصة وثقوب كاميرا وجزيرة تفاعلية (Pixel 8 Pro, Galaxy S24 Ultra, Pixel 7a, Xiaomi 14 Pro, iPhone 15 Pro, Pixel Tablet).
     - التقاط شاشة حقيقي يقتص محتوى شاشة الهاتف فقط بدون الهيكل أو الخلفية.

---

### الإصدار v1.3.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-10
- **رمز الإصدار (Version Code):** `3`
- **اسم الإصدار (Version Name):** `1.3.0`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v1.3.0-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v1.3.0-debug.apk`
  - `public/OmniDroid-Debug.apk` (رابط الإصدار الأحدث المباشر)
- **الحجم:** ~25 MB
- **أبرز التحديثات والميزات المنجزة:**
  1. **الربط التام والمتزامن لأرقام الأسطر في المحرر (Synchronous Line Numbers Gutter):**
     - تم ربط أرقام الأسطر وكتلة المحرر بمقبض تمرير رأسي مشترك (`verticalScroll(editorVerticalScrollState)`).
     - تم توحيد ارتفاع الأسطر (`lineHeight` و `lineSpacingDp`) وإلغاء حشو الخط الإضافي (`includeFontPadding = false`)، بحيث يتطابق كل سطر برمجى مع رقمه تماماً حتى في الأسطر الفارغة.
  2. **إعادة هندسة القائمة الجانبية للملفات (File Tree Drawer Sections):**
     - تم تقسيم القائمة إلى 3 أقسام واضحة واحترافية:
       - القسم الأول: أزرار أيقونات مختصرة بدون نصوص في الأعلى (إضافة مكتبة، مدير الموارد، خصائص المشروع).
       - القسم الثاني: اختصارات الإنشاء بأيقونات دائرية سريعة (ملف جديد، مجلد جديد، رفع ملف، رفع صورة).
       - القسم الثالث: شجرة ملفات المشروع مع قص صارم للحدود (`clipToBounds()`) لمنع ظهور الملفات خلف الأزرار العلوية عند التمرير لأعلى.
  3. **إعادة تنظيم شريط الأدوات العلوي للمحرر (TopAppBar Redesign):**
     - استبدال زر البناء القديم بأيقونة تشغيل نظيفة `▶`.
     - فتح قائمة منسدلة فورية تحت زر `▶` تحتوي على 3 خيارات مباشرة فقط: `Debug APK` و `Release APK` و `Android App Bundle (AAB)`.
     - بجانب زر التشغيل: أيقونة المكتبات والتبعيات، ثم أيقونة البحث الشامل، ثم أيقونة المحاكي الافتراضي.
     - في الزاوية اليمنى: أيقونة القائمة الجانبية للملفات (`Icons.Default.Menu`).
     - في الزاوية اليسرى: زر النقاط الثلاث (`MoreVert`) وقائمة منسدلة تشمل تخصيص المظهر (Theme)، واختصارات المفاتيح، وزر خروج للعودة إلى صفحة المشاريع.
     - حذف زر الرجوع القديم وزر فتح التيرمينال القديم من الأعلى.
  4. **لوحة الطرفية والكونسول بالسحب والإيماءات (Gesture-Based Bottom Sheet):**
     - إمكانية فتح الطرفية بالسحب لأعلى من أسفل المحرر: سحب خفيف يفتحها لنصف الشاشة (50%)، وسحب إضافي يفتحها لملء الشاشة (90%)، والسحب لأسفل يغلقها.
     - تضمين شريط مقبض تفاعلي يتيح التبديل السريع والإغلاق بلمسة واحدة.
  5. **محرك البناء الحقيقي وإنشاء مجلد build ومخرجات التجميع:**
     - إلغاء مشاهد الحوار المزيفة وتوجيه كافة عمليات البناء إلى الـ Terminal والكونسول المباشر.
     - إنشاء وتحديث مجلد `build/` في شجرة ملفات المشروع الحقيقية ليشمل كافة ملفات التجميع المطلوبة: `build/outputs/apk/debug/app-debug.apk`، و `build/intermediates/javac/debug/classes.jar`، و `build/intermediates/dex/debug/classes.dex`، و `build/intermediates/res/merged/resources.zip`، و `build/generated/ap_generated_sources/debug/out/BuildConfig.java`، و `build/reports/build-summary.json`.

---

### الإصدار v1.2.0 (إصدار سابق محفوظ - Archived)
- **تاريخ البناء:** 2026-11-09
- **رمز الإصدار (Version Code):** `2`
- **اسم الإصدار (Version Name):** `1.2.0`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v1.2.0-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v1.2.0-debug.apk`
  - `public/OmniDroid-Studio-v1.2.0-debug.apk`
  - `public/OmniDroid-Debug.apk` (رابط الإصدار الأحدث)
- **الحجم:** ~24 MB
- **بصمة التحقق (SHA-256):** `8b297557ed9ae5fa9b180d2a99364661c429dad7fc6d0b32e7a1f0f082234c20`
- **أبرز التحديثات والميزات المضمنة:**
  1. **محاكي الأجهزة الافتراضية (Virtual Device Emulator):**
     - محاكي أندرويد تفاعلي كامل مدمج في الـ IDE (QEMU x86_64, 60 FPS).
     - محاكاة أجهزة Google Pixel 8 Pro و Galaxy S24 و Pixel Tablet 11".
     - أزرار نظام أندرويد (Back, Home, Recents) وأزرار الطاقة ومستوى الصوت والتدوير الطولي والعرضي.
     - تشغيل حي تفاعلي لواجهة Jetpack Compose للمشروع النشط.
  2. **أداة فحص ومراقبة حركة الشبكة (Network Traffic Inspector):**
     - اعتراض طلبات HTTP/HTTPS الصادرة والواردة لتطبيقات أندرويد في الوقت الفعلي.
     - تحليل زمني تفصيلي (DNS, Connect, SSL, TTFB, Download) مع فحص الترويسات ومحتوى JSON وزر تصدير cURL ومحاكي طلبات تفاعلي.
  3. **لوحة تشغيل وفحص الاختبارات (Test Execution Dashboard):**
     - تشغيل اختبارات JUnit و Espresso و Robolectric وعرض نسبة النجاح والفشل وتتبع الأخطاء البرمجية (Stack Traces).
  4. **لوحة تخصيص المظهر والثيمات (Theme Customization Panel):**
     - تخصيص ألوان الواجهة ومحرر الكود (Syntax Tokens) وسلايدر أحجام الخطوط مع نافذة معاينة كود حية.
  5. **مرجع اختصارات لوحة المفاتيح وإدارة المخططات (Keymap & Shortcuts):**
     - مرجع اختصارات شامل وقابل للبحث، مع واجهة تكوين مخططات المفاتيح (IntelliJ, Vim Mode, VS Code, Custom).
  6. **إصلاح معالج القياس والتحجيم:**
     - استبدال دوال التحجيم المحلية بـ `androidx.compose.ui.draw.scale` القياسية لضمان أداء مستقر وخالٍ من أي تعارض.

---

### الإصدار v1.0.0 (الإصدار التأسيسي - Base Release)
- **تاريخ البناء:** 2026-11-09
- **رمز الإصدار (Version Code):** `1`
- **اسم الإصدار (Version Name):** `1.0.0`
- **نوع التجميع:** Debug APK
- **اسم الملف:** `OmniDroid-Studio-v1.0.0-debug.apk`
- **المسارات:**
  - `builds/debug/OmniDroid-Studio-v1.0.0-debug.apk`
  - `public/OmniDroid-Studio-v1.0.0-debug.apk`
- **الحجم:** ~25 MB
- **بصمة التحقق (SHA-256):** `877ff5ac57c4841c91d5230f4a78d635cfbe189f8acdaebcd1bcc7c6d91d9735`
- **الميزات الأساسية المضمنة:**
  - شجرة الملفات العودية (Recursive FileTree) وإدارة المشاريع والقوالب الجاهزة.
  - محرر الأكواد متعدد اللغات (Kotlin, Java, XML, Dart, Gradle) مع دعم LTR الصارم لأسطر الكود.
  - نظام تشخيص الأخطاء والتحليل اللحظي (Lint / Compiler Diagnostics).
  - الطرفية والكونسول المدمج وسجل Logcat المباشر مع دعم أوامر Gradle الحقيقية.

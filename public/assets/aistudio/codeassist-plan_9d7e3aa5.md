# خطة إصلاح وتطوير المحرر

التاريخ: 2026-11-06
المرجع: https://github.com/Wadamzmail/CodeAssist-Pro (فورك من CodeAssist الرسمي، مبني على javac APIs)

هذا الملف يشرح ما يجب عمله بالترتيب. النسخة المفصلة والجرد الكامل لملفات كل قالب في `codeassist-plan.json`.

> ملاحظة: قرأت كود المستودع فعلاً. أما كود تطبيقك فلم أره، وما قلته عنه مأخوذ من لقطات الشاشة. ما هو مكتوب كسبب «مرجّح» يحتاج تأكيداً عند فتح الكود. ورخصة المستودع GPL-3.0، فأي كود تنقله منه يحمل الرخصة نفسها.

## ما تُظهره اللقطات

- الشيفرة معكوسة (الفاصلة المنقوطة في أول السطر، و`}` قبل `public class`). هذا BiDi بسبب اتجاه RTL موروث.
- المحرر يفتح `MainActivity.java` بمحتوى تجريبي (عدّاد ضغطات) داخل مشروع AdmobBanner، بينما قالب Admob الحقيقي فيه `GoogleMobileAdsConsentManager`. الملف المعروض إذن ثابت داخل التطبيق وليس من القالب.
- الشجرة نفسها فيها `MainActivity.kt` داخل `com/art`. الملفات تُنشأ بـ Kotlin صحيحاً، والمحرر يعرض ملفاً آخر.
- بنية `.idea` و`build/bin/res/compiled` و`build/gen` و`build/injected` و`build/libraries` مطابقة لما يولّده المستودع، فجزء من خط البناء يعمل.
- الدرج فيه أصلاً «إضافة مكتبة جديدة» و«خصائص المشروع».

## كيف يعمل المرجع

**القوالب.** ملف واحد `app/src/main/assets/templates.zip`، يُفك عند أول تشغيل (مع مقارنة MD5). داخله لكل قالب: `icon.png` و`info.json` ومجلد `java/` ومجلد `kotlin/`، وكل مجلد مشروع Gradle كامل. الـ info.json فيه: `name` و`minSdk` و`supportsJava` و`supportsKotlin`.

**الإنشاء** (`WizardFragment.createProject`): يُنسخ مجلد اللغة المختارة بكامله إلى جذر المشروع، ثم يُنقل `app/src/main/java/$packagename` إلى مجلد الحزمة الفعلي، ثم تُستبدل `$packagename` و`$appname` و`${targetSdkVersion}` و`${minSdkVersion}` في ملفات gradle وjava وkt وxml.

**المكتبات.** مجلد `app/libs` لملفات jar وaar. و`CheckLibrariesTask` يقرأ build.gradle ويكتب `.idea/<المشروع>_<scope>_libraries.json` لكل نطاق، وملف `_compiler_settings.json` فيه إعدادات java وkotlin وdex، وملف `repositories.json`. ملفات aar تُفك إلى `build/libraries/implementation_libs/<hash>/`.

**البناء** (`AndroidAppBuilder`)، بالترتيب:
Clean، تنسيق Kotlin وJava، CheckLibraries، AssembleLibrary، ManifestMerge، BuildConfig، Firebase، InjectLogger (debug)، Crashlytics، **Aapt2**، ViewBinding، **MergeSymbols** (يولّد R.java)، **KotlinCompiler**، **JavaTask**، **R8 أو D8**، **Package** (`generated.apk`)، ZipAlign (اختياري → `aligned.apk`)، **Sign** (→ `signed.apk`، بمفتاح اختبار من assets).

**المحرر.** Rosemoe مع `CodeEditorFragment` و`CodeEditorView`. الـ layouts المهمة تضع `android:layoutDirection="ltr"` صراحة. إجراءات الملفات في `ui/file/action` (إنشاء ملف ومجلد وحذف واستيراد وإنشاء كلاسات)، والشجرة في `TreeFileManagerFragment`.

**الإكمال والأخطاء.** `completion-api` ومزوّد لكل لغة (java وkotlin وxml وgradle). الأخطاء تمر عبر `ILogger` و`DiagnosticWrapper` ثم تظهر في المحرر والكونسول (`AppLogFragment`). البناء يعمل في خدمة `CompilerService` بإشعار تقدّم.

## القوالب الموجودة وعدد ملفات كل واحد

- **Admob Banner**: java (34 ملف)، kotlin (34 ملف)
- **Android Game**: java (31 ملف)، kotlin (31 ملف)
- **Android Library**: java (15 ملف)، kotlin (15 ملف)
- **Androidx Activity**: java (33 ملف)، kotlin (33 ملف)
- **Empty Activity**: java (32 ملف)، kotlin (32 ملف)
- **Java Application**: java (9 ملف)، kotlin (9 ملف)
- **Java Library**: java (9 ملف)، kotlin (9 ملف)
- **Jetpack Compose**: kotlin (34 ملف)
- **Libgdx 2D Game**: java (54 ملف)
- **Splash Screen**: java (35 ملف)، kotlin (35 ملف)
- **ViewBinding**: java (33 ملف)، kotlin (33 ملف)

التفاصيل (ملفات gradle، المصادر، الموارد، المكتبات) لكل قالب ولغة في `templates_inventory` داخل ملف JSON. ملاحظتان: Jetpack Compose بـ Kotlin فقط ويحتوي `app/build/plugins` (ملف jar للمترجم وargs.txt)، وLibgdx 2D Game بـ Java فقط ويحتوي ١١ ملف jar/aar في `app/libs`.

## ما يجب عمله (بالترتيب)

### ١. الإنشاء من القوالب المدمجة
- ضع القوالب في assets بنفس تنسيق `templates.zip` (أسهل شيء نسخه كما هو).
- عند الإنشاء انسخ مجلد اللغة كاملاً، وانقل مجلد `$packagename`، واستبدل الـ placeholders في النصوص فقط، ولا تلمس الملفات الثنائية (webp، jar، aar).
- لا تنشئ أي ملف من نص ثابت في الكود. وبعد الإنشاء افتح أول ملف مصدر حقيقي واعرض الشجرة.
- **تم عندما:** عدد ملفات كل مشروع منشأ يطابق الجرد، ولا يبقى `$packagename` في أي ملف.

### ٢. قالب Kotlin يخرج java
- مرّر اللغة المختارة إلى دالة الإنشاء فعلاً وسجّلها في الكونسول.
- املأ قائمة اللغات من `info.json`: Compose لا يعرض Java، وLibgdx لا يعرض Kotlin.
- بعد إنشاء مشروع Kotlin تأكد أنه لا يوجد `.java` في المصادر، والعكس.

### ٣. اتجاه الكود LTR
- `layoutDirection="ltr"` و`textDirection="ltr"` على جذر شاشة المحرر وعلى المحرر وشريط التبويبات وأرقام الأسطر.
- عطّل BiDi في المحرر إن توفر الخيار.
- بقية التطبيق تبقى عربية RTL. جرّب سطراً فيه تعليق عربي.

### ٤. القائمة الجانبية للملفات
- DrawerLayout فيه شجرة من جذر المشروع. ضغطة تفتح الملف، وضغطة مطوّلة تفتح: ملف جديد، مجلد جديد، إعادة تسمية، حذف (بتأكيد)، استيراد.
- قائمة «جديد» تتغير حسب المكان واللغة (Java Class أو Kotlin Class أو Layout XML أو ملف قيم).
- رفع الصور: تطبيق أندرويد → `res/drawable` أو `mipmap`، وLibgdx → `assets`، ومشاريع Java Application وLibrary لا يظهر فيها الخيار. تحقق من اسم الملف (حروف صغيرة وأرقام و_ فقط) وإلا فشل aapt2.
- اطوِ `build/` و`.idea/` افتراضياً، فهما يغطيان على ملفات المشروع في لقطاتك.

### ٥. إزالة زر +
احذف الزر ومستمعه فقط من شريط التبويبات. لم أتأكد أين هو في تطبيقك (قد يكون في `EditorContainerFragment` أو layout الشاشة الرئيسية). كود إنشاء الملفات يبقى لأن الشجرة تستعمله.

### ٦. المكتبات وملفات jar
- أي jar/aar في `app/libs` يدخل في الترجمة. جرّب بقالب Libgdx.
- عند إضافة مكتبة حدّث ملف `.idea/..._implementation_libraries.json` المناسب.
- مكتبات Maven تمر عبر `DependencyManager` و`repositories.json`، واعرض التنزيل في الكونسول.
- مرّر مسارات الـ jar لمحرك الإكمال حتى تظهر أصنافها في الاقتراحات.

### ٧. الأخطاء بالسطر والعمود
- كائن واحد لكل خطأ: النوع، الملف، السطر، العمود، الرسالة.
- خط متعرّج في المحرر، والشارة «No issues» تعرض العدد وتفتح القائمة، والضغط على خطأ ينقل المؤشر إليه.
- المصادر: javac وترجمة Kotlin وaapt2. وأخّر التحليل قليلاً بعد آخر حرف حتى لا يتجمد المحرر.

### ٨. الإكمال واقتراح الدوال
- مزوّد لكل لغة حسب الامتداد: Java وKotlin وXML وGradle.
- يحتاج مسار أصناف كاملاً: android.jar وrt.zip وlambda-stubs.zip ومكتبات المشروع.
- إكمال Kotlin في المستودع نفسه تجريبي وغير مستقر، فلا تعد المستخدم بأكثر مما يعمل.

### ٩. بناء APK فعلي
- نفّذ المهام بالترتيب أعلاه ولا تقفز عن واحدة، فكل مهمة تعتمد على مخرجات التي قبلها.
- كل مهمة تكتب اسمها وزمنها في الكونسول، والأخطاء بالملف والسطر.
- شغّل البناء في خدمة Foreground مع إشعار تقدّم وزر إلغاء.
- الكونسول في ورقة سفلية: مرشّحات، نسخ السجل، ضغط على الخطأ يفتح موضعه.
- aapt2 يعمل عبر JNI من `libaapt2.so`. ضمّ المعماريات الأربع (arm64-v8a وarmeabi-v7a وx86 وx86_64) في `jniLibs`.
- النتيجة `build/bin/signed.apk` مع زر تثبيت.

## الترتيب المقترح

١ ثم ٢ ثم ٤ ثم ٥ ثم ٣ ثم ٦ ثم ٩ ثم ٧ ثم ٨.
القوالب أولاً لأن كل ما بعدها (الشجرة والبناء والإكمال) يحتاج ملفات مشروع حقيقية.

## اختبار نهائي

لكل قالب ولغة: إنشاء المشروع، مطابقة عدد الملفات، فتح الملف الرئيسي بالصيغة الصحيحة، بناء APK، تثبيته وتشغيله. وحالات خاصة: Compose (Kotlin فقط وفيه `build/plugins`)، وLibgdx (Java فقط وفيه jar وaar)، وAndroid Library وJava Library (لا يخرج منهما APK).

package com.omnidroid.ide.templates

import androidx.lifecycle.ViewModel
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.ProjectType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PredefinedTemplate(
    val id: String,
    val title: String,
    val description: String,
    val type: ProjectType,
    val category: String,
    val iconType: String,
    val supportsJava: Boolean = true,
    val supportsKotlin: Boolean = true,
    val defaultLanguage: String = "Kotlin",
    val minSdk: Int = 24
)

class ProjectTemplatesViewModel : ViewModel() {

    val allTemplates: List<PredefinedTemplate> = listOf(
        PredefinedTemplate(
            id = "empty",
            title = "Empty Activity",
            description = "A barebones single-activity Android project with clean Gradle setup.",
            type = ProjectType.EMPTY_ACTIVITY,
            category = "Android",
            iconType = "empty",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "compose",
            title = "MVVM Compose",
            description = "Modern declarative UI with Jetpack Compose, Material 3, ViewModel & StateFlow.",
            type = ProjectType.COMPOSE,
            category = "Compose",
            iconType = "compose",
            supportsJava = false,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 24
        ),
        PredefinedTemplate(
            id = "bottom_nav",
            title = "Bottom Navigation App",
            description = "Interactive bottom tab bar switching between Home, Explore, and Profile pages.",
            type = ProjectType.BOTTOM_NAV,
            category = "Navigation",
            iconType = "bottom_nav",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "nav_drawer",
            title = "Navigation Drawer",
            description = "Sliding side navigation menu with toolbar toggle, scrim overlay, and multi-page switching.",
            type = ProjectType.NAV_DRAWER,
            category = "Navigation",
            iconType = "nav_drawer",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "tabs_pager",
            title = "Tabbed Dashboard",
            description = "Top segmented tab switcher for Overview, Analytics, and Activity feeds with live refresh.",
            type = ProjectType.TABS_PAGER,
            category = "Navigation",
            iconType = "tabs_pager",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "login_auth",
            title = "Login & Dashboard",
            description = "Authentication screen with email/password validation, guest demo mode, and dashboard handoff.",
            type = ProjectType.LOGIN_AUTH,
            category = "Android",
            iconType = "login_auth",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "settings_app",
            title = "Notes & Settings",
            description = "Interactive quick notes list paired with notification switches and auto-save checkboxes.",
            type = ProjectType.SETTINGS_APP,
            category = "Android",
            iconType = "settings_app",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "flutter",
            title = "Basic Flutter",
            description = "Cross-platform mobile application with Dart, pubspec.yaml and Flutter Runner.",
            type = ProjectType.FLUTTER,
            category = "Flutter",
            iconType = "flutter",
            supportsJava = false,
            supportsKotlin = false,
            defaultLanguage = "Dart",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "admob",
            title = "Admob Banner",
            description = "Monetized Android project with consent manager and interactive banner refresh slot.",
            type = ProjectType.ADMOB,
            category = "Android",
            iconType = "admob",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "androidx",
            title = "AndroidX Project",
            description = "Interactive Android application with header gradient card, input box, and action counter.",
            type = ProjectType.ANDROIDX,
            category = "Android",
            iconType = "androidx",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "viewbinding",
            title = "ViewBinding Project",
            description = "XML layout Android application using generated ActivityMainBinding type-safe views.",
            type = ProjectType.VIEW_BINDING,
            category = "Android",
            iconType = "viewbinding",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "splash",
            title = "Splash Screen",
            description = "Animated launch splash screen transitioning smoothly into an interactive Home screen.",
            type = ProjectType.SPLASH,
            category = "Android",
            iconType = "splash",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "game",
            title = "Android Game (SurfaceView)",
            description = "2D Canvas arcade mini-game loop with SurfaceView, player orb, and bouncing star target.",
            type = ProjectType.GAME,
            category = "Games",
            iconType = "game",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "libgdx",
            title = "Libgdx 2D Game",
            description = "Cross-platform Java OpenGL ES 2D game framework with Box2D & 4 architecture jniLibs.",
            type = ProjectType.LIBGDX,
            category = "Games",
            iconType = "libgdx",
            supportsJava = true,
            supportsKotlin = false,
            defaultLanguage = "Java",
            minSdk = 19
        ),
        PredefinedTemplate(
            id = "library",
            title = "Android Library",
            description = "Reusable Android AAR library project with com.android.library plugin.",
            type = ProjectType.LIBRARY,
            category = "Android",
            iconType = "library",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Kotlin",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "java_app",
            title = "Java Application",
            description = "Pure standalone Java JVM application with standard Gradle application plugin.",
            type = ProjectType.JAVA_APP,
            category = "Java",
            iconType = "java",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Java",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "java_lib",
            title = "Java Library",
            description = "Pure Java library module for reusable non-Android business logic.",
            type = ProjectType.JAVA_LIB,
            category = "Java",
            iconType = "java",
            supportsJava = true,
            supportsKotlin = true,
            defaultLanguage = "Java",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "rust_cli",
            title = "Rust CLI App",
            description = "Memory-safe Rust 2021 binary crate with Cargo.toml, error handling & unit tests.",
            type = ProjectType.RUST_CLI,
            category = "Rust",
            iconType = "rust_cli",
            supportsJava = false,
            supportsKotlin = false,
            defaultLanguage = "Rust",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "rust_lib",
            title = "Rust Library Crate",
            description = "Reusable Rust rlib/cdylib crate with custom error types & integration tests.",
            type = ProjectType.RUST_LIB,
            category = "Rust",
            iconType = "rust_lib",
            supportsJava = false,
            supportsKotlin = false,
            defaultLanguage = "Rust",
            minSdk = 21
        ),
        PredefinedTemplate(
            id = "rust_android",
            title = "Rust Android JNI",
            description = "Hybrid Android Kotlin UI paired with a Rust cdylib Cargo crate & FFI bridge.",
            type = ProjectType.RUST_ANDROID,
            category = "Rust",
            iconType = "rust_android",
            supportsJava = false,
            supportsKotlin = true,
            defaultLanguage = "Rust + Kotlin",
            minSdk = 24
        )
    )

    val categories: List<String> = listOf("All", "Rust", "Android", "Navigation", "Compose", "Flutter", "Games", "Java", "قوالبي المخصصة")

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedTemplate = MutableStateFlow<PredefinedTemplate?>(null)
    val selectedTemplate: StateFlow<PredefinedTemplate?> = _selectedTemplate.asStateFlow()

    private val _appName = MutableStateFlow("")
    val appName: StateFlow<String> = _appName.asStateFlow()

    private val _packageName = MutableStateFlow("")
    val packageName: StateFlow<String> = _packageName.asStateFlow()

    private val _language = MutableStateFlow("Kotlin")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _minSdk = MutableStateFlow(24)
    val minSdk: StateFlow<Int> = _minSdk.asStateFlow()

    fun selectCategory(category: String) {
        _selectedCategory.value = category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectTemplate(template: PredefinedTemplate?) {
        _selectedTemplate.value = template
        if (template != null) {
            val allowed = supportedLanguages(template)
            _language.value = if (template.defaultLanguage in allowed) template.defaultLanguage else allowed.first()
            _minSdk.value = template.minSdk
        }
    }

    fun setAppName(name: String) {
        _appName.value = name
    }

    fun setPackageName(pkg: String) {
        _packageName.value = pkg
    }

    fun setLanguage(lang: String) {
        _language.value = lang
    }

    fun setMinSdk(sdk: Int) {
        _minSdk.value = sdk
    }

    fun supportedLanguages(template: PredefinedTemplate?): List<String> = when {
        template == null -> listOf("Kotlin", "Java")
        template.type.isPureRust || template.defaultLanguage.equals("Rust", ignoreCase = true) -> listOf("Rust")
        template.type == ProjectType.RUST_ANDROID || template.defaultLanguage.equals("Rust + Kotlin", ignoreCase = true) -> listOf("Rust + Kotlin")
        template.id.equals("flutter", ignoreCase = true) || template.defaultLanguage.equals("Dart", ignoreCase = true) -> listOf("Dart")
        !template.supportsJava && template.supportsKotlin -> listOf("Kotlin")
        template.supportsJava && !template.supportsKotlin -> listOf("Java")
        else -> listOf("Kotlin", "Java")
    }

    fun getFilteredTemplates(): List<PredefinedTemplate> {
        val cat = _selectedCategory.value
        val q = _searchQuery.value.trim().lowercase()

        if (cat == "قوالبي المخصصة") {
            return _customTemplates.value.map { custom ->
                PredefinedTemplate(
                    id = custom.baseTemplateId,
                    title = custom.title,
                    description = custom.description,
                    type = custom.type,
                    category = "قوالبي المخصصة",
                    iconType = "compose",
                    supportsJava = false,
                    supportsKotlin = true,
                    defaultLanguage = custom.defaultLanguage,
                    minSdk = custom.minSdk
                )
            }.filter {
                q.isBlank() || it.title.lowercase().contains(q) || it.description.lowercase().contains(q)
            }
        }

        return allTemplates.filter { tpl ->
            val matchesCategory = (cat == "All") || (tpl.category.equals(cat, ignoreCase = true))
            val matchesSearch = q.isBlank() ||
                    tpl.title.lowercase().contains(q) ||
                    tpl.description.lowercase().contains(q) ||
                    tpl.id.lowercase().contains(q)
            matchesCategory && matchesSearch
        }
    }

    private val _customTemplates = MutableStateFlow<List<TemplateManager.CustomTemplate>>(TemplateManager.getCustomTemplates())
    val customTemplates: StateFlow<List<TemplateManager.CustomTemplate>> = _customTemplates.asStateFlow()

    fun saveCustomTemplate(
        title: String,
        description: String,
        type: ProjectType,
        baseTemplateId: String = "compose",
        language: String = "Kotlin",
        minSdk: Int = 24
    ) {
        val custom = TemplateManager.CustomTemplate(
            title = title.trim().ifBlank { "Custom Scaffold" },
            description = description.trim().ifBlank { "Customized project configuration" },
            type = type,
            baseTemplateId = baseTemplateId,
            defaultLanguage = language,
            minSdk = minSdk
        )
        TemplateManager.saveCustomTemplate(custom)
        _customTemplates.value = TemplateManager.getCustomTemplates()
    }

    fun deleteCustomTemplate(id: String) {
        TemplateManager.deleteCustomTemplate(id)
        _customTemplates.value = TemplateManager.getCustomTemplates()
    }

    fun bootstrapProject(
        templateId: String? = _selectedTemplate.value?.id
    ): Pair<IdeProject, List<IdeFile>> {
        val tplId = templateId ?: _selectedTemplate.value?.id ?: "empty"
        return TemplateManager.createProject(
            name = _appName.value.trim().ifBlank { "MyApplication" },
            packageName = _packageName.value.trim().ifBlank { "com.example.app" },
            templateId = tplId,
            language = _language.value,
            minSdk = _minSdk.value
        )
    }

    companion object {
        private val RESERVED_KEYWORDS = setOf(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char",
            "class", "const", "continue", "default", "do", "double", "else", "enum",
            "extends", "final", "finally", "float", "for", "goto", "if", "implements",
            "import", "instanceof", "int", "interface", "long", "native", "new", "null",
            "package", "private", "protected", "public", "return", "short", "static",
            "strictfp", "super", "switch", "synchronized", "this", "throw", "throws",
            "transient", "true", "false", "try", "void", "volatile", "while",
            "fun", "val", "var", "object", "when", "is", "in", "as", "typealias"
        )

        fun validateAppName(name: String): String? {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) return "يرجى إدخال اسم التطبيق يدوياً"
            if (trimmed.length < 2) return "اسم التطبيق قصير جداً (حرفان على الأقل)"
            if (trimmed.length > 30) return "اسم التطبيق يجب ألا يتجاوز 30 حرفاً"
            if (!trimmed.any { it.isLetterOrDigit() }) return "اسم التطبيق يجب أن يحتوي على حروف أو أرقام صالحة"
            return null
        }

        fun validatePackageName(pkg: String): String? {
            val trimmed = pkg.trim()
            if (trimmed.isEmpty()) return "يرجى إدخال معرف التطبيق (مثل com.company.app)"
            if (trimmed.contains(" ")) return "معرف التطبيق لا يمكن أن يحتوي على مسافات"
            if (trimmed.startsWith(".") || trimmed.endsWith(".") || trimmed.contains("..")) {
                return "تنسيق معرف التطبيق غير صالح (تحقق من النقاط)"
            }
            val segments = trimmed.split('.')
            if (segments.size < 2) {
                return "يجب أن يتكون المعرف من جزأين على الأقل (مثال: com.example.app)"
            }
            for (seg in segments) {
                if (seg.isEmpty()) return "تنسيق معرف التطبيق غير صالح"
                if (!(seg[0] in 'a'..'z' || seg[0] == '_')) {
                    return "كل جزء يجب أن يبدأ بحرف إنجليزي صغير (مثل com.app)"
                }
                if (!seg.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }) {
                    return "يسمح فقط بالأحرف الصغيرة والأرقام والشرطة السفلية (_)"
                }
                if (seg in RESERVED_KEYWORDS) {
                    return "الكلمة '$seg' محجوزة برمجياً ولا تصلح كجزء من المعرف"
                }
            }
            return null
        }
    }
}

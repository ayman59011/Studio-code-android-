package com.omnidroid.ide.ai

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SkillIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

object SkillIconCatalog {
    val ICONS: List<SkillIconOption> = listOf(
        SkillIconOption("code", "Code", Icons.Default.Code),
        SkillIconOption("coffee", "Java", Icons.Default.LocalCafe),
        SkillIconOption("android", "Android", Icons.Default.Android),
        SkillIconOption("flutter", "Flutter", Icons.Default.FlutterDash),
        SkillIconOption("layers", "Material", Icons.Default.Layers),
        SkillIconOption("palette", "Theme", Icons.Default.Palette),
        SkillIconOption("build", "Build", Icons.Default.Build),
        SkillIconOption("terminal", "Terminal", Icons.Default.Terminal),
        SkillIconOption("bug_report", "Debug", Icons.Default.BugReport),
        SkillIconOption("auto_awesome", "AI", Icons.Default.AutoAwesome),
        SkillIconOption("memory", "CPU", Icons.Default.Memory),
        SkillIconOption("storage", "Storage", Icons.Default.Storage),
        SkillIconOption("cloud", "Cloud", Icons.Default.Cloud),
        SkillIconOption("security", "Security", Icons.Default.Security),
        SkillIconOption("speed", "Speed", Icons.Default.Speed),
        SkillIconOption("widgets", "Libraries", Icons.Default.Widgets),
        SkillIconOption("extension", "Plugin", Icons.Default.Extension),
        SkillIconOption("architecture", "Architecture", Icons.Default.AccountTree),
        SkillIconOption("psychology", "Logic", Icons.Default.Psychology),
        SkillIconOption("science", "Testing", Icons.Default.Science),
        SkillIconOption("rocket", "Release", Icons.Default.RocketLaunch),
        SkillIconOption("tune", "Config", Icons.Default.Tune),
        SkillIconOption("folder", "Files", Icons.Default.Folder),
        SkillIconOption("inventory", "Packages", Icons.Default.Inventory2),
        SkillIconOption("api", "API", Icons.Default.Api),
        SkillIconOption("school", "Docs", Icons.Default.School),
        SkillIconOption("shield", "Guard", Icons.Default.Shield),
        SkillIconOption("brush", "UI Design", Icons.Default.Brush),
        SkillIconOption("data_object", "JSON/Data", Icons.Default.DataObject),
        SkillIconOption("bolt", "Fast", Icons.Default.Bolt)
    )

    fun resolve(key: String): ImageVector =
        ICONS.find { it.key.equals(key, ignoreCase = true) }?.icon ?: Icons.Default.AutoAwesome
}

data class AiSkill(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String,
    val instructions: String,
    val iconKey: String = "auto_awesome",
    val category: String = "مخصص",
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

class AiSkillsRepository(context: Context) {

    private val skillsFile = File(context.filesDir, "ai_skills.json")
    private val _skills = MutableStateFlow(loadOrInitSkills())
    val skills: StateFlow<List<AiSkill>> = _skills.asStateFlow()

    private fun loadOrInitSkills(): List<AiSkill> {
        val defaults = defaultBuiltInSkills()
        if (!skillsFile.exists()) {
            saveSkills(defaults)
            return defaults
        }
        val parsed = runCatching {
            val arr = JSONArray(skillsFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
                    val name = obj.optString("name", "").trim()
                    if (name.isBlank()) continue
                    add(
                        AiSkill(
                            id = id,
                            name = name,
                            description = obj.optString("description", ""),
                            instructions = obj.optString("instructions", ""),
                            iconKey = obj.optString("iconKey", "auto_awesome"),
                            category = obj.optString("category", "مخصص"),
                            isEnabled = obj.optBoolean("isEnabled", true),
                            isBuiltIn = obj.optBoolean("isBuiltIn", false),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

        if (parsed.isEmpty()) {
            saveSkills(defaults)
            return defaults
        }

        // Ensure all built-in skills exist even after app updates while preserving user toggles
        val existingIds = parsed.map { it.id }.toSet()
        val missingBuiltIns = defaults.filter { it.id !in existingIds }
        return if (missingBuiltIns.isNotEmpty()) {
            val merged = parsed + missingBuiltIns
            saveSkills(merged)
            merged
        } else {
            parsed
        }
    }

    @Synchronized
    fun toggleSkill(skillId: String, enabled: Boolean? = null) {
        val updated = _skills.value.map { skill ->
            if (skill.id == skillId) skill.copy(isEnabled = enabled ?: !skill.isEnabled) else skill
        }
        _skills.value = updated
        saveSkills(updated)
    }

    @Synchronized
    fun createSkill(
        name: String,
        description: String,
        instructions: String,
        iconKey: String,
        category: String = "مخصص"
    ): AiSkill {
        val cleanName = name.trim().ifBlank { "New Skill" }
        val newSkill = AiSkill(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            description = description.trim().ifBlank { "مهارة مخصصة لتوجيه المساعد الذكي" },
            instructions = instructions.trim(),
            iconKey = iconKey.ifBlank { "auto_awesome" },
            category = category.ifBlank { "مخصص" },
            isEnabled = true,
            isBuiltIn = false
        )
        val updated = listOf(newSkill) + _skills.value
        _skills.value = updated
        saveSkills(updated)
        return newSkill
    }

    @Synchronized
    fun updateSkill(
        skillId: String,
        name: String,
        description: String,
        instructions: String,
        iconKey: String
    ) {
        val updated = _skills.value.map { skill ->
            if (skill.id == skillId) {
                skill.copy(
                    name = name.trim().ifBlank { skill.name },
                    description = description.trim(),
                    instructions = instructions.trim(),
                    iconKey = iconKey.ifBlank { skill.iconKey }
                )
            } else skill
        }
        _skills.value = updated
        saveSkills(updated)
    }

    @Synchronized
    fun deleteSkill(skillId: String): Boolean {
        val target = _skills.value.find { it.id == skillId } ?: return false
        if (target.isBuiltIn) return false
        val updated = _skills.value.filterNot { it.id == skillId }
        _skills.value = updated
        saveSkills(updated)
        return true
    }

    @Synchronized
    fun resetBuiltInSkills() {
        val customOnly = _skills.value.filter { !it.isBuiltIn }
        val merged = defaultBuiltInSkills() + customOnly
        _skills.value = merged
        saveSkills(merged)
    }

    fun exportSkillJson(skill: AiSkill): String {
        return JSONObject().apply {
            put("name", skill.name)
            put("description", skill.description)
            put("instructions", skill.instructions)
            put("iconKey", skill.iconKey)
            put("category", skill.category)
        }.toString(2)
    }

    @Synchronized
    fun importSkillFromText(rawText: String, fallbackName: String = "Imported Skill"): Result<AiSkill> {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("محتوى الـ Skill فارغ."))
        }
        return runCatching {
            if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                val name = obj.optString("name", fallbackName).ifBlank { fallbackName }
                val desc = obj.optString("description", "Skill مستوردة بصيغة JSON")
                val inst = obj.optString("instructions", obj.optString("prompt", ""))
                    .ifBlank { trimmed }
                val iconKey = obj.optString("iconKey", "extension")
                val category = obj.optString("category", "مستورد")
                createSkill(name, desc, inst, iconKey, category)
            } else {
                // Markdown / SKILL.md frontmatter or plain text support
                val titleMatch = Regex("""(?m)^name:\s*["']?(.+?)["']?\s*$""").find(trimmed)
                    ?: Regex("""(?m)^#\s+(.+)$""").find(trimmed)
                val descMatch = Regex("""(?m)^description:\s*["']?(.+?)["']?\s*$""").find(trimmed)
                val name = titleMatch?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() } ?: fallbackName
                val desc = descMatch?.groupValues?.get(1)?.trim().orEmpty().ifBlank { "Skill مستوردة من ملف توجيهات" }
                createSkill(name, desc, trimmed, "school", "مستورد")
            }
        }
    }

    fun buildActiveSkillsSystemBlock(): String {
        val enabled = _skills.value.filter { it.isEnabled && it.instructions.isNotBlank() }
        if (enabled.isEmpty()) return ""
        return buildString {
            appendLine("=== ACTIVE IDE SKILLS (${enabled.size}) ===")
            enabled.forEach { skill ->
                appendLine("[Skill: ${skill.name} (${skill.category})]")
                appendLine(skill.instructions)
                appendLine()
            }
        }
    }

    private fun saveSkills(list: List<AiSkill>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("description", s.description)
                    put("instructions", s.instructions)
                    put("iconKey", s.iconKey)
                    put("category", s.category)
                    put("isEnabled", s.isEnabled)
                    put("isBuiltIn", s.isBuiltIn)
                    put("createdAtMillis", s.createdAtMillis)
                })
            }
            skillsFile.parentFile?.mkdirs()
            skillsFile.writeText(arr.toString())
        }
    }

    companion object {
        @Volatile
        private var instance: AiSkillsRepository? = null

        fun getInstance(context: Context): AiSkillsRepository {
            return instance ?: synchronized(this) {
                instance ?: AiSkillsRepository(context.applicationContext).also { instance = it }
            }
        }

        fun defaultBuiltInSkills(): List<AiSkill> = listOf(
            AiSkill(
                id = "builtin_java_android",
                name = "خبير Java Android",
                description = "قواعد بناء وتصريف تطبيقات Android بلغة Java عبر ECJ و Android SDK",
                instructions = """
                    When working on Java Android files:
                    - Keep Java code compatible with Java 8/11/17 as configured and Android minSdk 24+ APIs.
                    - Preserve exact package declarations matching AndroidManifest.xml and folder paths.
                    - Avoid unresolved imports; verify Activity/Fragment/View lifecycle safety, null checks, and resource IDs (R.layout, R.id, R.string).
                    - When adding views or handlers, ensure AndroidManifest.xml includes android:exported="true" for launcher activities.
                """.trimIndent(),
                iconKey = "coffee",
                category = "اللغات",
                isEnabled = true,
                isBuiltIn = true
            ),
            AiSkill(
                id = "builtin_kotlin_coroutines",
                name = "خبير Kotlin و Coroutines",
                description = "كتابة وتعديل كود Kotlin الحديث مع توافق مترجم الجهاز المدمج",
                instructions = """
                    When working on Kotlin files:
                    - Follow clean Kotlin idioms, StateFlow, ViewModel, and structured Coroutines (never block Main thread).
                    - Ensure compatibility with OmniDroid's on-device Kotlin compiler: use explicit imports, clear types, clean lambdas, and proper package headers.
                    - Prefer immutable data classes and safe null-handling (?., ?:) over unsafe !! assertions.
                """.trimIndent(),
                iconKey = "code",
                category = "اللغات",
                isEnabled = true,
                isBuiltIn = true
            ),
            AiSkill(
                id = "builtin_flutter_dart",
                name = "خبير Flutter و Dart",
                description = "بناء واجهات Flutter و pubspec.yaml وإدارة الحالة بـ Dart",
                instructions = """
                    When working on Flutter/Dart projects:
                    - Keep pubspec.yaml dependencies valid against pub.dev with clean indentation.
                    - Write Material 3 Flutter widgets in lib/main.dart and modular lib/ files using StatelessWidget/StatefulWidget and proper const constructors.
                    - Verify safe null-safety in Dart and keep Android embedding configs intact.
                """.trimIndent(),
                iconKey = "flutter",
                category = "اللغات",
                isEnabled = true,
                isBuiltIn = true
            ),
            AiSkill(
                id = "builtin_rust_cargo",
                name = "خبير Rust و Cargo و JNI",
                description = "كتابة كود Rust الآمن للذاكرة وإدارة Cargo.toml و crates.io وربط Android JNI",
                instructions = """
                    When working on Rust (.rs) and Cargo.toml projects:
                    - Write idiomatic Rust 2021 edition code respecting ownership, borrowing, lifetimes ('a / 'static), and Result/Option error propagation (?) instead of excessive .unwrap().
                    - Manage crates cleanly in Cargo.toml under [dependencies] verified against crates.io (e.g., serde, tokio, anyhow, jni).
                    - For Android JNI projects (cdylib), declare #[no_mangle] pub extern "C" fn Java_... entry points cleanly and wrap System.loadLibrary in Kotlin safely.
                """.trimIndent(),
                iconKey = "memory",
                category = "اللغات",
                isEnabled = true,
                isBuiltIn = true
            ),
            AiSkill(
                id = "builtin_libraries_deps",
                name = "مهندس المكتبات والتبعيات",
                description = "إدارة حزم Gradle و Maven Central و pub.dev وتحديث الإصدارات بأمان",
                instructions = """
                    When managing app dependencies and libraries:
                    - Use real, valid Maven coordinates (groupId:artifactId:version) in build.gradle.kts / build.gradle or pub.dev packages in pubspec.yaml.
                    - Check existing build files before adding duplicates; prefer update_library_version when upgrading versions.
                    - Keep dependency versions compatible with compileSdk 36 / minSdk 24 and AndroidX ecosystems.
                """.trimIndent(),
                iconKey = "widgets",
                category = "البناء والمكتبات",
                isEnabled = true,
                isBuiltIn = true
            ),
            AiSkill(
                id = "builtin_material3_compose",
                name = "مصمم Material 3 و Compose",
                description = "تصميم واجهات Material 3 حديثة متجاوبة وداعمة للعربية RTL",
                instructions = """
                    When creating or updating UI (Jetpack Compose or XML):
                    - Follow Material Design 3 spacing (8.dp grid), generous padding, Surface/Card elevation, and ColorScheme tokens instead of hardcoded clashing colors.
                    - Enforce at least 48.dp touch targets, meaningful contentDescription, and clean RTL/Arabic typography support.
                    - Handle edge-to-edge WindowInsets (statusBarsPadding, navigationBarsPadding, imePadding) properly.
                """.trimIndent(),
                iconKey = "layers",
                category = "الواجهة والتصميم",
                isEnabled = true,
                isBuiltIn = true
            ),
            AiSkill(
                id = "builtin_build_debugger",
                name = "محلل أخطاء البناء و AAPT2/D8",
                description = "تشخيص أخطاء AAPT2 و Binary XML و ECJ و D8/R8 وإصلاحها بدقة",
                instructions = """
                    When diagnosing build or lint failures:
                    - Inspect build errors, terminal output, and diagnostics first using IDE tools before proposing changes.
                    - Check AndroidManifest.xml (package, exported, theme references), res/values/*.xml, res/layout/*.xml, and R.* references.
                    - Produce exact minimal edits that preserve existing working code and re-check diagnostics afterward.
                """.trimIndent(),
                iconKey = "bug_report",
                category = "التشخيص",
                isEnabled = true,
                isBuiltIn = true
            ),
            AiSkill(
                id = "builtin_resources_theming",
                name = "منسق الموارد والثيمات",
                description = "إدارة strings.xml و colors.xml و layouts وثيمات المظهر",
                instructions = """
                    When modifying Android resources or IDE appearance:
                    - Keep all XML resource names lowercase_snake_case ([a-z0-9_]+) so AAPT2 compiles cleanly.
                    - Use resource management tools to add/update <string> and <color> entries cleanly without breaking XML tags.
                    - Respect user requests to customize IDE themes, accent colors, or editor color schemes via appearance tools.
                """.trimIndent(),
                iconKey = "palette",
                category = "الواجهة والتصميم",
                isEnabled = true,
                isBuiltIn = true
            )
        )
    }
}

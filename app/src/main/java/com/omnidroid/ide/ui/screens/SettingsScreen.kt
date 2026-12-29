package com.omnidroid.ide.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.activity.compose.BackHandler
import com.example.BuildConfig
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.network.IdeNetworkTrafficRecorder
import com.omnidroid.ide.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class SettingsSubScreen {
    MAIN,
    AI,
    AI_SKILLS,
    AI_LOGS,
    APP,
    EDITOR,
    COMPILER,
    PACKAGES,
    PROJECT,
    BUILD_RUN,
    TERMINAL,
    GIT,
    DIAGNOSTICS_PRIVACY,
    LANGUAGE_ACCESSIBILITY,
    ABOUT
}

private object CachedStorageMetrics {
    @Volatile var projectsBytes: Long = 0L
    @Volatile var sdksBytes: Long = 0L
    @Volatile var buildCacheBytes: Long = 0L
    @Volatile var httpCacheBytes: Long = 0L
}

private fun calculateDirectorySizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    var sum = 0L
    dir.walkTopDown().forEach { f ->
        if (f.isFile) sum += f.length()
    }
    return sum
}

private fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${kb.toInt().coerceAtLeast(1)} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(java.util.Locale.US, "%.2f GB", gb)
}

@Composable
fun SettingsScreen(
    settingsManager: SettingsManager,
    onBackToHome: () -> Unit,
    currentUserEmail: String? = null,
    onOpenCloudSync: () -> Unit = {},
    isSyncingSettings: Boolean = false,
    settingsSyncStatus: String? = null,
    onPushSettingsToCloud: () -> Unit = {},
    onPullSettingsFromCloud: () -> Unit = {},
    onSignOut: () -> Unit = {},
    initialSubScreen: SettingsSubScreen = SettingsSubScreen.MAIN,
    onInitialSubScreenConsumed: () -> Unit = {},
    githubCoordinator: com.omnidroid.ide.github.GitHubCoordinator? = null,
    bottomBarClearance: Dp = 96.dp
) {
    val settings by settingsManager.settings.collectAsState()
    var currentSubScreen by rememberSaveable { mutableStateOf(initialSubScreen) }
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialSubScreen) {
        if (initialSubScreen != SettingsSubScreen.MAIN) {
            currentSubScreen = initialSubScreen
            onInitialSubScreenConsumed()
        }
    }

    BackHandler(enabled = currentSubScreen != SettingsSubScreen.MAIN) {
        currentSubScreen = SettingsSubScreen.MAIN
    }
    BackHandler(enabled = currentSubScreen == SettingsSubScreen.MAIN) {
        onBackToHome()
    }

    // Dialogs state
    var showFontDialog by remember { mutableStateOf(false) }
    var showCustomAccentDialog by remember { mutableStateOf(false) }
    var showCustomBgDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    when (currentSubScreen) {
        SettingsSubScreen.MAIN -> {
            val sdkManager = remember(context) { com.omnidroid.ide.sdk.SdkPackageManager.getInstance(context) }
            val sdkDefinitions by sdkManager.definitions.collectAsState()
            val installedSdks by sdkManager.installedPackages.collectAsState()
            val activeThemeTitle = remember(settings.themeMode, settings.customBgHex) {
                if (settings.customBgHex.isNotBlank()) "مخصص (${settings.customBgHex})"
                else AppThemeMode.fromKey(settings.themeMode).title.substringBefore(" (")
            }
            val activeFontTitle = remember(settings.appFont) {
                AppFontFamily.fromKey(settings.appFont).title.substringBefore(" (")
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "الإعدادات",
                    onBackClick = null
                )

                val mainListState = rememberLazyListState()
                LazyColumn(
                    state = mainListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottomBarClearance),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Studio Overview Card
                    item(key = "studio_overview", contentType = "overview") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = theme.cardBackground,
                            border = androidx.compose.foundation.BorderStroke(1.dp, theme.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ملخص بيئة التطوير",
                                        color = theme.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "$activeThemeTitle • $activeFontTitle • Java ${settings.javaTargetVersion}",
                                        color = theme.textSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    onClick = { currentSubScreen = SettingsSubScreen.PACKAGES },
                                    shape = CircleShape,
                                    color = theme.accent.copy(alpha = 0.16f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, theme.accent.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "${installedSdks.size}/${sdkDefinitions.size} SDK",
                                        color = theme.accent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (!currentUserEmail.isNullOrBlank()) {
                        item {
                            Text(
                                text = "الحساب والمزامنة السحابية",
                                color = theme.accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            IosGroupCard {
                                IosSettingRow(
                                    title = currentUserEmail,
                                    subtitle = "متصل بالمزامنة السحابية اللحظية عبر Google & Firestore",
                                    onClick = onOpenCloudSync,
                                    showChevron = true
                                )
                                IosSettingRow(
                                    title = "رفع الإعدادات والثيم إلى السحابة الآن",
                                    subtitle = settingsSyncStatus ?: "حفظ الثيم، الخطوط، ألوان التمييز، وإعدادات المحرر في حسابك",
                                    onClick = { if (!isSyncingSettings) onPushSettingsToCloud() },
                                    trailing = {
                                        if (isSyncingSettings) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = theme.accent,
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(Icons.Default.CloudUpload, contentDescription = "رفع الإعدادات", tint = theme.accent, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                )
                                IosSettingRow(
                                    title = "استرجاع الإعدادات من السحابة",
                                    subtitle = "تطبيق آخر إعدادات ومظهر محفوظين على حساب Google الخاص بك",
                                    onClick = { if (!isSyncingSettings) onPullSettingsFromCloud() },
                                    trailing = {
                                        Icon(Icons.Default.CloudDownload, contentDescription = "استرجاع الإعدادات", tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
                                    }
                                )
                                IosSettingRow(
                                    title = "تسجيل الخروج",
                                    subtitle = "إغلاق الجلسة الحالية والعودة لشاشة تسجيل الدخول",
                                    onClick = onSignOut,
                                    showDivider = false
                                )
                            }
                        }
                    }

                    item(key = "settings_group_ai_theme", contentType = "settings_group") {
                        IosGroupCard {
                            IosSettingRow(
                                title = "الذكاء الاصطناعي والوكيل (OpenRouter)",
                                subtitle = "ربط API، النماذج المجانية و Auto، التوكنز، المهارات (Skills)، وسجلات الذكاء",
                                onClick = { currentSubScreen = SettingsSubScreen.AI },
                                showChevron = true,
                                modifier = Modifier.testTag("settings_ai_row")
                            )
                            IosSettingRow(
                                title = "التطبيق والمظهر",
                                subtitle = "تخصيص الثيم، ألوان الأزرار المخصصة، وخطوط المانجا",
                                onClick = { currentSubScreen = SettingsSubScreen.APP },
                                showChevron = true,
                                showDivider = false
                            )
                        }
                    }

                    item(key = "settings_group_dev_tools", contentType = "settings_group") {
                        IosGroupCard {
                            IosSettingRow(
                                title = "المحرر",
                                subtitle = "تكوين حجم الخط، التفاف النص، والمسافات البادئة",
                                onClick = { currentSubScreen = SettingsSubScreen.EDITOR },
                                showChevron = true
                            )
                            IosSettingRow(
                                title = "المترجم",
                                subtitle = "تكوين مترجم Java و Kotlin و K2",
                                onClick = { currentSubScreen = SettingsSubScreen.COMPILER },
                                showChevron = true
                            )
                            IosSettingRow(
                                title = "حزم اللغات وأدوات البناء (SDKs)",
                                subtitle = "تثبيت وتحديث حزم Java, Kotlin, Android SDK, Gradle, Flutter بحجم حقيقي",
                                onClick = { currentSubScreen = SettingsSubScreen.PACKAGES },
                                showChevron = true,
                                showDivider = false
                            )
                        }
                    }

                    item(key = "settings_group_project_git_about", contentType = "settings_group") {
                        IosGroupCard {
                            IosSettingRow(
                                title = "المشروع والتخزين المؤقت (Cache)",
                                subtitle = "مجلد الحفظ، ذاكرة HTTP والبناء المؤقتة، ومفهرس الأكواد",
                                onClick = { currentSubScreen = SettingsSubScreen.PROJECT },
                                showChevron = true
                            )
                            IosSettingRow(
                                title = "البناء والتشغيل",
                                subtitle = "خيارات AAPT2، البناء التزايدي، تعارض الحزم، ومسارات المعالجة",
                                onClick = { currentSubScreen = SettingsSubScreen.BUILD_RUN },
                                showChevron = true
                            )
                            IosSettingRow(
                                title = "الطرفية والسجلات",
                                subtitle = "حجم خط الطرفية، حد الذاكرة للسجل، والتمرير التلقائي",
                                onClick = { currentSubScreen = SettingsSubScreen.TERMINAL },
                                showChevron = true
                            )
                            IosSettingRow(
                                title = "التحكم في المصدر Git",
                                subtitle = "الاسم، البريد، وعمق الاستنساخ",
                                onClick = { currentSubScreen = SettingsSubScreen.GIT },
                                showChevron = true
                            )
                            IosSettingRow(
                                title = "التشخيص والأمان والخصوصية",
                                subtitle = "تقارير الأعطال المحلية، الوضع دون اتصال، وإدارة التقارير المحفوظة",
                                onClick = { currentSubScreen = SettingsSubScreen.DIAGNOSTICS_PRIVACY },
                                showChevron = true
                            )
                            IosSettingRow(
                                title = "اللغة والأداء البصري",
                                subtitle = "لغة الواجهة وتقليل الحركات والانتقالات",
                                onClick = { currentSubScreen = SettingsSubScreen.LANGUAGE_ACCESSIBILITY },
                                showChevron = true
                            )
                            IosSettingRow(
                                title = "من نحن",
                                subtitle = "OmniDroid Studio • الإصدار ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                onClick = { currentSubScreen = SettingsSubScreen.ABOUT },
                                showChevron = true,
                                showDivider = false
                            )
                        }
                    }
                }
            }
        }

        SettingsSubScreen.AI -> {
            AiSettingsSubScreen(
                settingsManager = settingsManager,
                onBack = { currentSubScreen = SettingsSubScreen.MAIN },
                onOpenSkillsScreen = { currentSubScreen = SettingsSubScreen.AI_SKILLS },
                onOpenLogsScreen = { currentSubScreen = SettingsSubScreen.AI_LOGS },
                bottomBarClearance = bottomBarClearance
            )
        }

        SettingsSubScreen.AI_SKILLS -> {
            AiSkillsSettingsSubScreen(
                onBack = { currentSubScreen = SettingsSubScreen.AI },
                bottomBarClearance = bottomBarClearance
            )
        }

        SettingsSubScreen.AI_LOGS -> {
            AiOperationLogsSubScreen(
                onBack = { currentSubScreen = SettingsSubScreen.AI },
                bottomBarClearance = bottomBarClearance
            )
        }

        SettingsSubScreen.APP -> {
            // Detailed App & Visual Appearance Screen
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "التطبيق والمظهر",
                    onBackClick = { currentSubScreen = SettingsSubScreen.MAIN }
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("settings_app_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomBarClearance),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Theme Mode & Custom Background
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ثيم وخلفية التطبيق", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            TextButton(onClick = { showCustomBgDialog = true }) {
                                Icon(Icons.Default.ColorLens, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.accent)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تخصيص يدوي للثيم", color = theme.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        IosGroupCard {
                            AppThemeMode.values().filter { it != AppThemeMode.CUSTOM }.forEachIndexed { index, mode ->
                                val isSelected = settings.themeMode.equals(mode.name, ignoreCase = true) && settings.customBgHex.isBlank()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            settingsManager.updateSettings {
                                                it.copy(themeMode = mode.name, customBgHex = "")
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(mode.bg)
                                                .border(2.dp, mode.border, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = mode.title,
                                            color = IosColors.TextPrimary,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 14.sp
                                        )
                                    }
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = {
                                            settingsManager.updateSettings {
                                                it.copy(themeMode = mode.name, customBgHex = "")
                                            }
                                        },
                                        colors = RadioButtonDefaults.colors(selectedColor = theme.accent)
                                    )
                                }
                                HorizontalDivider(color = theme.divider, thickness = 0.5.dp)
                            }

                            // Custom Theme Row indicator if active
                            val isCustomBgActive = settings.customBgHex.isNotBlank()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showCustomBgDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(if (isCustomBgActive) parseHexColor(settings.customBgHex, theme.background) else Color(0xFF1E142B))
                                            .border(2.dp, theme.accent, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "لون ثيم مخصص (Custom Hex)",
                                            color = IosColors.TextPrimary,
                                            fontWeight = if (isCustomBgActive) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 14.sp
                                        )
                                        if (isCustomBgActive) {
                                            Text(
                                                text = "المفعل: ${settings.customBgHex}",
                                                color = theme.accent,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                                RadioButton(
                                    selected = isCustomBgActive,
                                    onClick = { showCustomBgDialog = true },
                                    colors = RadioButtonDefaults.colors(selectedColor = theme.accent)
                                )
                            }
                        }
                    }

                    // 2. Button / Accent Colors + Custom Picker
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ألوان الأزرار والعناصر", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            TextButton(onClick = { showCustomAccentDialog = true }) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.accent)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تخصيص بالدرجات (RGB/HEX)", color = theme.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        IosGroupCard {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "اختر من التدرجات الجاهزة أو قم بتخصيص كود اللون:",
                                    color = IosColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    // Custom Color Bubble
                                    item {
                                        val isCustomActive = settings.customAccentHex.isNotBlank()
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.clickable { showCustomAccentDialog = true }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isCustomActive) parseHexColor(settings.customAccentHex, theme.accent) else Color(0xFF2C2436))
                                                    .border(
                                                        width = if (isCustomActive) 3.dp else 1.5.dp,
                                                        color = if (isCustomActive) Color.White else theme.accent,
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Add,
                                                    contentDescription = "مخصص",
                                                    tint = if (isCustomActive) Color.White else theme.accent,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = if (isCustomActive) "مخصص" else "+ تخصيص",
                                                fontSize = 11.sp,
                                                color = if (isCustomActive) theme.accent else IosColors.TextSecondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    // Preset Accent Colors
                                    items(AppAccentColor.values()) { accent ->
                                        val isSelected = settings.accentColor.equals(accent.name, ignoreCase = true) && settings.customAccentHex.isBlank()
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.clickable {
                                                settingsManager.updateSettings {
                                                    it.copy(accentColor = accent.name, customAccentHex = "")
                                                }
                                            }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .clip(CircleShape)
                                                    .background(accent.color)
                                                    .border(
                                                        width = if (isSelected) 3.dp else 1.dp,
                                                        color = if (isSelected) Color.White else Color.Transparent,
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = accent.contentColor,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = accent.title.substringBefore(" ("),
                                                fontSize = 11.sp,
                                                color = if (isSelected) theme.accent else IosColors.TextSecondary,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))
                                // Live Preview Button
                                IosPillButton(
                                    text = "معاينة حية لشكل ولون الأزرار",
                                    icon = Icons.Default.AutoAwesome,
                                    onClick = {
                                        Toast.makeText(context, "اللون مفعل عبر كامل التطبيق!", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }

                    // 3. App Text Scale
                    item {
                        Text("حجم النصوص في التطبيق (تكبير / تصغير)", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            Column(modifier = Modifier.padding(16.dp)) {
                                val currentScale = settings.appTextScale
                                val scaleLabel = when (currentScale) {
                                    0.85f -> "صغير جداً (85%)"
                                    1.15f -> "كبير (115%)"
                                    1.30f -> "كبير جداً (130%)"
                                    else -> "عادي قياسي (100%)"
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("المستوى الحالي:", color = IosColors.TextPrimary, fontSize = 13.sp)
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = theme.accent.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = scaleLabel,
                                            color = theme.accent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        0.85f to "85%",
                                        1.0f to "100%",
                                        1.15f to "115%",
                                        1.30f to "130%"
                                    ).forEach { (scale, label) ->
                                        val isSel = (settings.appTextScale == scale)
                                        Button(
                                            onClick = {
                                                settingsManager.updateSettings { it.copy(appTextScale = scale) }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isSel) theme.accent else IosColors.Surface,
                                                contentColor = if (isSel) theme.accentContent else IosColors.TextPrimary
                                            ),
                                            modifier = Modifier.weight(1f).height(38.dp),
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. App Font Selection (16 Fonts including Manga Effects)
                    item {
                        Text("خط التطبيق وتأثيرات المانجا (16 خطاً متوفراً)", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            val activeFont = AppFontFamily.fromKey(settings.appFont)
                            IosSettingRow(
                                title = "الخط النشط حالياً",
                                subtitle = activeFont.title,
                                onClick = { showFontDialog = true },
                                trailing = {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = theme.accent.copy(alpha = 0.15f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("معاينة الخطوط وتأثيرات المانجا", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(Icons.Default.FontDownload, contentDescription = null, tint = theme.accent, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                },
                                showDivider = false
                            )
                        }
                    }

                    // 4.5. Templates Display Mode (Classic Grid vs 3D Glass Carousel)
                    item {
                        Text("طريقة عرض صفحة القوالب (Templates View)", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            val isGridSelected = settings.templatesViewMode != "GLASS_CAROUSEL"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable {
                                        settingsManager.updateSettings { it.copy(templatesViewMode = "GRID") }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("templates_view_grid_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Default.GridView,
                                        contentDescription = null,
                                        tint = if (isGridSelected) theme.accent else IosColors.TextSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "الشبكة الكلاسيكية (الوضع الحالي)",
                                            color = IosColors.TextPrimary,
                                            fontWeight = if (isGridSelected) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = "عرض بطاقات القوالب في شبكة من عمودين",
                                            color = IosColors.TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                RadioButton(
                                    selected = isGridSelected,
                                    onClick = {
                                        settingsManager.updateSettings { it.copy(templatesViewMode = "GRID") }
                                    },
                                    colors = RadioButtonDefaults.colors(selectedColor = theme.accent)
                                )
                            }

                            HorizontalDivider(color = theme.divider, thickness = 0.5.dp)

                            val isGlassSelected = settings.templatesViewMode == "GLASS_CAROUSEL"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable {
                                        settingsManager.updateSettings { it.copy(templatesViewMode = "GLASS_CAROUSEL") }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("templates_view_glass_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Default.ViewCarousel,
                                        contentDescription = null,
                                        tint = if (isGlassSelected) theme.accent else IosColors.TextSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "البطاقات الزجاجية 3D (سحب يمين/يسار)",
                                            color = IosColors.TextPrimary,
                                            fontWeight = if (isGlassSelected) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = "بطاقات زجاجية شفافة بتمرير أفقي وتأثير منظور ثلاثي الأبعاد",
                                            color = IosColors.TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                RadioButton(
                                    selected = isGlassSelected,
                                    onClick = {
                                        settingsManager.updateSettings { it.copy(templatesViewMode = "GLASS_CAROUSEL") }
                                    },
                                    colors = RadioButtonDefaults.colors(selectedColor = theme.accent)
                                )
                            }
                        }
                    }

                    // 5. Developer Logs & Reset
                    item {
                        Text("سجلات التطبيق وإعادة الضبط", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "تفعيل سجلات المطورين",
                                subtitle = "تسجيل أحداث التنقل والبناء في سجلات Logcat",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.enableAppLogs,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(enableAppLogs = it) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "إعادة ضبط الإعدادات للافتراضي",
                                subtitle = "استعادة الثيم، المحرر، وخيارات البناء الافتراضية",
                                onClick = { showResetConfirmDialog = true },
                                trailing = {
                                    Text(
                                        text = "إعادة ضبط",
                                        color = Color(0xFFFF6B6B),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.testTag("reset_all_settings_btn")
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }
                }
            }
        }

        SettingsSubScreen.EDITOR -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "تكوين المحرر",
                    onBackClick = { currentSubScreen = SettingsSubScreen.MAIN }
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomBarClearance),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Text("النص والعرض", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "حجم خط المحرر",
                                subtitle = "${settings.editorFontSize} sp",
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                if (settings.editorFontSize > 10) {
                                                    settingsManager.updateSettings { it.copy(editorFontSize = it.editorFontSize - 1) }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Remove, contentDescription = "تصغير", tint = theme.accent)
                                        }
                                        Text("${settings.editorFontSize}", color = IosColors.TextPrimary, fontWeight = FontWeight.Bold)
                                        IconButton(
                                            onClick = {
                                                if (settings.editorFontSize < 28) {
                                                    settingsManager.updateSettings { it.copy(editorFontSize = it.editorFontSize + 1) }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = "تكبير", tint = theme.accent)
                                        }
                                    }
                                }
                            )

                            IosSettingRow(
                                title = "التفاف النص التلقائي (Word Wrap)",
                                subtitle = "التفاف الأسطر الطويلة دون الحاجة للتمرير الأفقي",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.isTextWrapEnabled,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(isTextWrapEnabled = it) }
                                        }
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "إظهار أرقام الأسطر",
                                subtitle = "عرض عمود ترقيم الأسطر على يمين المحرر",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.showLineNumbers,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(showLineNumbers = it) }
                                        }
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "الإغلاق التلقائي للأقواس والرموز",
                                subtitle = "إغلاق () و {} و \"\" تلقائياً عند الكتابة",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.autoCloseBrackets,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(autoCloseBrackets = it) }
                                        }
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "مسافة بادئة المسافة (Tab Size)",
                                subtitle = "${settings.editorTabSize} مسافات",
                                trailing = {
                                    Row {
                                        listOf(2, 4).forEach { size ->
                                            val isSel = settings.editorTabSize == size
                                            Surface(
                                                onClick = {
                                                    settingsManager.updateSettings { it.copy(editorTabSize = size) }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSel) theme.accent else IosColors.Surface,
                                                modifier = Modifier.padding(horizontal = 4.dp)
                                            ) {
                                                Text(
                                                    text = "$size مسافات",
                                                    color = if (isSel) theme.accentContent else IosColors.TextPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                },
                                showDivider = true
                            )

                            IosSettingRow(
                                title = "تمييز السطر الحالي",
                                subtitle = "إبراز خلفية السطر الذي يقف عنده المؤشر أثناء الكتابة",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.highlightCurrentLine,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(highlightCurrentLine = it) }
                                        },
                                        modifier = Modifier.testTag("setting_highlight_current_line")
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "شريط التشخيص الفوري للأخطاء",
                                subtitle = "إظهار شريط التحقق من الأخطاء وإصلاحها أعلى المحرر",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.showDiagnosticsOverlay,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(showDiagnosticsOverlay = it) }
                                        },
                                        modifier = Modifier.testTag("setting_diagnostics_overlay")
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "إظهار اسم المجلد للتبويبات المتشابهة",
                                subtitle = "تمييز الملفات ذات الاسم المتطابق عبر عرض المجلد الأب",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.showFolderForNonUniqueTabs,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(showFolderForNonUniqueTabs = it) }
                                        }
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "إزالة المسافات الزائدة تلقائياً",
                                subtitle = "تنظيف الفراغات في نهاية الأسطر عند حفظ الملفات",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.autoTrimWhitespace,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(autoTrimWhitespace = it) }
                                        }
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "الحفظ التلقائي عند الخروج",
                                subtitle = "حفظ جميع التعديلات غير المحفوظة عند مغادرة مساحة العمل",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.autoSaveOnExit,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(autoSaveOnExit = it) }
                                        }
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "مخطط المفاتيح النشط",
                                subtitle = when (settings.editorKeymap) {
                                    "VIM" -> "Vim Modal (Normal / Insert / Command)"
                                    "INTELLIJ" -> "IntelliJ IDEA / Android Studio Shortcuts"
                                    "VSCODE" -> "Visual Studio Code Shortcuts"
                                    else -> "الافتراضي القياسي (Standard Touch)"
                                },
                                showDivider = false
                            )
                        }
                    }

                    item {
                        Text("مخطط اختصارات المحرر (Keymaps)", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            val keymapOptions = listOf(
                                Triple("DEFAULT", "الافتراضي القياسي", "وضع المحرر القياسي المناسب للكتابة باللمس وشريط الرموز البرمجية"),
                                Triple("VIM", "محرر Vim Modal", "أوضاع Normal و Insert و Visual مع أوامر dd, yy, p, u, :w, :q"),
                                Triple("INTELLIJ", "Android Studio / IntelliJ", "اختصارات مألوفة: تكرار السطر Ctrl+D، الحذف Ctrl+Y، التعليق Ctrl+/"),
                                Triple("VSCODE", "Visual Studio Code", "إزاحة الأسطر Alt+Arrows، تكرار السطر لأسفل، وحذف السطر السريع")
                            )
                            keymapOptions.forEachIndexed { idx, (id, title, desc) ->
                                val isSelected = settings.editorKeymap == id
                                IosSettingRow(
                                    title = title,
                                    subtitle = desc,
                                    trailing = {
                                        if (isSelected) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = theme.accent, modifier = Modifier.size(20.dp))
                                        } else {
                                            Icon(Icons.Default.RadioButtonUnchecked, contentDescription = null, tint = IosColors.TextTertiary, modifier = Modifier.size(20.dp))
                                        }
                                    },
                                    onClick = {
                                        settingsManager.updateSettings { it.copy(editorKeymap = id) }
                                    },
                                    showDivider = idx < keymapOptions.size - 1
                                )
                            }
                        }
                    }

                    item {
                        Text("التحرير الذكي والإكمال التلقائي (VSCode)", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "قبول الاقتراح بزر Enter",
                                subtitle = "اعتماد الاقتراح المحدد مباشرة عند الضغط على Enter أو Tab",
                                trailing = {
                                    Switch(
                                        checked = settings.acceptCompletionOnEnter,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(acceptCompletionOnEnter = checked) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "الإكمال التلقائي العابر للملفات",
                                subtitle = "فهرسة كلاسات المشروع وموارد R.id/R.string تلقائياً",
                                trailing = {
                                    Switch(
                                        checked = settings.enableWorkspaceAutocomplete,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(enableWorkspaceAutocomplete = checked) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "المسافة البادئة الذكية عند Enter",
                                subtitle = "محاذاة الأسطر تلقائياً بعد { و ( و [",
                                trailing = {
                                    Switch(
                                        checked = settings.smartAutoIndent,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(smartAutoIndent = checked) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "إظهار شريط الرموز البرمجية السفلية",
                                subtitle = "شريط الاختصارات السريعة للكتابة باللمس أسفل المحرر",
                                trailing = {
                                    Switch(
                                        checked = settings.showSymbolBar,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(showSymbolBar = checked) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "حفظ موضع المؤشر والتمرير",
                                subtitle = "العودة لنفس السطر والموضع عند التبديل بين التبويبات",
                                trailing = {
                                    Switch(
                                        checked = settings.persistEditorCursorState,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(persistEditorCursorState = checked) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "إكمال تلقائي للغة Dart / Flutter",
                                subtitle = "اقتراح Widgets والدوال والرموز المحلية لملفات .dart",
                                trailing = {
                                    Switch(
                                        checked = settings.dartCodeCompletion,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(dartCodeCompletion = checked) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "إكمال تلقائي لملفات XML",
                                subtitle = "اقتراح وسوم Android وخصائص android: والموارد @string/@id",
                                trailing = {
                                    Switch(
                                        checked = settings.xmlCodeCompletion,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(xmlCodeCompletion = checked) }
                                        }
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }
                }
            }
        }

        SettingsSubScreen.COMPILER -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "تكوين المترجم",
                    onBackClick = { currentSubScreen = SettingsSubScreen.MAIN }
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomBarClearance),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Text("مترجم Kotlin & FIR K2", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "فحص أخطاء Kotlin اللحظي",
                                subtitle = "تحليل بناء الجملة وتسليط الضوء على الأخطاء فوراً",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.kotlinErrorHighlighting,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(kotlinErrorHighlighting = it) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "الإكمال التلقائي لكود Kotlin",
                                subtitle = "اقتراح الرموز والدوال أثناء تحرير ملفات Kotlin",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.kotlinCodeCompletion,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(kotlinCodeCompletion = it) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "محرك المترجم السريع FIR K2",
                                subtitle = "تفعيل المعالجة السريعة للواجهة الأمامية",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.enableFirK2,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(enableFirK2 = it) }
                                        }
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }

                    item {
                        Text("مترجم Java (ECJ)", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "فحص أخطاء Java اللحظي",
                                subtitle = "تسليط الضوء على أخطاء Java أثناء التحرير",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.javaErrorHighlighting,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(javaErrorHighlighting = it) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "الإكمال التلقائي لكود Java",
                                subtitle = "اقتراح الفئات والحزم أثناء كتابة ملفات Java",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.javaCodeCompletion,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(javaCodeCompletion = it) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "إصدار توافق Java (Bytecode Target)",
                                subtitle = "الإصدار المستهدف لـ ECJ: Java ${settings.javaTargetVersion}",
                                trailing = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("1.8" to "8", "11" to "11", "17" to "17").forEach { (verKey, label) ->
                                            val isSel = settings.javaTargetVersion == verKey
                                            Surface(
                                                onClick = {
                                                    settingsManager.updateSettings { it.copy(javaTargetVersion = verKey) }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSel) theme.accent else theme.surface,
                                                modifier = Modifier.testTag("java_target_$verKey")
                                            ) {
                                                Text(
                                                    text = "J$label",
                                                    color = if (isSel) theme.accentContent else theme.textPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                },
                                showDivider = false
                            )
                        }
                    }

                    item {
                        Text("مترجم Rust & Cargo", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "فحص أخطاء Rust اللحظي",
                                subtitle = "تحليل صياغة Rust و Cargo.toml والأقواس والعمر 'a فوراً",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.rustErrorHighlighting,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(rustErrorHighlighting = it) }
                                        },
                                        modifier = Modifier.testTag("setting_rust_error_highlighting")
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "الإكمال التلقائي لكود Rust",
                                subtitle = "اقتراح الوحدات والماكرو ودوال Cargo أثناء التحرير",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.rustCodeCompletion,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(rustCodeCompletion = it) }
                                        },
                                        modifier = Modifier.testTag("setting_rust_code_completion")
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }
                }
            }
        }

        SettingsSubScreen.PACKAGES -> {
            com.omnidroid.ide.sdk.SdkPackageManagerScreen(
                packageManager = com.omnidroid.ide.sdk.SdkPackageManager.getInstance(context),
                onBackClick = { currentSubScreen = SettingsSubScreen.MAIN },
                bottomBarClearance = bottomBarClearance
            )
        }

        SettingsSubScreen.BUILD_RUN -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "البناء والتشغيل",
                    onBackClick = { currentSubScreen = SettingsSubScreen.MAIN }
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomBarClearance),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Text("التنفيذ والتثبيت", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "فتح الطرفية تلقائياً عند البناء",
                                subtitle = "رفع نافذة الطرفية لعرض مخرجات البناء فور بدئه",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.autoOpenTerminalOnBuild,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(autoOpenTerminalOnBuild = it) }
                                        },
                                        modifier = Modifier.testTag("setting_auto_open_terminal")
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "مسح سجل البناء السابق تلقائياً",
                                subtitle = "تفريغ Build Log عند تشغيل عملية بناء جديدة",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.autoClearBuildLogsBeforeBuild,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(autoClearBuildLogsBeforeBuild = it) }
                                        },
                                        modifier = Modifier.testTag("setting_auto_clear_build_logs")
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "مطالبة تثبيت APK تلقائياً",
                                subtitle = "إظهار مطالبة تثبيت الـ APK بعد نجاح البناء مباشرة",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.autoInstallApk,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(autoInstallApk = it) }
                                        }
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "سجلات البناء التفصيلية (Verbose Logs)",
                                subtitle = "طباعة تفاصيل مخرجات aapt2 و d8 في الطرفية",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.verboseBuildLogs,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(verboseBuildLogs = it) }
                                        }
                                    )
                                }
                            )

                            IosSettingRow(
                                title = "ضغط موارد AAPT2 (Resource Crunching)",
                                subtitle = "تحسين حجم ملفات PNG وموارد الـ APK",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.enableAaptCrunching,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(enableAaptCrunching = it) }
                                        }
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }

                    item {
                        Text("مسارات المعالجة والذاكرة", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "مسارات المعالجة المتوازية (Threads)",
                                subtitle = "${settings.parallelThreads} مسارات متوازية للمعالج",
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        listOf(2, 4, 8).forEach { t ->
                                            val isSel = settings.parallelThreads == t
                                            Surface(
                                                onClick = {
                                                    settingsManager.updateSettings { it.copy(parallelThreads = t) }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSel) theme.accent else IosColors.Surface,
                                                modifier = Modifier.padding(horizontal = 4.dp)
                                            ) {
                                                Text(
                                                    text = "$t",
                                                    color = if (isSel) theme.accentContent else IosColors.TextPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                },
                                showDivider = false
                            )
                        }
                    }

                    item {
                        Text("البناء التزايدي والحزم", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "تفعيل كاش البناء التزايدي (SHA-256)",
                                subtitle = "تتبع الملفات المعدّلة وتحديد المراحل المتأثرة فقط أثناء البناء",
                                trailing = {
                                    Switch(
                                        checked = settings.enableIncrementalBuildCache,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(enableIncrementalBuildCache = checked) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "كشف تعارض إصدارات Maven",
                                subtitle = "عرض تحذيرات واقتراح أحدث إصدار عند تعارض الحزم المتعدية",
                                trailing = {
                                    Switch(
                                        checked = settings.enableDependencyConflictCheck,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(enableDependencyConflictCheck = checked) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "وضع التحقق دون اتصال فقط (Offline Maven)",
                                subtitle = "الاعتماد على ذاكرة maven_cache المحلية دون اتصال بالشبكة",
                                trailing = {
                                    Switch(
                                        checked = settings.offlineMavenOnly,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(offlineMavenOnly = checked) }
                                        }
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }
                }
            }
        }

        SettingsSubScreen.PROJECT -> {
            val projectsPath = remember(context) {
                runCatching { File(context.filesDir, "projects").canonicalPath }
                    .getOrElse { File(context.filesDir, "projects").absolutePath.replace("//", "/") }
            }
            var projectsBytes by remember { mutableLongStateOf(CachedStorageMetrics.projectsBytes) }
            var sdksBytes by remember { mutableLongStateOf(CachedStorageMetrics.sdksBytes) }
            var cacheBytes by remember { mutableLongStateOf(CachedStorageMetrics.buildCacheBytes) }
            var httpCacheBytes by remember { mutableLongStateOf(CachedStorageMetrics.httpCacheBytes) }
            var isCleaningCache by remember { mutableStateOf(false) }

            suspend fun refreshDiskMetrics() {
                val (pSize, sSize, cSize, hSize) = withContext(Dispatchers.IO) {
                    val p = calculateDirectorySizeBytes(File(context.filesDir, "projects"))
                    val s = com.omnidroid.ide.sdk.SdkPackageManager.getInstance(context).getTotalDiskUsageBytes()
                    val h = IdeNetworkTrafficRecorder.getHttpCacheSizeBytes(context)
                    var c = calculateDirectorySizeBytes(context.cacheDir)
                    File(context.filesDir, "projects").listFiles()?.forEach { projDir ->
                        c += calculateDirectorySizeBytes(File(projDir, "build/intermediates"))
                        c += calculateDirectorySizeBytes(File(projDir, "build/tmp"))
                    }
                    listOf(p, s, c, h)
                }
                CachedStorageMetrics.projectsBytes = pSize
                CachedStorageMetrics.sdksBytes = sSize
                CachedStorageMetrics.buildCacheBytes = cSize
                CachedStorageMetrics.httpCacheBytes = hSize
                projectsBytes = pSize
                sdksBytes = sSize
                cacheBytes = cSize
                httpCacheBytes = hSize
            }

            LaunchedEffect(Unit) {
                refreshDiskMetrics()
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "تكوين المشروع والتخزين",
                    onBackClick = { currentSubScreen = SettingsSubScreen.MAIN }
                )

                LazyColumn(
                    state = rememberLazyListState(),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("settings_project_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomBarClearance),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "project_workspace_card") {
                        Text("مساحة العمل والمسارات", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text("مسار تخزين المشاريع الآمن", color = theme.textPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = projectsPath,
                                    style = androidx.compose.ui.text.TextStyle(
                                        color = theme.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HorizontalDivider(color = theme.divider, thickness = 0.5.dp)
                            IosSettingRow(
                                title = "تفعيل مفهرس الأكواد المتقدم",
                                subtitle = "فهرسة الرموز والعلاقات بين الملفات للمشاريع الكبيرة",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.enableCustomIndexer,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(enableCustomIndexer = it) }
                                        }
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }

                    item(key = "project_storage_cache_card") {
                        Text("استهلاك التخزين وذاكرة التخزين المؤقت", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "مساحة المشاريع المحفوظة",
                                subtitle = formatStorageSize(projectsBytes)
                            )
                            IosSettingRow(
                                title = "مساحة حزم SDK والأدوات",
                                subtitle = formatStorageSize(sdksBytes)
                            )
                            IosSettingRow(
                                title = "ذاكرة الشبكة المؤقتة (HTTP Cache — حد 16 MB)",
                                subtitle = formatStorageSize(httpCacheBytes)
                            )
                            IosSettingRow(
                                title = "ذاكرة البناء والملفات المؤقتة (Build & Cache)",
                                subtitle = formatStorageSize(cacheBytes),
                                showDivider = false
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = {
                                if (!isCleaningCache) {
                                    isCleaningCache = true
                                    scope.launch(Dispatchers.Main) {
                                        withContext(Dispatchers.IO) {
                                            IdeNetworkTrafficRecorder.clearHttpCache(context)
                                            context.cacheDir.listFiles()?.forEach { child ->
                                                runCatching { child.deleteRecursively() }
                                            }
                                            File(context.filesDir, "projects").listFiles()?.forEach { projDir ->
                                                runCatching { File(projDir, "build/intermediates").deleteRecursively() }
                                                runCatching { File(projDir, "build/tmp").deleteRecursively() }
                                            }
                                        }
                                        refreshDiskMetrics()
                                        isCleaningCache = false
                                        Toast.makeText(context, "تم تنظيف ذاكرة البناء والشبكة المؤقتة بنجاح", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isCleaningCache,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.accent,
                                contentColor = theme.accentContent
                            ),
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("clean_build_cache_btn")
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isCleaningCache) "جاري التنظيف..." else "تنظيف ذاكرة التخزين المؤقت للبناء",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        SettingsSubScreen.GIT -> {
            val effectiveGitHubCoordinator = githubCoordinator ?: remember(context) {
                com.omnidroid.ide.github.GitHubCoordinator(context, settingsManager = settingsManager)
            }
            val githubSession by effectiveGitHubCoordinator.session.collectAsState()
            var showGitHubAuth by remember { mutableStateOf(false) }
            var authorNameDraft by remember(settings.gitUserName) { mutableStateOf(settings.gitUserName) }
            var authorEmailDraft by remember(settings.gitUserEmail) { mutableStateOf(settings.gitUserEmail) }

            LaunchedEffect(authorNameDraft) {
                if (authorNameDraft != settings.gitUserName) {
                    delay(350)
                    settingsManager.updateSettings { s -> s.copy(gitUserName = authorNameDraft) }
                }
            }
            LaunchedEffect(authorEmailDraft) {
                if (authorEmailDraft != settings.gitUserEmail) {
                    delay(350)
                    settingsManager.updateSettings { s -> s.copy(gitUserEmail = authorEmailDraft) }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "التحكم في المصدر Git و GitHub",
                    onBackClick = { currentSubScreen = SettingsSubScreen.MAIN }
                )

                LazyColumn(
                    state = rememberLazyListState(),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomBarClearance),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "git_account_card") {
                        IosGroupCard {
                            val activeSession = githubSession
                            IosSettingRow(
                                title = if (activeSession != null) "حساب GitHub: @${activeSession.user.login}" else "حساب GitHub غير متصل",
                                subtitle = if (activeSession != null) {
                                    "${activeSession.user.publicRepos + activeSession.user.privateRepos} مستودع • مصادقة ${activeSession.authMethod}"
                                } else {
                                    "اربط حسابك للمستودعات الخاصة، الدفع، والإصدارات"
                                },
                                trailing = {
                                    if (activeSession != null) {
                                        TextButton(onClick = { effectiveGitHubCoordinator.signOut() }) {
                                            Text("خروج", color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Button(
                                            onClick = { showGitHubAuth = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("ربط", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                },
                                showDivider = true
                            )
                            IosSettingRow(
                                title = "عمق استنساخ المستودع (Clone Depth)",
                                subtitle = if (settings.gitCloneDepth == 1) "استنساخ سطحي (Shallow Clone 1 - سريع)" else "استنساخ التاريخ الكامل",
                                trailing = {
                                    IosSwitch(
                                        checked = settings.gitCloneDepth == 1,
                                        onCheckedChange = {
                                            settingsManager.updateSettings { s -> s.copy(gitCloneDepth = if (it) 1 else 0) }
                                        }
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }

                    item(key = "git_author_card") {
                        IosGroupCard {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("هوية المطور في الإيداعات (Git Author)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = IosColors.TextPrimary)
                                OutlinedTextField(
                                    value = authorNameDraft,
                                    onValueChange = { authorNameDraft = it },
                                    label = { Text("الاسم (user.name)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = authorEmailDraft,
                                    onValueChange = { authorEmailDraft = it },
                                    label = { Text("البريد الإلكتروني (user.email)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            if (showGitHubAuth) {
                com.omnidroid.ide.ui.components.GitHubAuthDialog(
                    coordinator = effectiveGitHubCoordinator,
                    onDismiss = { showGitHubAuth = false }
                )
            }
        }

        SettingsSubScreen.TERMINAL -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "الطرفية والسجلات",
                    onBackClick = { currentSubScreen = SettingsSubScreen.MAIN }
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = bottomBarClearance + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        IosGroupCard {
                            IosSettingRow(
                                title = "حجم خط الطرفية",
                                subtitle = "${settings.terminalFontSize} sp",
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        listOf(10, 12, 14, 16).forEach { sz ->
                                            val isSel = settings.terminalFontSize == sz
                                            Surface(
                                                onClick = {
                                                    settingsManager.updateSettings { it.copy(terminalFontSize = sz) }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSel) theme.accent else IosColors.Surface,
                                                modifier = Modifier.padding(horizontal = 3.dp)
                                            ) {
                                                Text(
                                                    text = "$sz",
                                                    color = if (isSel) theme.accentContent else IosColors.TextPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            )
                            IosSettingRow(
                                title = "الحد الأقصى لسجل الطرفية",
                                subtitle = "${settings.terminalBufferLimit} سطر كحد أقصى في الذاكرة",
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        listOf(500, 1000, 1500, 3000).forEach { limit ->
                                            val isSel = settings.terminalBufferLimit == limit
                                            Surface(
                                                onClick = {
                                                    settingsManager.updateSettings { it.copy(terminalBufferLimit = limit) }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSel) theme.accent else IosColors.Surface,
                                                modifier = Modifier.padding(horizontal = 2.dp)
                                            ) {
                                                Text(
                                                    text = "$limit",
                                                    color = if (isSel) theme.accentContent else IosColors.TextPrimary,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            )
                            IosSettingRow(
                                title = "التمرير التلقائي للسجل أثناء البناء",
                                subtitle = "متابعة آخر سطر تلقائياً عند عدم السحب اليدوي",
                                trailing = {
                                    Switch(
                                        checked = settings.autoScrollLogs,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(autoScrollLogs = checked) }
                                        }
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }
                }
            }
        }

        SettingsSubScreen.DIAGNOSTICS_PRIVACY -> {
            var reportCount by remember {
                mutableIntStateOf(com.omnidroid.ide.diagnostics.BuildDiagnosticReportExporter.listReports(context).size)
            }
            var reportActionMsg by remember { mutableStateOf<String?>(null) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "التشخيص والأمان والخصوصية",
                    onBackClick = { currentSubScreen = SettingsSubScreen.MAIN }
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = bottomBarClearance + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        IosGroupCard {
                            IosSettingRow(
                                title = "تسجيل تقارير الأعطال محلياً",
                                subtitle = "حفظ تتبع الخطأ محلياً مع حجب تلقائي للتوكنات وكلمات المرور",
                                trailing = {
                                    Switch(
                                        checked = settings.enableLocalCrashLogger,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(enableLocalCrashLogger = checked) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "الوضع المحلي فقط (Offline-Only)",
                                subtitle = "تقليل الاتصالات الخارجية والعمل دون مزامنة سحابية",
                                trailing = {
                                    Switch(
                                        checked = settings.offlineOnlyMode,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(offlineOnlyMode = checked) }
                                        }
                                    )
                                }
                            )
                            IosSettingRow(
                                title = "التقارير التشخيصية المحفوظة",
                                subtitle = reportActionMsg ?: "$reportCount تقرير محفوظ في cacheDir/diagnostics",
                                onClick = {
                                    val files = com.omnidroid.ide.diagnostics.BuildDiagnosticReportExporter.listReports(context)
                                    files.forEach { it.delete() }
                                    reportCount = 0
                                    reportActionMsg = "تم مسح ${files.size} تقرير بنجاح"
                                },
                                trailing = {
                                    Text(
                                        text = "مسح",
                                        color = Color(0xFFF87171),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }
                }
            }
        }

        SettingsSubScreen.LANGUAGE_ACCESSIBILITY -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "اللغة والأداء البصري",
                    onBackClick = { currentSubScreen = SettingsSubScreen.MAIN }
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = bottomBarClearance + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Text("لغة الواجهة", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            val langOptions = listOf(
                                Triple("SYSTEM", "تلقائي (لغة النظام)", "مطابقة لغة جهازك تلقائياً"),
                                Triple("AR", "العربية (Arabic)", "واجهة عربية كاملة باتجاه RTL"),
                                Triple("EN", "English (الإنجليزية)", "English UI layout")
                            )
                            langOptions.forEachIndexed { idx, (code, label, desc) ->
                                val isSel = settings.appLanguage == code
                                IosSettingRow(
                                    title = label,
                                    subtitle = desc,
                                    trailing = {
                                        if (isSel) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = theme.accent, modifier = Modifier.size(20.dp))
                                        } else {
                                            Icon(Icons.Default.RadioButtonUnchecked, contentDescription = null, tint = IosColors.TextTertiary, modifier = Modifier.size(20.dp))
                                        }
                                    },
                                    onClick = {
                                        settingsManager.updateSettings { it.copy(appLanguage = code) }
                                    },
                                    showDivider = idx < langOptions.size - 1
                                )
                            }
                        }
                    }

                    item {
                        Text("الأداء البصري", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        IosGroupCard {
                            IosSettingRow(
                                title = "تقليل الحركات والانتقالات",
                                subtitle = "تحسين السلاسة وتوفير البطارية على الأجهزة المتوسطة",
                                trailing = {
                                    Switch(
                                        checked = settings.reduceAnimations,
                                        onCheckedChange = { checked ->
                                            settingsManager.updateSettings { it.copy(reduceAnimations = checked) }
                                        }
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }
                }
            }
        }

        SettingsSubScreen.ABOUT -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                IosHeaderBar(
                    title = "من نحن",
                    onBackClick = { currentSubScreen = SettingsSubScreen.MAIN }
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = bottomBarClearance),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(theme.accent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Code, contentDescription = null, tint = theme.accent, modifier = Modifier.size(36.dp))
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "OmniDroid Studio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = IosColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "كود أسيست برو — بيئة التطوير المتكاملة للهواتف",
                        color = IosColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "الإصدار ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        color = theme.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            containerColor = theme.surface,
            title = {
                Text("إعادة ضبط الإعدادات", color = theme.textPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "هل تريد استعادة جميع إعدادات الثيم والمحرر والمترجم والبناء إلى قيمها الافتراضية؟",
                    color = theme.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        settingsManager.resetToDefaults()
                        showResetConfirmDialog = false
                        Toast.makeText(context, "تمت استعادة الإعدادات الافتراضية", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("إعادة الضبط", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetConfirmDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("إلغاء", color = theme.textSecondary)
                }
            }
        )
    }

    // ================= CUSTOM ACCENT COLOR PICKER DIALOG =================
    if (showCustomAccentDialog) {
        var hexInput by remember { mutableStateOf(if (settings.customAccentHex.isNotBlank()) settings.customAccentHex else "#FFA756") }
        var redVal by remember { mutableStateOf(255f) }
        var greenVal by remember { mutableStateOf(167f) }
        var blueVal by remember { mutableStateOf(86f) }

        val previewColor = remember(redVal, greenVal, blueVal) {
            Color(redVal.toInt().coerceIn(0, 255), greenVal.toInt().coerceIn(0, 255), blueVal.toInt().coerceIn(0, 255))
        }

        Dialog(onDismissRequest = { showCustomAccentDialog = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = IosColors.CardBackground,
                border = androidx.compose.foundation.BorderStroke(1.dp, IosColors.CardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                ) {
                    Text(
                        text = "تخصيص لون الأزرار والعناصر",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = IosColors.TextPrimary
                    )
                    Text(
                        text = "اختر كود Hex مخصص أو استخدم منزلقات الألوان RGB",
                        style = MaterialTheme.typography.bodySmall,
                        color = IosColors.TextSecondary
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Preview Box
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(previewColor)
                                .border(2.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = hexInput,
                                onValueChange = { input ->
                                    hexInput = input
                                    if (input.startsWith("#") && (input.length == 7 || input.length == 9)) {
                                        try {
                                            val c = parseHexColor(input, previewColor)
                                            redVal = c.red * 255f
                                            greenVal = c.green * 255f
                                            blueVal = c.blue * 255f
                                        } catch (_: Exception) {}
                                    }
                                },
                                label = { Text("كود HEX") },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(color = IosColors.TextPrimary, fontFamily = FontFamily.Monospace),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // RGB Sliders
                    Text("أحمر (Red): ${redVal.toInt()}", fontSize = 11.sp, color = Color(0xFFFF6B6B))
                    Slider(
                        value = redVal,
                        onValueChange = {
                            redVal = it
                            hexInput = String.format("#%02X%02X%02X", redVal.toInt(), greenVal.toInt(), blueVal.toInt())
                        },
                        valueRange = 0f..255f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFFFF6B6B), activeTrackColor = Color(0xFFFF6B6B))
                    )

                    Text("أخضر (Green): ${greenVal.toInt()}", fontSize = 11.sp, color = Color(0xFF51CF66))
                    Slider(
                        value = greenVal,
                        onValueChange = {
                            greenVal = it
                            hexInput = String.format("#%02X%02X%02X", redVal.toInt(), greenVal.toInt(), blueVal.toInt())
                        },
                        valueRange = 0f..255f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF51CF66), activeTrackColor = Color(0xFF51CF66))
                    )

                    Text("أزرق (Blue): ${blueVal.toInt()}", fontSize = 11.sp, color = Color(0xFF339AF0))
                    Slider(
                        value = blueVal,
                        onValueChange = {
                            blueVal = it
                            hexInput = String.format("#%02X%02X%02X", redVal.toInt(), greenVal.toInt(), blueVal.toInt())
                        },
                        valueRange = 0f..255f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF339AF0), activeTrackColor = Color(0xFF339AF0))
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                settingsManager.updateSettings { it.copy(customAccentHex = "") }
                                showCustomAccentDialog = false
                                Toast.makeText(context, "تمت العودة للون الافتراضي", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("إلغاء التخصيص", fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }

                        Button(
                            onClick = {
                                val finalHex = if (hexInput.startsWith("#")) hexInput else "#$hexInput"
                                settingsManager.updateSettings { it.copy(customAccentHex = finalHex) }
                                showCustomAccentDialog = false
                                Toast.makeText(context, "تم تطبيق اللون المخصص: $finalHex", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = previewColor),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("تطبيق اللون", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    // ================= CUSTOM THEME BACKGROUND DIALOG =================
    if (showCustomBgDialog) {
        var bgHexInput by remember { mutableStateOf(if (settings.customBgHex.isNotBlank()) settings.customBgHex else "#0E0C0A") }

        Dialog(onDismissRequest = { showCustomBgDialog = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = IosColors.CardBackground,
                border = androidx.compose.foundation.BorderStroke(1.dp, IosColors.CardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                ) {
                    Text(
                        text = "تخصيص لون خلفية الثيم",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = IosColors.TextPrimary
                    )
                    Text(
                        text = "حدد أي لون داكن لتطبيقه كخلفية رئيسية للتطبيق",
                        style = MaterialTheme.typography.bodySmall,
                        color = IosColors.TextSecondary
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Preset Dark Shades
                    Text("درجات داكنة مقترحة:", fontSize = 12.sp, color = IosColors.TextSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val darkPresets = listOf(
                            "#0A0806" to "قهوة داكنة",
                            "#050811" to "كحلي كوني",
                            "#0D0614" to "بنفسجي ليلي",
                            "#040F0A" to "زمردي داكن",
                            "#120608" to "ياقوتي داكن",
                            "#000000" to "أسود مطلق"
                        )
                        items(darkPresets) { (hex, name) ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { bgHexInput = hex }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(hex, Color.Black))
                                        .border(
                                            width = if (bgHexInput.equals(hex, ignoreCase = true)) 2.dp else 1.dp,
                                            color = if (bgHexInput.equals(hex, ignoreCase = true)) theme.accent else IosColors.CardBorder,
                                            shape = CircleShape
                                        )
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(name, fontSize = 9.sp, color = IosColors.TextSecondary)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = bgHexInput,
                        onValueChange = { bgHexInput = it },
                        label = { Text("كود HEX للخلفية") },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = IosColors.TextPrimary, fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                settingsManager.updateSettings { it.copy(customBgHex = "") }
                                showCustomBgDialog = false
                                Toast.makeText(context, "تمت العودة للثيم القياسي", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("إلغاء التخصيص", fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }

                        Button(
                            onClick = {
                                val finalHex = if (bgHexInput.startsWith("#")) bgHexInput else "#$bgHexInput"
                                settingsManager.updateSettings { it.copy(customBgHex = finalHex) }
                                showCustomBgDialog = false
                                Toast.makeText(context, "تم تطبيق ثيم الخلفية المخصص!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = theme.accent),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("تطبيق الثيم", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    // ================= FONT SELECTION & LIVE PREVIEW MODAL (16 FONTS) =================
    if (showFontDialog) {
        var selectedCategory by remember { mutableStateOf<FontCategory?>(null) }

        Dialog(onDismissRequest = { showFontDialog = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = IosColors.CardBackground,
                border = androidx.compose.foundation.BorderStroke(1.dp, IosColors.CardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "مكتبة الخطوط وتأثيرات المانجا",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = IosColors.TextPrimary
                            )
                            Text(
                                text = "16 خطاً متوفراً مع معاينة حية للتأثيرات",
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.accent
                            )
                        }
                        IconButton(onClick = { showFontDialog = false }) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = IosColors.TextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Category Filter Tabs
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("الكل (16)", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = theme.accent,
                                    selectedLabelColor = theme.accentContent
                                )
                            )
                        }
                        items(FontCategory.values()) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                label = { Text(cat.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = theme.accent,
                                    selectedLabelColor = theme.accentContent
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = IosColors.CardBorder)
                    Spacer(modifier = Modifier.height(10.dp))

                    val filteredFonts = remember(selectedCategory) {
                        if (selectedCategory == null) AppFontFamily.values().toList()
                        else AppFontFamily.values().filter { it.category == selectedCategory }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredFonts) { fontItem ->
                            val isSelected = settings.appFont.equals(fontItem.key, ignoreCase = true)
                            val itemFontFamily = remember(fontItem) { fontItem.getFontFamily() }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) theme.accent.copy(alpha = 0.12f) else IosColors.Surface,
                                border = androidx.compose.foundation.BorderStroke(
                                    width = if (isSelected) 1.5.dp else 0.5.dp,
                                    color = if (isSelected) theme.accent else IosColors.CardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        settingsManager.updateSettings { it.copy(appFont = fontItem.key) }
                                        Toast.makeText(context, "تم تفعيل خط: ${fontItem.title.substringBefore(" (")}", Toast.LENGTH_SHORT).show()
                                    }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fontItem.title,
                                                fontFamily = itemFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = if (isSelected) theme.accent else IosColors.TextPrimary
                                            )
                                            Text(
                                                text = fontItem.category.label,
                                                fontSize = 10.sp,
                                                color = theme.accent.copy(alpha = 0.8f)
                                            )
                                        }
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = {
                                                settingsManager.updateSettings { it.copy(appFont = fontItem.key) }
                                                Toast.makeText(context, "تم تفعيل خط: ${fontItem.title.substringBefore(" (")}", Toast.LENGTH_SHORT).show()
                                            },
                                            colors = RadioButtonDefaults.colors(selectedColor = theme.accent)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    // Arabic Sample in THAT font
                                    Text(
                                        text = fontItem.sampleArabic,
                                        fontFamily = itemFontFamily,
                                        fontSize = 14.sp,
                                        color = IosColors.TextSecondary
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    // English / Code Sample in THAT font
                                    Text(
                                        text = fontItem.sampleEnglish,
                                        fontFamily = itemFontFamily,
                                        fontSize = 13.sp,
                                        color = IosColors.TextTertiary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = { showFontDialog = false },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.accent,
                            contentColor = theme.accentContent
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("تم وإغلاق المعاينة", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

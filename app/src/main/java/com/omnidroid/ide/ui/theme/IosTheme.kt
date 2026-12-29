package com.omnidroid.ide.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import java.util.EnumMap

// =================== HELPER TO SAFELY PARSE HEX COLORS ===================
fun parseHexColor(hex: String, defaultColor: Color): Color {
    val clean = hex.trim().removePrefix("#")
    return try {
        when (clean.length) {
            6 -> {
                val rgb = clean.toLong(16)
                val r = ((rgb shr 16) and 0xFF).toInt()
                val g = ((rgb shr 8) and 0xFF).toInt()
                val b = (rgb and 0xFF).toInt()
                Color(r, g, b, 255)
            }
            8 -> {
                val argb = clean.toLong(16)
                val a = ((argb shr 24) and 0xFF).toInt()
                val r = ((argb shr 16) and 0xFF).toInt()
                val g = ((argb shr 8) and 0xFF).toInt()
                val b = (argb and 0xFF).toInt()
                Color(r, g, b, a)
            }
            3 -> {
                val r = clean.substring(0, 1).repeat(2).toInt(16)
                val g = clean.substring(1, 2).repeat(2).toInt(16)
                val b = clean.substring(2, 3).repeat(2).toInt(16)
                Color(r, g, b, 255)
            }
            else -> defaultColor
        }
    } catch (_: Exception) {
        defaultColor
    }
}

// =================== THEME MODES ===================
enum class AppThemeMode(
    val title: String,
    val bg: Color,
    val surface: Color,
    val card: Color,
    val border: Color
) {
    MIDNIGHT_SLATE(
        title = "سماء منتصف الليل (Midnight Slate)",
        bg = Color(0xFF0B0F17),
        surface = Color(0xFF111827),
        card = Color(0xFF161F30),
        border = Color(0xFF25324A)
    ),
    GRAPHITE_OBSIDIAN(
        title = "غرافيت أوبسيديان (Graphite Obsidian)",
        bg = Color(0xFF090B0E),
        surface = Color(0xFF101318),
        card = Color(0xFF161B22),
        border = Color(0xFF272E3A)
    ),
    DEEP_NORDIC(
        title = "الشمال العميق (Deep Nordic)",
        bg = Color(0xFF0F1419),
        surface = Color(0xFF151C24),
        card = Color(0xFF1C2530),
        border = Color(0xFF2B3746)
    ),
    WARM_ESPRESSO(
        title = "إسبريسو دافئ (Warm Espresso)",
        bg = Color(0xFF0E0C0A),
        surface = Color(0xFF171410),
        card = Color(0xFF1E1914),
        border = Color(0xFF332A20)
    ),
    AMOLED_DARK(
        title = "أسود نقي (AMOLED Black)",
        bg = Color(0xFF000000),
        surface = Color(0xFF0C0C0C),
        card = Color(0xFF141414),
        border = Color(0xFF262626)
    ),
    NAVY_NIGHT(
        title = "أزرق ليلي (Deep Navy)",
        bg = Color(0xFF080D14),
        surface = Color(0xFF0F1722),
        card = Color(0xFF16202E),
        border = Color(0xFF253449)
    ),
    CYBER_CHARCOAL(
        title = "فحم معدني (Cyber Charcoal)",
        bg = Color(0xFF121316),
        surface = Color(0xFF1B1D22),
        card = Color(0xFF23262D),
        border = Color(0xFF383C46)
    ),
    CUSTOM(
        title = "ثيم مخصص بالكامل (Custom Theme)",
        bg = Color(0xFF0D0F12),
        surface = Color(0xFF14181F),
        card = Color(0xFF1B202A),
        border = Color(0xFF2D3546)
    );

    companion object {
        fun fromKey(key: String): AppThemeMode =
            values().find { it.name.equals(key, ignoreCase = true) } ?: MIDNIGHT_SLATE
    }
}

// =================== BUTTON / ACCENT PRESETS ===================
enum class AppAccentColor(
    val title: String,
    val color: Color,
    val darkColor: Color,
    val contentColor: Color
) {
    CYAN(
        title = "سماوي كهربائي (Electric Sky)",
        color = Color(0xFF38BDF8),
        darkColor = Color(0xFF0284C7),
        contentColor = Color(0xFF082F49)
    ),
    ELECTRIC_INDIGO(
        title = "نيلي كهربائي (Electric Indigo)",
        color = Color(0xFF6366F1),
        darkColor = Color(0xFF4F46E5),
        contentColor = Color(0xFFFFFFFF)
    ),
    NORDIC_TEAL(
        title = "تركوازي هادئ (Nordic Teal)",
        color = Color(0xFF2DD4BF),
        darkColor = Color(0xFF0D9488),
        contentColor = Color(0xFF042F2E)
    ),
    EMERALD(
        title = "أخضر زمردي (Emerald)",
        color = Color(0xFF34D399),
        darkColor = Color(0xFF059669),
        contentColor = Color(0xFF064E3B)
    ),
    PEACH(
        title = "مشمشي دافئ (Peach)",
        color = Color(0xFFFFA756),
        darkColor = Color(0xFFE08A38),
        contentColor = Color(0xFF1A1208)
    ),
    PURPLE(
        title = "بنفسجي ملكي (Purple)",
        color = Color(0xFFC084FC),
        darkColor = Color(0xFF9333EA),
        contentColor = Color(0xFF3B0764)
    ),
    ROSE(
        title = "وردي مرجاني (Rose)",
        color = Color(0xFFFB7185),
        darkColor = Color(0xFFE11D48),
        contentColor = Color(0xFF4C0519)
    ),
    GOLD(
        title = "ذهبي ساطع (Gold)",
        color = Color(0xFFFACC15),
        darkColor = Color(0xFFCA8A04),
        contentColor = Color(0xFF422006)
    ),
    CRIMSON(
        title = "أحمر قرمزي (Crimson)",
        color = Color(0xFFF43F5E),
        darkColor = Color(0xFFBE123C),
        contentColor = Color(0xFFFFFFFF)
    ),
    VIOLET(
        title = "نيون بنفسجي (Violet)",
        color = Color(0xFF8B5CF6),
        darkColor = Color(0xFF6D28D9),
        contentColor = Color(0xFFFFFFFF)
    ),
    AMBER(
        title = "كهرماني مشتعل (Amber)",
        color = Color(0xFFF59E0B),
        darkColor = Color(0xFFB45309),
        contentColor = Color(0xFF1E1402)
    ),
    TEAL(
        title = "أخضر تركوازي (Teal)",
        color = Color(0xFF14B8A6),
        darkColor = Color(0xFF0F766E),
        contentColor = Color(0xFF042F2C)
    ),
    NEON_LIME(
        title = "ليموني نيون (Neon Lime)",
        color = Color(0xFFA3E635),
        darkColor = Color(0xFF65A30D),
        contentColor = Color(0xFF1A2E05)
    ),
    ICE_BLUE(
        title = "أزرق جليدي (Ice Blue)",
        color = Color(0xFF60A5FA),
        darkColor = Color(0xFF2563EB),
        contentColor = Color(0xFF0B1F44)
    );

    companion object {
        fun fromKey(key: String): AppAccentColor =
            values().find { it.name.equals(key, ignoreCase = true) } ?: CYAN
    }
}

// =================== APP FONTS (16 FONTS: 15 GOOGLE + 1 SYSTEM) ===================
enum class FontCategory(val label: String) {
    STANDARD("خطوط الواجهة القياسية"),
    MANGA_EFFECTS("تأثيرات المانجا والكوميكس"),
    ARABIC_CALLIGRAPHY("خطوط وتأثيرات عربية")
}

enum class AppFontFamily(
    val key: String,
    val title: String,
    val fontRes: Int?,
    val sampleArabic: String,
    val sampleEnglish: String,
    val category: FontCategory = FontCategory.STANDARD
) {
    // Standard UI & Code Fonts
    SYSTEM(
        key = "SYSTEM",
        title = "الافتراضي (System Sans)",
        fontRes = null,
        sampleArabic = "كود أسيست برو — بيئة التطوير للأندرويد",
        sampleEnglish = "OmniDroid IDE Studio - Version 1.0",
        category = FontCategory.STANDARD
    ),
    CAIRO(
        key = "CAIRO",
        title = "كايرو (Cairo)",
        fontRes = R.font.cairo,
        sampleArabic = "خط عربي هندسي فائق الأناقة والوضوح",
        sampleEnglish = "Modern geometric Arabic & Latin font",
        category = FontCategory.STANDARD
    ),
    JETBRAINS_MONO(
        key = "JETBRAINS_MONO",
        title = "جيت برينز مونو (JetBrains Mono)",
        fontRes = R.font.jetbrains_mono,
        sampleArabic = "fun main() { // خط مخصص لكتابة الأكواد }",
        sampleEnglish = "public static void main(String[] args)",
        category = FontCategory.STANDARD
    ),
    INTER(
        key = "INTER",
        title = "إنتر (Inter)",
        fontRes = R.font.inter,
        sampleArabic = "واجهة حديثة ومريحة للقراءة والاستخدام",
        sampleEnglish = "Clean, highly readable typography",
        category = FontCategory.STANDARD
    ),
    POPPINS(
        key = "POPPINS",
        title = "بوبينز (Poppins)",
        fontRes = R.font.poppins,
        sampleArabic = "تصميم عصري وحيوي بطابع دائري أنيق",
        sampleEnglish = "Geometric Sans Serif for Mobile Apps",
        category = FontCategory.STANDARD
    ),
    READEX_PRO(
        key = "READEX_PRO",
        title = "ريديكس برو (Readex Pro)",
        fontRes = R.font.readex_pro,
        sampleArabic = "خط عربي مطوّر خصيصاً لشاشات الهواتف",
        sampleEnglish = "Optimized for continuous screen reading",
        category = FontCategory.STANDARD
    ),

    // Manga & Comic & Expressive Impact Fonts
    BANGERS(
        key = "BANGERS",
        title = "بانجرز (Bangers - خط تأثيرات المانجا)",
        fontRes = R.font.bangers,
        sampleArabic = "BOOM! ضربة قاضية مدمرة في المانجا!!",
        sampleEnglish = "POW! BANG! KABOOM! MANGA ACTION!",
        category = FontCategory.MANGA_EFFECTS
    ),
    PERMANENT_MARKER(
        key = "PERMANENT_MARKER",
        title = "ماركر يدوي (Permanent Marker - خط ضربات شونين)",
        fontRes = R.font.permanent_marker,
        sampleArabic = "تأثير ضربات الفرشاة اليدوية للأنمي السريع",
        sampleEnglish = "SHONEN ATTACK!! FINAL POWER IMPACT",
        category = FontCategory.MANGA_EFFECTS
    ),
    PRESS_START_2P(
        key = "PRESS_START_2P",
        title = "ريترو بكسل (Press Start 2P - مانجا ألعاب)",
        fontRes = R.font.press_start_2p,
        sampleArabic = "المستوى 99 - تم إطلاق المهارة السرية",
        sampleEnglish = "GAME OVER >> LEVEL UP 99 >> READY",
        category = FontCategory.MANGA_EFFECTS
    ),
    RUBIK_GLITCH(
        key = "RUBIK_GLITCH",
        title = "روبيك جليتش (Rubik Glitch - سايبربانك مانجا)",
        fontRes = R.font.rubik_glitch,
        sampleArabic = "تشويش النظام والذاكرة في عالم السايبر",
        sampleEnglish = "CYBER GLITCH SYSTEM CRITICAL OVERRIDE",
        category = FontCategory.MANGA_EFFECTS
    ),
    BLACK_OPS_ONE(
        key = "BLACK_OPS_ONE",
        title = "بلاك أوبس (Black Ops One - عسكري حربي ثقيل)",
        fontRes = R.font.black_ops_one,
        sampleArabic = "تأثير الانفجارات والمعارك العسكرية الحاسمة",
        sampleEnglish = "TACTICAL IMPACT: MAXIMUM FIREPOWER",
        category = FontCategory.MANGA_EFFECTS
    ),
    CHANGA_ONE(
        key = "CHANGA_ONE",
        title = "تشانجا ون (Changa One - تأثيرات كرتونية صاخبة)",
        fontRes = R.font.changa_one,
        sampleArabic = "حركات استعراضية وتأثيرات الصدمة الضخمة",
        sampleEnglish = "SUPER SMASH!! HEAVY CARTOON PUNCH",
        category = FontCategory.MANGA_EFFECTS
    ),

    // Arabic Expressive & Calligraphy Fonts
    LALEZAR(
        key = "LALEZAR",
        title = "لاليزار (Lalezar - ملصقات وعناوين مانجا عريضة)",
        fontRes = R.font.lalezar,
        sampleArabic = "عناوين المانجا والقصص المصورة الجريئة",
        sampleEnglish = "Heavy Arabic Display Poster Font",
        category = FontCategory.ARABIC_CALLIGRAPHY
    ),
    AREF_RUQAA(
        key = "AREF_RUQAA",
        title = "عارف رقعة (Aref Ruqaa - رقعة درامي فني)",
        fontRes = R.font.aref_ruqaa,
        sampleArabic = "ضربة السيف القاطعة في فصول المانجا التاريخية",
        sampleEnglish = "Classic Dramatic Arabic Ruqaa Style",
        category = FontCategory.ARABIC_CALLIGRAPHY
    ),
    RAKKAS(
        key = "RAKKAS",
        title = "رقاص (Rakkas - خط استعراضي حركي غني)",
        fontRes = R.font.rakkas,
        sampleArabic = "طاقة التشاكرا الخارقة المتوهجة بالحركة",
        sampleEnglish = "Rhythmic & Dynamic Theatrical Script",
        category = FontCategory.ARABIC_CALLIGRAPHY
    ),
    AMIRI(
        key = "AMIRI",
        title = "أميري (Amiri - خط نسخ كلاسيكي للسرد الأسطوري)",
        fontRes = R.font.amiri,
        sampleArabic = "في قديم الزمان عبر أساطير القوى الخارقة",
        sampleEnglish = "Classic Literary Arabic Narrative Style",
        category = FontCategory.ARABIC_CALLIGRAPHY
    );

    fun getFontFamily(): FontFamily {
        fontCache[this]?.let { return it }
        val resolved = if (fontRes != null) {
            FontFamily(Font(fontRes, FontWeight.Normal))
        } else {
            FontFamily.Default
        }
        synchronized(fontCache) {
            fontCache.putIfAbsent(this, resolved)
        }
        return fontCache[this] ?: resolved
    }

    companion object {
        private val fontCache = EnumMap<AppFontFamily, FontFamily>(AppFontFamily::class.java)

        fun fromKey(key: String): AppFontFamily =
            values().find { it.key.equals(key, ignoreCase = true) } ?: SYSTEM
    }
}

// =================== DYNAMIC THEME HOLDER ===================
data class AppThemeColors(
    val background: Color,
    val surface: Color,
    val cardBackground: Color,
    val cardBorder: Color,
    val accent: Color,
    val accentDark: Color,
    val accentContent: Color,
    val textPrimary: Color = Color(0xFFFFF8F0),
    val textSecondary: Color = Color(0xFFA89989),
    val textTertiary: Color = Color(0xFF7A6E60),
    val divider: Color = Color(0xFF2C241B),
    val switchInactive: Color = Color(0xFF3D3328)
)

val LocalAppTheme = compositionLocalOf {
    AppThemeColors(
        background = Color(0xFF0E0C0A),
        surface = Color(0xFF171410),
        cardBackground = Color(0xFF1E1914),
        cardBorder = Color(0xFF332A20),
        accent = Color(0xFFFFA756),
        accentDark = Color(0xFFE08A38),
        accentContent = Color(0xFF1A1208)
    )
}

val LocalAppFontFamily = compositionLocalOf<FontFamily> { FontFamily.Default }
val LocalAppTextScale = compositionLocalOf { 1.0f }

// Backward compatibility alias object
object IosColors {
    val Background: Color @Composable get() = LocalAppTheme.current.background
    val Surface: Color @Composable get() = LocalAppTheme.current.surface
    val SurfaceVariant: Color @Composable get() = LocalAppTheme.current.cardBackground
    val CardBorder: Color @Composable get() = LocalAppTheme.current.cardBorder
    val CardBackground: Color @Composable get() = LocalAppTheme.current.cardBackground
    val CardBackgroundElevated: Color @Composable get() = LocalAppTheme.current.surface
    val Peach: Color @Composable get() = LocalAppTheme.current.accent
    val PeachDark: Color @Composable get() = LocalAppTheme.current.accentDark
    val AccentContent: Color @Composable get() = LocalAppTheme.current.accentContent
    val TextPrimary: Color @Composable get() = LocalAppTheme.current.textPrimary
    val TextSecondary: Color @Composable get() = LocalAppTheme.current.textSecondary
    val TextTertiary: Color @Composable get() = LocalAppTheme.current.textTertiary
    val Divider: Color @Composable get() = LocalAppTheme.current.divider
    val SwitchInactive: Color @Composable get() = LocalAppTheme.current.switchInactive
    val Success: Color = Color(0xFF00E676)
    val Warning: Color = Color(0xFFFFD54F)
    val Error: Color = Color(0xFFFF5252)
}

fun createAppTypography(fontFamily: FontFamily, scale: Float): Typography {
    return Typography(
        displayLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = (57 * scale).sp, lineHeight = (64 * scale).sp),
        displayMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = (45 * scale).sp, lineHeight = (52 * scale).sp),
        displaySmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = (36 * scale).sp, lineHeight = (44 * scale).sp),
        headlineLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = (32 * scale).sp, lineHeight = (40 * scale).sp),
        headlineMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = (28 * scale).sp, lineHeight = (36 * scale).sp),
        headlineSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = (24 * scale).sp, lineHeight = (32 * scale).sp),
        titleLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = (22 * scale).sp, lineHeight = (28 * scale).sp),
        titleMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = (16 * scale).sp, lineHeight = (24 * scale).sp),
        titleSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = (14 * scale).sp, lineHeight = (20 * scale).sp),
        bodyLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = (16 * scale).sp, lineHeight = (24 * scale).sp),
        bodyMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = (14 * scale).sp, lineHeight = (20 * scale).sp),
        bodySmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = (12 * scale).sp, lineHeight = (16 * scale).sp),
        labelLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = (14 * scale).sp, lineHeight = (20 * scale).sp),
        labelMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = (12 * scale).sp, lineHeight = (16 * scale).sp),
        labelSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = (11 * scale).sp, lineHeight = (16 * scale).sp)
    )
}

// =================== REUSABLE iOS WIDGETS ===================
@Composable
fun IosPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badgeText: String? = null,
    backgroundColor: Color = LocalAppTheme.current.accent,
    contentColor: Color = LocalAppTheme.current.accentContent
) {
    val scale = LocalAppTextScale.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = backgroundColor,
        modifier = modifier
            .fillMaxWidth()
            .height((54 * scale.coerceIn(0.9f, 1.3f)).dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    fontSize = (16 * scale).sp
                )
            }
            if (badgeText != null) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalAppTheme.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thumbTravelPx = remember(density) { with(density) { 20.dp.toPx() } }
    val thumbProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "IosSwitchProgress"
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) theme.accent else theme.switchInactive,
        animationSpec = tween(durationMillis = 140),
        label = "IosSwitchTrackColor"
    )

    Box(
        modifier = modifier
            .width(50.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val dir = if (isRtl) -1f else 1f
                    translationX = dir * thumbTravelPx * thumbProgress
                }
                .size(26.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun IosGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalAppTheme.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = theme.cardBackground,
        border = androidx.compose.foundation.BorderStroke(1.dp, theme.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
            content = content
        )
    }
}

@Composable
fun IosSettingRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    showChevron: Boolean = false,
    showDivider: Boolean = true,
    modifier: Modifier = Modifier
) {
    val theme = LocalAppTheme.current
    val scale = LocalAppTextScale.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = theme.textPrimary,
                    fontSize = (15 * scale).sp,
                    fontWeight = FontWeight.Medium
                )
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textSecondary,
                        fontSize = (12 * scale).sp
                    )
                }
            }

            if (trailing != null) {
                trailing()
            } else if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = null,
                    tint = theme.textTertiary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        if (showDivider) {
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(
                color = theme.divider,
                thickness = 0.5.dp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IosHeaderBar(
    title: String,
    onBackClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val theme = LocalAppTheme.current
    val scale = LocalAppTextScale.current

    TopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = theme.textPrimary,
                fontSize = (20 * scale).sp
            )
        },
        navigationIcon = {
            if (onBackClick != null) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع",
                        tint = theme.accent
                    )
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent
        )
    )
}

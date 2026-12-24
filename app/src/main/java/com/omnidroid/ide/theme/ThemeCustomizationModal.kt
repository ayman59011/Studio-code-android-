package com.omnidroid.ide.theme

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.data.UserSettings
import com.omnidroid.ide.ui.theme.IosColors

@Composable
fun ThemeCustomizationModal(
    settingsManager: SettingsManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currentSettings by settingsManager.settings.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Palettes, 1: Fonts & Scale, 2: Syntax Colors

    // Local mutable state before saving
    var themeMode by remember { mutableStateOf(currentSettings.themeMode) }
    var accentColor by remember { mutableStateOf(currentSettings.accentColor) }
    var customAccentHex by remember { mutableStateOf(currentSettings.customAccentHex.ifEmpty { "#FF9E80" }) }
    var customBgHex by remember { mutableStateOf(currentSettings.customBgHex.ifEmpty { "#0A0E17" }) }

    var editorFontSize by remember { mutableIntStateOf(currentSettings.editorFontSize) }
    var terminalFontSize by remember { mutableIntStateOf(currentSettings.terminalFontSize) }
    var appTextScale by remember { mutableFloatStateOf(currentSettings.appTextScale) }
    var appFont by remember { mutableStateOf(currentSettings.appFont) }

    var keywordHex by remember { mutableStateOf(currentSettings.customSyntaxKeywordHex) }
    var functionHex by remember { mutableStateOf(currentSettings.customSyntaxFunctionHex) }
    var stringHex by remember { mutableStateOf(currentSettings.customSyntaxStringHex) }
    var commentHex by remember { mutableStateOf(currentSettings.customSyntaxCommentHex) }
    var numberHex by remember { mutableStateOf(currentSettings.customSyntaxNumberHex) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("theme_customization_modal"),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0F1522),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E2838))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IosColors.Surface)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(22.dp))
                        Column {
                            Text("Theme & Visual Customization", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Personalize color palettes, typography, and editor syntax tokens", color = Color(0xFF90A4AE), fontSize = 11.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }

                // Boxed Section Buttons (Distinct active vs inactive colors)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF111724))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val sections = listOf(
                        "Color Palette" to 0,
                        "Typography & Scale" to 1,
                        "Syntax Highlighting" to 2
                    )
                    sections.forEach { (title, idx) ->
                        val isSelected = selectedTab == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) IosColors.Peach else Color(0xFF1A2232),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) IosColors.Peach else Color(0xFF263238)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedTab = idx }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = title,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) IosColors.AccentContent else Color(0xFF90A4AE),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Content
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    when (selectedTab) {
                        0 -> PaletteSection(
                            themeMode = themeMode,
                            onThemeModeChange = { themeMode = it },
                            accentColor = accentColor,
                            onAccentColorChange = { accentColor = it },
                            customAccentHex = customAccentHex,
                            onCustomAccentHexChange = { customAccentHex = it },
                            customBgHex = customBgHex,
                            onCustomBgHexChange = { customBgHex = it }
                        )
                        1 -> TypographySection(
                            editorFontSize = editorFontSize,
                            onEditorFontSizeChange = { editorFontSize = it },
                            terminalFontSize = terminalFontSize,
                            onTerminalFontSizeChange = { terminalFontSize = it },
                            appTextScale = appTextScale,
                            onAppTextScaleChange = { appTextScale = it },
                            appFont = appFont,
                            onAppFontChange = { appFont = it }
                        )
                        2 -> SyntaxColorsSection(
                            keywordHex = keywordHex,
                            onKeywordHexChange = { keywordHex = it },
                            functionHex = functionHex,
                            onFunctionHexChange = { functionHex = it },
                            stringHex = stringHex,
                            onStringHexChange = { stringHex = it },
                            commentHex = commentHex,
                            onCommentHexChange = { commentHex = it },
                            numberHex = numberHex,
                            onNumberHexChange = { numberHex = it },
                            editorFontSize = editorFontSize
                        )
                    }
                }

                // Footer Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IosColors.Surface)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            themeMode = "WARM_ESPRESSO"
                            accentColor = "PEACH"
                            customAccentHex = "#FF9E80"
                            customBgHex = "#0A0E17"
                            editorFontSize = 14
                            terminalFontSize = 12
                            appTextScale = 1.0f
                            keywordHex = "#FF7B72"
                            functionHex = "#D2A8FF"
                            stringHex = "#A5D6FF"
                            commentHex = "#8B949E"
                            numberHex = "#79C0FF"
                        }
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, tint = Color(0xFF90A4AE), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset Defaults", color = Color(0xFF90A4AE), fontSize = 11.sp)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onDismiss,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                settingsManager.updateSettings { current ->
                                    current.copy(
                                        themeMode = themeMode,
                                        accentColor = accentColor,
                                        customAccentHex = customAccentHex,
                                        customBgHex = customBgHex,
                                        editorFontSize = editorFontSize,
                                        terminalFontSize = terminalFontSize,
                                        appTextScale = appTextScale,
                                        appFont = appFont,
                                        customSyntaxKeywordHex = keywordHex,
                                        customSyntaxFunctionHex = functionHex,
                                        customSyntaxStringHex = stringHex,
                                        customSyntaxCommentHex = commentHex,
                                        customSyntaxNumberHex = numberHex
                                    )
                                }
                                Toast.makeText(context, "Theme and preferences saved!", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                            modifier = Modifier.testTag("save_theme_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaletteSection(
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    accentColor: String,
    onAccentColorChange: (String) -> Unit,
    customAccentHex: String,
    onCustomAccentHexChange: (String) -> Unit,
    customBgHex: String,
    onCustomBgHexChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Theme Mode Presets", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val themes = listOf(
                "WARM_ESPRESSO" to "Warm Espresso",
                "AMOLED_DARK" to "AMOLED Dark",
                "NAVY_NIGHT" to "Navy Night",
                "CYBER_CHARCOAL" to "Cyber Charcoal",
                "CUSTOM" to "Custom Mode"
            )
            themes.forEach { (key, label) ->
                FilterChip(
                    selected = themeMode == key,
                    onClick = { onThemeModeChange(key) },
                    label = { Text(label, fontSize = 11.sp) }
                )
            }
        }

        HorizontalDivider(color = Color(0xFF1E2838))

        Text("Primary Accent Colors", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        val accents = listOf(
            "PEACH" to Color(0xFFFF9E80),
            "CYAN" to Color(0xFF80D8FF),
            "EMERALD" to Color(0xFF00E676),
            "PURPLE" to Color(0xFFD2A8FF),
            "ROSE" to Color(0xFFFF80AB),
            "GOLD" to Color(0xFFFFD54F),
            "CRIMSON" to Color(0xFFFF5252),
            "VIOLET" to Color(0xFFB388FF),
            "AMBER" to Color(0xFFFFB300),
            "TEAL" to Color(0xFF64FFDA)
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            accents.forEach { (name, color) ->
                val isSelected = accentColor == name
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(color)
                        .clickable { onAccentColorChange(name) }
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) Color.White else Color.Transparent,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        HorizontalDivider(color = Color(0xFF1E2838))

        Text("Custom Hex Color Inputs", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Custom Accent HEX", color = Color(0xFF90A4AE), fontSize = 11.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val parsedColor = parseHexColor(customAccentHex)
                    Box(modifier = Modifier.size(28.dp).clip(RoundedCornerShape(4.dp)).background(parsedColor).border(1.dp, Color.White, RoundedCornerShape(4.dp)))
                    CenteredHexInputField(
                        value = customAccentHex,
                        onValueChange = onCustomAccentHexChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text("Custom Background HEX", color = Color(0xFF90A4AE), fontSize = 11.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val parsedColor = parseHexColor(customBgHex)
                    Box(modifier = Modifier.size(28.dp).clip(RoundedCornerShape(4.dp)).background(parsedColor).border(1.dp, Color.White, RoundedCornerShape(4.dp)))
                    CenteredHexInputField(
                        value = customBgHex,
                        onValueChange = onCustomBgHexChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun TypographySection(
    editorFontSize: Int,
    onEditorFontSizeChange: (Int) -> Unit,
    terminalFontSize: Int,
    onTerminalFontSizeChange: (Int) -> Unit,
    appTextScale: Float,
    onAppTextScaleChange: (Float) -> Unit,
    appFont: String,
    onAppFontChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Font Family", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val fonts = listOf("SYSTEM", "CAIRO", "JETBRAINS_MONO", "INTER", "POPPINS", "READEX_PRO")
            fonts.forEach { font ->
                FilterChip(
                    selected = appFont == font,
                    onClick = { onAppFontChange(font) },
                    label = { Text(font.replace("_", " "), fontSize = 11.sp) }
                )
            }
        }

        HorizontalDivider(color = Color(0xFF1E2838))

        // Editor Font Size
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Editor Code Font Size", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("${editorFontSize}sp", color = IosColors.Peach, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = editorFontSize.toFloat(),
            onValueChange = { onEditorFontSizeChange(it.toInt()) },
            valueRange = 10f..26f,
            steps = 15,
            colors = SliderDefaults.colors(thumbColor = IosColors.Peach, activeTrackColor = IosColors.Peach)
        )

        // Terminal Font Size
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Terminal & Console Font Size", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("${terminalFontSize}sp", color = IosColors.Peach, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = terminalFontSize.toFloat(),
            onValueChange = { onTerminalFontSizeChange(it.toInt()) },
            valueRange = 10f..20f,
            steps = 9,
            colors = SliderDefaults.colors(thumbColor = IosColors.Peach, activeTrackColor = IosColors.Peach)
        )

        // App Text Scale
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("App UI Text Scaling", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("${(appTextScale * 100).toInt()}%", color = IosColors.Peach, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.85f, 1.0f, 1.15f, 1.30f).forEach { scale ->
                FilterChip(
                    selected = kotlin.math.abs(appTextScale - scale) < 0.05f,
                    onClick = { onAppTextScaleChange(scale) },
                    label = { Text("${(scale * 100).toInt()}%", fontSize = 11.sp) }
                )
            }
        }
    }
}

@Composable
private fun SyntaxColorsSection(
    keywordHex: String,
    onKeywordHexChange: (String) -> Unit,
    functionHex: String,
    onFunctionHexChange: (String) -> Unit,
    stringHex: String,
    onStringHexChange: (String) -> Unit,
    commentHex: String,
    onCommentHexChange: (String) -> Unit,
    numberHex: String,
    onNumberHexChange: (String) -> Unit,
    editorFontSize: Int
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Syntax Token Colors", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)

        SyntaxColorRow("Keywords (fun, val, class)", keywordHex, onKeywordHexChange)
        SyntaxColorRow("Functions & Methods", functionHex, onFunctionHexChange)
        SyntaxColorRow("String Literals", stringHex, onStringHexChange)
        SyntaxColorRow("Comments (// ...)", commentHex, onCommentHexChange)
        SyntaxColorRow("Numbers & Constants", numberHex, onNumberHexChange)

        Spacer(modifier = Modifier.height(8.dp))
        Text("Live Code Highlighting Preview", color = Color(0xFF90A4AE), fontSize = 12.sp, fontWeight = FontWeight.Bold)

        // Live preview window
        val keywordColor = parseHexColor(keywordHex)
        val functionColor = parseHexColor(functionHex)
        val stringColor = parseHexColor(stringHex)
        val commentColor = parseHexColor(commentHex)
        val numberColor = parseHexColor(numberHex)

        val previewText = buildAnnotatedString {
            withStyle(SpanStyle(color = commentColor)) {
                append("// Auto-generated Jetpack Compose component\n")
            }
            withStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Bold)) {
                append("package ")
            }
            append("com.example.app\n\n")
            withStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Bold)) {
                append("class ")
            }
            append("UserViewModel(\n")
            withStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Bold)) {
                append("    val ")
            }
            append("timeoutMs: Long = ")
            withStyle(SpanStyle(color = numberColor)) {
                append("5000\n")
            }
            append(") {\n")
            withStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Bold)) {
                append("    fun ")
            }
            withStyle(SpanStyle(color = functionColor, fontWeight = FontWeight.Bold)) {
                append("loginUser")
            }
            append("(email: String) {\n")
            append("        println(")
            withStyle(SpanStyle(color = stringColor)) {
                append("\"Authenticating user: \$email\"")
            }
            append(")\n    }\n}")
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = IosColors.Background,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E2838)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = previewText,
                modifier = Modifier.padding(12.dp),
                fontSize = editorFontSize.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = (editorFontSize + 6).sp
            )
        }
    }
}

@Composable
private fun SyntaxColorRow(
    label: String,
    hex: String,
    onHexChange: (String) -> Unit
) {
    val color = parseHexColor(hex)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color(0xFFCFD8DC), fontSize = 11.sp, modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
                    .border(1.dp, Color.White, RoundedCornerShape(4.dp))
            )
            CenteredHexInputField(
                value = hex,
                onValueChange = onHexChange,
                modifier = Modifier.width(115.dp)
            )
        }
    }
}

@Composable
private fun CenteredHexInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = IosColors.Background,
        shape = RoundedCornerShape(6.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF263238)),
        modifier = modifier.height(38.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(IosColors.Peach),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun parseHexColor(hex: String): Color {
    return try {
        val clean = hex.trim().removePrefix("#")
        val colorInt = when (clean.length) {
            6 -> android.graphics.Color.parseColor("#FF$clean")
            8 -> android.graphics.Color.parseColor("#$clean")
            else -> android.graphics.Color.WHITE
        }
        Color(colorInt)
    } catch (e: Exception) {
        Color.White
    }
}

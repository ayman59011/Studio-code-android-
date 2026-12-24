package com.omnidroid.ide.emulator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omnidroid.ide.compiler.BuildState
import com.omnidroid.ide.model.BuildStatus
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import com.omnidroid.ide.ui.theme.IosColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DeviceProfile(
    val displayName: String,
    val resolution: String,
    val density: String,
    val cornerRadius: Dp,
    val cameraType: String,
    val isTablet: Boolean = false
) {
    PIXEL_8_PRO("Pixel 8 Pro", "1344 x 2992", "480 dpi", 32.dp, "PUNCH_HOLE"),
    GALAXY_S24_ULTRA("Galaxy S24 Ultra", "1440 x 3120", "500 dpi", 14.dp, "PUNCH_HOLE"),
    PIXEL_7A("Pixel 7a", "1080 x 2400", "429 dpi", 24.dp, "PUNCH_HOLE"),
    XIAOMI_14_PRO("Xiaomi 14 Pro", "1440 x 3200", "522 dpi", 26.dp, "PUNCH_HOLE"),
    PIXEL_TABLET("Pixel Tablet 11\"", "2560 x 1600", "320 dpi", 20.dp, "BEZEL_CAM", true)
}

private data class ParsedPreviewWidget(
    val kind: String, // "TEXT", "BUTTON", "INPUT"
    val label: String,
    val sourceFile: String
)

private data class ParsedProjectUi(
    val appTitle: String,
    val launcherActivity: String,
    val permissions: List<String>,
    val stringResources: Map<String, String>,
    val layoutNames: List<String>,
    val widgets: List<ParsedPreviewWidget>
)

private fun parseProjectUi(project: IdeProject?, files: List<IdeFile>): ParsedProjectUi {
    val stringResources = linkedMapOf<String, String>()
    files.filter { !it.isDirectory && it.name == "strings.xml" }.forEach { sf ->
        runCatching {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(StringReader(sf.content))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "string") {
                    val key = parser.getAttributeValue(null, "name")
                    val text = runCatching { parser.nextText() }.getOrNull()
                    if (!key.isNullOrBlank() && text != null) {
                        stringResources[key.trim()] = text.trim()
                    }
                }
                event = parser.next()
            }
        }
    }

    fun resolveStr(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return if (raw.startsWith("@string/")) {
            val k = raw.removePrefix("@string/").trim()
            stringResources[k] ?: raw
        } else raw
    }

    val manifest = files.find { it.name == "AndroidManifest.xml" }
    var appTitle = stringResources["app_name"] ?: project?.name ?: "OmniDroid Project"
    var launcherActivity = "MainActivity"
    val permissions = mutableListOf<String>()

    if (manifest != null) {
        val labelMatch = Regex("""android:label\s*=\s*"([^"]+)"""").find(manifest.content)
        if (labelMatch != null) {
            appTitle = resolveStr(labelMatch.groupValues[1]).ifBlank { appTitle }
        }
        val actMatch = Regex("""<activity[^>]*android:name\s*=\s*"([^"]+)"""").find(manifest.content)
        if (actMatch != null) {
            launcherActivity = actMatch.groupValues[1].substringAfterLast('.')
        }
        Regex("""<uses-permission[^>]*android:name\s*=\s*"([^"]+)"""").findAll(manifest.content).forEach { m ->
            permissions.add(m.groupValues[1].substringAfterLast('.'))
        }
    }

    val widgets = mutableListOf<ParsedPreviewWidget>()
    val layoutFiles = files.filter { !it.isDirectory && it.path.contains("res/layout") && it.name.endsWith(".xml") }

    // 1. Extract View widgets from layout XMLs
    layoutFiles.forEach { lf ->
        runCatching {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(StringReader(lf.content))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val tag = parser.name
                    val rawText = parser.getAttributeValue(null, "android:text")
                        ?: parser.getAttributeValue(null, "android:hint")
                    val resolved = resolveStr(rawText)
                    when {
                        tag.endsWith("Button") -> widgets.add(
                            ParsedPreviewWidget("BUTTON", resolved.ifBlank { tag }, lf.name)
                        )
                        tag.endsWith("EditText") -> widgets.add(
                            ParsedPreviewWidget("INPUT", resolved.ifBlank { "Input" }, lf.name)
                        )
                        tag.endsWith("TextView") && resolved.isNotBlank() -> widgets.add(
                            ParsedPreviewWidget("TEXT", resolved, lf.name)
                        )
                    }
                }
                event = parser.next()
            }
        }
    }

    // 2. Extract Compose/Flutter Text & Button literals if no XML widgets found (or supplement them)
    val codeFiles = files.filter {
        !it.isDirectory && (it.name.endsWith(".kt") || it.name.endsWith(".dart") || it.name.endsWith(".java"))
    }
    codeFiles.forEach { cf ->
        Regex("""Text\s*\(\s*(?:text\s*=\s*)?["']([^"'\n]{1,120})["']""").findAll(cf.content).forEach { m ->
            val label = m.groupValues[1].trim()
            if (label.isNotBlank() && widgets.none { it.label == label && it.kind == "TEXT" }) {
                widgets.add(ParsedPreviewWidget("TEXT", label, cf.name))
            }
        }
        Regex("""(?:ElevatedButton|OutlinedButton|TextButton|Button)\s*\([\s\S]{0,180}?Text\s*\(\s*["']([^"'\n]{1,60})["']""")
            .findAll(cf.content)
            .forEach { m ->
                val label = m.groupValues[1].trim()
                if (label.isNotBlank() && widgets.none { it.label == label && it.kind == "BUTTON" }) {
                    widgets.add(ParsedPreviewWidget("BUTTON", label, cf.name))
                }
            }
    }

    return ParsedProjectUi(
        appTitle = appTitle,
        launcherActivity = launcherActivity,
        permissions = permissions.distinct(),
        stringResources = stringResources,
        layoutNames = layoutFiles.map { it.name },
        widgets = widgets.take(20)
    )
}

@Composable
fun VirtualDeviceEmulatorModal(
    currentProject: IdeProject?,
    files: List<IdeFile> = emptyList(),
    lastBuildState: BuildState? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selectedDevice by remember { mutableStateOf(DeviceProfile.PIXEL_8_PRO) }
    var isLandscape by remember { mutableStateOf(false) }
    var isScreenPoweredOn by remember { mutableStateOf(true) }
    var volumeLevel by remember { mutableIntStateOf(80) }
    var selectedAppNavTab by remember { mutableIntStateOf(0) } // 0: Preview, 1: Resources, 2: Config
    var activeBottomSheet by remember { mutableStateOf<String?>(null) }
    val flashAlpha = remember { Animatable(0f) }

    var lastScreenshotPath by remember { mutableStateOf<String?>(null) }
    var lastScreenshotBytes by remember { mutableLongStateOf(0L) }
    var buttonPressCount by remember { mutableIntStateOf(0) }
    var lastTappedWidget by remember { mutableStateOf<String?>(null) }
    val inputStates = remember { mutableStateMapOf<Int, String>() }

    val parsedUi = remember(currentProject?.id, files) {
        parseProjectUi(currentProject, files)
    }

    val currentTime = remember {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    val isApkBuilt = lastBuildState?.status == BuildStatus.SUCCESS
    val previewModeBadge = if (isApkBuilt) "Compiled APK Preview" else "Live Layout Preview"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .testTag("virtual_device_emulator_modal"),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF070A10),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E2838))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Top Window Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF101726))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Smartphone, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(20.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Device UI Preview",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (isApkBuilt) Color(0xFF00E676).copy(alpha = 0.2f) else IosColors.Peach.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = previewModeBadge,
                                        color = if (isApkBuilt) Color(0xFF00E676) else IosColors.Peach,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${selectedDevice.displayName} • ${parsedUi.appTitle}",
                                color = Color(0xFF90A4AE),
                                fontSize = 11.sp
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = {
                                coroutineScope.launch {
                                    flashAlpha.snapTo(0.85f)
                                    flashAlpha.animateTo(0f, tween(280))
                                    val saved = capturePreviewScreenshot(
                                        filesDir = context.filesDir,
                                        device = selectedDevice,
                                        parsedUi = parsedUi,
                                        packageName = currentProject?.packageName ?: "com.example"
                                    )
                                    if (saved != null) {
                                        lastScreenshotPath = saved.first.absolutePath
                                        lastScreenshotBytes = saved.second
                                        IdeLogBus.log(LogLevel.INFO, "Preview", "Saved screenshot (${saved.second} B): ${saved.first.absolutePath}")
                                        activeBottomSheet = "SCREENSHOT"
                                    } else {
                                        Toast.makeText(context, "تعذر حفظ لقطة الشاشة", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.size(32.dp).testTag("emulator_screenshot_button")
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = "Screenshot", tint = IosColors.Peach, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { isLandscape = !isLandscape },
                            modifier = Modifier.testTag("emulator_rotate_button")
                        ) {
                            Icon(Icons.Default.ScreenRotation, contentDescription = "Rotate", tint = Color(0xFF90A4AE), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                // 2. Top Controls Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0D121D))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (activeBottomSheet == "PROFILES") IosColors.Peach else IosColors.Surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (activeBottomSheet == "PROFILES") IosColors.Peach else Color(0xFF263238)),
                        modifier = Modifier.clickable {
                            activeBottomSheet = if (activeBottomSheet == "PROFILES") null else "PROFILES"
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Default.Devices,
                                contentDescription = null,
                                tint = if (activeBottomSheet == "PROFILES") Color.Black else IosColors.Peach,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = selectedDevice.displayName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (activeBottomSheet == "PROFILES") Color.Black else Color.White
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = if (activeBottomSheet == "PROFILES") Color.Black else Color(0xFF90A4AE),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (activeBottomSheet == "CONTROLS") IosColors.Peach else IosColors.Surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (activeBottomSheet == "CONTROLS") IosColors.Peach else Color(0xFF263238)),
                        modifier = Modifier.clickable {
                            activeBottomSheet = if (activeBottomSheet == "CONTROLS") null else "CONTROLS"
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Default.PowerSettingsNew,
                                contentDescription = null,
                                tint = if (activeBottomSheet == "CONTROLS") Color.Black else if (isScreenPoweredOn) Color(0xFF00E676) else Color(0xFFFF5252),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "أزرار الجهاز",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (activeBottomSheet == "CONTROLS") Color.Black else Color.White
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (activeBottomSheet == "TELEMETRY") IosColors.Peach else IosColors.Surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (activeBottomSheet == "TELEMETRY") IosColors.Peach else Color(0xFF263238)),
                        modifier = Modifier.clickable {
                            activeBottomSheet = if (activeBottomSheet == "TELEMETRY") null else "TELEMETRY"
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Default.Speed,
                                contentDescription = null,
                                tint = if (activeBottomSheet == "TELEMETRY") Color.Black else Color(0xFF80D8FF),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "مواصفات الجهاز الفعلي",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (activeBottomSheet == "TELEMETRY") Color.Black else Color.White
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFF1E2838), thickness = 1.dp)

                // 3. Central Phone Preview Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val phoneWidth = when {
                        isLandscape -> if (selectedDevice.isTablet) 580.dp else 500.dp
                        selectedDevice.isTablet -> 440.dp
                        else -> 310.dp
                    }
                    val phoneHeight = when {
                        isLandscape -> if (selectedDevice.isTablet) 360.dp else 290.dp
                        selectedDevice.isTablet -> 360.dp
                        else -> 590.dp
                    }

                    Surface(
                        modifier = Modifier
                            .width(phoneWidth)
                            .height(phoneHeight)
                            .clip(RoundedCornerShape(selectedDevice.cornerRadius))
                            .border(4.dp, Color(0xFF263238), RoundedCornerShape(selectedDevice.cornerRadius)),
                        color = Color.Black
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (!isScreenPoweredOn) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xFF030303))
                                        .clickable { isScreenPoweredOn = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = Color(0xFF37474F), modifier = Modifier.size(36.dp))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            "الشاشة متوقفة\nانقر للتشغيل",
                                            color = Color(0xFF546E7A),
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    // Status Bar
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(IosColors.Background)
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = currentTime,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )

                                        if (selectedDevice.cameraType == "PUNCH_HOLE") {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF000000))
                                                    .border(1.dp, Color(0xFF1E2838), CircleShape)
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Wifi, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                            Icon(Icons.Default.BatteryFull, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(14.dp))
                                        }
                                    }

                                    // Parsed Project Screen Area
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .background(Color(0xFF0E131F))
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 54.dp)
                                        ) {
                                            // Real Parsed App Top Bar
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = parsedUi.appTitle,
                                                    color = Color.White,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = if (isApkBuilt) Color(0xFF00E676).copy(alpha = 0.2f) else IosColors.Peach.copy(alpha = 0.2f)
                                                ) {
                                                    Text(
                                                        text = currentProject?.type?.displayName ?: "Compose",
                                                        color = if (isApkBuilt) Color(0xFF00E676) else IosColors.Peach,
                                                        fontSize = 9.sp,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }

                                            HorizontalDivider(color = Color(0xFF1E2838))
                                            Spacer(modifier = Modifier.height(8.dp))

                                            when (selectedAppNavTab) {
                                                0 -> {
                                                    // Live Project Parsed UI Render
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .verticalScroll(rememberScrollState()),
                                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Text(
                                                            text = "Activity: ${parsedUi.launcherActivity}",
                                                            color = Color(0xFF80D8FF),
                                                            fontSize = 10.sp,
                                                            fontFamily = FontFamily.Monospace
                                                        )

                                                        if (parsedUi.widgets.isEmpty()) {
                                                            Surface(
                                                                shape = RoundedCornerShape(8.dp),
                                                                color = IosColors.Surface,
                                                                modifier = Modifier.fillMaxWidth()
                                                            ) {
                                                                Text(
                                                                    text = "لم يُكتشف نص Text/Button/TextView بعد في ملفات المشروع (${files.size} ملفات). أضف عناصر Compose أو XML لرؤيتها هنا فوراً.",
                                                                    color = Color(0xFF90A4AE),
                                                                    fontSize = 11.sp,
                                                                    modifier = Modifier.padding(12.dp)
                                                                )
                                                            }
                                                        } else {
                                                            parsedUi.widgets.forEachIndexed { idx, w ->
                                                                when (w.kind) {
                                                                    "TEXT" -> {
                                                                        Surface(
                                                                            shape = RoundedCornerShape(8.dp),
                                                                            color = IosColors.Surface,
                                                                            modifier = Modifier.fillMaxWidth()
                                                                        ) {
                                                                            Column(modifier = Modifier.padding(10.dp)) {
                                                                                Text(w.label, color = Color.White, fontSize = 12.sp)
                                                                                Text(w.sourceFile, color = Color(0xFF546E7A), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                                                            }
                                                                        }
                                                                    }
                                                                    "BUTTON" -> {
                                                                        Button(
                                                                            onClick = {
                                                                                buttonPressCount++
                                                                                lastTappedWidget = w.label
                                                                            },
                                                                            colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                                                            modifier = Modifier.fillMaxWidth()
                                                                        ) {
                                                                            Text(w.label, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                                        }
                                                                    }
                                                                    "INPUT" -> {
                                                                        OutlinedTextField(
                                                                            value = inputStates[idx] ?: "",
                                                                            onValueChange = { inputStates[idx] = it },
                                                                            label = { Text(w.label, fontSize = 10.sp) },
                                                                            singleLine = true,
                                                                            textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 11.sp),
                                                                            modifier = Modifier.fillMaxWidth()
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }

                                                        if (lastTappedWidget != null) {
                                                            Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = Color(0xFF00E676).copy(alpha = 0.15f),
                                                                modifier = Modifier.fillMaxWidth()
                                                            ) {
                                                                Text(
                                                                    text = "نقر على [$lastTappedWidget] • عدد النقرات: $buttonPressCount",
                                                                    color = Color(0xFF00E676),
                                                                    fontSize = 10.sp,
                                                                    modifier = Modifier.padding(8.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                1 -> {
                                                    // Real Resources & Manifest Entries
                                                    LazyColumn(
                                                        modifier = Modifier.fillMaxSize(),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        item {
                                                            Text("strings.xml (${parsedUi.stringResources.size})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                        items(parsedUi.stringResources.entries.toList()) { (k, v) ->
                                                            Surface(shape = RoundedCornerShape(6.dp), color = IosColors.Surface, modifier = Modifier.fillMaxWidth()) {
                                                                Row(
                                                                    modifier = Modifier.padding(8.dp),
                                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                                ) {
                                                                    Text(k, color = IosColors.Peach, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                                    Text(v, color = Color.White, fontSize = 10.sp)
                                                                }
                                                            }
                                                        }
                                                        item {
                                                            Spacer(modifier = Modifier.height(6.dp))
                                                            Text("Permissions (${parsedUi.permissions.size})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                        items(parsedUi.permissions) { perm ->
                                                            Text("• $perm", color = Color(0xFF80D8FF), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                        }
                                                    }
                                                }
                                                2 -> {
                                                    // Project Build & Package Configuration
                                                    Column(
                                                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text("Project Specs & Build Output", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                        Surface(shape = RoundedCornerShape(8.dp), color = IosColors.Surface, modifier = Modifier.fillMaxWidth()) {
                                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                Text("Package: ${currentProject?.packageName ?: "-"}", color = Color(0xFF80D8FF), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                                Text("Min SDK: ${currentProject?.minSdk ?: 24} | Target SDK: ${currentProject?.targetSdk ?: 35}", color = Color(0xFFCFD8DC), fontSize = 10.sp)
                                                                Text("Project Files: ${files.size}", color = Color(0xFFCFD8DC), fontSize = 10.sp)
                                                                Text("Device Frame: ${selectedDevice.displayName} (${selectedDevice.density})", color = Color(0xFF90A4AE), fontSize = 10.sp)
                                                                val builtArtifact = lastBuildState?.lastArtifact
                                                                when {
                                                                    lastBuildState?.status == BuildStatus.SUCCESS && builtArtifact != null -> {
                                                                        val apkSize = runCatching { File(builtArtifact.filePath).length() }.getOrDefault(builtArtifact.sizeBytes)
                                                                        Text("Build Output: ${builtArtifact.fileName} ($apkSize B)", color = Color(0xFF00E676), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                                    }
                                                                    lastBuildState?.status == BuildStatus.FAILED -> {
                                                                        Text("Last Build Failed: ${lastBuildState.errorMessage ?: "Unknown error"}", color = Color(0xFFFF5252), fontSize = 10.sp)
                                                                    }
                                                                    else -> {
                                                                        Text("Build Status: لم يُبنَ APK بعد (اضغط تشغيل لبناء حزمة حقيقية)", color = Color(0xFFFFD54F), fontSize = 10.sp)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Box(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                                            NavigationBar(containerColor = IosColors.Surface, modifier = Modifier.height(46.dp)) {
                                                NavigationBarItem(
                                                    selected = selectedAppNavTab == 0,
                                                    onClick = { selectedAppNavTab = 0 },
                                                    icon = { Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                    label = { Text("Preview", fontSize = 9.sp) }
                                                )
                                                NavigationBarItem(
                                                    selected = selectedAppNavTab == 1,
                                                    onClick = { selectedAppNavTab = 1 },
                                                    icon = { Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                    label = { Text("Resources", fontSize = 9.sp) }
                                                )
                                                NavigationBarItem(
                                                    selected = selectedAppNavTab == 2,
                                                    onClick = { selectedAppNavTab = 2 },
                                                    icon = { Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                    label = { Text("Specs", fontSize = 9.sp) }
                                                )
                                            }
                                        }
                                    }

                                    // System Navigation Bar
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(IosColors.Background)
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { if (selectedAppNavTab > 0) selectedAppNavTab = 0 },
                                            modifier = Modifier.testTag("emulator_system_back")
                                        ) {
                                            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color(0xFF90A4AE), modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = { selectedAppNavTab = 0 },
                                            modifier = Modifier.testTag("emulator_system_home")
                                        ) {
                                            Icon(Icons.Default.Circle, contentDescription = "Home", tint = Color(0xFF90A4AE), modifier = Modifier.size(14.dp))
                                        }
                                        IconButton(
                                            onClick = { activeBottomSheet = "TELEMETRY" },
                                            modifier = Modifier.testTag("emulator_system_recents")
                                        ) {
                                            Icon(Icons.Default.Square, contentDescription = "Specs", tint = Color(0xFF90A4AE), modifier = Modifier.size(12.dp))
                                        }
                                    }
                                }
                            }

                            if (flashAlpha.value > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.White.copy(alpha = flashAlpha.value))
                                )
                            }
                        }
                    }
                }

                // 4. Bottom Sheet Controls / Profiles / Real Host Telemetry / Screenshot
                if (activeBottomSheet != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F1522), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                            .border(1.dp, Color(0xFF1E2838), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
                        color = Color(0xFF0F1522)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when (activeBottomSheet) {
                                        "PROFILES" -> "أبعاد إطار المعاينة (Preview Device Frames)"
                                        "CONTROLS" -> "أزرار التحكم بالمعاينة"
                                        "TELEMETRY" -> "معلومات الجهاز الفعلي والذاكرة (Real Host Telemetry)"
                                        "SCREENSHOT" -> "تم حفظ لقطة المعاينة PNG"
                                        else -> ""
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IosColors.Peach
                                )
                                IconButton(onClick = { activeBottomSheet = null }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            when (activeBottomSheet) {
                                "PROFILES" -> {
                                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(DeviceProfile.values().toList()) { profile ->
                                            val isCurrent = selectedDevice == profile
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isCurrent) IosColors.Peach.copy(alpha = 0.2f) else IosColors.Surface,
                                                border = androidx.compose.foundation.BorderStroke(1.dp, if (isCurrent) IosColors.Peach else Color(0xFF263238)),
                                                modifier = Modifier.fillMaxWidth().clickable {
                                                    selectedDevice = profile
                                                    activeBottomSheet = null
                                                }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(10.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column {
                                                        Text(profile.displayName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                        Text("الدقة: ${profile.resolution} • الكثافة: ${profile.density}", color = Color(0xFF90A4AE), fontSize = 10.sp)
                                                    }
                                                    if (isCurrent) {
                                                        Icon(Icons.Default.Check, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                "CONTROLS" -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = if (isScreenPoweredOn) Color(0xFF00E676) else Color(0xFFFF5252))
                                                Text("تشغيل شاشة المعاينة", color = Color.White, fontSize = 12.sp)
                                            }
                                            Switch(checked = isScreenPoweredOn, onCheckedChange = { isScreenPoweredOn = it })
                                        }

                                        Column {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("مستوى صوت المعاينة", color = Color.White, fontSize = 12.sp)
                                                Text("$volumeLevel%", color = IosColors.Peach, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                            }
                                            Slider(
                                                value = volumeLevel.toFloat(),
                                                onValueChange = { volumeLevel = it.toInt() },
                                                valueRange = 0f..100f,
                                                colors = SliderDefaults.colors(thumbColor = IosColors.Peach, activeTrackColor = IosColors.Peach)
                                            )
                                        }
                                    }
                                }

                                "TELEMETRY" -> {
                                    val runtime = Runtime.getRuntime()
                                    val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
                                    val maxMb = runtime.maxMemory() / (1024L * 1024L)
                                    val abis = runCatching { Build.SUPPORTED_ABIS.joinToString(", ") }.getOrDefault("arm64-v8a")
                                    val model = runCatching { "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})" }
                                        .getOrDefault("Android Runtime")

                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("الجهاز الفعلي: $model", color = Color(0xFFCFD8DC), fontSize = 11.sp)
                                        Text("المعماريات المدعومة (ABIs): $abis", color = Color(0xFFCFD8DC), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                        Text("ذاكرة JVM Heap الفعلية: $usedMb MB مستخدمة من $maxMb MB", color = Color(0xFF80D8FF), fontSize = 11.sp)
                                        Text("إطار المعاينة المحدد: ${selectedDevice.resolution} (${selectedDevice.density})", color = Color(0xFFCFD8DC), fontSize = 11.sp)
                                        Text(
                                            text = if (isApkBuilt) "حالة البناء: APK حقيقي جاهز" else "حالة البناء: معاينة تصميمية للكود والموارد",
                                            color = if (isApkBuilt) Color(0xFF00E676) else IosColors.Peach,
                                            fontSize = 11.sp
                                        )
                                    }
                                }

                                "SCREENSHOT" -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "تم تصدير صورة PNG حقيقية ($lastScreenshotBytes bytes):",
                                            color = Color(0xFF00E676),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = lastScreenshotPath ?: "",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        OutlinedButton(onClick = { activeBottomSheet = null }) {
                                            Text("إغلاق", color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun capturePreviewScreenshot(
    filesDir: File,
    device: DeviceProfile,
    parsedUi: ParsedProjectUi,
    packageName: String
): Pair<File, Long>? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(filesDir, "screenshots").apply { mkdirs() }
        val outFile = File(dir, "preview_${System.currentTimeMillis()}.png")

        val bmp = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF0E131F.toInt())

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF80D8FF.toInt()
            textSize = 24f
        }
        val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCFD8DC.toInt()
            textSize = 26f
        }

        canvas.drawText(parsedUi.appTitle, 40f, 90f, titlePaint)
        canvas.drawText("$packageName • ${device.displayName}", 40f, 135f, subPaint)

        var y = 210f
        parsedUi.widgets.take(12).forEach { w ->
            canvas.drawText("[${w.kind}] ${w.label}", 40f, y, itemPaint)
            y += 56f
        }

        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()
        outFile to outFile.length()
    }.getOrNull()
}

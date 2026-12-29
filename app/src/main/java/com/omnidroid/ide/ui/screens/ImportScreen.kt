package com.omnidroid.ide.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.omnidroid.ide.importer.ZipEntryInfo
import com.omnidroid.ide.ui.IDEViewModel
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.IosHeaderBar
import com.omnidroid.ide.ui.theme.LocalAppTheme
import kotlinx.coroutines.launch
import java.io.File

enum class ImportMode {
    DIRECTORY,
    ZIP
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    viewModel: IDEViewModel,
    onProjectImported: () -> Unit,
    onCancel: () -> Unit,
    bottomBarClearance: Dp = 96.dp
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isImporting by viewModel.isImporting.collectAsState()
    val theme = LocalAppTheme.current

    var selectedMode by remember { mutableStateOf(ImportMode.ZIP) }
    var inputPath by remember { mutableStateOf("") }
    var customProjectName by remember { mutableStateOf("") }

    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isErrorStatus by remember { mutableStateOf(false) }

    // ZIP Inspector & SAF URI state
    var selectedZipUri by remember { mutableStateOf<Uri?>(null) }
    var selectedZipDisplayName by remember { mutableStateOf("") }
    var showZipInspector by remember { mutableStateOf(false) }
    var inspectingEntries by remember { mutableStateOf<List<ZipEntryInfo>>(emptyList()) }
    var isInspecting by remember { mutableStateOf(false) }

    val safZipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedZipUri = uri
            val resolvedName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment ?: "project.zip"
            selectedZipDisplayName = resolvedName
            selectedMode = ImportMode.ZIP
            inputPath = "saf://$resolvedName"
            statusMessage = "تم اختيار الملف عبر النظام (SAF): $resolvedName"
            isErrorStatus = false
        }
    }

    // Initialize with a convenient path
    LaunchedEffect(Unit) {
        if (inputPath.isBlank()) {
            val defaultZip = File(context.cacheDir, "DemoComposeProject.zip")
            if (defaultZip.exists()) {
                inputPath = defaultZip.absolutePath
            } else {
                inputPath = "/storage/emulated/0/Download/MyProject.zip"
            }
        }
    }

    BackHandler(enabled = !isImporting) {
        onCancel()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        IosHeaderBar(
            title = "استيراد مشروع حقيقي",
            onBackClick = null
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomBarClearance),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mode Selector (Directory vs ZIP)
            item {
                Text(
                    text = "نوع المصدر المراد استيراده:",
                    style = MaterialTheme.typography.titleSmall,
                    color = IosColors.TextSecondary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(IosColors.CardBackground)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // ZIP Mode
                    Surface(
                        onClick = {
                            selectedMode = ImportMode.ZIP
                            if (!inputPath.endsWith(".zip") && inputPath.isNotBlank()) {
                                inputPath = "$inputPath.zip"
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedMode == ImportMode.ZIP) theme.accent else Color.Transparent,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Icon(
                                Icons.Default.Archive,
                                contentDescription = null,
                                tint = if (selectedMode == ImportMode.ZIP) theme.accentContent else IosColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ملف ZIP مضغوط",
                                color = if (selectedMode == ImportMode.ZIP) theme.accentContent else IosColors.TextSecondary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Directory Mode
                    Surface(
                        onClick = {
                            selectedMode = ImportMode.DIRECTORY
                            inputPath = inputPath.removeSuffix(".zip")
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedMode == ImportMode.DIRECTORY) theme.accent else Color.Transparent,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Icon(
                                Icons.Default.FolderOpen,
                                contentDescription = null,
                                tint = if (selectedMode == ImportMode.DIRECTORY) theme.accentContent else IosColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "مجلد كامل",
                                color = if (selectedMode == ImportMode.DIRECTORY) theme.accentContent else IosColors.TextSecondary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Path Input Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = IosColors.CardBackground,
                    border = androidx.compose.foundation.BorderStroke(1.dp, IosColors.CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = if (selectedMode == ImportMode.ZIP) "مسار ملف الـ ZIP في الهاتف:" else "مسار المجلد في الهاتف:",
                            color = IosColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = inputPath,
                            onValueChange = { inputPath = it },
                            placeholder = {
                                Text(
                                    if (selectedMode == ImportMode.ZIP) "/storage/emulated/0/Download/Project.zip"
                                    else "/storage/emulated/0/Download/MyProject",
                                    color = IosColors.TextTertiary,
                                    fontSize = 12.sp
                                )
                            },
                            trailingIcon = {
                                if (inputPath.isNotBlank()) {
                                    IconButton(onClick = { inputPath = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "مسح", tint = IosColors.TextTertiary)
                                    }
                                }
                            },
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = IosColors.TextPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = theme.accent,
                                unfocusedBorderColor = IosColors.CardBorder,
                                focusedContainerColor = IosColors.Surface,
                                unfocusedContainerColor = IosColors.Surface
                            ),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_path_input")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "مسارات سريعة للاختيار والتجربة:",
                            color = IosColors.TextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SuggestionChip(
                                onClick = {
                                    inputPath = if (selectedMode == ImportMode.ZIP)
                                        "/storage/emulated/0/Download/App.zip"
                                    else "/storage/emulated/0/Download/App"
                                },
                                label = { Text("Downloads", fontSize = 11.sp) },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = IosColors.Surface,
                                    labelColor = IosColors.TextPrimary
                                )
                            )

                            SuggestionChip(
                                onClick = {
                                    val projDir = File(context.filesDir, "projects")
                                    inputPath = if (selectedMode == ImportMode.ZIP)
                                        File(context.cacheDir, "DemoComposeProject.zip").absolutePath
                                    else projDir.absolutePath
                                },
                                label = { Text("Internal App", fontSize = 11.sp) },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = IosColors.Surface,
                                    labelColor = IosColors.TextPrimary
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (selectedMode == ImportMode.ZIP) {
                            Button(
                                onClick = {
                                    safZipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = theme.accent.copy(alpha = 0.16f),
                                    contentColor = theme.accent
                                ),
                                border = androidx.compose.foundation.BorderStroke(1.dp, theme.accent),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("saf_pick_zip_button")
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "اختيار ملف ZIP من الهاتف (SAF)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        // Demo generator button
                        OutlinedButton(
                            onClick = {
                                selectedZipUri = null
                                selectedZipDisplayName = ""
                                viewModel.generateDemoZipFile(context) { generatedPath ->
                                    if (generatedPath.isNotBlank()) {
                                        inputPath = generatedPath
                                        selectedMode = ImportMode.ZIP
                                        statusMessage = "تم إنشاء ملف ZIP تجريبي كامل بنجاح في الذاكرة المؤقتة!"
                                        isErrorStatus = false
                                        Toast.makeText(context, "تم تجهيز الأرشيف التجريبي", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, theme.accent.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = theme.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "توليد أرشيف ZIP تجريبي جاهز",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Optional Project Name Override
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = IosColors.CardBackground,
                    border = androidx.compose.foundation.BorderStroke(1.dp, IosColors.CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "اسم المشروع الجديد (اختياري):",
                            color = IosColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "اتركه فارغاً ليتم استخدام اسم المجلد أو الأرشيف تلقائياً",
                            color = IosColors.TextSecondary,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = customProjectName,
                            onValueChange = { customProjectName = it },
                            placeholder = { Text("مثال: MyCustomApp", color = IosColors.TextTertiary) },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = IosColors.TextPrimary),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = theme.accent,
                                unfocusedBorderColor = IosColors.CardBorder,
                                focusedContainerColor = IosColors.Surface,
                                unfocusedContainerColor = IosColors.Surface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Status Banner if any
            if (statusMessage != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isErrorStatus) Color(0xFF381414) else Color(0xFF142B1A),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isErrorStatus) Color(0xFFEF4444) else Color(0xFF22C55E)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isErrorStatus) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (isErrorStatus) Color(0xFFEF4444) else Color(0xFF22C55E)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = statusMessage!!,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Actions Area
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // If in ZIP mode, allow Inspecting before extract
                    if (selectedMode == ImportMode.ZIP) {
                        Button(
                            onClick = {
                                val safUri = selectedZipUri
                                if (safUri != null && inputPath.startsWith("saf://")) {
                                    coroutineScope.launch {
                                        isInspecting = true
                                        try {
                                            val entries = viewModel.inspectZipUri(context, safUri)
                                            inspectingEntries = entries
                                            showZipInspector = true
                                            statusMessage = null
                                        } catch (e: Exception) {
                                            statusMessage = "تعذر قراءة ملف الـ ZIP المختار: ${e.message}"
                                            isErrorStatus = true
                                        } finally {
                                            isInspecting = false
                                        }
                                    }
                                    return@Button
                                }
                                if (inputPath.isBlank()) {
                                    statusMessage = "يرجى إدخال مسار ملف ZIP أو اختياره عبر النظام أولاً"
                                    isErrorStatus = true
                                    return@Button
                                }
                                val file = File(inputPath)
                                if (!file.exists()) {
                                    statusMessage = "الملف غير موجود في المسار المحدد: $inputPath"
                                    isErrorStatus = true
                                    return@Button
                                }
                                coroutineScope.launch {
                                    isInspecting = true
                                    try {
                                        val entries = viewModel.inspectZip(inputPath)
                                        inspectingEntries = entries
                                        showZipInspector = true
                                        statusMessage = null
                                    } catch (e: Exception) {
                                        statusMessage = "تعذر قراءة ملف الـ ZIP: ${e.message}"
                                        isErrorStatus = true
                                    } finally {
                                        isInspecting = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = IosColors.CardBackgroundElevated,
                                contentColor = theme.accent
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, theme.accent),
                            shape = RoundedCornerShape(24.dp),
                            enabled = !isImporting && !isInspecting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("inspect_zip_button")
                        ) {
                            if (isInspecting) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = theme.accent, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "جاري فحص محتويات الأرشيف...",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "فحص محتويات الـ ZIP قبل الاستخراج",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Confirm Import Button
                    Button(
                        onClick = {
                            if (inputPath.isBlank()) {
                                statusMessage = "يرجى إدخال المسار المطلوب للاستيراد"
                                isErrorStatus = true
                                return@Button
                            }

                            if (selectedMode == ImportMode.ZIP) {
                                val safUri = selectedZipUri
                                if (safUri != null && inputPath.startsWith("saf://")) {
                                    viewModel.importProjectFromZipUri(
                                        context = context,
                                        uri = safUri,
                                        displayName = selectedZipDisplayName,
                                        customName = customProjectName.ifBlank { null }
                                    ) { success, msg ->
                                        statusMessage = msg
                                        isErrorStatus = !success
                                        if (success) {
                                            onProjectImported()
                                        }
                                    }
                                } else {
                                    viewModel.importProjectFromZip(
                                        zipPath = inputPath,
                                        customName = customProjectName.ifBlank { null }
                                    ) { success, msg ->
                                        statusMessage = msg
                                        isErrorStatus = !success
                                        if (success) {
                                            onProjectImported()
                                        }
                                    }
                                }
                            } else {
                                viewModel.importProjectFromDirectory(
                                    dirPath = inputPath,
                                    customName = customProjectName.ifBlank { null }
                                ) { success, msg ->
                                    statusMessage = msg
                                    isErrorStatus = !success
                                    if (success) {
                                        onProjectImported()
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.accent,
                            contentColor = theme.accentContent
                        ),
                        shape = RoundedCornerShape(24.dp),
                        enabled = !isImporting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("confirm_import_button")
                    ) {
                        if (isImporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = theme.accentContent,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "جاري الاستيراد وفك الضغط...",
                                color = theme.accentContent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (selectedMode == ImportMode.ZIP) "فك ضغط واستيراد ملف ZIP" else "استيراد المجلد المحدد مباشرة",
                                color = theme.accentContent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    // ================= ZIP ARCHIVE INSPECTOR MODAL =================
    if (showZipInspector) {
        Dialog(onDismissRequest = { showZipInspector = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = IosColors.CardBackground,
                border = androidx.compose.foundation.BorderStroke(1.dp, IosColors.CardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .imePadding()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "مستكشف محتويات ZIP",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = IosColors.TextPrimary
                            )
                            Text(
                                text = "${inspectingEntries.size} عناصر مضغوطة",
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.accent
                            )
                        }
                        IconButton(onClick = { showZipInspector = false }) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = IosColors.TextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = IosColors.CardBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    if (inspectingEntries.isEmpty()) {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("الأرشيف فارغ أو تعذر قراءة مداخله", color = IosColors.TextSecondary)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(
                                items = inspectingEntries,
                                key = { it.path },
                                contentType = { if (it.isDirectory) "zip_dir" else "zip_file" }
                            ) { entry ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = IosColors.Surface,
                                    border = androidx.compose.foundation.BorderStroke(0.5.dp, IosColors.CardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                                            contentDescription = null,
                                            tint = if (entry.isDirectory) theme.accent else IosColors.TextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.name,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 13.sp,
                                                color = IosColors.TextPrimary
                                            )
                                            Text(
                                                text = entry.path,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = IosColors.TextTertiary,
                                                maxLines = 1
                                            )
                                        }
                                        if (!entry.isDirectory) {
                                            Text(
                                                text = "${(entry.size / 1024).coerceAtLeast(1)} KB",
                                                fontSize = 11.sp,
                                                color = IosColors.TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            showZipInspector = false
                            val safUri = selectedZipUri
                            if (safUri != null && inputPath.startsWith("saf://")) {
                                viewModel.importProjectFromZipUri(
                                    context = context,
                                    uri = safUri,
                                    displayName = selectedZipDisplayName,
                                    customName = customProjectName.ifBlank { null }
                                ) { success, msg ->
                                    statusMessage = msg
                                    isErrorStatus = !success
                                    if (success) {
                                        onProjectImported()
                                    }
                                }
                            } else {
                                viewModel.importProjectFromZip(
                                    zipPath = inputPath,
                                    customName = customProjectName.ifBlank { null }
                                ) { success, msg ->
                                    statusMessage = msg
                                    isErrorStatus = !success
                                    if (success) {
                                        onProjectImported()
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.accent,
                            contentColor = theme.accentContent
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("extract_and_import_modal_button")
                    ) {
                        Icon(Icons.Default.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "استخراج واستيراد المشروع",
                            color = theme.accentContent,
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
}

package com.omnidroid.ide.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.terminal.BuildLogEntry
import com.omnidroid.ide.terminal.BuildLogLevel
import com.omnidroid.ide.terminal.BuildLogViewModel
import com.omnidroid.ide.terminal.ConsoleViewModel
import com.omnidroid.ide.terminal.LogLevel
import com.omnidroid.ide.terminal.LogcatCategory
import com.omnidroid.ide.terminal.LogcatEntry
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.StudioEmptyState
import com.omnidroid.ide.ui.theme.StudioShapes
import com.omnidroid.ide.ui.theme.copyTextToClipboard

@Composable
fun LogcatPanel(
    viewModel: ConsoleViewModel,
    logcatEntries: List<LogcatEntry>,
    isStreaming: Boolean,
    levelFilter: LogLevel,
    searchQuery: String,
    isAutoScroll: Boolean,
    selectedTagFilter: String?,
    logcatCategory: LogcatCategory,
    listState: LazyListState,
    onNavigateToFileLine: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val filteredLogs = remember(logcatEntries, levelFilter, searchQuery, selectedTagFilter, logcatCategory) {
        logcatEntries.filter { entry ->
            val levelOk = entry.level.ordinal >= levelFilter.ordinal
            val tagOk = selectedTagFilter == null || entry.tag.equals(selectedTagFilter, ignoreCase = true)
            val categoryOk = when (logcatCategory) {
                LogcatCategory.ALL -> true
                LogcatCategory.APP_ONLY -> entry.pid == android.os.Process.myPid() ||
                    entry.process.contains("omnidroid") ||
                    entry.tag in listOf("OkHttp", "BuildManager", "AAPT2", "RealDependencyResolver", "BuildSync", "Git", "SdkManager", "TestRunner")
                LogcatCategory.SYSTEM_EVENTS -> entry.isSystemEvent ||
                    entry.tag in listOf("ActivityManager", "WindowManager", "PowerManager", "Choreographer", "InputDispatcher")
                LogcatCategory.STACK_TRACES -> entry.isStackTrace || entry.level == LogLevel.ERROR || entry.message.contains("Exception")
            }
            val searchOk = searchQuery.isBlank() ||
                entry.tag.contains(searchQuery, true) ||
                entry.message.contains(searchQuery, true) ||
                entry.pid.toString().contains(searchQuery) ||
                entry.process.contains(searchQuery, true)
            levelOk && tagOk && categoryOk && searchOk
        }
    }

    Column(modifier = modifier.fillMaxWidth().background(IosColors.Background)) {
        // Toolbar: Stream toggle, Clear, Auto-scroll, Copy, Search field
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(IosColors.Surface)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { viewModel.toggleLogcatStream() },
                modifier = Modifier.testTag("logcat_stream_toggle")
            ) {
                Icon(
                    if (isStreaming) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isStreaming) "إيقاف البث مؤقتاً" else "استئناف البث",
                    tint = if (isStreaming) IosColors.Success else Color(0xFFFFB300),
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = { viewModel.clearLogcat() },
                modifier = Modifier.testTag("logcat_clear")
            ) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "مسح Logcat",
                    tint = IosColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = { viewModel.toggleLogcatAutoScroll() },
                modifier = Modifier.testTag("logcat_autoscroll")
            ) {
                Icon(
                    Icons.Default.VerticalAlignBottom,
                    contentDescription = "تمرير تلقائي",
                    tint = if (isAutoScroll) IosColors.Peach else IosColors.TextTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = {
                    val text = filteredLogs.joinToString("\n") { "${it.timestamp} ${it.pid} ${it.level.short}/${it.tag}: ${it.message}" }
                    copyTextToClipboard(context, "OmniDroid Logcat", text, "تم نسخ سجلات Logcat (${filteredLogs.size})")
                },
                enabled = filteredLogs.isNotEmpty(),
                modifier = Modifier.testTag("copy_logcat_button")
            ) {
                Icon(
                    Icons.Default.ContentCopy,
                    contentDescription = "نسخ Logcat",
                    tint = if (filteredLogs.isNotEmpty()) IosColors.TextSecondary else IosColors.TextTertiary.copy(alpha = 0.4f),
                    modifier = Modifier.size(18.dp)
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setLogcatQuery(it) },
                placeholder = { Text("تصفية tag / رسالة / pid...", color = IosColors.TextTertiary, fontSize = 11.sp) },
                textStyle = TextStyle(color = IosColors.TextPrimary, fontSize = 11.sp),
                singleLine = true,
                shape = StudioShapes.InputPill,
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setLogcatQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "مسح", tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = IosColors.Peach,
                    unfocusedBorderColor = IosColors.CardBorder,
                    focusedContainerColor = IosColors.CardBackground,
                    unfocusedContainerColor = IosColors.CardBackground,
                    cursorColor = IosColors.Peach
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
                    .testTag("logcat_search_input")
            )
        }

        // Category Selector Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(IosColors.Surface.copy(alpha = 0.7f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LogcatCategory.values().forEach { cat ->
                val isChosen = logcatCategory == cat
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { viewModel.setLogcatCategory(cat) },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = StudioShapes.Chip,
                        color = if (isChosen) IosColors.Peach else IosColors.CardBackground,
                        border = if (isChosen) null else BorderStroke(0.75.dp, IosColors.CardBorder)
                    ) {
                        Text(
                            text = cat.title,
                            fontSize = 11.sp,
                            fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                            color = if (isChosen) IosColors.AccentContent else IosColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Level and Tag filter chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(IosColors.Background)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LogLevel.values().forEach { lvl ->
                val isSelected = levelFilter == lvl
                val levelColor = when (lvl) {
                    LogLevel.ERROR, LogLevel.ASSERT -> Color(0xFFFF5252)
                    LogLevel.WARN -> Color(0xFFFFD740)
                    LogLevel.INFO -> Color(0xFF00E676)
                    LogLevel.DEBUG -> Color(0xFF80D8FF)
                    LogLevel.VERBOSE -> IosColors.TextSecondary
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { viewModel.setLogcatFilter(lvl) },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = StudioShapes.Chip,
                        color = if (isSelected) levelColor else IosColors.CardBackground,
                        border = if (isSelected) null else BorderStroke(0.75.dp, IosColors.CardBorder)
                    ) {
                        Text(
                            text = lvl.short,
                            style = TextStyle(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color(0xFF1A1208) else levelColor
                            ),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            val commonTags = listOf("All", "OmniDroidIDE", "ComposeUI", "ActivityManager", "RenderThread")
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(commonTags) { tag ->
                    val isSelected = if (tag == "All") selectedTagFilter == null else selectedTagFilter == tag
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { viewModel.setSelectedTagFilter(if (tag == "All") null else tag) },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = StudioShapes.Chip,
                            color = if (isSelected) IosColors.Peach.copy(alpha = 0.18f) else IosColors.CardBackground,
                            border = BorderStroke(0.75.dp, if (isSelected) IosColors.Peach else IosColors.CardBorder)
                        ) {
                            Text(
                                text = tag,
                                style = TextStyle(
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) IosColors.Peach else IosColors.TextSecondary
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = IosColors.Divider, thickness = 0.75.dp)

        // Logcat list
        if (filteredLogs.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                StudioEmptyState(
                    icon = Icons.Default.ViewStream,
                    title = if (logcatEntries.isEmpty()) "في انتظار السجلات..." else "لا توجد سجلات مطابقة",
                    subtitle = if (logcatEntries.isEmpty()) "ستظهر سجلات التطبيق والنظام فور صدورها." else "جرّب تعديل الفلتر أو نص البحث.",
                    actionLabel = if (searchQuery.isNotBlank() || selectedTagFilter != null || levelFilter != LogLevel.VERBOSE) "إعادة ضبط الفلاتر" else null,
                    onAction = if (searchQuery.isNotBlank() || selectedTagFilter != null || levelFilter != LogLevel.VERBOSE) {
                        {
                            viewModel.setLogcatQuery("")
                            viewModel.setSelectedTagFilter(null)
                            viewModel.setLogcatFilter(LogLevel.VERBOSE)
                            viewModel.setLogcatCategory(LogcatCategory.ALL)
                        }
                    } else null
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                itemsIndexed(
                    items = filteredLogs,
                    key = { idx, item -> "${item.timestamp}_${item.tag}_${item.message.hashCode()}_$idx" },
                    contentType = { _, item -> if (item.isStackTrace) "logcat_trace" else "logcat_row" }
                ) { _, item ->
                    val color = when (item.level) {
                        LogLevel.ERROR, LogLevel.ASSERT -> Color(0xFFFF5252)
                        LogLevel.WARN -> Color(0xFFFFD740)
                        LogLevel.INFO -> Color(0xFF00E676)
                        LogLevel.DEBUG -> Color(0xFF80D8FF)
                        LogLevel.VERBOSE -> IosColors.TextSecondary
                    }

                    if (item.isStackTrace) {
                        val clickableErr = remember(item.message) { viewModel.parseClickableError(item.message) }
                        Surface(
                            shape = StudioShapes.Card,
                            color = Color(0xFFFF5252).copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clickable(enabled = clickableErr != null) {
                                    if (clickableErr != null) onNavigateToFileLine(clickableErr.fileName, clickableErr.line)
                                }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.BugReport, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("CRASH / STACK TRACE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF5252))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("${item.timestamp} • PID: ${item.pid}", fontSize = 9.sp, color = IosColors.TextSecondary, fontFamily = FontFamily.Monospace)
                                    }
                                    if (clickableErr != null) {
                                        Surface(
                                            shape = StudioShapes.Chip,
                                            color = Color(0xFFFF5252).copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = "سطر ${clickableErr.line} ↗",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFFF5252),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = item.message,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp,
                                        color = IosColors.TextPrimary
                                    )
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clickable { viewModel.setSelectedTagFilter(item.tag) },
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "${item.timestamp} ",
                                style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = IosColors.TextTertiary)
                            )
                            Text(
                                text = "${item.pid} ",
                                style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = IosColors.TextSecondary)
                            )
                            if (item.isSystemEvent) {
                                Surface(
                                    shape = StudioShapes.Chip,
                                    color = IosColors.Peach.copy(alpha = 0.16f),
                                    modifier = Modifier.padding(end = 4.dp)
                                ) {
                                    Text(
                                        text = "SYS",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IosColors.Peach,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${item.level.short}/${item.tag}: ",
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = color
                                )
                            )
                            Text(
                                text = item.message,
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = IosColors.TextPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DiagnosticsPanel(
    diagnostics: List<Diagnostic>,
    onNavigateToFileLine: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (diagnostics.isEmpty()) {
        Box(
            modifier = modifier.fillMaxWidth().background(IosColors.Background),
            contentAlignment = Alignment.Center
        ) {
            StudioEmptyState(
                icon = Icons.Default.CheckCircle,
                iconTint = IosColors.Success,
                title = "لا توجد أخطاء نحوية!",
                subtitle = "شجرة الشيفرة المصدرية نظيفة بالكامل وجاهزة للبناء."
            )
        }
    } else {
        LazyColumn(
            modifier = modifier
                .fillMaxWidth()
                .background(IosColors.Background)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                items = diagnostics,
                key = { idx, diag -> "${diag.line}_${diag.column}_${diag.message.hashCode()}_$idx" },
                contentType = { _, _ -> "diagnostic_card" }
            ) { _, diag ->
                val color = if (diag.severity == DiagnosticSeverity.ERROR) Color(0xFFFF5252) else Color(0xFFFFB300)
                Surface(
                    shape = StudioShapes.Card,
                    color = IosColors.CardBackground,
                    border = BorderStroke(0.75.dp, color.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToFileLine("", diag.line) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (diag.severity == DiagnosticSeverity.ERROR) Icons.Default.Cancel else Icons.Default.Warning,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "السطر ${diag.line}، العمود ${diag.column}: ${diag.message}",
                                style = TextStyle(color = IosColors.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 12.sp)
                            )
                            if (diag.quickFix != null) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "إصلاح مقترح: ${diag.quickFix}",
                                    style = TextStyle(color = IosColors.Peach, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BuildLogPanel(
    buildLogViewModel: BuildLogViewModel,
    buildLogEntries: List<BuildLogEntry>,
    activeBuildFilter: BuildLogLevel?,
    buildSearchQuery: String,
    buildErrorCount: Int,
    buildWarnCount: Int,
    listState: LazyListState,
    onNavigateToFileLine: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val filteredLogs = remember(buildLogEntries, activeBuildFilter, buildSearchQuery) {
        buildLogViewModel.getFilteredLogs()
    }

    Column(modifier = modifier.fillMaxWidth().background(IosColors.Background)) {
        // Filter bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(IosColors.Surface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val levels = listOf(null) + BuildLogLevel.values().toList()
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                items(levels) { lvl ->
                    val isSelected = activeBuildFilter == lvl
                    val label = lvl?.label ?: "ALL"
                    val color = lvl?.composeColor ?: IosColors.Peach

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { buildLogViewModel.setFilter(lvl) }
                            .testTag("filter_build_log_$label"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = StudioShapes.Chip,
                            color = if (isSelected) color else IosColors.CardBackground,
                            border = if (isSelected) null else BorderStroke(0.75.dp, IosColors.CardBorder)
                        ) {
                            Text(
                                text = label,
                                style = TextStyle(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color(0xFF1A1208) else color
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = {
                    val text = filteredLogs.joinToString("\n") { "${it.formattedTime} [${it.level.label}] ${it.message}" }
                    copyTextToClipboard(context, "OmniDroid Build Log", text, "تم نسخ سجل البناء (${filteredLogs.size})")
                },
                enabled = filteredLogs.isNotEmpty(),
                modifier = Modifier.testTag("copy_build_log_button")
            ) {
                Icon(
                    Icons.Default.ContentCopy,
                    contentDescription = "نسخ سجل البناء",
                    tint = if (filteredLogs.isNotEmpty()) IosColors.TextSecondary else IosColors.TextTertiary.copy(alpha = 0.4f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Instant Search Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(IosColors.Surface)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = buildSearchQuery,
                onValueChange = { buildLogViewModel.setSearchQuery(it) },
                placeholder = { Text("بحث في سجل البناء...", color = IosColors.TextTertiary, fontSize = 11.sp) },
                textStyle = TextStyle(color = IosColors.TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                singleLine = true,
                shape = StudioShapes.InputPill,
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
                },
                trailingIcon = {
                    if (buildSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { buildLogViewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "مسح البحث", tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = IosColors.Peach,
                    unfocusedBorderColor = IosColors.CardBorder,
                    focusedContainerColor = IosColors.CardBackground,
                    unfocusedContainerColor = IosColors.CardBackground,
                    cursorColor = IosColors.Peach
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_build_log_input")
            )
        }

        // Build Summary Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(IosColors.CardBackground)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (buildErrorCount > 0) {
                    Surface(
                        shape = StudioShapes.Chip,
                        color = Color(0xFFFF5252).copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Cancel, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("$buildErrorCount أخطاء", color = Color(0xFFFF5252), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (buildWarnCount > 0) {
                    Surface(
                        shape = StudioShapes.Chip,
                        color = Color(0xFFFFD54F).copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("$buildWarnCount تحذيرات", color = Color(0xFFFFD54F), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(
                    text = "${filteredLogs.size}/${buildLogEntries.size} سطر",
                    color = IosColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Text(
                text = "OmniDroid Build Engine",
                color = IosColors.Peach,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
        }

        HorizontalDivider(color = IosColors.Divider, thickness = 0.75.dp)

        if (filteredLogs.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                StudioEmptyState(
                    icon = if (buildSearchQuery.isNotBlank()) Icons.Default.SearchOff else Icons.Default.Build,
                    title = if (buildLogEntries.isEmpty()) "سجل البناء فارغ" else "لا توجد أسطر مطابقة",
                    subtitle = if (buildLogEntries.isEmpty()) "ابدأ عملية بناء لعرض مخرجات Gradle و Cargo هنا." else "جرّب تغيير مستوى التصفية أو عبارة البحث.",
                    actionLabel = if (buildSearchQuery.isNotBlank() || activeBuildFilter != null) "إظهار الكل" else null,
                    onAction = if (buildSearchQuery.isNotBlank() || activeBuildFilter != null) {
                        {
                            buildLogViewModel.setSearchQuery("")
                            buildLogViewModel.setFilter(null)
                        }
                    } else null
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                itemsIndexed(
                    items = filteredLogs,
                    key = { idx, entry -> "${entry.id}_$idx" },
                    contentType = { _, _ -> "build_log_row" }
                ) { _, entry ->
                    val isClickable = entry.file != null && entry.line != null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = isClickable) {
                                if (entry.file != null && entry.line != null) {
                                    onNavigateToFileLine(entry.file, entry.line)
                                }
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = entry.formattedTime,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = IosColors.TextTertiary
                            ),
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Surface(
                            shape = StudioShapes.Chip,
                            color = entry.level.composeColor.copy(alpha = 0.18f),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(
                                text = entry.level.label.take(4),
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = entry.level.composeColor
                                ),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = entry.message,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = entry.level.composeColor,
                                textDecoration = if (isClickable) TextDecoration.Underline else null
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

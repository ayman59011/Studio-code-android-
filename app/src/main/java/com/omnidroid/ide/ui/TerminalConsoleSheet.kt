package com.omnidroid.ide.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.omnidroid.ide.compiler.BuildOrchestrator
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.network.NetworkInspectorViewModel
import com.omnidroid.ide.network.NetworkTrafficInspector
import com.omnidroid.ide.profiler.PerformanceProfilerView
import com.omnidroid.ide.profiler.ProfilerViewModel
import com.omnidroid.ide.terminal.BuildLogViewModel
import com.omnidroid.ide.terminal.ConsoleViewModel
import com.omnidroid.ide.testing.TestExecutionDashboard
import com.omnidroid.ide.testing.TestRunnerViewModel
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.StudioShapes
import com.omnidroid.ide.ui.theme.copyTextToClipboard

@Composable
fun TerminalConsoleSheet(
    viewModel: ConsoleViewModel,
    buildLogViewModel: BuildLogViewModel = viewModel(),
    profilerViewModel: ProfilerViewModel? = null,
    testRunnerViewModel: TestRunnerViewModel? = null,
    networkInspectorViewModel: NetworkInspectorViewModel? = null,
    currentProject: IdeProject?,
    currentFiles: List<IdeFile>,
    diagnostics: List<Diagnostic>,
    buildOrchestrator: BuildOrchestrator?,
    onNavigateToFileLine: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Terminal, 1: Logcat, 2: Diagnostics, 3: Build Log, 4: Profiler, 5: Tests, 6: Network
    var showTerminalSearch by remember { mutableStateOf(false) }
    var showTerminalHistory by remember { mutableStateOf(false) }

    val terminalLines by viewModel.terminalLines.collectAsState()
    val commandHistory by viewModel.commandHistory.collectAsState()
    val terminalSearchQuery by viewModel.terminalSearchQuery.collectAsState()
    val isTerminalAutoScroll by viewModel.isTerminalAutoScroll.collectAsState()

    val logcatEntries by viewModel.logcatEntries.collectAsState()
    val isStreaming by viewModel.isLogcatStreaming.collectAsState()
    val levelFilter by viewModel.logcatLevelFilter.collectAsState()
    val searchQuery by viewModel.logcatQuery.collectAsState()
    val isLogcatAutoScroll by viewModel.isLogcatAutoScroll.collectAsState()
    val selectedTagFilter by viewModel.selectedTagFilter.collectAsState()
    val logcatCategory by viewModel.logcatCategory.collectAsState()

    val buildLogEntries by buildLogViewModel.logEntries.collectAsState()
    val activeBuildFilter by buildLogViewModel.activeFilter.collectAsState()
    val buildSearchQuery by buildLogViewModel.searchQuery.collectAsState()
    val isBuildAutoScroll by buildLogViewModel.isAutoScroll.collectAsState()
    val buildErrorCount by buildLogViewModel.errorCount.collectAsState()
    val buildWarnCount by buildLogViewModel.warnCount.collectAsState()

    val terminalListState = rememberLazyListState()
    val buildLogListState = rememberLazyListState()
    val logcatListState = rememberLazyListState()

    LaunchedEffect(selectedTab, buildLogEntries.size, isBuildAutoScroll) {
        if (selectedTab == 3 && isBuildAutoScroll && buildLogEntries.isNotEmpty() && !buildLogListState.isScrollInProgress) {
            buildLogListState.animateScrollToItem(buildLogEntries.size - 1)
        }
    }

    LaunchedEffect(selectedTab, logcatEntries.size, isLogcatAutoScroll) {
        if (selectedTab == 1 && isLogcatAutoScroll && logcatEntries.isNotEmpty() && !logcatListState.isScrollInProgress) {
            logcatListState.animateScrollToItem(logcatEntries.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(IosColors.Background)
    ) {
        // Full-width Theme-linked Console Header Tabs with 48.dp touch targets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(IosColors.Surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabButton("Terminal", 0, selectedTab, Icons.Default.Terminal) { selectedTab = 0 }
            TabButton(
                if (buildErrorCount > 0) "Build Log ($buildErrorCount)" else "Build Log",
                3,
                selectedTab,
                if (buildErrorCount > 0) Icons.Default.ErrorOutline else Icons.Default.Build
            ) { selectedTab = 3 }
            TabButton("Logcat", 1, selectedTab, Icons.Default.ViewStream) { selectedTab = 1 }
            TabButton(
                "Diagnostics (${diagnostics.size})",
                2,
                selectedTab,
                if (diagnostics.any { it.severity == DiagnosticSeverity.ERROR }) Icons.Default.Error else Icons.Default.CheckCircle
            ) { selectedTab = 2 }
            TabButton("Profiler", 4, selectedTab, Icons.Default.Speed) { selectedTab = 4 }
            TabButton("Tests", 5, selectedTab, Icons.Default.FactCheck) { selectedTab = 5 }
            TabButton("Network", 6, selectedTab, Icons.Default.Http) { selectedTab = 6 }
        }

        // Contextual Action Strip (gives tabs full width on phones & keeps all controls 48.dp)
        if (selectedTab == 0 || selectedTab == 3 || selectedTab == 1) {
            HorizontalDivider(color = IosColors.Divider, thickness = 0.5.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(IosColors.Surface.copy(alpha = 0.9f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (selectedTab) {
                    0 -> {
                        IconButton(
                            onClick = { showTerminalSearch = !showTerminalSearch },
                            modifier = Modifier.testTag("terminal_search_toggle")
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = "بحث في الطرفية",
                                tint = if (showTerminalSearch || terminalSearchQuery.isNotBlank()) IosColors.Peach else IosColors.TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { showTerminalHistory = !showTerminalHistory },
                            modifier = Modifier.testTag("terminal_history_button")
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = "سجل الأوامر",
                                tint = if (showTerminalHistory) IosColors.Peach else IosColors.TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val textToCopy = if (terminalSearchQuery.isBlank()) {
                                    terminalLines.joinToString("\n")
                                } else {
                                    terminalLines.filter { it.contains(terminalSearchQuery, ignoreCase = true) }.joinToString("\n")
                                }
                                copyTextToClipboard(context, "OmniDroid Terminal", textToCopy, "تم نسخ مخرجات الطرفية")
                            },
                            enabled = terminalLines.isNotEmpty(),
                            modifier = Modifier.testTag("copy_terminal_button")
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "نسخ مخرجات الطرفية",
                                tint = if (terminalLines.isNotEmpty()) IosColors.TextSecondary else IosColors.TextTertiary.copy(alpha = 0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.toggleTerminalAutoScroll() },
                            modifier = Modifier.testTag("terminal_autoscroll_button")
                        ) {
                            Icon(
                                if (isTerminalAutoScroll) Icons.Default.VerticalAlignBottom else Icons.Default.VerticalAlignCenter,
                                contentDescription = "تمرير تلقائي",
                                tint = if (isTerminalAutoScroll) IosColors.Peach else IosColors.TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.clearTerminal() },
                            modifier = Modifier.testTag("clear_terminal_button")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "مسح الطرفية", tint = IosColors.TextSecondary, modifier = Modifier.size(19.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${terminalLines.size} سطر • ${commandHistory.size} أمر",
                            fontSize = 11.sp,
                            color = IosColors.TextTertiary
                        )
                    }

                    3 -> {
                        IconButton(
                            onClick = { buildLogViewModel.toggleAutoScroll() },
                            modifier = Modifier.testTag("autoscroll_build_log_button")
                        ) {
                            Icon(
                                if (isBuildAutoScroll) Icons.Default.VerticalAlignBottom else Icons.Default.VerticalAlignCenter,
                                contentDescription = "تمرير تلقائي",
                                tint = if (isBuildAutoScroll) IosColors.Peach else IosColors.TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { buildLogViewModel.clearLogs() },
                            modifier = Modifier.testTag("clear_build_log_button")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "مسح سجل البناء", tint = IosColors.TextSecondary, modifier = Modifier.size(19.dp))
                        }
                    }

                    1 -> {
                        IconButton(onClick = { viewModel.toggleLogcatStream() }) {
                            Icon(
                                if (isStreaming) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isStreaming) "إيقاف مؤقت" else "استئناف",
                                tint = if (isStreaming) IosColors.Success else Color(0xFFFFB300),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = { viewModel.clearLogcat() }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "مسح Logcat", tint = IosColors.TextSecondary, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = IosColors.Divider, thickness = 0.75.dp)

        when (selectedTab) {
            0 -> TerminalShellPanel(
                viewModel = viewModel,
                terminalLines = terminalLines,
                commandHistory = commandHistory,
                searchQuery = terminalSearchQuery,
                isAutoScroll = isTerminalAutoScroll,
                showSearch = showTerminalSearch,
                showHistory = showTerminalHistory,
                listState = terminalListState,
                currentProject = currentProject,
                currentFiles = currentFiles,
                buildOrchestrator = buildOrchestrator,
                onNavigateToFileLine = onNavigateToFileLine,
                onCloseHistory = { showTerminalHistory = false },
                modifier = Modifier.weight(1f)
            )

            1 -> LogcatPanel(
                viewModel = viewModel,
                logcatEntries = logcatEntries,
                isStreaming = isStreaming,
                levelFilter = levelFilter,
                searchQuery = searchQuery,
                isAutoScroll = isLogcatAutoScroll,
                selectedTagFilter = selectedTagFilter,
                logcatCategory = logcatCategory,
                listState = logcatListState,
                onNavigateToFileLine = onNavigateToFileLine,
                modifier = Modifier.weight(1f)
            )

            2 -> DiagnosticsPanel(
                diagnostics = diagnostics,
                onNavigateToFileLine = onNavigateToFileLine,
                modifier = Modifier.weight(1f)
            )

            3 -> BuildLogPanel(
                buildLogViewModel = buildLogViewModel,
                buildLogEntries = buildLogEntries,
                activeBuildFilter = activeBuildFilter,
                buildSearchQuery = buildSearchQuery,
                buildErrorCount = buildErrorCount,
                buildWarnCount = buildWarnCount,
                listState = buildLogListState,
                onNavigateToFileLine = onNavigateToFileLine,
                modifier = Modifier.weight(1f)
            )

            4 -> {
                val vm: ProfilerViewModel = profilerViewModel ?: viewModel()
                PerformanceProfilerView(
                    viewModel = vm,
                    modifier = Modifier.weight(1f)
                )
            }

            5 -> {
                val vm: TestRunnerViewModel = testRunnerViewModel ?: viewModel()
                TestExecutionDashboard(
                    viewModel = vm,
                    projectFiles = currentFiles,
                    onNavigateToFileLine = onNavigateToFileLine,
                    modifier = Modifier.weight(1f)
                )
            }

            6 -> {
                val vm: NetworkInspectorViewModel = networkInspectorViewModel ?: viewModel()
                NetworkTrafficInspector(
                    viewModel = vm,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TabButton(
    title: String,
    index: Int,
    selectedIndex: Int,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val isSelected = index == selectedIndex
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = StudioShapes.Chip,
            color = if (isSelected) IosColors.Peach.copy(alpha = 0.16f) else Color.Transparent
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (isSelected) IosColors.Peach else IosColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = title,
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) IosColors.TextPrimary else IosColors.TextSecondary
                    )
                )
            }
        }
    }
}

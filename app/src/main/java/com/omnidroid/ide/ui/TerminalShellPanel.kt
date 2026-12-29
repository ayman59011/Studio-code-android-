package com.omnidroid.ide.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.compiler.BuildOrchestrator
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.terminal.ConsoleViewModel
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.StudioEmptyState
import com.omnidroid.ide.ui.theme.StudioShapes

@Composable
fun TerminalShellPanel(
    viewModel: ConsoleViewModel,
    terminalLines: List<String>,
    commandHistory: List<String>,
    searchQuery: String,
    isAutoScroll: Boolean,
    showSearch: Boolean,
    showHistory: Boolean,
    listState: LazyListState,
    currentProject: IdeProject?,
    currentFiles: List<IdeFile>,
    buildOrchestrator: BuildOrchestrator?,
    onNavigateToFileLine: (String, Int) -> Unit,
    onCloseHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var commandInput by remember { mutableStateOf("") }
    // -1 means not browsing history; 0 is newest entry, size-1 is oldest
    var historyCursor by remember(commandHistory.size) { mutableIntStateOf(-1) }

    val filteredLines = remember(terminalLines, searchQuery) {
        if (searchQuery.isBlank()) terminalLines
        else terminalLines.filter { it.contains(searchQuery, ignoreCase = true) }
    }

    LaunchedEffect(filteredLines.size, isAutoScroll, searchQuery) {
        if (isAutoScroll && searchQuery.isBlank() && filteredLines.isNotEmpty() && !listState.isScrollInProgress) {
            listState.animateScrollToItem(filteredLines.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(IosColors.Background)
    ) {
        // Quick Action Chips (Android / Rust aware)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(IosColors.Surface)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isRustProject = currentProject?.type?.isRustProject == true ||
                currentFiles.any { it.name == "Cargo.toml" || it.name.endsWith(".rs") }
            val actions = if (isRustProject) {
                listOf("cargo check", "cargo test", "cargo build", "rustc", "deps", "lint", "ver", "clean", "tree", "help")
            } else {
                listOf("build", "br", "ba", "lint", "deps", "s", "ver", "clean", "tree", "help")
            }
            items(actions) { act ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable {
                            viewModel.executeCommand(act, currentProject, currentFiles, buildOrchestrator, onNavigateToFileLine)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = StudioShapes.Chip,
                        color = IosColors.CardBackground,
                        border = BorderStroke(0.75.dp, IosColors.CardBorder)
                    ) {
                        Text(
                            text = act,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = IosColors.Peach,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Expandable Instant Search Bar
        AnimatedVisibility(visible = showSearch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(IosColors.Surface)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.setTerminalSearchQuery(it) },
                    placeholder = { Text("بحث في مخرجات الطرفية...", color = IosColors.TextTertiary, fontSize = 11.sp) },
                    textStyle = TextStyle(color = IosColors.TextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                    singleLine = true,
                    shape = StudioShapes.InputPill,
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.setTerminalSearchQuery("") },
                                modifier = Modifier.testTag("terminal_search_clear")
                            ) {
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
                        .weight(1f)
                        .testTag("terminal_search_input")
                )
                if (searchQuery.isNotBlank()) {
                    Surface(
                        shape = StudioShapes.Chip,
                        color = IosColors.Peach.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "${filteredLines.size}/${terminalLines.size}",
                            color = IosColors.Peach,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Expandable Command History Panel
        AnimatedVisibility(visible = showHistory) {
            Surface(
                color = IosColors.Surface,
                shape = StudioShapes.Card,
                border = BorderStroke(0.75.dp, IosColors.CardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("terminal_history_panel")
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.History, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "سجل الأوامر (${commandHistory.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = IosColors.TextPrimary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (commandHistory.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        viewModel.clearCommandHistory()
                                        historyCursor = -1
                                    },
                                    modifier = Modifier.testTag("terminal_history_clear")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "مسح السجل", tint = IosColors.TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = onCloseHistory) {
                                Icon(Icons.Default.Close, contentDescription = "إغلاق السجل", tint = IosColors.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    if (commandHistory.isEmpty()) {
                        Text(
                            text = "لا توجد أوامر منفّذة في هذا المشروع بعد.",
                            fontSize = 11.sp,
                            color = IosColors.TextTertiary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                        )
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                        ) {
                            items(commandHistory.reversed().distinct().take(20)) { histCmd ->
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            commandInput = histCmd
                                            onCloseHistory()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = StudioShapes.Chip,
                                        color = IosColors.CardBackground,
                                        border = BorderStroke(0.75.dp, IosColors.Peach.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = histCmd,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = IosColors.TextPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = IosColors.Divider, thickness = 0.75.dp)

        // Terminal Lines Output
        if (filteredLines.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                StudioEmptyState(
                    icon = if (searchQuery.isNotBlank()) Icons.Default.SearchOff else Icons.Default.Terminal,
                    title = if (searchQuery.isNotBlank()) "لا توجد نتائج مطابقة" else "الطرفية جاهزة",
                    subtitle = if (searchQuery.isNotBlank()) "لم يتم العثور على أسطر تحتوي على \"$searchQuery\"" else "اكتب help لعرض الأوامر والاختصارات المتاحة.",
                    actionLabel = if (searchQuery.isNotBlank()) "مسح البحث" else null,
                    onAction = if (searchQuery.isNotBlank()) ({ viewModel.setTerminalSearchQuery("") }) else null
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                itemsIndexed(
                    items = filteredLines,
                    key = { idx, line -> "${idx}_${line.hashCode()}" },
                    contentType = { _, _ -> "terminal_line" }
                ) { _, line ->
                    val clickableError = remember(line) { viewModel.parseClickableError(line) }
                    val styledLine = remember(line, searchQuery) { formatTerminalLine(line, searchQuery) }
                    if (clickableError != null) {
                        Text(
                            text = styledLine,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onNavigateToFileLine(clickableError.fileName, clickableError.line)
                                }
                                .padding(vertical = 2.dp)
                        )
                    } else {
                        Text(
                            text = styledLine,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 1.dp)
                        )
                    }
                }
            }
        }

        // Shell Command Input Bar (with History Up/Down 48.dp controls)
        Surface(
            color = IosColors.Surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = IosColors.Divider, thickness = 0.75.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (commandHistory.isNotEmpty()) {
                                val next = (historyCursor + 1).coerceAtMost(commandHistory.lastIndex)
                                historyCursor = next
                                commandInput = commandHistory[commandHistory.lastIndex - next]
                            }
                        },
                        enabled = commandHistory.isNotEmpty(),
                        modifier = Modifier.testTag("terminal_history_prev")
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowUp,
                            contentDescription = "الأمر السابق",
                            tint = if (commandHistory.isNotEmpty()) IosColors.TextSecondary else IosColors.TextTertiary.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (historyCursor > 0) {
                                val next = historyCursor - 1
                                historyCursor = next
                                commandInput = commandHistory[commandHistory.lastIndex - next]
                            } else {
                                historyCursor = -1
                                commandInput = ""
                            }
                        },
                        enabled = historyCursor >= 0,
                        modifier = Modifier.testTag("terminal_history_next")
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "الأمر التالي",
                            tint = if (historyCursor >= 0) IosColors.TextSecondary else IosColors.TextTertiary.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    OutlinedTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        prefix = {
                            Text(
                                text = "$ ",
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IosColors.Success
                                )
                            )
                        },
                        placeholder = {
                            Text(
                                "أمر أو اختصار (h, ls, b, cc)...",
                                color = IosColors.TextTertiary,
                                fontSize = 11.sp
                            )
                        },
                        textStyle = TextStyle(
                            color = IosColors.TextPrimary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        singleLine = true,
                        shape = StudioShapes.InputPill,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = IosColors.Peach,
                            unfocusedBorderColor = IosColors.CardBorder,
                            focusedContainerColor = IosColors.CardBackground,
                            unfocusedContainerColor = IosColors.CardBackground,
                            cursorColor = IosColors.Peach
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (commandInput.isNotBlank()) {
                                viewModel.executeCommand(commandInput, currentProject, currentFiles, buildOrchestrator, onNavigateToFileLine)
                                commandInput = ""
                                historyCursor = -1
                            }
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("terminal_command_input")
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = {
                            if (commandInput.isNotBlank()) {
                                viewModel.executeCommand(commandInput, currentProject, currentFiles, buildOrchestrator, onNavigateToFileLine)
                                commandInput = ""
                                historyCursor = -1
                            }
                        },
                        modifier = Modifier.testTag("terminal_send_button")
                    ) {
                        Surface(
                            shape = StudioShapes.InputPill,
                            color = if (commandInput.isNotBlank()) IosColors.Peach else IosColors.CardBackground,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "تنفيذ الأمر",
                                    tint = if (commandInput.isNotBlank()) IosColors.AccentContent else IosColors.TextTertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val TERMINAL_LOCATION_REGEX = Regex(".*\\.(kt|java|xml|dart|rs|toml):\\d+.*")
private val TERMINAL_ERROR_RED = Color(0xFFFF5252)
private val TERMINAL_WARN_AMBER = Color(0xFFFFD54F)
private val TERMINAL_SUCCESS_GREEN = Color(0xFF00E676)
private val TERMINAL_RUST_NOTE_CYAN = Color(0xFF80D8FF)
private val TERMINAL_PROMPT_MINT = Color(0xFF69F0AE)

internal fun formatTerminalLine(line: String, highlightQuery: String = ""): AnnotatedString {
    val errorRed = TERMINAL_ERROR_RED
    val warnAmber = TERMINAL_WARN_AMBER
    val successGreen = TERMINAL_SUCCESS_GREEN
    val rustNoteCyan = TERMINAL_RUST_NOTE_CYAN
    val promptMint = TERMINAL_PROMPT_MINT

    return buildAnnotatedString {
        val lower = line.lowercase()
        val isLocation = TERMINAL_LOCATION_REGEX.matches(line)
        val isRustError = lower.contains("error[e") || line.trimStart().startsWith("error:")
        val isRustWarning = line.trimStart().startsWith("warning:") || line.contains(": warning:", ignoreCase = true)
        val isRustNote = line.trimStart().startsWith("note:") || line.trimStart().startsWith("help:") || line.trimStart().startsWith("-->")

        val baseStyle = when {
            isRustError ||
                line.contains("[ERROR]") ||
                line.contains("[FATAL]") ||
                line.contains("[STDERR]") ||
                line.contains("Exception") ||
                line.contains("FAILED") ||
                line.contains(": error:", ignoreCase = true) ||
                line.contains(": [e]") -> {
                SpanStyle(
                    color = errorRed,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (isLocation) TextDecoration.Underline else null
                )
            }
            isRustWarning || line.contains("[WARN]") || line.contains("⚠️") -> {
                SpanStyle(
                    color = warnAmber,
                    fontWeight = if (isRustWarning) FontWeight.SemiBold else FontWeight.Normal
                )
            }
            isRustNote || line.startsWith(">>>") || line.startsWith("⚡") -> {
                SpanStyle(color = rustNoteCyan, fontWeight = FontWeight.SemiBold)
            }
            line.contains("[SUCCESS]") || line.contains("🎉") || line.contains("[OK]") || line.contains("✓") || line.contains("test result: ok") || line.contains("Finished `") -> {
                SpanStyle(color = successGreen, fontWeight = FontWeight.Bold)
            }
            line.startsWith("omnidroid:") -> {
                SpanStyle(color = promptMint, fontWeight = FontWeight.SemiBold)
            }
            isLocation -> {
                SpanStyle(color = errorRed, textDecoration = TextDecoration.Underline)
            }
            else -> {
                SpanStyle(color = Color.Unspecified)
            }
        }

        if (highlightQuery.isBlank() || !line.contains(highlightQuery, ignoreCase = true)) {
            withStyle(baseStyle) { append(line) }
        } else {
            val q = highlightQuery
            var cursor = 0
            while (cursor < line.length) {
                val matchIdx = line.indexOf(q, startIndex = cursor, ignoreCase = true)
                if (matchIdx == -1) {
                    withStyle(baseStyle) { append(line.substring(cursor)) }
                    break
                }
                if (matchIdx > cursor) {
                    withStyle(baseStyle) { append(line.substring(cursor, matchIdx)) }
                }
                withStyle(
                    SpanStyle(
                        background = warnAmber,
                        color = Color(0xFF1A1208),
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append(line.substring(matchIdx, matchIdx + q.length))
                }
                cursor = matchIdx + q.length
            }
        }
    }
}

package com.omnidroid.ide.editor

import com.omnidroid.ide.ui.theme.IosColors

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.Language

@Composable
fun CodeEditorView(
    fileName: String,
    content: String,
    language: Language,
    diagnostics: List<Diagnostic>,
    fileId: String = fileName,
    workspaceFiles: List<IdeFile> = emptyList(),
    jumpToLine: Int? = null,
    onJumpHandled: () -> Unit = {},
    onApplyQuickFix: (Diagnostic) -> Unit = {},
    theme: EditorTheme = EditorTheme.AmoledStudio,
    fontSize: Int = 14,
    isTextWrapEnabled: Boolean = false,
    showLineNumbers: Boolean = true,
    showDiagnosticsOverlay: Boolean = true,
    enableAutoComplete: Boolean = true,
    highlightCurrentLine: Boolean = true,
    editorKeymap: String = "DEFAULT",
    isEditorActive: Boolean = true,
    onContentChange: (String) -> Unit,
    onJumpToLine: (Int) -> Unit = {},
    onGlobalSearchRequest: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val textToolbar = LocalTextToolbar.current

    val savedViewState = remember(fileId) { EditorViewStateStore.get(fileId) }

    var textFieldValue by remember(fileId) {
        val initialCursor = (savedViewState?.cursorIndex ?: 0).coerceIn(0, content.length)
        mutableStateOf(TextFieldValue(content, TextRange(initialCursor)))
    }
    var lastDispatchedText by remember(fileId) { mutableStateOf(content) }
    var lastUndoCommitTimeMs by remember(fileId) { mutableLongStateOf(0L) }

    // Undo / Redo history isolated per fileId
    val historyStack = remember(fileId) { mutableStateListOf<String>() }
    val redoStack = remember(fileId) { mutableStateListOf<String>() }
    var textLayoutResult by remember(fileId) { mutableStateOf<TextLayoutResult?>(null) }

    // Hide selection handles, floating copy/cut toolbar, and IME whenever drawer/modal overlays open
    LaunchedEffect(isEditorActive) {
        if (!isEditorActive) {
            if (!textFieldValue.selection.collapsed) {
                textFieldValue = textFieldValue.copy(selection = TextRange(textFieldValue.selection.end))
            }
            runCatching { textToolbar.hide() }
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    // Keep in sync if content was modified externally (e.g. formatted, dependency injected, or AI fix applied)
    LaunchedEffect(fileId, content) {
        if (content != textFieldValue.text && content != lastDispatchedText) {
            if (textFieldValue.text.isNotEmpty()) {
                historyStack.add(textFieldValue.text)
                if (historyStack.size > 100) historyStack.removeAt(0)
                redoStack.clear()
            }
            val safeCursor = textFieldValue.selection.start.coerceIn(0, content.length)
            lastDispatchedText = content
            textFieldValue = textFieldValue.copy(text = content, selection = TextRange(safeCursor))
        }
    }

    var showFindReplace by remember(fileId) { mutableStateOf(false) }
    var showDiagnosticsSheet by remember(fileId) { mutableStateOf(false) }
    var findQuery by remember(fileId) { mutableStateOf("") }
    var replaceQuery by remember(fileId) { mutableStateOf("") }

    val lines = remember(textFieldValue.text) { textFieldValue.text.lines() }
    val lineStartOffsets = remember(textFieldValue.text) {
        val full = textFieldValue.text
        IntArray(lines.size).also { offsets ->
            var idx = 0
            var pos = 0
            val len = full.length
            while (idx < lines.size) {
                offsets[idx] = pos.coerceIn(0, len)
                val nl = full.indexOf('\n', pos)
                pos = if (nl >= 0) nl + 1 else len
                idx++
            }
        }
    }

    // Calculate active line from cursor position
    val cursorIndex = textFieldValue.selection.start
    val activeLine = remember(cursorIndex, textFieldValue.text) {
        val safeIdx = cursorIndex.coerceIn(0, textFieldValue.text.length)
        textFieldValue.text.take(safeIdx).count { it == '\n' } + 1
    }

    // Autocomplete detection powered by CodeCompletionEngine (VSCode-like IntelliSense)
    val prefixInfo = remember(cursorIndex, textFieldValue.text, language) {
        val safeIdx = cursorIndex.coerceIn(0, textFieldValue.text.length)
        val textBeforeCursor = textFieldValue.text.take(safeIdx)
        CodeCompletionEngine.computePrefixRange(textBeforeCursor, language)
    }
    val currentWord = prefixInfo.second

    var dismissedAtCursor by remember(fileId) { mutableIntStateOf(-1) }
    var selectedSuggestionIndex by remember(fileId) { mutableIntStateOf(0) }
    val suggestionListState = rememberLazyListState()

    val isCompletionTrigger = currentWord.isNotEmpty() && (
        currentWord.length >= 1 && (
            currentWord[0].isLetterOrDigit() ||
                currentWord[0] == '_' ||
                (language == Language.XML && (currentWord[0] == '<' || currentWord[0] == '@')) ||
                (language == Language.RUST && (currentWord[0] == '#' || currentWord[0] == '!'))
            )
        )

    val workspaceSymbols = remember(workspaceFiles, fileId, language, enableAutoComplete) {
        if (!enableAutoComplete || workspaceFiles.isEmpty()) emptyList()
        else WorkspaceSymbolIndex.indexSymbols(workspaceFiles, language, excludeFileId = fileId)
    }

    val autocompleteItems = remember(cursorIndex, textFieldValue.text, language, enableAutoComplete, dismissedAtCursor, isCompletionTrigger, workspaceSymbols) {
        if (!enableAutoComplete || !isCompletionTrigger || cursorIndex == dismissedAtCursor) {
            emptyList()
        } else {
            CodeCompletionEngine.getSuggestions(textFieldValue.text, cursorIndex, language, workspaceSymbols)
        }
    }

    LaunchedEffect(autocompleteItems.size, currentWord) {
        if (selectedSuggestionIndex !in autocompleteItems.indices) {
            selectedSuggestionIndex = 0
        } else if (currentWord.isNotEmpty()) {
            selectedSuggestionIndex = 0
        }
    }

    LaunchedEffect(selectedSuggestionIndex, autocompleteItems.size) {
        if (selectedSuggestionIndex in autocompleteItems.indices) {
            runCatching { suggestionListState.animateScrollToItem(selectedSuggestionIndex) }
        }
    }

    val applyCompletion: (CodeCompletionItem) -> Unit = { item ->
        val currentText = textFieldValue.text
        val safeCursor = textFieldValue.selection.start.coerceIn(0, currentText.length)
        val textBefore = currentText.take(safeCursor)
        val (prefixStart, _) = CodeCompletionEngine.computePrefixRange(textBefore, language)
        val (cleanInsert, cursorOffset) = CodeCompletionEngine.resolveSnippet(item.insertText)

        val newText = currentText.substring(0, prefixStart.coerceIn(0, safeCursor)) +
            cleanInsert +
            currentText.substring(safeCursor)

        val newPos = (prefixStart + cursorOffset).coerceIn(0, newText.length)
        historyStack.add(currentText)
        if (historyStack.size > 100) historyStack.removeAt(0)
        redoStack.clear()
        lastUndoCommitTimeMs = System.currentTimeMillis()
        lastDispatchedText = newText
        dismissedAtCursor = newPos
        selectedSuggestionIndex = 0
        textFieldValue = TextFieldValue(newText, TextRange(newPos))
        onContentChange(newText)
    }

    // Keymap State & Action Helpers
    var vimMode by remember(fileId) { mutableStateOf("NORMAL") } // NORMAL, INSERT, VISUAL
    var vimYankBuffer by remember(fileId) { mutableStateOf("") }

    val duplicateLine: () -> Unit = {
        val lineIdx = activeLine - 1
        if (lineIdx in lines.indices) {
            val target = lines[lineIdx]
            val mutableLines = lines.toMutableList()
            mutableLines.add(lineIdx + 1, target)
            val newText = mutableLines.joinToString("\n")
            historyStack.add(textFieldValue.text)
            textFieldValue = TextFieldValue(newText, TextRange(cursorIndex))
            onContentChange(newText)
        }
    }

    val deleteLine: () -> Unit = {
        val lineIdx = activeLine - 1
        if (lines.isNotEmpty() && lineIdx in lines.indices) {
            val mutableLines = lines.toMutableList()
            vimYankBuffer = mutableLines.removeAt(lineIdx)
            val newText = if (mutableLines.isEmpty()) "" else mutableLines.joinToString("\n")
            historyStack.add(textFieldValue.text)
            val newCursor = cursorIndex.coerceAtMost(newText.length)
            textFieldValue = TextFieldValue(newText, TextRange(newCursor))
            onContentChange(newText)
        }
    }

    val toggleComment: () -> Unit = {
        val lineIdx = activeLine - 1
        if (lineIdx in lines.indices) {
            val line = lines[lineIdx]
            val prefix = if (language == Language.XML) "<!--" else "//"
            val suffix = if (language == Language.XML) "-->" else ""
            val newLine = if (line.trim().startsWith(prefix)) {
                line.replaceFirst(prefix, "").removeSuffix(suffix).trimStart()
            } else {
                "$prefix $line$suffix"
            }
            val mutableLines = lines.toMutableList()
            mutableLines[lineIdx] = newLine
            val newText = mutableLines.joinToString("\n")
            historyStack.add(textFieldValue.text)
            textFieldValue = TextFieldValue(newText, TextRange(cursorIndex))
            onContentChange(newText)
        }
    }

    val moveLine: (Int) -> Unit = { dir ->
        val lineIdx = activeLine - 1
        val targetIdx = lineIdx + dir
        if (lineIdx in lines.indices && targetIdx in lines.indices) {
            val mutableLines = lines.toMutableList()
            val temp = mutableLines[lineIdx]
            mutableLines[lineIdx] = mutableLines[targetIdx]
            mutableLines[targetIdx] = temp
            val newText = mutableLines.joinToString("\n")
            historyStack.add(textFieldValue.text)
            textFieldValue = TextFieldValue(newText, TextRange(cursorIndex))
            onContentChange(newText)
        }
    }

    val pasteLine: () -> Unit = {
        if (vimYankBuffer.isNotBlank()) {
            val lineIdx = activeLine - 1
            val mutableLines = lines.toMutableList()
            val insertIdx = (lineIdx + 1).coerceAtMost(mutableLines.size)
            mutableLines.add(insertIdx, vimYankBuffer)
            val newText = mutableLines.joinToString("\n")
            historyStack.add(textFieldValue.text)
            textFieldValue = TextFieldValue(newText, TextRange(cursorIndex))
            onContentChange(newText)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(theme.background)
        ) {
        // Quick Toolbar (Undo, Redo, Format, Find, Global Search, Diagnostics chip)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(theme.surface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (historyStack.isNotEmpty()) {
                            redoStack.add(textFieldValue.text)
                            val prev = historyStack.removeAt(historyStack.lastIndex)
                            textFieldValue = TextFieldValue(prev)
                            onContentChange(prev)
                        }
                    },
                    enabled = historyStack.isNotEmpty(),
                    modifier = Modifier.size(32.dp).testTag("editor_undo_button")
                ) {
                    Icon(
                        Icons.Default.Undo,
                        contentDescription = "Undo",
                        tint = if (historyStack.isNotEmpty()) theme.textColor else theme.lineNumberColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = {
                        if (redoStack.isNotEmpty()) {
                            historyStack.add(textFieldValue.text)
                            val next = redoStack.removeAt(redoStack.lastIndex)
                            textFieldValue = TextFieldValue(next)
                            onContentChange(next)
                        }
                    },
                    enabled = redoStack.isNotEmpty(),
                    modifier = Modifier.size(32.dp).testTag("editor_redo_button")
                ) {
                    Icon(
                        Icons.Default.Redo,
                        contentDescription = "Redo",
                        tint = if (redoStack.isNotEmpty()) theme.textColor else theme.lineNumberColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = { showFindReplace = !showFindReplace },
                    modifier = Modifier.testTag("editor_find_button")
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = "Find & Replace in File",
                        tint = if (showFindReplace) theme.keywordColor else theme.textColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onGlobalSearchRequest,
                    modifier = Modifier.testTag("editor_global_search_button")
                ) {
                    Icon(
                        Icons.Default.FindInPage,
                        contentDescription = "Find & Replace in Project",
                        tint = theme.keywordColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = {
                        val formatted = formatCode(textFieldValue.text, language)
                        if (formatted != textFieldValue.text) {
                            historyStack.add(textFieldValue.text)
                            textFieldValue = TextFieldValue(formatted)
                            onContentChange(formatted)
                        }
                    },
                    modifier = Modifier.size(32.dp).testTag("editor_format_button")
                ) {
                    Icon(
                        Icons.Default.AutoFixHigh,
                        contentDescription = "Format Code",
                        tint = theme.functionColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Diagnostics Status indicator
            if (showDiagnosticsOverlay) {
                val errorCount = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
                val warnCount = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        errorCount > 0 -> Color(0xFFE53935).copy(alpha = 0.2f)
                        warnCount > 0 -> Color(0xFFFFB300).copy(alpha = 0.2f)
                        else -> Color(0xFF43A047).copy(alpha = 0.2f)
                    },
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .clickable { showDiagnosticsSheet = true }
                        .testTag("editor_diagnostics_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (errorCount > 0) Icons.Default.Cancel else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (errorCount > 0) Color(0xFFFF5252) else Color(0xFF69F0AE),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (errorCount > 0) "$errorCount errors" else if (warnCount > 0) "$warnCount warnings" else "No issues",
                            style = TextStyle(fontSize = 11.sp, color = theme.textColor)
                        )
                    }
                }
            }
        }

        // Diagnostics Dialog (Jump to Line & Column)
        if (showDiagnosticsSheet) {
            AlertDialog(
                onDismissRequest = { showDiagnosticsSheet = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BugReport, contentDescription = null, tint = theme.keywordColor)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Issues in $fileName (${diagnostics.size})", fontSize = 15.sp, color = theme.textColor)
                    }
                },
                text = {
                    if (diagnostics.isEmpty()) {
                        Text("No issues detected in current file.", color = theme.textColor)
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(diagnostics) { item ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = theme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onJumpToLine(item.line)
                                            showDiagnosticsSheet = false
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (item.severity == DiagnosticSeverity.ERROR) Icons.Default.Cancel else Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = if (item.severity == DiagnosticSeverity.ERROR) Color(0xFFFF5252) else Color(0xFFFFB300),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Line ${item.line}, Col ${item.column}",
                                                style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.functionColor)
                                            )
                                            Text(
                                                text = item.message,
                                                style = TextStyle(fontSize = 12.sp, color = theme.textColor)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDiagnosticsSheet = false }) {
                        Text("Close", color = theme.keywordColor, maxLines = 1, softWrap = false)
                    }
                },
                containerColor = theme.background
            )
        }

        // Keymap Toolbar Bar (Vim Mode, IntelliJ shortcuts, VSCode shortcuts)
        when (editorKeymap) {
            "VIM" -> {
                Surface(
                    color = Color(0xFF141A24),
                    modifier = Modifier.fillMaxWidth().border(0.5.dp, Color(0xFF263238))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (vimMode == "INSERT") Color(0xFFFFA726) else if (vimMode == "VISUAL") Color(0xFFAB47BC) else Color(0xFF00E676)
                            ) {
                                Text(
                                    text = "-- $vimMode --",
                                    color = IosColors.Surface,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "L:$activeLine C:$cursorIndex",
                                color = Color(0xFF90A4AE),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        // Vim command buttons
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (vimMode == "NORMAL") {
                                item {
                                    VimActionChip("i (Insert)") { vimMode = "INSERT" }
                                }
                                item {
                                    VimActionChip("a (Append)") {
                                        val newPos = (cursorIndex + 1).coerceAtMost(textFieldValue.text.length)
                                        textFieldValue = textFieldValue.copy(selection = TextRange(newPos))
                                        vimMode = "INSERT"
                                    }
                                }
                                item {
                                    VimActionChip("dd (Del)") { deleteLine() }
                                }
                                item {
                                    VimActionChip("yy (Yank)") {
                                        val lineIdx = activeLine - 1
                                        if (lineIdx in lines.indices) vimYankBuffer = lines[lineIdx]
                                    }
                                }
                                item {
                                    VimActionChip("p (Paste)") { pasteLine() }
                                }
                                item {
                                    VimActionChip("u (Undo)") {
                                        if (historyStack.isNotEmpty()) {
                                            redoStack.add(textFieldValue.text)
                                            val prev = historyStack.removeAt(historyStack.lastIndex)
                                            textFieldValue = TextFieldValue(prev)
                                            onContentChange(prev)
                                        }
                                    }
                                }
                                item {
                                    VimActionChip("x (Cut)") {
                                        if (cursorIndex < textFieldValue.text.length) {
                                            val newText = textFieldValue.text.removeRange(cursorIndex, cursorIndex + 1)
                                            historyStack.add(textFieldValue.text)
                                            textFieldValue = TextFieldValue(newText, TextRange(cursorIndex))
                                            onContentChange(newText)
                                        }
                                    }
                                }
                            } else {
                                item {
                                    VimActionChip("Esc (Normal Mode)", highlight = true) { vimMode = "NORMAL" }
                                }
                            }
                        }
                    }
                }
            }

            "INTELLIJ" -> {
                Surface(
                    color = Color(0xFF141A24),
                    modifier = Modifier.fillMaxWidth().border(0.5.dp, Color(0xFF263238))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFF29B6F6)
                        ) {
                            Text(
                                text = "IntelliJ",
                                color = Color(0xFF0F141C),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            item { VimActionChip("Ctrl+D (Dup)") { duplicateLine() } }
                            item { VimActionChip("Ctrl+Y (Del)") { deleteLine() } }
                            item { VimActionChip("Ctrl+/ (//)") { toggleComment() } }
                            item { VimActionChip("Alt+▲ (Up)") { moveLine(-1) } }
                            item { VimActionChip("Alt+▼ (Down)") { moveLine(1) } }
                            item { VimActionChip("Ctrl+Shift+F (Project)") { onGlobalSearchRequest() } }
                        }
                    }
                }
            }

            "VSCODE" -> {
                Surface(
                    color = Color(0xFF141A24),
                    modifier = Modifier.fillMaxWidth().border(0.5.dp, Color(0xFF263238))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFF00ACC1)
                        ) {
                            Text(
                                text = "VS Code",
                                color = Color(0xFF0F141C),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            item { VimActionChip("Alt+▲ (Move Up)") { moveLine(-1) } }
                            item { VimActionChip("Alt+▼ (Move Down)") { moveLine(1) } }
                            item { VimActionChip("Shift+Alt+▼ (Dup)") { duplicateLine() } }
                            item { VimActionChip("Ctrl+Shift+K (Del)") { deleteLine() } }
                            item { VimActionChip("Ctrl+/ (Comment)") { toggleComment() } }
                            item { VimActionChip("Ctrl+Shift+F (Search)") { onGlobalSearchRequest() } }
                        }
                    }
                }
            }
        }

        // Find & Replace Banner
        if (showFindReplace) {
            Surface(
                color = theme.surface,
                modifier = Modifier.fillMaxWidth().border(1.dp, theme.lineNumberColor)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { findQuery = it },
                            placeholder = { Text("Find...", color = theme.lineNumberColor, fontSize = 12.sp) },
                            textStyle = TextStyle(color = theme.textColor, fontSize = 12.sp),
                            modifier = Modifier.weight(1f).height(44.dp),
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            placeholder = { Text("Replace...", color = theme.lineNumberColor, fontSize = 12.sp) },
                            textStyle = TextStyle(color = theme.textColor, fontSize = 12.sp),
                            modifier = Modifier.weight(1f).height(44.dp),
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = {
                                if (findQuery.isNotEmpty()) {
                                    val newText = textFieldValue.text.replace(findQuery, replaceQuery)
                                    historyStack.add(textFieldValue.text)
                                    lastDispatchedText = newText
                                    textFieldValue = TextFieldValue(newText)
                                    onContentChange(newText)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("All", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Autocomplete suggestions popup (VSCode-style IntelliSense list)
        if (autocompleteItems.isNotEmpty()) {
            val safeSelectedIdx = selectedSuggestionIndex.coerceIn(0, autocompleteItems.lastIndex)
            Surface(
                color = theme.surface,
                shadowElevation = 8.dp,
                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.75.dp, theme.keywordColor.copy(alpha = 0.6f), RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                    .testTag("editor_autocomplete_popup")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Compact VSCode-style header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(theme.background.copy(alpha = 0.65f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${language.displayName} • ${autocompleteItems.size} suggestion(s)  •  Enter/Tab to accept",
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = theme.lineNumberColor
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "✕",
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = theme.lineNumberColor
                            ),
                            modifier = Modifier
                                .clickable { dismissedAtCursor = cursorIndex }
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }

                    LazyColumn(
                        state = suggestionListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 172.dp)
                    ) {
                        itemsIndexed(
                            items = autocompleteItems,
                            key = { idx, item -> "${item.kind.name}:${item.label}:$idx" }
                        ) { idx, item ->
                            val isSelected = idx == safeSelectedIdx
                            val kindColor = when (item.kind) {
                                CompletionItemKind.FUNCTION -> theme.functionColor
                                CompletionItemKind.CLASS -> theme.typeColor
                                CompletionItemKind.VARIABLE, CompletionItemKind.PROPERTY -> theme.annotationColor
                                CompletionItemKind.KEYWORD -> theme.keywordColor
                                CompletionItemKind.SNIPPET -> Color(0xFF64B5F6)
                                CompletionItemKind.RESOURCE -> Color(0xFFFFB74D)
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isSelected) theme.keywordColor.copy(alpha = 0.18f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        selectedSuggestionIndex = idx
                                        applyCompletion(item)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Left active selection indicator (VSCode style)
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(18.dp)
                                        .background(
                                            if (isSelected) theme.keywordColor else Color.Transparent,
                                            RoundedCornerShape(2.dp)
                                        )
                                )
                                Spacer(modifier = Modifier.width(6.dp))

                                // Kind icon badge
                                Surface(
                                    shape = RoundedCornerShape(3.dp),
                                    color = kindColor.copy(alpha = if (isSelected) 0.30f else 0.18f),
                                    modifier = Modifier.width(30.dp)
                                ) {
                                    Text(
                                        text = item.kind.badge,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = kindColor,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        ),
                                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Text(
                                    text = item.label,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = theme.textColor
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )

                                if (item.detail.isNotBlank()) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = item.detail,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = theme.lineNumberColor
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }

                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(3.dp),
                                        color = theme.keywordColor.copy(alpha = 0.22f)
                                    ) {
                                        Text(
                                            text = "↵ Enter",
                                            style = TextStyle(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = theme.keywordColor
                                            ),
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Main Code Editor Area (Docked Gutter on Left + Synchronized Vertical/Horizontal Code Area)
        val density = LocalDensity.current
        val editorVerticalScrollState = rememberScrollState(initial = savedViewState?.verticalScroll ?: 0)
        val editorHorizontalScrollState = rememberScrollState(initial = savedViewState?.horizontalScroll ?: 0)
        val latestCursor by rememberUpdatedState(textFieldValue.selection.start)
        DisposableEffect(fileId) {
            onDispose {
                EditorViewStateStore.put(
                    fileId,
                    EditorViewStateStore.State(
                        cursorIndex = latestCursor,
                        verticalScroll = editorVerticalScrollState.value,
                        horizontalScroll = editorHorizontalScrollState.value
                    )
                )
            }
        }
        val lineSpacingSp = (fontSize + 6).sp
        val lineSpacingDp = with(density) { lineSpacingSp.toDp() }
        val lineSpacingPx = with(density) { lineSpacingDp.toPx() }
        val gutterWidth = when {
            lines.size >= 1000 -> 60.dp
            lines.size >= 100 -> 52.dp
            else -> 46.dp
        }
        val activeLayout = textLayoutResult?.takeIf {
            it.layoutInput.text.text == textFieldValue.text
        }
        val diagnosticsByLine = remember(diagnostics) {
            diagnostics.groupBy { it.line }
        }

        // Scroll and position cursor precisely when jumpToLine changes
        LaunchedEffect(jumpToLine, fileId, activeLayout != null) {
            val target = jumpToLine
            if (target != null && target > 0 && lines.isNotEmpty()) {
                val clampedIdx = (target - 1).coerceIn(0, lines.lastIndex)
                val targetCharOffset = lineStartOffsets[clampedIdx].coerceIn(0, textFieldValue.text.length)
                textFieldValue = textFieldValue.copy(selection = TextRange(targetCharOffset))

                val layout = activeLayout
                val targetYPx = if (layout != null && layout.lineCount > 0 && targetCharOffset <= layout.layoutInput.text.length) {
                    runCatching {
                        val visualLine = layout.getLineForOffset(targetCharOffset).coerceIn(0, layout.lineCount - 1)
                        layout.getLineTop(visualLine).toInt()
                    }.getOrDefault((clampedIdx * lineSpacingPx).toInt())
                } else {
                    (clampedIdx * lineSpacingPx).toInt()
                }
                editorVerticalScrollState.animateScrollTo((targetYPx - 72).coerceAtLeast(0))
                onJumpHandled()
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(theme.background)
        ) {
            // 1. DOCKED LINE NUMBER GUTTER (Synced via offset with code scroll state — never attaches duplicate verticalScroll)
            if (showLineNumbers) {
                Box(
                    modifier = Modifier
                        .width(gutterWidth)
                        .fillMaxHeight()
                        .background(theme.surface)
                        .clipToBounds()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(align = Alignment.Top, unbounded = true)
                            .offset { IntOffset(0, -editorVerticalScrollState.value) }
                            .padding(top = 8.dp, bottom = 8.dp, start = 4.dp, end = 6.dp)
                    ) {
                        lines.forEachIndexed { idx, lineText ->
                            val lineNum = idx + 1
                            val lineDiags = diagnosticsByLine[lineNum].orEmpty()
                            val hasError = lineDiags.any { it.severity == DiagnosticSeverity.ERROR }
                            val hasWarning = !hasError && lineDiags.any { it.severity == DiagnosticSeverity.WARNING }
                            val isCurrent = lineNum == activeLine

                            val textLen = textFieldValue.text.length
                            val startOff = lineStartOffsets[idx].coerceIn(0, textLen)
                            val endOff = (startOff + lineText.length).coerceIn(startOff, textLen)

                            val (totalRowHeightDp, firstLineHeightDp) = if (
                                activeLayout != null &&
                                activeLayout.lineCount > 0 &&
                                endOff <= activeLayout.layoutInput.text.length
                            ) {
                                runCatching {
                                    val maxLine = activeLayout.lineCount - 1
                                    val firstVisual = activeLayout.getLineForOffset(startOff).coerceIn(0, maxLine)
                                    val lastVisual = activeLayout.getLineForOffset(endOff).coerceIn(firstVisual, maxLine)
                                    val totalPx = (activeLayout.getLineBottom(lastVisual) - activeLayout.getLineTop(firstVisual))
                                        .coerceAtLeast(lineSpacingPx)
                                    val firstPx = (activeLayout.getLineBottom(firstVisual) - activeLayout.getLineTop(firstVisual))
                                        .coerceAtLeast(lineSpacingPx)
                                    with(density) { totalPx.toDp() to firstPx.toDp() }
                                }.getOrDefault(lineSpacingDp to lineSpacingDp)
                            } else {
                                lineSpacingDp to lineSpacingDp
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(totalRowHeightDp)
                                    .background(
                                        when {
                                            hasError -> Color(0xFFE53935).copy(alpha = 0.14f)
                                            isCurrent -> theme.currentLineBackground
                                            else -> Color.Transparent
                                        }
                                    )
                                    .clickable { onJumpToLine(lineNum) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(firstLineHeightDp)
                                        .align(Alignment.TopStart)
                                ) {
                                    when {
                                        hasError -> Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(Color(0xFFFF5252), RoundedCornerShape(3.dp))
                                        )
                                        hasWarning -> Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(Color(0xFFFFB300), RoundedCornerShape(3.dp))
                                        )
                                        else -> Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))

                                    Text(
                                        text = lineNum.toString(),
                                        style = TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = fontSize.sp,
                                            lineHeight = lineSpacingSp,
                                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                                            color = when {
                                                hasError -> Color(0xFFFF8A80)
                                                isCurrent -> theme.textColor
                                                else -> theme.lineNumberColor
                                            },
                                            fontWeight = if (isCurrent || hasError) FontWeight.Bold else FontWeight.Normal,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.End
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Vertical Divider between gutter and code
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(1.dp)
                        .background(theme.lineNumberColor.copy(alpha = 0.3f))
                )
            }

            // 2. CODE TEXT AREA (Supports Word Wrap toggle cleanly while preserving exact layout metrics)
            val codeScrollModifier = if (isTextWrapEnabled) {
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(editorVerticalScrollState)
            } else {
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(editorHorizontalScrollState)
                    .verticalScroll(editorVerticalScrollState)
            }

            Box(
                modifier = codeScrollModifier
                    .padding(top = 8.dp, bottom = 8.dp, start = 8.dp, end = 16.dp)
            ) {
                BasicTextField(
                    value = textFieldValue,
                    readOnly = !isEditorActive,
                    onValueChange = { newValue ->
                        val prevText = textFieldValue.text
                        val prevCursor = textFieldValue.selection.start
                        val isSingleCharInsert = newValue.text.length == prevText.length + 1 &&
                            textFieldValue.selection.collapsed &&
                            newValue.selection.collapsed &&
                            newValue.selection.start == prevCursor + 1
                        val singleInsertedChar = if (isSingleCharInsert) newValue.text.getOrNull(prevCursor) else null

                        // Intercept soft-keyboard Enter (IME inserts '\n') when VSCode-like popup is active
                        val isSoftEnterInsert = singleInsertedChar == '\n'
                        if (isSoftEnterInsert &&
                            enableAutoComplete &&
                            autocompleteItems.isNotEmpty() &&
                            prevCursor != dismissedAtCursor
                        ) {
                            val idx = selectedSuggestionIndex.coerceIn(0, autocompleteItems.lastIndex)
                            applyCompletion(autocompleteItems[idx])
                            return@BasicTextField
                        }
                        if (dismissedAtCursor != -1 && newValue.selection.start != dismissedAtCursor) {
                            dismissedAtCursor = -1
                        }

                        // Smart auto-indent when Enter is pressed outside autocomplete
                        if (isSoftEnterInsert) {
                            val (indentedText, newCursor) = EditorSmartEditing.applySmartNewline(prevText, prevCursor)
                            historyStack.add(prevText)
                            if (historyStack.size > 100) historyStack.removeAt(0)
                            redoStack.clear()
                            lastUndoCommitTimeMs = System.currentTimeMillis()
                            lastDispatchedText = indentedText
                            textFieldValue = TextFieldValue(indentedText, TextRange(newCursor))
                            onContentChange(indentedText)
                            return@BasicTextField
                        }

                        // Auto-pair brackets and quotes
                        if (singleInsertedChar != null) {
                            val paired = EditorSmartEditing.applyAutoPair(prevText, prevCursor, singleInsertedChar)
                            if (paired != null) {
                                val (pairedText, newCursor) = paired
                                historyStack.add(prevText)
                                if (historyStack.size > 100) historyStack.removeAt(0)
                                redoStack.clear()
                                lastUndoCommitTimeMs = System.currentTimeMillis()
                                lastDispatchedText = pairedText
                                textFieldValue = TextFieldValue(pairedText, TextRange(newCursor))
                                onContentChange(pairedText)
                                return@BasicTextField
                            }
                        }
                        textFieldValue = newValue
                        if (newValue.text != prevText) {
                            val now = System.currentTimeMillis()
                            val delta = kotlin.math.abs(newValue.text.length - prevText.length)
                            val insertedChar = if (newValue.text.length > prevText.length) {
                                val pos = (newValue.selection.start - 1).coerceIn(0, newValue.text.length - 1)
                                newValue.text[pos]
                            } else '\u0000'
                            if (historyStack.isEmpty() ||
                                now - lastUndoCommitTimeMs > 700L ||
                                delta > 1 ||
                                insertedChar == '\n' ||
                                insertedChar == ' '
                            ) {
                                historyStack.add(prevText)
                                if (historyStack.size > 100) historyStack.removeAt(0)
                                lastUndoCommitTimeMs = now
                            }
                            redoStack.clear()
                            lastDispatchedText = newValue.text
                            onContentChange(newValue.text)
                        }
                    },
                    onTextLayout = { layoutResult ->
                        textLayoutResult = layoutResult
                    },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSize.sp,
                        lineHeight = lineSpacingSp,
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                        color = theme.textColor,
                        textDirection = TextDirection.Ltr
                    ),
                    cursorBrush = SolidColor(theme.keywordColor),
                    visualTransformation = VisualTransformation { text ->
                        val highlighted = SyntaxHighlighter.highlight(text.text, language, theme)
                        androidx.compose.ui.text.input.TransformedText(
                            highlighted,
                            androidx.compose.ui.text.input.OffsetMapping.Identity
                        )
                    },
                    modifier = (if (isTextWrapEnabled) Modifier.fillMaxWidth() else Modifier.widthIn(min = 1600.dp))
                        .drawBehind {
                            val layout = textLayoutResult ?: return@drawBehind
                            if (layout.lineCount <= 0 || layout.layoutInput.text.text != textFieldValue.text) return@drawBehind
                            val maxLine = layout.lineCount - 1
                            val layoutLen = layout.layoutInput.text.length

                            // Highlight active logical line
                            if (highlightCurrentLine) {
                                val activeIdx = (activeLine - 1).coerceIn(0, lines.lastIndex)
                                if (activeIdx in lines.indices && activeIdx < lineStartOffsets.size) {
                                    runCatching {
                                        val startOff = lineStartOffsets[activeIdx].coerceIn(0, layoutLen)
                                        val endOff = (startOff + lines[activeIdx].length).coerceIn(startOff, layoutLen)
                                        val firstV = layout.getLineForOffset(startOff).coerceIn(0, maxLine)
                                        val lastV = layout.getLineForOffset(endOff).coerceIn(firstV, maxLine)
                                        val top = layout.getLineTop(firstV)
                                        val bottom = layout.getLineBottom(lastV)
                                        drawRect(
                                            color = theme.currentLineBackground.copy(alpha = 0.65f),
                                            topLeft = Offset(0f, top),
                                            size = Size(size.width, (bottom - top).coerceAtLeast(1f))
                                        )
                                    }
                                }
                            }

                            // Highlight & underline diagnostic lines
                            diagnosticsByLine.forEach { (lineNum, diags) ->
                                val idx = lineNum - 1
                                if (idx in lines.indices && idx < lineStartOffsets.size) {
                                    runCatching {
                                        val startOff = lineStartOffsets[idx].coerceIn(0, layoutLen)
                                        val endOff = (startOff + lines[idx].length).coerceIn(startOff, layoutLen)
                                        val firstV = layout.getLineForOffset(startOff).coerceIn(0, maxLine)
                                        val lastV = layout.getLineForOffset(endOff).coerceIn(firstV, maxLine)
                                        val top = layout.getLineTop(firstV)
                                        val bottom = layout.getLineBottom(lastV)
                                        val isErr = diags.any { it.severity == DiagnosticSeverity.ERROR }
                                        val highlightColor = if (isErr) Color(0xFFFF5252) else Color(0xFFFFB300)

                                        drawRect(
                                            color = highlightColor.copy(alpha = if (isErr) 0.12f else 0.09f),
                                            topLeft = Offset(0f, top),
                                            size = Size(size.width, (bottom - top).coerceAtLeast(1f))
                                        )
                                        val lineLeft = layout.getLineLeft(firstV)
                                        val lineRight = maxOf(layout.getLineRight(lastV), lineLeft + 36f)
                                        drawLine(
                                            color = highlightColor.copy(alpha = 0.85f),
                                            start = Offset(lineLeft, bottom - 2f),
                                            end = Offset(lineRight, bottom - 2f),
                                            strokeWidth = 2.2f
                                        )
                                    }
                                }
                            }
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && enableAutoComplete && autocompleteItems.isNotEmpty() && cursorIndex != dismissedAtCursor) {
                                when (event.key) {
                                    Key.Enter, Key.NumPadEnter, Key.Tab -> {
                                        val idx = selectedSuggestionIndex.coerceIn(0, autocompleteItems.lastIndex)
                                        applyCompletion(autocompleteItems[idx])
                                        true
                                    }
                                    Key.DirectionDown -> {
                                        selectedSuggestionIndex = (selectedSuggestionIndex + 1) % autocompleteItems.size
                                        true
                                    }
                                    Key.DirectionUp -> {
                                        selectedSuggestionIndex = if (selectedSuggestionIndex <= 0) autocompleteItems.lastIndex else selectedSuggestionIndex - 1
                                        true
                                    }
                                    Key.Escape -> {
                                        dismissedAtCursor = cursorIndex
                                        true
                                    }
                                    else -> false
                                }
                            } else {
                                false
                            }
                        }
                        .testTag("code_editor_text_field")
                )
            }
        }

        // Cursor-line Live Diagnostics Strip (with Quick-Fix & Prev/Next issue stepping)
        if (showDiagnosticsOverlay && diagnostics.isNotEmpty()) {
            val lineDiags = diagnosticsByLine[activeLine].orEmpty()
            val featuredDiag = lineDiags.firstOrNull { it.severity == DiagnosticSeverity.ERROR }
                ?: lineDiags.firstOrNull()
            val accentColor = when {
                featuredDiag?.severity == DiagnosticSeverity.ERROR -> Color(0xFFFF5252)
                featuredDiag != null -> Color(0xFFFFB300)
                diagnostics.any { it.severity == DiagnosticSeverity.ERROR } -> Color(0xFFFF8A80)
                else -> Color(0xFFFFD54F)
            }

            Surface(
                color = theme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.5.dp, accentColor.copy(alpha = 0.45f))
                    .testTag("editor_cursor_diagnostic_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (featuredDiag?.severity == DiagnosticSeverity.ERROR || diagnostics.any { it.severity == DiagnosticSeverity.ERROR }) {
                            Icons.Default.ErrorOutline
                        } else {
                            Icons.Default.WarningAmber
                        },
                        contentDescription = "Diagnostic status",
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (featuredDiag != null) {
                            "L${featuredDiag.line}:${featuredDiag.column} — ${featuredDiag.message}"
                        } else {
                            "${diagnostics.size} diagnostic(s) in file (L:$activeLine)"
                        },
                        color = theme.textColor,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (featuredDiag != null) {
                                    showDiagnosticsSheet = true
                                } else {
                                    diagnostics.firstOrNull()?.let { onJumpToLine(it.line) }
                                }
                            }
                    )

                    if (featuredDiag?.quickFix != null) {
                        TextButton(
                            onClick = { onApplyQuickFix(featuredDiag) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("editor_quick_fix_button")
                        ) {
                            Text(
                                text = "إصلاح سريع",
                                color = Color(0xFF69F0AE),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val sorted = diagnostics.sortedBy { it.line }
                            val prev = sorted.lastOrNull { it.line < activeLine } ?: sorted.last()
                            onJumpToLine(prev.line)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("editor_prev_issue_btn")
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowUp,
                            contentDescription = "Previous issue",
                            tint = theme.textColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val sorted = diagnostics.sortedBy { it.line }
                            val next = sorted.firstOrNull { it.line > activeLine } ?: sorted.first()
                            onJumpToLine(next.line)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("editor_next_issue_btn")
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "Next issue",
                            tint = theme.textColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Floating Programmer Symbol Bar for Mobile Typing
        Surface(
            color = theme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.5.dp, theme.lineNumberColor.copy(alpha = 0.5f))
                .testTag("editor_symbol_shortcut_bar")
        ) {
            val symbols = if (language == Language.RUST) {
                listOf("::", "->", "=>", "&", "&mut ", "'", "#", "!", "{", "}", "(", ")", ";", "<", ">", "=", "\"", ":", ".", ",", "[", "]")
            } else {
                listOf("{", "}", "(", ")", ";", "<", ">", "=", "\"", "'", ":", ".", ",", "!", "&", "|", "->", "$", "[", "]")
            }
            LazyRow(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(symbols) { sym ->
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = theme.currentLineBackground,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 38.dp, minHeight = 36.dp)
                            .clickable {
                                val currentText = textFieldValue.text
                                val insertIndex = cursorIndex.coerceIn(0, currentText.length)
                                val newText = currentText.substring(0, insertIndex) + sym + currentText.substring(insertIndex)
                                historyStack.add(currentText)
                                if (historyStack.size > 100) historyStack.removeAt(0)
                                lastUndoCommitTimeMs = System.currentTimeMillis()
                                lastDispatchedText = newText
                                textFieldValue = TextFieldValue(newText, TextRange(insertIndex + sym.length))
                                onContentChange(newText)
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = sym,
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = theme.operatorColor
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
}

private fun formatCode(code: String, language: Language): String {
    val lines = code.lines()
    val sb = StringBuilder()
    var indent = 0

    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) {
            sb.append("\n")
            continue
        }

        if (trimmed.startsWith("}") || trimmed.startsWith(")") || trimmed.startsWith("</")) {
            indent = maxOf(0, indent - 1)
        }

        val indentSpaces = "    ".repeat(indent)
        sb.append(indentSpaces).append(trimmed).append("\n")

        if ((trimmed.endsWith("{") || trimmed.endsWith("(") || (trimmed.startsWith("<") && !trimmed.endsWith("/>") && !trimmed.startsWith("</")))
            && !trimmed.contains("}") && !trimmed.contains(")")) {
            indent++
        }
    }

    return sb.toString().trimEnd()
}

@Composable
private fun VimActionChip(text: String, highlight: Boolean = false, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (highlight) Color(0xFFFF5252) else Color(0xFF222C3D),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) Color.White else Color(0xFFECEFF1),
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}


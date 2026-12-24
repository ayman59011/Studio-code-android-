package com.omnidroid.ide.search

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.StudioModalHeader
import com.omnidroid.ide.ui.theme.StudioShapes

@Composable
fun GlobalSearchModal(
    files: List<IdeFile>,
    onDismiss: () -> Unit,
    onNavigateToFileLine: (IdeFile, Int) -> Unit,
    onReplaceAllConfirmed: (query: String, replacement: String, List<IdeFile>) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var showReplaceSection by remember { mutableStateOf(false) }

    var matchCase by remember { mutableStateOf(false) }
    var wholeWord by remember { mutableStateOf(false) }
    var isRegex by remember { mutableStateOf(false) }
    var fileFilter by remember { mutableStateOf("*") }

    val results = remember(searchQuery, files, matchCase, wholeWord, isRegex, fileFilter) {
        GlobalSearchManager.searchInProject(
            query = searchQuery,
            files = files,
            matchCase = matchCase,
            wholeWord = wholeWord,
            isRegex = isRegex,
            filePattern = fileFilter
        )
    }

    val totalOccurrences = remember(results) { results.sumOf { it.count } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Surface(
                shape = StudioShapes.Modal,
                color = IosColors.Surface,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.85f)
                    .testTag("global_search_modal")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                ) {
                    StudioModalHeader(
                        title = "Find & Replace in Project",
                        icon = Icons.Default.FindInPage,
                        onDismiss = onDismiss
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Search input & toggles
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search text or pattern across all project files...", fontSize = 12.sp, color = IosColors.TextTertiary) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
                                OptionFilterChip("Aa", matchCase) { matchCase = !matchCase }
                                Spacer(modifier = Modifier.width(4.dp))
                                OptionFilterChip("\"w\"", wholeWord) { wholeWord = !wholeWord }
                                Spacer(modifier = Modifier.width(4.dp))
                                OptionFilterChip(".*", isRegex) { isRegex = !isRegex }
                            }
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = IosColors.Peach,
                            unfocusedBorderColor = IosColors.CardBorder,
                            focusedContainerColor = IosColors.Surface,
                            unfocusedContainerColor = IosColors.Surface,
                            focusedTextColor = IosColors.TextPrimary,
                            unfocusedTextColor = IosColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("global_search_input")
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Replace input toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showReplaceSection = !showReplaceSection },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(
                                if (showReplaceSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = IosColors.Peach,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (showReplaceSection) "Hide Replace" else "Enable Replace Mode",
                                color = IosColors.Peach,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // File filter chips
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("*", "*.kt", "*.java", "*.xml", "*.dart", "*.rs").forEach { ext ->
                                val isSel = fileFilter == ext
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isSel) IosColors.Peach else IosColors.Surface,
                                    modifier = Modifier.clickable { fileFilter = ext }
                                ) {
                                    Text(
                                        text = ext,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) IosColors.AccentContent else IosColors.TextSecondary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (showReplaceSection) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = replaceQuery,
                                onValueChange = { replaceQuery = it },
                                placeholder = { Text("Replace with...", fontSize = 12.sp, color = IosColors.TextTertiary) },
                                leadingIcon = { Icon(Icons.Default.FindReplace, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = IosColors.Peach,
                                    unfocusedBorderColor = IosColors.CardBorder,
                                    focusedContainerColor = IosColors.Surface,
                                    unfocusedContainerColor = IosColors.Surface,
                                    focusedTextColor = IosColors.TextPrimary,
                                    unfocusedTextColor = IosColors.TextPrimary
                                ),
                                modifier = Modifier.weight(1f).testTag("global_replace_input")
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            Button(
                                onClick = {
                                    if (searchQuery.isNotBlank() && totalOccurrences > 0) {
                                        val (updatedFiles, _) = GlobalSearchManager.replaceAll(
                                            query = searchQuery,
                                            replacement = replaceQuery,
                                            files = files,
                                            matchCase = matchCase,
                                            wholeWord = wholeWord,
                                            isRegex = isRegex,
                                            filePattern = fileFilter
                                        )
                                        onReplaceAllConfirmed(searchQuery, replaceQuery, updatedFiles)
                                        onDismiss()
                                    }
                                },
                                enabled = searchQuery.isNotBlank() && totalOccurrences > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp).testTag("global_replace_all_button")
                            ) {
                                Text("Replace All ($totalOccurrences)", color = IosColors.AccentContent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Results status bar
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = IosColors.Surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (searchQuery.isBlank()) "Type a search query above"
                                else "Found $totalOccurrences occurrences in ${results.size} files",
                                style = TextStyle(fontSize = 11.sp, color = IosColors.TextSecondary, fontWeight = FontWeight.Medium)
                            )
                            if (totalOccurrences > 0) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = IosColors.Peach.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "$totalOccurrences matches",
                                        color = IosColors.Peach,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Results list
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(results) { fileResult ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = IosColors.Surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    // File Header
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Description, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = fileResult.file.name,
                                            style = TextStyle(
                                                color = IosColors.TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = fileResult.file.path,
                                            style = TextStyle(color = IosColors.TextTertiary, fontSize = 10.sp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = IosColors.CardBackground
                                        ) {
                                            Text(
                                                text = "${fileResult.count}",
                                                color = IosColors.Peach,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    // Match lines
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        fileResult.matches.forEach { match ->
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = IosColors.CardBackground,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        onNavigateToFileLine(match.file, match.lineNumber)
                                                        onDismiss()
                                                    }
                                                    .padding(vertical = 1.dp)
                                                    .testTag("search_match_${match.lineNumber}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${match.lineNumber}:",
                                                        style = TextStyle(
                                                            fontFamily = FontFamily.Monospace,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = IosColors.Peach
                                                        ),
                                                        modifier = Modifier.width(36.dp)
                                                    )

                                                    // Highlighted match snippet
                                                    val annotatedSnippet = buildAnnotatedString {
                                                        val raw = match.lineContent
                                                        val start = match.startIndexInLine.coerceIn(0, raw.length)
                                                        val end = match.endIndexInLine.coerceIn(start, raw.length)

                                                        append(raw.substring(0, start))
                                                        withStyle(SpanStyle(color = IosColors.AccentContent, background = IosColors.Peach, fontWeight = FontWeight.Bold)) {
                                                            append(raw.substring(start, end))
                                                        }
                                                        append(raw.substring(end))
                                                    }

                                                    Text(
                                                        text = annotatedSnippet,
                                                        style = TextStyle(
                                                            fontFamily = FontFamily.Monospace,
                                                            fontSize = 11.sp,
                                                            color = IosColors.TextPrimary
                                                        ),
                                                        maxLines = 1,
                                                        modifier = Modifier.weight(1f)
                                                    )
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
    }
}

@Composable
private fun OptionFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (selected) IosColors.Peach else IosColors.CardBackground,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) IosColors.Peach else IosColors.CardBorder),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) IosColors.AccentContent else IosColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

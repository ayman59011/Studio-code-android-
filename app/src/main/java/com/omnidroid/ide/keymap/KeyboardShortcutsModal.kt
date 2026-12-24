package com.omnidroid.ide.keymap

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.ui.theme.IosColors

data class ShortcutItem(
    val command: String,
    val description: String,
    val keys: List<String>,
    val category: String
)

val defaultShortcutsList = listOf(
    // Build & Execution
    ShortcutItem("Build Project", "Compile and assemble debug APK", listOf("Ctrl", "F9"), "Build & Execution"),
    ShortcutItem("Run / Debug App", "Install and launch active project on emulator", listOf("Shift", "F10"), "Build & Execution"),
    ShortcutItem("Build Release APK / AAB", "Generate signed release package", listOf("Ctrl", "Shift", "B"), "Build & Execution"),
    ShortcutItem("Run Unit Tests", "Execute JUnit & Robolectric test suites", listOf("Ctrl", "Shift", "T"), "Build & Execution"),
    ShortcutItem("Clean Project", "Delete build cache and rebuild intermediates", listOf("Ctrl", "Shift", "F9"), "Build & Execution"),

    // Editor & Coding
    ShortcutItem("Code Completion", "Trigger intelligent context-aware LSP suggestions", listOf("Ctrl", "Space"), "Editor & Coding"),
    ShortcutItem("Format Code", "Auto-format active Kotlin or Java file", listOf("Ctrl", "Alt", "L"), "Editor & Coding"),
    ShortcutItem("Duplicate Line", "Duplicate current line or active selection", listOf("Ctrl", "D"), "Editor & Coding"),
    ShortcutItem("Delete Line", "Remove current line immediately", listOf("Ctrl", "Y"), "Editor & Coding"),
    ShortcutItem("Toggle Line Comment", "Comment or uncomment lines with //", listOf("Ctrl", "/"), "Editor & Coding"),
    ShortcutItem("Go to Line", "Jump to specific line number in file", listOf("Ctrl", "G"), "Editor & Coding"),
    ShortcutItem("Quick Fix / Intention", "Show compiler error solutions and imports", listOf("Alt", "Enter"), "Editor & Coding"),

    // Search & Navigation
    ShortcutItem("Global Search", "Search text across entire project files", listOf("Ctrl", "Shift", "F"), "Search & Navigation"),
    ShortcutItem("Global Replace", "Replace text across entire project files", listOf("Ctrl", "Shift", "R"), "Search & Navigation"),
    ShortcutItem("Find in File", "Search text inside current editor tab", listOf("Ctrl", "F"), "Search & Navigation"),
    ShortcutItem("Replace in File", "Replace text inside current editor tab", listOf("Ctrl", "R"), "Search & Navigation"),
    ShortcutItem("Go to File", "Quick open file by filename", listOf("Ctrl", "Shift", "N"), "Search & Navigation"),
    ShortcutItem("Recent Files", "View recently opened files switcher", listOf("Ctrl", "E"), "Search & Navigation"),

    // Refactoring
    ShortcutItem("Refactor / Rename", "Safely rename variable, function, or class", listOf("Shift", "F6"), "Refactoring"),
    ShortcutItem("Extract Variable", "Extract selected expression into local variable", listOf("Ctrl", "Alt", "V"), "Refactoring"),
    ShortcutItem("Extract Method", "Extract selected block into new function", listOf("Ctrl", "Alt", "M"), "Refactoring"),

    // Terminal & Panels
    ShortcutItem("Toggle Terminal / Console", "Open or close bottom drawer", listOf("Alt", "F12"), "Tools & Panels"),
    ShortcutItem("Open Performance Profiler", "Inspect CPU and memory metrics", listOf("Alt", "P"), "Tools & Panels"),
    ShortcutItem("Open Network Inspector", "Inspect HTTP/HTTPS network traffic", listOf("Alt", "N"), "Tools & Panels"),
    ShortcutItem("Open Test Dashboard", "View test pass/fail results", listOf("Alt", "T"), "Tools & Panels"),
    ShortcutItem("Virtual Device Emulator", "Launch in-IDE Android phone emulator", listOf("Ctrl", "Shift", "E"), "Tools & Panels")
)

@Composable
fun KeyboardShortcutsModal(
    settingsManager: SettingsManager,
    onOpenKeymapConfig: () -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val categories = remember {
        listOf("All") + defaultShortcutsList.map { it.category }.distinct()
    }

    val filteredShortcuts = remember(searchQuery, selectedCategory) {
        defaultShortcutsList.filter { item ->
            val matchesCategory = selectedCategory == "All" || item.category == selectedCategory
            val matchesSearch = searchQuery.isBlank() ||
                    item.command.contains(searchQuery, ignoreCase = true) ||
                    item.description.contains(searchQuery, ignoreCase = true) ||
                    item.keys.any { it.contains(searchQuery, ignoreCase = true) }
            matchesCategory && matchesSearch
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.88f)
                .imePadding()
                .testTag("keyboard_shortcuts_modal"),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0F1522),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E2838))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header: Title + Close on top row, Configure Keymap button cleanly below title & description
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IosColors.Surface)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Keyboard,
                            contentDescription = null,
                            tint = IosColors.Peach,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Keyboard Shortcuts Reference",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Discover shortcuts and hotkeys across the entire IDE",
                                color = Color(0xFF90A4AE),
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_keyboard_shortcuts_btn")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Button(
                        onClick = onOpenKeymapConfig,
                        colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach.copy(alpha = 0.2f)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, IosColors.Peach.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("configure_keymap_button")
                    ) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = null,
                            tint = IosColors.Peach,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Configure Keymap",
                            color = IosColors.Peach,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Search & Filter Toolbar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF111724))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Search Input (Properly centered, never clipped)
                    Surface(
                        color = IosColors.Background,
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF263238)),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        "Search shortcuts (e.g. Build, Ctrl+F, Format)...",
                                        fontSize = 12.sp,
                                        color = Color(0xFF546E7A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                androidx.compose.foundation.text.BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        fontSize = 12.sp,
                                        color = Color.White
                                    ),
                                    cursorBrush = androidx.compose.ui.graphics.SolidColor(IosColors.Peach),
                                    modifier = Modifier.fillMaxWidth().testTag("shortcut_search_input")
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF78909C), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    // Category Chips (Horizontal scrollable LazyRow - never crushed)
                    androidx.compose.foundation.lazy.LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(categories) { cat ->
                            val isSelected = selectedCategory == cat
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) IosColors.Peach else IosColors.Surface,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isSelected) IosColors.Peach else Color(0xFF263238)
                                ),
                                modifier = Modifier.clickable { selectedCategory = cat }
                            ) {
                                Text(
                                    text = cat,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) IosColors.AccentContent else Color(0xFFCFD8DC),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Shortcuts List
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (filteredShortcuts.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No shortcuts found matching \"$searchQuery\"", color = Color(0xFF546E7A), fontSize = 12.sp)
                            }
                        }
                    }

                    items(filteredShortcuts) { item ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = IosColors.Surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.command,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = item.description,
                                        color = Color(0xFF90A4AE),
                                        fontSize = 10.sp
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    item.keys.forEach { key ->
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Color(0xFF222C3E),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF37474F))
                                        ) {
                                            Text(
                                                text = key,
                                                color = IosColors.Peach,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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

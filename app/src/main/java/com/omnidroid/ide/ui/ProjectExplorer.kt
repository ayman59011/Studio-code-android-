package com.omnidroid.ide.ui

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language

@Composable
fun ProjectExplorer(
    projects: List<IdeProject>,
    currentProject: IdeProject?,
    files: List<IdeFile>,
    activeFile: IdeFile?,
    onSelectProject: (IdeProject) -> Unit,
    onSelectFile: (IdeFile) -> Unit,
    onNewProjectClick: () -> Unit,
    onNewFileClick: () -> Unit,
    onDeleteFile: (IdeFile) -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedProjectDropdown by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(Color(0xFF0D121D))
            .padding(12.dp)
    ) {
        // Project Header & Switcher
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFF161F30),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedProjectDropdown = true }
                        .testTag("project_selector_dropdown"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = currentProject?.type?.iconEmoji ?: "🚀",
                            fontSize = 20.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = currentProject?.name ?: "No Project",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = currentProject?.packageName ?: "Tap to select",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF80D8FF),
                                fontSize = 11.sp
                            )
                        }
                    }
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = "Switch Project",
                        tint = Color.White
                    )
                }

                DropdownMenu(
                    expanded = expandedProjectDropdown,
                    onDismissRequest = { expandedProjectDropdown = false },
                    modifier = Modifier.background(Color(0xFF161F30))
                ) {
                    projects.forEach { proj ->
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(proj.type.iconEmoji, fontSize = 16.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(proj.name, color = Color.White)
                                }
                            },
                            onClick = {
                                onSelectProject(proj)
                                expandedProjectDropdown = false
                            }
                        )
                    }
                    HorizontalDivider(color = Color(0xFF233048))
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF00E676))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("New Project from Template", color = Color(0xFF00E676))
                            }
                        },
                        onClick = {
                            expandedProjectDropdown = false
                            onNewProjectClick()
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Files Tree Header with Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "WORKSPACE FILES",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF90A4AE),
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Row {
                IconButton(
                    onClick = onNewFileClick,
                    modifier = Modifier.testTag("add_file_button")
                ) {
                    Icon(
                        Icons.Default.AddCircleOutline,
                        contentDescription = "New File",
                        tint = Color(0xFF80D8FF),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // File List
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(files) { file ->
                val isSelected = file.id == activeFile?.id

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isSelected) Color(0xFF1E293D) else Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectFile(file) }
                        .testTag("file_item_${file.name}")
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            // Language badge / icon
                            LanguageIconBadge(file.language)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isSelected) Color.White else Color(0xFFCFD8DC),
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = file.path,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF607D8B),
                                    fontSize = 10.sp
                                )
                            }
                        }

                        if (files.size > 1) {
                            IconButton(
                                onClick = { onDeleteFile(file) }) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete File",
                                    tint = Color(0xFF78909C),
                                    modifier = Modifier.size(14.dp)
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
fun LanguageIconBadge(language: Language) {
    val (label, bg) = when (language) {
        Language.KOTLIN -> Pair("KT", Color(0xFF7F52FF))
        Language.XML -> Pair("XML", Color(0xFFFF6D00))
        Language.JAVA -> Pair("JV", Color(0xFF8D6E63))
        Language.DART -> Pair("DT", Color(0xFF00B0FF))
        Language.RUST -> Pair("RS", Color(0xFFDEA584))
        Language.GRADLE, Language.GRADLE_KTS -> Pair("GR", Color(0xFF00897B))
        Language.JSON -> Pair("JS", Color(0xFFFFB300))
        Language.MARKDOWN -> Pair("MD", Color(0xFF546E7A))
        Language.OTHER -> Pair("TX", Color(0xFF78909C))
    }

    Surface(
        shape = RoundedCornerShape(4.dp),
        color = bg.copy(alpha = 0.25f),
        border = androidx.compose.foundation.BorderStroke(1.dp, bg)
    ) {
        Box(
            modifier = Modifier.size(width = 28.dp, height = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = bg,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
        }
    }
}

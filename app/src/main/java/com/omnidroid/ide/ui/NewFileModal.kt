package com.omnidroid.ide.ui

import com.omnidroid.ide.ui.theme.IosColors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NoteAdd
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

@Composable
fun NewFileModal(
    projectPackage: String = "",
    onDismiss: () -> Unit,
    onCreateFile: (fileName: String, path: String) -> Unit
) {
    var fileName by remember { mutableStateOf("NewComponent.kt") }
    var selectedExtension by remember { mutableStateOf(".kt") }

    val extensions = listOf(".kt", ".java", ".xml", ".dart", ".rs", ".toml", ".gradle.kts", ".json", ".md")

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF101726),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF233048)),
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF80D8FF).copy(alpha = 0.2f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.NoteAdd, contentDescription = null, tint = Color(0xFF80D8FF), modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Add Workspace File",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF90A4AE))
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text("FILE TYPE EXTENSION", style = MaterialTheme.typography.labelSmall, color = Color(0xFF90A4AE), fontWeight = FontWeight.Bold)

                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(extensions) { ext ->
                        val isSelected = selectedExtension == ext
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isSelected) Color(0xFF80D8FF) else IosColors.CardBackground,
                            modifier = Modifier.clickable {
                                selectedExtension = ext
                                val base = fileName.substringBeforeLast(".")
                                fileName = "$base$ext"
                            }
                        ) {
                            Text(
                                text = ext,
                                style = androidx.compose.ui.text.TextStyle(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.Black else Color.White
                                ),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("File Name", color = Color(0xFF90A4AE)) },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
                    modifier = Modifier.fillMaxWidth().testTag("new_file_name_field")
                )

                val cleanName = fileName.trim()
                if (cleanName.endsWith(".kt") || cleanName.endsWith(".java")) {
                    val (resolvedPath, resolvedPkg) = IDEViewModel.resolveNewFileTarget(
                        projectPackage = projectPackage,
                        fileName = cleanName,
                        requestedPath = "app/src/main/$cleanName"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "package $resolvedPkg • $resolvedPath",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF80D8FF),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        if (cleanName.isNotBlank()) {
                            onCreateFile(cleanName, "app/src/main/$cleanName")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("confirm_create_file_button")
                ) {
                    Text(
                        text = "Create File",
                        color = Color.Black,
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

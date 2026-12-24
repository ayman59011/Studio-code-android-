package com.omnidroid.ide.ui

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.omnidroid.ide.model.ProjectType

@Composable
fun NewProjectModal(
    onDismiss: () -> Unit,
    onCreateProject: (name: String, packageName: String, type: ProjectType) -> Unit
) {
    var projectName by remember { mutableStateOf("OmniStarterApp") }
    var packageName by remember { mutableStateOf("com.example.starter") }
    var selectedType by remember { mutableStateOf(ProjectType.COMPOSE) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF101726),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF233048)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth()
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF00E676).copy(alpha = 0.2f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.AddBox, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "New Project",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Choose a template to initialize",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF90A4AE),
                                fontSize = 11.sp
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF90A4AE))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                var selectedTemplateId by remember { mutableStateOf("compose") }

                com.omnidroid.ide.ui.components.ProjectTemplateSelector(
                    viewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
                    selectedTemplateId = selectedTemplateId,
                    onTemplateSelected = { tplId, pType ->
                        selectedTemplateId = tplId
                        selectedType = pType
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Name & Package inputs
                OutlinedTextField(
                    value = projectName,
                    onValueChange = {
                        projectName = it
                        packageName = "com.example." + it.lowercase().replace(" ", "").replace("-", "_")
                    },
                    label = { Text("Project Name", color = Color(0xFF90A4AE)) },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
                    modifier = Modifier.fillMaxWidth().testTag("new_project_name_field")
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = packageName,
                    onValueChange = { packageName = it },
                    label = { Text("Package Name", color = Color(0xFF90A4AE)) },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
                    modifier = Modifier.fillMaxWidth().testTag("new_package_name_field")
                )

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        if (projectName.isNotBlank() && packageName.isNotBlank()) {
                            onCreateProject(projectName.trim(), packageName.trim(), selectedType)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("create_project_confirm_button")
                ) {
                    Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = Color.Black)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Initialize Workspace (< 3s)", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

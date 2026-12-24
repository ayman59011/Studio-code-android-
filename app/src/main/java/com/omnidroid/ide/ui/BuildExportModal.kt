package com.omnidroid.ide.ui

import com.omnidroid.ide.ui.theme.IosColors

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.omnidroid.ide.compiler.BuildOrchestrator
import com.omnidroid.ide.compiler.BuildState
import com.omnidroid.ide.model.*

@Composable
fun BuildExportModal(
    project: IdeProject,
    files: List<IdeFile>,
    buildOrchestrator: BuildOrchestrator,
    onDismiss: () -> Unit,
    onStartBuild: (BuildType) -> Unit,
    onOpenTerminal: () -> Unit
) {
    val buildState by buildOrchestrator.buildState.collectAsState()
    var selectedBuildType by remember { mutableStateOf(BuildType.DEBUG_APK) }

    Dialog(onDismissRequest = {
        if (buildState.status != BuildStatus.BUILDING) onDismiss()
    }) {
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
                                Icon(Icons.Default.Build, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Build & Export",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = project.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF80D8FF),
                                fontSize = 11.sp
                            )
                        }
                    }

                    if (buildState.status != BuildStatus.BUILDING) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF90A4AE))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // If Idle, allow selecting build pipeline
                if (buildState.status == BuildStatus.IDLE) {
                    Text(
                        text = "SELECT TARGET PIPELINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF90A4AE),
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    BuildTypeOption(
                        type = BuildType.DEBUG_APK,
                        title = "Debug APK",
                        desc = "Fast on-device build with debug keystore. Instant test.",
                        icon = Icons.Default.BugReport,
                        isSelected = selectedBuildType == BuildType.DEBUG_APK,
                        onSelect = { selectedBuildType = BuildType.DEBUG_APK }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    BuildTypeOption(
                        type = BuildType.RELEASE_APK,
                        title = "Release APK",
                        desc = "Production build with R8 code optimization & release signing.",
                        icon = Icons.Default.Verified,
                        isSelected = selectedBuildType == BuildType.RELEASE_APK,
                        onSelect = { selectedBuildType = BuildType.RELEASE_APK }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    BuildTypeOption(
                        type = BuildType.AAB_BUNDLE,
                        title = "Android App Bundle (.aab)",
                        desc = "Publishable .aab bundle package for Google Play Console.",
                        icon = Icons.Default.CloudUpload,
                        isSelected = selectedBuildType == BuildType.AAB_BUNDLE,
                        onSelect = { selectedBuildType = BuildType.AAB_BUNDLE }
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = { onStartBuild(selectedBuildType) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("start_build_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Start ${selectedBuildType.name.replace("_", " ")}",
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    }
                } else {
                    // Building or Finished
                    LinearProgressIndicator(
                        progress = { buildState.progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = if (buildState.status == BuildStatus.SUCCESS) Color(0xFF00E676) else if (buildState.status == BuildStatus.FAILED) Color(0xFFFF5252) else Color(0xFF80D8FF),
                        trackColor = IosColors.CardBackground
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Step list
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(buildState.steps) { step ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF161F30), RoundedCornerShape(6.dp))
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                when (step.status) {
                                    BuildStepStatus.COMPLETED -> Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(16.dp))
                                    BuildStepStatus.RUNNING -> CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color(0xFF80D8FF))
                                    BuildStepStatus.FAILED -> Icon(Icons.Default.Cancel, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                                    BuildStepStatus.PENDING -> Box(modifier = Modifier.size(14.dp).background(Color(0xFF37474F), RoundedCornerShape(7.dp)))
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = step.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = step.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF90A4AE),
                                        fontSize = 10.sp
                                    )
                                }
                                if (step.durationMs > 0) {
                                    Text(
                                        text = "${step.durationMs}ms",
                                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color(0xFF80D8FF))
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Actions upon completion
                    if (buildState.status == BuildStatus.SUCCESS && buildState.lastArtifact != null) {
                        val artifact = buildState.lastArtifact!!

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF00E676).copy(alpha = 0.15f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00E676)),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "🎉 Output Ready: ${artifact.fileName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF00E676)
                                )
                                val badgeNote = if (artifact.fileType.equals("APK", ignoreCase = true)) {
                                    "Verified v1/v2 Signature"
                                } else {
                                    "Verified ${artifact.fileType} Archive"
                                }
                                Text(
                                    text = "Size: ${maxOf(1L, artifact.sizeBytes / 1024)} KB • $badgeNote",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (artifact.fileType == "APK") {
                                Button(
                                    onClick = { buildOrchestrator.installApk(artifact) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                                    modifier = Modifier.weight(1f).testTag("install_apk_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, tint = Color.Black)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Install", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }

                            Button(
                                onClick = { buildOrchestrator.shareArtifact(artifact) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF80D8FF)),
                                modifier = Modifier.weight(1f).testTag("share_artifact_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = Color.Black)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Export", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(
                        onClick = onOpenTerminal,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View Full Build Logs in Console", color = Color(0xFF80D8FF), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun BuildTypeOption(
    type: BuildType,
    title: String,
    desc: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) Color(0xFF1E2B42) else Color(0xFF141C2A),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isSelected) Color(0xFF00E676) else Color(0xFF233048)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("build_option_${type.name}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = isSelected,
                onClick = onSelect,
                colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF00E676))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, tint = if (isSelected) Color(0xFF00E676) else Color(0xFF80D8FF), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Text(text = desc, style = MaterialTheme.typography.bodySmall, color = Color(0xFF90A4AE), fontSize = 11.sp)
            }
        }
    }
}

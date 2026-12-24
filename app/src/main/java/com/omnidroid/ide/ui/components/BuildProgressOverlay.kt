package com.omnidroid.ide.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import com.omnidroid.ide.compiler.BuildOrchestrator
import com.omnidroid.ide.model.BuildStatus
import com.omnidroid.ide.ui.theme.LocalAppTheme

@Composable
fun BuildProgressOverlay(
    buildOrchestrator: BuildOrchestrator?,
    activeProjectId: String? = null,
    onAskAiToFix: (() -> Unit)? = null,
    onInspectPackage: (() -> Unit)? = null,
    onOpenSdkManager: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (buildOrchestrator == null) return

    val theme = LocalAppTheme.current
    val buildState by buildOrchestrator.buildState.collectAsState()
    var isExpanded by remember(buildState.projectId) { mutableStateOf(false) }

    val belongsToActiveProject = activeProjectId == null ||
        buildState.projectId == null ||
        buildState.projectId == activeProjectId

    val isVisible = belongsToActiveProject && (
        buildState.status == BuildStatus.BUILDING ||
            buildState.status == BuildStatus.SUCCESS ||
            buildState.status == BuildStatus.FAILED
        )

    AnimatedVisibility(
        visible = isVisible,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        modifier = modifier.fillMaxWidth()
    ) {
        val currentStep = buildState.steps.getOrNull(buildState.currentStepIndex)
        val animatedProgress by animateFloatAsState(
            targetValue = if (buildState.status == BuildStatus.SUCCESS) 1.0f else buildState.progress,
            label = "build_progress"
        )

        val statusColor = when (buildState.status) {
            BuildStatus.SUCCESS -> Color(0xFF34D399)
            BuildStatus.FAILED -> Color(0xFFFF5252)
            else -> theme.accent
        }

        // Flat docked inline build bar (not a floating popup card over the editor)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(theme.surface)
                .testTag("global_build_progress_overlay")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (buildState.status) {
                    BuildStatus.BUILDING -> CircularProgressIndicator(
                        progress = { animatedProgress },
                        color = statusColor,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    BuildStatus.SUCCESS -> Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(17.dp)
                    )
                    else -> Icon(
                        Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = when (buildState.status) {
                                BuildStatus.BUILDING -> "جاري البناء..."
                                BuildStatus.SUCCESS -> "تم البناء"
                                BuildStatus.FAILED -> "فشل البناء"
                                else -> "نظام البناء"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = theme.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "${(animatedProgress * 100).toInt()}%",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                        if (buildState.status == BuildStatus.BUILDING && currentStep != null) {
                            Text(
                                text = "• ${currentStep.name}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        } else if (buildState.status == BuildStatus.SUCCESS && buildState.lastArtifact != null) {
                            Text(
                                text = "• ${buildState.lastArtifact!!.fileName}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = statusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }

                    if (buildState.status == BuildStatus.FAILED && !buildState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = buildState.errorMessage ?: "",
                            fontSize = 10.sp,
                            color = statusColor,
                            maxLines = if (isExpanded) 3 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Inline compact action pills
                if (buildState.status == BuildStatus.FAILED) {
                    if (buildState.missingSdkPackages.isNotEmpty() && onOpenSdkManager != null) {
                        TextButton(
                            onClick = onOpenSdkManager,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .testTag("overlay_open_sdk_manager_btn")
                        ) {
                            Text("SDK", color = theme.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (onAskAiToFix != null) {
                        Surface(
                            onClick = onAskAiToFix,
                            shape = CircleShape,
                            color = theme.accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, theme.accent.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("overlay_ask_ai_fix_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = theme.accent, modifier = Modifier.size(13.dp))
                                Text("إصلاح", color = theme.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                } else if (buildState.status == BuildStatus.SUCCESS && buildState.lastArtifact != null && onInspectPackage != null) {
                    Surface(
                        onClick = onInspectPackage,
                        shape = CircleShape,
                        color = statusColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("overlay_inspect_apk_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = statusColor, modifier = Modifier.size(13.dp))
                            Text("فحص", color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }

                IconButton(
                    onClick = { isExpanded = !isExpanded }) {
                    Icon(
                        if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "طي التفاصيل" else "عرض التفاصيل",
                        tint = theme.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (buildState.status == BuildStatus.BUILDING) {
                    IconButton(
                        onClick = { buildOrchestrator.cancelBuild() },
                        modifier = Modifier.testTag("cancel_build_button")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "إيقاف البناء",
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = { buildOrchestrator.dismissBuildStatus() },
                        modifier = Modifier.testTag("dismiss_build_button")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "إغلاق شريط البناء",
                            tint = theme.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (isExpanded) {
                val recentLogs = remember(buildState.logs.size) {
                    buildState.logs.takeLast(2)
                }
                if (recentLogs.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(theme.background.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        recentLogs.forEach { logLine ->
                            Text(
                                text = logLine,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Flush docked linear progress indicator along bottom edge
            LinearProgressIndicator(
                progress = { animatedProgress },
                color = statusColor,
                trackColor = theme.cardBorder.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
            )
            HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f), thickness = 0.5.dp)
        }
    }
}

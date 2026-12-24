package com.omnidroid.ide.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.omnidroid.ide.compiler.BuildState
import com.omnidroid.ide.model.BuildArtifact
import com.omnidroid.ide.model.BuildStatus
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.ui.theme.IosColors

/**
 * Interactive Build Outcome & Installation Dialog.
 *
 * Strictly result-driven: rendered only after a real build terminates (verified SUCCESS or FAILED).
 * Never displays an install CTA for `.aab` bundles or failed/unverified builds.
 */
@Composable
fun BuildOutcomeInstallDialog(
    buildState: BuildState,
    onInstallApk: (BuildArtifact) -> Unit,
    onInspectArtifact: () -> Unit,
    onShareArtifact: (BuildArtifact) -> Unit,
    onOpenSdkManager: () -> Unit,
    onAskAiToFix: () -> Unit,
    onNavigateToDiagnostic: (Diagnostic) -> Unit,
    onDismiss: () -> Unit
) {
    if (buildState.status != BuildStatus.SUCCESS && buildState.status != BuildStatus.FAILED) return

    val isSuccess = buildState.status == BuildStatus.SUCCESS
    val artifact = buildState.lastArtifact
    val verification = buildState.verificationSummary
    val isInstallableApk = isSuccess && artifact != null && verification?.isInstallableApk == true
    val isAab = isSuccess && artifact != null && artifact.fileType.equals("AAB", ignoreCase = true)
    val isAar = isSuccess && artifact != null && artifact.fileType.equals("AAR", ignoreCase = true)
    val isJar = isSuccess && artifact != null && artifact.fileType.equals("JAR", ignoreCase = true)
    val isFlutterBundle = isSuccess && artifact != null && artifact.fileType.equals("FLUTTER_BUNDLE", ignoreCase = true)
    val isCargoBundle = isSuccess && artifact != null && artifact.fileType.equals("CARGO_BUNDLE", ignoreCase = true)
    val isExportOnlyArchive = isAab || isAar || isJar || isFlutterBundle || isCargoBundle

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = IosColors.CardBackground,
            border = BorderStroke(
                1.dp,
                if (isSuccess) Color(0xFF00E676).copy(alpha = 0.45f) else Color(0xFFFF5252).copy(alpha = 0.55f)
            ),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("build_outcome_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSuccess) Color(0xFF00E676).copy(alpha = 0.16f) else Color(0xFFFF5252).copy(alpha = 0.16f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when {
                                    isInstallableApk -> Icons.Default.Verified
                                    isExportOnlyArchive -> Icons.Default.Inventory2
                                    else -> Icons.Default.ErrorOutline
                                },
                                contentDescription = if (isSuccess) "Build succeeded" else "Build failed",
                                tint = if (isSuccess) Color(0xFF00E676) else Color(0xFFFF5252),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                isInstallableApk -> stringResource(R.string.build_outcome_title_apk_ready)
                                isAab -> stringResource(R.string.build_outcome_title_aab_ready)
                                isAar -> stringResource(R.string.build_outcome_title_aar_ready)
                                isJar -> stringResource(R.string.build_outcome_title_jar_ready)
                                isFlutterBundle -> stringResource(R.string.build_outcome_title_flutter_ready)
                                isCargoBundle -> stringResource(R.string.build_outcome_title_rust_ready)
                                else -> stringResource(R.string.build_outcome_title_failed)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = IosColors.TextPrimary
                        )
                        Text(
                            text = when {
                                isInstallableApk -> stringResource(R.string.build_outcome_subtitle_apk_verified)
                                isAab -> stringResource(R.string.build_outcome_subtitle_aab_verified)
                                isAar -> stringResource(R.string.build_outcome_subtitle_aar_verified)
                                isJar -> stringResource(R.string.build_outcome_subtitle_jar_verified)
                                isFlutterBundle -> stringResource(R.string.build_outcome_subtitle_flutter_verified)
                                isCargoBundle -> stringResource(R.string.build_outcome_subtitle_rust_verified)
                                else -> stringResource(R.string.build_outcome_subtitle_failed)
                            },
                            fontSize = 12.sp,
                            color = IosColors.TextSecondary
                        )
                    }
                }

                HorizontalDivider(color = IosColors.CardBorder)

                if (isSuccess && artifact != null) {
                    val sizeText = if (artifact.sizeBytes >= 1024L * 1024L) {
                        String.format("%.2f MB", artifact.sizeBytes / (1024.0 * 1024.0))
                    } else {
                        "${maxOf(1L, artifact.sizeBytes / 1024L)} KB"
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = IosColors.Surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutcomeMetricRow("الحزمة", verification?.packageName ?: "—")
                            OutcomeMetricRow("الملف الناتج", "${artifact.fileName} ($sizeText)")
                            OutcomeMetricRow(
                                "التوقيع الرقمي",
                                verification?.signatureSchemeLabel?.ifBlank { "Verified" } ?: "—"
                            )
                            if (verification != null) {
                                if (verification.dexFilesCount > 0) {
                                    OutcomeMetricRow(
                                        "ملفات DEX / الفئات",
                                        "${verification.dexFilesCount} DEX • ${verification.dexClassCount} فئة • ${verification.dexMethodCount} دالة"
                                    )
                                } else if (verification.dexClassCount > 0) {
                                    OutcomeMetricRow(
                                        "الفئات المترجمة",
                                        "${verification.dexClassCount} فئة (${artifact.fileType})"
                                    )
                                }
                                if (verification.packageSha256.isNotBlank()) {
                                    OutcomeMetricRow(
                                        "بصمة SHA-256",
                                        verification.packageSha256.take(24) + "..."
                                    )
                                }
                            }
                        }
                    }

                    if (isInstallableApk) {
                        Button(
                            onClick = {
                                onInstallApk(artifact)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF00E676),
                                contentColor = Color(0xFF071A0F)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("install_verified_apk_btn")
                        ) {
                            Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.build_outcome_install_apk_action),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (isExportOnlyArchive) {
                        Button(
                            onClick = {
                                onShareArtifact(artifact)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = IosColors.Peach,
                                contentColor = IosColors.AccentContent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("share_built_artifact_btn")
                        ) {
                            Icon(Icons.Default.IosShare, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    if (isAab) R.string.build_outcome_export_aab_action
                                    else R.string.build_outcome_export_archive_action
                                ),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onInspectArtifact()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("inspect_verified_apk_btn")
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.build_outcome_inspect_action),
                                color = Color(0xFF00E676),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isInstallableApk) {
                            OutlinedButton(
                                onClick = {
                                    onShareArtifact(artifact)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("share_built_artifact_btn")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.build_outcome_share_action),
                                    color = IosColors.Peach,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    // FAILED STATE — Strictly NO install button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFF5252).copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = buildState.errorMessage ?: "تعذر إتمام عملية التجميع بسبب أخطاء في المشروع.",
                            color = Color(0xFFFF8A80),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    if (buildState.missingSdkPackages.isNotEmpty()) {
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenSdkManager()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = IosColors.Peach,
                                contentColor = IosColors.AccentContent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_sdk_manager_from_error_btn")
                        ) {
                            Icon(Icons.Default.DownloadForOffline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.build_outcome_open_sdk_manager),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val errorDiagnostics = buildState.diagnostics.filter {
                        it.severity == DiagnosticSeverity.ERROR
                    }.ifEmpty { buildState.diagnostics }

                    if (errorDiagnostics.isNotEmpty()) {
                        Text(
                            text = "الأخطاء المرصودة (${errorDiagnostics.size}) — اضغط للانتقال للسطر:",
                            color = IosColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(errorDiagnostics.take(15)) { diag ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = IosColors.Surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            onDismiss()
                                            onNavigateToDiagnostic(diag)
                                        }
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(
                                            text = "${diag.file.substringAfterLast('/')}:${diag.line}",
                                            color = IosColors.Peach,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = diag.message,
                                            color = IosColors.TextPrimary,
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onAskAiToFix()
                        },
                        border = BorderStroke(1.dp, IosColors.Peach.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("ask_ai_fix_from_outcome_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.build_outcome_ask_ai_fix),
                            color = IosColors.Peach,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Dismiss button
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .heightIn(min = 48.dp)
                        .testTag("dismiss_build_outcome_btn")
                ) {
                    Text(
                        text = stringResource(R.string.action_close),
                        color = IosColors.TextSecondary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun OutcomeMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = IosColors.TextSecondary,
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            color = IosColors.TextPrimary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

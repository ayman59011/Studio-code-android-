package com.omnidroid.ide.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.github.GitHubBuildArtifactOption
import com.omnidroid.ide.github.GitHubRelease
import com.omnidroid.ide.ui.theme.IosColors
import kotlinx.coroutines.launch

@Composable
fun GitHubReleasesTab(
    hasRemote: Boolean,
    isAuthenticated: Boolean,
    currentBranch: String,
    releases: List<GitHubRelease>,
    builtArtifacts: List<GitHubBuildArtifactOption>,
    onRefreshReleases: suspend () -> Result<List<GitHubRelease>>,
    onCreateRelease: suspend (
        tagName: String,
        title: String,
        body: String,
        targetBranch: String,
        isPrerelease: Boolean,
        assetOption: GitHubBuildArtifactOption?
    ) -> Result<GitHubRelease>,
    onRequestLogin: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showCreateForm by remember { mutableStateOf(false) }
    var tagInput by remember { mutableStateOf("v1.0.0") }
    var titleInput by remember { mutableStateOf("") }
    var notesInput by remember { mutableStateOf("") }
    var targetBranchInput by remember(currentBranch) { mutableStateOf(currentBranch.ifBlank { "main" }) }
    var isPrerelease by remember { mutableStateOf(false) }
    var selectedArtifact by remember(builtArtifacts) { mutableStateOf(builtArtifacts.firstOrNull()) }

    var isWorking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(hasRemote) {
        if (hasRemote) {
            onRefreshReleases().onFailure { errorText = it.message }
        }
    }

    if (!hasRemote) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = IosColors.CardBackground,
            border = BorderStroke(1.dp, IosColors.CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.NewReleases, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(36.dp))
                Text("اربط المشروع بمستودع GitHub أولاً", fontWeight = FontWeight.Bold, color = IosColors.TextPrimary)
                Text(
                    "بعد ربط المستودع يمكنك تصفح الإصدارات المنشورة ونشر إصدارات جديدة مع إرفاق ملف APK أو AAB.",
                    fontSize = 12.sp,
                    color = IosColors.TextSecondary
                )
            }
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    if (!isAuthenticated) {
                        onRequestLogin()
                    } else {
                        showCreateForm = !showCreateForm
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("github_toggle_create_release_btn")
            ) {
                Icon(
                    if (showCreateForm) Icons.Default.ExpandLess else Icons.Default.NewReleases,
                    contentDescription = null,
                    tint = IosColors.AccentContent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showCreateForm) "إخفاء نموذج الإصدار" else "نشر إصدار جديد (Release)",
                    color = IosColors.AccentContent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        isWorking = true
                        errorText = null
                        onRefreshReleases().onFailure { errorText = it.message }
                        isWorking = false
                    }
                },
                enabled = !isWorking,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "تحديث الإصدارات", tint = IosColors.Peach, modifier = Modifier.size(18.dp))
            }
        }

        if (!statusText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF15291E),
                border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(statusText!!, color = Color(0xFF6EE7B7), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
            }
        }

        if (!errorText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF2D1618),
                border = BorderStroke(1.dp, Color(0xFFEF5350).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(errorText!!, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
            }
        }

        if (showCreateForm) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = IosColors.CardBackground,
                border = BorderStroke(1.dp, IosColors.Peach.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("تفاصيل الإصدار الجديد", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = IosColors.Peach)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = tagInput,
                            onValueChange = { tagInput = it },
                            enabled = !isWorking,
                            label = { Text("الوسم (Tag)", fontSize = 11.sp) },
                            placeholder = { Text("v1.0.0", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("github_release_tag_input")
                        )
                        OutlinedTextField(
                            value = targetBranchInput,
                            onValueChange = { targetBranchInput = it },
                            enabled = !isWorking,
                            label = { Text("الفرع المستهدف", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        enabled = !isWorking,
                        label = { Text("عنوان الإصدار", fontSize = 11.sp) },
                        placeholder = { Text("الإصدار الأول المستقر", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("github_release_title_input")
                    )

                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        enabled = !isWorking,
                        label = { Text("ملاحظات التحديث (Changelog)", fontSize = 11.sp) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("إصدار تجريبي (Pre-release)", fontSize = 12.sp, color = IosColors.TextPrimary)
                        Switch(checked = isPrerelease, onCheckedChange = { isPrerelease = it })
                    }

                    Text("إرفاق ملف بناء APK / AAB:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = IosColors.TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedArtifact == null,
                            onClick = { selectedArtifact = null },
                            label = { Text("بدون مرفق", fontSize = 11.sp) }
                        )
                        builtArtifacts.forEach { artifact ->
                            FilterChip(
                                selected = selectedArtifact?.file?.absolutePath == artifact.file.absolutePath,
                                onClick = { selectedArtifact = artifact },
                                label = { Text(artifact.label, fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                    }
                    if (builtArtifacts.isEmpty()) {
                        Text(
                            "لم يتم العثور على حزم APK/AAB مبنية حالياً لهذا المشروع (يمكنك البناء من زر التشغيل ▶ ثم إرفاقه هنا).",
                            fontSize = 11.sp,
                            color = IosColors.TextTertiary
                        )
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                isWorking = true
                                statusText = null
                                errorText = null
                                val res = onCreateRelease(
                                    tagInput,
                                    titleInput,
                                    notesInput,
                                    targetBranchInput,
                                    isPrerelease,
                                    selectedArtifact
                                )
                                res.onSuccess { rel ->
                                    statusText = "تم نشر الإصدار ${rel.tagName} على GitHub (${rel.assets.size} مرفق)!"
                                    showCreateForm = false
                                    titleInput = ""
                                    notesInput = ""
                                }.onFailure { err ->
                                    errorText = err.message ?: "فشل إنشاء الإصدار"
                                }
                                isWorking = false
                            }
                        },
                        enabled = !isWorking && tagInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("github_publish_release_btn")
                    ) {
                        if (isWorking) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color(0xFF072112), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (isWorking) "جاري النشر ورفع المرفق..." else "نشر الإصدار على GitHub",
                            color = Color(0xFF072112),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (releases.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = IosColors.CardBackground,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("لا توجد إصدارات منشورة في هذا المستودع بعد", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = IosColors.TextPrimary)
                    Text("أنشئ أول إصدار (Release) من الزر أعلاه.", fontSize = 11.sp, color = IosColors.TextSecondary)
                }
            }
        } else {
            releases.forEach { release ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IosColors.CardBackground,
                    border = BorderStroke(1.dp, IosColors.CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = IosColors.Peach.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = release.tagName,
                                        color = IosColors.Peach,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = release.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = IosColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (release.isPrerelease) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFFFB74D).copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        "تجريبي",
                                        color = Color(0xFFFFB74D),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (release.body.isNotBlank()) {
                            Text(
                                text = release.body,
                                fontSize = 12.sp,
                                color = IosColors.TextSecondary,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (release.assets.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                release.assets.forEach { asset ->
                                    val sizeMb = if (asset.size >= 1024 * 1024) {
                                        String.format(java.util.Locale.US, "%.1f MB", asset.size / (1024.0 * 1024.0))
                                    } else {
                                        "${(asset.size / 1024L).coerceAtLeast(1L)} KB"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = IosColors.Background,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (asset.browserDownloadUrl.isNotBlank()) {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(asset.browserDownloadUrl)))
                                                    }
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                Icon(Icons.Default.Android, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = asset.name,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp,
                                                    color = IosColors.TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "$sizeMb • ⬇ ${asset.downloadCount}",
                                                fontSize = 10.sp,
                                                color = IosColors.TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (release.htmlUrl.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                                    }.onFailure {
                                        Toast.makeText(context, "تعذر فتح رابط الإصدار", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("عرض على GitHub", fontSize = 11.sp, color = IosColors.Peach)
                            }
                        }
                    }
                }
            }
        }
    }
}

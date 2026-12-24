package com.omnidroid.ide.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.omnidroid.ide.git.GitRepoState
import com.omnidroid.ide.github.GitHubCoordinator
import com.omnidroid.ide.github.GitHubPushResult
import com.omnidroid.ide.github.GitHubRelease
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.ui.theme.IosColors
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun GitHubWorkspaceModal(
    project: IdeProject,
    repoState: GitRepoState,
    coordinator: GitHubCoordinator,
    initialTab: Int = 0, // 0: Sync & Branches, 1: Link / Create Repo, 2: Releases
    onLinkExistingRepo: suspend (urlOrSlug: String, branchOverride: String?) -> Result<String>,
    onCreateAndLinkRepo: suspend (name: String, desc: String, isPrivate: Boolean) -> Result<String>,
    onSwitchOrCreateBranch: suspend (branchName: String, createNew: Boolean) -> Result<String>,
    onPushToGitHub: suspend (commitMessage: String) -> Result<GitHubPushResult>,
    onPullFromGitHub: suspend () -> Result<Int>,
    onRefreshReleases: suspend () -> Result<List<GitHubRelease>>,
    onCreateRelease: suspend (
        tagName: String,
        title: String,
        body: String,
        targetBranch: String,
        isPrerelease: Boolean,
        assetFile: File?
    ) -> Result<GitHubRelease>,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val session by coordinator.session.collectAsState()
    val userRepos by coordinator.userRepos.collectAsState()
    val releases by coordinator.releases.collectAsState()

    var activeTab by remember { mutableIntStateOf(initialTab) }
    var showAuthDialog by remember { mutableStateOf(false) }

    var pushCommitMessage by remember { mutableStateOf("") }
    var newBranchInput by remember { mutableStateOf("") }

    var newRepoName by remember(project.id) {
        mutableStateOf(project.name.replace(Regex("[^A-Za-z0-9._-]"), "-").trim('-').ifBlank { "omnidroid-app" })
    }
    var newRepoDesc by remember { mutableStateOf("Android project created in OmniDroid Studio") }
    var newRepoPrivate by remember { mutableStateOf(false) }
    var existingRepoUrl by remember { mutableStateOf(repoState.remoteUrl) }

    var isWorking by remember { mutableStateOf(false) }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }
    var feedbackError by remember { mutableStateOf<String?>(null) }

    val builtArtifacts = remember(project.id, activeTab) {
        coordinator.findBuiltArtifacts(project)
    }

    LaunchedEffect(session) {
        if (session != null && userRepos.isEmpty()) {
            coordinator.refreshUserRepositories()
        }
    }

    Dialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = IosColors.Surface,
            border = BorderStroke(1.dp, IosColors.CardBorder),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 680.dp)
                .fillMaxHeight(0.88f)
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "مركز GitHub والإصدارات",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = IosColors.TextPrimary
                        )
                        Text(
                            text = if (repoState.hasRemoteLinked) {
                                "${repoState.remoteFullName} • فرع ${repoState.currentBranch}"
                            } else {
                                "${project.name} • غير مرتبط بمستودع بعد"
                            },
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = IosColors.Peach,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { if (!isWorking) onDismiss() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = IosColors.TextSecondary)
                    }
                }

                // GitHub Account Status Bar
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IosColors.CardBackground,
                    border = BorderStroke(1.dp, IosColors.CardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val activeSession = session
                        if (activeSession != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "@${activeSession.user.login}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = IosColors.TextPrimary
                                    )
                                    Text(
                                        text = "${activeSession.user.publicRepos + activeSession.user.privateRepos} مستودع متصل",
                                        fontSize = 11.sp,
                                        color = IosColors.TextSecondary
                                    )
                                }
                            }
                            TextButton(
                                onClick = { coordinator.signOut() },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("تسجيل خروج", color = Color(0xFFFF8A80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.AccountCircle, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "سجّل الدخول لـ GitHub للرفع وإنشاء الإصدارات",
                                    fontSize = 12.sp,
                                    color = IosColors.TextSecondary
                                )
                            }
                            Button(
                                onClick = { showAuthDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("github_modal_login_btn")
                            ) {
                                Text("اتصال", color = IosColors.AccentContent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3 Tabs: Sync & Branches | Link / Create Repo | Releases
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .background(IosColors.Background, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf("المزامنة والفروع", "المستودع", "الإصدارات (${releases.size})")
                    tabs.forEachIndexed { idx, label ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (activeTab == idx) IosColors.Peach else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clickable {
                                    activeTab = idx
                                    feedbackMsg = null
                                    feedbackError = null
                                }
                                .testTag("github_workspace_tab_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeTab == idx) IosColors.AccentContent else IosColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!feedbackMsg.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF15291E),
                            border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(feedbackMsg!!, color = Color(0xFF6EE7B7), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                        }
                    }
                    if (!feedbackError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF2D1618),
                            border = BorderStroke(1.dp, Color(0xFFEF5350).copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(feedbackError!!, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                        }
                    }

                    when (activeTab) {
                        0 -> {
                            // Sync & Branches Tab
                            if (!repoState.hasRemoteLinked) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = IosColors.CardBackground,
                                    border = BorderStroke(1.dp, IosColors.CardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(34.dp))
                                        Text("المشروع غير مرتبط بمستودع GitHub بعد", fontWeight = FontWeight.Bold, color = IosColors.TextPrimary)
                                        Text(
                                            "أنشئ مستودعاً جديداً أو اربط مشروعك بمستودع موجود لتفعيل الدفع (Push) والسحب (Pull).",
                                            fontSize = 12.sp,
                                            color = IosColors.TextSecondary
                                        )
                                        Button(
                                            onClick = { activeTab = 1 },
                                            colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("ربط / إنشاء مستودع", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            } else {
                                // Push & Pull Card
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = IosColors.CardBackground,
                                    border = BorderStroke(1.dp, IosColors.CardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("مزامنة الكود (${repoState.remoteFullName})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = IosColors.TextPrimary)
                                        OutlinedTextField(
                                            value = pushCommitMessage,
                                            onValueChange = { pushCommitMessage = it },
                                            enabled = !isWorking,
                                            label = { Text("رسالة الدفع (Commit Message)", fontSize = 11.sp) },
                                            placeholder = { Text("Update ${project.name}", fontSize = 12.sp) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                            Button(
                                                onClick = {
                                                    if (session == null) {
                                                        showAuthDialog = true
                                                    } else {
                                                        scope.launch {
                                                            isWorking = true
                                                            feedbackMsg = null
                                                            feedbackError = null
                                                            onPushToGitHub(pushCommitMessage)
                                                                .onSuccess { pushed ->
                                                                    feedbackMsg = "تم دفع ${pushed.filesUploaded} ملفات بنجاح إلى ${pushed.branch} (${pushed.commitSha.take(7)})"
                                                                    pushCommitMessage = ""
                                                                }
                                                                .onFailure { feedbackError = it.message }
                                                            isWorking = false
                                                        }
                                                    }
                                                },
                                                enabled = !isWorking,
                                                colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("github_push_button")
                                            ) {
                                                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = IosColors.AccentContent, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("دفع (Push)", color = IosColors.AccentContent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        isWorking = true
                                                        feedbackMsg = null
                                                        feedbackError = null
                                                        onPullFromGitHub()
                                                            .onSuccess { count ->
                                                                feedbackMsg = "تم سحب وتحديث $count ملف من فرع ${repoState.currentBranch}."
                                                            }
                                                            .onFailure { feedbackError = it.message }
                                                        isWorking = false
                                                    }
                                                },
                                                enabled = !isWorking,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("github_pull_button")
                                            ) {
                                                Icon(Icons.Default.CloudDownload, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("سحب (Pull)", color = IosColors.Peach, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }

                                // Branches Management Card
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = IosColors.CardBackground,
                                    border = BorderStroke(1.dp, IosColors.CardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("الفروع (Branches)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = IosColors.TextPrimary)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            repoState.availableBranches.forEach { b ->
                                                FilterChip(
                                                    selected = b == repoState.currentBranch,
                                                    onClick = {
                                                        if (b != repoState.currentBranch) {
                                                            scope.launch {
                                                                isWorking = true
                                                                onSwitchOrCreateBranch(b, false)
                                                                    .onSuccess { feedbackMsg = it }
                                                                    .onFailure { feedbackError = it.message }
                                                                isWorking = false
                                                            }
                                                        }
                                                    },
                                                    label = { Text(b, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedTextField(
                                                value = newBranchInput,
                                                onValueChange = { newBranchInput = it },
                                                enabled = !isWorking,
                                                label = { Text("إنشاء فرع جديد", fontSize = 11.sp) },
                                                placeholder = { Text("feature/ui", fontSize = 12.sp) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        isWorking = true
                                                        feedbackMsg = null
                                                        feedbackError = null
                                                        onSwitchOrCreateBranch(newBranchInput, true)
                                                            .onSuccess {
                                                                feedbackMsg = it
                                                                newBranchInput = ""
                                                            }
                                                            .onFailure { feedbackError = it.message }
                                                        isWorking = false
                                                    }
                                                },
                                                enabled = !isWorking && newBranchInput.isNotBlank(),
                                                colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("إنشاء", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            // Create New GitHub Repository
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = IosColors.CardBackground,
                                border = BorderStroke(1.dp, IosColors.CardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("إنشاء مستودع جديد على GitHub", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = IosColors.Peach)
                                    OutlinedTextField(
                                        value = newRepoName,
                                        onValueChange = { newRepoName = it },
                                        enabled = !isWorking,
                                        label = { Text("اسم المستودع") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("github_new_repo_name_input")
                                    )
                                    OutlinedTextField(
                                        value = newRepoDesc,
                                        onValueChange = { newRepoDesc = it },
                                        enabled = !isWorking,
                                        label = { Text("وصف مختصر") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("مستودع خاص (Private Repository)", fontSize = 12.sp, color = IosColors.TextPrimary)
                                        Switch(checked = newRepoPrivate, onCheckedChange = { newRepoPrivate = it })
                                    }
                                    Button(
                                        onClick = {
                                            if (session == null) {
                                                showAuthDialog = true
                                            } else {
                                                scope.launch {
                                                    isWorking = true
                                                    feedbackMsg = null
                                                    feedbackError = null
                                                    onCreateAndLinkRepo(newRepoName, newRepoDesc, newRepoPrivate)
                                                        .onSuccess { msg ->
                                                            feedbackMsg = msg
                                                            activeTab = 0
                                                        }
                                                        .onFailure { feedbackError = it.message }
                                                    isWorking = false
                                                }
                                            }
                                        },
                                        enabled = !isWorking && newRepoName.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("github_create_repo_btn")
                                    ) {
                                        Text("إنشاء المستودع وربطه الآن", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            // Link to Existing Repository
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = IosColors.CardBackground,
                                border = BorderStroke(1.dp, IosColors.CardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("ربط بمستودع GitHub موجود", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = IosColors.TextPrimary)
                                    OutlinedTextField(
                                        value = existingRepoUrl,
                                        onValueChange = { existingRepoUrl = it },
                                        enabled = !isWorking,
                                        label = { Text("الرابط أو owner/repo") },
                                        placeholder = { Text("https://github.com/user/repo", fontSize = 12.sp) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                isWorking = true
                                                feedbackMsg = null
                                                feedbackError = null
                                                onLinkExistingRepo(existingRepoUrl, null)
                                                    .onSuccess { msg ->
                                                        feedbackMsg = msg
                                                        activeTab = 0
                                                    }
                                                    .onFailure { feedbackError = it.message }
                                                isWorking = false
                                            }
                                        },
                                        enabled = !isWorking && existingRepoUrl.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = IosColors.Surface),
                                        border = BorderStroke(1.dp, IosColors.Peach),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text("ربط المستودع", color = IosColors.Peach, fontWeight = FontWeight.Bold)
                                    }

                                    if (userRepos.isNotEmpty()) {
                                        Text("أو اختر من مستودعاتك:", fontSize = 12.sp, color = IosColors.TextSecondary)
                                        userRepos.take(10).forEach { r ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = IosColors.Background,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(enabled = !isWorking) {
                                                        scope.launch {
                                                            isWorking = true
                                                            onLinkExistingRepo(r.fullName, r.defaultBranch)
                                                                .onSuccess {
                                                                    feedbackMsg = it
                                                                    activeTab = 0
                                                                }
                                                                .onFailure { feedbackError = it.message }
                                                            isWorking = false
                                                        }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(10.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(r.fullName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IosColors.TextPrimary)
                                                        Text("فرع: ${r.defaultBranch}", fontSize = 10.sp, color = IosColors.TextTertiary)
                                                    }
                                                    Text(if (r.isPrivate) "خاص" else "عام", fontSize = 10.sp, color = IosColors.Peach)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            GitHubReleasesTab(
                                hasRemote = repoState.hasRemoteLinked,
                                isAuthenticated = session != null,
                                currentBranch = repoState.currentBranch,
                                releases = releases,
                                builtArtifacts = builtArtifacts,
                                onRefreshReleases = onRefreshReleases,
                                onCreateRelease = { tag, title, body, targetBranch, isPrerelease, asset ->
                                    onCreateRelease(tag, title, body, targetBranch, isPrerelease, asset?.file)
                                },
                                onRequestLogin = { showAuthDialog = true }
                            )
                        }
                    }

                    if (isWorking) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = IosColors.Peach, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("جاري تنفيذ العملية مع GitHub...", fontSize = 12.sp, color = IosColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }

    if (showAuthDialog) {
        GitHubAuthDialog(
            coordinator = coordinator,
            onDismiss = { showAuthDialog = false }
        )
    }
}

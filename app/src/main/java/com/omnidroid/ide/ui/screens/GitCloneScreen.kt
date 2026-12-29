package com.omnidroid.ide.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.github.GitHubBranch
import com.omnidroid.ide.github.GitHubCoordinator
import com.omnidroid.ide.github.GitHubRepo
import com.omnidroid.ide.github.GitHubUrlParser
import com.omnidroid.ide.ui.components.GitHubAuthDialog
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.IosHeaderBar
import com.omnidroid.ide.ui.theme.LocalAppTheme
import kotlinx.coroutines.launch

@Composable
fun GitCloneScreen(
    coordinator: GitHubCoordinator? = null,
    onCloneConfirmed: suspend (url: String, branch: String) -> Result<String>,
    onCancel: () -> Unit,
    bottomBarClearance: Dp = 96.dp
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val effectiveCoordinator = coordinator ?: remember(context) { GitHubCoordinator(context) }
    val scope = rememberCoroutineScope()

    val session by effectiveCoordinator.session.collectAsState()
    val userRepos by effectiveCoordinator.userRepos.collectAsState()
    val searchRepos by effectiveCoordinator.searchRepos.collectAsState()

    var activeModeTab by remember { mutableIntStateOf(0) } // 0: URL, 1: My Repos, 2: Explore
    var repoUrl by remember { mutableStateOf("") }
    var branch by remember { mutableStateOf("") }
    var discoveredBranches by remember { mutableStateOf<List<GitHubBranch>>(emptyList()) }
    var fetchedRepoMeta by remember { mutableStateOf<GitHubRepo?>(null) }
    var isFetchingBranches by remember { mutableStateOf(false) }

    var myRepoFilter by remember { mutableStateOf("") }
    var publicSearchQuery by remember { mutableStateOf("") }
    var isSearchingPublic by remember { mutableStateOf(false) }

    var showAuthDialog by remember { mutableStateOf(false) }
    var isCloning by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val parsedTarget = remember(repoUrl) { GitHubUrlParser.parse(repoUrl).getOrNull() }

    LaunchedEffect(session) {
        if (session != null && userRepos.isEmpty()) {
            effectiveCoordinator.refreshUserRepositories()
        }
    }

    fun startClone(targetUrl: String, targetBranch: String) {
        isCloning = true
        errorMessage = null
        scope.launch {
            val result = onCloneConfirmed(targetUrl.trim(), targetBranch.trim())
            isCloning = false
            result.onFailure { err ->
                errorMessage = err.message ?: "فشل استنساخ المستودع"
            }
        }
    }

    BackHandler(enabled = !isCloning) {
        onCancel()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        IosHeaderBar(
            title = "استنساخ Git و GitHub",
            onBackClick = null
        )

        val filteredUserRepos = remember(userRepos, myRepoFilter) {
            if (myRepoFilter.isBlank()) userRepos
            else userRepos.filter {
                it.fullName.contains(myRepoFilter, true) ||
                    it.description.contains(myRepoFilter, true)
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomBarClearance),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "git_clone_header_and_controls", contentType = "git_clone_controls") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
            // 1. GitHub Account Status Banner
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = IosColors.Surface,
                border = BorderStroke(1.dp, IosColors.CardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeSession = session
                    if (activeSession != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF15291E),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF00E676))
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "متصل بحساب @${activeSession.user.login}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = IosColors.TextPrimary
                                )
                                Text(
                                    text = "${activeSession.user.publicRepos + activeSession.user.privateRepos} مستودع (عام وخاص)",
                                    fontSize = 11.sp,
                                    color = IosColors.TextSecondary
                                )
                            }
                        }
                        TextButton(
                            onClick = { effectiveCoordinator.signOut() },
                            enabled = !isCloning,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("خروج", color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF2E2419)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Code, contentDescription = null, tint = IosColors.Peach)
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "حساب GitHub",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = IosColors.TextPrimary
                                )
                                Text(
                                    text = "سجل الدخول لاستعراض مستودعاتك الخاصة والعامة",
                                    fontSize = 11.sp,
                                    color = IosColors.TextSecondary
                                )
                            }
                        }
                        Button(
                            onClick = { showAuthDialog = true },
                            enabled = !isCloning,
                            colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("git_clone_github_login_btn")
                        ) {
                            Text("اتصال", color = IosColors.AccentContent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            // 2. Mode Switcher (Direct URL | My Repos | Explore)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .background(IosColors.Surface, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val tabs = listOf("رابط مباشر", "مستودعاتي", "استكشاف")
                tabs.forEachIndexed { idx, label ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (activeModeTab == idx) IosColors.Peach else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clickable(enabled = !isCloning) {
                                activeModeTab = idx
                                errorMessage = null
                            }
                            .testTag("git_clone_tab_$idx")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (activeModeTab == idx) IosColors.AccentContent else IosColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 3. Main Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = IosColors.Surface,
                border = BorderStroke(1.dp, IosColors.CardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (activeModeTab) {
                        0 -> {
                            // Direct URL / Shorthand Mode
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CallSplit, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "استنساخ عبر رابط GitHub أو HTTPS",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = IosColors.TextPrimary
                                )
                            }

                            OutlinedTextField(
                                value = repoUrl,
                                onValueChange = {
                                    repoUrl = it
                                    errorMessage = null
                                    val hint = GitHubUrlParser.parse(it).getOrNull()?.branchHint
                                    if (!hint.isNullOrBlank() && branch.isBlank()) {
                                        branch = hint
                                    }
                                },
                                enabled = !isCloning,
                                placeholder = {
                                    Text(
                                        "https://github.com/user/repo أو user/repo",
                                        color = IosColors.TextTertiary,
                                        fontSize = 12.sp
                                    )
                                },
                                label = { Text("رابط المستودع أو owner/repo", color = IosColors.TextSecondary) },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    color = IosColors.TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = IosColors.Peach,
                                    unfocusedBorderColor = IosColors.CardBorder,
                                    focusedContainerColor = IosColors.CardBackground,
                                    unfocusedContainerColor = IosColors.CardBackground
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("git_repo_url_input")
                            )

                            if (parsedTarget != null && parsedTarget.isGitHub) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = IosColors.CardBackground,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "GitHub: ${parsedTarget.fullName}",
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = IosColors.Peach
                                            )
                                            fetchedRepoMeta?.let { meta ->
                                                Text(
                                                    text = "${if (meta.isPrivate) "مستودع خاص" else "عام"} • ⭐ ${meta.stargazersCount} • افتراضي: ${meta.defaultBranch}",
                                                    fontSize = 11.sp,
                                                    color = IosColors.TextSecondary
                                                )
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    isFetchingBranches = true
                                                    errorMessage = null
                                                    effectiveCoordinator.fetchBranchesForInput(repoUrl)
                                                        .onSuccess { (meta, branches) ->
                                                            fetchedRepoMeta = meta
                                                            discoveredBranches = branches
                                                            if (branch.isBlank()) {
                                                                branch = parsedTarget.branchHint
                                                                    ?: meta?.defaultBranch
                                                                    ?: branches.firstOrNull()?.name
                                                                    ?: "main"
                                                            }
                                                        }
                                                        .onFailure { err ->
                                                            errorMessage = err.message
                                                        }
                                                    isFetchingBranches = false
                                                }
                                            },
                                            enabled = !isCloning && !isFetchingBranches,
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("git_fetch_branches_btn")
                                        ) {
                                            if (isFetchingBranches) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = IosColors.Peach)
                                            } else {
                                                Text("جلب الفروع", color = IosColors.Peach, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = branch,
                                onValueChange = { branch = it },
                                enabled = !isCloning,
                                label = { Text("الفرع (اتركه فارغاً للافتراضي التلقائي)", color = IosColors.TextSecondary) },
                                placeholder = { Text("تلقائي (main / master)", color = IosColors.TextTertiary, fontSize = 12.sp) },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    color = IosColors.TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = IosColors.Peach,
                                    unfocusedBorderColor = IosColors.CardBorder,
                                    focusedContainerColor = IosColors.CardBackground,
                                    unfocusedContainerColor = IosColors.CardBackground
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("git_branch_input")
                            )

                            if (discoveredBranches.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    discoveredBranches.forEach { b ->
                                        FilterChip(
                                            selected = branch == b.name,
                                            onClick = { branch = b.name },
                                            label = { Text(b.name, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }

                            if (errorMessage != null) {
                                Text(errorMessage!!, color = Color(0xFFEF5350), fontSize = 12.sp)
                            }

                            if (isCloning) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(color = IosColors.Peach, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("جاري استنساخ المستودع وفك الملفات...", color = IosColors.TextSecondary, fontSize = 12.sp)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = onCancel,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("إلغاء", color = IosColors.TextSecondary, fontWeight = FontWeight.Bold)
                                    }

                                    Button(
                                        onClick = {
                                            val parsedCheck = GitHubUrlParser.parse(repoUrl)
                                            if (parsedCheck.isFailure) {
                                                errorMessage = parsedCheck.exceptionOrNull()?.message
                                                    ?: "يرجى إدخال رابط مستودع صالح"
                                            } else {
                                                startClone(repoUrl, branch)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("git_clone_confirm_btn")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, tint = IosColors.AccentContent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "استنساخ (Clone)",
                                            color = IosColors.AccentContent,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            // My GitHub Repositories
                            if (session == null) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.FolderShared, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(38.dp))
                                    Text("سجل الدخول لعرض مستودعاتك", fontWeight = FontWeight.Bold, color = IosColors.TextPrimary)
                                    Text(
                                        "عند ربط حسابك ستظهر هنا جميع مستودعاتك العامة والخاصة للاستنساخ بضغطة واحدة.",
                                        fontSize = 12.sp,
                                        color = IosColors.TextSecondary
                                    )
                                    Button(
                                        onClick = { showAuthDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("تسجيل الدخول إلى GitHub", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = myRepoFilter,
                                        onValueChange = { myRepoFilter = it },
                                        placeholder = { Text("تصفية مستودعاتك...", fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = IosColors.Peach) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { scope.launch { effectiveCoordinator.refreshUserRepositories() } },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "تحديث المستودعات", tint = IosColors.Peach)
                                    }
                                }

                                if (filteredUserRepos.isEmpty()) {
                                    Text("لا توجد مستودعات مطابقة.", color = IosColors.TextSecondary, fontSize = 12.sp)
                                }
                            }
                        }

                        else -> {
                            // Explore Public GitHub Repositories
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = publicSearchQuery,
                                    onValueChange = { publicSearchQuery = it },
                                    placeholder = { Text("ابحث عن مشروع مفتوح المصدر...", fontSize = 12.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("github_public_search_input")
                                )
                                Button(
                                    onClick = {
                                        scope.launch {
                                            isSearchingPublic = true
                                            errorMessage = null
                                            effectiveCoordinator.searchPublicRepositories(publicSearchQuery)
                                                .onFailure { errorMessage = it.message }
                                            isSearchingPublic = false
                                        }
                                    },
                                    enabled = !isSearchingPublic && publicSearchQuery.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("بحث", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (isSearchingPublic) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = IosColors.Peach)
                            }
                            if (errorMessage != null) {
                                Text(errorMessage!!, color = Color(0xFFEF5350), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
                }
            }

            if (activeModeTab == 1 && session != null && filteredUserRepos.isNotEmpty()) {
                items(
                    items = filteredUserRepos.take(30),
                    key = { "my_${it.id}" },
                    contentType = { "github_repo_card" }
                ) { repo ->
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        GitHubRepoPickerCard(
                            repo = repo,
                            enabled = !isCloning,
                            onSelectForClone = {
                                repoUrl = repo.htmlUrl.ifBlank { repo.fullName }
                                branch = repo.defaultBranch
                                fetchedRepoMeta = repo
                                startClone(repo.fullName, repo.defaultBranch)
                            }
                        )
                    }
                }
            } else if (activeModeTab == 2 && searchRepos.isNotEmpty()) {
                items(
                    items = searchRepos,
                    key = { "pub_${it.id}" },
                    contentType = { "github_repo_card" }
                ) { repo ->
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        GitHubRepoPickerCard(
                            repo = repo,
                            enabled = !isCloning,
                            onSelectForClone = {
                                repoUrl = repo.htmlUrl.ifBlank { repo.fullName }
                                branch = repo.defaultBranch
                                fetchedRepoMeta = repo
                                startClone(repo.fullName, repo.defaultBranch)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAuthDialog) {
        GitHubAuthDialog(
            coordinator = effectiveCoordinator,
            onDismiss = { showAuthDialog = false }
        )
    }
}

@Composable
private fun GitHubRepoPickerCard(
    repo: GitHubRepo,
    enabled: Boolean,
    onSelectForClone: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = IosColors.CardBackground,
        border = BorderStroke(1.dp, IosColors.CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onSelectForClone)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = repo.fullName,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = IosColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (repo.isPrivate) Color(0xFF3E2723) else Color(0xFF15291E)
                ) {
                    Text(
                        text = if (repo.isPrivate) "خاص" else "عام",
                        color = if (repo.isPrivate) IosColors.Peach else Color(0xFF6EE7B7),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (repo.description.isNotBlank()) {
                Text(
                    text = repo.description,
                    fontSize = 11.sp,
                    color = IosColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = listOfNotNull(
                        repo.language.takeIf { it.isNotBlank() },
                        "⭐ ${repo.stargazersCount}",
                        "فرع: ${repo.defaultBranch}"
                    ).joinToString(" • "),
                    fontSize = 10.sp,
                    color = IosColors.TextTertiary
                )
                Text(
                    text = "استنساخ ↙",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = IosColors.Peach
                )
            }
        }
    }
}

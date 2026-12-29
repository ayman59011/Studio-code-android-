package com.omnidroid.ide.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.ui.theme.IosColors

sealed class TreeNode {
    abstract val path: String
    abstract val name: String

    data class DirectoryNode(
        override val path: String,
        override val name: String,
        val children: MutableList<TreeNode> = mutableListOf()
    ) : TreeNode()

    data class FileNode(
        override val path: String,
        override val name: String,
        val file: IdeFile
    ) : TreeNode()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectFileTreeDrawer(
    project: IdeProject,
    files: List<IdeFile>,
    activeFile: IdeFile?,
    diagnostics: List<com.omnidroid.ide.model.Diagnostic> = emptyList(),
    gitManager: com.omnidroid.ide.git.GitManager? = null,
    gitUserName: String = "",
    gitUserEmail: String = "",
    onInitGitRepo: (String, String) -> Unit = { _, _ -> },
    onStageGitFile: (String) -> Unit = {},
    onUnstageGitFile: (String) -> Unit = {},
    onStageAllGit: () -> Unit = {},
    onCommitGit: (String, String, String) -> Unit = { _, _, _ -> },
    onNavigateToFileLine: (String, Int) -> Unit = { _, _ -> },
    onOpenFile: (IdeFile) -> Unit,
    onCreateFile: (name: String, path: String) -> Unit,
    onCreateFolder: (folderPath: String) -> Unit = {},
    onUploadFile: (targetDirectory: String, fileName: String, content: String) -> Unit = { _, _, _ -> },
    onRenameFile: (file: IdeFile, newName: String) -> Unit,
    onDeleteFile: (IdeFile) -> Unit,
    onDeleteFolder: (folderPath: String) -> Unit = {},
    onImportImage: (dirPath: String, fileName: String, content: String) -> Unit,
    onOpenDependencies: () -> Unit,
    onOpenProperties: () -> Unit,
    onOpenResourceManager: () -> Unit = {},
    githubUserLogin: String? = null,
    onOpenGitHubAuth: () -> Unit = {},
    onOpenGitHubWorkspace: (initialTab: Int) -> Unit = {},
    onQuickPushGitHub: () -> Unit = {},
    onQuickPullGitHub: () -> Unit = {},
    onCloseDrawer: () -> Unit
) {
    var drawerTab by remember { mutableIntStateOf(0) } // 0: Files, 1: Git
    val fallbackRepoStateFlow = remember { kotlinx.coroutines.flow.MutableStateFlow(com.omnidroid.ide.git.GitRepoState()) }
    val gitRepoState by (gitManager?.repoState ?: fallbackRepoStateFlow).collectAsState()
    var commitMessageInput by remember { mutableStateOf("") }

    var searchQuery by remember { mutableStateOf("") }
    val collapsedFolders = remember { mutableStateMapOf<String, Boolean>() }

    // Initialize build/ and .idea/ as collapsed by default
    LaunchedEffect(project.id) {
        collapsedFolders["build"] = true
        collapsedFolders["app/build"] = true
        collapsedFolders[".idea"] = true
    }

    // Modal state for File Actions
    var targetNodeForAction by remember(project.id) { mutableStateOf<TreeNode?>(null) }
    var showNewItemDialog by remember(project.id) { mutableStateOf(false) }
    var showNewFolderDialog by remember(project.id) { mutableStateOf(false) }
    var showUploadFileDialog by remember(project.id) { mutableStateOf(false) }
    var showRenameDialog by remember(project.id) { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember(project.id) { mutableStateOf(false) }
    var showImportImageDialog by remember(project.id) { mutableStateOf(false) }

    // Drawer container
    ModalDrawerSheet(
        drawerContainerColor = IosColors.CardBackground,
        drawerContentColor = IosColors.TextPrimary,
        modifier = Modifier
            .width(310.dp)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 8.dp)
        ) {
            // Header: Project title and quick actions
            Surface(
                color = IosColors.Surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.FolderSpecial, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = project.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = IosColors.TextPrimary
                            )
                        }

                        IconButton(
                            onClick = onCloseDrawer,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("drawer_close_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close", tint = IosColors.TextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = project.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = IosColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Drawer Tab Selector (0: Files, 1: Git, 2: Diagnostics)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(IosColors.Background, RoundedCornerShape(8.dp))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (drawerTab == 0) IosColors.Peach else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { drawerTab = 0 }
                                .testTag("drawer_tab_files")
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = if (drawerTab == 0) IosColors.AccentContent else IosColors.TextSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "الملفات",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (drawerTab == 0) IosColors.AccentContent else IosColors.TextPrimary
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (drawerTab == 1) IosColors.Peach else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { drawerTab = 1 }
                                .testTag("drawer_tab_git")
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.ForkRight,
                                    contentDescription = null,
                                    tint = if (drawerTab == 1) IosColors.AccentContent else IosColors.Peach,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Git",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (drawerTab == 1) IosColors.AccentContent else IosColors.TextPrimary
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (drawerTab == 2) IosColors.Peach else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { drawerTab = 2 }
                                .testTag("drawer_tab_diagnostics")
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val hasErrors = diagnostics.any { it.severity == com.omnidroid.ide.model.DiagnosticSeverity.ERROR }
                                Icon(
                                    if (hasErrors) Icons.Default.Error else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (drawerTab == 2) IosColors.AccentContent else if (hasErrors) Color(0xFFFF5252) else Color(0xFF00E676),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "الفحص (${diagnostics.size})",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (drawerTab == 2) IosColors.AccentContent else IosColors.TextPrimary
                                )
                            }
                        }
                    }

                    if (drawerTab == 0) {
                        Spacer(modifier = Modifier.height(8.dp))

                        // ================= SECTION 1: TOP OPTIONS (أزرار مختصرة أيقونات فقط) =================
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = IosColors.Background,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // إضافة مكتبة جديدة
                                IconButton(
                                    onClick = { onOpenDependencies() },
                                    modifier = Modifier.testTag("drawer_add_library_button")
                                ) {
                                    Icon(Icons.Default.Widgets, contentDescription = "إضافة مكتبة جديدة", tint = IosColors.Peach, modifier = Modifier.size(19.dp))
                                }

                                // مدير الموارد
                                IconButton(
                                    onClick = { onOpenResourceManager() },
                                    modifier = Modifier.testTag("drawer_resource_manager_button")
                                ) {
                                    Icon(Icons.Default.PermMedia, contentDescription = "مدير الموارد", tint = IosColors.Peach, modifier = Modifier.size(19.dp))
                                }

                                // خصائص المشروع
                                IconButton(
                                    onClick = { onOpenProperties() },
                                    modifier = Modifier.testTag("drawer_project_properties_button")
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = "خصائص المشروع", tint = IosColors.Peach, modifier = Modifier.size(19.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // ================= SECTION 2: CREATION SHORTCUTS (اختصارات الإنشاء أزرار أيقونات فقط) =================
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = IosColors.Background,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // إنشاء ملف
                                IconButton(
                                    onClick = {
                                        targetNodeForAction = TreeNode.DirectoryNode("app/src/main", "main")
                                        showNewItemDialog = true
                                    },
                                    modifier = Modifier.testTag("drawer_new_file_button")
                                ) {
                                    Icon(Icons.Default.NoteAdd, contentDescription = "إنشاء ملف", tint = IosColors.Peach, modifier = Modifier.size(19.dp))
                                }

                                // إنشاء مجلد
                                IconButton(
                                    onClick = {
                                        targetNodeForAction = TreeNode.DirectoryNode("app/src/main", "main")
                                        showNewFolderDialog = true
                                    },
                                    modifier = Modifier.testTag("drawer_new_folder_button")
                                ) {
                                    Icon(Icons.Default.CreateNewFolder, contentDescription = "إنشاء مجلد", tint = IosColors.Peach, modifier = Modifier.size(19.dp))
                                }

                                // رفع ملف
                                IconButton(
                                    onClick = {
                                        targetNodeForAction = TreeNode.DirectoryNode("app/src/main", "main")
                                        showUploadFileDialog = true
                                    },
                                    modifier = Modifier.testTag("drawer_upload_file_button")
                                ) {
                                    Icon(Icons.Default.UploadFile, contentDescription = "رفع ملف", tint = IosColors.Peach, modifier = Modifier.size(19.dp))
                                }

                                // رفع صورة
                                IconButton(
                                    onClick = {
                                        targetNodeForAction = TreeNode.DirectoryNode("app/src/main/res/drawable", "drawable")
                                        showImportImageDialog = true
                                    },
                                    modifier = Modifier.testTag("drawer_upload_image_button")
                                ) {
                                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "رفع صورة", tint = IosColors.Peach, modifier = Modifier.size(19.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Search input (Properly centered, never clipped)
                        Surface(
                            color = IosColors.Background,
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, IosColors.CardBorder),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (searchQuery.isEmpty()) {
                                        Text("بحث في الملفات...", fontSize = 12.sp, color = IosColors.TextTertiary)
                                    }
                                    androidx.compose.foundation.text.BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = IosColors.TextPrimary),
                                        cursorBrush = androidx.compose.ui.graphics.SolidColor(IosColors.Peach),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = null, tint = IosColors.TextTertiary, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = IosColors.CardBorder, thickness = 1.dp)

            if (drawerTab == 0) {
                // Main Tree List (strictly LTR for code paths, strictly clipped inside container)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clipToBounds()
                            .background(IosColors.Background)
                    ) {
                        if (searchQuery.isNotBlank()) {
                            // Flat search results
                            val filteredFiles = remember(files, searchQuery) {
                                files.filter {
                                    it.name.contains(searchQuery, ignoreCase = true) ||
                                        it.path.contains(searchQuery, ignoreCase = true)
                                }
                            }
                            LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp)) {
                                items(
                                    items = filteredFiles,
                                    key = { it.id },
                                    contentType = { "search_file" }
                                ) { file ->
                                    TreeFileItem(
                                        file = file,
                                        depth = 0,
                                        isActive = file.id == activeFile?.id,
                                        onOpenFile = {
                                            onOpenFile(file)
                                            onCloseDrawer()
                                        },
                                        onMenuClick = {
                                            targetNodeForAction = TreeNode.FileNode(file.path, file.name, file)
                                        }
                                    )
                                }
                            }
                        } else {
                            // Virtualized hierarchical FileTree with Android Conventions
                            val fileTreeNodes = remember(files) { buildFileTreeStructure(files) }
                            var collapsedSet by remember(project.id) { mutableStateOf(setOf("build", "app/build", ".idea")) }
                            val flatRows = remember(fileTreeNodes, collapsedSet) {
                                buildList<Pair<FileTreeNode, Int>> {
                                    fun flatten(nodes: List<FileTreeNode>, depth: Int) {
                                        for (n in nodes) {
                                            add(n to depth)
                                            if (n is FileTreeNode.DirectoryNode && !collapsedSet.contains(n.path)) {
                                                flatten(n.children, depth + 1)
                                            }
                                        }
                                    }
                                    flatten(fileTreeNodes, 0)
                                }
                            }

                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                items(
                                    items = flatRows,
                                    key = { (node, _) ->
                                        when (node) {
                                            is FileTreeNode.DirectoryNode -> "dir:${node.path}"
                                            is FileTreeNode.FileNode -> "file:${node.file.id}"
                                        }
                                    },
                                    contentType = { (node, _) ->
                                        if (node is FileTreeNode.DirectoryNode) "tree_dir" else "tree_file"
                                    }
                                ) { (node, depth) ->
                                    when (node) {
                                        is FileTreeNode.DirectoryNode -> {
                                            TreeDirectoryItem(
                                                dir = TreeNode.DirectoryNode(node.path, node.name),
                                                depth = depth,
                                                isCollapsed = collapsedSet.contains(node.path),
                                                onToggle = {
                                                    collapsedSet = if (collapsedSet.contains(node.path)) {
                                                        collapsedSet - node.path
                                                    } else {
                                                        collapsedSet + node.path
                                                    }
                                                },
                                                onMenuClick = {
                                                    targetNodeForAction = TreeNode.DirectoryNode(node.path, node.name)
                                                }
                                            )
                                        }
                                        is FileTreeNode.FileNode -> {
                                            TreeFileItem(
                                                file = node.file,
                                                depth = depth,
                                                isActive = node.file.id == activeFile?.id,
                                                onOpenFile = {
                                                    onOpenFile(node.file)
                                                    onCloseDrawer()
                                                },
                                                onMenuClick = {
                                                    targetNodeForAction = TreeNode.FileNode(node.path, node.name, node.file)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (drawerTab == 1) {
                // Git & GitHub Integration Panel
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    // GitHub Connection & Remote Actions Card (Always accessible)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = IosColors.Surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, IosColors.CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        Icons.Default.Code,
                                        contentDescription = null,
                                        tint = if (!githubUserLogin.isNullOrBlank()) Color(0xFF00E676) else IosColors.Peach,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (!githubUserLogin.isNullOrBlank()) "@$githubUserLogin" else "GitHub غير متصل",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = IosColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = if (!githubUserLogin.isNullOrBlank()) "الحساب" else "تسجيل دخول",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IosColors.Peach,
                                    modifier = Modifier
                                        .clickable { onOpenGitHubAuth() }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("drawer_github_auth_btn")
                                )
                            }

                            if (gitRepoState.hasRemoteLinked) {
                                Text(
                                    text = "${gitRepoState.remoteFullName} • ${gitRepoState.currentBranch}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = IosColors.Peach,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        onClick = { onQuickPushGitHub() },
                                        colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 38.dp)
                                            .testTag("drawer_github_push_btn")
                                    ) {
                                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = IosColors.AccentContent, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("دفع", color = IosColors.AccentContent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { onQuickPullGitHub() },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 38.dp)
                                            .testTag("drawer_github_pull_btn")
                                    ) {
                                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("سحب", color = IosColors.Peach, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onOpenGitHubWorkspace(1) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 38.dp)
                                        .testTag("drawer_github_link_repo_btn")
                                ) {
                                    Icon(Icons.Default.AddLink, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("ربط أو إنشاء مستودع GitHub", color = IosColors.Peach, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenGitHubWorkspace(0) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 36.dp)
                                        .testTag("drawer_github_center_btn")
                                ) {
                                    Icon(Icons.Default.Hub, contentDescription = null, tint = IosColors.TextPrimary, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("الفروع والمستودع", color = IosColors.TextPrimary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }

                                OutlinedButton(
                                    onClick = { onOpenGitHubWorkspace(2) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 36.dp)
                                        .testTag("drawer_github_releases_btn")
                                ) {
                                    Icon(Icons.Default.NewReleases, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("الإصدارات", color = IosColors.Peach, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (!gitRepoState.isInitialized) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = IosColors.Surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Default.ForkRight,
                                    contentDescription = null,
                                    tint = IosColors.Peach,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "مستودع Git غير مهيأ",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = IosColors.TextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "ابدأ بتتبع التغييرات وإنشاء الإصدارات لمشروعك محلياً أو اربطه بـ GitHub أعلاه.",
                                    fontSize = 11.sp,
                                    color = IosColors.TextSecondary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = { onInitGitRepo(gitUserName, gitUserEmail) },
                                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("git_init_button")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = IosColors.AccentContent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "تهيئة مستودع Git",
                                        color = IosColors.AccentContent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                        // Git Repository initialized: Active branch & status
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(IosColors.Surface, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ForkRight, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "الفرع: ${gitRepoState.currentBranch}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = IosColors.TextPrimary
                                )
                            }
                            Text(
                                text = "${gitRepoState.commits.size} إيداع",
                                fontSize = 11.sp,
                                color = IosColors.TextSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Commit input box
                        OutlinedTextField(
                            value = commitMessageInput,
                            onValueChange = { commitMessageInput = it },
                            placeholder = { Text("رسالة الإيداع (Commit message)...", fontSize = 11.sp, color = IosColors.TextTertiary) },
                            singleLine = false,
                            maxLines = 2,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = IosColors.Peach,
                                unfocusedBorderColor = IosColors.CardBorder,
                                focusedContainerColor = IosColors.Surface,
                                unfocusedContainerColor = IosColors.Surface
                            ),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = IosColors.TextPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .testTag("git_commit_message_input")
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Button(
                            onClick = {
                                if (commitMessageInput.isNotBlank()) {
                                    onCommitGit(commitMessageInput.trim(), gitUserName, gitUserEmail)
                                    commitMessageInput = ""
                                }
                            },
                            enabled = commitMessageInput.isNotBlank() && gitRepoState.stagedFiles.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = IosColors.Peach,
                                disabledContainerColor = IosColors.Surface
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .testTag("git_commit_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = if (commitMessageInput.isNotBlank() && gitRepoState.stagedFiles.isNotEmpty()) IosColors.AccentContent else IosColors.TextTertiary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "إيداع التغييرات (${gitRepoState.stagedFiles.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                color = if (commitMessageInput.isNotBlank() && gitRepoState.stagedFiles.isNotEmpty()) IosColors.AccentContent else IosColors.TextTertiary
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Scrollable Changes & Commit History
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Staged Files Section
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "المرحلة المجهزة (${gitRepoState.stagedFiles.size})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = IosColors.Peach
                                    )
                                }
                            }

                            if (gitRepoState.stagedFiles.isEmpty()) {
                                item {
                                    Text("لا توجد ملفات مجهزة للإيداع", fontSize = 11.sp, color = IosColors.TextTertiary, modifier = Modifier.padding(start = 6.dp))
                                }
                            } else {
                                items(gitRepoState.stagedFiles) { stagedPath ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = IosColors.Surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stagedPath,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = IosColors.TextPrimary,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = { onUnstageGitFile(stagedPath) }) {
                                                Icon(Icons.Default.RemoveCircleOutline, contentDescription = "إلغاء التجهيز", tint = Color(0xFFFF6B6B), modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            // Unstaged Changes Section
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val unstagedCount = gitRepoState.modifiedFiles.size + gitRepoState.untrackedFiles.size + gitRepoState.deletedFiles.size
                                    Text(
                                        text = "تغييرات غير مجهزة ($unstagedCount)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = IosColors.TextPrimary
                                    )
                                    if (unstagedCount > 0) {
                                        Text(
                                            text = "تجهيز الكل",
                                            fontSize = 11.sp,
                                            color = IosColors.Peach,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clickable { onStageAllGit() }
                                        )
                                    }
                                }
                            }

                            val unstagedAll = (gitRepoState.modifiedFiles + gitRepoState.untrackedFiles + gitRepoState.deletedFiles).distinct()
                            if (unstagedAll.isEmpty()) {
                                item {
                                    Text("دليل العمل نظيف (لا توجد تعديلات)", fontSize = 11.sp, color = IosColors.TextTertiary, modifier = Modifier.padding(start = 6.dp))
                                }
                            } else {
                                items(unstagedAll) { filePath ->
                                    val isUntracked = gitRepoState.untrackedFiles.contains(filePath)
                                    val isDeleted = gitRepoState.deletedFiles.contains(filePath)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = IosColors.Surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = when {
                                                        isDeleted -> "D"
                                                        isUntracked -> "U"
                                                        else -> "M"
                                                    },
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = when {
                                                        isDeleted -> Color(0xFFFF5252)
                                                        isUntracked -> Color(0xFF68D391)
                                                        else -> Color(0xFFF6AD55)
                                                    },
                                                    modifier = Modifier.padding(end = 6.dp)
                                                )
                                                Text(
                                                    text = filePath,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = IosColors.TextPrimary,
                                                    maxLines = 1
                                                )
                                            }
                                            IconButton(
                                                onClick = { onStageGitFile(filePath) }) {
                                                Icon(Icons.Default.AddCircleOutline, contentDescription = "تجهيز", tint = IosColors.Peach, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            // Commit History Section
                            item {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "سجل الإيداعات الأخيرة",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = IosColors.TextPrimary
                                )
                            }

                            if (gitRepoState.commits.isEmpty()) {
                                item {
                                    Text("لا توجد إيداعات سابقة", fontSize = 11.sp, color = IosColors.TextTertiary, modifier = Modifier.padding(start = 6.dp))
                                }
                            } else {
                                items(gitRepoState.commits) { commit ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = IosColors.Surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = commit.shortHash,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    color = IosColors.Peach
                                                )
                                                Text(
                                                    text = commit.author,
                                                    fontSize = 10.sp,
                                                    color = IosColors.TextTertiary
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = commit.message,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = IosColors.TextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Diagnostics Panel (Sidebar view for errors, warnings, and code linting)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    val errorCount = diagnostics.count { it.severity == com.omnidroid.ide.model.DiagnosticSeverity.ERROR }
                    val warnCount = diagnostics.count { it.severity == com.omnidroid.ide.model.DiagnosticSeverity.WARNING }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(IosColors.Surface, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.BugReport, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تشخيصات المترجم", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = IosColors.TextPrimary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFFF5252).copy(alpha = 0.2f)
                            ) {
                                Text("$errorCount أخطاء", color = Color(0xFFFF5252), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                            }
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFFFD740).copy(alpha = 0.2f)
                            ) {
                                Text("$warnCount تحذيرات", color = Color(0xFFFFD740), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (diagnostics.isEmpty()) {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("لا توجد أخطاء في الكود!", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = IosColors.TextPrimary)
                                Text("شجرة الكود نظيفة وخالية من أخطاء البناء.", fontSize = 11.sp, color = IosColors.TextSecondary)
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(diagnostics) { diag ->
                                val isError = diag.severity == com.omnidroid.ide.model.DiagnosticSeverity.ERROR
                                val badgeColor = if (isError) Color(0xFFFF5252) else Color(0xFFFFD740)

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = IosColors.Surface,
                                    border = androidx.compose.foundation.BorderStroke(0.5.dp, badgeColor.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onNavigateToFileLine("", diag.line)
                                            onCloseDrawer()
                                        }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                if (isError) Icons.Default.Cancel else Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = badgeColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "السطر ${diag.line}، العمود ${diag.column}",
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                color = badgeColor
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = diag.message,
                                            fontSize = 11.sp,
                                            color = IosColors.TextPrimary
                                        )
                                        if (diag.quickFix != null) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = IosColors.Background,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(12.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "إصلاح مقترح: ${diag.quickFix}",
                                                        fontSize = 10.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = IosColors.Peach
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
    }

    // Node Context Actions Menu Modal / Dialog
    val actionNode = targetNodeForAction
    if (actionNode != null) {
        val node = actionNode
        val isDirectory = node is TreeNode.DirectoryNode
        val folderPath = if (isDirectory) node.path else node.path.substringBeforeLast("/", "")

        AlertDialog(
            onDismissRequest = { targetNodeForAction = null },
            title = {
                Text(
                    text = if (isDirectory) "المجلد: ${node.name}" else "الملف: ${node.name}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = IosColors.TextPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isDirectory) {
                        ListItem(
                            headlineContent = { Text("ملف جديد هنا...", color = IosColors.TextPrimary) },
                            leadingContent = { Icon(Icons.Default.NoteAdd, contentDescription = null, tint = IosColors.Peach) },
                            modifier = Modifier.clickable {
                                showNewItemDialog = true
                            }
                        )
                        ListItem(
                            headlineContent = { Text("مجلد جديد هنا...", color = IosColors.TextPrimary) },
                            leadingContent = { Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = IosColors.Peach) },
                            modifier = Modifier.clickable {
                                showNewFolderDialog = true
                            }
                        )
                        ListItem(
                            headlineContent = { Text("رفع ملف هنا...", color = IosColors.TextPrimary) },
                            leadingContent = { Icon(Icons.Default.UploadFile, contentDescription = null, tint = IosColors.Peach) },
                            modifier = Modifier.clickable {
                                showUploadFileDialog = true
                            }
                        )
                        ListItem(
                            headlineContent = { Text("استيراد صورة هنا...", color = IosColors.TextPrimary) },
                            leadingContent = { Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = IosColors.Peach) },
                            modifier = Modifier.clickable {
                                showImportImageDialog = true
                            }
                        )
                    } else {
                        ListItem(
                            headlineContent = { Text("فتح الملف في المحرر", color = IosColors.TextPrimary) },
                            leadingContent = { Icon(Icons.Default.OpenInNew, contentDescription = null, tint = IosColors.Peach) },
                            modifier = Modifier.clickable {
                                if (node is TreeNode.FileNode) {
                                    onOpenFile(node.file)
                                    onCloseDrawer()
                                }
                                targetNodeForAction = null
                            }
                        )
                    }

                    ListItem(
                        headlineContent = { Text("إعادة تسمية", color = IosColors.TextPrimary) },
                        leadingContent = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null, tint = IosColors.TextSecondary) },
                        modifier = Modifier.clickable {
                            showRenameDialog = true
                        }
                    )

                    ListItem(
                        headlineContent = { Text(if (isDirectory) "حذف المجلد" else "حذف الملف", color = Color(0xFFFF5252)) },
                        leadingContent = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color(0xFFFF5252)) },
                        modifier = Modifier.clickable {
                            showDeleteConfirmDialog = true
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { targetNodeForAction = null }) {
                    Text("إلغاء", color = IosColors.Peach, maxLines = 1, softWrap = false)
                }
            },
            containerColor = IosColors.CardBackground
        )
    }

    // New Item Dialog (Context-Aware)
    val newItemActionNode = targetNodeForAction
    if (showNewItemDialog && newItemActionNode != null) {
        val targetPath = newItemActionNode.path
        var newFileName by remember { mutableStateOf("") }

        val contextSuggestions = remember(targetPath) {
            when {
                targetPath.contains("/kotlin") || targetPath.contains("/java") -> listOf(
                    "NewClass.kt", "NewInterface.kt", "NewClass.java", "NewInterface.java"
                )
                targetPath.contains("res/layout") -> listOf("activity_second.xml", "item_row.xml", "dialog_custom.xml")
                targetPath.contains("res/values") -> listOf("dimens.xml", "strings_extra.xml", "colors_extra.xml")
                else -> listOf("NewFile.kt", "NewFile.java", "README.md")
            }
        }

        AlertDialog(
            onDismissRequest = { showNewItemDialog = false },
            title = { Text("إنشاء ملف جديد داخل $targetPath", fontSize = 15.sp, color = IosColors.TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = newFileName,
                        onValueChange = { newFileName = it },
                        label = { Text("اسم الملف مع الامتداد") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val previewClean = newFileName.trim()
                    if (previewClean.endsWith(".kt") || previewClean.endsWith(".java")) {
                        val (resolvedPath, resolvedPkg) = com.omnidroid.ide.ui.IDEViewModel.resolveNewFileTarget(
                            projectPackage = project.packageName,
                            fileName = previewClean,
                            requestedPath = "$targetPath/$previewClean"
                        )
                        Text(
                            text = "package $resolvedPkg • $resolvedPath",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = IosColors.Peach,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text("اقتراحات سريعة:", fontSize = 12.sp, color = IosColors.TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        contextSuggestions.forEach { suggestion ->
                            SuggestionChip(
                                onClick = { newFileName = suggestion },
                                label = { Text(suggestion, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newFileName.isNotBlank()) {
                            val fullPath = "$targetPath/${newFileName.trim()}"
                            onCreateFile(newFileName.trim(), fullPath)
                            showNewItemDialog = false
                            targetNodeForAction = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach)
                ) {
                    Text("إنشاء", color = IosColors.AccentContent, maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewItemDialog = false }) {
                    Text("إلغاء", color = IosColors.TextSecondary, maxLines = 1, softWrap = false)
                }
            },
            containerColor = IosColors.CardBackground
        )
    }

    // New Folder Dialog
    val newFolderActionNode = targetNodeForAction
    if (showNewFolderDialog && newFolderActionNode != null) {
        val targetPath = newFolderActionNode.path
        var newFolderName by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("إنشاء مجلد جديد داخل $targetPath", fontSize = 15.sp, color = IosColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("اسم المجلد (مثال: utils أو components)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newFolderName.trim().replace("/", "")
                        if (clean.isNotBlank()) {
                            val fullPath = "$targetPath/$clean"
                            onCreateFolder(fullPath)
                            showNewFolderDialog = false
                            targetNodeForAction = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach)
                ) {
                    Text("إنشاء مجلد", color = IosColors.AccentContent, maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("إلغاء", color = IosColors.TextSecondary, maxLines = 1, softWrap = false)
                }
            },
            containerColor = IosColors.CardBackground
        )
    }

    // Upload / Import File Dialog
    val uploadActionNode = targetNodeForAction
    if (showUploadFileDialog && uploadActionNode != null) {
        val targetPath = uploadActionNode.path
        var uploadFileName by remember { mutableStateOf("NewComponent.kt") }
        var uploadContent by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showUploadFileDialog = false },
            title = { Text("رفع / إضافة ملف إلى $targetPath", fontSize = 15.sp, color = IosColors.TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = uploadFileName,
                        onValueChange = { uploadFileName = it },
                        label = { Text("اسم الملف مع الامتداد") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uploadContent,
                        onValueChange = { uploadContent = it },
                        label = { Text("محتوى الملف / الكود") },
                        placeholder = { Text("الصق الكود أو المحتوى هنا...", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth().height(140.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (uploadFileName.isNotBlank()) {
                            onUploadFile(targetPath, uploadFileName.trim(), uploadContent)
                            showUploadFileDialog = false
                            targetNodeForAction = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach)
                ) {
                    Text("رفع وحفظ", color = IosColors.AccentContent, maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUploadFileDialog = false }) {
                    Text("إلغاء", color = IosColors.TextSecondary, maxLines = 1, softWrap = false)
                }
            },
            containerColor = IosColors.CardBackground
        )
    }

    // Rename Dialog
    val renameActionNode = targetNodeForAction
    if (showRenameDialog && renameActionNode != null) {
        val node = renameActionNode
        var renameText by remember { mutableStateOf(node.name) }

        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("إعادة تسمية ${node.name}", color = IosColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameText.isNotBlank() && renameText != node.name) {
                            if (node is TreeNode.FileNode) {
                                onRenameFile(node.file, renameText.trim())
                            }
                            showRenameDialog = false
                            targetNodeForAction = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach)
                ) {
                    Text("حفظ", color = IosColors.AccentContent, maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("إلغاء", color = IosColors.TextSecondary, maxLines = 1, softWrap = false)
                }
            },
            containerColor = IosColors.CardBackground
        )
    }

    // Delete Confirmation Dialog
    val deleteActionNode = targetNodeForAction
    if (showDeleteConfirmDialog && deleteActionNode != null) {
        val node = deleteActionNode
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("تأكيد الحذف", color = Color(0xFFFF5252)) },
            text = { Text("هل أنت متأكد من حذف ${node.name}؟ لا يمكن التراجع عن هذه العملية.", color = IosColors.TextPrimary) },
            confirmButton = {
                Button(
                    onClick = {
                        if (node is TreeNode.FileNode) {
                            onDeleteFile(node.file)
                        } else if (node is TreeNode.DirectoryNode) {
                            onDeleteFolder(node.path)
                        }
                        showDeleteConfirmDialog = false
                        targetNodeForAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252))
                ) {
                    Text("حذف نهائي", color = Color.White, maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("إلغاء", color = IosColors.TextSecondary, maxLines = 1, softWrap = false)
                }
            },
            containerColor = IosColors.CardBackground
        )
    }

    // Import Image Dialog (With AAPT2 validation)
    val importImgActionNode = targetNodeForAction
    if (showImportImageDialog && importImgActionNode != null) {
        val targetPath = importImgActionNode.path
        var imageName by remember { mutableStateOf("banner_icon") }
        var imageError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showImportImageDialog = false },
            title = { Text("استيراد صورة إلى $targetPath", color = IosColors.TextPrimary, fontSize = 15.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("متطلبات AAPT2: أحرف صغيرة، أرقام وشرطة سفلية فقط.", fontSize = 11.sp, color = IosColors.TextSecondary)
                    OutlinedTextField(
                        value = imageName,
                        onValueChange = {
                            imageName = it
                            val clean = it.lowercase().replace(Regex("[^a-z0-9_]"), "")
                            imageError = if (it != clean) "يسمح فقط بـ [a-z0-9_]" else null
                        },
                        label = { Text("اسم الصورة (بدون الامتداد)") },
                        isError = imageError != null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val activeImageError = imageError
                    if (activeImageError != null) {
                        Text(activeImageError, color = Color(0xFFFF5252), fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = imageName.lowercase().replace(Regex("[^a-z0-9_]"), "_").trim('_')
                        if (clean.isNotBlank()) {
                            onImportImage(targetPath, "$clean.png", "PNG\u0000[IMPORTED_USER_IMAGE]")
                            showImportImageDialog = false
                            targetNodeForAction = null
                        }
                    },
                    enabled = imageError == null && imageName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach)
                ) {
                    Text("استيراد", color = IosColors.AccentContent, maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportImageDialog = false }) {
                    Text("إلغاء", color = IosColors.TextSecondary, maxLines = 1, softWrap = false)
                }
            },
            containerColor = IosColors.CardBackground
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.renderTreeItems(
    nodes: List<TreeNode>,
    depth: Int,
    activeFileId: String?,
    collapsedFolders: Map<String, Boolean>,
    onToggleCollapse: (String) -> Unit,
    onOpenFile: (IdeFile) -> Unit,
    onActionClick: (TreeNode) -> Unit
) {
    for (node in nodes) {
        when (node) {
            is TreeNode.DirectoryNode -> {
                val isCollapsed = collapsedFolders[node.path] ?: false
                item(key = node.path) {
                    TreeDirectoryItem(
                        dir = node,
                        depth = depth,
                        isCollapsed = isCollapsed,
                        onToggle = { onToggleCollapse(node.path) },
                        onMenuClick = { onActionClick(node) }
                    )
                }
                if (!isCollapsed) {
                    renderTreeItems(
                        nodes = node.children,
                        depth = depth + 1,
                        activeFileId = activeFileId,
                        collapsedFolders = collapsedFolders,
                        onToggleCollapse = onToggleCollapse,
                        onOpenFile = onOpenFile,
                        onActionClick = onActionClick
                    )
                }
            }
            is TreeNode.FileNode -> {
                item(key = node.file.id) {
                    TreeFileItem(
                        file = node.file,
                        depth = depth,
                        isActive = node.file.id == activeFileId,
                        onOpenFile = { onOpenFile(node.file) },
                        onMenuClick = { onActionClick(node) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TreeDirectoryItem(
    dir: TreeNode.DirectoryNode,
    depth: Int,
    isCollapsed: Boolean,
    onToggle: () -> Unit,
    onMenuClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(vertical = 4.dp, horizontal = (depth * 12 + 6).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isCollapsed) Icons.Default.ChevronRight else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = IosColors.TextTertiary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = if (isCollapsed) Icons.Default.Folder else Icons.Default.FolderOpen,
            contentDescription = null,
            tint = if (dir.name in listOf("build", ".idea")) IosColors.TextTertiary else IosColors.Peach,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = dir.name,
            style = androidx.compose.ui.text.TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (dir.name in listOf("build", ".idea")) IosColors.TextTertiary else IosColors.TextPrimary
            ),
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onMenuClick) {
            Icon(Icons.Default.MoreVert, contentDescription = null, tint = IosColors.TextTertiary, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun TreeFileItem(
    file: IdeFile,
    depth: Int,
    isActive: Boolean,
    onOpenFile: () -> Unit,
    onMenuClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isActive) IosColors.Peach.copy(alpha = 0.15f) else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenFile() }
            .testTag("file_item_${file.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = (depth * 12 + 26).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LanguageFileIcon(file.language, file.name)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = file.name,
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) IosColors.Peach else IosColors.TextPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onMenuClick) {
                Icon(Icons.Default.MoreVert, contentDescription = null, tint = IosColors.TextTertiary, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun LanguageFileIcon(language: Language, fileName: String) {
    when {
        language == Language.KOTLIN -> Surface(
            shape = RoundedCornerShape(3.dp),
            color = Color(0xFF7F52FF),
            modifier = Modifier.size(15.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("Kt", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        language == Language.JAVA -> Surface(
            shape = RoundedCornerShape(3.dp),
            color = Color(0xFFE76F51),
            modifier = Modifier.size(15.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("J", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        language == Language.XML -> Surface(
            shape = RoundedCornerShape(3.dp),
            color = Color(0xFF2A9D8F),
            modifier = Modifier.size(15.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("<>", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        language in listOf(Language.GRADLE, Language.GRADLE_KTS) -> Surface(
            shape = RoundedCornerShape(3.dp),
            color = Color(0xFF023047),
            modifier = Modifier.size(15.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("G", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00ADB5))
            }
        }
        fileName.endsWith(".png") || fileName.endsWith(".webp") || fileName.endsWith(".jpg") -> {
            Icon(Icons.Default.Image, contentDescription = null, tint = Color(0xFF48CAE4), modifier = Modifier.size(16.dp))
        }
        fileName.endsWith(".jar") || fileName.endsWith(".aar") -> {
            Icon(Icons.Default.Archive, contentDescription = null, tint = Color(0xFFFFB703), modifier = Modifier.size(16.dp))
        }
        else -> {
            Icon(Icons.Default.InsertDriveFile, contentDescription = null, tint = IosColors.TextTertiary, modifier = Modifier.size(16.dp))
        }
    }
}

private fun buildFileTree(files: List<IdeFile>): List<TreeNode> {
    val rootDirs = mutableMapOf<String, TreeNode.DirectoryNode>()
    val rootFiles = mutableListOf<TreeNode.FileNode>()

    for (file in files.sortedBy { it.path }) {
        val parts = file.path.split('/')
        if (parts.size == 1) {
            rootFiles.add(TreeNode.FileNode(file.path, file.name, file))
        } else {
            var currentPath = ""
            var parentDir: TreeNode.DirectoryNode? = null

            for (i in 0 until parts.size - 1) {
                val dirName = parts[i]
                currentPath = if (currentPath.isEmpty()) dirName else "$currentPath/$dirName"

                val existing = if (parentDir == null) {
                    rootDirs.getOrPut(dirName) {
                        TreeNode.DirectoryNode(currentPath, dirName)
                    }
                } else {
                    val child = parentDir.children.filterIsInstance<TreeNode.DirectoryNode>()
                        .find { it.name == dirName }
                    if (child != null) {
                        child
                    } else {
                        val newDir = TreeNode.DirectoryNode(currentPath, dirName)
                        parentDir.children.add(newDir)
                        newDir
                    }
                }
                parentDir = existing
            }

            parentDir?.children?.add(TreeNode.FileNode(file.path, file.name, file))
        }
    }

    val result = mutableListOf<TreeNode>()
    // Put directories first, then files
    result.addAll(rootDirs.values.sortedBy { it.name })
    result.addAll(rootFiles.sortedBy { it.name })
    return result
}

package com.omnidroid.ide.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.omnidroid.ide.editor.CodeEditorView
import com.omnidroid.ide.terminal.ConsoleViewModel
import com.omnidroid.ide.ui.components.IosBottomNavigationBar
import com.omnidroid.ide.ui.components.IosNavTab
import com.omnidroid.ide.ui.components.ProjectFileTreeDrawer
import com.omnidroid.ide.ui.screens.*
import com.omnidroid.ide.ui.theme.IosColors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.LayoutDirection
import com.omnidroid.ide.ui.theme.LocalAppTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IDEHomeScreen(
    viewModel: IDEViewModel = viewModel(),
    consoleViewModel: ConsoleViewModel = viewModel(),
    buildLogViewModel: com.omnidroid.ide.terminal.BuildLogViewModel = viewModel(),
    currentUserId: String? = null,
    currentUserEmail: String? = null,
    onSignOut: () -> Unit = {}
) {
    val context = LocalContext.current
    val currentProject by viewModel.currentProject.collectAsState()

    var activeTab by rememberSaveable { mutableStateOf(IosNavTab.PROJECTS) }
    var isInWorkspaceView by rememberSaveable { mutableStateOf(false) }
    var showCloudSyncModal by remember { mutableStateOf(false) }
    var pendingExportProject by remember { mutableStateOf<com.omnidroid.ide.model.IdeProject?>(null) }
    var settingsInitialSubScreen by remember { mutableStateOf(SettingsSubScreen.MAIN) }

    val coroutineScope = rememberCoroutineScope()

    val safExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        val targetProject = pendingExportProject
        pendingExportProject = null
        if (uri != null && targetProject != null) {
            coroutineScope.launch {
                viewModel.exportProjectZipToUri(context, targetProject, uri)
                    .onSuccess { report ->
                        val msg = "تم تصدير ${report.archiveName} (${report.fileCount} ملف، ${report.compressedBytes / 1024} KB)"
                        consoleViewModel.appendTerminalLine("[EXPORT] $msg | SHA-256: ${report.sha256Hex}")
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, "فشل تصدير ZIP: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                    }
            }
        }
    }

    LaunchedEffect(currentUserId) {
        if (!currentUserId.isNullOrBlank()) {
            viewModel.pullSettingsFromCloud(silentIfMissing = true)
        }
    }

    LaunchedEffect(isInWorkspaceView, currentProject?.id) {
        val activeProj = currentProject
        if (isInWorkspaceView && activeProj != null) {
            consoleViewModel.switchProject(activeProj.id, activeProj.name)
            buildLogViewModel.switchProject(activeProj.id)
        } else {
            consoleViewModel.clearActiveSession()
            buildLogViewModel.clearActiveSession()
        }
    }

    val workspaceProject = currentProject
    if (isInWorkspaceView && workspaceProject != null) {
        val currentFiles by viewModel.currentFiles.collectAsState()
        val activeFile by viewModel.activeFile.collectAsState()
        val openTabs by viewModel.openTabs.collectAsState()
        val diagnostics by viewModel.diagnostics.collectAsState()
        val editorTheme by viewModel.editorTheme.collectAsState()
        val userSettings by viewModel.settingsManager.settings.collectAsState()
        val buildState by viewModel.buildOrchestrator.buildState.collectAsState()
        val buildLogEntries by buildLogViewModel.logEntries.collectAsState()

        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        var showBuildDropdown by remember { mutableStateOf(false) }
        var showMoreMenuDropdown by remember { mutableStateOf(false) }
        var showDependenciesModal by remember { mutableStateOf(false) }
        var showProjectPropertiesModal by remember { mutableStateOf(false) }
        var showResourceManagerModal by remember { mutableStateOf(false) }
        var terminalSheetFraction by remember { mutableFloatStateOf(0f) }
        var showGlobalSearchModal by remember { mutableStateOf(false) }
        var showVirtualEmulator by remember { mutableStateOf(false) }
        var showThemeCustomizer by remember { mutableStateOf(false) }
        var showShortcutsModal by remember { mutableStateOf(false) }
        var showKeymapConfig by remember { mutableStateOf(false) }
        var showAiAssistantModal by remember { mutableStateOf(false) }
        var aiAutoAnalyzeOnOpen by remember { mutableStateOf(false) }
        var showApkInspectorModal by remember { mutableStateOf(false) }
        var apkInspectorInitialTab by remember { mutableIntStateOf(0) }
        var showGitHubAuthDialog by remember { mutableStateOf(false) }
        var showGitHubWorkspaceModal by remember { mutableStateOf(false) }
        var githubWorkspaceInitialTab by remember { mutableIntStateOf(0) }
        val githubSession by viewModel.githubCoordinator.session.collectAsState()
        val gitRepoState by viewModel.gitRepoState.collectAsState()
        val jumpToLine by viewModel.jumpToLine.collectAsState()
        var lastHandledBuildNonce by remember(workspaceProject.id) {
            mutableLongStateOf(viewModel.buildOrchestrator.buildState.value.buildCompletionNonce)
        }
        var showBuildOutcomeDialog by remember(workspaceProject.id) { mutableStateOf(false) }

        val layoutDesignerController = remember(workspaceProject.id) {
            com.omnidroid.ide.designer.LayoutDesignerController(
                onXmlChanged = { updatedXml ->
                    viewModel.updateFileContent(updatedXml)
                }
            )
        }
        DisposableEffect(layoutDesignerController) {
            onDispose { layoutDesignerController.dispose() }
        }

        LaunchedEffect(buildState.buildCompletionNonce, buildState.status, workspaceProject.id) {
            if (buildState.projectId == workspaceProject.id &&
                buildState.buildCompletionNonce > 0L &&
                buildState.buildCompletionNonce != lastHandledBuildNonce &&
                (buildState.status == com.omnidroid.ide.model.BuildStatus.SUCCESS ||
                    buildState.status == com.omnidroid.ide.model.BuildStatus.FAILED)
            ) {
                lastHandledBuildNonce = buildState.buildCompletionNonce
                showBuildOutcomeDialog = true
            }
        }

        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current

        val isAnyOverlayOpen = drawerState.isOpen ||
            drawerState.targetValue != DrawerValue.Closed ||
            showBuildDropdown ||
            showMoreMenuDropdown ||
            showDependenciesModal ||
            showProjectPropertiesModal ||
            showResourceManagerModal ||
            showGlobalSearchModal ||
            showVirtualEmulator ||
            showThemeCustomizer ||
            showShortcutsModal ||
            showKeymapConfig ||
            showCloudSyncModal ||
            showAiAssistantModal ||
            showApkInspectorModal ||
            showGitHubAuthDialog ||
            showGitHubWorkspaceModal ||
            showBuildOutcomeDialog ||
            terminalSheetFraction >= 0.7f

        BackHandler(enabled = true) {
            when {
                showBuildDropdown -> showBuildDropdown = false
                showMoreMenuDropdown -> showMoreMenuDropdown = false
                drawerState.isOpen -> coroutineScope.launch { drawerState.close() }
                else -> {
                    if (userSettings.autoSaveOnExit) {
                        viewModel.flushPendingFileSave()
                    }
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    viewModel.closeCurrentProject()
                    isInWorkspaceView = false
                }
            }
        }

        // ================= FULL IDE WORKSPACE VIEW WITH DRAWER =================
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ProjectFileTreeDrawer(
                    project = workspaceProject,
                    files = currentFiles,
                    activeFile = activeFile,
                    diagnostics = diagnostics,
                    gitManager = viewModel.gitManager,
                    gitUserName = userSettings.gitUserName,
                    gitUserEmail = userSettings.gitUserEmail,
                    onInitGitRepo = { name, email -> viewModel.initGitRepository(name, email) },
                    onStageGitFile = { filePath -> viewModel.stageGitFile(filePath) },
                    onUnstageGitFile = { filePath -> viewModel.unstageGitFile(filePath) },
                    onStageAllGit = { viewModel.stageAllGit() },
                    onCommitGit = { msg, name, email -> viewModel.commitGitChanges(msg, name, email) },
                    onNavigateToFileLine = { file, line ->
                        viewModel.navigateToFileLine(file, line)
                    },
                    onOpenFile = { file -> viewModel.openFile(file) },
                    onCreateFile = { name, path -> viewModel.createFile(name, path) },
                    onCreateFolder = { folderPath -> viewModel.createFolder(folderPath) },
                    onUploadFile = { dir, name, content -> viewModel.uploadFile(dir, name, content) },
                    onRenameFile = { file, newName -> viewModel.renameFile(file, newName) },
                    onDeleteFile = { file -> viewModel.deleteFile(file) },
                    onDeleteFolder = { folderPath -> viewModel.deleteFolder(folderPath) },
                    onImportImage = { dirPath, fileName, content ->
                        viewModel.importImageFile(dirPath, fileName, content)
                    },
                    onOpenDependencies = {
                        coroutineScope.launch { drawerState.close() }
                        showDependenciesModal = true
                    },
                    onOpenProperties = {
                        coroutineScope.launch { drawerState.close() }
                        showProjectPropertiesModal = true
                    },
                    onOpenResourceManager = {
                        coroutineScope.launch { drawerState.close() }
                        showResourceManagerModal = true
                    },
                    githubUserLogin = githubSession?.user?.login,
                    onOpenGitHubAuth = { showGitHubAuthDialog = true },
                    onOpenGitHubWorkspace = { tab ->
                        coroutineScope.launch { drawerState.close() }
                        githubWorkspaceInitialTab = tab
                        showGitHubWorkspaceModal = true
                    },
                    onQuickPushGitHub = {
                        if (githubSession == null) {
                            showGitHubAuthDialog = true
                        } else {
                            coroutineScope.launch {
                                Toast.makeText(context, "جاري دفع المشروع إلى GitHub...", Toast.LENGTH_SHORT).show()
                                viewModel.pushToGitHub("")
                                    .onSuccess { res ->
                                        val msg = "تم دفع ${res.filesUploaded} ملف إلى ${res.owner}/${res.repo} (${res.branch})"
                                        consoleViewModel.appendTerminalLine("[GITHUB] $msg")
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.message ?: "فشل الدفع إلى GitHub", Toast.LENGTH_LONG).show()
                                    }
                            }
                        }
                    },
                    onQuickPullGitHub = {
                        coroutineScope.launch {
                            Toast.makeText(context, "جاري سحب التحديثات من GitHub...", Toast.LENGTH_SHORT).show()
                            viewModel.pullFromGitHub()
                                .onSuccess { count ->
                                    val msg = "تم سحب وتحديث $count ملف من GitHub"
                                    consoleViewModel.appendTerminalLine("[GITHUB] $msg")
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: "فشل السحب من GitHub", Toast.LENGTH_LONG).show()
                                }
                        }
                    },
                    onCloseDrawer = { coroutineScope.launch { drawerState.close() } }
                )
            }
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = workspaceProject.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = IosColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = IosColors.Peach.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = projectTypeBadgeLabel(workspaceProject.type),
                                            color = IosColors.Peach,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                val barActiveFile = activeFile
                                if (barActiveFile != null) {
                                    Text(
                                        text = barActiveFile.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = IosColors.TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            Box {
                                IconButton(
                                    onClick = { showMoreMenuDropdown = true },
                                    modifier = Modifier.testTag("workspace_more_menu_button")
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "المزيد من الخيارات",
                                        tint = IosColors.Peach
                                    )
                                }
                                DropdownMenu(
                                    expanded = showMoreMenuDropdown,
                                    onDismissRequest = { showMoreMenuDropdown = false },
                                    modifier = Modifier
                                        .background(IosColors.CardBackground)
                                        .heightIn(max = 420.dp)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("بحث في المشروع", color = IosColors.TextPrimary, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.FindInPage, contentDescription = null, tint = IosColors.Peach) },
                                        onClick = {
                                            showMoreMenuDropdown = false
                                            showGlobalSearchModal = true
                                        },
                                        modifier = Modifier.testTag("workspace_global_search_button")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("معاينة الجهاز والمحاكي", color = IosColors.TextPrimary, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Smartphone, contentDescription = null, tint = IosColors.Peach) },
                                        onClick = {
                                            showMoreMenuDropdown = false
                                            showVirtualEmulator = true
                                        },
                                        modifier = Modifier.testTag("workspace_emulator_button")
                                    )
                                    if (!currentUserId.isNullOrBlank()) {
                                        DropdownMenuItem(
                                            text = { Text("مزامنة البناء السحابية", color = IosColors.TextPrimary, fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Default.CloudDone, contentDescription = null, tint = Color(0xFF34D399)) },
                                            onClick = {
                                                showMoreMenuDropdown = false
                                                showCloudSyncModal = true
                                            },
                                            modifier = Modifier.testTag("workspace_cloud_sync_button")
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("المساعد الذكي (AI)", color = IosColors.TextPrimary, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = IosColors.Peach) },
                                        onClick = {
                                            showMoreMenuDropdown = false
                                            aiAutoAnalyzeOnOpen = false
                                            showAiAssistantModal = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("GitHub والإصدارات", color = IosColors.TextPrimary, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Hub, contentDescription = null, tint = IosColors.Peach) },
                                        onClick = {
                                            showMoreMenuDropdown = false
                                            githubWorkspaceInitialTab = 0
                                            showGitHubWorkspaceModal = true
                                        },
                                        modifier = Modifier.testTag("workspace_github_menu_item")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("فاحص APK وتوقيع Release", color = IosColors.TextPrimary, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF00E676)) },
                                        onClick = {
                                            showMoreMenuDropdown = false
                                            apkInspectorInitialTab = 0
                                            showApkInspectorModal = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("تصدير المشروع كـ ZIP (SAF)", color = IosColors.TextPrimary, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.IosShare, contentDescription = null, tint = Color(0xFF64B5F6)) },
                                        onClick = {
                                            showMoreMenuDropdown = false
                                            pendingExportProject = workspaceProject
                                            safExportLauncher.launch(com.omnidroid.ide.importer.ProjectExporter.suggestedArchiveName(workspaceProject))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("تخصيص المظهر (Theme)", color = IosColors.TextPrimary, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null, tint = IosColors.Peach) },
                                        onClick = {
                                            showMoreMenuDropdown = false
                                            showThemeCustomizer = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("اختصارات المفاتيح (Shortcuts)", color = IosColors.TextPrimary, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Keyboard, contentDescription = null, tint = IosColors.Peach) },
                                        onClick = {
                                            showMoreMenuDropdown = false
                                            showShortcutsModal = true
                                        }
                                    )
                                    HorizontalDivider(color = IosColors.CardBorder)
                                    DropdownMenuItem(
                                        text = { Text("خروج إلى المشاريع", color = Color(0xFFFF5252), fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = Color(0xFFFF5252)) },
                                        onClick = {
                                            showMoreMenuDropdown = false
                                            if (userSettings.autoSaveOnExit) {
                                                viewModel.flushPendingFileSave()
                                            }
                                            focusManager.clearFocus(force = true)
                                            keyboardController?.hide()
                                            viewModel.closeCurrentProject()
                                            isInWorkspaceView = false
                                        },
                                        modifier = Modifier.testTag("workspace_exit_menu_item")
                                    )
                                }
                            }
                        },
                        actions = {
                            // 1. Build Button ▶ with dropdown directly underneath
                            Box {
                                IconButton(
                                    onClick = { showBuildDropdown = true },
                                    modifier = Modifier.testTag("workspace_build_button")
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "تشغيل / بناء المشروع",
                                        tint = IosColors.Peach,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showBuildDropdown,
                                    onDismissRequest = { showBuildDropdown = false },
                                    modifier = Modifier.background(IosColors.CardBackground)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Debug APK", color = IosColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Android, contentDescription = null, tint = Color(0xFF4CAF50)) },
                                        onClick = {
                                            showBuildDropdown = false
                                            val buildProjectId = workspaceProject.id
                                            if (userSettings.autoOpenTerminalOnBuild) {
                                                terminalSheetFraction = 0.50f
                                            }
                                            if (userSettings.autoClearBuildLogsBeforeBuild) {
                                                buildLogViewModel.clearLogs()
                                            }
                                            buildLogViewModel.setIsBuilding(true, targetProjectId = buildProjectId)
                                            coroutineScope.launch {
                                                viewModel.buildOrchestrator.runBuild(
                                                    project = workspaceProject,
                                                    files = currentFiles,
                                                    buildType = com.omnidroid.ide.model.BuildType.DEBUG_APK,
                                                    onLogEmitted = { log ->
                                                        consoleViewModel.appendTerminalLine(log, targetProjectId = buildProjectId)
                                                        if (log.contains("[ERROR]") || log.contains("[FATAL]") || log.contains("[STDERR]") || log.contains("Exception") || log.contains("FAILED") || log.contains("error:", ignoreCase = true)) {
                                                            buildLogViewModel.captureStderr(log, targetProjectId = buildProjectId)
                                                        } else {
                                                            buildLogViewModel.captureStdout(log, targetProjectId = buildProjectId)
                                                        }
                                                    }
                                                )
                                                buildLogViewModel.setIsBuilding(false, targetProjectId = buildProjectId)
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Release APK", color = IosColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Verified, contentDescription = null, tint = IosColors.Peach) },
                                        onClick = {
                                            showBuildDropdown = false
                                            val buildProjectId = workspaceProject.id
                                            if (userSettings.autoOpenTerminalOnBuild) {
                                                terminalSheetFraction = 0.50f
                                            }
                                            if (userSettings.autoClearBuildLogsBeforeBuild) {
                                                buildLogViewModel.clearLogs()
                                            }
                                            buildLogViewModel.setIsBuilding(true, targetProjectId = buildProjectId)
                                            coroutineScope.launch {
                                                viewModel.buildOrchestrator.runBuild(
                                                    project = workspaceProject,
                                                    files = currentFiles,
                                                    buildType = com.omnidroid.ide.model.BuildType.RELEASE_APK,
                                                    onLogEmitted = { log ->
                                                        consoleViewModel.appendTerminalLine(log, targetProjectId = buildProjectId)
                                                        if (log.contains("[ERROR]") || log.contains("[FATAL]") || log.contains("[STDERR]") || log.contains("Exception") || log.contains("FAILED") || log.contains("error:", ignoreCase = true)) {
                                                            buildLogViewModel.captureStderr(log, targetProjectId = buildProjectId)
                                                        } else {
                                                            buildLogViewModel.captureStdout(log, targetProjectId = buildProjectId)
                                                        }
                                                    }
                                                )
                                                buildLogViewModel.setIsBuilding(false, targetProjectId = buildProjectId)
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Android App Bundle (AAB)", color = IosColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null, tint = Color(0xFF64B5F6)) },
                                        onClick = {
                                            showBuildDropdown = false
                                            val buildProjectId = workspaceProject.id
                                            if (userSettings.autoOpenTerminalOnBuild) {
                                                terminalSheetFraction = 0.50f
                                            }
                                            if (userSettings.autoClearBuildLogsBeforeBuild) {
                                                buildLogViewModel.clearLogs()
                                            }
                                            buildLogViewModel.setIsBuilding(true, targetProjectId = buildProjectId)
                                            coroutineScope.launch {
                                                viewModel.buildOrchestrator.runBuild(
                                                    project = workspaceProject,
                                                    files = currentFiles,
                                                    buildType = com.omnidroid.ide.model.BuildType.AAB_BUNDLE,
                                                    onLogEmitted = { log ->
                                                        consoleViewModel.appendTerminalLine(log, targetProjectId = buildProjectId)
                                                        if (log.contains("[ERROR]") || log.contains("[FATAL]") || log.contains("[STDERR]") || log.contains("Exception") || log.contains("FAILED") || log.contains("error:", ignoreCase = true)) {
                                                            buildLogViewModel.captureStderr(log, targetProjectId = buildProjectId)
                                                        } else {
                                                            buildLogViewModel.captureStdout(log, targetProjectId = buildProjectId)
                                                        }
                                                    }
                                                )
                                                buildLogViewModel.setIsBuilding(false, targetProjectId = buildProjectId)
                                            }
                                        }
                                    )
                                }
                            }

                            // 2. Dependencies button
                            IconButton(
                                onClick = { showDependenciesModal = true },
                                modifier = Modifier.testTag("workspace_dependencies_button")
                            ) {
                                Icon(Icons.Default.Widgets, contentDescription = "المكتبات والتبعيات", tint = IosColors.TextSecondary)
                            }

                            // 3. AI Code Assistant button
                            IconButton(
                                onClick = {
                                    aiAutoAnalyzeOnOpen = false
                                    showAiAssistantModal = true
                                },
                                modifier = Modifier.testTag("workspace_ai_assistant_button")
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = "المساعد الذكي لشرح وإصلاح الكود",
                                    tint = if (diagnostics.any { it.severity == com.omnidroid.ide.model.DiagnosticSeverity.ERROR }) {
                                        Color(0xFFFF8A80)
                                    } else {
                                        IosColors.Peach
                                    }
                                )
                            }

                            // 4. Sidebar Drawer Menu button (In right/start corner)
                            IconButton(
                                onClick = {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    coroutineScope.launch { drawerState.open() }
                                },
                                modifier = Modifier.testTag("workspace_menu_drawer_button")
                            ) {
                                Icon(
                                    Icons.Default.Menu,
                                    contentDescription = "القائمة الجانبية للملفات",
                                    tint = IosColors.Peach
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = IosColors.Surface
                        )
                    )
                },
                containerColor = IosColors.Background
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .consumeWindowInsets(padding)
                        .imePadding()
                ) {
                    // Docked inline progress bar (scoped to the active project only)
                    com.omnidroid.ide.ui.components.BuildProgressOverlay(
                        buildOrchestrator = viewModel.buildOrchestrator,
                        activeProjectId = workspaceProject.id,
                        onAskAiToFix = {
                            aiAutoAnalyzeOnOpen = true
                            showAiAssistantModal = true
                        },
                        onInspectPackage = {
                            apkInspectorInitialTab = 0
                            showApkInspectorModal = true
                        },
                        onOpenSdkManager = {
                            isInWorkspaceView = false
                            settingsInitialSubScreen = SettingsSubScreen.PACKAGES
                            activeTab = IosNavTab.SETTINGS
                        }
                    )

                    // Open File Tabs Bar (strictly LTR, '+' button removed!)
                    if (openTabs.isNotEmpty()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Surface(
                                color = IosColors.CardBackground,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                LazyRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(openTabs) { tab ->
                                        val isSelected = tab.id == activeFile?.id
                                        val displayName = if (userSettings.showFolderForNonUniqueTabs && openTabs.count { it.name == tab.name } > 1) {
                                            "${tab.path.substringBeforeLast("/").substringAfterLast("/")}/${tab.name}"
                                        } else {
                                            tab.name
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isSelected) Color(0xFF2E2419) else Color(0xFF181410),
                                            border = androidx.compose.foundation.BorderStroke(
                                                1.dp,
                                                if (isSelected) IosColors.Peach else Color.Transparent
                                            ),
                                            modifier = Modifier
                                                .clickable { viewModel.openFile(tab) }
                                                .testTag("tab_${tab.name}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                LanguageIconBadge(tab.language)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = displayName,
                                                    style = androidx.compose.ui.text.TextStyle(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (isSelected) IosColors.TextPrimary else IosColors.TextSecondary
                                                    )
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Close Tab",
                                                    tint = IosColors.TextTertiary,
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable { viewModel.closeTab(tab) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Main Editor View & Terminal (Strictly LTR for code, gutter, tabs, and console)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        val animFraction by animateFloatAsState(
                            targetValue = terminalSheetFraction,
                            label = "terminalHeight"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            // Editor Area
                            Box(
                                modifier = Modifier
                                    .weight((1f - animFraction).coerceAtLeast(0.1f))
                                    .fillMaxWidth()
                            ) {
                                val editorFile = activeFile
                                if (editorFile != null) {
                                    val codeEditorSlot: @Composable () -> Unit = {
                                        CodeEditorView(
                                            fileName = editorFile.name,
                                            content = editorFile.content,
                                            language = editorFile.language,
                                            diagnostics = diagnostics,
                                            fileId = editorFile.id,
                                            workspaceFiles = currentFiles,
                                            jumpToLine = jumpToLine,
                                            onJumpHandled = { viewModel.clearJumpToLine() },
                                            onApplyQuickFix = { diag -> viewModel.applyDiagnosticQuickFix(diag) },
                                            theme = editorTheme,
                                            fontSize = userSettings.editorFontSize,
                                            isTextWrapEnabled = userSettings.isTextWrapEnabled,
                                            showLineNumbers = userSettings.showLineNumbers,
                                            showDiagnosticsOverlay = userSettings.showDiagnosticsOverlay,
                                            highlightCurrentLine = userSettings.highlightCurrentLine,
                                            editorKeymap = userSettings.editorKeymap,
                                            enableWorkspaceAutocomplete = userSettings.enableWorkspaceAutocomplete,
                                            acceptCompletionOnEnter = userSettings.acceptCompletionOnEnter,
                                            autoCloseBrackets = userSettings.autoCloseBrackets,
                                            smartAutoIndent = userSettings.smartAutoIndent,
                                            showSymbolBar = userSettings.showSymbolBar,
                                            persistEditorCursorState = userSettings.persistEditorCursorState,
                                            onGlobalSearchRequest = { showGlobalSearchModal = true },
                                            enableAutoComplete = when (editorFile.language) {
                                                com.omnidroid.ide.model.Language.JAVA -> userSettings.javaCodeCompletion
                                                com.omnidroid.ide.model.Language.RUST -> userSettings.rustCodeCompletion
                                                com.omnidroid.ide.model.Language.DART -> userSettings.dartCodeCompletion
                                                com.omnidroid.ide.model.Language.XML -> userSettings.xmlCodeCompletion
                                                else -> userSettings.kotlinCodeCompletion
                                            },
                                            isEditorActive = !isAnyOverlayOpen,
                                            onContentChange = { newContent ->
                                                viewModel.updateFileContent(newContent)
                                            },
                                            onJumpToLine = { line ->
                                                viewModel.navigateToFileLine("", line)
                                            }
                                        )
                                    }

                                    if (com.omnidroid.ide.designer.LayoutXmlEngine.isAndroidLayoutFile(editorFile)) {
                                        com.omnidroid.ide.designer.LayoutDesignerPane(
                                            file = editorFile,
                                            projectName = workspaceProject.name,
                                            projectFiles = currentFiles,
                                            controller = layoutDesignerController,
                                            onJumpToLineInCode = { line ->
                                                viewModel.navigateToFileLine(editorFile.name, line)
                                            },
                                            onOpenEmulator = { showVirtualEmulator = true },
                                            onCreateStringResource = { k, v -> viewModel.upsertStringResource(k, v) },
                                            onCreateColorResource = { k, hex -> viewModel.upsertColorResource(k, hex) },
                                            codeContentSlot = codeEditorSlot
                                        )
                                    } else {
                                        codeEditorSlot()
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Default.Code, contentDescription = null, tint = IosColors.TextTertiary, modifier = Modifier.size(54.dp))
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text("لا يوجد ملف مفتوح", color = IosColors.TextSecondary, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // Draggable Terminal Handle Bar
                            Surface(
                                color = IosColors.Surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(Unit) {
                                        detectVerticalDragGestures { change, dragAmount ->
                                            change.consume()
                                            if (dragAmount < -12f) {
                                                // Dragging upwards
                                                if (terminalSheetFraction <= 0.1f) {
                                                    terminalSheetFraction = 0.50f
                                                } else if (terminalSheetFraction <= 0.65f) {
                                                    terminalSheetFraction = 0.90f
                                                }
                                            } else if (dragAmount > 12f) {
                                                // Dragging downwards
                                                if (terminalSheetFraction >= 0.70f) {
                                                    terminalSheetFraction = 0.50f
                                                } else {
                                                    terminalSheetFraction = 0f
                                                }
                                            }
                                        }
                                    }
                                    .clickable {
                                        terminalSheetFraction = when {
                                            terminalSheetFraction <= 0.05f -> 0.50f
                                            terminalSheetFraction <= 0.65f -> 0.90f
                                            else -> 0f
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Terminal,
                                            contentDescription = null,
                                            tint = if (animFraction > 0.05f) IosColors.Peach else IosColors.TextTertiary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (animFraction <= 0.05f) "Terminal / Console (اسحب لأعلى)" else "Terminal (${(animFraction * 100).toInt()}%)",
                                            color = if (animFraction > 0.05f) IosColors.Peach else IosColors.TextTertiary,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }

                                    // Center handle bar pill
                                    Box(
                                        modifier = Modifier
                                            .width(38.dp)
                                            .height(4.dp)
                                            .background(IosColors.CardBorder, RoundedCornerShape(2.dp))
                                    )

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (animFraction > 0.05f) {
                                            Text(
                                                text = if (animFraction < 0.75f) "ملء الشاشة ↗" else "نصف الشاشة ↘",
                                                color = IosColors.TextTertiary,
                                                fontSize = 10.sp,
                                                modifier = Modifier.clickable {
                                                    terminalSheetFraction = if (terminalSheetFraction < 0.75f) 0.90f else 0.50f
                                                }
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "إغلاق التيرمينال",
                                                tint = IosColors.TextTertiary,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clickable { terminalSheetFraction = 0f }
                                            )
                                        } else {
                                            Icon(
                                                Icons.Default.KeyboardArrowUp,
                                                contentDescription = null,
                                                tint = IosColors.TextTertiary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Dynamic Terminal & Console Sheet
                            if (animFraction > 0.05f) {
                                HorizontalDivider(color = IosColors.CardBorder, thickness = 1.dp)
                                Box(
                                    modifier = Modifier
                                        .weight(animFraction)
                                        .fillMaxWidth()
                                ) {
                                    TerminalConsoleSheet(
                                        viewModel = consoleViewModel,
                                        buildLogViewModel = buildLogViewModel,
                                        currentProject = currentProject,
                                        currentFiles = currentFiles,
                                        diagnostics = diagnostics,
                                        buildOrchestrator = viewModel.buildOrchestrator,
                                        onNavigateToFileLine = { file, line ->
                                            viewModel.navigateToFileLine(file, line)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        // Workspace Dialogs
        val dialogProject = workspaceProject
        if (showDependenciesModal) {
            val buildFile = if (dialogProject?.type?.isRustProject == true) {
                currentFiles.find { it.name == "Cargo.toml" }
                    ?: currentFiles.find { it.name == "build.gradle.kts" || it.name == "build.gradle" || it.name == "pubspec.yaml" }
            } else {
                currentFiles.find {
                    it.name == "build.gradle.kts" || it.name == "build.gradle" || it.name == "pubspec.yaml" || it.name == "Cargo.toml"
                }
            }
        DependenciesModal(
            project = dialogProject,
            buildFile = buildFile,
            onDismiss = { showDependenciesModal = false },
            onInjectDependency = { artifact ->
                val ok = viewModel.injectDependency(artifact)
                if (ok) {
                    consoleViewModel.appendTerminalLine("[DEP] Added dependency: ${artifact.coordinate}")
                }
            },
            onUpdateVersion = { artifact, newVer ->
                viewModel.updateDependencyVersion(artifact, newVer)
                consoleViewModel.appendTerminalLine("[DEP] Updated $artifact -> v$newVer")
            },
            onRemoveDependency = { artifact ->
                viewModel.removeDependency(artifact)
                consoleViewModel.appendTerminalLine("[DEP] Removed dependency: $artifact")
            },
            onSyncProject = {
                consoleViewModel.appendTerminalLine("[GRADLE] Live HTTPS dependency verification started...")
                com.omnidroid.ide.dependencies.RealDependencyResolver.verifyProjectDependencies(currentFiles) { line ->
                    consoleViewModel.appendTerminalLine(line)
                }
            }
        )
    }

    if (showProjectPropertiesModal && dialogProject != null) {
        val proj = dialogProject
        val jarLibs = currentFiles.filter { it.name.endsWith(".jar") || it.name.endsWith(".aar") }
        val installedSdks = com.omnidroid.ide.sdk.SdkPackageManager.getInstance(context).installedPackages.value
        val kotlinVer = installedSdks["kotlin_compiler"]?.version ?: "2.0.20 (embeddable)"
        val javaVer = installedSdks["java_jdk"]?.version ?: "Java 17 (OpenJDK)"
        val rustVer = installedSdks["rust_toolchain"]?.version ?: "Rust 1.84.1 / Cargo"
        AlertDialog(
            onDismissRequest = { showProjectPropertiesModal = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = IosColors.Peach)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("خصائص المشروع", color = IosColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PropertyRow("اسم المشروع", proj.name)
                    PropertyRow("الحزمة (Package)", proj.packageName)
                    PropertyRow("نوع المشروع", proj.type.displayName)
                    PropertyRow("إصدار الهدف (Target SDK)", "API ${proj.targetSdk}")
                    PropertyRow("أدنى إصدار (Min SDK)", "API ${proj.minSdk}")
                    PropertyRow("إجمالي ملفات المشروع", "${currentFiles.size} ملف")
                    PropertyRow("مكتبات JAR/AAR في app/libs", "${jarLibs.size} مكتبة")
                    PropertyRow("توافق Java", javaVer)
                    PropertyRow("إصدار Kotlin", kotlinVer)
                    if (proj.type.isRustProject) {
                        PropertyRow("سلسلة أدوات Rust", rustVer)
                    }
                    HorizontalDivider(color = IosColors.CardBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showProjectPropertiesModal = false
                                pendingExportProject = proj
                                safExportLauncher.launch(com.omnidroid.ide.importer.ProjectExporter.suggestedArchiveName(proj))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_zip_from_properties_btn")
                        ) {
                            Icon(Icons.Default.IosShare, contentDescription = null, modifier = Modifier.size(16.dp), tint = IosColors.Peach)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "تصدير ZIP",
                                color = IosColors.Peach,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                showProjectPropertiesModal = false
                                apkInspectorInitialTab = 1
                                showApkInspectorModal = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("open_keystore_from_properties_btn")
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF34D399))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "مفاتيح التوقيع",
                                color = Color(0xFF34D399),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showProjectPropertiesModal = false },
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "إغلاق",
                        color = IosColors.AccentContent,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            containerColor = IosColors.CardBackground
        )
    }

    if (showGlobalSearchModal && currentProject != null) {
        com.omnidroid.ide.search.GlobalSearchModal(
            files = currentFiles,
            onDismiss = { showGlobalSearchModal = false },
            onNavigateToFileLine = { file, line ->
                viewModel.openFile(file)
                viewModel.navigateToFileLine(file.name, line)
            },
            onReplaceAllConfirmed = { _, _, updatedFiles ->
                viewModel.applyGlobalReplace(updatedFiles)
            }
        )
    }

    if (showResourceManagerModal && dialogProject != null) {
        com.omnidroid.ide.resourcemanager.ResourceManagerModal(
            project = dialogProject,
            files = currentFiles,
            onDismiss = { showResourceManagerModal = false },
            onOpenFile = { file ->
                viewModel.openFile(file)
            },
            onUpdateFileContent = { file, newContent ->
                viewModel.openFile(file)
                viewModel.updateFileContent(newContent)
            },
            onOpenLayoutInDesigner = { file ->
                viewModel.openFile(file)
                layoutDesignerController.forceReparse(file.content)
                layoutDesignerController.setMode(com.omnidroid.ide.designer.DesignerMode.DESIGN)
            }
        )
    }

    if (showVirtualEmulator) {
        com.omnidroid.ide.emulator.VirtualDeviceEmulatorModal(
            currentProject = workspaceProject,
            files = currentFiles,
            lastBuildState = buildState,
            onDismiss = { showVirtualEmulator = false }
        )
    }

    if (showThemeCustomizer) {
        com.omnidroid.ide.theme.ThemeCustomizationModal(
            settingsManager = viewModel.settingsManager,
            onDismiss = { showThemeCustomizer = false }
        )
    }

    if (showShortcutsModal) {
        com.omnidroid.ide.keymap.KeyboardShortcutsModal(
            settingsManager = viewModel.settingsManager,
            onOpenKeymapConfig = {
                showShortcutsModal = false
                showKeymapConfig = true
            },
            onDismiss = { showShortcutsModal = false }
        )
    }

    if (showKeymapConfig) {
        com.omnidroid.ide.keymap.KeymapConfigDialog(
            settingsManager = viewModel.settingsManager,
            onDismiss = { showKeymapConfig = false }
        )
    }

    if (showAiAssistantModal) {
        val recentBuildError = remember(buildState, buildLogEntries) {
            buildState.errorMessage?.let { errMsg ->
                val errorLines = buildLogEntries
                    .filter {
                        it.level == com.omnidroid.ide.terminal.BuildLogLevel.ERROR ||
                            it.level == com.omnidroid.ide.terminal.BuildLogLevel.STDERR
                    }
                    .takeLast(12)
                    .joinToString("\n") { it.message }
                if (errorLines.isBlank()) errMsg else "$errMsg\n$errorLines"
            }
        }
        val agentBridge = remember(viewModel, consoleViewModel, buildLogViewModel, coroutineScope) {
            com.omnidroid.ide.ai.IdeViewModelAgentBridge(
                viewModel = viewModel,
                consoleViewModel = consoleViewModel,
                buildLogViewModel = buildLogViewModel,
                coroutineScope = coroutineScope
            )
        }
        com.omnidroid.ide.ai.AiAssistantModal(
            assistant = viewModel.aiAssistant,
            bridge = agentBridge,
            project = currentProject,
            activeFile = activeFile,
            allFiles = currentFiles,
            diagnostics = diagnostics,
            buildErrorLog = recentBuildError,
            autoAnalyzeOnOpen = aiAutoAnalyzeOnOpen,
            onAutoAnalyzeConsumed = { aiAutoAnalyzeOnOpen = false },
            onOpenAiSettings = { openSkillsDirectly ->
                showAiAssistantModal = false
                aiAutoAnalyzeOnOpen = false
                isInWorkspaceView = false
                settingsInitialSubScreen = if (openSkillsDirectly) {
                    SettingsSubScreen.AI_SKILLS
                } else {
                    SettingsSubScreen.AI
                }
                activeTab = IosNavTab.SETTINGS
            },
            onDismiss = {
                aiAutoAnalyzeOnOpen = false
                showAiAssistantModal = false
            }
        )
    }

    if (showApkInspectorModal) {
        com.omnidroid.ide.compiler.ApkInspectorAndKeystoreModal(
            lastArtifact = buildState.lastArtifact,
            initialTab = apkInspectorInitialTab,
            onDismiss = { showApkInspectorModal = false }
        )
    }

    if (showBuildOutcomeDialog && workspaceProject != null && buildState.projectId == workspaceProject.id) {
        com.omnidroid.ide.ui.components.BuildOutcomeInstallDialog(
            buildState = buildState,
            onInstallApk = { artifact ->
                viewModel.buildOrchestrator.installApk(artifact) { msg ->
                    consoleViewModel.appendTerminalLine(msg, targetProjectId = workspaceProject.id)
                    buildLogViewModel.captureStdout(msg, targetProjectId = workspaceProject.id)
                }
            },
            onInspectArtifact = {
                apkInspectorInitialTab = 0
                showApkInspectorModal = true
            },
            onShareArtifact = { artifact ->
                viewModel.buildOrchestrator.shareArtifact(artifact)
            },
            onOpenSdkManager = {
                isInWorkspaceView = false
                settingsInitialSubScreen = SettingsSubScreen.PACKAGES
                activeTab = IosNavTab.SETTINGS
            },
            onAskAiToFix = {
                aiAutoAnalyzeOnOpen = true
                showAiAssistantModal = true
            },
            onNavigateToDiagnostic = { diag ->
                viewModel.navigateToFileLine(diag.file, diag.line)
            },
            onDismiss = { showBuildOutcomeDialog = false }
        )
    }

    if (showGitHubWorkspaceModal && dialogProject != null) {
        com.omnidroid.ide.ui.components.GitHubWorkspaceModal(
            project = dialogProject,
            repoState = gitRepoState,
            coordinator = viewModel.githubCoordinator,
            initialTab = githubWorkspaceInitialTab,
            onLinkExistingRepo = { url, branch -> viewModel.linkRemoteGitHubRepo(url, branch) },
            onCreateAndLinkRepo = { name, desc, priv -> viewModel.createAndLinkGitHubRepo(name, desc, priv) },
            onSwitchOrCreateBranch = { branch, createNew -> viewModel.switchOrCreateGitHubBranch(branch, createNew) },
            onPushToGitHub = { msg -> viewModel.pushToGitHub(msg) },
            onPullFromGitHub = { viewModel.pullFromGitHub() },
            onRefreshReleases = { viewModel.loadProjectGitHubReleases() },
            onCreateRelease = { tag, title, body, branch, prerelease, assetFile ->
                viewModel.createGitHubRelease(
                    tagName = tag,
                    releaseName = title,
                    body = body,
                    targetBranch = branch,
                    isDraft = false,
                    isPrerelease = prerelease,
                    assetFile = assetFile
                )
            },
            onDismiss = { showGitHubWorkspaceModal = false }
        )
    }

        if (showGitHubAuthDialog) {
            com.omnidroid.ide.ui.components.GitHubAuthDialog(
                coordinator = viewModel.githubCoordinator,
                onDismiss = { showGitHubAuthDialog = false }
            )
        }
    } else {
        // ================= MAIN HUB VIEW WITH FLOATING PILL NAV BAR =================
        val projects by viewModel.projects.collectAsState()
        val hubSettings by viewModel.settingsManager.settings.collectAsState()
        val isSyncingSettings by viewModel.isSyncingSettings.collectAsState()
        val settingsSyncStatus by viewModel.settingsSyncStatus.collectAsState()

        val theme = LocalAppTheme.current
        val density = LocalDensity.current
        val imeInsets = WindowInsets.ime
        val isImeVisible by remember(imeInsets, density) {
            derivedStateOf { imeInsets.getBottom(density) > 0 }
        }
        val bottomBarClearance = if (isImeVisible) 12.dp else 96.dp
        val saveableStateHolder = rememberSaveableStateHolder()
        val tabAlpha = remember { Animatable(1f) }
        var previousRenderedTab by remember { mutableStateOf(activeTab) }

        LaunchedEffect(activeTab) {
            if (previousRenderedTab != activeTab) {
                previousRenderedTab = activeTab
                tabAlpha.snapTo(0.88f)
                tabAlpha.animateTo(1f, animationSpec = tween(durationMillis = 85))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(theme.background)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = tabAlpha.value }
            ) {
                saveableStateHolder.SaveableStateProvider(activeTab.name) {
                    when (activeTab) {
                        IosNavTab.PROJECTS -> {
                            ProjectsScreen(
                                projects = projects,
                                onSelectProject = { proj ->
                                    viewModel.selectProject(proj)
                                    isInWorkspaceView = true
                                },
                                onNavigateToTemplates = { activeTab = IosNavTab.TEMPLATES },
                                onNavigateToGitClone = { activeTab = IosNavTab.GIT_CLONE },
                                onNavigateToImport = { activeTab = IosNavTab.IMPORT },
                                onDeleteProject = { proj ->
                                    consoleViewModel.removeProjectSession(proj.id)
                                    buildLogViewModel.removeProjectSession(proj.id)
                                    viewModel.deleteProject(proj)
                                },
                                currentUserEmail = currentUserEmail,
                                onOpenCloudSync = if (!currentUserId.isNullOrBlank()) {
                                    { showCloudSyncModal = true }
                                } else null,
                                onExportProjectZip = { proj ->
                                    pendingExportProject = proj
                                    safExportLauncher.launch(com.omnidroid.ide.importer.ProjectExporter.suggestedArchiveName(proj))
                                },
                                bottomBarClearance = bottomBarClearance
                            )
                        }

                        IosNavTab.TEMPLATES -> {
                            TemplatesScreen(
                                templatesViewMode = hubSettings.templatesViewMode,
                                onChangeTemplatesViewMode = { mode ->
                                    viewModel.settingsManager.updateSettings { it.copy(templatesViewMode = mode) }
                                },
                                onProjectCreated = { project, files ->
                                    viewModel.createAndSaveProject(project, files)
                                    isInWorkspaceView = true
                                },
                                onBack = { activeTab = IosNavTab.PROJECTS },
                                bottomBarClearance = bottomBarClearance
                            )
                        }

                        IosNavTab.GIT_CLONE -> {
                            GitCloneScreen(
                                coordinator = viewModel.githubCoordinator,
                                onCloneConfirmed = { url, branch ->
                                    viewModel.cloneGitRepository(url, branch).also { res ->
                                        if (res.isSuccess) {
                                            isInWorkspaceView = true
                                        }
                                    }
                                },
                                onCancel = { activeTab = IosNavTab.PROJECTS },
                                bottomBarClearance = bottomBarClearance
                            )
                        }

                        IosNavTab.IMPORT -> {
                            ImportScreen(
                                viewModel = viewModel,
                                onProjectImported = {
                                    isInWorkspaceView = true
                                },
                                onCancel = { activeTab = IosNavTab.PROJECTS },
                                bottomBarClearance = bottomBarClearance
                            )
                        }

                        IosNavTab.SETTINGS -> {
                            SettingsScreen(
                                settingsManager = viewModel.settingsManager,
                                onBackToHome = { activeTab = IosNavTab.PROJECTS },
                                currentUserEmail = currentUserEmail,
                                onOpenCloudSync = { showCloudSyncModal = true },
                                isSyncingSettings = isSyncingSettings,
                                settingsSyncStatus = settingsSyncStatus,
                                onPushSettingsToCloud = { viewModel.pushSettingsToCloud() },
                                onPullSettingsFromCloud = { viewModel.pullSettingsFromCloud(silentIfMissing = false) },
                                onSignOut = onSignOut,
                                initialSubScreen = settingsInitialSubScreen,
                                onInitialSubScreenConsumed = { settingsInitialSubScreen = SettingsSubScreen.MAIN },
                                githubCoordinator = viewModel.githubCoordinator,
                                bottomBarClearance = bottomBarClearance
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !isImeVisible,
                enter = fadeIn(tween(120)) + slideInVertically { it / 2 },
                exit = fadeOut(tween(90)) + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                IosBottomNavigationBar(
                    currentTab = activeTab,
                    onTabSelected = { activeTab = it }
                )
            }
        }
    }

    if (showCloudSyncModal && !currentUserId.isNullOrBlank()) {
        com.omnidroid.ide.sync.CloudBuildsModal(
            userId = currentUserId,
            userEmail = currentUserEmail ?: currentUserId,
            onDismiss = { showCloudSyncModal = false },
            onSignOut = {
                showCloudSyncModal = false
                onSignOut()
            }
        )
    }
}

@Composable
private fun PropertyRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = IosColors.TextSecondary, fontSize = 12.sp)
        Text(
            value,
            color = IosColors.TextPrimary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold
        )
    }
}

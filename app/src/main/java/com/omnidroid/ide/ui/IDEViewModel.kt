package com.omnidroid.ide.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.omnidroid.ide.ai.AiCodeAssistant
import com.omnidroid.ide.ai.AiCodeEdit
import com.omnidroid.ide.compiler.BuildOrchestrator
import com.omnidroid.ide.data.AppDatabase
import com.omnidroid.ide.data.FileEntity
import com.omnidroid.ide.data.ProjectEntity
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.dependencies.LibraryManager
import com.omnidroid.ide.dependencies.MavenArtifact
import com.omnidroid.ide.editor.BackgroundDiagnosticService
import com.omnidroid.ide.editor.DiagnosticsLinter
import com.omnidroid.ide.editor.EditorTheme
import com.omnidroid.ide.git.GitCommit
import com.omnidroid.ide.git.GitManager
import com.omnidroid.ide.git.GitRepoState
import com.omnidroid.ide.github.GitHubApiClient
import com.omnidroid.ide.github.GitHubBranch
import com.omnidroid.ide.github.GitHubCoordinator
import com.omnidroid.ide.github.GitHubPushResult
import com.omnidroid.ide.github.GitHubRelease
import com.omnidroid.ide.github.GitHubUrlParser
import com.omnidroid.ide.importer.ProjectExporter
import com.omnidroid.ide.importer.ProjectImporter
import com.omnidroid.ide.importer.ProjectZipExportReport
import com.omnidroid.ide.importer.ZipEntryInfo
import com.omnidroid.ide.model.*
import com.omnidroid.ide.sdk.SdkPackageManager
import com.omnidroid.ide.sdk.SdkToolchainIndex
import com.omnidroid.ide.sync.SettingsSyncRepository
import com.omnidroid.ide.templates.TemplateManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class IDEViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val dao = db.ideDao()

    val settingsManager = SettingsManager.getInstance(application)
    val buildOrchestrator = BuildOrchestrator(application)
    val backgroundDiagnosticService = BackgroundDiagnosticService()
    val gitManager = GitManager()
    val githubCoordinator = GitHubCoordinator(application, settingsManager = settingsManager)
    val aiAssistant = AiCodeAssistant.getInstance(application)
    private val settingsSyncRepository by lazy { SettingsSyncRepository(application) }
    val gitRepoState: StateFlow<GitRepoState> = gitManager.repoState

    private val _projects = MutableStateFlow<List<IdeProject>>(emptyList())
    val projects: StateFlow<List<IdeProject>> = _projects.asStateFlow()

    private val _currentProject = MutableStateFlow<IdeProject?>(null)
    val currentProject: StateFlow<IdeProject?> = _currentProject.asStateFlow()

    private val _currentFiles = MutableStateFlow<List<IdeFile>>(emptyList())
    val currentFiles: StateFlow<List<IdeFile>> = _currentFiles.asStateFlow()

    private val _openTabs = MutableStateFlow<List<IdeFile>>(emptyList())
    val openTabs: StateFlow<List<IdeFile>> = _openTabs.asStateFlow()

    private val _activeFile = MutableStateFlow<IdeFile?>(null)
    val activeFile: StateFlow<IdeFile?> = _activeFile.asStateFlow()

    private val _diagnostics = MutableStateFlow<List<Diagnostic>>(emptyList())
    val diagnostics: StateFlow<List<Diagnostic>> = _diagnostics.asStateFlow()

    private val _projectDiagnosticsByFile = MutableStateFlow<Map<String, List<Diagnostic>>>(emptyMap())
    val projectDiagnosticsByFile: StateFlow<Map<String, List<Diagnostic>>> = _projectDiagnosticsByFile.asStateFlow()

    private var cachedSdkIndex: SdkToolchainIndex? = null
    private var selectProjectJob: Job? = null
    private var saveFileJob: Job? = null
    private var diagnosticsJob: Job? = null
    private var pendingFileToSave: IdeFile? = null
    @Volatile
    private var savingProjectId: String? = null

    private val safeExceptionHandler = CoroutineExceptionHandler { _, _ ->
        // Prevent uncaught background coroutine exceptions from crashing the UI process
    }

    val editorTheme: StateFlow<EditorTheme> = settingsManager.settings.map { settingsManager.getEditorTheme() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, EditorTheme.AmoledStudio)

    private val _jumpToLine = MutableStateFlow<Int?>(null)
    val jumpToLine: StateFlow<Int?> = _jumpToLine.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _isSyncingSettings = MutableStateFlow(false)
    val isSyncingSettings: StateFlow<Boolean> = _isSyncingSettings.asStateFlow()

    private val _settingsSyncStatus = MutableStateFlow<String?>(null)
    val settingsSyncStatus: StateFlow<String?> = _settingsSyncStatus.asStateFlow()

    private val _lastSettingsSyncMillis = MutableStateFlow<Long?>(null)
    val lastSettingsSyncMillis: StateFlow<Long?> = _lastSettingsSyncMillis.asStateFlow()

    @Volatile
    private var lastGitSignature: Pair<String, Int>? = null

    init {
        com.omnidroid.ide.network.IdeNetworkTrafficRecorder.init(application)
        loadProjects()
        observeBuildDiagnostics()
    }

    private fun observeBuildDiagnostics() {
        viewModelScope.launch {
            buildOrchestrator.buildState.collect { bState ->
                val activeProjId = _currentProject.value?.id
                if (bState.diagnostics.isNotEmpty() &&
                    (bState.projectId == null || bState.projectId == activeProjId)
                ) {
                    val grouped = bState.diagnostics.groupBy { it.file.ifBlank { "_global" } }
                    _projectDiagnosticsByFile.value = _projectDiagnosticsByFile.value + grouped
                    _activeFile.value?.let { active ->
                        runDiagnosticsForFile(active)
                    }
                }
            }
        }
    }

    private fun loadProjects() {
        viewModelScope.launch(safeExceptionHandler) {
            dao.getAllProjects()
                .map { entities -> entities.map { it.toDomain() } }
                .flowOn(Dispatchers.Default)
                .collect { domainProjects ->
                    _projects.value = domainProjects
                    val activeProj = _currentProject.value
                    if (activeProj != null &&
                        activeProj.id != savingProjectId &&
                        domainProjects.none { it.id == activeProj.id }
                    ) {
                        closeCurrentProject()
                    }
                }
        }
    }

    fun flushPendingFileSave() {
        val pending = pendingFileToSave ?: return
        pendingFileToSave = null
        saveFileJob?.cancel()
        saveFileJob = null
        viewModelScope.launch(NonCancellable) {
            dao.updateFile(FileEntity.fromDomain(pending))
        }
    }

    private fun pickDefaultMainFile(files: List<IdeFile>): IdeFile? {
        return files.find { it.name.startsWith("Splash") }
            ?: files.find { it.name.startsWith("Login") }
            ?: files.find { it.name.startsWith("AndroidLauncher") }
            ?: files.find { it.name.startsWith("Main") }
            ?: files.find { it.name.startsWith("App") }
            ?: files.find { it.name.startsWith("Library") }
            ?: files.find { it.name == "main.dart" }
            ?: files.find { it.name == "main.rs" }
            ?: files.find { it.name == "lib.rs" }
            ?: files.find { it.name == "Cargo.toml" }
            ?: files.find { it.language == Language.KOTLIN || it.language == Language.JAVA || it.language == Language.RUST }
            ?: files.firstOrNull()
    }

    fun selectProject(project: IdeProject) {
        flushPendingFileSave()
        selectProjectJob?.cancel()
        diagnosticsJob?.cancel()

        _currentProject.value = project
        _currentFiles.value = emptyList()
        _openTabs.value = emptyList()
        _activeFile.value = null
        _diagnostics.value = emptyList()
        _projectDiagnosticsByFile.value = emptyMap()
        gitManager.resetForNewProject()
        githubCoordinator.resetProjectReleases()
        buildOrchestrator.switchProject(project.id)

        observeProjectFiles(project)
    }

    private fun observeProjectFiles(project: IdeProject) {
        selectProjectJob?.cancel()
        lastGitSignature = null
        selectProjectJob = viewModelScope.launch(safeExceptionHandler) {
            dao.getFilesForProject(project.id)
                .map { fileEntities -> fileEntities.map { it.toDomain() } }
                .flowOn(Dispatchers.Default)
                .collect { files ->
                    if (_currentProject.value?.id != project.id) return@collect
                    if (files.isEmpty() && _currentFiles.value.isNotEmpty()) {
                        return@collect
                    }
                    _currentFiles.value = files
                    val structuralHash = files.asSequence()
                        .map { it.path }
                        .sorted()
                        .fold(files.size) { acc, path -> 31 * acc + path.hashCode() }
                    val newSig = project.id to structuralHash
                    if (lastGitSignature != newSig) {
                        lastGitSignature = newSig
                        withContext(Dispatchers.Default) {
                            runCatching { gitManager.checkOrLoadState(project, files) }
                        }
                    }

                val currentTabs = _openTabs.value
                if (currentTabs.isNotEmpty()) {
                    val syncedTabs = currentTabs.mapNotNull { tab -> files.find { it.id == tab.id } }
                    if (syncedTabs.isNotEmpty()) {
                        _openTabs.value = syncedTabs
                    }
                }

                val currentActive = _activeFile.value
                val matchingActive = currentActive?.let { act -> files.find { it.id == act.id } }
                if (matchingActive == null) {
                    val mainFile = pickDefaultMainFile(files)
                    if (mainFile != null) {
                        openFile(mainFile)
                    }
                } else if (pendingFileToSave?.id != matchingActive.id) {
                    _activeFile.value = matchingActive
                }
            }
        }
    }

    fun closeCurrentProject() {
        flushPendingFileSave()
        selectProjectJob?.cancel()
        diagnosticsJob?.cancel()
        _currentProject.value = null
        _activeFile.value = null
        _openTabs.value = emptyList()
        _currentFiles.value = emptyList()
        _diagnostics.value = emptyList()
        _projectDiagnosticsByFile.value = emptyMap()
        gitManager.resetForNewProject()
        githubCoordinator.resetProjectReleases()
        buildOrchestrator.clearActiveProject()
    }

    fun openFile(file: IdeFile) {
        if (pendingFileToSave != null && pendingFileToSave?.id != file.id) {
            flushPendingFileSave()
        }
        _activeFile.value = file
        if (_openTabs.value.none { it.id == file.id }) {
            _openTabs.value = _openTabs.value + file
        }
        runDiagnosticsForFile(file, debounceMs = 0L)
    }

    fun closeTab(file: IdeFile) {
        if (pendingFileToSave?.id == file.id) {
            flushPendingFileSave()
        }
        val updated = _openTabs.value.filter { it.id != file.id }
        _openTabs.value = updated
        if (_activeFile.value?.id == file.id) {
            _activeFile.value = updated.lastOrNull() ?: _currentFiles.value.firstOrNull()
            _activeFile.value?.let { runDiagnosticsForFile(it, debounceMs = 0L) }
        }
    }

    fun updateFileContent(newContent: String) {
        val current = _activeFile.value ?: return
        if (current.content == newContent) return

        val updated = current.copy(content = newContent)
        _activeFile.value = updated

        _currentFiles.value = _currentFiles.value.map { if (it.id == updated.id) updated else it }
        _openTabs.value = _openTabs.value.map { if (it.id == updated.id) updated else it }

        pendingFileToSave = updated
        saveFileJob?.cancel()
        saveFileJob = viewModelScope.launch {
            delay(300L)
            val target = pendingFileToSave
            if (target != null && target.id == updated.id) {
                dao.updateFile(FileEntity.fromDomain(target))
                if (pendingFileToSave?.id == updated.id && pendingFileToSave?.content == target.content) {
                    pendingFileToSave = null
                }
            }
        }

        runDiagnosticsForFile(updated, debounceMs = 280L)
    }

    private fun runDiagnosticsForFile(file: IdeFile, debounceMs: Long = 0L) {
        val s = settingsManager.settings.value
        val isHighlightingEnabled = when (file.language) {
            Language.JAVA -> s.javaErrorHighlighting
            Language.KOTLIN -> s.kotlinErrorHighlighting
            Language.RUST -> s.rustErrorHighlighting
            else -> true
        }

        if (!isHighlightingEnabled) {
            _diagnostics.value = emptyList()
            return
        }

        diagnosticsJob?.cancel()
        diagnosticsJob = viewModelScope.launch(safeExceptionHandler) {
            try {
                if (debounceMs > 0L) {
                    delay(debounceMs)
                }
                val sdkIndex = cachedSdkIndex ?: withContext(Dispatchers.IO) {
                    runCatching {
                        SdkPackageManager.getInstance(getApplication()).buildSdkToolchainIndex()
                    }.getOrNull()
                }?.also { cachedSdkIndex = it }

                val issues = runCatching {
                    backgroundDiagnosticService.analyzeProjectFileAsync(
                        file = file,
                        allFiles = _currentFiles.value,
                        project = _currentProject.value,
                        sdkIndex = sdkIndex
                    )
                }.getOrDefault(emptyList())

                // Merge any compiler diagnostics from latest failed/active build matching this file
                val buildMatches = buildOrchestrator.buildState.value.diagnostics.filter { b ->
                    b.file.equals(file.path, ignoreCase = true) ||
                        b.file.equals(file.name, ignoreCase = true) ||
                        (file.path.endsWith("/${b.file.trimStart('/')}", ignoreCase = true) && b.file.isNotBlank())
                }

                val merged = (issues + buildMatches)
                    .distinctBy { "${it.line}:${it.column}:${it.message}" }
                    .sortedWith(compareBy<Diagnostic> { it.line }.thenBy { it.column })

                _projectDiagnosticsByFile.value = _projectDiagnosticsByFile.value + (file.path to merged)
                if (_activeFile.value?.id == file.id) {
                    _diagnostics.value = merged
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Non-fatal diagnostic failure must not crash IDE workspace
            }
        }
    }

    // Git & GitHub Integration Actions
    private suspend fun upsertProjectMetaFiles(metaFiles: List<IdeFile>) {
        if (metaFiles.isEmpty()) return
        val existingByPath = _currentFiles.value.associateBy { it.path }
        val normalized = metaFiles.map { meta ->
            val old = existingByPath[meta.path]
            if (old != null) meta.copy(id = old.id) else meta
        }
        val replacedPaths = normalized.map { it.path }.toSet()
        _currentFiles.value = _currentFiles.value.filterNot { it.path in replacedPaths } + normalized
        dao.insertFiles(normalized.map { FileEntity.fromDomain(it) })
    }

    fun initGitRepository(authorName: String, authorEmail: String) {
        val project = _currentProject.value ?: return
        viewModelScope.launch {
            val newFiles = gitManager.initRepository(project, _currentFiles.value, authorName, authorEmail)
            upsertProjectMetaFiles(newFiles)
        }
    }

    fun stageGitFile(path: String) {
        gitManager.stageFile(path, _currentFiles.value)
    }

    fun unstageGitFile(path: String) {
        gitManager.unstageFile(path, _currentFiles.value)
    }

    fun stageAllGit() {
        gitManager.stageAll(_currentFiles.value)
    }

    fun unstageAllGit() {
        gitManager.unstageAll(_currentFiles.value)
    }

    fun commitGitChanges(message: String, authorName: String, authorEmail: String): GitCommit? {
        val project = _currentProject.value
        val commit = gitManager.commitChanges(message, authorName, authorEmail, _currentFiles.value)
        if (commit != null && project != null) {
            viewModelScope.launch {
                upsertProjectMetaFiles(listOf(gitManager.buildStateMetadataFile(project.id)))
            }
        }
        return commit
    }

    suspend fun linkRemoteGitHubRepo(rawUrlOrSlug: String, branchOverride: String? = null): Result<String> {
        val project = _currentProject.value
            ?: return Result.failure(IllegalStateException("لا يوجد مشروع مفتوح حالياً."))
        val parsed = GitHubUrlParser.parse(rawUrlOrSlug).getOrElse { return Result.failure(it) }
        if (!parsed.isGitHub) {
            return Result.failure(IllegalArgumentException("يرجى إدخال رابط GitHub صالح أو الصيغة owner/repo."))
        }
        val token = githubCoordinator.session.value?.token
        val repoInfo = githubCoordinator.apiClient.getRepository(parsed.owner, parsed.repo, token)
            .getOrElse { return Result.failure(it) }
        val branches = githubCoordinator.apiClient.listBranches(parsed.owner, parsed.repo, token)
            .getOrNull()?.map { it.name }.orEmpty()
        val chosenBranch = branchOverride?.takeIf { it.isNotBlank() }
            ?: parsed.branchHint
            ?: repoInfo.defaultBranch.ifBlank { "main" }

        val s = settingsManager.settings.value
        val metaFiles = gitManager.linkRemoteRepository(
            projectId = project.id,
            owner = repoInfo.ownerLogin,
            repo = repoInfo.name,
            remoteUrl = repoInfo.htmlUrl.ifBlank { "https://github.com/${repoInfo.fullName}" },
            branch = chosenBranch,
            availableBranches = branches,
            authorName = s.gitUserName,
            authorEmail = s.gitUserEmail,
            files = _currentFiles.value
        )
        upsertProjectMetaFiles(metaFiles)
        githubCoordinator.loadReleases(repoInfo.ownerLogin, repoInfo.name)
        return Result.success("تم ربط المشروع بمستودع ${repoInfo.fullName} (فرع $chosenBranch)")
    }

    suspend fun createAndLinkGitHubRepo(
        repoName: String,
        description: String,
        isPrivate: Boolean
    ): Result<String> {
        val project = _currentProject.value
            ?: return Result.failure(IllegalStateException("لا يوجد مشروع مفتوح حالياً."))
        val token = githubCoordinator.session.value?.token
            ?: return Result.failure(IllegalStateException("يرجى تسجيل الدخول إلى GitHub أولاً."))

        val createdRes = githubCoordinator.apiClient.createRepository(
            token = token,
            name = repoName,
            description = description,
            isPrivate = isPrivate
        )
        val repoInfo = createdRes.getOrElse { return Result.failure(it) }
        val s = settingsManager.settings.value
        val metaFiles = gitManager.linkRemoteRepository(
            projectId = project.id,
            owner = repoInfo.ownerLogin,
            repo = repoInfo.name,
            remoteUrl = repoInfo.htmlUrl,
            branch = repoInfo.defaultBranch.ifBlank { "main" },
            availableBranches = listOf(repoInfo.defaultBranch.ifBlank { "main" }),
            authorName = s.gitUserName,
            authorEmail = s.gitUserEmail,
            files = _currentFiles.value
        )
        upsertProjectMetaFiles(metaFiles)
        githubCoordinator.refreshUserRepositories()
        return Result.success("تم إنشاء المستودع ${repoInfo.fullName} وربطه بالمشروع!")
    }

    suspend fun switchOrCreateGitHubBranch(branchName: String, createNew: Boolean): Result<String> {
        val project = _currentProject.value
            ?: return Result.failure(IllegalStateException("لا يوجد مشروع مفتوح حالياً."))
        val state = gitManager.repoState.value
        val cleanBranch = branchName.trim()
        if (cleanBranch.isBlank()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال اسم الفرع."))
        }
        var remoteBranches = state.availableBranches
        if (state.hasRemoteLinked) {
            val token = githubCoordinator.session.value?.token
            if (createNew) {
                if (token.isNullOrBlank()) {
                    return Result.failure(IllegalStateException("يرجى تسجيل الدخول إلى GitHub لإنشاء فرع بعيد."))
                }
                githubCoordinator.apiClient.createBranch(
                    token = token,
                    owner = state.remoteOwner,
                    repo = state.remoteRepo,
                    newBranch = cleanBranch,
                    fromBranch = state.currentBranch.ifBlank { "main" }
                ).getOrElse { return Result.failure(it) }
            }
            remoteBranches = githubCoordinator.apiClient.listBranches(state.remoteOwner, state.remoteRepo, token)
                .getOrNull()?.map { it.name } ?: remoteBranches
        }
        val s = settingsManager.settings.value
        val metaFiles = gitManager.switchBranch(
            projectId = project.id,
            branchName = cleanBranch,
            availableBranches = remoteBranches,
            authorName = s.gitUserName,
            authorEmail = s.gitUserEmail
        )
        upsertProjectMetaFiles(metaFiles)
        return Result.success("الفرع النشط الآن: $cleanBranch")
    }

    suspend fun pushToGitHub(commitMessage: String): Result<GitHubPushResult> {
        val project = _currentProject.value
            ?: return Result.failure(IllegalStateException("لا يوجد مشروع مفتوح حالياً."))
        val state = gitManager.repoState.value
        if (!state.hasRemoteLinked) {
            return Result.failure(IllegalStateException("المشروع غير مرتبط بمستودع GitHub بعد. اربطه أو أنشئ مستودعاً أولاً."))
        }
        val session = githubCoordinator.session.value
            ?: return Result.failure(IllegalStateException("يرجى تسجيل الدخول إلى GitHub قبل الرفع (Push)."))

        val files = _currentFiles.value
        val s = settingsManager.settings.value
        val authorName = s.gitUserName.ifBlank { session.user.displayTitle }
        val authorEmail = s.gitUserEmail.ifBlank { session.user.email.ifBlank { "${session.user.login}@users.noreply.github.com" } }
        val branch = state.currentBranch.ifBlank { "main" }
        val message = commitMessage.trim().ifBlank { "Update ${project.name} from OmniDroid Studio" }

        val pushRes = githubCoordinator.apiClient.pushProjectFiles(
            token = session.token,
            owner = state.remoteOwner,
            repo = state.remoteRepo,
            branch = branch,
            commitMessage = message,
            files = files,
            deletedPaths = gitManager.getDeletedTrackedPaths(files),
            authorName = authorName,
            authorEmail = authorEmail
        )

        pushRes.onSuccess { pushed ->
            val metaFiles = gitManager.markRemotePushed(
                projectId = project.id,
                files = files,
                commitSha = pushed.commitSha,
                message = message,
                authorName = authorName,
                authorEmail = authorEmail,
                branch = branch
            )
            upsertProjectMetaFiles(metaFiles)
        }
        return pushRes
    }

    suspend fun pullFromGitHub(): Result<Int> {
        val project = _currentProject.value
            ?: return Result.failure(IllegalStateException("لا يوجد مشروع مفتوح حالياً."))
        val state = gitManager.repoState.value
        if (!state.hasRemoteLinked) {
            return Result.failure(IllegalStateException("المشروع غير مرتبط بمستودع GitHub لسحب التحديثات."))
        }
        val branch = state.currentBranch.ifBlank { "main" }
        val pulledRes = githubCoordinator.pullLatestIntoProject(
            project = project,
            existingFiles = _currentFiles.value,
            owner = state.remoteOwner,
            repo = state.remoteRepo,
            branch = branch
        )
        return pulledRes.map { syncedFiles ->
            val existingByPath = _currentFiles.value.associateBy { it.path }
            val currentOpenIds = _openTabs.value.map { it.id }.toSet()
            val s = settingsManager.settings.value
            val metaFiles = gitManager.markRemotePulled(
                projectId = project.id,
                syncedFiles = syncedFiles,
                branch = branch,
                remoteOwner = state.remoteOwner,
                remoteRepo = state.remoteRepo,
                remoteUrl = state.remoteUrl,
                authorName = s.gitUserName,
                authorEmail = s.gitUserEmail
            )
            val allUpdated = syncedFiles.filterNot { f -> metaFiles.any { it.path == f.path } } + metaFiles
            val oldNonGitIds = existingByPath.values.filterNot { f -> allUpdated.any { it.path == f.path } }.map { it.id }
            oldNonGitIds.forEach { dao.deleteFileById(it) }
            dao.insertFiles(allUpdated.map { FileEntity.fromDomain(it) })
            _currentFiles.value = allUpdated
            _openTabs.value = allUpdated.filter { it.id in currentOpenIds }
            val activePath = _activeFile.value?.path
            val matchedActive = allUpdated.find { it.path == activePath } ?: pickDefaultMainFile(allUpdated)
            _activeFile.value = matchedActive
            matchedActive?.let { runDiagnosticsForFile(it, debounceMs = 0L) }
            syncedFiles.size
        }
    }

    suspend fun loadProjectGitHubReleases(): Result<List<GitHubRelease>> {
        val state = gitManager.repoState.value
        if (!state.hasRemoteLinked) {
            return Result.failure(IllegalStateException("المشروع غير مرتبط بمستودع GitHub."))
        }
        return githubCoordinator.loadReleases(state.remoteOwner, state.remoteRepo)
    }

    suspend fun createGitHubRelease(
        tagName: String,
        releaseName: String,
        body: String,
        targetBranch: String,
        isDraft: Boolean,
        isPrerelease: Boolean,
        assetFile: File?
    ): Result<GitHubRelease> {
        val state = gitManager.repoState.value
        if (!state.hasRemoteLinked) {
            return Result.failure(IllegalStateException("المشروع غير مرتبط بمستودع GitHub."))
        }
        val token = githubCoordinator.session.value?.token
            ?: return Result.failure(IllegalStateException("يرجى تسجيل الدخول إلى GitHub لإنشاء إصدار."))

        val releaseRes = githubCoordinator.apiClient.createRelease(
            token = token,
            owner = state.remoteOwner,
            repo = state.remoteRepo,
            tagName = tagName,
            releaseName = releaseName,
            body = body,
            targetCommitish = targetBranch.ifBlank { state.currentBranch.ifBlank { "main" } },
            isDraft = isDraft,
            isPrerelease = isPrerelease
        )

        val created = releaseRes.getOrElse { return Result.failure(it) }
        var finalRelease = created
        if (assetFile != null && assetFile.exists()) {
            val mime = if (assetFile.extension.equals("aab", true)) {
                "application/octet-stream"
            } else {
                "application/vnd.android.package-archive"
            }
            val uploadRes = githubCoordinator.apiClient.uploadReleaseAsset(
                token = token,
                owner = state.remoteOwner,
                repo = state.remoteRepo,
                releaseId = created.id,
                assetFile = assetFile,
                contentType = mime
            )
            uploadRes.onSuccess { asset ->
                finalRelease = created.copy(assets = created.assets + asset)
            }.onFailure { err ->
                githubCoordinator.loadReleases(state.remoteOwner, state.remoteRepo)
                return Result.failure(
                    IllegalStateException("تم إنشاء الإصدار ${created.tagName} ولكن تعذر رفع الملف المرفق: ${err.message}")
                )
            }
        }
        githubCoordinator.loadReleases(state.remoteOwner, state.remoteRepo)
        return Result.success(finalRelease)
    }

    // Global Search and Replace Action
    fun applyGlobalReplace(updatedFiles: List<IdeFile>) {
        viewModelScope.launch {
            _currentFiles.value = updatedFiles
            dao.insertFiles(updatedFiles.map { FileEntity.fromDomain(it) })
            val currentAct = _activeFile.value
            if (currentAct != null) {
                val updatedAct = updatedFiles.find { it.id == currentAct.id }
                if (updatedAct != null) {
                    _activeFile.value = updatedAct
                    runDiagnosticsForFile(updatedAct)
                }
            }
        }
    }

    /**
     * Upserts a `<string>` entry in `values/strings.xml` without changing the active editor tab.
     */
    fun upsertStringResource(key: String, value: String) {
        val cleanKey = key.trim().replace(" ", "_")
        if (cleanKey.isBlank()) return
        val existing = _currentFiles.value.find {
            it.path.replace('\\', '/').contains("values/strings.xml", ignoreCase = true)
        } ?: return
        val updated = existing.copy(
            content = com.omnidroid.ide.designer.LayoutXmlEngine.upsertStringResource(existing.content, cleanKey, value)
        )
        persistBackgroundFileUpdate(updated)
    }

    /**
     * Upserts a `<color>` entry in `values/colors.xml` without changing the active editor tab.
     */
    fun upsertColorResource(key: String, hexValue: String) {
        val cleanKey = key.trim().replace(" ", "_")
        if (cleanKey.isBlank()) return
        val existing = _currentFiles.value.find {
            it.path.replace('\\', '/').contains("values/colors.xml", ignoreCase = true)
        } ?: return
        val updated = existing.copy(
            content = com.omnidroid.ide.designer.LayoutXmlEngine.upsertColorResource(existing.content, cleanKey, hexValue)
        )
        persistBackgroundFileUpdate(updated)
    }

    private fun persistBackgroundFileUpdate(updated: IdeFile) {
        _currentFiles.value = _currentFiles.value.map { if (it.id == updated.id) updated else it }
        _openTabs.value = _openTabs.value.map { if (it.id == updated.id) updated else it }
        if (_activeFile.value?.id == updated.id) {
            _activeFile.value = updated
        }
        viewModelScope.launch(safeExceptionHandler) {
            dao.updateFile(FileEntity.fromDomain(updated))
        }
    }

    fun createAndSaveProject(project: IdeProject, files: List<IdeFile>) {
        flushPendingFileSave()
        selectProjectJob?.cancel()
        diagnosticsJob?.cancel()

        savingProjectId = project.id
        // Publish project + initial files synchronously so Workspace renders immediately without a null/stale flash
        _currentProject.value = project
        _currentFiles.value = files
        _diagnostics.value = emptyList()
        _projectDiagnosticsByFile.value = emptyMap()
        val initialFile = pickDefaultMainFile(files)
        _openTabs.value = listOfNotNull(initialFile)
        _activeFile.value = initialFile
        gitManager.resetForNewProject()
        githubCoordinator.resetProjectReleases()
        buildOrchestrator.switchProject(project.id)

        viewModelScope.launch(safeExceptionHandler) {
            try {
                dao.insertProject(ProjectEntity.fromDomain(project))
                dao.insertFiles(files.map { FileEntity.fromDomain(it) })
            } finally {
                if (savingProjectId == project.id) {
                    savingProjectId = null
                }
            }
            if (_currentProject.value?.id == project.id) {
                withContext(Dispatchers.Default) {
                    runCatching { gitManager.checkOrLoadState(project, files) }
                }
                initialFile?.let { runDiagnosticsForFile(it, debounceMs = 0L) }
                observeProjectFiles(project)
            }
        }
    }

    fun createProject(
        name: String,
        packageName: String,
        templateId: String = "empty",
        language: String = "Kotlin",
        minSdk: Int = 24,
        targetSdk: Int = 36
    ) {
        viewModelScope.launch(safeExceptionHandler) {
            val (project, files) = withContext(Dispatchers.Default) {
                TemplateManager.createProject(name, packageName, templateId, language, minSdk, targetSdk)
            }
            createAndSaveProject(project, files)
        }
    }

    fun createProject(name: String, packageName: String, type: ProjectType) {
        createProject(name, packageName, type.name.lowercase(), "Kotlin", 24, 36)
    }

    suspend fun cloneGitRepository(repoUrl: String, branch: String): Result<String> {
        _isImporting.value = true
        return try {
            val s = settingsManager.settings.value
            val result = GitManager.cloneRepository(
                context = getApplication(),
                apiClient = githubCoordinator.apiClient,
                rawInput = repoUrl,
                branch = branch,
                token = githubCoordinator.session.value?.token,
                authorName = s.gitUserName,
                authorEmail = s.gitUserEmail
            )
            result.map { imported ->
                dao.insertProject(ProjectEntity.fromDomain(imported.project))
                dao.insertFiles(imported.files.map { FileEntity.fromDomain(it) })
                selectProject(imported.project)
                imported.summaryMessage
            }
        } finally {
            _isImporting.value = false
        }
    }

    // ================= REAL IMPORT IMPLEMENTATION =================

    fun importProjectFromDirectory(
        dirPath: String,
        customName: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val targetDir = File(dirPath)
                if (!targetDir.exists()) {
                    onResult(false, "المسار غير موجود: $dirPath")
                    return@launch
                }

                val result = ProjectImporter.importDirectory(targetDir, customName)
                dao.insertProject(ProjectEntity.fromDomain(result.project))
                dao.insertFiles(result.files.map { FileEntity.fromDomain(it) })
                selectProject(result.project)
                onResult(true, result.summaryMessage)
            } catch (e: Exception) {
                onResult(false, "فشل استيراد المجلد: ${e.message}")
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun importProjectFromZip(
        zipPath: String,
        customName: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val zipFile = File(zipPath)
                if (!zipFile.exists()) {
                    onResult(false, "ملف ZIP غير موجود: $zipPath")
                    return@launch
                }

                val targetName = customName ?: zipFile.nameWithoutExtension.ifBlank { "ImportedZipProject" }
                val targetDir = File(getApplication<Application>().filesDir, "projects/$targetName")

                val result = ProjectImporter.extractAndImportZip(zipFile, targetDir, targetName)
                dao.insertProject(ProjectEntity.fromDomain(result.project))
                dao.insertFiles(result.files.map { FileEntity.fromDomain(it) })
                selectProject(result.project)
                onResult(true, "تم استخراج واستيراد ${result.files.size} ملفات بنجاح!")
            } catch (e: Exception) {
                onResult(false, "فشل فك ضغط واستيراد ملف الـ ZIP: ${e.message}")
            } finally {
                _isImporting.value = false
            }
        }
    }

    suspend fun inspectZip(zipPath: String): List<ZipEntryInfo> {
        val file = File(zipPath)
        return ProjectImporter.inspectZip(file)
    }

    suspend fun inspectZipUri(context: Context, uri: Uri): List<ZipEntryInfo> {
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            ProjectImporter.inspectZipStream(stream)
        } ?: throw IllegalStateException("تعذر فتح ملف ZIP المختار.")
    }

    fun importProjectFromZipUri(
        context: Context,
        uri: Uri,
        displayName: String,
        customName: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val baseName = customName?.takeIf { it.isNotBlank() }
                    ?: displayName.removeSuffix(".zip").ifBlank { "ImportedZipProject" }
                val targetDir = File(getApplication<Application>().filesDir, "projects/$baseName")
                val result = context.contentResolver.openInputStream(uri)?.use { stream ->
                    ProjectImporter.extractAndImportZipStream(
                        inputStream = stream,
                        archiveDisplayName = displayName,
                        targetDir = targetDir,
                        customName = customName
                    )
                } ?: throw IllegalStateException("تعذر قراءة ملف ZIP عبر نظام الملفات.")
                dao.insertProject(ProjectEntity.fromDomain(result.project))
                dao.insertFiles(result.files.map { FileEntity.fromDomain(it) })
                selectProject(result.project)
                onResult(true, result.summaryMessage)
            } catch (e: Exception) {
                onResult(false, "فشل استيراد ملف الـ ZIP: ${e.message}")
            } finally {
                _isImporting.value = false
            }
        }
    }

    suspend fun exportProjectZipToUri(
        context: Context,
        project: IdeProject,
        uri: Uri,
        includeBuildOutputs: Boolean = false
    ): Result<ProjectZipExportReport> {
        return runCatching {
            val filesToExport = if (_currentProject.value?.id == project.id && _currentFiles.value.isNotEmpty()) {
                _currentFiles.value
            } else {
                dao.getFilesForProject(project.id).first().map { it.toDomain() }
            }
            context.contentResolver.openOutputStream(uri)?.use { os ->
                ProjectExporter.exportProjectToStream(
                    project = project,
                    files = filesToExport,
                    outputStream = os,
                    archiveName = ProjectExporter.suggestedArchiveName(project),
                    includeBuildOutputs = includeBuildOutputs
                )
            } ?: throw IllegalStateException("تعذر فتح مسار الحفظ لتصدير الأرشيف.")
        }
    }

    fun applyAiEdit(edit: AiCodeEdit): Boolean {
        val targetFile = _currentFiles.value.find {
            it.path.equals(edit.filePath, ignoreCase = true) ||
                it.path.endsWith("/${edit.filePath.trimStart('/')}", ignoreCase = true) ||
                it.name.equals(edit.filePath.substringAfterLast('/'), ignoreCase = true)
        } ?: _activeFile.value ?: return false

        val updatedContent = AiCodeAssistant.applyEditToContent(targetFile.content, edit) ?: return false
        val updatedFile = targetFile.copy(content = updatedContent)
        _currentFiles.value = _currentFiles.value.map { if (it.id == updatedFile.id) updatedFile else it }
        _openTabs.value = _openTabs.value.map { if (it.id == updatedFile.id) updatedFile else it }
        if (_activeFile.value?.id == updatedFile.id || _activeFile.value == null) {
            _activeFile.value = updatedFile
            runDiagnosticsForFile(updatedFile)
        }
        viewModelScope.launch {
            dao.updateFile(FileEntity.fromDomain(updatedFile))
        }
        return true
    }

    fun upsertFileByPath(rawPath: String, content: String): Pair<Boolean, String> {
        val proj = _currentProject.value ?: return false to "لا يوجد مشروع مفتوح."
        val cleanPath = rawPath.trim().replace('\\', '/').trimStart('/')
        if (cleanPath.isBlank()) return false to "مسار الملف فارغ."
        val existing = _currentFiles.value.find {
            it.path.equals(cleanPath, ignoreCase = true) ||
                it.path.endsWith("/$cleanPath", ignoreCase = true)
        }
        if (existing != null) {
            val updatedFile = existing.copy(content = content)
            _currentFiles.value = _currentFiles.value.map { if (it.id == updatedFile.id) updatedFile else it }
            _openTabs.value = _openTabs.value.map { if (it.id == updatedFile.id) updatedFile else it }
            if (_activeFile.value?.id == updatedFile.id) {
                _activeFile.value = updatedFile
                runDiagnosticsForFile(updatedFile)
            }
            viewModelScope.launch {
                dao.updateFile(FileEntity.fromDomain(updatedFile))
            }
            return true to "تم تحديث الملف ${updatedFile.path}"
        } else {
            val fileName = cleanPath.substringAfterLast('/')
            val (resolvedPath, _) = resolveNewFileTarget(proj.packageName, fileName, cleanPath)
            val newFile = IdeFile(
                id = UUID.randomUUID().toString(),
                projectId = proj.id,
                name = fileName,
                path = resolvedPath,
                content = content,
                language = Language.fromFileName(fileName)
            )
            _currentFiles.value = _currentFiles.value + newFile
            _openTabs.value = _openTabs.value + newFile
            _activeFile.value = newFile
            viewModelScope.launch {
                dao.insertFile(FileEntity.fromDomain(newFile))
            }
            return true to "تم إنشاء الملف $resolvedPath"
        }
    }

    fun upsertXmlResource(tagType: String, rawKey: String, rawValue: String): Pair<Boolean, String> {
        val proj = _currentProject.value ?: return false to "لا يوجد مشروع مفتوح."
        val safeKey = rawKey.trim().lowercase().replace(Regex("[^a-z0-9_]"), "_")
        if (safeKey.isBlank()) return false to "اسم المورد غير صالح."
        val isColor = tagType.equals("color", ignoreCase = true)
        val targetName = if (isColor) "colors.xml" else "strings.xml"
        val existing = _currentFiles.value.find {
            it.name.equals(targetName, ignoreCase = true) && it.path.contains("values")
        }
        val escapedVal = rawValue
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val newEntryLine = if (isColor) {
            "    <color name=\"$safeKey\">$rawValue</color>"
        } else {
            "    <string name=\"$safeKey\">$escapedVal</string>"
        }
        val currentContent = existing?.content ?: "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n</resources>\n"
        val entryRegex = if (isColor) {
            Regex("""<color\s+name=["']${Regex.escape(safeKey)}["'][^>]*>.*?</color>""")
        } else {
            Regex("""<string\s+name=["']${Regex.escape(safeKey)}["'][^>]*>.*?</string>""")
        }
        val updatedContent = when {
            entryRegex.containsMatchIn(currentContent) ->
                entryRegex.replace(currentContent, newEntryLine.trim())
            currentContent.contains("</resources>") ->
                currentContent.replace("</resources>", "$newEntryLine\n</resources>")
            else ->
                "$currentContent\n<resources>\n$newEntryLine\n</resources>\n"
        }
        val targetPath = existing?.path ?: "app/src/main/res/values/$targetName"
        return upsertFileByPath(targetPath, updatedContent).let { (ok, _) ->
            if (ok) true to "تم حفظ @$tagType/$safeKey في $targetPath"
            else false to "تعذر حفظ المورد @$tagType/$safeKey"
        }
    }

    fun pushSettingsToCloud() {
        viewModelScope.launch(safeExceptionHandler) {
            _isSyncingSettings.value = true
            _settingsSyncStatus.value = "جاري رفع الإعدادات والثيم إلى Firestore..."
            val result = runCatching { settingsSyncRepository.pushSettings(settingsManager.settings.value) }
                .getOrElse { Result.failure(it) }
            result
                .onSuccess { ts ->
                    _lastSettingsSyncMillis.value = ts
                    _settingsSyncStatus.value = "تم رفع الإعدادات والثيم بنجاح إلى السحابة."
                }
                .onFailure { err ->
                    _settingsSyncStatus.value = "فشل رفع الإعدادات: ${err.localizedMessage}"
                }
            _isSyncingSettings.value = false
        }
    }

    fun pullSettingsFromCloud(silentIfMissing: Boolean = false) {
        viewModelScope.launch(safeExceptionHandler) {
            _isSyncingSettings.value = true
            if (!silentIfMissing) {
                _settingsSyncStatus.value = "جاري استرجاع الإعدادات من السحابة..."
            }
            val result = runCatching { settingsSyncRepository.pullSettings() }
                .getOrElse { Result.failure(it) }
            result
                .onSuccess { cloud ->
                    if (cloud != null) {
                        runCatching {
                            settingsSyncRepository.applyCloudSettingsToLocal(cloud, settingsManager)
                        }
                        _lastSettingsSyncMillis.value = System.currentTimeMillis()
                        _settingsSyncStatus.value = "تمت مزامنة واسترجاع إعدادات السحابة بنجاح."
                    } else if (!silentIfMissing) {
                        _settingsSyncStatus.value = "لا توجد نسخة إعدادات محفوظة سحابياً لهذا الحساب بعد."
                    }
                }
                .onFailure { err ->
                    if (!silentIfMissing) {
                        _settingsSyncStatus.value = "فشل استرجاع الإعدادات: ${err.localizedMessage}"
                    }
                }
            _isSyncingSettings.value = false
        }
    }

    fun generateDemoZipFile(context: Context, onResult: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val zipFile = ProjectImporter.createDemoProjectZip(context)
                onResult(zipFile.absolutePath)
            } catch (e: Exception) {
                onResult("")
            }
        }
    }

    fun createFile(name: String, path: String) {
        val proj = _currentProject.value ?: return
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val (resolvedPath, resolvedPackage) = resolveNewFileTarget(proj.packageName, cleanName, path)
        val ext = cleanName.substringAfterLast(".", "").lowercase()
        val rawClass = cleanName.substringBeforeLast(".")
        val safeClass = rawClass.replace(Regex("[^A-Za-z0-9_]"), "_").let {
            if (it.isEmpty() || it[0].isDigit()) "_$it" else it
        }
        val defaultContent = when (ext) {
            "kt" -> "package $resolvedPackage\n\nclass $safeClass {\n}\n"
            "java" -> "package $resolvedPackage;\n\npublic class $safeClass {\n}\n"
            "xml" -> "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n</resources>\n"
            "dart" -> "import 'package:flutter/material.dart';\n\nclass $safeClass extends StatelessWidget {\n  const $safeClass({super.key});\n\n  @override\n  Widget build(BuildContext context) => const SizedBox.shrink();\n}\n"
            "rs" -> "pub fn ${safeClass.lowercase()}_hello() -> &'static str {\n    \"Hello from Rust module $safeClass\"\n}\n\n#[cfg(test)]\nmod tests {\n    use super::*;\n\n    #[test]\n    fn smoke_test() {\n        assert!(${safeClass.lowercase()}_hello().contains(\"Rust\"));\n    }\n}\n"
            "toml" -> "[package]\nname = \"${safeClass.lowercase()}\"\nversion = \"0.1.0\"\nedition = \"2021\"\n\n[dependencies]\n"
            "json" -> "{\n  \"name\": \"$cleanName\"\n}\n"
            else -> "// $cleanName\n"
        }

        val newFile = IdeFile(
            id = UUID.randomUUID().toString(),
            projectId = proj.id,
            name = cleanName,
            path = resolvedPath,
            content = defaultContent,
            language = Language.fromFileName(cleanName)
        )

        viewModelScope.launch {
            dao.insertFile(FileEntity.fromDomain(newFile))
            openFile(newFile)
        }
    }

    fun renameFile(file: IdeFile, newName: String) {
        val parentPath = file.path.substringBeforeLast("/", "")
        val newPath = if (parentPath.isBlank()) newName else "$parentPath/$newName"
        val updated = file.copy(
            name = newName,
            path = newPath,
            language = Language.fromFileName(newName)
        )
        _currentFiles.value = _currentFiles.value.map { if (it.id == file.id) updated else it }
        _openTabs.value = _openTabs.value.map { if (it.id == file.id) updated else it }
        if (_activeFile.value?.id == file.id) {
            _activeFile.value = updated
        }
        viewModelScope.launch {
            dao.updateFile(FileEntity.fromDomain(updated))
        }
    }

    fun importImageFile(targetDirectory: String, rawFileName: String, content: String): Pair<Boolean, String> {
        val proj = _currentProject.value ?: return Pair(false, "No active project")
        val baseName = rawFileName.substringBeforeLast(".")
        val ext = rawFileName.substringAfterLast(".", "png").lowercase()

        // AAPT2 requirement: [a-z0-9_]+
        val sanitizedBase = baseName.lowercase().replace(Regex("[^a-z0-9_]"), "_")
        if (sanitizedBase.isBlank()) {
            return Pair(false, "Invalid file name for Android resources")
        }
        val cleanName = "$sanitizedBase.$ext"
        val cleanDir = targetDirectory.removeSuffix("/")
        val cleanPath = if (cleanDir.isBlank()) cleanName else "$cleanDir/$cleanName"

        val newFile = IdeFile(
            id = UUID.randomUUID().toString(),
            projectId = proj.id,
            name = cleanName,
            path = cleanPath,
            content = content,
            language = Language.OTHER
        )

        viewModelScope.launch {
            dao.insertFile(FileEntity.fromDomain(newFile))
        }
        return Pair(true, "Image imported successfully as $cleanName")
    }

    fun deleteFile(file: IdeFile) {
        viewModelScope.launch {
            dao.deleteFileById(file.id)
            closeTab(file)
        }
    }

    fun deleteProject(project: IdeProject) {
        viewModelScope.launch {
            dao.deleteProject(ProjectEntity.fromDomain(project))
            buildOrchestrator.removeProjectState(project.id)
            if (_currentProject.value?.id == project.id) {
                closeCurrentProject()
            }
        }
    }

    fun createFolder(folderPath: String) {
        val proj = _currentProject.value ?: return
        val cleanPath = folderPath.trim().removeSuffix("/")
        val keepFile = IdeFile(
            id = UUID.randomUUID().toString(),
            projectId = proj.id,
            name = ".gitkeep",
            path = "$cleanPath/.gitkeep",
            content = "# Folder placeholder\n",
            language = Language.OTHER
        )
        viewModelScope.launch {
            dao.insertFile(FileEntity.fromDomain(keepFile))
        }
    }

    fun uploadFile(targetDirectory: String, fileName: String, content: String) {
        val proj = _currentProject.value ?: return
        val cleanDir = targetDirectory.trim().removeSuffix("/")
        val cleanName = fileName.trim()
        val rawPath = if (cleanDir.isBlank()) cleanName else "$cleanDir/$cleanName"
        val (resolvedPath, resolvedPackage) = resolveNewFileTarget(proj.packageName, cleanName, rawPath)
        val ext = cleanName.substringAfterLast(".", "").lowercase()
        val finalContent = if ((ext == "kt" || ext == "java") &&
            content.lines().none { it.trimStart().startsWith("package ") }
        ) {
            val header = if (ext == "java") "package $resolvedPackage;\n\n" else "package $resolvedPackage\n\n"
            header + content
        } else {
            content
        }
        val newFile = IdeFile(
            id = UUID.randomUUID().toString(),
            projectId = proj.id,
            name = cleanName,
            path = resolvedPath,
            content = finalContent,
            language = Language.fromFileName(cleanName)
        )
        viewModelScope.launch {
            dao.insertFile(FileEntity.fromDomain(newFile))
            openFile(newFile)
        }
    }

    fun deleteFolder(folderPath: String) {
        val proj = _currentProject.value ?: return
        val cleanPrefix = folderPath.trim().removeSuffix("/") + "/"
        val toDelete = _currentFiles.value.filter { it.path.startsWith(cleanPrefix) || it.path == folderPath }
        viewModelScope.launch {
            for (f in toDelete) {
                dao.deleteFileById(f.id)
                closeTab(f)
            }
        }
    }

    fun setDiagnostics(newDiagnostics: List<Diagnostic>) {
        _diagnostics.value = newDiagnostics
    }

    fun injectDependency(artifact: MavenArtifact): Boolean {
        val proj = _currentProject.value ?: return false
        val buildFile = _currentFiles.value.find {
            when {
                artifact.isFlutter -> it.name == "pubspec.yaml"
                artifact.isRust -> it.name == "Cargo.toml"
                else -> it.name == "build.gradle.kts" || it.name == "build.gradle"
            }
        } ?: return false

        val (updatedFile, success) = LibraryManager.injectDependency(buildFile, artifact)
        if (success) {
            _currentFiles.value = _currentFiles.value.map { if (it.id == updatedFile.id) updatedFile else it }
            _openTabs.value = _openTabs.value.map { if (it.id == updatedFile.id) updatedFile else it }
            if (_activeFile.value?.id == updatedFile.id) {
                _activeFile.value = updatedFile
            }
            viewModelScope.launch {
                dao.updateFile(FileEntity.fromDomain(updatedFile))

                // Also update or create .idea/${project.name}_implementation_libraries.json
                val ideaLibPath = ".idea/${proj.name}_implementation_libraries.json"
                val existingIdeaFile = _currentFiles.value.find { it.path == ideaLibPath }
                val updatedJson = LibraryManager.appendImplementationLibraryJson(
                    existingIdeaFile?.content ?: "[]",
                    artifact
                )
                if (existingIdeaFile != null) {
                    val updatedIdeaFile = existingIdeaFile.copy(content = updatedJson)
                    _currentFiles.value = _currentFiles.value.map { if (it.id == updatedIdeaFile.id) updatedIdeaFile else it }
                    dao.updateFile(FileEntity.fromDomain(updatedIdeaFile))
                } else {
                    val newIdeaFile = IdeFile(
                        id = UUID.randomUUID().toString(),
                        projectId = proj.id,
                        name = "${proj.name}_implementation_libraries.json",
                        path = ideaLibPath,
                        content = updatedJson,
                        language = Language.JSON
                    )
                    dao.insertFile(FileEntity.fromDomain(newIdeaFile))
                }
            }
        }
        return success
    }

    fun navigateToFileLine(fileName: String, line: Int) {
        val normalized = fileName.trim()
        if (normalized.isNotBlank()) {
            val target = _currentFiles.value.find {
                it.path.equals(normalized, ignoreCase = true)
            } ?: _currentFiles.value.find {
                it.path.endsWith("/${normalized.trimStart('/')}", ignoreCase = true)
            } ?: _currentFiles.value.find {
                it.name.equals(normalized.substringAfterLast('/'), ignoreCase = true)
            }
            if (target != null) {
                openFile(target)
            }
        }
        _jumpToLine.value = line
    }

    fun applyDiagnosticQuickFix(diag: Diagnostic): Boolean {
        val targetFile = if (diag.file.isNotBlank()) {
            _currentFiles.value.find {
                it.path.equals(diag.file, ignoreCase = true) ||
                    it.name.equals(diag.file.substringAfterLast('/'), ignoreCase = true)
            } ?: _activeFile.value
        } else {
            _activeFile.value
        } ?: return false

        val fix = diag.quickFix ?: return false
        val lines = targetFile.content.lines().toMutableList()
        val idx = (diag.line - 1).coerceIn(0, maxOf(0, lines.lastIndex))
        if (lines.isEmpty()) return false

        var updatedContent: String? = null
        val curLine = lines[idx]

        when {
            fix == "android:Theme.Material.Light.NoActionBar" -> {
                lines[idx] = curLine.replace(
                    Regex("""parent\s*=\s*["'][^"']+["']"""),
                    "parent=\"android:Theme.Material.Light.NoActionBar\""
                )
                updatedContent = lines.joinToString("\n")
            }
            fix == _currentProject.value?.packageName && targetFile.name == "AndroidManifest.xml" -> {
                updatedContent = targetFile.content.replaceFirst(
                    Regex("""package\s*=\s*["'][^"']*["']"""),
                    "package=\"$fix\""
                )
            }
            fix == "android:exported=\"true\"" && !curLine.contains("android:exported") -> {
                lines[idx] = if (curLine.trimEnd().endsWith(">")) {
                    curLine.replaceFirst(">", " android:exported=\"true\">")
                } else {
                    "$curLine android:exported=\"true\""
                }
                updatedContent = lines.joinToString("\n")
            }
            fix == "Replace '=' with 'by'" && curLine.contains("= remember") -> {
                lines[idx] = curLine.replaceFirst("= remember", "by remember")
                updatedContent = lines.joinToString("\n")
            }
            fix.startsWith("Add '") && fix.endsWith("'") -> {
                val token = fix.removePrefix("Add '").removeSuffix("'")
                lines[lines.lastIndex] = lines.last() + "\n$token"
                updatedContent = lines.joinToString("\n")
            }
            fix.startsWith("Remove '") && fix.endsWith("'") -> {
                val token = fix.removePrefix("Remove '").removeSuffix("'")
                val removePos = (diag.column - 1).coerceIn(0, maxOf(0, curLine.length - 1))
                if (token.length == 1 && removePos < curLine.length && curLine[removePos].toString() == token) {
                    lines[idx] = curLine.removeRange(removePos, removePos + 1)
                    updatedContent = lines.joinToString("\n")
                } else if (curLine.contains(token)) {
                    lines[idx] = curLine.replaceFirst(token, "")
                    updatedContent = lines.joinToString("\n")
                }
            }
        }

        val finalNewText = updatedContent ?: return false
        if (finalNewText == targetFile.content) return false

        if (_activeFile.value?.id == targetFile.id) {
            updateFileContent(finalNewText)
        } else {
            val updatedFile = targetFile.copy(content = finalNewText)
            _currentFiles.value = _currentFiles.value.map { if (it.id == updatedFile.id) updatedFile else it }
            _openTabs.value = _openTabs.value.map { if (it.id == updatedFile.id) updatedFile else it }
            viewModelScope.launch {
                dao.updateFile(FileEntity.fromDomain(updatedFile))
            }
        }
        return true
    }

    fun updateDependencyVersion(artifact: String, newVersion: String): Boolean {
        val buildFile = _currentFiles.value.find {
            it.name == "build.gradle.kts" || it.name == "build.gradle" || it.name == "pubspec.yaml" || it.name == "Cargo.toml"
        } ?: return false

        val updated = LibraryManager.updateDependencyVersion(buildFile, artifact, newVersion)
        _currentFiles.value = _currentFiles.value.map { if (it.id == updated.id) updated else it }
        _openTabs.value = _openTabs.value.map { if (it.id == updated.id) updated else it }
        if (_activeFile.value?.id == updated.id) _activeFile.value = updated
        viewModelScope.launch {
            dao.updateFile(FileEntity.fromDomain(updated))
        }
        return true
    }

    fun removeDependency(artifact: String): Boolean {
        val buildFile = _currentFiles.value.find {
            it.name == "build.gradle.kts" || it.name == "build.gradle" || it.name == "pubspec.yaml" || it.name == "Cargo.toml"
        } ?: return false

        val updated = LibraryManager.removeDependency(buildFile, artifact)
        _currentFiles.value = _currentFiles.value.map { if (it.id == updated.id) updated else it }
        _openTabs.value = _openTabs.value.map { if (it.id == updated.id) updated else it }
        if (_activeFile.value?.id == updated.id) _activeFile.value = updated
        viewModelScope.launch {
            dao.updateFile(FileEntity.fromDomain(updated))
        }
        return true
    }

    fun clearJumpToLine() {
        _jumpToLine.value = null
    }

    companion object {
        /**
         * Resolves the canonical workspace path and package declaration for a newly added file.
         * Ensures `.kt`/`.java` files created inside `app/src/main` or `java`/`kotlin` roots are
         * placed cleanly under `app/src/main/{java|kotlin}/<packagePath>/FileName` and any
         * nested sub-directories compute the exact dotted subpackage.
         */
        fun resolveNewFileTarget(
            projectPackage: String,
            fileName: String,
            requestedPath: String
        ): Pair<String, String> {
            val cleanPkg = projectPackage.trim().ifBlank { "com.example.app" }
            val cleanName = fileName.trim()
            val ext = cleanName.substringAfterLast(".", "").lowercase()
            val normalizedReq = requestedPath.trim().replace('\\', '/')
            val lastSeg = normalizedReq.substringAfterLast('/', "")
            val rawDir = when {
                normalizedReq == cleanName || normalizedReq.isBlank() -> ""
                normalizedReq.endsWith("/$cleanName") -> normalizedReq.removeSuffix("/$cleanName").trimEnd('/')
                lastSeg.contains('.') -> normalizedReq.substringBeforeLast("/", "").trimEnd('/')
                else -> normalizedReq.trimEnd('/')
            }

            if (ext != "kt" && ext != "java") {
                val nonCodePath = if (rawDir.isBlank()) cleanName else "$rawDir/$cleanName"
                return nonCodePath to cleanPkg
            }

            val pkgSlashes = cleanPkg.replace('.', '/')
            val sourceRoots = setOf(
                "",
                "app",
                "app/src",
                "app/src/main",
                "app/src/main/java",
                "app/src/main/kotlin",
                "src/main/java",
                "src/main/kotlin"
            )
            if (rawDir in sourceRoots) {
                val rootPrefix = when {
                    rawDir.endsWith("/kotlin") -> rawDir
                    rawDir == "src/main/java" -> "src/main/java"
                    else -> "app/src/main/java"
                }
                return "$rootPrefix/$pkgSlashes/$cleanName" to cleanPkg
            }

            val subPkg = when {
                rawDir.contains("/java/") -> rawDir.substringAfter("/java/").trim('/').replace('/', '.')
                rawDir.startsWith("java/") -> rawDir.removePrefix("java/").trim('/').replace('/', '.')
                rawDir.contains("/kotlin/") -> rawDir.substringAfter("/kotlin/").trim('/').replace('/', '.')
                rawDir.startsWith("kotlin/") -> rawDir.removePrefix("kotlin/").trim('/').replace('/', '.')
                else -> cleanPkg
            }.ifBlank { cleanPkg }

            val finalPath = if (rawDir.isBlank()) cleanName else "$rawDir/$cleanName"
            return finalPath to subPkg
        }
    }
}

package com.omnidroid.ide.github

import android.content.Context
import com.omnidroid.ide.compiler.BuildDirManager
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.git.GitManager
import com.omnidroid.ide.importer.ProjectImporter
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed class DeviceOAuthUiState {
    data object Idle : DeviceOAuthUiState()
    data object RequestingCode : DeviceOAuthUiState()
    data class WaitingForAuthorization(
        val userCode: String,
        val verificationUri: String,
        val expiresInSeconds: Int
    ) : DeviceOAuthUiState()
    data class Error(val message: String) : DeviceOAuthUiState()
}

data class GitHubBuildArtifactOption(
    val file: File,
    val label: String,
    val sizeBytes: Long
)

class GitHubCoordinator(
    private val context: Context,
    private val authStorage: GitHubAuthStorage = GitHubAuthStorage.getInstance(context),
    val apiClient: GitHubApiClient = GitHubApiClient(),
    private val settingsManager: SettingsManager = SettingsManager.getInstance(context)
) {
    val session: StateFlow<GitHubSession?> = authStorage.session

    private val _userRepos = MutableStateFlow<List<GitHubRepo>>(emptyList())
    val userRepos: StateFlow<List<GitHubRepo>> = _userRepos.asStateFlow()

    private val _searchRepos = MutableStateFlow<List<GitHubRepo>>(emptyList())
    val searchRepos: StateFlow<List<GitHubRepo>> = _searchRepos.asStateFlow()

    private val _releases = MutableStateFlow<List<GitHubRelease>>(emptyList())
    val releases: StateFlow<List<GitHubRelease>> = _releases.asStateFlow()

    private val _deviceOAuthState = MutableStateFlow<DeviceOAuthUiState>(DeviceOAuthUiState.Idle)
    val deviceOAuthState: StateFlow<DeviceOAuthUiState> = _deviceOAuthState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var devicePollJob: Job? = null

    fun clearFeedback() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun resetProjectReleases() {
        _releases.value = emptyList()
    }

    suspend fun connectWithToken(rawToken: String, authMethod: String = "PAT"): Result<GitHubUser> {
        _isBusy.value = true
        clearFeedback()
        return try {
            val clean = rawToken.trim()
            val userRes = apiClient.getAuthenticatedUser(clean)
            userRes.onSuccess { user ->
                authStorage.saveSession(
                    GitHubSession(
                        token = clean,
                        authMethod = authMethod,
                        user = user
                    )
                )
                val curSettings = settingsManager.settings.value
                if (curSettings.gitUserName.isBlank() || curSettings.gitUserEmail.isBlank()) {
                    settingsManager.updateSettings { s ->
                        s.copy(
                            gitUserName = s.gitUserName.ifBlank { user.displayTitle },
                            gitUserEmail = s.gitUserEmail.ifBlank { user.email.ifBlank { "${user.login}@users.noreply.github.com" } }
                        )
                    }
                }
                _statusMessage.value = "تم الاتصال بحساب GitHub (@${user.login})"
                apiClient.listUserRepositories(clean).onSuccess { repos ->
                    _userRepos.value = repos
                }
            }.onFailure { err ->
                _errorMessage.value = err.message ?: "فشل التحقق من رمز GitHub"
            }
            userRes
        } finally {
            _isBusy.value = false
        }
    }

    fun startDeviceOAuthLogin(scope: CoroutineScope) {
        devicePollJob?.cancel()
        val clientId = GitHubApiClient.getConfiguredOAuthClientId()
        if (GitHubApiClient.isPlaceholderClientId(clientId)) {
            _deviceOAuthState.value = DeviceOAuthUiState.Error(
                "تسجيل الدخول التلقائي OAuth يتطلب إضافة GITHUB_CLIENT_ID في إعدادات المشروع (Secrets). يمكنك تسجيل الدخول الآن فوراً عبر Personal Access Token."
            )
            return
        }

        devicePollJob = scope.launch {
            _deviceOAuthState.value = DeviceOAuthUiState.RequestingCode
            val codeResult = apiClient.requestDeviceCode(clientId)
            val codeInfo = codeResult.getOrElse { err ->
                _deviceOAuthState.value = DeviceOAuthUiState.Error(err.message ?: "تعذر بدء OAuth Device Flow")
                return@launch
            }

            _deviceOAuthState.value = DeviceOAuthUiState.WaitingForAuthorization(
                userCode = codeInfo.userCode,
                verificationUri = codeInfo.verificationUri,
                expiresInSeconds = codeInfo.expiresInSeconds
            )

            var intervalMs = (codeInfo.intervalSeconds.coerceAtLeast(5)) * 1000L
            val deadlineMs = System.currentTimeMillis() + (codeInfo.expiresInSeconds * 1000L)

            while (isActive && System.currentTimeMillis() < deadlineMs) {
                delay(intervalMs)
                when (val poll = apiClient.pollDeviceAccessTokenOnce(clientId, codeInfo.deviceCode)) {
                    is DeviceOAuthPollResult.Success -> {
                        val userRes = connectWithToken(poll.accessToken, authMethod = "OAUTH_DEVICE")
                        if (userRes.isSuccess) {
                            _deviceOAuthState.value = DeviceOAuthUiState.Idle
                        } else {
                            _deviceOAuthState.value = DeviceOAuthUiState.Error(
                                userRes.exceptionOrNull()?.message ?: "فشل جلب بيانات الحساب بعد المصادقة"
                            )
                        }
                        return@launch
                    }
                    DeviceOAuthPollResult.AuthorizationPending -> Unit
                    DeviceOAuthPollResult.SlowDown -> intervalMs += 5000L
                    is DeviceOAuthPollResult.Failed -> {
                        _deviceOAuthState.value = DeviceOAuthUiState.Error(poll.message)
                        return@launch
                    }
                }
            }
            _deviceOAuthState.value = DeviceOAuthUiState.Error("انتهت مهلة المصادقة؛ يرجى المحاولة مجدداً.")
        }
    }

    fun cancelDeviceOAuthLogin() {
        devicePollJob?.cancel()
        devicePollJob = null
        _deviceOAuthState.value = DeviceOAuthUiState.Idle
    }

    fun signOut() {
        cancelDeviceOAuthLogin()
        authStorage.clearSession()
        _userRepos.value = emptyList()
        _statusMessage.value = "تم تسجيل الخروج من GitHub"
    }

    suspend fun refreshUserRepositories(): Result<List<GitHubRepo>> {
        val token = authStorage.currentToken()
            ?: return Result.failure(IllegalStateException("يرجى تسجيل الدخول إلى GitHub أولاً."))
        _isBusy.value = true
        return try {
            val res = apiClient.listUserRepositories(token)
            res.onSuccess { repos ->
                _userRepos.value = repos
            }.onFailure { err ->
                _errorMessage.value = err.message
            }
            res
        } finally {
            _isBusy.value = false
        }
    }

    suspend fun searchPublicRepositories(query: String): Result<List<GitHubRepo>> {
        if (query.isBlank()) {
            _searchRepos.value = emptyList()
            return Result.success(emptyList())
        }
        _isBusy.value = true
        return try {
            val res = apiClient.searchRepositories(query, authStorage.currentToken())
            res.onSuccess { repos ->
                _searchRepos.value = repos
            }.onFailure { err ->
                _errorMessage.value = err.message
            }
            res
        } finally {
            _isBusy.value = false
        }
    }

    suspend fun fetchBranchesForInput(rawInput: String): Result<Pair<GitHubRepo?, List<GitHubBranch>>> {
        val parsed = GitHubUrlParser.parse(rawInput).getOrElse { return Result.failure(it) }
        if (!parsed.isGitHub) {
            return Result.success(null to listOf(GitHubBranch(parsed.branchHint ?: "main")))
        }
        val token = authStorage.currentToken()
        val repoInfo = apiClient.getRepository(parsed.owner, parsed.repo, token).getOrNull()
        val branchesRes = apiClient.listBranches(parsed.owner, parsed.repo, token)
        return branchesRes.map { branches ->
            val sorted = if (repoInfo != null) {
                branches.sortedByDescending { it.name == repoInfo.defaultBranch }
            } else {
                branches
            }
            repoInfo to sorted
        }
    }

    suspend fun pullLatestIntoProject(
        project: IdeProject,
        existingFiles: List<IdeFile>,
        owner: String,
        repo: String,
        branch: String
    ): Result<List<IdeFile>> = withContext(Dispatchers.IO) {
        val cacheZip = File(context.cacheDir, "pull_${repo}_${System.currentTimeMillis()}.zip")
        val extractDir = File(context.filesDir, "pulled_repos/${repo}_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val target = GitHubUrlTarget(
                isGitHub = true,
                owner = owner,
                repo = repo,
                branchHint = branch,
                normalizedUrl = "https://github.com/$owner/$repo"
            )
            val downloadRes = apiClient.downloadRepositoryZipArchive(
                target = target,
                branch = branch,
                destinationZip = cacheZip,
                token = authStorage.currentToken()
            )
            if (downloadRes.isFailure) {
                return@withContext Result.failure(downloadRes.exceptionOrNull()!!)
            }

            val rawImport = ProjectImporter.extractAndImportZip(cacheZip, extractDir, project.name)
            val topEntries = extractDir.listFiles()?.toList().orEmpty()
            val imported = if (topEntries.size == 1 && topEntries.first().isDirectory) {
                ProjectImporter.importDirectory(topEntries.first(), project.name, rawImport.totalFilesExtracted)
            } else {
                rawImport
            }

            val existingByPath = existingFiles.associateBy { it.path }
            val reTargeted = imported.files.map { f ->
                val oldMatch = existingByPath[f.path]
                f.copy(
                    id = oldMatch?.id ?: UUID.randomUUID().toString(),
                    projectId = project.id
                )
            }
            IdeLogBus.log(LogLevel.INFO, "GitHub", "Pulled ${reTargeted.size} file(s) from $owner/$repo@$branch")
            Result.success(reTargeted)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { cacheZip.delete() }
            runCatching { extractDir.deleteRecursively() }
        }
    }

    suspend fun loadReleases(owner: String, repo: String): Result<List<GitHubRelease>> {
        if (owner.isBlank() || repo.isBlank()) {
            _releases.value = emptyList()
            return Result.success(emptyList())
        }
        val res = apiClient.listReleases(owner, repo, authStorage.currentToken())
        res.onSuccess { list ->
            _releases.value = list
        }
        return res
    }

    fun findBuiltArtifacts(project: IdeProject): List<GitHubBuildArtifactOption> {
        val root = BuildDirManager(context).getBuildRootDir(project)
        val outputsDir = File(root, "outputs")
        if (!outputsDir.exists()) return emptyList()

        return outputsDir.walkTopDown()
            .filter { file ->
                file.isFile && (file.extension.equals("apk", true) || file.extension.equals("aab", true))
            }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val variant = when {
                    file.absolutePath.contains("/debug/") -> "Debug"
                    file.absolutePath.contains("/release/") -> "Release"
                    file.absolutePath.contains("/bundle/") -> "Bundle"
                    else -> "Build"
                }
                val sizeKb = (file.length() / 1024L).coerceAtLeast(1L)
                GitHubBuildArtifactOption(
                    file = file,
                    label = "${file.name} ($variant • ${sizeKb} KB)",
                    sizeBytes = file.length()
                )
            }
            .toList()
    }
}

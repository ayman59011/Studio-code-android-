package com.omnidroid.ide.git

import android.content.Context
import com.omnidroid.ide.github.GitHubApiClient
import com.omnidroid.ide.github.GitHubUrlParser
import com.omnidroid.ide.github.GitHubUrlTarget
import com.omnidroid.ide.importer.ImportResult
import com.omnidroid.ide.importer.ProjectImporter
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class GitChangeType(val label: String, val shortBadge: String, val colorHex: Long) {
    UNTRACKED("Untracked", "U", 0xFF90A4AE),
    MODIFIED("Modified", "M", 0xFF00E676),
    STAGED("Staged", "A", 0xFF80D8FF),
    DELETED("Deleted", "D", 0xFFFF5252)
}

data class GitCommit(
    val hash: String,
    val message: String,
    val author: String = "Developer",
    val email: String = "dev@omnidroid.local",
    val timestamp: Long = System.currentTimeMillis(),
    val dateFormatted: String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()),
    val filesCount: Int = 1,
    val isRemoteSynced: Boolean = false
) {
    val shortHash: String get() = hash.take(7)
}

data class GitFileStatus(
    val path: String,
    val fileName: String,
    val status: GitChangeType
)

data class GitRepoState(
    val isInitialized: Boolean = false,
    val currentBranch: String = "main",
    val availableBranches: List<String> = listOf("main"),
    val remoteOwner: String = "",
    val remoteRepo: String = "",
    val remoteUrl: String = "",
    val lastRemoteCommitSha: String = "",
    val stagedPaths: Set<String> = emptySet(),
    val commits: List<GitCommit> = emptyList(),
    val lastSyncTimestamp: Long = 0L,
    val modifiedFiles: List<String> = emptyList(),
    val untrackedFiles: List<String> = emptyList(),
    val deletedFiles: List<String> = emptyList()
) {
    val stagedFiles: List<String> get() = stagedPaths.toList()
    val hasRemoteLinked: Boolean get() = remoteOwner.isNotBlank() && remoteRepo.isNotBlank()
    val remoteFullName: String get() = if (hasRemoteLinked) "$remoteOwner/$remoteRepo" else ""
}

class GitManager {

    private val _repoState = MutableStateFlow(GitRepoState())
    val repoState: StateFlow<GitRepoState> = _repoState.asStateFlow()

    private val committedSnapshots = mutableMapOf<String, String>()
    private val latestWorkingHashes = mutableMapOf<String, String>()
    private var loadedProjectId: String? = null

    fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun resetForNewProject() {
        loadedProjectId = null
        committedSnapshots.clear()
        latestWorkingHashes.clear()
        _repoState.value = GitRepoState()
    }

    fun checkOrLoadState(project: IdeProject, files: List<IdeFile>) {
        if (loadedProjectId != project.id) {
            committedSnapshots.clear()
            latestWorkingHashes.clear()
            _repoState.value = GitRepoState()
            loadedProjectId = project.id
        }

        updateWorkingHashes(files)

        val stateFile = files.find { it.path == STATE_FILE_PATH }
        val configFile = files.find { it.path == CONFIG_FILE_PATH }
        val hasGitFolder = files.any { it.path.startsWith(".git/") || it.name == ".gitignore" }

        if (!_repoState.value.isInitialized && stateFile != null) {
            val loaded = parseStateJson(stateFile.content)
            if (loaded != null) {
                _repoState.value = loaded
                syncWorkingStatusIntoState(files)
                return
            }
        }

        if (hasGitFolder && !_repoState.value.isInitialized) {
            committedSnapshots.clear()
            files.filter { !it.isDirectory && !it.path.startsWith(".git/") }.forEach { f ->
                committedSnapshots[f.path] = sha1Hex(f.content)
            }
            val parsedRemote = parseRemoteFromGitConfig(configFile?.content.orEmpty())
            val parsedBranch = parseBranchFromGitConfig(configFile?.content.orEmpty()) ?: "main"
            val initialHash = sha1Hex("${project.id}:${project.packageName}:${files.size}").take(7)
            _repoState.value = GitRepoState(
                isInitialized = true,
                currentBranch = parsedBranch,
                availableBranches = listOf(parsedBranch),
                remoteOwner = parsedRemote?.owner.orEmpty(),
                remoteRepo = parsedRemote?.repo.orEmpty(),
                remoteUrl = parsedRemote?.normalizedUrl.orEmpty(),
                commits = listOf(
                    GitCommit(
                        hash = initialHash,
                        message = if (parsedRemote != null) {
                            "Cloned ${parsedRemote.fullName}@$parsedBranch"
                        } else {
                            "Loaded repository snapshot (${project.name})"
                        },
                        author = "Workspace",
                        email = "local@omnidroid.studio",
                        filesCount = committedSnapshots.size
                    )
                ),
                lastSyncTimestamp = System.currentTimeMillis()
            )
        }

        if (_repoState.value.isInitialized) {
            syncWorkingStatusIntoState(files)
        }
    }

    fun initRepository(
        project: IdeProject,
        files: List<IdeFile>,
        authorName: String,
        authorEmail: String
    ): List<IdeFile> {
        loadedProjectId = project.id
        committedSnapshots.clear()
        files.filter { !it.isDirectory && !it.path.startsWith(".git/") }.forEach { f ->
            committedSnapshots[f.path] = sha1Hex(f.content)
        }
        updateWorkingHashes(files)

        val commitHash = sha1Hex("${project.id}:${System.currentTimeMillis()}:${files.size}").take(7)
        val newCommit = GitCommit(
            hash = commitHash,
            message = "Initial commit: Initialize ${project.name}",
            author = authorName.ifBlank { "Developer" },
            email = authorEmail.ifBlank { "dev@omnidroid.studio" },
            filesCount = committedSnapshots.size
        )

        _repoState.value = GitRepoState(
            isInitialized = true,
            currentBranch = "main",
            availableBranches = listOf("main"),
            stagedPaths = emptySet(),
            commits = listOf(newCommit),
            lastSyncTimestamp = System.currentTimeMillis()
        )

        val generatedFiles = mutableListOf<IdeFile>()
        if (files.none { it.path == ".gitignore" }) {
            val gitignoreFile = IdeFile(
                id = "${project.id}_gitignore",
                projectId = project.id,
                name = ".gitignore",
                path = ".gitignore",
                content = DEFAULT_GITIGNORE,
                language = Language.OTHER
            )
            committedSnapshots[gitignoreFile.path] = sha1Hex(gitignoreFile.content)
            generatedFiles.add(gitignoreFile)
        }

        generatedFiles.add(
            buildGitConfigFile(
                projectId = project.id,
                branch = "main",
                authorName = authorName,
                authorEmail = authorEmail,
                remoteUrl = ""
            )
        )
        generatedFiles.add(buildStateMetadataFile(project.id))

        syncWorkingStatusIntoState(files + generatedFiles)
        IdeLogBus.log(LogLevel.INFO, "Git", "Initialized repository for ${project.name} [$commitHash]")
        return generatedFiles
    }

    fun linkRemoteRepository(
        projectId: String,
        owner: String,
        repo: String,
        remoteUrl: String,
        branch: String,
        availableBranches: List<String>,
        authorName: String,
        authorEmail: String,
        files: List<IdeFile>
    ): List<IdeFile> {
        val current = _repoState.value
        val cleanBranch = branch.ifBlank { current.currentBranch.ifBlank { "main" } }
        val branches = (availableBranches + cleanBranch + current.availableBranches)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        if (!current.isInitialized) {
            committedSnapshots.clear()
            files.filter { !it.isDirectory && !it.path.startsWith(".git/") }.forEach { f ->
                committedSnapshots[f.path] = sha1Hex(f.content)
            }
        }

        _repoState.value = current.copy(
            isInitialized = true,
            currentBranch = cleanBranch,
            availableBranches = branches,
            remoteOwner = owner.trim(),
            remoteRepo = repo.trim(),
            remoteUrl = remoteUrl.trim(),
            lastSyncTimestamp = System.currentTimeMillis()
        )
        syncWorkingStatusIntoState(files)

        val out = mutableListOf<IdeFile>()
        if (files.none { it.path == ".gitignore" }) {
            out.add(
                IdeFile(
                    id = "${projectId}_gitignore",
                    projectId = projectId,
                    name = ".gitignore",
                    path = ".gitignore",
                    content = DEFAULT_GITIGNORE,
                    language = Language.OTHER
                )
            )
        }
        out.add(buildGitConfigFile(projectId, cleanBranch, authorName, authorEmail, remoteUrl.trim()))
        out.add(buildStateMetadataFile(projectId))
        return out
    }

    fun switchBranch(
        projectId: String,
        branchName: String,
        availableBranches: List<String>? = null,
        authorName: String = "",
        authorEmail: String = ""
    ): List<IdeFile> {
        val cleanBranch = branchName.trim().ifBlank { return emptyList() }
        val current = _repoState.value
        val mergedBranches = ((availableBranches ?: current.availableBranches) + cleanBranch)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        _repoState.value = current.copy(
            currentBranch = cleanBranch,
            availableBranches = mergedBranches
        )
        return listOf(
            buildGitConfigFile(projectId, cleanBranch, authorName, authorEmail, current.remoteUrl),
            buildStateMetadataFile(projectId)
        )
    }

    fun markRemotePushed(
        projectId: String,
        files: List<IdeFile>,
        commitSha: String,
        message: String,
        authorName: String,
        authorEmail: String,
        branch: String
    ): List<IdeFile> {
        committedSnapshots.clear()
        files.filter { !it.isDirectory && !it.path.startsWith(".git/") }.forEach { f ->
            committedSnapshots[f.path] = sha1Hex(f.content)
        }
        updateWorkingHashes(files)

        val pushCommit = GitCommit(
            hash = commitSha.take(7),
            message = message.ifBlank { "Push to GitHub ($branch)" },
            author = authorName.ifBlank { "Developer" },
            email = authorEmail.ifBlank { "dev@omnidroid.studio" },
            filesCount = committedSnapshots.size,
            isRemoteSynced = true
        )

        val current = _repoState.value
        val branches = (current.availableBranches + branch).distinct()
        _repoState.value = current.copy(
            isInitialized = true,
            currentBranch = branch,
            availableBranches = branches,
            lastRemoteCommitSha = commitSha,
            stagedPaths = emptySet(),
            commits = listOf(pushCommit) + current.commits.filterNot { it.hash == pushCommit.hash },
            lastSyncTimestamp = System.currentTimeMillis(),
            modifiedFiles = emptyList(),
            untrackedFiles = emptyList(),
            deletedFiles = emptyList()
        )
        return listOf(
            buildGitConfigFile(projectId, branch, authorName, authorEmail, current.remoteUrl),
            buildStateMetadataFile(projectId)
        )
    }

    fun markRemotePulled(
        projectId: String,
        syncedFiles: List<IdeFile>,
        branch: String,
        remoteOwner: String,
        remoteRepo: String,
        remoteUrl: String,
        authorName: String = "",
        authorEmail: String = ""
    ): List<IdeFile> {
        committedSnapshots.clear()
        syncedFiles.filter { !it.isDirectory && !it.path.startsWith(".git/") }.forEach { f ->
            committedSnapshots[f.path] = sha1Hex(f.content)
        }
        updateWorkingHashes(syncedFiles)

        val pullHash = sha1Hex("pull:$remoteOwner/$remoteRepo:$branch:${System.currentTimeMillis()}").take(7)
        val pullCommit = GitCommit(
            hash = pullHash,
            message = "Pull from $remoteOwner/$remoteRepo ($branch)",
            author = authorName.ifBlank { "GitHub Remote" },
            email = authorEmail.ifBlank { "sync@github.com" },
            filesCount = committedSnapshots.size,
            isRemoteSynced = true
        )

        val current = _repoState.value
        _repoState.value = current.copy(
            isInitialized = true,
            currentBranch = branch,
            availableBranches = (current.availableBranches + branch).distinct(),
            remoteOwner = remoteOwner,
            remoteRepo = remoteRepo,
            remoteUrl = remoteUrl,
            stagedPaths = emptySet(),
            commits = listOf(pullCommit) + current.commits,
            lastSyncTimestamp = System.currentTimeMillis(),
            modifiedFiles = emptyList(),
            untrackedFiles = emptyList(),
            deletedFiles = emptyList()
        )

        return listOf(
            buildGitConfigFile(projectId, branch, authorName, authorEmail, remoteUrl),
            buildStateMetadataFile(projectId)
        )
    }

    fun stageFile(path: String, files: List<IdeFile> = emptyList()) {
        val current = _repoState.value.stagedPaths
        _repoState.value = _repoState.value.copy(stagedPaths = current + path)
        if (files.isNotEmpty()) syncWorkingStatusIntoState(files)
    }

    fun unstageFile(path: String, files: List<IdeFile> = emptyList()) {
        val current = _repoState.value.stagedPaths
        _repoState.value = _repoState.value.copy(stagedPaths = current - path)
        if (files.isNotEmpty()) syncWorkingStatusIntoState(files)
    }

    fun stageAll(files: List<IdeFile>) {
        updateWorkingHashes(files)
        val changedPaths = getWorkingStatus(files).second.map { it.path }.toSet()
        val allStaged = _repoState.value.stagedPaths + changedPaths
        _repoState.value = _repoState.value.copy(stagedPaths = allStaged)
        syncWorkingStatusIntoState(files)
    }

    fun unstageAll(files: List<IdeFile> = emptyList()) {
        _repoState.value = _repoState.value.copy(stagedPaths = emptySet())
        if (files.isNotEmpty()) syncWorkingStatusIntoState(files)
    }

    fun commitChanges(
        message: String,
        authorName: String,
        authorEmail: String,
        files: List<IdeFile> = emptyList()
    ): GitCommit? {
        val staged = _repoState.value.stagedPaths
        if (staged.isEmpty() || message.isBlank()) return null
        if (files.isNotEmpty()) updateWorkingHashes(files)

        staged.forEach { path ->
            val currentHash = latestWorkingHashes[path]
            if (currentHash != null) {
                committedSnapshots[path] = currentHash
            } else {
                committedSnapshots.remove(path)
            }
        }

        val commitPayload = "${message.trim()}:${staged.sorted().joinToString(",")}:${System.currentTimeMillis()}"
        val commit = GitCommit(
            hash = sha1Hex(commitPayload).take(7),
            message = message.trim(),
            author = authorName.ifBlank { "Developer" },
            email = authorEmail.ifBlank { "dev@omnidroid.studio" },
            filesCount = staged.size,
            isRemoteSynced = false
        )

        val updatedCommits = listOf(commit) + _repoState.value.commits
        _repoState.value = _repoState.value.copy(
            stagedPaths = emptySet(),
            commits = updatedCommits,
            lastSyncTimestamp = System.currentTimeMillis()
        )
        if (files.isNotEmpty()) syncWorkingStatusIntoState(files)
        IdeLogBus.log(LogLevel.INFO, "Git", "Committed ${staged.size} file(s) [${commit.shortHash}]: ${commit.message}")
        return commit
    }

    fun getDeletedTrackedPaths(files: List<IdeFile>): Set<String> {
        val currentPaths = files.asSequence()
            .filter { !it.isDirectory && !it.path.startsWith(".git/") }
            .map { it.path }
            .toSet()
        return committedSnapshots.keys.filter { it !in currentPaths }.toSet()
    }

    fun buildStateMetadataFile(projectId: String): IdeFile {
        return IdeFile(
            id = "${projectId}_gitstate",
            projectId = projectId,
            name = "omnidroid-state.json",
            path = STATE_FILE_PATH,
            content = serializeStateJson(),
            language = Language.JSON
        )
    }

    fun buildGitConfigFile(
        projectId: String,
        branch: String,
        authorName: String,
        authorEmail: String,
        remoteUrl: String
    ): IdeFile {
        val safeBranch = branch.ifBlank { "main" }
        val sb = StringBuilder().apply {
            appendLine("[core]")
            appendLine("\trepositoryformatversion = 0")
            appendLine("\tfilemode = true")
            appendLine("\tbare = false")
            appendLine("[user]")
            appendLine("\tname = ${authorName.ifBlank { "Developer" }}")
            appendLine("\temail = ${authorEmail.ifBlank { "dev@omnidroid.studio" }}")
            if (remoteUrl.isNotBlank()) {
                appendLine("[remote \"origin\"]")
                appendLine("\turl = $remoteUrl")
                appendLine("\tfetch = +refs/heads/*:refs/remotes/origin/*")
            }
            appendLine("[branch \"$safeBranch\"]")
            appendLine("\tremote = origin")
            appendLine("\tmerge = refs/heads/$safeBranch")
        }
        return IdeFile(
            id = "${projectId}_gitconfig",
            projectId = projectId,
            name = "config",
            path = CONFIG_FILE_PATH,
            content = sb.toString().trimEnd(),
            language = Language.OTHER
        )
    }

    fun getWorkingStatus(files: List<IdeFile>): Pair<List<GitFileStatus>, List<GitFileStatus>> {
        updateWorkingHashes(files)
        val staged = _repoState.value.stagedPaths
        val stagedList = mutableListOf<GitFileStatus>()
        val unstagedList = mutableListOf<GitFileStatus>()

        val currentPaths = mutableSetOf<String>()

        for (file in files) {
            if (file.isDirectory || file.path.startsWith(".git/")) continue
            currentPaths.add(file.path)
            val workingSha = latestWorkingHashes[file.path] ?: sha1Hex(file.content)
            val snapshotSha = committedSnapshots[file.path]

            if (staged.contains(file.path)) {
                stagedList.add(
                    GitFileStatus(
                        path = file.path,
                        fileName = file.name,
                        status = GitChangeType.STAGED
                    )
                )
            } else if (snapshotSha == null) {
                unstagedList.add(
                    GitFileStatus(
                        path = file.path,
                        fileName = file.name,
                        status = GitChangeType.UNTRACKED
                    )
                )
            } else if (snapshotSha != workingSha) {
                unstagedList.add(
                    GitFileStatus(
                        path = file.path,
                        fileName = file.name,
                        status = GitChangeType.MODIFIED
                    )
                )
            }
        }

        for (trackedPath in committedSnapshots.keys) {
            if (!currentPaths.contains(trackedPath)) {
                val fileName = trackedPath.substringAfterLast('/')
                if (staged.contains(trackedPath)) {
                    stagedList.add(GitFileStatus(trackedPath, fileName, GitChangeType.DELETED))
                } else {
                    unstagedList.add(GitFileStatus(trackedPath, fileName, GitChangeType.DELETED))
                }
            }
        }

        return Pair(stagedList, unstagedList)
    }

    private fun syncWorkingStatusIntoState(files: List<IdeFile>) {
        val (_, unstaged) = getWorkingStatus(files)
        val modified = unstaged.filter { it.status == GitChangeType.MODIFIED }.map { it.path }
        val untracked = unstaged.filter { it.status == GitChangeType.UNTRACKED }.map { it.path }
        val deleted = unstaged.filter { it.status == GitChangeType.DELETED }.map { it.path }
        val cur = _repoState.value
        if (cur.modifiedFiles != modified || cur.untrackedFiles != untracked || cur.deletedFiles != deleted) {
            _repoState.value = cur.copy(
                modifiedFiles = modified,
                untrackedFiles = untracked,
                deletedFiles = deleted
            )
        }
    }

    private fun updateWorkingHashes(files: List<IdeFile>) {
        latestWorkingHashes.clear()
        files.filter { !it.isDirectory && !it.path.startsWith(".git/") }.forEach { f ->
            latestWorkingHashes[f.path] = sha1Hex(f.content)
        }
    }

    private fun serializeStateJson(): String {
        val state = _repoState.value
        return JSONObject().apply {
            put("version", 1)
            put("isInitialized", state.isInitialized)
            put("currentBranch", state.currentBranch)
            put("availableBranches", JSONArray(state.availableBranches))
            put("remoteOwner", state.remoteOwner)
            put("remoteRepo", state.remoteRepo)
            put("remoteUrl", state.remoteUrl)
            put("lastRemoteCommitSha", state.lastRemoteCommitSha)
            put("lastSyncTimestamp", state.lastSyncTimestamp)
            val commitsArr = JSONArray()
            state.commits.take(50).forEach { c ->
                commitsArr.put(
                    JSONObject().apply {
                        put("hash", c.hash)
                        put("message", c.message)
                        put("author", c.author)
                        put("email", c.email)
                        put("timestamp", c.timestamp)
                        put("dateFormatted", c.dateFormatted)
                        put("filesCount", c.filesCount)
                        put("isRemoteSynced", c.isRemoteSynced)
                    }
                )
            }
            put("commits", commitsArr)
            val snapObj = JSONObject()
            committedSnapshots.forEach { (k, v) -> snapObj.put(k, v) }
            put("snapshots", snapObj)
        }.toString(2)
    }

    private fun parseStateJson(raw: String): GitRepoState? {
        return runCatching {
            val obj = JSONObject(raw)
            val snaps = obj.optJSONObject("snapshots")
            committedSnapshots.clear()
            if (snaps != null) {
                val keys = snaps.keys()
                while (keys.hasNext()) {
                    val path = keys.next()
                    committedSnapshots[path] = snaps.optString(path, "")
                }
            }

            val commitsArr = obj.optJSONArray("commits") ?: JSONArray()
            val commits = mutableListOf<GitCommit>()
            for (i in 0 until commitsArr.length()) {
                val c = commitsArr.optJSONObject(i) ?: continue
                commits.add(
                    GitCommit(
                        hash = c.optString("hash", ""),
                        message = c.optString("message", ""),
                        author = c.optString("author", "Developer"),
                        email = c.optString("email", ""),
                        timestamp = c.optLong("timestamp", 0L),
                        dateFormatted = c.optString("dateFormatted", ""),
                        filesCount = c.optInt("filesCount", 0),
                        isRemoteSynced = c.optBoolean("isRemoteSynced", false)
                    )
                )
            }

            val branch = obj.optString("currentBranch", "main").ifBlank { "main" }
            val branchesArr = obj.optJSONArray("availableBranches")
            val branches = mutableListOf<String>()
            if (branchesArr != null) {
                for (i in 0 until branchesArr.length()) {
                    branchesArr.optString(i).takeIf { it.isNotBlank() }?.let { branches.add(it) }
                }
            }
            if (branch !in branches) branches.add(0, branch)

            GitRepoState(
                isInitialized = obj.optBoolean("isInitialized", true),
                currentBranch = branch,
                availableBranches = branches.distinct(),
                remoteOwner = obj.optString("remoteOwner", ""),
                remoteRepo = obj.optString("remoteRepo", ""),
                remoteUrl = obj.optString("remoteUrl", ""),
                lastRemoteCommitSha = obj.optString("lastRemoteCommitSha", ""),
                commits = commits,
                lastSyncTimestamp = obj.optLong("lastSyncTimestamp", System.currentTimeMillis())
            )
        }.getOrNull()
    }

    private fun parseRemoteFromGitConfig(configContent: String): GitHubUrlTarget? {
        if (configContent.isBlank()) return null
        val urlLine = configContent.lines()
            .firstOrNull { it.trim().startsWith("url", ignoreCase = true) && it.contains("=") }
            ?: return null
        val rawUrl = urlLine.substringAfter("=").trim()
        return GitHubUrlParser.parse(rawUrl).getOrNull()
    }

    private fun parseBranchFromGitConfig(configContent: String): String? {
        val match = Regex("""\[branch\s+"([^"]+)"]""").find(configContent)
        return match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    companion object {
        const val STATE_FILE_PATH = ".git/omnidroid-state.json"
        const val CONFIG_FILE_PATH = ".git/config"

        private val DEFAULT_GITIGNORE = """
            .idea/
            build/
            app/build/
            *.apk
            *.aab
            *.jks
            *.keystore
            .gradle/
            local.properties
            .env
            .DS_Store
        """.trimIndent()

        fun resolveArchiveUrl(rawUrl: String, branch: String): Result<Pair<String, String>> {
            val clean = rawUrl.trim().trimEnd('/')
            val safeBranch = branch.ifBlank { "main" }

            if (clean.startsWith("git@") || clean.startsWith("ssh://")) {
                return Result.failure(
                    IllegalArgumentException("بروتوكول SSH غير مدعوم على أندرويد مباشرة؛ استخدم رابط HTTPS العام للمستودع.")
                )
            }
            if (!clean.startsWith("https://") && !clean.startsWith("http://")) {
                return Result.failure(
                    IllegalArgumentException("يرجى إدخال رابط يبدأ بـ https://")
                )
            }

            if (clean.endsWith(".zip", ignoreCase = true)) {
                val repoName = clean.substringAfterLast('/').removeSuffix(".zip").ifBlank { "ClonedProject" }
                return Result.success(clean to repoName)
            }

            val withoutGit = clean.removeSuffix(".git")
            val repoName = withoutGit.substringAfterLast('/').ifBlank { "ClonedProject" }

            val archiveUrl = when {
                withoutGit.contains("github.com/", ignoreCase = true) -> {
                    "$withoutGit/archive/refs/heads/$safeBranch.zip"
                }
                withoutGit.contains("gitlab.com/", ignoreCase = true) -> {
                    "$withoutGit/-/archive/$safeBranch/$repoName-$safeBranch.zip"
                }
                else -> {
                    "$withoutGit/archive/refs/heads/$safeBranch.zip"
                }
            }
            return Result.success(archiveUrl to repoName)
        }

        suspend fun cloneRepositoryFromHttp(
            context: Context,
            repoUrl: String,
            branch: String
        ): Result<ImportResult> {
            return cloneRepository(
                context = context,
                apiClient = GitHubApiClient(),
                rawInput = repoUrl,
                branch = branch,
                token = null
            )
        }

        suspend fun cloneRepository(
            context: Context,
            apiClient: GitHubApiClient,
            rawInput: String,
            branch: String,
            token: String? = null,
            authorName: String = "",
            authorEmail: String = ""
        ): Result<ImportResult> = withContext(Dispatchers.IO) {
            val parsedResult = GitHubUrlParser.parse(rawInput)
            if (parsedResult.isFailure) {
                return@withContext Result.failure(parsedResult.exceptionOrNull()!!)
            }

            val target = parsedResult.getOrThrow()
            var effectiveBranch = branch.trim().ifBlank { target.branchHint ?: "" }
            var discoveredBranches: List<String> = emptyList()

            if (target.isGitHub) {
                val repoMeta = apiClient.getRepository(target.owner, target.repo, token).getOrNull()
                if (effectiveBranch.isBlank()) {
                    effectiveBranch = repoMeta?.defaultBranch?.ifBlank { "main" } ?: "main"
                }
                discoveredBranches = apiClient.listBranches(target.owner, target.repo, token)
                    .getOrNull()
                    ?.map { it.name }
                    .orEmpty()
            } else if (effectiveBranch.isBlank()) {
                effectiveBranch = "main"
            }

            val repoName = target.repo.ifBlank { "ClonedProject" }
            val cacheZip = File(context.cacheDir, "clone_${repoName}_${System.currentTimeMillis()}.zip")
            val extractDir = File(context.filesDir, "cloned_repos/${repoName}_${System.currentTimeMillis()}").apply {
                mkdirs()
            }

            try {
                IdeLogBus.log(LogLevel.INFO, "Git", "Cloning ${target.normalizedUrl} (branch: $effectiveBranch)")
                val downloadResult = apiClient.downloadRepositoryZipArchive(
                    target = target,
                    branch = effectiveBranch,
                    destinationZip = cacheZip,
                    token = token
                )
                if (downloadResult.isFailure) {
                    throw downloadResult.exceptionOrNull()!!
                }
                val bytesWritten = downloadResult.getOrThrow()

                val rawImport = ProjectImporter.extractAndImportZip(
                    zipFile = cacheZip,
                    targetDir = extractDir,
                    customName = repoName
                )

                val topLevelEntries = extractDir.listFiles()?.toList().orEmpty()
                val importResult = if (topLevelEntries.size == 1 && topLevelEntries.first().isDirectory) {
                    ProjectImporter.importDirectory(
                        directory = topLevelEntries.first(),
                        customName = repoName,
                        initialCount = rawImport.totalFilesExtracted
                    )
                } else {
                    rawImport
                }

                // Attach persistent OmniDroid Git metadata linked to the remote repository
                val helperManager = GitManager()
                val linkedFiles = helperManager.linkRemoteRepository(
                    projectId = importResult.project.id,
                    owner = target.owner,
                    repo = target.repo,
                    remoteUrl = target.normalizedUrl,
                    branch = effectiveBranch,
                    availableBranches = discoveredBranches.ifEmpty { listOf(effectiveBranch) },
                    authorName = authorName,
                    authorEmail = authorEmail,
                    files = importResult.files
                )
                val mergedFiles = importResult.files.filterNot { existing ->
                    linkedFiles.any { it.path == existing.path }
                } + linkedFiles

                IdeLogBus.log(
                    LogLevel.INFO,
                    "Git",
                    "Cloned $repoName@$effectiveBranch (${mergedFiles.size} files, $bytesWritten bytes)"
                )
                Result.success(
                    importResult.copy(
                        files = mergedFiles,
                        summaryMessage = "تم استنساخ ${target.fullName} ($effectiveBranch) بنجاح (${mergedFiles.size} ملف)"
                    )
                )
            } catch (e: Exception) {
                runCatching { extractDir.deleteRecursively() }
                IdeLogBus.log(LogLevel.ERROR, "Git", "Clone failed: ${e.message}")
                Result.failure(e)
            } finally {
                runCatching { cacheZip.delete() }
            }
        }
    }
}

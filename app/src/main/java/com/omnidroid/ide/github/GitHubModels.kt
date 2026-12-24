package com.omnidroid.ide.github

import java.net.URI

data class GitHubUser(
    val login: String,
    val name: String = "",
    val avatarUrl: String = "",
    val email: String = "",
    val publicRepos: Int = 0,
    val privateRepos: Int = 0,
    val htmlUrl: String = ""
) {
    val displayTitle: String
        get() = name.takeIf { it.isNotBlank() } ?: login
}

data class GitHubSession(
    val token: String,
    val authMethod: String, // "PAT" or "OAUTH_DEVICE"
    val user: GitHubUser,
    val connectedAtMillis: Long = System.currentTimeMillis()
)

data class GitHubRepo(
    val id: Long,
    val name: String,
    val fullName: String,
    val ownerLogin: String,
    val description: String = "",
    val isPrivate: Boolean = false,
    val defaultBranch: String = "main",
    val htmlUrl: String = "",
    val cloneUrl: String = "",
    val stargazersCount: Int = 0,
    val language: String = "",
    val updatedAt: String = ""
)

data class GitHubBranch(
    val name: String,
    val commitSha: String = "",
    val isProtected: Boolean = false
)

data class GitHubReleaseAsset(
    val id: Long,
    val name: String,
    val size: Long,
    val downloadCount: Int = 0,
    val browserDownloadUrl: String = "",
    val contentType: String = ""
)

data class GitHubRelease(
    val id: Long,
    val tagName: String,
    val name: String,
    val body: String = "",
    val targetCommitish: String = "main",
    val isDraft: Boolean = false,
    val isPrerelease: Boolean = false,
    val htmlUrl: String = "",
    val publishedAt: String = "",
    val createdAt: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

data class GitHubDeviceCodeResponse(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresInSeconds: Int,
    val intervalSeconds: Int
)

data class GitHubPushResult(
    val owner: String,
    val repo: String,
    val branch: String,
    val commitSha: String,
    val filesUploaded: Int,
    val htmlUrl: String
)

data class GitHubUrlTarget(
    val isGitHub: Boolean,
    val owner: String,
    val repo: String,
    val branchHint: String?,
    val normalizedUrl: String
) {
    val fullName: String get() = if (owner.isNotBlank() && repo.isNotBlank()) "$owner/$repo" else repo
}

object GitHubUrlParser {

    private val SAFE_SLUG_REGEX = Regex("""^[A-Za-z0-9._-]+$""")
    private val GITHUB_SHORTHAND_REGEX = Regex("""^([A-Za-z0-9._-]+)/([A-Za-z0-9._-]+?)(?:\.git)?/?$""")

    fun parse(rawInput: String): Result<GitHubUrlTarget> {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال رابط المستودع أو بصيغة owner/repo."))
        }
        if (trimmed.startsWith("git@") || trimmed.startsWith("ssh://", ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException("بروتوكول SSH غير مدعوم مباشرة على أندرويد؛ استخدم رابط HTTPS أو الصيغة owner/repo.")
            )
        }

        // Handle owner/repo shorthand (e.g. octocat/Hello-World)
        if (!trimmed.contains("://")) {
            val shorthandMatch = GITHUB_SHORTHAND_REGEX.matchEntire(trimmed)
                ?: return Result.failure(
                    IllegalArgumentException("صيغة غير صالحة. استخدم https://github.com/owner/repo أو owner/repo.")
                )
            val owner = shorthandMatch.groupValues[1]
            val repo = shorthandMatch.groupValues[2]
            if (!isSafeSlug(owner) || !isSafeSlug(repo)) {
                return Result.failure(IllegalArgumentException("اسم المالك أو المستودع يحتوي على أحرف غير صالحة."))
            }
            return Result.success(
                GitHubUrlTarget(
                    isGitHub = true,
                    owner = owner,
                    repo = repo,
                    branchHint = null,
                    normalizedUrl = "https://github.com/$owner/$repo"
                )
            )
        }

        val uri = runCatching { URI(trimmed) }.getOrElse {
            return Result.failure(IllegalArgumentException("الرابط غير صالح؛ تأكد من صحة عنوان URL."))
        }

        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "http") {
            return Result.failure(IllegalArgumentException("يجب أن يبدأ الرابط بـ https://"))
        }

        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) {
            return Result.failure(IllegalArgumentException("تعذر قراءة اسم المضيف من الرابط."))
        }

        val rawPath = (uri.path ?: "").trim('/')
        if (host == "github.com" || host == "www.github.com") {
            val segments = rawPath.split('/').filter { it.isNotBlank() }
            if (segments.size < 2) {
                return Result.failure(IllegalArgumentException("رابط GitHub غير مكتمل؛ يجب أن يتضمن اسم المالك والمستودع."))
            }
            val owner = segments[0]
            val repo = segments[1].removeSuffix(".git")
            if (!isSafeSlug(owner) || !isSafeSlug(repo)) {
                return Result.failure(IllegalArgumentException("معرّف مستودع GitHub غير صالح."))
            }
            val branchHint = if (segments.size >= 4 && segments[2] == "tree") {
                segments.drop(3).joinToString("/").takeIf { it.isNotBlank() }
            } else {
                null
            }
            return Result.success(
                GitHubUrlTarget(
                    isGitHub = true,
                    owner = owner,
                    repo = repo,
                    branchHint = branchHint,
                    normalizedUrl = "https://github.com/$owner/$repo"
                )
            )
        }

        // Non-GitHub generic HTTP/HTTPS URL (GitLab, self-hosted, direct ZIP)
        val cleanUrl = trimmed.trimEnd('/')
        val repoName = cleanUrl.removeSuffix(".git").removeSuffix(".zip").substringAfterLast('/').ifBlank { "ClonedProject" }
        return Result.success(
            GitHubUrlTarget(
                isGitHub = false,
                owner = "",
                repo = repoName,
                branchHint = null,
                normalizedUrl = cleanUrl
            )
        )
    }

    private fun isSafeSlug(value: String): Boolean {
        return value.isNotBlank() && value != "." && value != ".." && SAFE_SLUG_REGEX.matches(value)
    }
}

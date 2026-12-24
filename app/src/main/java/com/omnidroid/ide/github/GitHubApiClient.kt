package com.omnidroid.ide.github

import android.util.Base64
import com.example.BuildConfig
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

sealed class DeviceOAuthPollResult {
    data class Success(val accessToken: String) : DeviceOAuthPollResult()
    data object AuthorizationPending : DeviceOAuthPollResult()
    data object SlowDown : DeviceOAuthPollResult()
    data class Failed(val message: String) : DeviceOAuthPollResult()
}

class GitHubApiClient(
    private val apiBaseUrl: String = DEFAULT_API_BASE,
    private val webBaseUrl: String = DEFAULT_WEB_BASE,
    private val uploadBaseUrl: String = DEFAULT_UPLOAD_BASE,
    private val httpClient: OkHttpClient = defaultClient
) {
    private val allowedAuthHosts: Set<String> = buildSet {
        add("api.github.com")
        add("github.com")
        add("uploads.github.com")
        add("codeload.github.com")
        runCatching { URI(apiBaseUrl).host?.lowercase() }.getOrNull()?.let { add(it) }
        runCatching { URI(webBaseUrl).host?.lowercase() }.getOrNull()?.let { add(it) }
        runCatching { URI(uploadBaseUrl).host?.lowercase() }.getOrNull()?.let { add(it) }
    }

    private fun isUrlSafeForGitHubToken(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val isProdGitHubHost = host == "api.github.com" ||
            host == "github.com" ||
            host == "uploads.github.com" ||
            host == "codeload.github.com"
        if (isProdGitHubHost && scheme != "https") return false
        return host in allowedAuthHosts
    }

    private fun buildJsonRequest(
        url: String,
        method: String = "GET",
        jsonBody: JSONObject? = null,
        token: String? = null,
        acceptHeader: String = GITHUB_ACCEPT
    ): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", acceptHeader)
            .header("X-GitHub-Api-Version", GITHUB_API_VERSION)
            .header("User-Agent", USER_AGENT)

        if (!token.isNullOrBlank() && isUrlSafeForGitHubToken(url)) {
            builder.header("Authorization", "Bearer $token")
        }

        val body = jsonBody?.toString()?.toRequestBody(JSON_MEDIA_TYPE)
        return when (method.uppercase()) {
            "GET" -> builder.get().build()
            "POST" -> builder.post(body ?: "{}".toRequestBody(JSON_MEDIA_TYPE)).build()
            "PUT" -> builder.put(body ?: "{}".toRequestBody(JSON_MEDIA_TYPE)).build()
            "PATCH" -> builder.patch(body ?: "{}".toRequestBody(JSON_MEDIA_TYPE)).build()
            else -> builder.method(method.uppercase(), body).build()
        }
    }

    private fun parseGitHubError(code: Int, rawBody: String, fallback: String): String {
        val parsedMsg = runCatching {
            val obj = JSONObject(rawBody)
            obj.optString("error_description").ifBlank {
                obj.optString("message")
            }
        }.getOrNull().orEmpty()

        return when (code) {
            401 -> "انتهت صلاحية رمز المصادقة أو أنه غير صالح (HTTP 401)."
            403 -> if (parsedMsg.contains("rate limit", ignoreCase = true)) {
                "تم تجاوز حد طلبات GitHub المسموح؛ سجل الدخول لرفع الحد."
            } else {
                "صلاحيات الرمز غير كافية لهذه العملية (HTTP 403): $parsedMsg"
            }
            404 -> "المستودع أو الفرع غير موجود أو خاص دون صلاحية وصول (HTTP 404)."
            422 -> "بيانات غير مقبولة من GitHub: ${parsedMsg.ifBlank { fallback }}"
            else -> parsedMsg.ifBlank { "HTTP $code: $fallback" }
        }
    }

    suspend fun requestDeviceCode(
        clientId: String,
        scope: String = "repo read:user user:email"
    ): Result<GitHubDeviceCodeResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanClientId = clientId.trim()
            require(cleanClientId.isNotBlank() && !isPlaceholderClientId(cleanClientId)) {
                "معرّف GitHub OAuth Client ID غير مهيأ بعد."
            }
            val payload = JSONObject().apply {
                put("client_id", cleanClientId)
                put("scope", scope)
            }
            val url = "${webBaseUrl.trimEnd('/')}/login/device/code"
            val req = buildJsonRequest(
                url = url,
                method = "POST",
                jsonBody = payload,
                acceptHeader = "application/json"
            )
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "تعذر بدء مصادقة Device Flow"))
                }
                val json = JSONObject(raw)
                val deviceCode = json.optString("device_code")
                val userCode = json.optString("user_code")
                val verificationUri = json.optString("verification_uri", "https://github.com/login/device")
                require(deviceCode.isNotBlank() && userCode.isNotBlank()) {
                    json.optString("error_description").ifBlank { "استجابة غير مكتملة من GitHub Device Flow" }
                }
                GitHubDeviceCodeResponse(
                    deviceCode = deviceCode,
                    userCode = userCode,
                    verificationUri = verificationUri,
                    expiresInSeconds = json.optInt("expires_in", 900),
                    intervalSeconds = json.optInt("interval", 5).coerceAtLeast(5)
                )
            }
        }
    }

    suspend fun pollDeviceAccessTokenOnce(
        clientId: String,
        deviceCode: String
    ): DeviceOAuthPollResult = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("client_id", clientId.trim())
                put("device_code", deviceCode)
                put("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            }
            val url = "${webBaseUrl.trimEnd('/')}/login/oauth/access_token"
            val req = buildJsonRequest(
                url = url,
                method = "POST",
                jsonBody = payload,
                acceptHeader = "application/json"
            )
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext DeviceOAuthPollResult.Failed(
                        parseGitHubError(resp.code, raw, "فشل التحقق من رمز الجهاز")
                    )
                }
                val json = JSONObject(raw)
                val accessToken = json.optString("access_token")
                if (accessToken.isNotBlank()) {
                    return@withContext DeviceOAuthPollResult.Success(accessToken)
                }
                when (val err = json.optString("error")) {
                    "authorization_pending" -> DeviceOAuthPollResult.AuthorizationPending
                    "slow_down" -> DeviceOAuthPollResult.SlowDown
                    "expired_token" -> DeviceOAuthPollResult.Failed("انتهت صلاحية رمز المصادقة؛ أعد المحاولة.")
                    "access_denied" -> DeviceOAuthPollResult.Failed("تم رفض التصريح من المستخدم.")
                    else -> DeviceOAuthPollResult.Failed(
                        json.optString("error_description").ifBlank { "فشل OAuth: $err" }
                    )
                }
            }
        } catch (e: Exception) {
            DeviceOAuthPollResult.Failed(e.message ?: "خطأ اتصال أثناء المصادقة")
        }
    }

    suspend fun getAuthenticatedUser(token: String): Result<GitHubUser> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanToken = token.trim()
            require(cleanToken.isNotBlank()) { "يرجى إدخال رمز الوصول (Token) الخاص بـ GitHub." }
            val userUrl = "${apiBaseUrl.trimEnd('/')}/user"
            val req = buildJsonRequest(userUrl, token = cleanToken)
            val userJson = httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "فشل التحقق من حساب GitHub"))
                }
                JSONObject(raw)
            }

            var email = userJson.optString("email", "").let { if (it == "null") "" else it }
            if (email.isBlank()) {
                email = runCatching {
                    val emailReq = buildJsonRequest("${apiBaseUrl.trimEnd('/')}/user/emails", token = cleanToken)
                    httpClient.newCall(emailReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@use ""
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        var primary = ""
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            if (obj.optBoolean("primary", false) && obj.optBoolean("verified", false)) {
                                primary = obj.optString("email", "")
                                break
                            }
                        }
                        primary
                    }
                }.getOrDefault("")
            }

            GitHubUser(
                login = userJson.getString("login"),
                name = userJson.optString("name", "").let { if (it == "null") "" else it },
                avatarUrl = userJson.optString("avatar_url", ""),
                email = email,
                publicRepos = userJson.optInt("public_repos", 0),
                privateRepos = userJson.optInt("total_private_repos", userJson.optInt("owned_private_repos", 0)),
                htmlUrl = userJson.optString("html_url", "")
            )
        }
    }

    suspend fun listUserRepositories(
        token: String,
        perPage: Int = 100
    ): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${apiBaseUrl.trimEnd('/')}/user/repos?sort=updated&affiliation=owner,collaborator,organization_member&per_page=$perPage"
            val req = buildJsonRequest(url, token = token)
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "تعذر جلب مستودعات الحساب"))
                }
                parseRepoArray(JSONArray(raw))
            }
        }
    }

    suspend fun searchRepositories(
        query: String,
        token: String? = null
    ): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "${apiBaseUrl.trimEnd('/')}/search/repositories?q=$encoded&sort=stars&per_page=25"
            val req = buildJsonRequest(url, token = token)
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "فشل البحث في GitHub"))
                }
                val items = JSONObject(raw).optJSONArray("items") ?: JSONArray()
                parseRepoArray(items)
            }
        }
    }

    suspend fun getRepository(
        owner: String,
        repo: String,
        token: String? = null
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo"
            val req = buildJsonRequest(url, token = token)
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "تعذر الوصول للمستودع $owner/$repo"))
                }
                parseRepoObject(JSONObject(raw))
            }
        }
    }

    suspend fun listBranches(
        owner: String,
        repo: String,
        token: String? = null
    ): Result<List<GitHubBranch>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/branches?per_page=100"
            val req = buildJsonRequest(url, token = token)
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "تعذر جلب الفروع للمستودع $owner/$repo"))
                }
                val arr = JSONArray(raw)
                val out = mutableListOf<GitHubBranch>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    out.add(
                        GitHubBranch(
                            name = obj.optString("name", "main"),
                            commitSha = obj.optJSONObject("commit")?.optString("sha", "").orEmpty(),
                            isProtected = obj.optBoolean("protected", false)
                        )
                    )
                }
                out
            }
        }
    }

    suspend fun createRepository(
        token: String,
        name: String,
        description: String = "",
        isPrivate: Boolean = false
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            require(cleanName.isNotBlank()) { "يرجى إدخال اسم المستودع الجديد." }
            val payload = JSONObject().apply {
                put("name", cleanName)
                if (description.isNotBlank()) put("description", description.trim())
                put("private", isPrivate)
                put("auto_init", true)
            }
            val url = "${apiBaseUrl.trimEnd('/')}/user/repos"
            val req = buildJsonRequest(url, method = "POST", jsonBody = payload, token = token)
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "تعذر إنشاء المستودع على GitHub"))
                }
                parseRepoObject(JSONObject(raw))
            }
        }
    }

    suspend fun createBranch(
        token: String,
        owner: String,
        repo: String,
        newBranch: String,
        fromBranch: String
    ): Result<GitHubBranch> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanNew = newBranch.trim()
            require(cleanNew.isNotBlank() && !cleanNew.contains(' ')) { "اسم الفرع غير صالح." }
            val sourceSha = getBranchHeadSha(token, owner, repo, fromBranch)
                ?: throw IllegalStateException("تعذر العثور على الفرع الأساسي '$fromBranch' لإنشاء فرع جديد.")
            val payload = JSONObject().apply {
                put("ref", "refs/heads/$cleanNew")
                put("sha", sourceSha)
            }
            val url = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/git/refs"
            val req = buildJsonRequest(url, method = "POST", jsonBody = payload, token = token)
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "تعذر إنشاء الفرع $cleanNew"))
                }
                GitHubBranch(name = cleanNew, commitSha = sourceSha)
            }
        }
    }

    private fun getBranchHeadSha(token: String?, owner: String, repo: String, branch: String): String? {
        val encodedBranch = encodeRefPath(branch)
        val url = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/git/ref/heads/$encodedBranch"
        val req = buildJsonRequest(url, token = token)
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val obj = JSONObject(resp.body?.string().orEmpty())
            obj.optJSONObject("object")?.optString("sha")?.takeIf { it.isNotBlank() }
        }
    }

    suspend fun pushProjectFiles(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        commitMessage: String,
        files: List<IdeFile>,
        deletedPaths: Set<String> = emptySet(),
        authorName: String = "",
        authorEmail: String = ""
    ): Result<GitHubPushResult> = withContext(Dispatchers.IO) {
        runCatching {
            val uploadableFiles = files.filter { file ->
                !file.isDirectory && !shouldIgnoreForRemotePush(file.path)
            }
            require(uploadableFiles.isNotEmpty() || deletedPaths.isNotEmpty()) {
                "لا توجد ملفات مشروع صالحة للرفع إلى GitHub."
            }

            var headCommitSha = getBranchHeadSha(token, owner, repo, branch)
            if (headCommitSha == null) {
                // Bootstrap empty repo or missing branch via Contents API if repo is empty
                val seedFile = uploadableFiles.firstOrNull { it.name.equals("README.md", true) }
                    ?: uploadableFiles.first()
                bootstrapFirstCommitViaContentsApi(token, owner, repo, branch, seedFile)
                headCommitSha = getBranchHeadSha(token, owner, repo, branch)
                    ?: throw IllegalStateException("تعذر تهيئة الفرع '$branch' في المستودع البعيد.")
            }

            val baseTreeSha = fetchCommitTreeSha(token, owner, repo, headCommitSha)
            val treeEntries = JSONArray()

            for (file in uploadableFiles) {
                val blobSha = createBlob(token, owner, repo, file.content)
                treeEntries.put(
                    JSONObject().apply {
                        put("path", file.path.trimStart('/'))
                        put("mode", "100644")
                        put("type", "blob")
                        put("sha", blobSha)
                    }
                )
            }

            for (delPath in deletedPaths) {
                if (!shouldIgnoreForRemotePush(delPath)) {
                    treeEntries.put(
                        JSONObject().apply {
                            put("path", delPath.trimStart('/'))
                            put("mode", "100644")
                            put("type", "blob")
                            put("sha", JSONObject.NULL)
                        }
                    )
                }
            }

            val treePayload = JSONObject().apply {
                if (!baseTreeSha.isNullOrBlank()) {
                    put("base_tree", baseTreeSha)
                }
                put("tree", treeEntries)
            }
            val treeUrl = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/git/trees"
            val newTreeSha = httpClient.newCall(
                buildJsonRequest(treeUrl, method = "POST", jsonBody = treePayload, token = token)
            ).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "فشل بناء شجرة Git على GitHub"))
                }
                JSONObject(raw).getString("sha")
            }

            val commitPayload = JSONObject().apply {
                put("message", commitMessage.ifBlank { "Update project from OmniDroid Studio" })
                put("tree", newTreeSha)
                put("parents", JSONArray().put(headCommitSha))
                if (authorName.isNotBlank() && authorEmail.isNotBlank()) {
                    put("author", JSONObject().apply {
                        put("name", authorName)
                        put("email", authorEmail)
                    })
                }
            }
            val commitUrl = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/git/commits"
            val commitObj = httpClient.newCall(
                buildJsonRequest(commitUrl, method = "POST", jsonBody = commitPayload, token = token)
            ).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "فشل إنشاء commit على GitHub"))
                }
                JSONObject(raw)
            }
            val newCommitSha = commitObj.getString("sha")
            val htmlUrl = commitObj.optString("html_url", "https://github.com/$owner/$repo/commit/$newCommitSha")

            val refUrl = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/git/refs/heads/${encodeRefPath(branch)}"
            val refPayload = JSONObject().apply {
                put("sha", newCommitSha)
                put("force", false)
            }
            httpClient.newCall(
                buildJsonRequest(refUrl, method = "PATCH", jsonBody = refPayload, token = token)
            ).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "فشل تحديث مؤشر الفرع '$branch' (تأكد من سحب التحديثات البعيدة أولاً)"))
                }
            }

            IdeLogBus.log(LogLevel.INFO, "GitHub", "Pushed ${uploadableFiles.size} file(s) to $owner/$repo@$branch [${newCommitSha.take(7)}]")
            GitHubPushResult(
                owner = owner,
                repo = repo,
                branch = branch,
                commitSha = newCommitSha,
                filesUploaded = uploadableFiles.size,
                htmlUrl = htmlUrl
            )
        }
    }

    private fun bootstrapFirstCommitViaContentsApi(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        seedFile: IdeFile
    ) {
        val cleanPath = seedFile.path.trimStart('/')
        val url = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/contents/$cleanPath"
        val payload = JSONObject().apply {
            put("message", "Initial commit from OmniDroid Studio")
            put("content", Base64.encodeToString(seedFile.content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
            put("branch", branch)
        }
        httpClient.newCall(buildJsonRequest(url, method = "PUT", jsonBody = payload, token = token)).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseGitHubError(resp.code, raw, "فشل تهيئة الفرع الأول في المستودع الفارغ"))
            }
        }
    }

    private fun fetchCommitTreeSha(token: String, owner: String, repo: String, commitSha: String): String? {
        val url = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/git/commits/$commitSha"
        return httpClient.newCall(buildJsonRequest(url, token = token)).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val obj = JSONObject(resp.body?.string().orEmpty())
            obj.optJSONObject("tree")?.optString("sha")?.takeIf { it.isNotBlank() }
        }
    }

    private fun createBlob(token: String, owner: String, repo: String, content: String): String {
        val url = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/git/blobs"
        val payload = JSONObject().apply {
            put("content", content)
            put("encoding", "utf-8")
        }
        return httpClient.newCall(buildJsonRequest(url, method = "POST", jsonBody = payload, token = token)).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseGitHubError(resp.code, raw, "تعذر رفع أحد الملفات إلى GitHub"))
            }
            JSONObject(raw).getString("sha")
        }
    }

    suspend fun downloadRepositoryZipArchive(
        target: GitHubUrlTarget,
        branch: String,
        destinationZip: File,
        token: String? = null
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBranch = branch.ifBlank { target.branchHint ?: "main" }
            val downloadUrl = if (target.isGitHub) {
                "${apiBaseUrl.trimEnd('/')}/repos/${target.owner}/${target.repo}/zipball/${encodeRefPath(cleanBranch)}"
            } else {
                val base = target.normalizedUrl.removeSuffix(".git")
                when {
                    base.endsWith(".zip", ignoreCase = true) -> base
                    base.contains("gitlab.com/", ignoreCase = true) -> "$base/-/archive/$cleanBranch/${target.repo}-$cleanBranch.zip"
                    else -> "$base/archive/refs/heads/$cleanBranch.zip"
                }
            }

            val reqBuilder = Request.Builder()
                .url(downloadUrl)
                .get()
                .header("User-Agent", USER_AGENT)
            if (target.isGitHub) {
                reqBuilder.header("Accept", GITHUB_ACCEPT)
                reqBuilder.header("X-GitHub-Api-Version", GITHUB_API_VERSION)
                if (!token.isNullOrBlank() && isUrlSafeForGitHubToken(downloadUrl)) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }
            }

            var bytesWritten = 0L
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errText = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                    throw IllegalStateException(
                        parseGitHubError(resp.code, errText, "تعذر تحميل الفرع '$cleanBranch'")
                    )
                }
                val body = resp.body ?: throw IllegalStateException("استجابة فارغة أثناء تحميل الأرشيف.")
                destinationZip.parentFile?.mkdirs()
                body.byteStream().use { input ->
                    FileOutputStream(destinationZip).use { output ->
                        bytesWritten = input.copyTo(output)
                    }
                }
            }
            require(bytesWritten > 0L) { "أرشيف المستودع فارغ (0 بايت)." }
            bytesWritten
        }
    }

    suspend fun listReleases(
        owner: String,
        repo: String,
        token: String? = null
    ): Result<List<GitHubRelease>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/releases?per_page=30"
            val req = buildJsonRequest(url, token = token)
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "تعذر جلب إصدارات المستودع"))
                }
                val arr = JSONArray(raw)
                val out = mutableListOf<GitHubRelease>()
                for (i in 0 until arr.length()) {
                    out.add(parseReleaseObject(arr.getJSONObject(i)))
                }
                out
            }
        }
    }

    suspend fun createRelease(
        token: String,
        owner: String,
        repo: String,
        tagName: String,
        releaseName: String,
        body: String,
        targetCommitish: String,
        isDraft: Boolean = false,
        isPrerelease: Boolean = false
    ): Result<GitHubRelease> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTag = tagName.trim()
            require(cleanTag.isNotBlank()) { "يرجى إدخال وسم الإصدار (Tag) مثل v1.0.0." }
            val payload = JSONObject().apply {
                put("tag_name", cleanTag)
                put("target_commitish", targetCommitish.ifBlank { "main" })
                put("name", releaseName.trim().ifBlank { cleanTag })
                put("body", body.trim())
                put("draft", isDraft)
                put("prerelease", isPrerelease)
            }
            val url = "${apiBaseUrl.trimEnd('/')}/repos/$owner/$repo/releases"
            val req = buildJsonRequest(url, method = "POST", jsonBody = payload, token = token)
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "تعذر إنشاء الإصدار على GitHub"))
                }
                parseReleaseObject(JSONObject(raw))
            }
        }
    }

    suspend fun uploadReleaseAsset(
        token: String,
        owner: String,
        repo: String,
        releaseId: Long,
        assetFile: File,
        contentType: String = "application/vnd.android.package-archive"
    ): Result<GitHubReleaseAsset> = withContext(Dispatchers.IO) {
        runCatching {
            require(assetFile.exists() && assetFile.isFile && assetFile.length() > 0L) {
                "الملف المرفق غير موجود أو فارغ: ${assetFile.name}"
            }
            val encodedName = URLEncoder.encode(assetFile.name, "UTF-8")
            val url = "${uploadBaseUrl.trimEnd('/')}/repos/$owner/$repo/releases/$releaseId/assets?name=$encodedName"
            require(isUrlSafeForGitHubToken(url)) { "عنوان رفع الأصول غير موثوق." }

            val req = Request.Builder()
                .url(url)
                .post(assetFile.asRequestBody(contentType.toMediaType()))
                .header("Accept", GITHUB_ACCEPT)
                .header("X-GitHub-Api-Version", GITHUB_API_VERSION)
                .header("User-Agent", USER_AGENT)
                .header("Authorization", "Bearer $token")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, raw, "فشل رفع ملف الإصدار ${assetFile.name}"))
                }
                parseAssetObject(JSONObject(raw))
            }
        }
    }

    private fun parseRepoArray(arr: JSONArray): List<GitHubRepo> {
        val list = mutableListOf<GitHubRepo>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(parseRepoObject(obj))
        }
        return list
    }

    private fun parseRepoObject(obj: JSONObject): GitHubRepo {
        val ownerObj = obj.optJSONObject("owner")
        val ownerLogin = ownerObj?.optString("login", "")
            ?.ifBlank { obj.optString("full_name", "").substringBefore('/') }
            .orEmpty()
        return GitHubRepo(
            id = obj.optLong("id", 0L),
            name = obj.optString("name", ""),
            fullName = obj.optString("full_name", ""),
            ownerLogin = ownerLogin,
            description = obj.optString("description", "").let { if (it == "null") "" else it },
            isPrivate = obj.optBoolean("private", false),
            defaultBranch = obj.optString("default_branch", "main").ifBlank { "main" },
            htmlUrl = obj.optString("html_url", ""),
            cloneUrl = obj.optString("clone_url", ""),
            stargazersCount = obj.optInt("stargazers_count", 0),
            language = obj.optString("language", "").let { if (it == "null") "" else it },
            updatedAt = obj.optString("updated_at", "")
        )
    }

    private fun parseReleaseObject(obj: JSONObject): GitHubRelease {
        val assetsArr = obj.optJSONArray("assets") ?: JSONArray()
        val assets = mutableListOf<GitHubReleaseAsset>()
        for (i in 0 until assetsArr.length()) {
            val a = assetsArr.optJSONObject(i) ?: continue
            assets.add(parseAssetObject(a))
        }
        return GitHubRelease(
            id = obj.optLong("id", 0L),
            tagName = obj.optString("tag_name", ""),
            name = obj.optString("name", "").ifBlank { obj.optString("tag_name", "") },
            body = obj.optString("body", "").let { if (it == "null") "" else it },
            targetCommitish = obj.optString("target_commitish", "main"),
            isDraft = obj.optBoolean("draft", false),
            isPrerelease = obj.optBoolean("prerelease", false),
            htmlUrl = obj.optString("html_url", ""),
            publishedAt = obj.optString("published_at", ""),
            createdAt = obj.optString("created_at", ""),
            assets = assets
        )
    }

    private fun parseAssetObject(a: JSONObject): GitHubReleaseAsset {
        return GitHubReleaseAsset(
            id = a.optLong("id", 0L),
            name = a.optString("name", ""),
            size = a.optLong("size", 0L),
            downloadCount = a.optInt("download_count", 0),
            browserDownloadUrl = a.optString("browser_download_url", ""),
            contentType = a.optString("content_type", "")
        )
    }

    private fun encodeRefPath(branch: String): String {
        return branch.trim().split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    }

    companion object {
        const val DEFAULT_API_BASE = "https://api.github.com"
        const val DEFAULT_WEB_BASE = "https://github.com"
        const val DEFAULT_UPLOAD_BASE = "https://uploads.github.com"
        private const val GITHUB_ACCEPT = "application/vnd.github+json"
        private const val GITHUB_API_VERSION = "2022-11-28"
        private const val USER_AGENT = "OmniDroid-Studio/2.3.0"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val defaultClient: OkHttpClient by lazy {
            com.omnidroid.ide.network.IdeNetworkTrafficRecorder.client.newBuilder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(90, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        fun getConfiguredOAuthClientId(): String {
            return runCatching { BuildConfig.GITHUB_CLIENT_ID }.getOrDefault("").trim()
        }

        fun isPlaceholderClientId(value: String): Boolean {
            val trimmed = value.trim()
            return trimmed.isBlank() ||
                trimmed.equals("YOUR_GITHUB_OAUTH_CLIENT_ID", ignoreCase = true) ||
                trimmed.equals("placeholder", ignoreCase = true)
        }

        fun isDeviceOAuthConfigured(): Boolean {
            return !isPlaceholderClientId(getConfiguredOAuthClientId())
        }

        fun shouldIgnoreForRemotePush(rawPath: String): Boolean {
            val path = rawPath.trimStart('/')
            if (path.isBlank()) return true
            if (path == ".git" || path.startsWith(".git/")) return true
            if (path.startsWith("build/") || path.startsWith("app/build/")) return true
            if (path.startsWith(".gradle/") || path.startsWith(".idea/")) return true
            if (path == ".env" || path.endsWith("/.env") || path == "local.properties") return true
            if (path.endsWith(".apk", true) || path.endsWith(".aab", true) ||
                path.endsWith(".jks", true) || path.endsWith(".keystore", true)
            ) return true
            return false
        }
    }
}

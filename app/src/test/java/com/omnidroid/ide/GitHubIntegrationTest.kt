package com.omnidroid.ide

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.omnidroid.ide.git.GitManager
import com.omnidroid.ide.github.DeviceOAuthPollResult
import com.omnidroid.ide.github.GitHubApiClient
import com.omnidroid.ide.github.GitHubAuthStorage
import com.omnidroid.ide.github.GitHubCoordinator
import com.omnidroid.ide.github.GitHubSession
import com.omnidroid.ide.github.GitHubUrlParser
import com.omnidroid.ide.github.GitHubUrlTarget
import com.omnidroid.ide.github.GitHubUser
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.ui.screens.GitCloneScreen
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun urlParser_handlesShorthandFullUrlsBranchesAndRejectsSsh() {
        val short = GitHubUrlParser.parse("octocat/Hello-World").getOrThrow()
        assertTrue(short.isGitHub)
        assertEquals("octocat", short.owner)
        assertEquals("Hello-World", short.repo)
        assertEquals("https://github.com/octocat/Hello-World", short.normalizedUrl)
        assertNull(short.branchHint)

        val treeUrl = GitHubUrlParser.parse("https://github.com/ayman/OmniApp/tree/feature/login").getOrThrow()
        assertTrue(treeUrl.isGitHub)
        assertEquals("ayman", treeUrl.owner)
        assertEquals("OmniApp", treeUrl.repo)
        assertEquals("feature/login", treeUrl.branchHint)

        val gitUrl = GitHubUrlParser.parse("https://github.com/ayman/OmniApp.git").getOrThrow()
        assertEquals("OmniApp", gitUrl.repo)
        assertEquals("ayman/OmniApp", gitUrl.fullName)

        val nonGh = GitHubUrlParser.parse("https://gitlab.com/team/app.git").getOrThrow()
        assertFalse(nonGh.isGitHub)
        assertEquals("app", nonGh.repo)

        val ssh = GitHubUrlParser.parse("git@github.com:octocat/Hello-World.git")
        assertTrue(ssh.isFailure)
    }

    @Test
    fun apiClient_shouldIgnoreSecretsAndBuildFilesOnPush() {
        assertTrue(GitHubApiClient.shouldIgnoreForRemotePush(".env"))
        assertTrue(GitHubApiClient.shouldIgnoreForRemotePush("app/.env"))
        assertTrue(GitHubApiClient.shouldIgnoreForRemotePush("release.keystore"))
        assertTrue(GitHubApiClient.shouldIgnoreForRemotePush("upload.jks"))
        assertTrue(GitHubApiClient.shouldIgnoreForRemotePush(".git/config"))
        assertTrue(GitHubApiClient.shouldIgnoreForRemotePush("app/build/outputs/apk/app-debug.apk"))
        assertFalse(GitHubApiClient.shouldIgnoreForRemotePush("app/src/main/java/MainActivity.kt"))
        assertFalse(GitHubApiClient.shouldIgnoreForRemotePush("app/build.gradle.kts"))
    }

    @Test
    fun apiClient_deviceOAuthPushAndReleaseFlowWorkEndToEnd() = runBlocking {
        val capturedRequests = mutableListOf<Request>()
        var pollCount = 0

        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                capturedRequests.add(req)
                val path = req.url.encodedPath
                val host = req.url.host

                val (code, jsonBody) = when {
                    path.endsWith("/login/device/code") -> {
                        200 to """{"device_code":"dev_123","user_code":"ABCD-1234","verification_uri":"https://github.com/login/device","expires_in":900,"interval":5}"""
                    }
                    path.endsWith("/login/oauth/access_token") -> {
                        pollCount++
                        if (pollCount == 1) {
                            200 to """{"error":"authorization_pending"}"""
                        } else {
                            200 to """{"access_token":"gho_test_token_999","token_type":"bearer"}"""
                        }
                    }
                    path == "/user" -> {
                        200 to """{"login":"ayman-dev","name":"Ayman","email":"ayman@example.com","public_repos":5,"total_private_repos":2,"html_url":"https://github.com/ayman-dev"}"""
                    }
                    path == "/user/repos" && req.method == "POST" -> {
                        201 to """{"id":77,"name":"my-android-app","full_name":"ayman-dev/my-android-app","owner":{"login":"ayman-dev"},"private":true,"default_branch":"main","html_url":"https://github.com/ayman-dev/my-android-app","clone_url":"https://github.com/ayman-dev/my-android-app.git","stargazers_count":0,"language":"Kotlin"}"""
                    }
                    path.contains("/git/ref/heads/") && req.method == "GET" -> {
                        // First check returns 404 (empty repo) before contents bootstrap, then 200
                        val hasBootstrapped = capturedRequests.any { it.method == "PUT" && it.url.encodedPath.contains("/contents/") }
                        if (!hasBootstrapped) {
                            404 to """{"message":"Git Repository is empty."}"""
                        } else {
                            200 to """{"ref":"refs/heads/main","object":{"sha":"basecommit111111"}}"""
                        }
                    }
                    req.method == "PUT" && path.contains("/contents/") -> {
                        201 to """{"commit":{"sha":"basecommit111111"}}"""
                    }
                    path.endsWith("/git/commits/basecommit111111") -> {
                        200 to """{"sha":"basecommit111111","tree":{"sha":"basetree111"}}"""
                    }
                    path.endsWith("/git/blobs") -> {
                        201 to """{"sha":"blobsha_${capturedRequests.size}"}"""
                    }
                    path.endsWith("/git/trees") -> {
                        201 to """{"sha":"newtree222"}"""
                    }
                    path.endsWith("/git/commits") -> {
                        201 to """{"sha":"newcommit333333","html_url":"https://github.com/ayman-dev/my-android-app/commit/newcommit333333"}"""
                    }
                    path.endsWith("/git/refs/heads/main") && req.method == "PATCH" -> {
                        200 to """{"ref":"refs/heads/main","object":{"sha":"newcommit333333"}}"""
                    }
                    path.endsWith("/releases") && req.method == "POST" -> {
                        201 to """{"id":555,"tag_name":"v2.3.0","name":"Release 2.3.0","body":"APK ready","target_commitish":"main","draft":false,"prerelease":false,"html_url":"https://github.com/ayman-dev/my-android-app/releases/tag/v2.3.0","assets":[]}"""
                    }
                    path.endsWith("/releases/555/assets") && req.method == "POST" -> {
                        201 to """{"id":888,"name":"app-release.apk","size":128,"download_count":0,"browser_download_url":"https://github.com/ayman-dev/my-android-app/releases/download/v2.3.0/app-release.apk"}"""
                    }
                    host == "gitlab.com" -> {
                        // Verify token was NEVER sent to non-GitHub host!
                        assertNull("Bearer token must NEVER leak to non-GitHub hosts", req.header("Authorization"))
                        val zipBytes = createTinyZipBytes()
                        return@Interceptor Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(zipBytes.toResponseBody("application/zip".toMediaType()))
                            .build()
                    }
                    else -> 404 to """{"message":"Not Found"}"""
                }

                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("HTTP $code")
                    .body(jsonBody.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val client = GitHubApiClient(httpClient = mockClient)

        // 1. Device OAuth flow
        val dev = client.requestDeviceCode("Iv1.testclientid").getOrThrow()
        assertEquals("ABCD-1234", dev.userCode)
        assertTrue(client.pollDeviceAccessTokenOnce("Iv1.testclientid", dev.deviceCode) is DeviceOAuthPollResult.AuthorizationPending)
        val tokenRes = client.pollDeviceAccessTokenOnce("Iv1.testclientid", dev.deviceCode) as DeviceOAuthPollResult.Success
        assertEquals("gho_test_token_999", tokenRes.accessToken)

        // 2. User + Create Repo
        val user = client.getAuthenticatedUser(tokenRes.accessToken).getOrThrow()
        assertEquals("ayman-dev", user.login)
        val repo = client.createRepository(tokenRes.accessToken, "my-android-app", "desc", isPrivate = true).getOrThrow()
        assertTrue(repo.isPrivate)

        // 3. Push files (including .env & .jks which MUST be filtered out)
        val projectFiles = listOf(
            IdeFile("1", "p1", "MainActivity.kt", "app/src/main/java/MainActivity.kt", "class MainActivity", language = Language.KOTLIN),
            IdeFile("2", "p1", ".env", ".env", "SECRET=123", language = Language.OTHER),
            IdeFile("3", "p1", "upload.jks", "upload.jks", "keybytes", language = Language.OTHER)
        )
        val pushed = client.pushProjectFiles(
            token = tokenRes.accessToken,
            owner = "ayman-dev",
            repo = "my-android-app",
            branch = "main",
            commitMessage = "Initial GitHub push",
            files = projectFiles
        ).getOrThrow()
        assertEquals(1, pushed.filesUploaded)
        assertEquals("newcommit333333", pushed.commitSha)

        // 4. Create Release & Upload APK Asset
        val release = client.createRelease(
            token = tokenRes.accessToken,
            owner = "ayman-dev",
            repo = "my-android-app",
            tagName = "v2.3.0",
            releaseName = "Release 2.3.0",
            body = "APK ready",
            targetCommitish = "main"
        ).getOrThrow()
        val tempApk = File.createTempFile("app-release", ".apk").apply {
            writeBytes(ByteArray(128) { 7 })
            deleteOnExit()
        }
        val uploadedAsset = client.uploadReleaseAsset(
            token = tokenRes.accessToken,
            owner = "ayman-dev",
            repo = "my-android-app",
            releaseId = release.id,
            assetFile = tempApk
        ).getOrThrow()
        assertEquals("app-release.apk", uploadedAsset.name)

        // 5. Security check: non-GitHub download does NOT include GitHub Bearer token
        val destZip = File.createTempFile("gitlab", ".zip").apply { deleteOnExit() }
        val bytes = client.downloadRepositoryZipArchive(
            target = GitHubUrlTarget(
                isGitHub = false,
                owner = "",
                repo = "app",
                branchHint = "main",
                normalizedUrl = "https://gitlab.com/team/app"
            ),
            branch = "main",
            destinationZip = destZip,
            token = tokenRes.accessToken
        ).getOrThrow()
        assertTrue(bytes > 0L)
    }

    @Test
    fun gitManager_persistsRemoteAndCommitsAcrossRestarts() {
        val project = IdeProject(
            id = "proj_gh_persist",
            name = "MyGitHubApp",
            packageName = "com.test.gh",
            type = ProjectType.COMPOSE
        )
        val mainFile = IdeFile("f1", project.id, "Main.kt", "app/src/main/java/Main.kt", "fun main() {}", language = Language.KOTLIN)

        val manager1 = GitManager()
        val linkedFiles = manager1.linkRemoteRepository(
            projectId = project.id,
            owner = "ayman",
            repo = "MyGitHubApp",
            remoteUrl = "https://github.com/ayman/MyGitHubApp",
            branch = "develop",
            availableBranches = listOf("main", "develop"),
            authorName = "Ayman",
            authorEmail = "ayman@test.com",
            files = listOf(mainFile)
        )
        val pushedMeta = manager1.markRemotePushed(
            projectId = project.id,
            files = listOf(mainFile) + linkedFiles,
            commitSha = "abcdef1234567",
            message = "Push develop",
            authorName = "Ayman",
            authorEmail = "ayman@test.com",
            branch = "develop"
        )

        // Simulate fresh app restart with persisted DB files
        val persistedSet = listOf(mainFile) +
            linkedFiles.filterNot { lf -> pushedMeta.any { it.path == lf.path } } +
            pushedMeta

        val manager2 = GitManager()
        manager2.checkOrLoadState(project, persistedSet)
        val restored = manager2.repoState.value
        assertTrue(restored.isInitialized)
        assertTrue(restored.hasRemoteLinked)
        assertEquals("ayman", restored.remoteOwner)
        assertEquals("MyGitHubApp", restored.remoteRepo)
        assertEquals("develop", restored.currentBranch)
        assertTrue(restored.availableBranches.containsAll(listOf("main", "develop")))
        assertEquals("abcdef1", restored.commits.first().shortHash)
        assertTrue(restored.modifiedFiles.isEmpty())
    }

    @Test
    fun authStorage_savesRestoresAndClearsGitHubSession() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val storage = GitHubAuthStorage(ctx)
        storage.clearSession()
        assertNull(storage.session.value)

        storage.saveSession(
            GitHubSession(
                token = "ghp_secret_unit_test",
                authMethod = "PAT",
                user = GitHubUser(login = "octodev", name = "Octo Dev", publicRepos = 3)
            )
        )
        assertEquals("ghp_secret_unit_test", storage.currentToken())
        assertEquals("octodev", storage.session.value?.user?.login)

        storage.clearSession()
        assertNull(storage.currentToken())
        assertNull(storage.session.value)
    }

    @Test
    fun gitCloneScreen_rendersShorthandPreviewAndTabsCleanly() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val coordinator = GitHubCoordinator(ctx)

        composeRule.setContent {
            MaterialTheme {
                GitCloneScreen(
                    coordinator = coordinator,
                    onCloneConfirmed = { _, _ -> Result.success("ok") },
                    onCancel = {}
                )
            }
        }

        composeRule.onNodeWithTag("git_clone_github_login_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("git_repo_url_input").performTextInput("octocat/Hello-World")
        composeRule.onNodeWithText("GitHub: octocat/Hello-World").assertIsDisplayed()
        composeRule.onNodeWithTag("git_fetch_branches_btn").assertIsDisplayed()

        // Switch to My Repos tab
        composeRule.onNodeWithTag("git_clone_tab_1").performClick()
        composeRule.onNodeWithText("سجل الدخول لعرض مستودعاتك").assertIsDisplayed()

        // Switch to Explore tab
        composeRule.onNodeWithTag("git_clone_tab_2").performClick()
        composeRule.onNodeWithTag("github_public_search_input").assertIsDisplayed()
    }

    private fun createTinyZipBytes(): ByteArray {
        val f = File.createTempFile("tiny", ".zip")
        ZipOutputStream(FileOutputStream(f)).use { zos ->
            zos.putNextEntry(ZipEntry("app-main/README.md"))
            zos.write("# App".toByteArray())
            zos.closeEntry()
        }
        return f.readBytes().also { f.delete() }
    }
}

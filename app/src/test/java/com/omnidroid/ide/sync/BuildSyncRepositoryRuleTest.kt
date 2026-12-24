package com.omnidroid.ide.sync

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Ignore
import org.junit.Test
import java.util.UUID

@Ignore("Requires local Firebase emulator running on port 8085")
class BuildSyncRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun startAndStreamBuildProgress_authenticatedOwner_succeedsAndLocksOnSuccess() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repository = BuildSyncRepository(firestore, auth)
        val uniqueBuildId = "build_test_${UUID.randomUUID().toString().replace("-", "").take(10)}"

        val createResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.startBuildRecord(
                projectId = "proj_alpha",
                projectName = "OmniTestApp",
                buildType = "DEBUG",
                totalSteps = 6,
                initialLogs = listOf("[INIT] Starting build verification"),
                buildId = uniqueBuildId
            )
        }
        assertTrue("Expected startBuildRecord to succeed: ${createResult.exceptionOrNull()}", createResult.isSuccess)

        val updateProgressResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.updateBuildProgress(
                buildId = uniqueBuildId,
                status = "BUILDING",
                currentStepIndex = 2,
                totalSteps = 6,
                currentStepName = "AAPT2 Resource Linking",
                progressPercent = 45,
                verifiedDependencies = listOf("androidx.core:core-ktx:1.13.1"),
                failedDependencies = emptyList(),
                recentLogs = listOf("[INIT] Starting", "[DEPS] 1 verified", "[AAPT2] Validated XML"),
                durationMs = 820L
            )
        }
        assertTrue("Expected live progress update to succeed", updateProgressResult.isSuccess)

        val observed = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeUserBuilds().first { list ->
                list.any { it.id == uniqueBuildId && it.progressPercent == 45 }
            }
        }
        val matched = observed.first { it.id == uniqueBuildId }
        assertEquals(ALICE_EMAIL, matched.userEmail)
        assertEquals("AAPT2 Resource Linking", matched.currentStepName)

        val finalResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.updateBuildProgress(
                buildId = uniqueBuildId,
                status = "SUCCESS",
                currentStepIndex = 5,
                totalSteps = 6,
                currentStepName = "APK Signed & Ready",
                progressPercent = 100,
                verifiedDependencies = listOf("androidx.core:core-ktx:1.13.1"),
                failedDependencies = emptyList(),
                recentLogs = listOf("[APK] Signed OmniTestApp-debug.apk"),
                artifactName = "OmniTestApp-debug.apk",
                artifactSizeBytes = 102400L,
                artifactSha256 = "deadbeef01",
                durationMs = 2100L
            )
        }
        assertTrue("Expected final SUCCESS transition to succeed", finalResult.isSuccess)

        // Terminal State Lock check: updating after SUCCESS must fail with PERMISSION_DENIED
        val postTerminalUpdate = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.updateBuildProgress(
                buildId = uniqueBuildId,
                status = "BUILDING",
                currentStepIndex = 1,
                totalSteps = 6,
                currentStepName = "Tampered",
                progressPercent = 10,
                verifiedDependencies = emptyList(),
                failedDependencies = emptyList(),
                recentLogs = emptyList()
            )
        }
        assertTrue("Post-terminal update should fail", postTerminalUpdate.isFailure)
        val firestoreEx = postTerminalUpdate.exceptionOrNull()?.unwrapFirestoreException()
        assertNotNull("Expected FirebaseFirestoreException", firestoreEx)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreEx?.code)
    }

    @Test
    fun getBuildById_crossUserAccess_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = BuildSyncRepository(firestore, auth)
        val uniqueBuildId = "build_cross_${UUID.randomUUID().toString().replace("-", "").take(10)}"

        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.startBuildRecord(
                projectId = "proj_alpha",
                projectName = "AlicePrivateApp",
                buildType = "DEBUG",
                totalSteps = 6,
                buildId = uniqueBuildId
            ).getOrThrow()
        }

        // Bob tries to read Alice's build directly via Firestore path
        signInTestUser(BOB_EMAIL)
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("users").document(aliceUid)
                    .collection("builds").document(uniqueBuildId)
                    .get()
                    .let { com.google.android.gms.tasks.Tasks.await(it) }
            }
            fail("Expected PERMISSION_DENIED when Bob reads Alice's build")
        } catch (e: Exception) {
            val firestoreEx = e.unwrapFirestoreException()
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreEx?.code)
        }
    }

    @Test
    fun observeUserBuilds_unauthenticatedCaller_failsFast() = runBlocking {
        auth.signOut()
        val repo = BuildSyncRepository(firestore, auth)
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repo.observeUserBuilds().first()
            }
            fail("Expected unauthenticated observeUserBuilds to throw")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("signed in") == true)
        }
    }

    private companion object {
        const val ALICE_EMAIL = "ayman59011@gmail.com"
        const val BOB_EMAIL = "bob_other@test.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3500L
    }
}

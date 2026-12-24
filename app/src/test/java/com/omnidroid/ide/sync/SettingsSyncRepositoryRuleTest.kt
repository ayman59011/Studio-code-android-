package com.omnidroid.ide.sync

import androidx.test.core.app.ApplicationProvider
import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FirebaseFirestoreException
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.data.UserSettings
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Ignore
import org.junit.Test

@Ignore("Requires local Firebase emulator running on port 8085")
class SettingsSyncRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun pushAndPullSettings_authenticatedOwner_roundTripsAndAppliesLocally() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repo = SettingsSyncRepository(firestore, auth)

        val customSettings = UserSettings(
            themeMode = "AMOLED_DARK",
            accentColor = "CYAN",
            customAccentHex = "#00E5FF",
            appFont = "CAIRO",
            appTextScale = 1.15f,
            editorFontSize = 16,
            editorKeymap = "VSCODE",
            showLineNumbers = false,
            enableFirK2 = true
        )

        val pushResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.pushSettings(customSettings)
        }
        assertTrue("Expected pushSettings to succeed: ${pushResult.exceptionOrNull()}", pushResult.isSuccess)

        val pullResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.pullSettings()
        }
        assertTrue("Expected pullSettings to succeed", pullResult.isSuccess)
        val cloud = pullResult.getOrNull()
        assertNotNull("Expected non-null cloud settings", cloud)
        assertEquals("AMOLED_DARK", cloud?.themeMode)
        assertEquals("CYAN", cloud?.accentColor)
        assertEquals("#00E5FF", cloud?.customAccentHex)
        assertEquals("CAIRO", cloud?.appFont)
        assertEquals(16, cloud?.editorFontSize)
        assertEquals("VSCODE", cloud?.editorKeymap)
        assertEquals(false, cloud?.showLineNumbers)

        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val settingsManager = SettingsManager.getInstance(context)
        repo.applyCloudSettingsToLocal(cloud!!, settingsManager)
        assertEquals("AMOLED_DARK", settingsManager.settings.value.themeMode)
        assertEquals("#00E5FF", settingsManager.settings.value.customAccentHex)
        assertEquals("VSCODE", settingsManager.settings.value.editorKeymap)
    }

    @Test
    fun accessOtherUsersSettings_crossUser_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = SettingsSyncRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.pushSettings(UserSettings(themeMode = "NAVY_NIGHT")).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("users").document(aliceUid)
                    .collection("settings").document(SettingsSyncRepository.DOC_ID)
                    .get()
                    .let { com.google.android.gms.tasks.Tasks.await(it) }
            }
            fail("Expected PERMISSION_DENIED when Bob reads Alice's settings")
        } catch (e: Exception) {
            val firestoreEx = e.unwrapFirestoreException()
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreEx?.code)
        }
    }

    @Test
    fun pushSettings_unauthenticatedCaller_failsFast() = runBlocking {
        auth.signOut()
        val repo = SettingsSyncRepository(firestore, auth)
        val result = repo.pushSettings(UserSettings())
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }

    private companion object {
        const val ALICE_EMAIL = "ayman59011@gmail.com"
        const val BOB_EMAIL = "bob_other@test.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
    }
}

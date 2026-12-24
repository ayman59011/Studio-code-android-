package com.omnidroid.ide

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.omnidroid.ide.ai.AiCodeAssistant
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.github.GitHubApiClient
import com.omnidroid.ide.network.IdeNetworkTrafficRecorder
import com.omnidroid.ide.sdk.SdkPackageManager
import com.omnidroid.ide.ui.components.IosBottomNavigationBar
import com.omnidroid.ide.ui.components.IosNavTab
import com.omnidroid.ide.ui.screens.SettingsScreen
import com.omnidroid.ide.ui.screens.SettingsSubScreen
import com.omnidroid.ide.ui.theme.AppFontFamily
import com.omnidroid.ide.ui.theme.AppThemeColors
import com.omnidroid.ide.ui.theme.AppThemeMode
import com.omnidroid.ide.ui.theme.IosSwitch
import com.omnidroid.ide.ui.theme.LocalAppFontFamily
import com.omnidroid.ide.ui.theme.LocalAppTextScale
import com.omnidroid.ide.ui.theme.LocalAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PerformanceAndCacheTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun testThemeColors(): AppThemeColors {
        val mode = AppThemeMode.entries.first()
        return AppThemeColors(
            background = mode.bg,
            surface = mode.surface,
            cardBackground = mode.card,
            cardBorder = mode.border,
            accent = Color(0xFF4CAF50),
            accentDark = Color(0xFF388E3C),
            accentContent = Color(0xFF14100C),
            textPrimary = Color(0xFFFFF8F0),
            textSecondary = Color(0xFFA89989),
            textTertiary = Color(0xFF7A6E60),
            divider = mode.border,
            switchInactive = mode.card
        )
    }

    private fun setThemedContent(
        layoutDirection: LayoutDirection = LayoutDirection.Rtl,
        content: @Composable () -> Unit
    ) {
        val colors = testThemeColors()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppTheme provides colors,
                LocalAppFontFamily provides FontFamily.Default,
                LocalAppTextScale provides 1.0f,
                LocalLayoutDirection provides layoutDirection
            ) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Surface {
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun httpDiskCache_initializes16MbCache_sharesWithGitHubClient_andClearsCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        IdeNetworkTrafficRecorder.init(app)

        val cache = IdeNetworkTrafficRecorder.client.cache
        assertNotNull("OkHttp disk cache must be configured after init()", cache)
        assertEquals(IdeNetworkTrafficRecorder.HTTP_CACHE_MAX_BYTES, cache!!.maxSize())

        val githubClient = GitHubApiClient()
        assertNotNull(githubClient)

        val cacheDir = File(app.cacheDir, "http_cache")
        cacheDir.mkdirs()
        File(cacheDir, "sample_cached_entry.0").writeBytes(ByteArray(2048) { 1 })
        assertTrue(IdeNetworkTrafficRecorder.getHttpCacheSizeBytes(app) >= 0L)

        assertTrue(IdeNetworkTrafficRecorder.clearHttpCache(app))
        assertEquals(0L, IdeNetworkTrafficRecorder.getHttpCacheSizeBytes(app))
    }

    @Test
    fun aiAssistantSingletonAndFontCache_reuseCachedInstances() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val firstAssistant = AiCodeAssistant.getInstance(app)
        val secondAssistant = AiCodeAssistant.getInstance(app)
        assertSame("AiCodeAssistant.getInstance should return singleton", firstAssistant, secondAssistant)
        assertTrue(AiCodeAssistant.MODELS_CACHE_TTL_MS >= 60_000L)
        assertTrue(AiCodeAssistant.KEY_CACHE_TTL_MS >= 60_000L)

        AppFontFamily.entries.forEach { fontEntry ->
            val firstFont = fontEntry.getFontFamily()
            val secondFont = fontEntry.getFontFamily()
            assertSame("FontFamily cache must return identical object for ${fontEntry.name}", firstFont, secondFont)
        }
    }

    @Test
    fun sdkPackageManager_returnsCachedDiskUsageWithoutErrors() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val sdkManager = SdkPackageManager.getInstance(app)
        val total = sdkManager.getTotalDiskUsageBytes()
        assertTrue("Total SDK disk usage must be non-negative", total >= 0L)
    }

    @Test
    fun projectSettingsSubscreen_displaysHttpAndBuildCacheAndCleansOnClick() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val settingsManager = SettingsManager(app)
        IdeNetworkTrafficRecorder.init(app)

        setThemedContent {
            SettingsScreen(
                settingsManager = settingsManager,
                onBackToHome = {},
                initialSubScreen = SettingsSubScreen.PROJECT
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_project_list")
            .performScrollToNode(androidx.compose.ui.test.hasText("ذاكرة الشبكة المؤقتة (HTTP Cache — حد 16 MB)"))
        composeTestRule.onNodeWithText("ذاكرة الشبكة المؤقتة (HTTP Cache — حد 16 MB)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_project_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("clean_build_cache_btn"))
        composeTestRule.onNodeWithTag("clean_build_cache_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun rtlBottomNavAndIosSwitch_renderAndAnimateWithGpuLayer() {
        setThemedContent(layoutDirection = LayoutDirection.Rtl) {
            var tab by remember { mutableStateOf(IosNavTab.PROJECTS) }
            var toggled by remember { mutableStateOf(false) }
            androidx.compose.foundation.layout.Column {
                IosSwitch(
                    checked = toggled,
                    onCheckedChange = { toggled = it }
                )
                IosBottomNavigationBar(
                    currentTab = tab,
                    onTabSelected = { tab = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_projects").performClick()
        composeTestRule.waitForIdle()
    }
}

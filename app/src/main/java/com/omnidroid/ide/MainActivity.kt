package com.omnidroid.ide

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.network.IdeNetworkTrafficRecorder
import com.omnidroid.ide.sync.AuthScreen
import com.omnidroid.ide.sync.GoogleAuthManager
import com.omnidroid.ide.sync.configureAppCheck
import com.omnidroid.ide.terminal.BuildLogViewModel
import com.omnidroid.ide.terminal.ConsoleViewModel
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.ui.IDEHomeScreen
import com.omnidroid.ide.ui.IDEViewModel
import com.omnidroid.ide.ui.theme.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Immutable
private data class ThemeVisualConfig(
    val themeMode: String,
    val accentColor: String,
    val customAccentHex: String,
    val customBgHex: String,
    val appFont: String,
    val appTextScale: Float
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        IdeLogBus.setProcessName(applicationInfo.processName ?: packageName)
        IdeNetworkTrafficRecorder.init(this)
        val settingsManager = SettingsManager.getInstance(this)

        setContent {
            val visualFlow = remember(settingsManager) {
                settingsManager.settings
                    .map { s ->
                        ThemeVisualConfig(
                            themeMode = s.themeMode,
                            accentColor = s.accentColor,
                            customAccentHex = s.customAccentHex,
                            customBgHex = s.customBgHex,
                            appFont = s.appFont,
                            appTextScale = s.appTextScale
                        )
                    }
                    .distinctUntilChanged()
            }
            val visualConfig by visualFlow.collectAsState(
                initial = settingsManager.settings.value.let { s ->
                    ThemeVisualConfig(
                        themeMode = s.themeMode,
                        accentColor = s.accentColor,
                        customAccentHex = s.customAccentHex,
                        customBgHex = s.customBgHex,
                        appFont = s.appFont,
                        appTextScale = s.appTextScale
                    )
                }
            )

            val themeMode = remember(visualConfig.themeMode) {
                AppThemeMode.fromKey(visualConfig.themeMode)
            }
            val presetAccent = remember(visualConfig.accentColor) {
                AppAccentColor.fromKey(visualConfig.accentColor)
            }

            // Custom Accent Color
            val resolvedAccent = remember(visualConfig.customAccentHex, presetAccent) {
                if (visualConfig.customAccentHex.isNotBlank()) {
                    parseHexColor(visualConfig.customAccentHex, presetAccent.color)
                } else {
                    presetAccent.color
                }
            }

            // Custom Background Color
            val resolvedBg = remember(visualConfig.customBgHex, themeMode) {
                if (visualConfig.customBgHex.isNotBlank()) {
                    parseHexColor(visualConfig.customBgHex, themeMode.bg)
                } else {
                    themeMode.bg
                }
            }

            val resolvedSurface = remember(resolvedBg, themeMode, visualConfig.customBgHex) {
                if (visualConfig.customBgHex.isNotBlank()) {
                    resolvedBg.copy(
                        red = (resolvedBg.red + 0.04f).coerceAtMost(1f),
                        green = (resolvedBg.green + 0.04f).coerceAtMost(1f),
                        blue = (resolvedBg.blue + 0.04f).coerceAtMost(1f)
                    )
                } else {
                    themeMode.surface
                }
            }

            val resolvedCard = remember(resolvedBg, themeMode, visualConfig.customBgHex) {
                if (visualConfig.customBgHex.isNotBlank()) {
                    resolvedBg.copy(
                        red = (resolvedBg.red + 0.08f).coerceAtMost(1f),
                        green = (resolvedBg.green + 0.08f).coerceAtMost(1f),
                        blue = (resolvedBg.blue + 0.08f).coerceAtMost(1f)
                    )
                } else {
                    themeMode.card
                }
            }

            val resolvedBorder = remember(resolvedBg, themeMode, visualConfig.customBgHex) {
                if (visualConfig.customBgHex.isNotBlank()) {
                    resolvedBg.copy(
                        red = (resolvedBg.red + 0.16f).coerceAtMost(1f),
                        green = (resolvedBg.green + 0.16f).coerceAtMost(1f),
                        blue = (resolvedBg.blue + 0.16f).coerceAtMost(1f)
                    )
                } else {
                    themeMode.border
                }
            }

            val appFont = remember(visualConfig.appFont) {
                AppFontFamily.fromKey(visualConfig.appFont)
            }
            val textScale = visualConfig.appTextScale

            val appThemeColors = remember(resolvedAccent, resolvedBg, resolvedSurface, resolvedCard, resolvedBorder) {
                AppThemeColors(
                    background = resolvedBg,
                    surface = resolvedSurface,
                    cardBackground = resolvedCard,
                    cardBorder = resolvedBorder,
                    accent = resolvedAccent,
                    accentDark = resolvedAccent.copy(
                        red = (resolvedAccent.red * 0.85f).coerceAtLeast(0f),
                        green = (resolvedAccent.green * 0.85f).coerceAtLeast(0f),
                        blue = (resolvedAccent.blue * 0.85f).coerceAtLeast(0f)
                    ),
                    accentContent = if (isColorLight(resolvedAccent)) Color(0xFF14100C) else Color.White,
                    textPrimary = Color(0xFFFFF8F0),
                    textSecondary = Color(0xFFA89989),
                    textTertiary = Color(0xFF7A6E60),
                    divider = resolvedBorder.copy(alpha = 0.6f),
                    switchInactive = resolvedCard.copy(alpha = 0.8f)
                )
            }

            val fontFamily = remember(appFont) { appFont.getFontFamily() }
            val typography = remember(fontFamily, textScale) {
                createAppTypography(fontFamily, textScale)
            }

            val dynamicColors = remember(appThemeColors) {
                darkColorScheme(
                    primary = appThemeColors.accent,
                    onPrimary = appThemeColors.accentContent,
                    primaryContainer = appThemeColors.cardBackground,
                    onPrimaryContainer = appThemeColors.accent,
                    secondary = appThemeColors.accentDark,
                    onSecondary = appThemeColors.accentContent,
                    background = appThemeColors.background,
                    onBackground = appThemeColors.textPrimary,
                    surface = appThemeColors.surface,
                    onSurface = appThemeColors.textPrimary,
                    surfaceVariant = appThemeColors.cardBackground,
                    onSurfaceVariant = appThemeColors.textSecondary
                )
            }

            CompositionLocalProvider(
                LocalAppTheme provides appThemeColors,
                LocalAppFontFamily provides fontFamily,
                LocalAppTextScale provides textScale
            ) {
                MaterialTheme(
                    colorScheme = dynamicColors,
                    typography = typography
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = appThemeColors.background
                    ) {
                        val firebaseReady = remember {
                            runCatching {
                                com.google.firebase.FirebaseApp.getApps(this@MainActivity).isNotEmpty()
                            }.getOrDefault(false)
                        }

                        if (!firebaseReady) {
                            key("local_offline_user") {
                                val ideViewModel: IDEViewModel = viewModel(key = "ide_local")
                                val consoleViewModel: ConsoleViewModel = viewModel(key = "console_local")
                                val buildLogViewModel: BuildLogViewModel = viewModel(key = "buildlog_local")
                                IDEHomeScreen(
                                    viewModel = ideViewModel,
                                    consoleViewModel = consoleViewModel,
                                    buildLogViewModel = buildLogViewModel,
                                    currentUserId = "local",
                                    currentUserEmail = "Local Offline Mode",
                                    onSignOut = {}
                                )
                            }
                        } else {
                            var currentUser by remember {
                                mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull())
                            }
                            val authScope = rememberCoroutineScope()

                            DisposableEffect(Unit) {
                                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                                    currentUser = firebaseAuth.currentUser
                                }
                                runCatching { Firebase.auth.addAuthStateListener(listener) }
                                onDispose {
                                    runCatching { Firebase.auth.removeAuthStateListener(listener) }
                                }
                            }

                            val user = currentUser
                            if (user == null) {
                                AuthScreen(
                                    onSignedIn = {
                                        currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                                    }
                                )
                            } else {
                                val uid = user.uid
                                val email = user.email ?: user.displayName ?: uid
                                key(uid) {
                                    val ideViewModel: IDEViewModel = viewModel(key = "ide_$uid")
                                    val consoleViewModel: ConsoleViewModel = viewModel(key = "console_$uid")
                                    val buildLogViewModel: BuildLogViewModel = viewModel(key = "buildlog_$uid")
                                    IDEHomeScreen(
                                        viewModel = ideViewModel,
                                        consoleViewModel = consoleViewModel,
                                        buildLogViewModel = buildLogViewModel,
                                        currentUserId = uid,
                                        currentUserEmail = email,
                                        onSignOut = {
                                            authScope.launch {
                                                GoogleAuthManager.signOut(this@MainActivity)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun isColorLight(color: Color): Boolean {
        // Luminance approximation: 0.299 R + 0.587 G + 0.114 B
        val luminance = 0.299 * color.red + 0.587 * color.green + 0.114 * color.blue
        return luminance > 0.55
    }
}

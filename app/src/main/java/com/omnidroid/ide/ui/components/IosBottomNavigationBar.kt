package com.omnidroid.ide.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.ui.theme.LocalAppTheme

enum class IosNavTab(
    val englishLabel: String,
    val arabicLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    PROJECTS("Projects", "المشاريع", Icons.Filled.Folder, Icons.Outlined.Folder),
    TEMPLATES("Templates", "القوالب", Icons.Filled.Layers, Icons.Outlined.Layers),
    GIT_CLONE("Git Clone", "استنساخ Git", Icons.Filled.CallSplit, Icons.Filled.CallSplit),
    IMPORT("Import", "استيراد", Icons.Filled.FileDownload, Icons.Outlined.FolderOpen),
    SETTINGS("Settings", "الإعدادات", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun IosBottomNavigationBar(
    currentTab: IosNavTab,
    onTabSelected: (IosNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalAppTheme.current
    val tabs = IosNavTab.entries
    val selectedIndex = tabs.indexOf(currentTab).coerceAtLeast(0)
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "floating_nav_indicator_index"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("ios_bottom_navigation_bar"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = theme.surface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, theme.cardBorder.copy(alpha = 0.9f)),
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .height(64.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            ) {
                val slotWidth = maxWidth / tabs.size
                val slotWidthPx = with(density) { slotWidth.toPx() }
                val indicatorBg = remember(theme.accent) { theme.accent.copy(alpha = 0.20f) }
                val indicatorBorder = remember(theme.accent) { theme.accent.copy(alpha = 0.35f) }

                // GPU-only sliding pill selection indicator (zero relayout per animation frame)
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            val dir = if (isRtl) -1f else 1f
                            translationX = dir * slotWidthPx * animatedIndex
                        }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(indicatorBg)
                        .border(1.dp, indicatorBorder, CircleShape)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        val isSelected = currentTab == tab
                        val itemColor by animateColorAsState(
                            targetValue = if (isSelected) theme.accent else theme.textTertiary,
                            animationSpec = tween(durationMillis = 130),
                            label = "nav_tab_color_${tab.name}"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.08f else 0.95f,
                            animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
                            label = "nav_tab_scale_${tab.name}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = true, color = theme.accent)
                                ) { onTabSelected(tab) }
                                .testTag("nav_tab_${tab.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.englishLabel,
                                    tint = itemColor,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = tab.englishLabel,
                                    color = itemColor,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

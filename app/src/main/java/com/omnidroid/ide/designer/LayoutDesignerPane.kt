package com.omnidroid.ide.designer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.ui.theme.IosColors

/**
 * Top-level bidirectional Visual XML Layout Designer container integrated inside the IDE editor area.
 */
@Composable
fun LayoutDesignerPane(
    file: IdeFile,
    projectName: String,
    projectFiles: List<IdeFile>,
    controller: LayoutDesignerController,
    onJumpToLineInCode: (Int) -> Unit,
    onOpenEmulator: () -> Unit,
    onCreateStringResource: (key: String, value: String) -> Unit,
    onCreateColorResource: (key: String, hex: String) -> Unit,
    codeContentSlot: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by controller.uiState.collectAsState()

    LaunchedEffect(file.id, file.content) {
        controller.bindFile(file.id, file.content, debounceMs = controller.getDefaultDebounceMs())
    }

    val resourceContext = remember(projectName, projectFiles) {
        LayoutResourceResolver.buildContext(projectName, projectFiles)
    }
    LaunchedEffect(resourceContext) {
        controller.updateResourceContext(resourceContext)
    }

    val selectedNode = remember(state.root, state.selectedNodeUid) {
        LayoutXmlEngine.findByUid(state.root, state.selectedNodeUid)
    }

    Column(modifier = modifier.fillMaxSize()) {
        DesignerModeToolbar(
            state = state,
            onModeSelected = { nextMode ->
                if (nextMode != DesignerMode.CODE) {
                    controller.forceReparse(file.content)
                }
                controller.setMode(nextMode)
            },
            onUndo = { controller.undo() },
            onRedo = { controller.redo() },
            onToggleBlueprint = { controller.toggleBlueprintMode() },
            onTogglePreviewTheme = { controller.togglePreviewDarkTheme() },
            onToggleOrientation = { controller.toggleOrientation() },
            onSelectDevice = { controller.setDeviceProfile(it) },
            onOpenEmulator = onOpenEmulator
        )

        // Safe XML syntax error banner (never discards previous valid preview)
        AnimatedVisibility(
            visible = state.mode != DesignerMode.CODE && state.parseError != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            state.parseError?.let { err ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        color = Color(0xFF3A1619),
                        border = BorderStroke(0.5.dp, Color(0xFFFF6B6B)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("designer_parse_error_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "خطأ نحوي في XML (سطر ${err.line})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFCDD2)
                                )
                                Text(
                                    text = err.message,
                                    fontSize = 10.sp,
                                    color = Color(0xFFFFEBEE).copy(alpha = 0.85f),
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = {
                                    controller.setMode(DesignerMode.CODE)
                                    onJumpToLineInCode(err.line)
                                },
                                modifier = Modifier.testTag("designer_error_jump_btn")
                            ) {
                                Text("عرض السطر", color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // Main Workspace: Code | Split | Design
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (state.mode) {
                DesignerMode.CODE -> {
                    codeContentSlot()
                }
                DesignerMode.SPLIT -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(0.52f)
                                .fillMaxWidth()
                        ) {
                            LayoutDesignerCanvas(
                                state = state,
                                onSelectNode = { controller.selectNode(it) },
                                onCreateStarter = { controller.createStarterLayout(it) },
                                onZoomChange = { controller.setZoom(it) },
                                onZoomIn = { controller.zoomIn() },
                                onZoomOut = { controller.zoomOut() },
                                onZoomReset = { controller.resetZoom() }
                            )
                        }
                        HorizontalDivider(color = IosColors.CardBorder, thickness = 1.5.dp)
                        Box(
                            modifier = Modifier
                                .weight(0.48f)
                                .fillMaxWidth()
                        ) {
                            codeContentSlot()
                        }
                    }
                }
                DesignerMode.DESIGN -> {
                    LayoutDesignerCanvas(
                        state = state,
                        onSelectNode = { controller.selectNode(it) },
                        onCreateStarter = { controller.createStarterLayout(it) },
                        onZoomChange = { controller.setZoom(it) },
                        onZoomIn = { controller.zoomIn() },
                        onZoomOut = { controller.zoomOut() },
                        onZoomReset = { controller.resetZoom() }
                    )
                }
            }
        }

        // Expandable Tool Sheet (Palette / Tree / Attributes)
        AnimatedVisibility(
            visible = state.mode != DesignerMode.CODE && state.activeToolTab != null,
            enter = expandVertically(animationSpec = spring(stiffness = 420f)) + fadeIn(),
            exit = shrinkVertically(animationSpec = spring(stiffness = 420f)) + fadeOut()
        ) {
            when (state.activeToolTab) {
                DesignerToolTab.PALETTE -> DesignerPaletteSheet(
                    onAddWidget = { controller.addWidget(it) },
                    onClose = { controller.setToolTab(null) }
                )
                DesignerToolTab.TREE -> DesignerComponentTreeSheet(
                    root = state.root,
                    selectedUid = state.selectedNodeUid,
                    onSelect = { controller.selectNode(it) },
                    onMoveUp = { controller.moveSelected(-1) },
                    onMoveDown = { controller.moveSelected(1) },
                    onDuplicate = { controller.duplicateSelected() },
                    onDelete = { controller.deleteSelected() },
                    onClose = { controller.setToolTab(null) }
                )
                DesignerToolTab.ATTRIBUTES -> DesignerAttributesSheet(
                    node = selectedNode,
                    resCtx = state.resourceContext,
                    onUpdateAttr = { key, value, pushUndo -> controller.updateAttribute(key, value, pushUndo) },
                    onSnapshotBatch = { controller.snapshotForBatchEdit() },
                    onCreateStringResource = onCreateStringResource,
                    onCreateColorResource = onCreateColorResource,
                    onClose = { controller.setToolTab(null) }
                )
                null -> Unit
            }
        }

        // Bottom Tool Dock (Palette | Tree | Attributes) in Design & Split modes
        if (state.mode != DesignerMode.CODE) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Surface(
                    color = IosColors.Surface,
                    border = BorderStroke(0.5.dp, IosColors.Divider),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("designer_bottom_dock")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DesignerToolTab.entries.forEach { tab ->
                            val isActive = state.activeToolTab == tab
                            val icon = when (tab) {
                                DesignerToolTab.PALETTE -> Icons.Default.AddBox
                                DesignerToolTab.TREE -> Icons.Default.AccountTree
                                DesignerToolTab.ATTRIBUTES -> Icons.Default.Tune
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isActive) IosColors.Peach.copy(alpha = 0.16f) else Color.Transparent)
                                    .clickable { controller.setToolTab(tab) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("designer_tab_${tab.name.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = tab.labelAr,
                                    tint = if (isActive) IosColors.Peach else IosColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = tab.labelAr,
                                    fontSize = 12.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isActive) IosColors.Peach else IosColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

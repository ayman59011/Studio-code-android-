package com.omnidroid.ide.designer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.ui.theme.IosColors

private val BlueprintBackground = Color(0xFF0A2447)
private val BlueprintStroke = Color(0xFF66B2FF)
private val BlueprintText = Color(0xFFD6EAFF)

@Composable
fun LayoutDesignerCanvas(
    state: LayoutDesignerUiState,
    onSelectNode: (String) -> Unit,
    onCreateStarter: (String) -> Unit,
    onZoomChange: (Float) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gridColor = if (state.isBlueprintMode) {
        BlueprintStroke.copy(alpha = 0.14f)
    } else {
        IosColors.TextTertiary.copy(alpha = 0.18f)
    }
    val canvasBg = if (state.isBlueprintMode) BlueprintBackground else IosColors.Background
    val selectionColor = if (state.isBlueprintMode) Color(0xFFFFD54F) else IosColors.Peach
    val animZoom by animateFloatAsState(
        targetValue = state.zoomScale,
        animationSpec = spring(stiffness = 500f),
        label = "designerZoom"
    )

    val deviceWidthDp = if (state.isLandscape) state.deviceProfile.heightDp else state.deviceProfile.widthDp
    val deviceHeightDp = if (state.isLandscape) state.deviceProfile.widthDp else state.deviceProfile.heightDp
    val aspect = deviceWidthDp.toFloat() / deviceHeightDp.toFloat()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg)
            .drawBehind {
                val step = 20.dp.toPx()
                var x = step
                while (x < size.width) {
                    var y = step
                    while (y < size.height) {
                        drawCircle(color = gridColor, radius = 1.2.dp.toPx(), center = Offset(x, y))
                        y += step
                    }
                    x += step
                }
            }
            .pointerInput(state.zoomScale) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) {
                        onZoomChange(state.zoomScale * zoom)
                    }
                }
            }
            .testTag("layout_designer_canvas")
    ) {
        val availW = (maxWidth - 28.dp).coerceAtLeast(180.dp)
        val availH = (maxHeight - 56.dp).coerceAtLeast(180.dp)
        val fitScale = minOf(
            availW / deviceWidthDp.dp,
            availH / deviceHeightDp.dp,
            1.0f
        )
        val frameW = (deviceWidthDp * fitScale).dp.coerceAtLeast(210.dp)
        val frameH = (frameW / aspect).coerceAtMost(availH * 1.15f)

        val vScroll = rememberScrollState()
        val hScroll = rememberScrollState()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(hScroll)
                .verticalScroll(vScroll)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            if (state.isEmptyLayout || state.root == null) {
                EmptyLayoutStarterCard(
                    onCreateStarter = onCreateStarter
                )
            } else {
                // Device Frame
                val frameBg = if (state.isBlueprintMode) {
                    Color(0xFF0E2F5A)
                } else if (state.isPreviewDarkTheme) {
                    Color(0xFF121216)
                } else {
                    Color(0xFFFAFAFC)
                }
                val frameBorder = if (state.isBlueprintMode) {
                    BlueprintStroke.copy(alpha = 0.7f)
                } else {
                    IosColors.CardBorder
                }

                Surface(
                    shape = RoundedCornerShape(state.deviceProfile.cornerRadius),
                    color = frameBg,
                    border = BorderStroke(if (state.isBlueprintMode) 1.5.dp else 4.dp, frameBorder),
                    shadowElevation = if (state.isBlueprintMode) 0.dp else 10.dp,
                    modifier = Modifier
                        .width(frameW)
                        .heightIn(min = frameH)
                        .graphicsLayer {
                            scaleX = animZoom
                            scaleY = animZoom
                        }
                        .testTag("designer_device_frame")
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Simulated Android Status Bar
                        SimulatedStatusBar(
                            appName = state.resourceContext.appName,
                            deviceName = state.deviceProfile.displayName,
                            isDark = state.isPreviewDarkTheme || state.isBlueprintMode,
                            isBlueprint = state.isBlueprintMode
                        )

                        // Layout Root Preview Content
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = (frameH - 42.dp).coerceAtLeast(180.dp))
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                RenderPreviewNode(
                                    node = state.root,
                                    selectedUid = state.selectedNodeUid,
                                    resCtx = state.resourceContext,
                                    isDark = state.isPreviewDarkTheme,
                                    isBlueprint = state.isBlueprintMode,
                                    selectionColor = selectionColor,
                                    onSelectNode = onSelectNode,
                                    isRoot = true
                                )
                            }
                        }

                        // Gesture Pill
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(72.dp)
                                    .height(3.5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.isPreviewDarkTheme || state.isBlueprintMode) {
                                            Color.White.copy(alpha = 0.25f)
                                        } else {
                                            Color.Black.copy(alpha = 0.2f)
                                        }
                                    )
                            )
                        }
                    }
                }
            }
        }

        // Top-Start device dimension pill
        Surface(
            shape = CircleShape,
            color = IosColors.CardBackground.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, IosColors.CardBorder),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Text(
                text = "${state.deviceProfile.displayName} • ${deviceWidthDp}×${deviceHeightDp}dp" +
                    if (state.isBlueprintMode) " • Blueprint" else "",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = if (state.isBlueprintMode) BlueprintText else IosColors.TextSecondary,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        // Bottom-End Zoom Pill with 48.dp touch targets
        if (state.root != null) {
            Surface(
                shape = CircleShape,
                color = IosColors.CardBackground.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, IosColors.CardBorder),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onZoomOut,
                        modifier = Modifier.testTag("designer_zoom_out_btn")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "تصغير", tint = IosColors.TextPrimary, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = "${(state.zoomScale * 100).toInt()}%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = IosColors.TextPrimary,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onZoomReset)
                            .padding(horizontal = 4.dp)
                    )
                    IconButton(
                        onClick = onZoomIn,
                        modifier = Modifier.testTag("designer_zoom_in_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "تكبير", tint = IosColors.TextPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SimulatedStatusBar(
    appName: String,
    deviceName: String,
    isDark: Boolean,
    isBlueprint: Boolean
) {
    val fg = if (isBlueprint) BlueprintText else if (isDark) Color.White.copy(alpha = 0.78f) else Color(0xFF1F1F24)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "9:41",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            fontFamily = FontFamily.Monospace
        )
        Box(
            modifier = Modifier
                .width(10.dp)
                .height(10.dp)
                .clip(CircleShape)
                .background(if (isBlueprint) BlueprintStroke.copy(alpha = 0.4f) else Color.Black.copy(alpha = 0.65f))
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = appName.take(10),
                fontSize = 9.sp,
                color = fg.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(Icons.Default.Wifi, contentDescription = null, tint = fg, modifier = Modifier.size(11.dp))
            Icon(Icons.Default.BatteryFull, contentDescription = null, tint = fg, modifier = Modifier.size(11.dp))
        }
    }
    HorizontalDivider(
        color = if (isBlueprint) BlueprintStroke.copy(alpha = 0.25f) else Color.Gray.copy(alpha = 0.14f),
        thickness = 0.5.dp
    )
}

@Composable
private fun EmptyLayoutStarterCard(
    onCreateStarter: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = IosColors.CardBackground,
        border = BorderStroke(1.dp, IosColors.CardBorder),
        modifier = Modifier
            .widthIn(max = 320.dp)
            .padding(16.dp)
            .testTag("designer_empty_state")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.DashboardCustomize,
                contentDescription = null,
                tint = IosColors.Peach,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = "ملف التخطيط فارغ",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = IosColors.TextPrimary
            )
            Text(
                text = "اختر حاوية جذر لبدء تصميم الواجهة فوراً وتوليد كود XML منسّق.",
                fontSize = 12.sp,
                color = IosColors.TextSecondary,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = { onCreateStarter("LinearLayout") },
                colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("starter_linear_btn")
            ) {
                Text("إنشاء LinearLayout", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onCreateStarter("androidx.constraintlayout.widget.ConstraintLayout") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("starter_constraint_btn")
            ) {
                Text("إنشاء ConstraintLayout", color = IosColors.TextPrimary)
            }
        }
    }
}

@Composable
private fun RenderPreviewNode(
    node: LayoutNode,
    selectedUid: String?,
    resCtx: LayoutResourceContext,
    isDark: Boolean,
    isBlueprint: Boolean,
    selectionColor: Color,
    onSelectNode: (String) -> Unit,
    isRoot: Boolean = false
) {
    val visibility = node.attributes["android:visibility"]?.lowercase()
    if (visibility == "gone" && !isBlueprint && node.uid != selectedUid) {
        return
    }

    val isSelected = node.uid == selectedUid
    val widthAttr = node.attributes["android:layout_width"] ?: "wrap_content"
    val heightAttr = node.attributes["android:layout_height"] ?: "wrap_content"

    val padAll = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:padding"], resCtx, 0f)
    val padH = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:paddingHorizontal"], resCtx, padAll)
    val padV = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:paddingVertical"], resCtx, padAll)
    val padStart = LayoutResourceResolver.resolveDimensionDp(
        node.attributes["android:paddingStart"] ?: node.attributes["android:paddingLeft"],
        resCtx,
        padH
    )
    val padEnd = LayoutResourceResolver.resolveDimensionDp(
        node.attributes["android:paddingEnd"] ?: node.attributes["android:paddingRight"],
        resCtx,
        padH
    )
    val padTop = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:paddingTop"], resCtx, padV)
    val padBottom = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:paddingBottom"], resCtx, padV)

    val marAll = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:layout_margin"], resCtx, 0f)
    val marTop = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:layout_marginTop"], resCtx, marAll)
    val marBottom = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:layout_marginBottom"], resCtx, marAll)
    val marStart = LayoutResourceResolver.resolveDimensionDp(
        node.attributes["android:layout_marginStart"] ?: node.attributes["android:layout_marginLeft"],
        resCtx,
        marAll
    )
    val marEnd = LayoutResourceResolver.resolveDimensionDp(
        node.attributes["android:layout_marginEnd"] ?: node.attributes["android:layout_marginRight"],
        resCtx,
        marAll
    )

    val defaultFg = if (isBlueprint) BlueprintText else if (isDark) Color(0xFFF3F4F6) else Color(0xFF18181B)
    val subtleFg = if (isBlueprint) BlueprintText.copy(alpha = 0.7f) else if (isDark) Color(0xFFA1A1AA) else Color(0xFF6B7280)
    val rawBg = node.attributes["android:background"] ?: node.attributes["app:cardBackgroundColor"]
    val resolvedBg = if (isBlueprint) Color.Transparent else LayoutResourceResolver.resolveColor(rawBg, resCtx, Color.Transparent)

    var sizeMod = Modifier
        .padding(start = marStart.dp, top = marTop.dp, end = marEnd.dp, bottom = marBottom.dp)
        .let { m ->
            when {
                widthAttr == "match_parent" || widthAttr == "fill_parent" || isRoot -> m.fillMaxWidth()
                widthAttr == "wrap_content" -> m.wrapContentWidth()
                else -> {
                    val w = LayoutResourceResolver.resolveDimensionDp(widthAttr, resCtx, -1f)
                    if (w > 0f) m.width(w.coerceAtMost(360f).dp) else m
                }
            }
        }
        .let { m ->
            when {
                isRoot -> m.fillMaxWidth()
                heightAttr == "match_parent" || heightAttr == "fill_parent" -> m.heightIn(min = 120.dp)
                heightAttr == "wrap_content" -> m.wrapContentHeight()
                else -> {
                    val h = LayoutResourceResolver.resolveDimensionDp(heightAttr, resCtx, -1f)
                    if (h > 0f) m.height(h.coerceAtMost(480f).dp) else m
                }
            }
        }

    val wireframeAlpha = if (visibility == "invisible" || visibility == "gone") 0.35f else 1f
    val borderColor = when {
        isSelected -> selectionColor
        isBlueprint -> BlueprintStroke.copy(alpha = if (node.isContainer) 0.55f else 0.75f)
        else -> Color.Transparent
    }

    sizeMod = sizeMod
        .graphicsLayer { alpha = wireframeAlpha }
        .then(
            if (isBlueprint && !isSelected) {
                Modifier.drawBehind {
                    drawRect(
                        color = borderColor,
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                        )
                    )
                }
            } else if (isSelected) {
                Modifier.border(1.8.dp, selectionColor, RoundedCornerShape(4.dp))
            } else {
                Modifier
            }
        )
        .background(resolvedBg)
        .clickable { onSelectNode(node.uid) }
        .padding(start = padStart.dp, top = padTop.dp, end = padEnd.dp, bottom = padBottom.dp)

    val simple = node.simpleName
    Box(modifier = sizeMod.testTag("preview_node_${node.cleanId.ifBlank { simple }}")) {
        when {
            simple == "LinearLayout" || simple == "RadioGroup" -> {
                val isHorizontal = node.attributes["android:orientation"]?.equals("horizontal", ignoreCase = true) == true
                val gravity = node.attributes["android:gravity"].orEmpty().lowercase()
                if (isHorizontal) {
                    Row(
                        verticalAlignment = when {
                            gravity.contains("bottom") -> Alignment.Bottom
                            gravity.contains("center") -> Alignment.CenterVertically
                            else -> Alignment.Top
                        },
                        horizontalArrangement = when {
                            gravity.contains("center_horizontal") || gravity == "center" -> Arrangement.Center
                            gravity.contains("end") || gravity.contains("right") -> Arrangement.End
                            else -> Arrangement.Start
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (node.children.isEmpty()) EmptyContainerHint(simple, isBlueprint)
                        node.children.forEach { child ->
                            RenderPreviewNode(child, selectedUid, resCtx, isDark, isBlueprint, selectionColor, onSelectNode)
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = when {
                            gravity.contains("center_horizontal") || gravity == "center" -> Alignment.CenterHorizontally
                            gravity.contains("end") || gravity.contains("right") -> Alignment.End
                            else -> Alignment.Start
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (node.children.isEmpty()) EmptyContainerHint(simple, isBlueprint)
                        node.children.forEach { child ->
                            RenderPreviewNode(child, selectedUid, resCtx, isDark, isBlueprint, selectionColor, onSelectNode)
                        }
                    }
                }
            }

            simple.contains("ScrollView") -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (node.children.isEmpty()) EmptyContainerHint(simple, isBlueprint)
                    node.children.forEach { child ->
                        RenderPreviewNode(child, selectedUid, resCtx, isDark, isBlueprint, selectionColor, onSelectNode)
                    }
                }
            }

            simple == "CardView" || simple == "MaterialCardView" -> {
                val corner = LayoutResourceResolver.resolveDimensionDp(node.attributes["app:cardCornerRadius"], resCtx, 12f)
                Surface(
                    shape = RoundedCornerShape(corner.dp),
                    color = if (isBlueprint) Color.Transparent else if (resolvedBg != Color.Transparent) resolvedBg else if (isDark) Color(0xFF1F222A) else Color.White,
                    border = if (isBlueprint) BorderStroke(1.dp, BlueprintStroke) else null,
                    shadowElevation = if (isBlueprint) 0.dp else 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(4.dp)) {
                        if (node.children.isEmpty()) EmptyContainerHint(simple, isBlueprint)
                        node.children.forEach { child ->
                            RenderPreviewNode(child, selectedUid, resCtx, isDark, isBlueprint, selectionColor, onSelectNode)
                        }
                    }
                }
            }

            simple == "FrameLayout" || simple == "RelativeLayout" || simple == "ConstraintLayout" || simple == "CoordinatorLayout" -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (node.children.isEmpty()) EmptyContainerHint(simple, isBlueprint)
                    node.children.forEach { child ->
                        val layoutGravity = child.attributes["android:layout_gravity"].orEmpty().lowercase()
                        val centered = child.attributes["android:layout_centerInParent"] == "true" ||
                            child.attributes["android:layout_centerHorizontal"] == "true" ||
                            (child.attributes["app:layout_constraintStart_toStartOf"] == "parent" &&
                                child.attributes["app:layout_constraintEnd_toEndOf"] == "parent")
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = when {
                                centered || layoutGravity.contains("center") -> Alignment.Center
                                layoutGravity.contains("end") || layoutGravity.contains("right") -> Alignment.CenterEnd
                                else -> Alignment.CenterStart
                            }
                        ) {
                            RenderPreviewNode(child, selectedUid, resCtx, isDark, isBlueprint, selectionColor, onSelectNode)
                        }
                    }
                }
            }

            simple == "TextView" -> {
                val text = LayoutResourceResolver.resolveString(
                    node.attributes["android:text"] ?: node.attributes["tools:text"],
                    resCtx
                ).ifEmpty { "TextView" }
                val textColor = if (isBlueprint) BlueprintText else LayoutResourceResolver.resolveColor(node.attributes["android:textColor"], resCtx, defaultFg)
                val sizeSp = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:textSize"], resCtx, 14f).coerceIn(9f, 38f)
                val isBold = node.attributes["android:textStyle"]?.contains("bold", ignoreCase = true) == true
                val align = node.attributes["android:gravity"].orEmpty().lowercase()
                Text(
                    text = text,
                    color = textColor,
                    fontSize = sizeSp.sp,
                    fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                    textAlign = when {
                        align.contains("center") -> TextAlign.Center
                        align.contains("end") || align.contains("right") -> TextAlign.End
                        else -> TextAlign.Start
                    }
                )
            }

            simple == "Button" || simple == "MaterialButton" -> {
                val text = LayoutResourceResolver.resolveString(node.attributes["android:text"], resCtx).ifEmpty { "Button" }
                val btnBg = if (isBlueprint) Color.Transparent else LayoutResourceResolver.resolveColor(
                    node.attributes["android:backgroundTint"] ?: node.attributes["android:background"],
                    resCtx,
                    IosColors.Peach
                )
                val btnFg = if (isBlueprint) BlueprintText else LayoutResourceResolver.resolveColor(
                    node.attributes["android:textColor"],
                    resCtx,
                    IosColors.AccentContent
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = btnBg,
                    border = if (isBlueprint) BorderStroke(1.dp, BlueprintStroke) else null
                ) {
                    Text(
                        text = text,
                        color = btnFg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            simple == "EditText" || simple == "TextInputEditText" -> {
                val display = LayoutResourceResolver.resolveString(node.attributes["android:text"], resCtx)
                val hint = LayoutResourceResolver.resolveString(node.attributes["android:hint"], resCtx).ifEmpty { "Input..." }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isBlueprint) Color.Transparent else if (isDark) Color(0xFF1E2028) else Color.White,
                    border = BorderStroke(1.dp, if (isBlueprint) BlueprintStroke else Color.Gray.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = display.ifEmpty { hint },
                        color = if (display.isNotEmpty()) defaultFg else subtleFg,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            simple == "CheckBox" -> {
                val text = LayoutResourceResolver.resolveString(node.attributes["android:text"], resCtx).ifEmpty { "CheckBox" }
                val checked = node.attributes["android:checked"]?.equals("true", ignoreCase = true) == true
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (checked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = null,
                        tint = if (isBlueprint) BlueprintStroke else if (checked) IosColors.Peach else subtleFg,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(text = text, color = defaultFg, fontSize = 13.sp)
                }
            }

            simple == "Switch" || simple == "SwitchCompat" || simple == "MaterialSwitch" -> {
                val text = LayoutResourceResolver.resolveString(node.attributes["android:text"], resCtx).ifEmpty { "Switch" }
                val checked = node.attributes["android:checked"]?.equals("true", ignoreCase = true) == true
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = text, color = defaultFg, fontSize = 13.sp)
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(20.dp)
                            .clip(CircleShape)
                            .background(
                                if (isBlueprint) BlueprintStroke.copy(alpha = 0.25f)
                                else if (checked) IosColors.Peach
                                else Color.Gray.copy(alpha = 0.4f)
                            )
                            .padding(2.dp),
                        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }
            }

            simple == "ImageView" -> {
                val srcLabel = node.attributes["android:src"] ?: node.attributes["app:srcCompat"] ?: "@drawable"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isBlueprint) BlueprintStroke.copy(alpha = 0.1f) else Color.Gray.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, if (isBlueprint) BlueprintStroke else Color.Gray.copy(alpha = 0.35f)),
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = if (isBlueprint) BlueprintStroke else subtleFg,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = srcLabel.substringAfterLast('/').take(10),
                            fontSize = 8.sp,
                            color = subtleFg,
                            maxLines = 1
                        )
                    }
                }
            }

            simple == "ProgressBar" -> {
                CircularProgressIndicator(
                    color = if (isBlueprint) BlueprintStroke else IosColors.Peach,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(28.dp)
                )
            }

            simple == "View" -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 2.dp)
                        .background(
                            if (resolvedBg != Color.Transparent) resolvedBg
                            else if (isBlueprint) BlueprintStroke.copy(alpha = 0.5f)
                            else Color.Gray.copy(alpha = 0.35f)
                        )
                )
            }

            else -> {
                // Fallback placeholder for custom / third-party views
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isBlueprint) BlueprintStroke.copy(alpha = 0.12f) else Color.Gray.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, if (isBlueprint) BlueprintStroke else Color.Gray.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "<$simple>",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = defaultFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Selection badge showing tag and clean id
        if (isSelected) {
            Surface(
                shape = RoundedCornerShape(bottomEnd = 6.dp),
                color = selectionColor,
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Text(
                    text = if (node.cleanId.isNotBlank()) "$simple #${node.cleanId}" else simple,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = IosColors.AccentContent,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyContainerHint(name: String, isBlueprint: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$name (فارغ — أضف عنصراً)",
            fontSize = 10.sp,
            color = if (isBlueprint) BlueprintText.copy(alpha = 0.65f) else Color.Gray.copy(alpha = 0.7f),
            fontFamily = FontFamily.Monospace
        )
    }
}

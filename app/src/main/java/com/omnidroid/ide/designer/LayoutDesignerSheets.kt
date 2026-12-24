package com.omnidroid.ide.designer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.Redo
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
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.parseHexColor

/**
 * Compact top bar rendered above Android layout XML files to switch between Code, Split, and Design.
 */
@Composable
fun DesignerModeToolbar(
    state: LayoutDesignerUiState,
    onModeSelected: (DesignerMode) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleBlueprint: () -> Unit,
    onTogglePreviewTheme: () -> Unit,
    onToggleOrientation: () -> Unit,
    onSelectDevice: (DesignerDeviceProfile) -> Unit,
    onOpenEmulator: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDeviceMenu by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(
            color = IosColors.Surface,
            border = BorderStroke(0.5.dp, IosColors.Divider),
            modifier = modifier
                .fillMaxWidth()
                .testTag("designer_mode_toolbar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Segmented Code | Split | Design Switcher
                Surface(
                    shape = CircleShape,
                    color = IosColors.Background,
                    border = BorderStroke(1.dp, IosColors.CardBorder)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DesignerMode.entries.forEach { mode ->
                            val isSelected = state.mode == mode
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(if (isSelected) IosColors.Peach else Color.Transparent)
                                    .clickable { onModeSelected(mode) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("designer_mode_${mode.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.labelAr,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) IosColors.AccentContent else IosColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (state.mode != DesignerMode.CODE) {
                    IconButton(
                        onClick = onUndo,
                        enabled = state.canUndo,
                        modifier = Modifier.testTag("designer_undo_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "تراجع",
                            tint = if (state.canUndo) IosColors.TextPrimary else IosColors.TextTertiary.copy(alpha = 0.4f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onRedo,
                        enabled = state.canRedo,
                        modifier = Modifier.testTag("designer_redo_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "إعادة",
                            tint = if (state.canRedo) IosColors.TextPrimary else IosColors.TextTertiary.copy(alpha = 0.4f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleBlueprint,
                        modifier = Modifier.testTag("designer_blueprint_btn")
                    ) {
                        Icon(
                            Icons.Default.GridOn,
                            contentDescription = "وضع المخطط الهيكلي",
                            tint = if (state.isBlueprintMode) Color(0xFF66B2FF) else IosColors.TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onTogglePreviewTheme,
                        modifier = Modifier.testTag("designer_theme_toggle_btn")
                    ) {
                        Icon(
                            if (state.isPreviewDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = "تبديل ثيم المعاينة",
                            tint = if (state.isPreviewDarkTheme) IosColors.Peach else IosColors.TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleOrientation,
                        modifier = Modifier.testTag("designer_orientation_btn")
                    ) {
                        Icon(
                            Icons.Default.ScreenRotation,
                            contentDescription = "تدوير الشاشة",
                            tint = if (state.isLandscape) IosColors.Peach else IosColors.TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showDeviceMenu = true },
                            modifier = Modifier.testTag("designer_device_menu_btn")
                        ) {
                            Icon(
                                if (state.deviceProfile.isTablet) Icons.Default.Tablet else Icons.Default.PhoneAndroid,
                                contentDescription = "اختيار مقاس الجهاز",
                                tint = IosColors.TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showDeviceMenu,
                            onDismissRequest = { showDeviceMenu = false }
                        ) {
                            DesignerDeviceProfile.entries.forEach { profile ->
                                DropdownMenuItem(
                                    text = { Text("${profile.displayName} (${profile.widthDp}×${profile.heightDp})") },
                                    leadingIcon = {
                                        Icon(
                                            if (profile == state.deviceProfile) Icons.Default.Check else Icons.Default.PhoneAndroid,
                                            contentDescription = null,
                                            tint = if (profile == state.deviceProfile) IosColors.Peach else IosColors.TextSecondary
                                        )
                                    },
                                    onClick = {
                                        onSelectDevice(profile)
                                        showDeviceMenu = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenEmulator,
                        modifier = Modifier.testTag("designer_open_emulator_btn")
                    ) {
                        Icon(
                            Icons.Default.PlayCircleOutline,
                            contentDescription = "فتح في المحاكي",
                            tint = IosColors.Peach,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Widget Palette sheet grouped by category.
 */
@Composable
fun DesignerPaletteSheet(
    onAddWidget: (WidgetCatalogItem) -> Unit,
    onClose: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf(PaletteCategory.LAYOUTS) }
    val filtered = remember(selectedCategory) {
        DesignerWidgetCatalog.items.filter { it.category == selectedCategory }
    }

    SheetShell(title = "إضافة عنصر", onClose = onClose, testTag = "designer_palette_sheet") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PaletteCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.labelAr, fontSize = 11.sp, maxLines = 1) }
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filtered) { item ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = IosColors.Background,
                    border = BorderStroke(1.dp, IosColors.CardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAddWidget(item) }
                        .testTag("palette_add_${item.displayName.lowercase().replace(" ", "_")}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (item.isContainer) Icons.Default.ViewQuilt else Icons.Default.Widgets,
                                contentDescription = null,
                                tint = IosColors.Peach,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(item.displayName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IosColors.TextPrimary, fontFamily = FontFamily.Monospace)
                                Text(item.shortLabelAr, fontSize = 11.sp, color = IosColors.TextSecondary)
                            }
                        }
                        Icon(Icons.Default.AddCircleOutline, contentDescription = "إضافة", tint = IosColors.Peach, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

/**
 * Hierarchical Component Tree sheet with reorder, duplicate, and safe delete actions.
 */
@Composable
fun DesignerComponentTreeSheet(
    root: LayoutNode?,
    selectedUid: String?,
    onSelect: (String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    val flatItems = remember(root) {
        val list = mutableListOf<Pair<LayoutNode, Int>>()
        fun walk(node: LayoutNode, depth: Int) {
            list.add(node to depth)
            node.children.forEach { walk(it, depth + 1) }
        }
        if (root != null) walk(root, 0)
        list
    }
    val isRootSelected = root != null && selectedUid == root.uid

    SheetShell(title = "شجرة العناصر", onClose = onClose, testTag = "designer_tree_sheet") {
        // Quick Action Row for selected node
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onMoveUp, enabled = !isRootSelected && selectedUid != null, modifier = Modifier.testTag("tree_move_up_btn")) {
                Icon(Icons.Default.ArrowUpward, contentDescription = "تحريك لأعلى", tint = if (!isRootSelected) IosColors.TextPrimary else IosColors.TextTertiary)
            }
            IconButton(onClick = onMoveDown, enabled = !isRootSelected && selectedUid != null, modifier = Modifier.testTag("tree_move_down_btn")) {
                Icon(Icons.Default.ArrowDownward, contentDescription = "تحريك لأسفل", tint = if (!isRootSelected) IosColors.TextPrimary else IosColors.TextTertiary)
            }
            IconButton(onClick = onDuplicate, enabled = !isRootSelected && selectedUid != null, modifier = Modifier.testTag("tree_duplicate_btn")) {
                Icon(Icons.Default.ContentCopy, contentDescription = "تكرار", tint = if (!isRootSelected) IosColors.TextPrimary else IosColors.TextTertiary)
            }
            IconButton(onClick = onDelete, enabled = !isRootSelected && selectedUid != null, modifier = Modifier.testTag("tree_delete_btn")) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "حذف", tint = if (!isRootSelected) Color(0xFFFF6B6B) else IosColors.TextTertiary)
            }
        }
        HorizontalDivider(color = IosColors.Divider, thickness = 0.5.dp)
        Spacer(modifier = Modifier.height(4.dp))

        if (flatItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("لا توجد عناصر بعد", color = IosColors.TextSecondary, fontSize = 12.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                items(flatItems, key = { it.first.uid }) { (node, depth) ->
                    val isSelected = node.uid == selectedUid
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) IosColors.Peach.copy(alpha = 0.16f) else Color.Transparent,
                        border = if (isSelected) BorderStroke(1.dp, IosColors.Peach.copy(alpha = 0.7f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(node.uid) }
                            .testTag("tree_item_${node.cleanId.ifBlank { node.simpleName }}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (10 + depth * 16).dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (node.isContainer) Icons.Default.FolderOpen else Icons.Default.CropSquare,
                                contentDescription = null,
                                tint = if (isSelected) IosColors.Peach else IosColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = node.simpleName,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = IosColors.TextPrimary,
                                fontFamily = FontFamily.Monospace
                            )
                            if (node.cleanId.isNotBlank()) {
                                Text(
                                    text = "#${node.cleanId}",
                                    fontSize = 11.sp,
                                    color = IosColors.Peach,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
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

/**
 * Attributes Inspector sheet with inline `@string/` & `@color/` resource pickers and quick resource creation.
 */
@Composable
fun DesignerAttributesSheet(
    node: LayoutNode?,
    resCtx: LayoutResourceContext,
    onUpdateAttr: (key: String, value: String?, pushUndo: Boolean) -> Unit,
    onSnapshotBatch: () -> Unit,
    onCreateStringResource: (key: String, value: String) -> Unit,
    onCreateColorResource: (key: String, hex: String) -> Unit,
    onClose: () -> Unit
) {
    var showStringPicker by remember { mutableStateOf(false) }
    var showColorPickerForKey by remember { mutableStateOf<String?>(null) }

    SheetShell(
        title = if (node != null) "خصائص ${node.simpleName}" else "الخصائص",
        onClose = onClose,
        testTag = "designer_attributes_sheet"
    ) {
        if (node == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("اختر عنصراً من المعاينة لتعديل خصائصه", color = IosColors.TextSecondary, fontSize = 12.sp)
            }
            return@SheetShell
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Identity (android:id)
            AttrTextField(
                label = "المعرّف (android:id)",
                value = node.cleanId,
                onValueChange = { raw ->
                    val cleaned = raw.trim().replace(" ", "_")
                    onUpdateAttr("android:id", if (cleaned.isEmpty()) null else "@+id/$cleaned", true)
                },
                testTag = "attr_id_input"
            )

            // Size presets
            SizeSelectorRow(
                label = "العرض (layout_width)",
                value = node.attributes["android:layout_width"] ?: "wrap_content",
                onSelect = { onUpdateAttr("android:layout_width", it, true) }
            )
            SizeSelectorRow(
                label = "الارتفاع (layout_height)",
                value = node.attributes["android:layout_height"] ?: "wrap_content",
                onSelect = { onUpdateAttr("android:layout_height", it, true) }
            )

            // Text & Hint (for Text/Button/Input widgets)
            val simple = node.simpleName
            if (simple in setOf("TextView", "Button", "MaterialButton", "EditText", "CheckBox", "Switch")) {
                AttrTextField(
                    label = "النص (android:text)",
                    value = node.attributes["android:text"].orEmpty(),
                    onValueChange = { onUpdateAttr("android:text", it.ifEmpty { null }, true) },
                    trailingIcon = Icons.Default.FormatQuote,
                    onTrailingClick = { showStringPicker = true },
                    testTag = "attr_text_input"
                )
            }
            if (simple == "EditText") {
                AttrTextField(
                    label = "النص الإرشادي (android:hint)",
                    value = node.attributes["android:hint"].orEmpty(),
                    onValueChange = { onUpdateAttr("android:hint", it.ifEmpty { null }, true) },
                    testTag = "attr_hint_input"
                )
            }

            // Colors
            ColorAttrRow(
                label = "لون الخلفية (background)",
                value = node.attributes["android:background"].orEmpty(),
                resCtx = resCtx,
                onPickClick = { showColorPickerForKey = "android:background" },
                onClear = { onUpdateAttr("android:background", null, true) }
            )
            if (simple in setOf("TextView", "Button", "MaterialButton", "EditText", "CheckBox", "Switch")) {
                ColorAttrRow(
                    label = "لون النص (textColor)",
                    value = node.attributes["android:textColor"].orEmpty(),
                    resCtx = resCtx,
                    onPickClick = { showColorPickerForKey = "android:textColor" },
                    onClear = { onUpdateAttr("android:textColor", null, true) }
                )
            }

            // Padding & Margin sliders with batched undo
            val padVal = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:padding"], resCtx, 0f).coerceIn(0f, 48f)
            DimensionSliderRow(
                label = "الحشوة (padding)",
                valueDp = padVal,
                onStartDrag = onSnapshotBatch,
                onChange = { dp ->
                    onUpdateAttr("android:padding", if (dp <= 0) null else "${dp}dp", false)
                }
            )
            val marginVal = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:layout_margin"], resCtx, 0f).coerceIn(0f, 48f)
            DimensionSliderRow(
                label = "الهامش (layout_margin)",
                valueDp = marginVal,
                onStartDrag = onSnapshotBatch,
                onChange = { dp ->
                    onUpdateAttr("android:layout_margin", if (dp <= 0) null else "${dp}dp", false)
                }
            )

            // Typography & Container options
            if (simple in setOf("TextView", "Button", "EditText")) {
                val textSize = LayoutResourceResolver.resolveDimensionDp(node.attributes["android:textSize"], resCtx, 14f).coerceIn(10f, 36f)
                DimensionSliderRow(
                    label = "حجم الخط (textSize)",
                    valueDp = textSize,
                    unit = "sp",
                    min = 10f,
                    max = 36f,
                    onStartDrag = onSnapshotBatch,
                    onChange = { sp -> onUpdateAttr("android:textSize", "${sp}sp", false) }
                )
            }

            if (simple == "LinearLayout") {
                ChipChoiceRow(
                    label = "الاتجاه (orientation)",
                    options = listOf("vertical", "horizontal"),
                    selected = node.attributes["android:orientation"] ?: "vertical",
                    onSelect = { onUpdateAttr("android:orientation", it, true) }
                )
            }

            ChipChoiceRow(
                label = "المحاذاة (gravity)",
                options = listOf("start", "center", "center_horizontal", "end"),
                selected = node.attributes["android:gravity"].orEmpty(),
                onSelect = { onUpdateAttr("android:gravity", if (it == node.attributes["android:gravity"]) null else it, true) }
            )

            ChipChoiceRow(
                label = "الظهور (visibility)",
                options = listOf("visible", "invisible", "gone"),
                selected = node.attributes["android:visibility"] ?: "visible",
                onSelect = { onUpdateAttr("android:visibility", if (it == "visible") null else it, true) }
            )

            // Read-only badge of preserved custom/app/tools attributes
            val customAttrs = node.attributes.filterKeys { it.startsWith("app:") || it.startsWith("tools:") }
            if (customAttrs.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = IosColors.Background,
                    border = BorderStroke(1.dp, IosColors.CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "سمات مخصّصة محفوظة (${customAttrs.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = IosColors.TextSecondary
                        )
                        customAttrs.forEach { (k, v) ->
                            Text("$k=\"$v\"", fontSize = 10.sp, color = IosColors.TextTertiary, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showStringPicker) {
        StringResourcePickerDialog(
            strings = resCtx.strings,
            onDismiss = { showStringPicker = false },
            onSelect = { key ->
                onUpdateAttr("android:text", "@string/$key", true)
                showStringPicker = false
            },
            onCreateNew = { key, value ->
                onCreateStringResource(key, value)
                onUpdateAttr("android:text", "@string/$key", true)
                showStringPicker = false
            }
        )
    }

    showColorPickerForKey?.let { attrKey ->
        ColorResourcePickerDialog(
            title = if (attrKey == "android:background") "اختيار لون الخلفية" else "اختيار لون النص",
            colors = resCtx.colors,
            onDismiss = { showColorPickerForKey = null },
            onSelect = { value ->
                onUpdateAttr(attrKey, value, true)
                showColorPickerForKey = null
            },
            onCreateNew = { key, hex ->
                onCreateColorResource(key, hex)
                onUpdateAttr(attrKey, "@color/$key", true)
                showColorPickerForKey = null
            }
        )
    }
}

@Composable
private fun SheetShell(
    title: String,
    onClose: () -> Unit,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(
            color = IosColors.CardBackground,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            border = BorderStroke(1.dp, IosColors.CardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(265.dp)
                .testTag(testTag)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = IosColors.TextPrimary)
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = IosColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                content()
            }
        }
    }
}

@Composable
private fun AttrTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onTrailingClick: (() -> Unit)? = null,
    testTag: String
) {
    var draft by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = draft,
        onValueChange = {
            draft = it
            onValueChange(it)
        },
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        trailingIcon = if (trailingIcon != null && onTrailingClick != null) {
            {
                IconButton(onClick = onTrailingClick) {
                    Icon(trailingIcon, contentDescription = "اختيار من الموارد", tint = IosColors.Peach, modifier = Modifier.size(18.dp))
                }
            }
        } else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
private fun SizeSelectorRow(
    label: String,
    value: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 11.sp, color = IosColors.TextSecondary)
            Text(value, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = IosColors.Peach)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("match_parent", "wrap_content", "48dp", "120dp").forEach { option ->
                FilterChip(
                    selected = value == option,
                    onClick = { onSelect(option) },
                    label = { Text(option, fontSize = 10.sp, maxLines = 1) }
                )
            }
        }
    }
}

@Composable
private fun ChipChoiceRow(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 11.sp, color = IosColors.TextSecondary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = selected == option,
                    onClick = { onSelect(option) },
                    label = { Text(option, fontSize = 10.sp, maxLines = 1) }
                )
            }
        }
    }
}

@Composable
private fun DimensionSliderRow(
    label: String,
    valueDp: Float,
    unit: String = "dp",
    min: Float = 0f,
    max: Float = 48f,
    onStartDrag: () -> Unit,
    onChange: (Int) -> Unit
) {
    var hasCapturedBatch by remember { mutableStateOf(false) }
    var sliderValue by remember(valueDp) { mutableFloatStateOf(valueDp) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 11.sp, color = IosColors.TextSecondary)
            Text("${sliderValue.toInt()}$unit", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = IosColors.Peach)
        }
        Slider(
            value = sliderValue,
            onValueChange = {
                if (!hasCapturedBatch) {
                    onStartDrag()
                    hasCapturedBatch = true
                }
                sliderValue = it
                onChange(it.toInt())
            },
            onValueChangeFinished = { hasCapturedBatch = false },
            valueRange = min..max
        )
    }
}

@Composable
private fun ColorAttrRow(
    label: String,
    value: String,
    resCtx: LayoutResourceContext,
    onPickClick: () -> Unit,
    onClear: () -> Unit
) {
    val swatch = LayoutResourceResolver.resolveColor(value, resCtx, Color.Transparent)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = IosColors.Background,
        border = BorderStroke(1.dp, IosColors.CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPickClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(swatch)
                        .border(1.dp, IosColors.CardBorder, RoundedCornerShape(6.dp))
                )
                Column {
                    Text(label, fontSize = 11.sp, color = IosColors.TextSecondary)
                    Text(value.ifEmpty { "افتراضي / شفاف" }, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = IosColors.TextPrimary)
                }
            }
            if (value.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Clear, contentDescription = "مسح اللون", tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun StringResourcePickerDialog(
    strings: Map<String, String>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onCreateNew: (key: String, value: String) -> Unit
) {
    var newKey by remember { mutableStateOf("") }
    var newVal by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = IosColors.CardBackground,
        title = { Text("موارد النصوص (strings.xml)", color = IosColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newKey,
                    onValueChange = { newKey = it.lowercase().replace(" ", "_") },
                    label = { Text("مفتاح جديد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newVal,
                    onValueChange = { newVal = it },
                    label = { Text("النص الجديد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { if (newKey.isNotBlank()) onCreateNew(newKey.trim(), newVal) },
                    enabled = newKey.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("حفظ واستخدام @string/", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = IosColors.Divider)
                LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(strings.entries.toList()) { (k, v) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(k) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("@string/$k", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = IosColors.Peach)
                            Text(v, fontSize = 11.sp, color = IosColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق", color = IosColors.TextSecondary) } }
    )
}

@Composable
private fun ColorResourcePickerDialog(
    title: String,
    colors: Map<String, String>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onCreateNew: (key: String, hex: String) -> Unit
) {
    val presets = listOf("#2962FF", "#FFA756", "#34D399", "#F43F5E", "#8B5CF6", "#FFFFFF", "#121216", "#00000000")
    var newKey by remember { mutableStateOf("") }
    var hexDraft by remember { mutableStateOf("#2962FF") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = IosColors.CardBackground,
        title = { Text(title, color = IosColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex, Color.Transparent))
                                .border(1.5.dp, IosColors.CardBorder, CircleShape)
                                .clickable { onSelect(hex) }
                        )
                    }
                }
                OutlinedTextField(
                    value = hexDraft,
                    onValueChange = { hexDraft = it.trim() },
                    label = { Text("Hex Color") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onSelect(hexDraft) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("تطبيق Hex", color = IosColors.TextPrimary, fontSize = 12.sp)
                    }
                }
                OutlinedTextField(
                    value = newKey,
                    onValueChange = { newKey = it.lowercase().replace(" ", "_") },
                    label = { Text("حفظ في colors.xml باسم") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { if (newKey.isNotBlank()) onCreateNew(newKey.trim(), hexDraft) },
                    enabled = newKey.isNotBlank() && hexDraft.startsWith("#"),
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("إنشاء واستخدام @color/", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                }
                if (colors.isNotEmpty()) {
                    HorizontalDivider(color = IosColors.Divider)
                    LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(colors.entries.toList()) { (k, hex) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect("@color/$k") }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(parseHexColor(hex, Color.Gray))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                                )
                                Text("@color/$k", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = IosColors.Peach, modifier = Modifier.weight(1f))
                                Text(hex, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = IosColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق", color = IosColors.TextSecondary) } }
    )
}

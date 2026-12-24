package com.omnidroid.ide.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.IosSwitch
import com.omnidroid.ide.ui.theme.LocalAppTheme

@Composable
fun AiChatHistoryDrawerContent(
    sessions: List<AiChatSession>,
    activeSessionId: String?,
    onSelectSession: (AiChatSession) -> Unit,
    onNewChat: () -> Unit,
    onRenameSession: (AiChatSession) -> Unit,
    onDeleteSession: (AiChatSession) -> Unit
) {
    val theme = LocalAppTheme.current

    ModalDrawerSheet(
        drawerContainerColor = theme.surface,
        drawerContentColor = theme.textPrimary,
        modifier = Modifier
            .widthIn(max = 310.dp)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("ai_history_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Forum, contentDescription = null, tint = theme.accent, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("سجل المحادثات", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = theme.textPrimary)
                }
                FilledTonalButton(
                    onClick = onNewChat,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = theme.accent,
                        contentColor = theme.accentContent
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("ai_new_chat_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("جديد", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            HorizontalDivider(color = theme.cardBorder)

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(sessions, key = { it.id }) { session ->
                    val isActive = session.id == activeSessionId
                    var menuOpen by remember { mutableStateOf(false) }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isActive) theme.accent.copy(alpha = 0.14f) else theme.cardBackground,
                        border = BorderStroke(1.dp, if (isActive) theme.accent else theme.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSession(session) }
                            .testTag("ai_session_item_${session.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.title,
                                    color = if (isActive) theme.accent else theme.textPrimary,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${session.projectName} • ${session.messages.size} رسالة",
                                    color = IosColors.TextTertiary,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.testTag("ai_session_menu_${session.id}")
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "خيارات المحادثة",
                                        tint = IosColors.TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false },
                                    modifier = Modifier.background(theme.cardBackground)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("تغيير الاسم", color = theme.textPrimary, fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = theme.accent, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            menuOpen = false
                                            onRenameSession(session)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("حذف", color = Color(0xFFFF8A80), fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            menuOpen = false
                                            onDeleteSession(session)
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
}

@Composable
fun AiExplainFilePickerDialog(
    files: List<IdeFile>,
    activeFile: IdeFile?,
    onSelectFile: (IdeFile) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    var filter by remember { mutableStateOf("") }
    val codeFiles = remember(files, filter) {
        files.filter { !it.isDirectory && !it.name.equals(".gitkeep") }
            .filter {
                filter.isBlank() || it.name.contains(filter, true) || it.path.contains(filter, true)
            }
            .sortedWith(compareByDescending<IdeFile> { it.id == activeFile?.id }.thenBy { it.path })
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = theme.cardBackground,
            border = BorderStroke(1.dp, theme.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .testTag("ai_explain_file_dialog")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("اختر ملفاً لشرحه بالذكاء الاصطناعي", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = IosColors.TextSecondary)
                    }
                }

                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("ابحث باسم الملف...", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = theme.accent, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(codeFiles, key = { it.id }) { file ->
                        val isCur = file.id == activeFile?.id
                        Surface(
                            onClick = { onSelectFile(file) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isCur) theme.accent.copy(alpha = 0.14f) else theme.surface,
                            border = BorderStroke(1.dp, if (isCur) theme.accent else theme.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name + if (isCur) " (مفتوح)" else "",
                                        color = if (isCur) theme.accent else theme.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = file.path,
                                        color = IosColors.TextTertiary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(Icons.Default.Psychology, contentDescription = null, tint = theme.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AiQuickSkillsDialog(
    skills: List<AiSkill>,
    onToggleSkill: (String, Boolean) -> Unit,
    onCreateSkillClick: () -> Unit,
    onOpenSkillsSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = theme.cardBackground,
            border = BorderStroke(1.dp, theme.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .testTag("ai_quick_skills_dialog")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("المهارات النشطة (Skills)", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalIconButton(
                            onClick = onCreateSkillClick,
                            modifier = Modifier.testTag("chat_add_skill_plus_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "إنشاء Skill جديد", tint = theme.accent)
                        }
                        IconButton(onClick = onOpenSkillsSettings) {
                            Icon(Icons.Default.Tune, contentDescription = "إدارة المهارات في الإعدادات", tint = IosColors.TextSecondary)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(skills, key = { it.id }) { skill ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = theme.surface,
                            border = BorderStroke(1.dp, if (skill.isEnabled) theme.accent.copy(alpha = 0.4f) else theme.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = theme.accent.copy(alpha = 0.14f)
                                    ) {
                                        Icon(
                                            imageVector = SkillIconCatalog.resolve(skill.iconKey),
                                            contentDescription = skill.name,
                                            tint = theme.accent,
                                            modifier = Modifier.padding(6.dp).size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(skill.name, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(skill.description, color = IosColors.TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                IosSwitch(
                                    checked = skill.isEnabled,
                                    onCheckedChange = { onToggleSkill(skill.id, it) }
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.accentContent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                ) {
                    Text("تم", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AiModelPickerDialog(
    models: List<OpenRouterModelInfo>,
    selectedModelId: String,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onSelectModel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    var search by remember { mutableStateOf("") }
    val filtered = remember(models, search) {
        if (search.isBlank()) models
        else models.filter {
            it.name.contains(search, true) || it.id.contains(search, true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = theme.cardBackground,
            border = BorderStroke(1.dp, theme.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .testTag("ai_model_picker_dialog")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("نماذج OpenRouter المجانية و Auto", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = theme.accent)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث النماذج", tint = theme.accent)
                        }
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("ابحث عن نموذج مجاني...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { model ->
                        val isSel = model.id == selectedModelId
                        Surface(
                            onClick = { onSelectModel(model.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) theme.accent.copy(alpha = 0.14f) else theme.surface,
                            border = BorderStroke(1.dp, if (isSel) theme.accent else theme.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("model_option_${model.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = model.name,
                                            color = if (isSel) theme.accent else theme.textPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (model.supportsVision) {
                                            Surface(shape = CircleShape, color = Color(0xFF38BDF8).copy(alpha = 0.16f)) {
                                                Text("Vision", color = Color(0xFF38BDF8), fontSize = 9.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                                            }
                                        }
                                    }
                                    Text(model.id, color = IosColors.TextTertiary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                                RadioButton(
                                    selected = isSel,
                                    onClick = { onSelectModel(model.id) },
                                    colors = RadioButtonDefaults.colors(selectedColor = theme.accent)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AiPermissionsDialog(
    currentMode: AiPermissionMode,
    onSelectMode: (AiPermissionMode) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = theme.cardBackground,
            border = BorderStroke(1.dp, theme.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_permissions_dialog")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("أذونات تنفيذ الوكيل في البيئة", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                AiPermissionMode.entries.forEach { mode ->
                    val selected = mode == currentMode
                    Surface(
                        onClick = { onSelectMode(mode) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) theme.accent.copy(alpha = 0.14f) else theme.surface,
                        border = BorderStroke(1.dp, if (selected) theme.accent else theme.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("permission_mode_${mode.key}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSelectMode(mode) },
                                colors = RadioButtonDefaults.colors(selectedColor = theme.accent)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.arabicTitle, color = if (selected) theme.accent else theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(mode.description, color = IosColors.TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

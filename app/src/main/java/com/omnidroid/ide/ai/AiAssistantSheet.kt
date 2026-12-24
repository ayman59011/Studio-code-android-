package com.omnidroid.ide.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.ui.screens.SkillEditorDialog
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun AiAssistantModal(
    assistant: AiCodeAssistant,
    bridge: AiAgentIdeBridge,
    project: IdeProject?,
    activeFile: IdeFile?,
    allFiles: List<IdeFile>,
    diagnostics: List<Diagnostic>,
    buildErrorLog: String?,
    autoAnalyzeOnOpen: Boolean = false,
    onAutoAnalyzeConsumed: () -> Unit = {},
    onOpenAiSettings: (openSkillsDirectly: Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val settingsManager = remember(context) { SettingsManager.getInstance(context) }
    val skillsRepo = remember(context) { AiSkillsRepository.getInstance(context) }

    val settings by settingsManager.settings.collectAsState()
    val apiKey by assistant.apiKey.collectAsState()
    val sessions by assistant.sessions.collectAsState()
    val activeSessionId by assistant.activeSessionId.collectAsState()
    val freeModels by assistant.freeModels.collectAsState()
    val selectedModelId by assistant.selectedModelId.collectAsState()
    val isRefreshingModels by assistant.isRefreshingModels.collectAsState()
    val isBusy by assistant.isBusy.collectAsState()
    val statusBanner by assistant.statusBanner.collectAsState()
    val usageSnapshot by assistant.usageSnapshot.collectAsState()
    val skills by assistant.skills.collectAsState()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val listState = rememberLazyListState()

    var messageInput by remember { mutableStateOf("") }
    var attachments by remember { mutableStateOf<List<AiAttachment>>(emptyList()) }
    var webSearchEnabled by remember { mutableStateOf(settings.aiWebSearchEnabledByDefault) }
    var quickKeyDraft by remember { mutableStateOf("") }
    var isSavingQuickKey by remember { mutableStateOf(false) }

    var showAttachMenu by remember { mutableStateOf(false) }
    var showExplainFileDialog by remember { mutableStateOf(false) }
    var showSkillsDialog by remember { mutableStateOf(false) }
    var showCreateSkillDialog by remember { mutableStateOf(false) }
    var showModelsDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var renameTargetSession by remember { mutableStateOf<AiChatSession?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val permissionMode = remember(settings.aiPermissionMode) {
        AiPermissionMode.fromKey(settings.aiPermissionMode)
    }

    val activeSession = remember(sessions, activeSessionId) {
        sessions.find { it.id == activeSessionId } ?: sessions.firstOrNull()
    }

    LaunchedEffect(project?.id) {
        assistant.ensureProjectSession(project?.id, project?.name ?: "Workspace")
        assistant.refreshOpenRouterData()
    }

    // Automatically run build analysis when opened from a Build Failure CTA
    LaunchedEffect(autoAnalyzeOnOpen, apiKey) {
        if (autoAnalyzeOnOpen) {
            onAutoAnalyzeConsumed()
            if (!apiKey.isNullOrBlank()) {
                assistant.analyzeBuildFailure(bridge, buildErrorLog)
            }
        }
    }

    // Auto-scroll to latest message
    LaunchedEffect(activeSession?.messages?.size, isBusy) {
        val count = activeSession?.messages?.size ?: 0
        if (count > 0) {
            runCatching { listState.animateScrollToItem(count - 1) }
        }
    }

    // Zero-permission Photo Picker & Document Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val att = readUriAttachment(context, uri, forceImage = true)
                if (att != null) {
                    attachments = attachments + att
                } else {
                    Toast.makeText(context, "تعذر قراءة الصورة المختارة", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val att = readUriAttachment(context, uri, forceImage = false)
                if (att != null) {
                    attachments = attachments + att
                } else {
                    Toast.makeText(context, "تعذر قراءة الملف المختار", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = theme.background,
            modifier = Modifier
                .fillMaxSize()
                .testTag("ai_assistant_modal")
        ) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    AiChatHistoryDrawerContent(
                        sessions = sessions,
                        activeSessionId = activeSession?.id,
                        onSelectSession = { s ->
                            assistant.selectSession(s.id)
                            scope.launch { drawerState.close() }
                        },
                        onNewChat = {
                            assistant.createNewSession(project?.id, project?.name ?: "Workspace")
                            scope.launch { drawerState.close() }
                        },
                        onRenameSession = { s ->
                            renameTargetSession = s
                            renameDraft = s.title
                        },
                        onDeleteSession = { s ->
                            assistant.deleteSession(s.id, project?.id, project?.name ?: "Workspace")
                        }
                    )
                }
            ) {
                Scaffold(
                    containerColor = theme.background,
                    topBar = {
                        Surface(
                            color = theme.surface,
                            border = BorderStroke(0.5.dp, theme.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // 1. Chat History Drawer Menu Button
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("ai_history_drawer_btn")
                                ) {
                                    Icon(Icons.Default.Menu, contentDescription = "سجل المحادثات", tint = theme.accent)
                                }

                                // 2. Analyze & Propose Fix Button (reacts with build errors)
                                FilledTonalButton(
                                    onClick = {
                                        scope.launch {
                                            assistant.analyzeBuildFailure(bridge, buildErrorLog)
                                        }
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = if (!buildErrorLog.isNullOrBlank() || diagnostics.isNotEmpty()) {
                                            Color(0xFFFF5252).copy(alpha = 0.16f)
                                        } else {
                                            theme.accent.copy(alpha = 0.15f)
                                        },
                                        contentColor = if (!buildErrorLog.isNullOrBlank() || diagnostics.isNotEmpty()) {
                                            Color(0xFFFF8A80)
                                        } else {
                                            theme.accent
                                        }
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .testTag("ai_diagnose_and_fix_btn")
                                ) {
                                    Icon(Icons.Default.BuildCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("تحليل وإصلاح", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }

                                // 3. Explain File Picker Button
                                OutlinedButton(
                                    onClick = { showExplainFileDialog = true },
                                    enabled = !isBusy && allFiles.isNotEmpty(),
                                    border = BorderStroke(1.dp, theme.cardBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .testTag("ai_explain_file_picker_btn")
                                ) {
                                    Icon(Icons.Default.Description, contentDescription = null, tint = theme.accent, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("شرح الملف", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }

                                Spacer(modifier = Modifier.weight(1f))

                                // 4. Full-Screen Close Button
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("ai_close_fullscreen_btn")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "إغلاق المساعد", tint = IosColors.TextSecondary)
                                }
                            }
                        }
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .consumeWindowInsets(padding)
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        // Subtle status/activity bar
                        if (isBusy || !statusBanner.isNullOrBlank()) {
                            LinearProgressIndicator(
                                color = theme.accent,
                                trackColor = theme.surface,
                                modifier = Modifier.fillMaxWidth().height(3.dp)
                            )
                            if (!statusBanner.isNullOrBlank()) {
                                Text(
                                    text = statusBanner ?: "",
                                    color = theme.accent,
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(theme.surface)
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Chat Messages Stream
                        val messages = activeSession?.messages.orEmpty()
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (apiKey.isNullOrBlank()) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = theme.cardBackground,
                                        border = BorderStroke(1.dp, theme.accent.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.Key, contentDescription = null, tint = theme.accent)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "اربط مفتاح OpenRouter للبدء مجاناً",
                                                    color = theme.textPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp
                                                )
                                            }
                                            Text(
                                                text = "يدعم الوكيل وضع Auto والنماذج المجانية من OpenRouter فقط (بدون Google/Gemini) مع حفظ آمن للمفتاح لمرة واحدة.",
                                                color = IosColors.TextSecondary,
                                                fontSize = 12.sp
                                            )
                                            OutlinedTextField(
                                                value = quickKeyDraft,
                                                onValueChange = { quickKeyDraft = it },
                                                placeholder = { Text("sk-or-v1-...") },
                                                singleLine = true,
                                                visualTransformation = PasswordVisualTransformation(),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = {
                                                        if (quickKeyDraft.isNotBlank()) {
                                                            isSavingQuickKey = true
                                                            scope.launch {
                                                                val res = assistant.saveAndVerifyApiKey(quickKeyDraft)
                                                                isSavingQuickKey = false
                                                                quickKeyDraft = ""
                                                                res.onFailure { err ->
                                                                    Toast.makeText(context, err.message ?: "تم الحفظ", Toast.LENGTH_SHORT).show()
                                                                }
                                                            }
                                                        }
                                                    },
                                                    enabled = !isSavingQuickKey && quickKeyDraft.isNotBlank(),
                                                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.accentContent),
                                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                                ) {
                                                    Text(if (isSavingQuickKey) "جاري الربط..." else "ربط المفتاح", fontWeight = FontWeight.Bold)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        onDismiss()
                                                        onOpenAiSettings(false)
                                                    },
                                                    modifier = Modifier.heightIn(min = 44.dp)
                                                ) {
                                                    Text("إعدادات الذكاء", color = theme.accent)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (messages.isEmpty()) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = theme.cardBackground,
                                        border = BorderStroke(1.dp, theme.cardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = theme.accent)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "وكيل OmniDroid البرمجي المتكامل",
                                                    color = theme.textPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.sp
                                                )
                                            }
                                            Text(
                                                text = "المشروع: ${project?.name ?: "Workspace"} • ${activeFile?.name ?: "لا يوجد ملف مفتوح"}\nيمتلك الوكيل صلاحية التفاعل مع الملفات، الطرفية، المكتبات، الموارد، التشخيصات، والثيم حسب الأذونات المختارة.",
                                                color = IosColors.TextSecondary,
                                                fontSize = 12.sp
                                            )
                                            if (!buildErrorLog.isNullOrBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = Color(0xFF2D1215),
                                                    border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f))
                                                ) {
                                                    Text(
                                                        text = "تم رصد أخطاء بناء حالية — اضغط «تحليل وإصلاح» بالأعلى لفحصها فوراً.",
                                                        color = Color(0xFFFF8A80),
                                                        fontSize = 11.sp,
                                                        modifier = Modifier.padding(10.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            items(messages, key = { it.id }) { msg ->
                                AiChatMessageBubble(
                                    message = msg,
                                    sessionId = activeSession?.id.orEmpty(),
                                    onCopyText = {
                                        clipboard.setText(AnnotatedString(msg.content))
                                        Toast.makeText(context, "تم نسخ النص", Toast.LENGTH_SHORT).show()
                                    },
                                    onApproveAction = { action ->
                                        val sId = activeSession?.id ?: return@AiChatMessageBubble
                                        val (_, resMsg) = assistant.approveProposedAction(sId, msg.id, action, bridge)
                                        Toast.makeText(context, resMsg, Toast.LENGTH_SHORT).show()
                                    },
                                    onRejectAction = { action ->
                                        val sId = activeSession?.id ?: return@AiChatMessageBubble
                                        assistant.rejectProposedAction(sId, msg.id, action)
                                    }
                                )
                            }
                        }

                        // Bottom Rounded Composer & Control Box
                        Surface(
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                            color = theme.cardBackground,
                            border = BorderStroke(1.dp, theme.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .testTag("ai_composer_dock")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Attachment chips row
                                if (attachments.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(attachments, key = { it.id }) { att ->
                                            Surface(
                                                shape = CircleShape,
                                                color = theme.accent.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, theme.accent.copy(alpha = 0.4f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = if (att.kind == AiAttachmentKind.IMAGE) Icons.Default.Image else Icons.Default.AttachFile,
                                                        contentDescription = null,
                                                        tint = theme.accent,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(att.displayName, color = theme.textPrimary, fontSize = 11.sp, maxLines = 1)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Icon(
                                                        Icons.Default.Close,
                                                        contentDescription = "إزالة المرفق",
                                                        tint = IosColors.TextSecondary,
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clickable {
                                                                attachments = attachments.filterNot { it.id == att.id }
                                                            }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Control Pills inside the rounded box (Attach, Web Search, Skills, Model, Permissions, Token %)
                                val budget = settings.aiMonthlyTokenBudget.coerceAtLeast(10_000L)
                                val usedPct = ((usageSnapshot.totalTokensUsed.toDouble() / budget.toDouble()) * 100.0).coerceAtMost(999.9)
                                val activeModelObj = freeModels.find { it.id == selectedModelId }
                                val modelShortLabel = if (selectedModelId == OpenRouterCatalog.AUTO_FREE_MODEL_ID) "Auto" else (activeModelObj?.name?.substringBefore(" (")?.take(14) ?: "Free")

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // 1. Attach Photo / File button
                                    item {
                                        Box {
                                            ComposerToolChip(
                                                icon = Icons.Default.AttachFile,
                                                label = "إرفاق",
                                                isActive = attachments.isNotEmpty(),
                                                tag = "ai_attach_btn",
                                                onClick = { showAttachMenu = true }
                                            )
                                            DropdownMenu(
                                                expanded = showAttachMenu,
                                                onDismissRequest = { showAttachMenu = false },
                                                modifier = Modifier.background(theme.cardBackground)
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("اختيار صورة من المعرض", color = theme.textPrimary, fontSize = 12.sp) },
                                                    leadingIcon = { Icon(Icons.Default.Image, contentDescription = null, tint = theme.accent) },
                                                    onClick = {
                                                        showAttachMenu = false
                                                        photoPickerLauncher.launch(
                                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("اختيار ملف من الهاتف", color = theme.textPrimary, fontSize = 12.sp) },
                                                    leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null, tint = theme.accent) },
                                                    onClick = {
                                                        showAttachMenu = false
                                                        documentPickerLauncher.launch(arrayOf("*/*"))
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    // 2. Web Search Toggle
                                    item {
                                        ComposerToolChip(
                                            icon = Icons.Default.Public,
                                            label = "بحث ويب",
                                            isActive = webSearchEnabled,
                                            tag = "ai_web_search_toggle_btn",
                                            onClick = { webSearchEnabled = !webSearchEnabled }
                                        )
                                    }

                                    // 3. Skills Selector (+ button inside)
                                    item {
                                        val enabledCount = skills.count { it.isEnabled }
                                        ComposerToolChip(
                                            icon = Icons.Default.Extension,
                                            label = "المهارات ($enabledCount)",
                                            isActive = enabledCount > 0,
                                            tag = "ai_skills_btn",
                                            onClick = { showSkillsDialog = true }
                                        )
                                    }

                                    // 4. Model Selector (Auto + Free)
                                    item {
                                        ComposerToolChip(
                                            icon = Icons.Default.Memory,
                                            label = modelShortLabel,
                                            isActive = true,
                                            tag = "ai_model_picker_btn",
                                            onClick = { showModelsDialog = true }
                                        )
                                    }

                                    // 5. Agent Permissions Mode
                                    item {
                                        ComposerToolChip(
                                            icon = Icons.Default.Shield,
                                            label = permissionMode.arabicTitle,
                                            isActive = permissionMode != AiPermissionMode.ASK_APPROVAL,
                                            tag = "ai_permissions_btn",
                                            onClick = { showPermissionsDialog = true }
                                        )
                                    }

                                    // 6. Real Monthly Token Usage %
                                    item {
                                        ComposerToolChip(
                                            icon = Icons.Default.DataUsage,
                                            label = String.format(Locale.US, "%.0f%% التوكنز", usedPct),
                                            isActive = usedPct >= 75.0,
                                            tag = "ai_tokens_pill_btn",
                                            onClick = {
                                                onDismiss()
                                                onOpenAiSettings(false)
                                            }
                                        )
                                    }
                                }

                                // Rounded Input Box + Send Button
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(theme.surface, RoundedCornerShape(22.dp))
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextField(
                                        value = messageInput,
                                        onValueChange = { messageInput = it },
                                        placeholder = {
                                            Text(
                                                "اكتب طلبك للوكيل (تعديل كود، مكتبة، طرفية، موارد)...",
                                                fontSize = 12.sp,
                                                color = IosColors.TextTertiary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        maxLines = 4,
                                        colors = TextFieldDefaults.colors(
                                            focusedContainerColor = Color.Transparent,
                                            unfocusedContainerColor = Color.Transparent,
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent,
                                            focusedTextColor = theme.textPrimary,
                                            unfocusedTextColor = theme.textPrimary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ai_chat_input_field")
                                    )

                                    Spacer(modifier = Modifier.width(6.dp))

                                    Surface(
                                        onClick = {
                                            val textToSend = messageInput
                                            val attachedToSend = attachments
                                            if ((textToSend.isNotBlank() || attachedToSend.isNotEmpty()) && !isBusy) {
                                                messageInput = ""
                                                attachments = emptyList()
                                                scope.launch {
                                                    assistant.sendAgentMessage(
                                                        userPrompt = textToSend,
                                                        attachments = attachedToSend,
                                                        webSearchEnabled = webSearchEnabled,
                                                        bridge = bridge
                                                    )
                                                }
                                            }
                                        },
                                        enabled = !isBusy && (messageInput.isNotBlank() || attachments.isNotEmpty()),
                                        shape = CircleShape,
                                        color = if (!isBusy && (messageInput.isNotBlank() || attachments.isNotEmpty())) {
                                            theme.accent
                                        } else {
                                            theme.cardBorder
                                        },
                                        modifier = Modifier
                                            .size(44.dp)
                                            .testTag("ai_send_message_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (isBusy) {
                                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = theme.accent)
                                            } else {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.Send,
                                                    contentDescription = "إرسال",
                                                    tint = theme.accentContent,
                                                    modifier = Modifier.size(20.dp)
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
        }
    }

    // Auxiliary Modals
    if (showExplainFileDialog) {
        AiExplainFilePickerDialog(
            files = allFiles,
            activeFile = activeFile,
            onSelectFile = { file ->
                showExplainFileDialog = false
                scope.launch {
                    assistant.explainSelectedFile(file, bridge)
                }
            },
            onDismiss = { showExplainFileDialog = false }
        )
    }

    if (showSkillsDialog) {
        AiQuickSkillsDialog(
            skills = skills,
            onToggleSkill = { id, enabled -> assistant.toggleSkill(id, enabled) },
            onCreateSkillClick = {
                showSkillsDialog = false
                showCreateSkillDialog = true
            },
            onOpenSkillsSettings = {
                showSkillsDialog = false
                onDismiss()
                onOpenAiSettings(true)
            },
            onDismiss = { showSkillsDialog = false }
        )
    }

    if (showCreateSkillDialog) {
        SkillEditorDialog(
            initialSkill = null,
            onSave = { name, desc, inst, iconKey ->
                skillsRepo.createSkill(name, desc, inst, iconKey)
                showCreateSkillDialog = false
                Toast.makeText(context, "تم إنشاء وتفعيل المهارة: $name", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showCreateSkillDialog = false }
        )
    }

    if (showModelsDialog) {
        AiModelPickerDialog(
            models = freeModels,
            selectedModelId = selectedModelId,
            isRefreshing = isRefreshingModels,
            onRefresh = { scope.launch { assistant.refreshOpenRouterData() } },
            onSelectModel = { modelId ->
                assistant.selectModel(modelId)
                showModelsDialog = false
            },
            onDismiss = { showModelsDialog = false }
        )
    }

    if (showPermissionsDialog) {
        AiPermissionsDialog(
            currentMode = permissionMode,
            onSelectMode = { mode ->
                assistant.selectPermissionMode(mode)
                showPermissionsDialog = false
            },
            onDismiss = { showPermissionsDialog = false }
        )
    }

    val renameTarget = renameTargetSession
    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTargetSession = null },
            containerColor = theme.cardBackground,
            title = { Text("إعادة تسمية المحادثة", color = theme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    label = { Text("عنوان المحادثة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        assistant.renameSession(renameTarget.id, renameDraft)
                        renameTargetSession = null
                    },
                    enabled = renameDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.accentContent)
                ) {
                    Text("حفظ", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetSession = null }) {
                    Text("إلغاء", color = IosColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ComposerToolChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isActive: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val theme = LocalAppTheme.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isActive) theme.accent.copy(alpha = 0.16f) else theme.surface,
        border = BorderStroke(1.dp, if (isActive) theme.accent.copy(alpha = 0.55f) else theme.cardBorder),
        modifier = Modifier
            .heightIn(min = 34.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = if (isActive) theme.accent else IosColors.TextSecondary, modifier = Modifier.size(14.dp))
            Text(
                text = label,
                color = if (isActive) theme.accent else theme.textPrimary,
                fontSize = 11.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AiChatMessageBubble(
    message: AiChatMessage,
    sessionId: String,
    onCopyText: () -> Unit,
    onApproveAction: (AiProposedAction) -> Unit,
    onRejectAction: (AiProposedAction) -> Unit
) {
    val theme = LocalAppTheme.current
    val isUser = message.role == AiMessageRole.USER

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = when {
                message.isError -> Color(0xFF2D1215)
                isUser -> theme.accent.copy(alpha = 0.18f)
                else -> theme.cardBackground
            },
            border = BorderStroke(
                1.dp,
                when {
                    message.isError -> Color(0xFFFF5252)
                    isUser -> theme.accent.copy(alpha = 0.45f)
                    else -> theme.cardBorder
                }
            ),
            modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 0.96f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = message.modelUsed.ifBlank { "OpenRouter" },
                                color = theme.accent,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 170.dp)
                            )
                            if (message.webSearchUsed) {
                                Surface(shape = CircleShape, color = Color(0xFF38BDF8).copy(alpha = 0.16f)) {
                                    Text("Web", color = Color(0xFF38BDF8), fontSize = 9.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                                }
                            }
                            if (message.totalTokens > 0) {
                                Text("${message.totalTokens} tok", color = IosColors.TextTertiary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                        IconButton(onClick = onCopyText) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "نسخ", tint = IosColors.TextSecondary, modifier = Modifier.size(15.dp))
                        }
                    }
                }

                if (message.attachments.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(message.attachments, key = { it.id }) { att ->
                            Surface(shape = CircleShape, color = theme.surface) {
                                Text(
                                    text = "📎 ${att.displayName}",
                                    color = IosColors.TextSecondary,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                if (message.toolExecutions.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(message.toolExecutions) { exec ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (exec.succeeded) Color(0xFF064E3B).copy(alpha = 0.55f) else Color(0xFF3F1D1D)
                            ) {
                                Text(
                                    text = "⚙ ${exec.summary}",
                                    color = if (exec.succeeded) Color(0xFF6EE7B7) else Color(0xFFFF8A80),
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                if (message.content.isNotBlank()) {
                    Text(
                        text = message.content,
                        color = if (message.isError) Color(0xFFFFCDD2) else theme.textPrimary,
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                }

                // Proposed IDE actions requiring user approval
                message.proposedActions.forEach { action ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = theme.surface,
                        border = BorderStroke(1.dp, theme.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(action.title, color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            if (action.description.isNotBlank()) {
                                Text(action.description, color = IosColors.TextSecondary, fontSize = 11.sp)
                            }
                            action.codeEditPreview?.let { edit ->
                                val diffLines = remember(edit) {
                                    AiCodeAssistant.buildLineDiff(edit.originalSnippet, edit.replacementSnippet)
                                }
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF0A0D12), RoundedCornerShape(8.dp))
                                            .padding(6.dp)
                                    ) {
                                        diffLines.take(24).forEach { dLine ->
                                            val bg = when (dLine.prefix) {
                                                '+' -> Color(0xFF0D2D1E)
                                                '-' -> Color(0xFF331414)
                                                else -> Color.Transparent
                                            }
                                            val fg = when (dLine.prefix) {
                                                '+' -> Color(0xFF6EE7B7)
                                                '-' -> Color(0xFFFF8A80)
                                                else -> Color(0xFFCBD5E1)
                                            }
                                            Text(
                                                text = "${dLine.prefix} ${dLine.text}",
                                                color = fg,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                modifier = Modifier.fillMaxWidth().background(bg).padding(horizontal = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            when (action.status) {
                                AiActionStatus.PENDING -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { onApproveAction(action) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF10B981),
                                                contentColor = Color(0xFF052E16)
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 42.dp)
                                                .testTag("ai_approve_action_btn")
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("موافقة وتطبيق", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        }
                                        OutlinedButton(
                                            onClick = { onRejectAction(action) },
                                            modifier = Modifier.heightIn(min = 42.dp)
                                        ) {
                                            Text("رفض", color = IosColors.TextSecondary, fontSize = 11.sp)
                                        }
                                    }
                                }
                                AiActionStatus.APPROVED -> {
                                    Text("✓ ${action.resultMessage.ifBlank { "تم التنفيذ" }}", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                AiActionStatus.REJECTED -> {
                                    Text("✕ تم الرفض", color = IosColors.TextTertiary, fontSize = 11.sp)
                                }
                                AiActionStatus.FAILED -> {
                                    Text("⚠ ${action.resultMessage}", color = Color(0xFFFF8A80), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun readUriAttachment(
    context: Context,
    uri: Uri,
    forceImage: Boolean
): AiAttachment? = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty()
        val displayName = resolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        } ?: uri.lastPathSegment ?: "attachment"

        val isImage = forceImage || mime.startsWith("image/", ignoreCase = true) ||
            displayName.lowercase().let { it.endsWith(".png") || it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".webp") }

        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        if (isImage) {
            val capped = if (bytes.size > 1_200_000) bytes.copyOf(1_200_000) else bytes
            val safeMime = mime.ifBlank { "image/jpeg" }
            val b64 = Base64.encodeToString(capped, Base64.NO_WRAP)
            AiAttachment(
                displayName = displayName,
                mimeType = safeMime,
                kind = AiAttachmentKind.IMAGE,
                base64DataUrl = "data:$safeMime;base64,$b64",
                sizeBytes = bytes.size.toLong()
            )
        } else {
            val text = bytes.toString(Charsets.UTF_8).take(16_000)
            AiAttachment(
                displayName = displayName,
                mimeType = mime.ifBlank { "text/plain" },
                kind = AiAttachmentKind.TEXT_FILE,
                textContent = text,
                sizeBytes = bytes.size.toLong()
            )
        }
    }.getOrNull()
}

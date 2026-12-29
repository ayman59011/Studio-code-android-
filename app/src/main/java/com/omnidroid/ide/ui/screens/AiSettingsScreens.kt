package com.omnidroid.ide.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.omnidroid.ide.ai.*
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TOKEN_NUMBER_FORMAT: ThreadLocal<NumberFormat> =
    ThreadLocal.withInitial { NumberFormat.getNumberInstance(Locale.US) }

private fun formatTokenCount(tokens: Long): String {
    return TOKEN_NUMBER_FORMAT.get()?.format(tokens) ?: tokens.toString()
}

@Composable
fun AiSettingsSubScreen(
    settingsManager: SettingsManager,
    onBack: () -> Unit,
    onOpenSkillsScreen: () -> Unit,
    onOpenLogsScreen: () -> Unit,
    bottomBarClearance: Dp = 96.dp
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    val settings by settingsManager.settings.collectAsState()

    val assistant = remember(context) { AiCodeAssistant.getInstance(context) }
    val apiKey by assistant.apiKey.collectAsState()
    val accountStatus by assistant.accountStatus.collectAsState()
    val usageSnapshot by assistant.usageSnapshot.collectAsState()
    val freeModels by assistant.freeModels.collectAsState()
    val isRefreshing by assistant.isRefreshingModels.collectAsState()
    val skills by assistant.skills.collectAsState()
    val operationLogs by assistant.operationLogs.collectAsState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    var keyDraft by remember { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }
    var isVerifyingKey by remember { mutableStateOf(false) }
    var systemPromptDraft by remember(settings.aiSystemPrompt) { mutableStateOf(settings.aiSystemPrompt) }
    var tempSlider by remember(settings.aiTemperature) { mutableFloatStateOf(settings.aiTemperature) }

    LaunchedEffect(systemPromptDraft) {
        if (systemPromptDraft != settings.aiSystemPrompt) {
            kotlinx.coroutines.delay(350)
            settingsManager.updateSettings { s -> s.copy(aiSystemPrompt = systemPromptDraft) }
        }
    }

    LaunchedEffect(apiKey) {
        assistant.refreshOpenRouterData(force = false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        IosHeaderBar(
            title = "الذكاء الاصطناعي والوكيل",
            onBackClick = onBack
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("ai_settings_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomBarClearance),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. OpenRouter API Key Binding (One-time secure storage)
            item {
                Text("ربط OpenRouter API (النماذج المجانية و Auto)", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(6.dp))
                IosGroupCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val isConnected = !apiKey.isNullOrBlank()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = if (isConnected) Icons.Default.VerifiedUser else Icons.Default.Key,
                                    contentDescription = null,
                                    tint = if (isConnected) Color(0xFF34D399) else theme.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (isConnected) "مربوط بـ OpenRouter" else "غير مربوط بمفتاح API",
                                        color = IosColors.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = if (isConnected) {
                                            "تشفير AES-256-GCM • ${accountStatus.label.ifBlank { "OpenRouter Key" }}"
                                        } else {
                                            "أدخل المفتاح لمرة واحدة — خالٍ تماماً من نماذج Google/Gemini"
                                        },
                                        color = IosColors.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            if (isConnected) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF34D399).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = if (accountStatus.isFreeTier) "Free Tier" else "Connected",
                                        color = Color(0xFF34D399),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (!isConnected) {
                            OutlinedTextField(
                                value = keyDraft,
                                onValueChange = { keyDraft = it },
                                label = { Text("مفتاح OpenRouter API") },
                                placeholder = { Text("sk-or-v1-...") },
                                singleLine = true,
                                visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showKeyText = !showKeyText }) {
                                        Icon(
                                            imageVector = if (showKeyText) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "إظهار/إخفاء المفتاح",
                                            tint = IosColors.TextSecondary
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("openrouter_api_key_input")
                            )
                            Button(
                                onClick = {
                                    if (keyDraft.isBlank()) {
                                        Toast.makeText(context, "يرجى إدخال مفتاح OpenRouter", Toast.LENGTH_SHORT).show()
                                    } else {
                                        isVerifyingKey = true
                                        scope.launch {
                                            val res = assistant.saveAndVerifyApiKey(keyDraft)
                                            isVerifyingKey = false
                                            keyDraft = ""
                                            res.onSuccess {
                                                Toast.makeText(context, "تم الربط بنجاح عبر OpenRouter!", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, "تم حفظ المفتاح ولكن تعذر التحقق: ${err.message}", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                },
                                enabled = !isVerifyingKey,
                                colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.accentContent),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("openrouter_connect_key_btn")
                            ) {
                                if (isVerifyingKey) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = theme.accentContent)
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(if (isVerifyingKey) "جاري التحقق والربط..." else "ربط وحفظ المفتاح بشكل آمن", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            if (!accountStatus.syncError.isNullOrBlank()) {
                                Text(
                                    text = "تنبيه المزامنة: ${accountStatus.syncError}",
                                    color = Color(0xFFFFB74D),
                                    fontSize = 11.sp
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            assistant.refreshOpenRouterData(force = true)
                                            Toast.makeText(context, "تم تحديث بيانات الاستهلاك والنماذج", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    enabled = !isRefreshing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("openrouter_refresh_usage_btn")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = theme.accent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isRefreshing) "تحديث..." else "تحديث الاستهلاك", fontSize = 12.sp, color = theme.accent)
                                }
                                OutlinedButton(
                                    onClick = {
                                        assistant.disconnectApiKey()
                                        Toast.makeText(context, "تم حذف مفتاح OpenRouter", Toast.LENGTH_SHORT).show()
                                    },
                                    border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("openrouter_disconnect_key_btn")
                                ) {
                                    Icon(Icons.Default.LinkOff, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("إلغاء الربط", fontSize = 12.sp, color = Color(0xFFFF8A80))
                                }
                            }
                        }
                    }
                }
            }

            // 2. Real Usage & Monthly 256K Token Progress Bar
            item {
                val budget = settings.aiMonthlyTokenBudget.coerceAtLeast(10_000L)
                val used = usageSnapshot.totalTokensUsed
                val ratio = (used.toFloat() / budget.toFloat()).coerceIn(0f, 1f)
                val pct = ((used.toDouble() / budget.toDouble()) * 100.0).coerceAtMost(999.9)

                Text("مراقبة الاستهلاك الشهري الحقيقي (256K مجاني/شهر)", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(6.dp))
                IosGroupCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${formatTokenCount(used)} / ${formatTokenCount(budget)} توكن",
                                color = IosColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = theme.accent.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.1f%%", pct),
                                    color = if (pct >= 90.0) Color(0xFFFF5252) else theme.accent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("ai_usage_percent_badge")
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { ratio },
                            color = if (ratio > 0.9f) Color(0xFFFF5252) else theme.accent,
                            trackColor = theme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(CircleShape)
                                .testTag("ai_monthly_token_progress")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "الإدخال: ${formatTokenCount(usageSnapshot.promptTokensUsed)}",
                                color = IosColors.TextSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = "الإخراج: ${formatTokenCount(usageSnapshot.completionTokensUsed)}",
                                color = IosColors.TextSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = "الطلبات: ${usageSnapshot.requestsCount}",
                                color = IosColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }

                        if (!apiKey.isNullOrBlank()) {
                            HorizontalDivider(color = theme.divider, thickness = 0.5.dp)
                            Text(
                                text = buildString {
                                    append("حساب OpenRouter الفعلي: ")
                                    append(String.format(Locale.US, "اليوم $%.4f • الشهر $%.4f", accountStatus.usageDailyUsd, accountStatus.usageMonthlyUsd))
                                    if (accountStatus.limitRemainingUsd != null) {
                                        append(String.format(Locale.US, " • المتبقي $%.4f", accountStatus.limitRemainingUsd))
                                    }
                                    if (accountStatus.rateLimitRequests != null && accountStatus.rateLimitInterval.isNotBlank()) {
                                        append(" • الحد ${accountStatus.rateLimitRequests}/${accountStatus.rateLimitInterval}")
                                    }
                                },
                                color = IosColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // 3. Token Controls & Auto / Free Model Selection
            item {
                Text("إعدادات النموذج والتحكم بالتوكنز", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(6.dp))
                IosGroupCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("الحد الأقصى لتوكنز الرد الواحد (Max Tokens)", color = IosColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(512, 1000, 2048, 4096, 8192)) { cap ->
                                val selected = settings.aiMaxTokensPerResponse == cap
                                FilterChip(
                                    selected = selected,
                                    onClick = { settingsManager.updateSettings { it.copy(aiMaxTokensPerResponse = cap) } },
                                    label = { Text("$cap", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = theme.accent,
                                        selectedLabelColor = theme.accentContent
                                    ),
                                    modifier = Modifier.testTag("max_tokens_chip_$cap")
                                )
                            }
                        }

                        Text("الحد الشهري لمراقبة التوكنز", color = IosColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(
                                listOf(
                                    128_000L to "128K",
                                    256_000L to "256K (مجاني)",
                                    512_000L to "512K",
                                    1_000_000L to "1M"
                                )
                            ) { (budgetVal, label) ->
                                val selected = settings.aiMonthlyTokenBudget == budgetVal
                                FilterChip(
                                    selected = selected,
                                    onClick = { settingsManager.updateSettings { it.copy(aiMonthlyTokenBudget = budgetVal) } },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = theme.accent,
                                        selectedLabelColor = theme.accentContent
                                    )
                                )
                            }
                        }

                        HorizontalDivider(color = theme.divider, thickness = 0.5.dp)

                        Text(
                            text = "درجة الإبداع (Temperature): ${String.format(Locale.US, "%.1f", tempSlider)}",
                            color = IosColors.TextPrimary,
                            fontSize = 12.sp
                        )
                        Slider(
                            value = tempSlider,
                            onValueChange = { tempSlider = it },
                            onValueChangeFinished = {
                                settingsManager.updateSettings { it.copy(aiTemperature = tempSlider) }
                            },
                            valueRange = 0.0f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = theme.accent, activeTrackColor = theme.accent)
                        )
                    }
                }
            }

            item(key = "ai_models_header") {
                Text(
                    text = "النموذج المجاني النشط (Auto + نماذج OpenRouter المجانية)",
                    color = theme.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            val displayedModels = freeModels.take(8)
            items(
                items = displayedModels,
                key = { it.id },
                contentType = { "openrouter_model_row" }
            ) { model ->
                val isSelected = settings.aiSelectedModelId == model.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) theme.accent.copy(alpha = 0.14f) else theme.cardBackground,
                    border = BorderStroke(1.dp, if (isSelected) theme.accent else theme.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            assistant.selectModel(model.id)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = model.name,
                                color = if (isSelected) theme.accent else IosColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = model.id,
                                color = IosColors.TextTertiary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        RadioButton(
                            selected = isSelected,
                            onClick = { assistant.selectModel(model.id) },
                            colors = RadioButtonDefaults.colors(selectedColor = theme.accent)
                        )
                    }
                }
            }

            // 4. Permissions & Custom System Prompt
            item {
                Text("أذونات الوكيل والتوجيه المخصص (System Prompt)", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(6.dp))
                IosGroupCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AiPermissionMode.entries.forEach { mode ->
                            val selected = settings.aiPermissionMode == mode.key
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { assistant.selectPermissionMode(mode) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { assistant.selectPermissionMode(mode) },
                                    colors = RadioButtonDefaults.colors(selectedColor = theme.accent)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mode.arabicTitle, color = IosColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(mode.description, color = IosColors.TextSecondary, fontSize = 11.sp)
                                }
                            }
                        }

                        HorizontalDivider(color = theme.divider, thickness = 0.5.dp)

                        OutlinedTextField(
                            value = systemPromptDraft,
                            onValueChange = { systemPromptDraft = it },
                            label = { Text("توجيه النظام المخصص (System Prompt)") },
                            placeholder = { Text("مثال: ركز على بنية MVVM النظيفة والتعليقات العربية المختصرة...") },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 5. Skills & Logs Sub-Pages
            item {
                IosGroupCard {
                    IosSettingRow(
                        title = "إدارة المهارات (AI Skills)",
                        subtitle = "${skills.count { it.isEnabled }} من ${skills.size} مهارة مفعلة • 30 أيقونة مدمجة واستيراد",
                        onClick = onOpenSkillsScreen,
                        showChevron = true,
                        modifier = Modifier.testTag("settings_open_ai_skills_row")
                    )
                    IosSettingRow(
                        title = "سجلات عمليات الذكاء الاصطناعي",
                        subtitle = "${operationLogs.size} عملية مسجلة بالتفصيل والمشاريع والتوكنز",
                        onClick = onOpenLogsScreen,
                        showChevron = true,
                        showDivider = false,
                        modifier = Modifier.testTag("settings_open_ai_logs_row")
                    )
                }
            }
        }
    }
}

@Composable
fun AiSkillsSettingsSubScreen(
    onBack: () -> Unit,
    bottomBarClearance: Dp = 96.dp
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val clipboard = LocalClipboardManager.current
    val skillsRepo = remember(context) { AiSkillsRepository.getInstance(context) }
    val skills by skillsRepo.skills.collectAsState()

    var showCreateOrEditDialog by remember { mutableStateOf(false) }
    var editingSkill by remember { mutableStateOf<AiSkill?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importTextDraft by remember { mutableStateOf("") }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val res = runCatching {
                val fileName = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) c.getString(idx) else "ImportedSkill"
                } ?: "ImportedSkill"
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                skillsRepo.importSkillFromText(content, fileName.substringBeforeLast('.'))
            }.getOrElse { Result.failure(it) }
            res.onSuccess { created ->
                Toast.makeText(context, "تم استيراد المهارة: ${created.name}", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "فشل الاستيراد: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        IosHeaderBar(
            title = "المهارات والتوجيهات (Skills)",
            onBackClick = onBack
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomBarClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            editingSkill = null
                            showCreateOrEditDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.accentContent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("create_new_skill_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إنشاء Skill جديد", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { showImportDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("import_skill_btn")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, tint = theme.accent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("استيراد Skill", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            items(skills, key = { it.id }) { skill ->
                val iconVector = SkillIconCatalog.resolve(skill.iconKey)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = theme.cardBackground,
                    border = BorderStroke(1.dp, if (skill.isEnabled) theme.accent.copy(alpha = 0.45f) else theme.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_card_${skill.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = theme.accent.copy(alpha = 0.16f)
                                ) {
                                    Icon(
                                        imageVector = iconVector,
                                        contentDescription = skill.name,
                                        tint = theme.accent,
                                        modifier = Modifier.padding(8.dp).size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(skill.name, color = IosColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        text = "${skill.category} • ${if (skill.isBuiltIn) "مدمجة" else "مخصصة"}",
                                        color = theme.accent,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            IosSwitch(
                                checked = skill.isEnabled,
                                onCheckedChange = { skillsRepo.toggleSkill(skill.id, it) }
                            )
                        }

                        if (skill.description.isNotBlank()) {
                            Text(skill.description, color = IosColors.TextSecondary, fontSize = 12.sp)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(skillsRepo.exportSkillJson(skill)))
                                    Toast.makeText(context, "تم نسخ كود الـ Skill بصيغة JSON", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp), tint = IosColors.TextSecondary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("نسخ JSON", fontSize = 11.sp, color = IosColors.TextSecondary)
                            }
                            TextButton(
                                onClick = {
                                    editingSkill = skill
                                    showCreateOrEditDialog = true
                                }
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp), tint = theme.accent)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تعديل", fontSize = 11.sp, color = theme.accent)
                            }
                            if (!skill.isBuiltIn) {
                                TextButton(
                                    onClick = {
                                        skillsRepo.deleteSkill(skill.id)
                                        Toast.makeText(context, "تم حذف المهارة", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color(0xFFFF8A80))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("حذف", fontSize = 11.sp, color = Color(0xFFFF8A80))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateOrEditDialog) {
        SkillEditorDialog(
            initialSkill = editingSkill,
            onSave = { name, desc, instructions, iconKey ->
                val target = editingSkill
                if (target != null) {
                    skillsRepo.updateSkill(target.id, name, desc, instructions, iconKey)
                } else {
                    skillsRepo.createSkill(name, desc, instructions, iconKey)
                }
                showCreateOrEditDialog = false
            },
            onDismiss = { showCreateOrEditDialog = false }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = theme.cardBackground,
            title = { Text("استيراد Skill", color = IosColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            showImportDialog = false
                            importFileLauncher.launch(arrayOf("application/json", "text/*"))
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = theme.accent)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("اختيار ملف JSON أو Markdown من الهاتف", color = theme.accent, fontSize = 12.sp)
                    }
                    OutlinedTextField(
                        value = importTextDraft,
                        onValueChange = { importTextDraft = it },
                        label = { Text("أو الصق محتوى JSON / SKILL.md هنا") },
                        minLines = 4,
                        maxLines = 7,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        skillsRepo.importSkillFromText(importTextDraft)
                            .onSuccess {
                                Toast.makeText(context, "تم استيراد: ${it.name}", Toast.LENGTH_SHORT).show()
                                importTextDraft = ""
                                showImportDialog = false
                            }
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "خطأ في الاستيراد", Toast.LENGTH_SHORT).show()
                            }
                    },
                    enabled = importTextDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.accentContent)
                ) {
                    Text("استيراد النص", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("إلغاء", color = IosColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
fun SkillEditorDialog(
    initialSkill: AiSkill? = null,
    onSave: (name: String, description: String, instructions: String, iconKey: String) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    var name by remember(initialSkill) { mutableStateOf(initialSkill?.name.orEmpty()) }
    var description by remember(initialSkill) { mutableStateOf(initialSkill?.description.orEmpty()) }
    var instructions by remember(initialSkill) { mutableStateOf(initialSkill?.instructions.orEmpty()) }
    var selectedIconKey by remember(initialSkill) { mutableStateOf(initialSkill?.iconKey ?: "auto_awesome") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = theme.cardBackground,
            border = BorderStroke(1.dp, theme.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 650.dp)
                .testTag("skill_editor_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (initialSkill == null) "إنشاء Skill جديد" else "تعديل ${initialSkill.name}",
                    color = IosColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم المهارة (Name)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_name_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("وصف مختصر") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("التوجيهات والتعليمات (Instructions)") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_instructions_input")
                )

                Text(
                    text = "اختر أيقونة المهارة (${SkillIconCatalog.ICONS.size} أيقونة متوفرة):",
                    color = theme.accent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .testTag("skill_30_icons_grid")
                ) {
                    items(SkillIconCatalog.ICONS) { option ->
                        val isSel = selectedIconKey == option.key
                        Surface(
                            onClick = { selectedIconKey = option.key },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) theme.accent else theme.surface,
                            border = BorderStroke(1.dp, if (isSel) theme.accent else theme.cardBorder),
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("skill_icon_option_${option.key}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = option.icon,
                                    contentDescription = option.label,
                                    tint = if (isSel) theme.accentContent else IosColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("إلغاء", color = IosColors.TextSecondary)
                    }
                    Button(
                        onClick = { onSave(name, description, instructions, selectedIconKey) },
                        enabled = name.isNotBlank() && instructions.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.accentContent),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_skill_btn")
                    ) {
                        Text("حفظ المهارة", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun AiOperationLogsSubScreen(
    onBack: () -> Unit,
    bottomBarClearance: Dp = 96.dp
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val tracker = remember(context) { AiUsageTracker.getInstance(context) }
    val logs by tracker.logs.collectAsState()
    val usage by tracker.usage.collectAsState()
    var searchQuery by remember { mutableStateOf("") }
    val timeFormatter = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }

    val filtered = remember(logs, searchQuery) {
        if (searchQuery.isBlank()) logs
        else logs.filter {
            it.projectName.contains(searchQuery, true) ||
                it.operationType.contains(searchQuery, true) ||
                it.modelId.contains(searchQuery, true) ||
                it.promptSummary.contains(searchQuery, true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        IosHeaderBar(
            title = "سجلات الذكاء الاصطناعي",
            onBackClick = onBack
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomBarClearance),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                IosGroupCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "إجمالي هذا الشهر: ${formatTokenCount(usage.totalTokensUsed)} توكن (${usage.requestsCount} عملية)",
                                color = theme.accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            TextButton(
                                onClick = {
                                    tracker.clearLogs()
                                    Toast.makeText(context, "تم مسح السجلات", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text("مسح السجلات", color = Color(0xFFFF8A80), fontSize = 11.sp)
                            }
                        }
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("بحث باسم المشروع، النموذج، أو العملية...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = theme.accent) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = theme.cardBackground,
                        border = BorderStroke(1.dp, theme.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, tint = IosColors.TextTertiary, modifier = Modifier.size(36.dp))
                            Text("لا توجد عمليات ذكاء اصطناعي مسجلة بعد", color = IosColors.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = theme.cardBackground,
                        border = BorderStroke(
                            1.dp,
                            if (entry.success) theme.cardBorder else Color(0xFFFF5252).copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = if (entry.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = if (entry.success) Color(0xFF34D399) else Color(0xFFFF5252),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${entry.operationType} • ${entry.projectName}",
                                        color = IosColors.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = timeFormatter.format(Date(entry.timestampMillis)),
                                    color = IosColors.TextTertiary,
                                    fontSize = 10.sp
                                )
                            }

                            if (entry.promptSummary.isNotBlank()) {
                                Text(
                                    text = entry.promptSummary,
                                    color = IosColors.TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.modelId,
                                    color = theme.accent,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${entry.totalTokens} tokens (${entry.promptTokens}↑/${entry.completionTokens}↓) • ${entry.durationMs}ms",
                                    color = IosColors.TextSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            if (entry.toolsUsed.isNotEmpty() || entry.webSearchUsed) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (entry.webSearchUsed) {
                                        item {
                                            Surface(shape = CircleShape, color = Color(0xFF38BDF8).copy(alpha = 0.16f)) {
                                                Text("Web Search", color = Color(0xFF38BDF8), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                            }
                                        }
                                    }
                                    items(entry.toolsUsed) { tool ->
                                        Surface(shape = CircleShape, color = theme.surface) {
                                            Text(tool, color = IosColors.TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                            }

                            if (!entry.success && entry.errorMessage.isNotBlank()) {
                                Text(entry.errorMessage, color = Color(0xFFFF8A80), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

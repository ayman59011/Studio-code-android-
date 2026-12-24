package com.omnidroid.ide.sync

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.omnidroid.ide.ui.theme.LocalAppTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

sealed interface CloudSyncUiState<out T> {
    data object Loading : CloudSyncUiState<Nothing>
    data class Success<T>(val data: T) : CloudSyncUiState<T>
    data class Error(val message: String) : CloudSyncUiState<Nothing>
}

class CloudBuildsViewModel(
    private val repository: BuildSyncRepository,
    val userId: String
) : ViewModel() {

    val buildsState: StateFlow<CloudSyncUiState<List<BuildSyncRecord>>> =
        repository.observeUserBuilds(limitCount = 40L)
            .map<List<BuildSyncRecord>, CloudSyncUiState<List<BuildSyncRecord>>> { CloudSyncUiState.Success(it) }
            .catch { err ->
                val fsErr = err.unwrapFirestoreException()
                val msg = fsErr?.localizedMessage ?: err.localizedMessage ?: "تعذر قراءة سجل البناء السحابي"
                emit(CloudSyncUiState.Error(msg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudSyncUiState.Loading
            )

    val projectsState: StateFlow<CloudSyncUiState<List<SyncedProject>>> =
        repository.observeUserProjects()
            .map<List<SyncedProject>, CloudSyncUiState<List<SyncedProject>>> { CloudSyncUiState.Success(it) }
            .catch { err ->
                val fsErr = err.unwrapFirestoreException()
                val msg = fsErr?.localizedMessage ?: err.localizedMessage ?: "تعذر قراءة المشاريع المتزامنة"
                emit(CloudSyncUiState.Error(msg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudSyncUiState.Loading
            )

    fun deleteBuild(buildId: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            val res = repository.deleteBuildRecord(buildId)
            res.exceptionOrNull()?.let { err ->
                onError(err.message ?: "تعذر حذف سجل البناء")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudBuildsModal(
    userId: String,
    userEmail: String,
    onDismiss: () -> Unit,
    onSignOut: () -> Unit
) {
    val theme = LocalAppTheme.current
    val appContext = LocalContext.current.applicationContext
    val viewModel: CloudBuildsViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                val dbId = appContext.getString(R.string.firestore_database_id)
                CloudBuildsViewModel(
                    repository = BuildSyncRepository(FirebaseFirestore.getInstance(dbId), Firebase.auth),
                    userId = userId
                )
            }
        }
    )

    val buildsState by viewModel.buildsState.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = theme.surface,
        contentColor = theme.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp)
        ) {
            // Top bar: Email & Sync Status + Sign Out
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(theme.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = "حالة المزامنة",
                            tint = theme.accent
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "مزامنة البناء اللحظية",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = theme.textPrimary
                        )
                        Text(
                            text = userEmail.ifBlank { userId },
                            fontSize = 12.sp,
                            color = Color(0xFF34D399),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showSignOutConfirm = true },
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("cloud_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = "تسجيل الخروج",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("خروج", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = theme.cardBackground,
                contentColor = theme.accent,
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("عمليات البناء المباشرة", fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("المشاريع المتزامنة", fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                )
            }

            if (actionError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = actionError.orEmpty(),
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(modifier = Modifier.weight(1f)) {
                if (selectedTab == 0) {
                    when (val st = buildsState) {
                        CloudSyncUiState.Loading -> CenterLoading("جاري مزامنة سجلات البناء عبر السحابة...")
                        is CloudSyncUiState.Error -> CenterError(st.message)
                        is CloudSyncUiState.Success -> {
                            if (st.data.isEmpty()) {
                                CenterEmpty(
                                    title = "لا توجد عمليات بناء متزامنة بعد",
                                    subtitle = "ابدأ ببناء أي مشروع بالضغط على ▶ ليتم بث مراحل البناء وفحص المكتبات وسجلات المترجم هنا لحظة بلحظة."
                                )
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(bottom = 24.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(st.data, key = { it.id }) { record ->
                                        BuildSyncRecordCard(
                                            record = record,
                                            onDelete = {
                                                viewModel.deleteBuild(record.id) { actionError = it }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    when (val st = projectsState) {
                        CloudSyncUiState.Loading -> CenterLoading("جاري تحميل المشاريع المرتبطة بحسابك...")
                        is CloudSyncUiState.Error -> CenterError(st.message)
                        is CloudSyncUiState.Success -> {
                            if (st.data.isEmpty()) {
                                CenterEmpty(
                                    title = "لا توجد مشاريع مزامنة بعد",
                                    subtitle = "تتم مزامنة بيانات المشروع وحالة آخر بناء تلقائياً عند تنفيذ عملية بناء."
                                )
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(bottom = 24.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(st.data, key = { it.id }) { proj ->
                                        SyncedProjectCard(proj)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            containerColor = theme.surface,
            title = { Text("تسجيل الخروج من الحساب", color = theme.textPrimary) },
            text = {
                Text(
                    "سيتم إيقاف المزامنة السحابية للبريد $userEmail والعودة إلى شاشة تسجيل الدخول.",
                    color = theme.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    }
                ) {
                    Text("تأكيد الخروج", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("إلغاء", color = theme.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun BuildSyncRecordCard(
    record: BuildSyncRecord,
    onDelete: () -> Unit
) {
    val theme = LocalAppTheme.current
    var expandedLogs by remember { mutableStateOf(record.status == "BUILDING" || record.status == "VERIFYING_DEPS" || record.status == "FAILED") }

    val (statusLabel, statusColor) = when (record.status) {
        "SUCCESS" -> "نجح البناء" to Color(0xFF34D399)
        "FAILED" -> "فشل البناء" to Color(0xFFF87171)
        "VERIFYING_DEPS" -> "فحص المكتبات" to Color(0xFF38BDF8)
        "BUILDING" -> "جاري البناء..." to theme.accent
        else -> "في الانتظار" to theme.textSecondary
    }
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
    val timeText = remember(record.updatedAt) {
        record.updatedAt?.toDate()?.let { dateFormat.format(it) } ?: "الآن"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = theme.cardBackground,
        border = BorderStroke(1.dp, if (record.status == "BUILDING" || record.status == "VERIFYING_DEPS") statusColor.copy(alpha = 0.6f) else theme.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = record.projectName.ifBlank { record.projectId },
                            color = theme.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = theme.surface
                        ) {
                            Text(
                                text = record.buildType,
                                color = theme.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "$timeText • ${record.durationMs}ms",
                        color = theme.textTertiary,
                        fontSize = 11.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = statusLabel,
                            color = statusColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (record.status == "SUCCESS" || record.status == "FAILED") {
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "حذف السجل",
                                tint = theme.textTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { (record.progressPercent.coerceIn(0, 100)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = statusColor,
                trackColor = theme.surface
            )

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${record.currentStepIndex}/${record.totalSteps}: ${record.currentStepName}",
                    color = theme.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${record.progressPercent}%",
                    color = statusColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (record.verifiedDependencies.isNotEmpty() || record.failedDependencies.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (record.verifiedDependencies.isNotEmpty()) {
                        Text(
                            text = "✓ ${record.verifiedDependencies.size} مكتبة موثقة",
                            color = Color(0xFF34D399),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (record.failedDependencies.isNotEmpty()) {
                        Text(
                            text = "✗ ${record.failedDependencies.size} مكتبة فاشلة",
                            color = Color(0xFFF87171),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (record.errorMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF450A0A),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = record.errorMessage,
                        color = Color(0xFFFCA5A5),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            if (record.artifactName.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = theme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "الحزمة الناتجة: ${record.artifactName} (${formatBytesShort(record.artifactSizeBytes)})",
                            color = theme.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (record.artifactSha256.isNotBlank()) {
                            Text(
                                text = "SHA-256: ${record.artifactSha256}",
                                color = theme.textTertiary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (record.recentLogs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { expandedLogs = !expandedLogs }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "السجل المباشر (${record.recentLogs.size} سطر)",
                        color = theme.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = if (expandedLogs) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = theme.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = expandedLogs) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF0A0C10),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            record.recentLogs.takeLast(25).forEach { line ->
                                val lineColor = when {
                                    line.contains("[ERROR]", true) || line.contains("[FATAL]", true) || line.contains("✗") -> Color(0xFFF87171)
                                    line.contains("✓") || line.contains("SUCCESS", true) -> Color(0xFF34D399)
                                    else -> Color(0xFFCBD5E1)
                                }
                                Text(
                                    text = line,
                                    color = lineColor,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp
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
private fun SyncedProjectCard(project: SyncedProject) {
    val theme = LocalAppTheme.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = theme.cardBackground,
        border = BorderStroke(1.dp, theme.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name,
                    color = theme.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = project.packageName,
                    color = theme.textSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
                Text(
                    text = "${project.projectType} • SDK ${project.targetSdk} • ${project.dependenciesCount} حزمة",
                    color = theme.textTertiary,
                    fontSize = 11.sp
                )
            }
            val badgeColor = when (project.lastBuildStatus) {
                "SUCCESS" -> Color(0xFF34D399)
                "FAILED" -> Color(0xFFF87171)
                "BUILDING" -> theme.accent
                else -> theme.textSecondary
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeColor.copy(alpha = 0.16f)
            ) {
                Text(
                    text = project.lastBuildStatus,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun CenterLoading(message: String) {
    val theme = LocalAppTheme.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = theme.accent)
        Spacer(modifier = Modifier.height(12.dp))
        Text(message, color = theme.textSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun CenterError(message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(36.dp))
        Spacer(modifier = Modifier.height(8.dp))
        Text(message, color = Color(0xFFFCA5A5), fontSize = 13.sp)
    }
}

@Composable
private fun CenterEmpty(title: String, subtitle: String) {
    val theme = LocalAppTheme.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.CloudQueue, contentDescription = null, tint = theme.textTertiary, modifier = Modifier.size(44.dp))
        Spacer(modifier = Modifier.height(10.dp))
        Text(title, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Spacer(modifier = Modifier.height(6.dp))
        Text(subtitle, color = theme.textSecondary, fontSize = 12.sp)
    }
}

private fun formatBytesShort(bytes: Long): String = when {
    bytes >= 1_000_000L -> String.format(Locale.US, "%.2f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> String.format(Locale.US, "%.1f KB", bytes / 1_000.0)
    else -> "$bytes B"
}

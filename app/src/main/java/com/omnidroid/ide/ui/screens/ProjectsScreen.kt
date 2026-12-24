package com.omnidroid.ide.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.LocalAppTheme
import java.text.SimpleDateFormat
import java.util.*

fun projectTypeBadgeLabel(type: ProjectType): String = when (type) {
    ProjectType.ANDROIDX -> "AndroidX"
    ProjectType.COMPOSE -> "Compose"
    ProjectType.BOTTOM_NAV -> "BottomNav"
    ProjectType.NAV_DRAWER -> "Drawer"
    ProjectType.TABS_PAGER -> "Tabs"
    ProjectType.LOGIN_AUTH -> "Login"
    ProjectType.SETTINGS_APP -> "Notes"
    ProjectType.VIEW_BINDING -> "ViewBind"
    ProjectType.FLUTTER -> "Flutter"
    ProjectType.RUST_CLI -> "Rust"
    ProjectType.RUST_LIB -> "Crate"
    ProjectType.RUST_ANDROID -> "Rust JNI"
    ProjectType.LIBGDX -> "LibGDX"
    ProjectType.ADMOB -> "AdMob"
    ProjectType.SPLASH -> "Splash"
    ProjectType.GAME -> "Game"
    ProjectType.LIBRARY -> "Library"
    ProjectType.JAVA_APP -> "JavaApp"
    ProjectType.JAVA_LIB -> "JavaLib"
    ProjectType.EMPTY_ACTIVITY -> "Empty"
}

private val ProjectCardShape = RoundedCornerShape(18.dp)
private val ProjectIconShape = RoundedCornerShape(14.dp)
private val ProjectBadgeShape = RoundedCornerShape(6.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    projects: List<IdeProject>,
    onSelectProject: (IdeProject) -> Unit,
    onNavigateToTemplates: () -> Unit,
    onNavigateToGitClone: () -> Unit,
    onNavigateToImport: () -> Unit,
    onDeleteProject: (IdeProject) -> Unit,
    currentUserEmail: String? = null,
    onOpenCloudSync: (() -> Unit)? = null,
    onExportProjectZip: ((IdeProject) -> Unit)? = null,
    bottomBarClearance: Dp = 96.dp
) {
    val theme = LocalAppTheme.current
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var projectToDelete by remember { mutableStateOf<IdeProject?>(null) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(projects.isEmpty()) {
        if (projects.isEmpty()) {
            isSearchExpanded = false
            searchQuery = ""
        }
    }

    val filteredProjects = remember(projects, searchQuery) {
        if (searchQuery.isBlank()) projects
        else projects.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true)
        }
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val dateFormatter = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }
    val formattedDates = remember(projects) {
        projects.associate { it.id to dateFormatter.format(Date(it.createdAt)) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp)
    ) {
        // Unified transparent top header matching active app theme
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "المشاريع",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = theme.textPrimary,
                        fontSize = 22.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (!currentUserEmail.isNullOrBlank()) {
                            "${projects.size} مشاريع • $currentUserEmail"
                        } else {
                            "${projects.size} مشاريع محفوظة محلياً"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            actions = {
                if (projects.isNotEmpty() && !isSearchExpanded) {
                    IconButton(
                        onClick = { isSearchExpanded = true },
                        modifier = Modifier.testTag("projects_search_toggle_btn")
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = "بحث في المشاريع",
                            tint = theme.textPrimary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                if (onOpenCloudSync != null) {
                    IconButton(
                        onClick = onOpenCloudSync,
                        modifier = Modifier.testTag("projects_cloud_sync_btn")
                    ) {
                        Icon(
                            Icons.Default.CloudDone,
                            contentDescription = "مزامنة البناء السحابية",
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onNavigateToTemplates,
                    modifier = Modifier.testTag("projects_add_new_btn")
                ) {
                    Icon(
                        Icons.Default.AddCircle,
                        contentDescription = "New Project",
                        tint = theme.accent,
                        modifier = Modifier.size(28.dp)
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            )
        )

        // Expandable Pill Search Bar (replaces always-visible boxy bar)
        AnimatedVisibility(
            visible = isSearchExpanded && projects.isNotEmpty(),
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("بحث في المشاريع...", color = theme.textTertiary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = theme.accent)
                },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (searchQuery.isNotEmpty()) {
                                searchQuery = ""
                            } else {
                                isSearchExpanded = false
                            }
                        },
                        modifier = Modifier.testTag("projects_search_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق البحث", tint = theme.textSecondary)
                    }
                },
                shape = CircleShape,
                textStyle = TextStyle(color = theme.textPrimary, fontSize = 13.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = theme.accent,
                    unfocusedBorderColor = theme.cardBorder,
                    focusedContainerColor = theme.cardBackground,
                    unfocusedContainerColor = theme.cardBackground
                ),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .focusRequester(searchFocusRequester)
                    .testTag("search_projects_input")
            )
        }

        // Projects List or Empty State
        if (projects.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = bottomBarClearance),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF261D15)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = theme.accent,
                            modifier = Modifier.size(42.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "لا توجد مشاريع حتى الآن",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = theme.textPrimary,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "ستظهر هنا المشاريع الخاصة بك التي تنشئها من القوالب، أو تستوردها من هاتفك، أو تستنسخها من مستودع Git.",
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textSecondary,
                        textAlign = TextAlign.Center,
                        fontSize = 13.sp
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onNavigateToTemplates,
                            colors = ButtonDefaults.buttonColors(containerColor = theme.accent),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "القوالب",
                                color = theme.accentContent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = onNavigateToGitClone,
                            colors = ButtonDefaults.buttonColors(containerColor = theme.cardBackground),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "استنساخ Git",
                                color = theme.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = onNavigateToImport,
                            colors = ButtonDefaults.buttonColors(containerColor = theme.cardBackground),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "استيراد",
                                color = theme.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else if (filteredProjects.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = bottomBarClearance),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "لا توجد نتائج مطابقة للبحث",
                    color = theme.textSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = bottomBarClearance)
            ) {
                items(
                    items = filteredProjects,
                    key = { it.id },
                    contentType = { "project_card" }
                ) { proj ->
                    val dateFormatted = formattedDates[proj.id] ?: ""

                    Surface(
                        shape = ProjectCardShape,
                        color = theme.cardBackground,
                        border = BorderStroke(1.dp, theme.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectProject(proj) }
                            .testTag("project_item_${proj.name}")
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(ProjectIconShape)
                                        .background(Color(0xFF2E2419)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = proj.type.iconEmoji,
                                        fontSize = 22.sp
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = proj.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = theme.textPrimary,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            shape = ProjectBadgeShape,
                                            color = theme.accent.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = projectTypeBadgeLabel(proj.type),
                                                color = theme.accent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(3.dp))

                                    Text(
                                        text = proj.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = theme.textSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Spacer(modifier = Modifier.height(2.dp))

                                    Text(
                                        text = "تم التحديث: $dateFormatted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = theme.textTertiary,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (onExportProjectZip != null) {
                                    IconButton(
                                        onClick = { onExportProjectZip(proj) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("export_project_${proj.name}")
                                    ) {
                                        Icon(
                                            Icons.Default.IosShare,
                                            contentDescription = "تصدير المشروع كـ ZIP",
                                            tint = theme.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { projectToDelete = proj },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("delete_project_${proj.name}")
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "حذف المشروع",
                                        tint = Color(0xFFEF5350),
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

    // Delete Confirmation Dialog
    if (projectToDelete != null) {
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            containerColor = theme.surface,
            title = {
                Text("حذف المشروع", color = theme.textPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "هل أنت متأكد من رغبتك في حذف المشروع '${projectToDelete!!.name}' وجميع ملفاته المحلية نهائياً؟",
                    color = theme.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val p = projectToDelete!!
                        projectToDelete = null
                        onDeleteProject(p)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "حذف نهائي",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { projectToDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "إلغاء",
                        color = theme.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        )
    }
}

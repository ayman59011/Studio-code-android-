package com.omnidroid.ide.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.omnidroid.ide.dependencies.DependencyVerificationReport
import com.omnidroid.ide.dependencies.LibraryManager
import com.omnidroid.ide.dependencies.MavenArtifact
import com.omnidroid.ide.dependencies.RealDependencyResolver
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.ui.theme.IosColors
import kotlinx.coroutines.launch

@Composable
fun DependenciesModal(
    project: IdeProject,
    buildFile: IdeFile?,
    onDismiss: () -> Unit,
    onInjectDependency: (MavenArtifact) -> Unit,
    onUpdateVersion: (artifact: String, newVersion: String) -> Unit = { _, _ -> },
    onRemoveDependency: (artifact: String) -> Unit = {},
    onSyncProject: suspend () -> DependencyVerificationReport? = { null }
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var isSyncing by remember { mutableStateOf(false) }
    var syncReport by remember { mutableStateOf<DependencyVerificationReport?>(null) }
    val remoteVersionsMap = remember { mutableStateMapOf<String, List<String>>() }
    val versionFetchErrors = remember { mutableStateMapOf<String, String>() }
    val fetchingVersions = remember { mutableStateMapOf<String, Boolean>() }
    val coroutineScope = rememberCoroutineScope()

    val isFlutter = project.type == ProjectType.FLUTTER
    val isRust = project.type.isRustProject
    val categories = when {
        isRust -> listOf("All", "Serialization", "Async & Web", "CLI & Errors", "Android JNI")
        isFlutter -> listOf("All", "Flutter", "Networking", "Database")
        else -> listOf("All", "Compose UI", "Architecture", "Networking", "Database", "Classic UI")
    }

    val installedDeps = remember(buildFile?.content) {
        if (buildFile != null) LibraryManager.parseInstalledDependenciesWithVersions(buildFile) else emptyList()
    }

    val searchResults = remember(searchQuery, selectedCategory, isFlutter, isRust) {
        val all = LibraryManager.searchLibraries(searchQuery, isFlutter, isRust)
        if (selectedCategory == "All") all
        else all.filter { it.category == selectedCategory }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF101726),
            border = BorderStroke(1.dp, Color(0xFF233048)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 660.dp)
                .padding(6.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxSize()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = IosColors.Peach.copy(alpha = 0.2f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Widgets, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "إدارة التبعات والمكتبات",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xFF1E293B)
                                ) {
                                    Text(
                                        text = buildFile?.name ?: when {
                                            isRust -> "Cargo.toml"
                                            isFlutter -> "pubspec.yaml"
                                            else -> "build.gradle.kts"
                                        },
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFF80D8FF),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "التحقق الشبكي الفعلي من Maven و pub.dev و crates.io",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF90A4AE),
                                fontSize = 11.sp
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF90A4AE))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (activeTab == 0) IosColors.Peach else IosColors.CardBackground,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeTab = 0 }
                            .testTag("tab_installed_deps")
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Inventory2,
                                contentDescription = null,
                                tint = if (activeTab == 0) Color.Black else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "المثبتة والإصدارات (${installedDeps.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (activeTab == 0) Color.Black else Color.White
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (activeTab == 1) IosColors.Peach else IosColors.CardBackground,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeTab = 1 }
                            .testTag("tab_browse_deps")
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.AddCircleOutline,
                                contentDescription = null,
                                tint = if (activeTab == 1) Color.Black else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "إضافة مكتبة جديدة",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (activeTab == 1) Color.Black else Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (activeTab == 0) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF162032),
                        border = BorderStroke(1.dp, Color(0xFF233550)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "فحص ومزامنة المستودعات فعلياً",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "يفحص ملفات .pom و pub.dev و crates.io عبر الشبكة",
                                    fontSize = 10.sp,
                                    color = Color(0xFF90A4AE)
                                )
                            }

                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        isSyncing = true
                                        syncReport = onSyncProject()
                                        isSyncing = false
                                    }
                                },
                                enabled = !isSyncing,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("sync_gradle_button")
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                } else {
                                    Icon(Icons.Default.Sync, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text("فحص ومزامنة", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    AnimatedVisibility(visible = syncReport != null) {
                        syncReport?.let { rep ->
                            val isOk = rep.isAllVerified
                            val bg = if (isOk) Color(0xFF00E676).copy(alpha = 0.16f) else Color(0xFFFF5252).copy(alpha = 0.16f)
                            val fg = if (isOk) Color(0xFF00E676) else Color(0xFFFF8A80)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = bg,
                                border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            if (isOk) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = fg,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isOk) {
                                                "تم التحقق فعلياً من ${rep.verified.size} مكتبة (${rep.durationMs}ms)"
                                            } else {
                                                "فشل التحقق من ${rep.failed.size} مكتبة (${rep.verified.size} ناجحة)"
                                            },
                                            color = fg,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (rep.failed.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        rep.failed.forEach { f ->
                                            Text(
                                                text = "• ${f.coordinate}: ${f.reason}",
                                                color = Color(0xFFFFCDD2),
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (installedDeps.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Inbox, contentDescription = null, tint = Color(0xFF546E7A), modifier = Modifier.size(40.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("لا توجد تبعات معرّفة في هذا الملف", color = Color(0xFF90A4AE), fontSize = 12.sp)
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(installedDeps, key = { it.rawCoordinate }) { dep ->
                                val key = "${dep.group}:${dep.artifact}"
                                val versions = (listOf(dep.currentVersion) + (remoteVersionsMap[key] ?: emptyList())).distinct()
                                val isLoadingVer = fetchingVersions[key] == true
                                val verError = versionFetchErrors[key]

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = IosColors.Surface,
                                    border = BorderStroke(1.dp, Color(0xFF233048)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = dep.artifact,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                                Text(
                                                    text = dep.group,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color(0xFF90A4AE),
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFF80D8FF).copy(alpha = 0.2f),
                                                border = BorderStroke(1.dp, Color(0xFF80D8FF).copy(alpha = 0.5f))
                                            ) {
                                                Text(
                                                    text = if (dep.currentVersion == "BOM-managed") "BOM" else "v${dep.currentVersion}",
                                                    color = Color(0xFF80D8FF),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(6.dp))

                                            IconButton(
                                                onClick = { onRemoveDependency(dep.artifact) },
                                                modifier = Modifier.testTag("remove_dep_${dep.artifact}")
                                            ) {
                                                Icon(
                                                    Icons.Default.DeleteOutline,
                                                    contentDescription = "Remove",
                                                    tint = Color(0xFFFF5252),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "الإصدارات المنشورة في المستودع:",
                                                fontSize = 10.sp,
                                                color = Color(0xFF78909C),
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            TextButton(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        fetchingVersions[key] = true
                                                        versionFetchErrors.remove(key)
                                                        val res = RealDependencyResolver.fetchAvailableVersions(
                                                            group = dep.group,
                                                            artifact = dep.artifact,
                                                            isFlutter = dep.isFlutter,
                                                            isRust = dep.isRust
                                                        )
                                                        fetchingVersions[key] = false
                                                        res.onSuccess { list ->
                                                            remoteVersionsMap[key] = list
                                                        }.onFailure { err ->
                                                            versionFetchErrors[key] = err.message ?: "فشل جلب الإصدارات من المستودع"
                                                        }
                                                    }
                                                },
                                                enabled = !isLoadingVer,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.height(26.dp)
                                            ) {
                                                if (isLoadingVer) {
                                                    CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = IosColors.Peach)
                                                } else {
                                                    Text("جلب الإصدارات الحية", fontSize = 10.sp, color = IosColors.Peach)
                                                }
                                            }
                                        }

                                        if (verError != null) {
                                            Text(
                                                text = verError,
                                                color = Color(0xFFFF8A80),
                                                fontSize = 10.sp
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(4.dp))
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(versions) { ver ->
                                                val isCurrent = ver == dep.currentVersion
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = if (isCurrent) IosColors.Peach else Color(0xFF1E2838),
                                                    modifier = Modifier.clickable {
                                                        if (!isCurrent && dep.currentVersion != "BOM-managed") {
                                                            onUpdateVersion(dep.artifact, ver)
                                                        }
                                                    }
                                                ) {
                                                    Text(
                                                        text = if (isCurrent) "✓ $ver" else ver,
                                                        color = if (isCurrent) Color.Black else Color(0xFFCFD8DC),
                                                        fontSize = 10.sp,
                                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                        fontFamily = FontFamily.Monospace,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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

                if (activeTab == 1) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("بحث في المكتبات (مثل coil, room, retrofit)...", color = Color(0xFF546E7A), fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF90A4AE)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = null, tint = Color(0xFF90A4AE))
                                }
                            }
                        },
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 11.sp),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("search_dependency_field")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(categories) { cat ->
                            val isSelected = selectedCategory == cat
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) IosColors.Peach else IosColors.CardBackground,
                                modifier = Modifier.clickable { selectedCategory = cat }
                            ) {
                                Text(
                                    text = cat,
                                    style = androidx.compose.ui.text.TextStyle(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) Color.Black else Color.White
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    var customCoordinate by remember { mutableStateOf("") }
                    var customError by remember { mutableStateOf<String?>(null) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customCoordinate,
                            onValueChange = {
                                customCoordinate = it
                                customError = null
                            },
                            placeholder = {
                                Text(
                                    if (isRust) "crate:version أو crate = version..." else "group:artifact:version...",
                                    color = Color(0xFF546E7A),
                                    fontSize = 10.sp
                                )
                            },
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 10.sp, fontFamily = FontFamily.Monospace),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = {
                                val art = LibraryManager.createCustomArtifact(customCoordinate, isRustProject = isRust)
                                if (art != null) {
                                    onInjectDependency(art)
                                    customCoordinate = ""
                                } else {
                                    customError = if (isRust) {
                                        "أدخل اسم الحزمة والإصدار مثل: serde:1.0.217"
                                    } else {
                                        "أدخل الإحداثيات كاملة بصيغة group:artifact:version"
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text("إضافة مخصصة", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (customError != null) {
                        Text(customError!!, color = Color(0xFFFF8A80), fontSize = 10.sp)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(searchResults) { artifact ->
                            val isInstalled = installedDeps.any { it.artifact == artifact.artifactId }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = IosColors.Surface,
                                border = BorderStroke(1.dp, Color(0xFF233048)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = artifact.artifactId,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "${artifact.groupId} : v${artifact.version}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFF80D8FF),
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }

                                        if (isInstalled) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = Color(0xFF00E676).copy(alpha = 0.2f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(12.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("مثبتة", color = Color(0xFF00E676), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        } else {
                                            Button(
                                                onClick = { onInjectDependency(artifact) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .height(32.dp)
                                                    .testTag("add_dep_${artifact.artifactId}"),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("إضافة", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = artifact.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFCFD8DC),
                                        fontSize = 11.sp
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

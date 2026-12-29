package com.omnidroid.ide.sdk

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.omnidroid.ide.ui.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SdkPackageManagerScreen(
    packageManager: SdkPackageManager,
    onBackClick: () -> Unit,
    bottomBarClearance: Dp = 96.dp
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    val definitions by packageManager.definitions.collectAsState()
    val installedMap by packageManager.installedPackages.collectAsState()
    val activeDownloads by packageManager.activeDownloads.collectAsState()
    val downloadErrors by packageManager.downloadErrors.collectAsState()

    var selectedFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var showCustomPackageDialog by remember { mutableStateOf(false) }
    var customUrlPackageTarget by remember { mutableStateOf<SdkPackageDefinition?>(null) }
    var customUrlInput by remember { mutableStateOf("") }
    var importTargetPackage by remember { mutableStateOf<SdkPackageDefinition?>(null) }
    var showImportTargetSelector by remember { mutableStateOf(false) }
    var inspectedDetails by remember { mutableStateOf<PackageDiskDetails?>(null) }

    val totalBytes = remember(installedMap) {
        installedMap.values.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }
    val formattedTotal = remember(totalBytes) { packageManager.formatDiskSize(totalBytes) }
    var prerequisiteCheck by remember {
        mutableStateOf(
            BuildPrerequisiteCheck(
                isReady = installedMap.containsKey("android_sdk") &&
                    installedMap.containsKey("kotlin_compiler") &&
                    installedMap.containsKey("java_jdk"),
                missingPackages = listOf("android_sdk", "kotlin_compiler", "java_jdk")
                    .filter { !installedMap.containsKey(it) },
                statusSummary = "",
                installedPackageIds = installedMap.keys,
                sdkDiskBytes = totalBytes
            )
        )
    }
    LaunchedEffect(installedMap) {
        prerequisiteCheck = withContext(Dispatchers.IO) {
            packageManager.validateBuildPrerequisites()
        }
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val essentialDefs = remember(definitions) { definitions.filter { it.isEssentialForBuild } }
    val missingEssentialDefs = remember(essentialDefs, installedMap) {
        essentialDefs.filter { !installedMap.containsKey(it.id) }
    }
    val filteredList = remember(definitions, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        definitions.filter { def ->
            val matchesCat = when (selectedFilter) {
                "ESSENTIAL" -> def.isEssentialForBuild
                "ANDROID" -> def.type == SdkPackageType.ANDROID_SDK || def.type == SdkPackageType.ANDROID_TOOLS || def.type == SdkPackageType.NATIVE_NDK
                "JETPACK" -> def.type == SdkPackageType.ANDROIDX_JETPACK
                "JAVA_KOTLIN" -> def.type == SdkPackageType.JAVA_JDK || def.type == SdkPackageType.KOTLIN_COMPILER
                "TOOLS_GRADLE" -> def.type == SdkPackageType.GRADLE || def.type == SdkPackageType.XML_TOOLS
                "FLUTTER" -> def.type == SdkPackageType.FLUTTER_DART
                "RUST" -> def.type == SdkPackageType.RUST_TOOLCHAIN
                else -> true
            }
            val matchesSearch = q.isEmpty() ||
                def.id.lowercase().contains(q) ||
                def.name.lowercase().contains(q) ||
                def.arabicTitle.lowercase().contains(q) ||
                def.description.lowercase().contains(q)
            matchesCat && matchesSearch
        }
    }

    val archivePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val target = importTargetPackage
        if (uri != null && target != null) {
            scope.launch(Dispatchers.Main) {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val fileName = resolveDisplayName(context, uri) ?: "${target.id}.zip"
                        val tempFile = File(context.cacheDir, "sdk_import_${System.currentTimeMillis()}_$fileName")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                        } ?: throw IllegalStateException("تعذر قراءة الملف المختار")
                        try {
                            packageManager.importLocalSdkArchive(target.id, target.defaultVersion, tempFile).getOrThrow()
                        } finally {
                            tempFile.delete()
                        }
                    }
                }
                res.onSuccess { rec ->
                    Toast.makeText(
                        context,
                        "تم استيراد ${target.arabicTitle} (${packageManager.formatDiskSize(rec.sizeBytes)}) بنجاح",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(context, "فشل الاستيراد: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        importTargetPackage = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "مدير حزم SDK وأدوات البناء",
                        color = theme.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Android, AndroidX, Java, Kotlin, NDK, Rust & Flutter",
                        color = theme.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع",
                        tint = theme.accent
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = {
                        scope.launch(Dispatchers.Main) {
                            val check = withContext(Dispatchers.IO) {
                                packageManager.refreshInstalledDiskSizes()
                                packageManager.validateBuildPrerequisites()
                            }
                            prerequisiteCheck = check
                            Toast.makeText(context, check.statusSummary, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.testTag("sdk_validate_and_refresh_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.FactCheck,
                        contentDescription = "فحص الجاهزية والحجم الفعلي",
                        tint = Color(0xFF4CAF50)
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            )
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = bottomBarClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Storage, Security Path & Build Readiness Summary Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1611)),
                    border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(Color(0xFF2E261D)))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .background(Color(0xFFFFA756).copy(alpha = 0.15f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Storage,
                                        contentDescription = null,
                                        tint = Color(0xFFFFA756),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "الحجم الفعلي على الذاكرة الداخلية",
                                        color = Color(0xFFA69888),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$formattedTotal • ${installedMap.size}/${definitions.size} حزم",
                                        color = Color(0xFFFFF8F0),
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (prerequisiteCheck.isReady) Color(0xFF1B3820) else Color(0xFF3E2216),
                                border = BorderStroke(
                                    1.dp,
                                    if (prerequisiteCheck.isReady) Color(0xFF4CAF50) else Color(0xFFFFA756)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (prerequisiteCheck.isReady) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = if (prerequisiteCheck.isReady) Color(0xFF4CAF50) else Color(0xFFFFA756),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (prerequisiteCheck.isReady) "جاهز للبناء" else "تنقص حزم",
                                        color = if (prerequisiteCheck.isReady) Color(0xFF81C784) else Color(0xFFFFCC80),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF120F0C),
                            border = BorderStroke(1.dp, Color(0xFF282119)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = Color(0xFF81C784),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "مسار الحفظ الآمن: files/sdk_packages/",
                                    color = Color(0xFFC4B8A8),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        scope.launch(Dispatchers.Main) {
                                            val formatted = withContext(Dispatchers.IO) {
                                                packageManager.refreshInstalledDiskSizes()
                                                packageManager.formatDiskSize(packageManager.getTotalDiskUsageBytes())
                                            }
                                            Toast.makeText(
                                                context,
                                                "تم فحص الحجم الفعلي: $formatted",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 32.dp)
                                ) {
                                    Text(
                                        text = "فحص الحجم",
                                        color = Color(0xFFFFA756),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (missingEssentialDefs.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF291B12),
                                border = BorderStroke(1.dp, Color(0xFFFFA756).copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "حزم أساسية ناقصة للتجميع (${missingEssentialDefs.size}): ${missingEssentialDefs.joinToString("، ") { it.id }}",
                                        color = Color(0xFFFFCC80),
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp
                                    )
                                    Button(
                                        onClick = {
                                            missingEssentialDefs.forEach { def ->
                                                if (!activeDownloads.containsKey(def.id)) {
                                                    packageManager.installPackage(def.id, def.defaultVersion)
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                            .testTag("install_missing_essentials_btn"),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFA756))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DownloadForOffline,
                                            contentDescription = null,
                                            tint = Color(0xFF14100C),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "تنزيل الحزم الأساسية الناقصة (${missingEssentialDefs.size})",
                                            color = Color(0xFF14100C),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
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
                                onClick = { showImportTargetSelector = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("import_local_sdk_btn"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFF3D3226)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderZip,
                                    contentDescription = null,
                                    tint = Color(0xFF81C784),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "استيراد أرشيف محلي",
                                    color = Color(0xFF81C784),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = { showCustomPackageDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("add_custom_sdk_url_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF261F17)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddLink,
                                    contentDescription = null,
                                    tint = Color(0xFFFFA756),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "إضافة عبر رابط",
                                    color = Color(0xFFFFA756),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 2. Search bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "ابحث عن حزمة (Android SDK, Kotlin, Rust, Cargo, Flutter...)",
                            color = Color(0xFF8E8070),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFFFFA756))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "مسح البحث", tint = Color(0xFFA69888))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFFFA756),
                        unfocusedBorderColor = Color(0xFF2E261D),
                        focusedContainerColor = Color(0xFF17130F),
                        unfocusedContainerColor = Color(0xFF17130F),
                        focusedTextColor = Color(0xFFFFF8F0),
                        unfocusedTextColor = Color(0xFFFFF8F0)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sdk_search_input")
                )
            }

            // 3. Category Filter Row (single-line text chips)
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val filters = remember(definitions.size) {
                        listOf(
                            "ALL" to "الكل (${definitions.size})",
                            "ESSENTIAL" to "المطلوبة للتجميع",
                            "ANDROID" to "Android & NDK",
                            "JETPACK" to "AndroidX & Compose",
                            "JAVA_KOTLIN" to "Java & Kotlin",
                            "RUST" to "Rust & Cargo",
                            "TOOLS_GRADLE" to "Gradle & AAPT2",
                            "FLUTTER" to "Flutter & Dart"
                        )
                    }
                    items(
                        items = filters,
                        key = { it.first },
                        contentType = { "sdk_filter_chip" }
                    ) { (key, label) ->
                        val isSelected = selectedFilter == key
                        Surface(
                            onClick = { selectedFilter = key },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Color(0xFFFFA756) else Color(0xFF1B1611),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Color(0xFFFFA756) else Color(0xFF2E261D)
                            ),
                            modifier = Modifier.heightIn(min = 38.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) Color(0xFF14100C) else Color(0xFFC4B8A8),
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            if (filteredList.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF17130F))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.SearchOff, contentDescription = null, tint = Color(0xFFA69888), modifier = Modifier.size(34.dp))
                            Text("لا توجد حزم مطابقة للبحث", color = Color(0xFFFFF8F0), fontWeight = FontWeight.Bold)
                            Text("جرّب تغيير الفلتر أو البحث بكلمة أخرى", color = Color(0xFFA69888), fontSize = 12.sp)
                        }
                    }
                }
            }

            items(
                items = filteredList,
                key = { it.id },
                contentType = { "sdk_card" }
            ) { def ->
                val installed = installedMap[def.id]
                val downloadProgress = activeDownloads[def.id]
                val errorText = downloadErrors[def.id]
                var selectedVersion by remember(def.id) {
                    mutableStateOf(installed?.version ?: def.defaultVersion)
                }
                var showVersionDropdown by remember { mutableStateOf(false) }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sdk_card_${def.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF17130F)),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = SolidColor(
                            when {
                                errorText != null -> Color(0xFFEF4444)
                                installed != null -> Color(0xFF384A30)
                                def.isEssentialForBuild -> Color(0xFF473422)
                                else -> Color(0xFF26201A)
                            }
                        )
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val icon = when (def.type) {
                                    SdkPackageType.JAVA_JDK -> Icons.Default.Coffee
                                    SdkPackageType.KOTLIN_COMPILER -> Icons.Default.Code
                                    SdkPackageType.ANDROID_SDK -> Icons.Default.Android
                                    SdkPackageType.ANDROID_TOOLS -> Icons.Default.Build
                                    SdkPackageType.ANDROIDX_JETPACK -> Icons.Default.Layers
                                    SdkPackageType.NATIVE_NDK -> Icons.Default.Memory
                                    SdkPackageType.GRADLE -> Icons.Default.Construction
                                    SdkPackageType.FLUTTER_DART -> Icons.Default.Widgets
                                    SdkPackageType.RUST_TOOLCHAIN -> Icons.Default.SettingsApplications
                                    SdkPackageType.XML_TOOLS -> Icons.Default.IntegrationInstructions
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(Color(0xFF261F17), RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = Color(0xFFFFA756),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = def.arabicTitle,
                                        color = Color(0xFFFFF8F0),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${def.name} • [${def.id}]",
                                        color = Color(0xFFA69888),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (downloadProgress != null) {
                                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF3E2812)) {
                                        Text(
                                            text = if (downloadProgress.isExtracting) "جاري التجهيز..." else "جاري التنزيل",
                                            color = Color(0xFFFFB74D),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                } else if (installed != null) {
                                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF1B3820)) {
                                        Text(
                                            text = "مثبّت (${packageManager.formatDiskSize(installed.sizeBytes)})",
                                            color = Color(0xFF81C784),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF241D17)) {
                                        Text(
                                            text = if (def.isEssentialForBuild) "مطلوب للتجميع" else "اختياري",
                                            color = if (def.isEssentialForBuild) Color(0xFFFFB74D) else Color(0xFF9E9285),
                                            fontSize = 10.sp,
                                            fontWeight = if (def.isEssentialForBuild) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = def.description,
                            color = Color(0xFFC4B8A8),
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )

                        val versionOpt = def.versions.find { it.version == selectedVersion } ?: def.versions.first()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                Surface(
                                    onClick = { showVersionDropdown = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF221B14),
                                    border = BorderStroke(1.dp, Color(0xFF382F24))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = selectedVersion,
                                            color = Color(0xFFFFF8F0),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = "اختر الإصدار",
                                            tint = Color(0xFFFFA756),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = showVersionDropdown,
                                    onDismissRequest = { showVersionDropdown = false },
                                    modifier = Modifier.background(Color(0xFF1E1812))
                                ) {
                                    def.versions.forEach { opt ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = opt.version + if (opt.isRecommended) " (موصى به)" else "",
                                                        color = if (opt.version == selectedVersion) Color(0xFFFFA756) else Color(0xFFFFF8F0),
                                                        fontSize = 13.sp,
                                                        fontWeight = if (opt.version == selectedVersion) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                    Text(
                                                        text = "الحجم المتوقع: ~${opt.formatSize()} • ${opt.releaseNotes}",
                                                        color = Color(0xFFA69888),
                                                        fontSize = 11.sp
                                                    )
                                                }
                                            },
                                            onClick = {
                                                selectedVersion = opt.version
                                                showVersionDropdown = false
                                            }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // Live actual size pill + inspect button right beside the version selector
                            Surface(
                                onClick = {
                                    scope.launch(Dispatchers.Main) {
                                        val details = withContext(Dispatchers.IO) {
                                            packageManager.inspectPackageDiskDetails(def.id)
                                        }
                                        if (details != null) {
                                            inspectedDetails = details
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "الحجم المتوقع للتحميل: ~${versionOpt.formatSize()} (${versionOpt.additionalUrls.size + 1} ملف)",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (installed != null) Color(0xFF142718) else Color(0xFF211A14),
                                border = BorderStroke(
                                    1.dp,
                                    if (installed != null) Color(0xFF4CAF50).copy(alpha = 0.5f) else Color(0xFF382F24)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PieChart,
                                        contentDescription = "معرفة الحجم الفعلي",
                                        tint = if (installed != null) Color(0xFF81C784) else Color(0xFFFFA756),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = installed?.let { "فعلي: ${packageManager.formatDiskSize(it.sizeBytes)}" }
                                            ?: "الحجم: ~${versionOpt.formatSize()}",
                                        color = if (installed != null) Color(0xFF81C784) else Color(0xFFFFA756),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (downloadProgress != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { downloadProgress.progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = Color(0xFFFFA756),
                                    trackColor = Color(0xFF2E2419)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = downloadProgress.statusText,
                                        color = Color(0xFFC4B8A8),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${(downloadProgress.progress * 100).toInt()}%",
                                        color = Color(0xFFFFA756),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (installed != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF121813),
                                border = BorderStroke(1.dp, Color(0xFF27382A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "المسار: files/${installed.installPath.substringAfter("files/")}",
                                        color = Color(0xFF81C784),
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${installed.fileCount} ملف (${installed.jarCount} JAR)",
                                        color = Color(0xFFA5D6A7),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        if (errorText != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF450A0A),
                                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                                    Text(text = errorText, color = Color(0xFFFEE2E2), fontSize = 11.sp)
                                }
                            }
                        }

                        // Action Buttons Row — STRICTLY single-line button text!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (installed == null) {
                                Button(
                                    onClick = { packageManager.installPackage(def.id, selectedVersion) },
                                    enabled = downloadProgress == null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("download_pkg_${def.id}"),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFA756)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF14100C), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "تحميل وتثبيت",
                                        color = Color(0xFF14100C),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { packageManager.installPackage(def.id, selectedVersion) },
                                    enabled = downloadProgress == null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFA756)),
                                    border = BorderStroke(1.dp, Color(0xFFFFA756)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFFFFA756), modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "تحديث الحزمة",
                                        color = Color(0xFFFFA756),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        packageManager.uninstallPackage(def.id) {
                                            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "حذف",
                                        color = Color(0xFFFF5252),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    importTargetPackage = def
                                    archivePickerLauncher.launch(arrayOf("application/zip", "application/java-archive", "application/octet-stream", "*/*"))
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.UploadFile,
                                    contentDescription = "استيراد أرشيف محلي",
                                    tint = Color(0xFF81C784),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    customUrlPackageTarget = def
                                    customUrlInput = installed?.customUrlUsed ?: versionOpt.downloadUrl
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = "رابط مخصص",
                                    tint = Color(0xFFA69888),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    // Actual Disk Details Inspector Dialog
    if (inspectedDetails != null) {
        val det = inspectedDetails!!
        AlertDialog(
            onDismissRequest = { inspectedDetails = null },
            containerColor = Color(0xFF1C1712),
            title = {
                Text(
                    text = "فحص الحجم الفعلي والمسار",
                    color = Color(0xFFFFF8F0),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المعرّف: ${det.packageId}", color = Color(0xFFFFA756), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "الحجم الفعلي: ${packageManager.formatDiskSize(det.actualBytes)} (${det.actualBytes} bytes)",
                        color = Color(0xFF81C784),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text("عدد الملفات المستخرجة: ${det.fileCount} ملف", color = Color(0xFFC4B8A8), fontSize = 12.sp)
                    Text("مكتبات JAR المفهرسة: ${det.jarCount} مكتبة", color = Color(0xFFC4B8A8), fontSize = 12.sp)
                    if (det.hasAndroidJar) {
                        Text("✓ ملف android.jar الأساسي موجود وصالح", color = Color(0xFF4CAF50), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF120F0C),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = det.path,
                            color = Color(0xFFA69888),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedDetails = null }) {
                    Text("إغلاق", color = Color(0xFFFFA756), maxLines = 1, softWrap = false)
                }
            }
        )
    }

    // Select package slot before importing a local .zip/.jar/.aar archive
    if (showImportTargetSelector) {
        Dialog(onDismissRequest = { showImportTargetSelector = false }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1712))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "اختر الحزمة المستهدفة للاستيراد (.zip / .jar / .aar)",
                        color = Color(0xFFFFF8F0),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(definitions, key = { it.id }) { def ->
                            OutlinedButton(
                                onClick = {
                                    importTargetPackage = def
                                    showImportTargetSelector = false
                                    archivePickerLauncher.launch(arrayOf("application/zip", "application/java-archive", "application/octet-stream", "*/*"))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF382F24))
                            ) {
                                Text(
                                    text = "${def.arabicTitle} (${def.id})",
                                    color = Color(0xFFFFF8F0),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showImportTargetSelector = false }) {
                            Text("إلغاء", color = Color(0xFFA69888), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    if (customUrlPackageTarget != null) {
        val target = customUrlPackageTarget!!
        Dialog(onDismissRequest = { customUrlPackageTarget = null }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1712))
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "رابط مخصص لحزمة ${target.arabicTitle}",
                        color = Color(0xFFFFF8F0),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = customUrlInput,
                        onValueChange = { customUrlInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false,
                        maxLines = 3,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp),
                        placeholder = { Text("https://example.com/custom-package.zip", color = Color(0xFF7A6E62)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFFFA756),
                            unfocusedBorderColor = Color(0xFF382F24)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { customUrlPackageTarget = null }) {
                            Text("إلغاء", color = Color(0xFFA69888), maxLines = 1, softWrap = false)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val url = customUrlInput.trim()
                                if (url.startsWith("http://") || url.startsWith("https://")) {
                                    packageManager.installPackage(
                                        packageId = target.id,
                                        selectedVersion = target.defaultVersion,
                                        customUrl = url
                                    )
                                    customUrlPackageTarget = null
                                } else {
                                    Toast.makeText(context, "يرجى إدخال رابط يبدأ بـ http:// أو https://", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFA756))
                        ) {
                            Text(
                                text = "تحميل وتثبيت",
                                color = Color(0xFF14100C),
                                fontWeight = FontWeight.Bold,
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

    if (showCustomPackageDialog) {
        var pkgName by remember { mutableStateOf("") }
        var pkgVersion by remember { mutableStateOf("1.0.0") }
        var pkgUrl by remember { mutableStateOf("") }
        var pkgSizeMb by remember { mutableStateOf("50") }

        Dialog(onDismissRequest = { showCustomPackageDialog = false }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1712))
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("إضافة حزمة خارجية جديدة", color = Color(0xFFFFF8F0), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = pkgName,
                        onValueChange = { pkgName = it },
                        label = { Text("اسم الحزمة", color = Color(0xFFA69888)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFFFA756))
                    )
                    OutlinedTextField(
                        value = pkgVersion,
                        onValueChange = { pkgVersion = it },
                        label = { Text("الإصدار", color = Color(0xFFA69888)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFFFA756))
                    )
                    OutlinedTextField(
                        value = pkgUrl,
                        onValueChange = { pkgUrl = it },
                        label = { Text("رابط التحميل المباشر (HTTPS)", color = Color(0xFFA69888)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false,
                        maxLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFFFA756))
                    )
                    OutlinedTextField(
                        value = pkgSizeMb,
                        onValueChange = { pkgSizeMb = it },
                        label = { Text("الحجم التقديري (MB)", color = Color(0xFFA69888)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFFFA756))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showCustomPackageDialog = false }) {
                            Text("إلغاء", color = Color(0xFFA69888), maxLines = 1, softWrap = false)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (pkgName.isNotBlank() && (pkgUrl.trim().startsWith("http://") || pkgUrl.trim().startsWith("https://"))) {
                                    val sizeBytes = (pkgSizeMb.toLongOrNull() ?: 50L) * 1_000_000L
                                    val id = "custom_" + pkgName.lowercase().replace("\\s+".toRegex(), "_")
                                    packageManager.addCustomPackage(
                                        id = id,
                                        name = pkgName,
                                        arabicTitle = pkgName,
                                        type = SdkPackageType.XML_TOOLS,
                                        version = pkgVersion,
                                        downloadUrl = pkgUrl.trim(),
                                        sizeBytes = sizeBytes
                                    )
                                    showCustomPackageDialog = false
                                } else {
                                    Toast.makeText(context, "يرجى إدخال اسم الحزمة ورابط HTTPS صحيح", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFA756))
                        ) {
                            Text(
                                text = "إضافة",
                                color = Color(0xFF14100C),
                                fontWeight = FontWeight.Bold,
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

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }.getOrNull()
}

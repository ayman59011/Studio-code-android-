package com.omnidroid.ide.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.templates.PredefinedTemplate
import com.omnidroid.ide.templates.ProjectTemplatesViewModel
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.IosHeaderBar
import com.omnidroid.ide.ui.theme.LocalAppTheme
import kotlin.math.absoluteValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val TEMPLATE_API_LEVEL_REGEX = Regex("""API (\d+)""")

data class TemplateItem(
    val id: String,
    val title: String,
    val type: ProjectType,
    val iconType: String,
    val supportsJava: Boolean = true,
    val supportsKotlin: Boolean = true,
    val defaultLanguage: String = "Kotlin"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(
    templatesViewModel: ProjectTemplatesViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    templatesViewMode: String = "GRID",
    onChangeTemplatesViewMode: ((String) -> Unit)? = null,
    onProjectCreated: (project: IdeProject, files: List<IdeFile>) -> Unit,
    onBack: () -> Unit,
    bottomBarClearance: Dp = 96.dp
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val selectedCategory by templatesViewModel.selectedCategory.collectAsState()
    val searchQuery by templatesViewModel.searchQuery.collectAsState()
    val categories = templatesViewModel.categories

    val templates = remember(selectedCategory, searchQuery) {
        templatesViewModel.getFilteredTemplates()
    }
    val supportedLanguagesMap = remember(templates) {
        templates.associate { it.id to templatesViewModel.supportedLanguages(it) }
    }

    var activeViewMode by remember(templatesViewMode) { mutableStateOf(templatesViewMode) }
    val isGlassCarouselMode = activeViewMode == "GLASS_CAROUSEL"
    var detailsModalTemplate by remember { mutableStateOf<PredefinedTemplate?>(null) }

    val chipRowState = androidx.compose.foundation.lazy.rememberLazyListState()
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    var isSearchExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    var selectedTemplate by remember { mutableStateOf<PredefinedTemplate?>(null) }

    val defaultProjectsDir = remember(context) {
        runCatching { File(context.filesDir, "projects").canonicalPath }
            .getOrElse { File(context.filesDir, "projects").absolutePath.replace("//", "/") }
    }

    val allSupportedSdks = remember {
        listOf(
            "Android 16 (API 36 - Baklava)",
            "Android 15 (API 35 - Vanilla Ice Cream)",
            "Android 14.0 (API 34 - Upside Down Cake)",
            "Android 13.0 (API 33 - Tiramisu)",
            "Android 12L (API 32 - Sv2)",
            "Android 12.0 (API 31 - Snow Cone)",
            "Android 11.0 (API 30 - Red Velvet Cake)",
            "Android 10.0 (API 29 - Quince Tart)",
            "Android 9.0 (API 28 - Pie)",
            "Android 8.1 (API 27 - Oreo MR1)",
            "Android 8.0 (API 26 - Oreo)",
            "Android 7.1 (API 25 - Nougat MR1)",
            "Android 7.0 (API 24 - Nougat)",
            "Android 6.0 (API 23 - Marshmallow)",
            "Android 5.1 (API 22 - Lollipop MR1)",
            "Android 5.0 (API 21 - Lollipop)",
            "Android 4.4W (API 20 - KitKat Wear)",
            "Android 4.4 (API 19 - KitKat)",
            "Android 4.3 (API 18 - Jelly Bean MR2)",
            "Android 4.2 (API 17 - Jelly Bean MR1)",
            "Android 4.1 (API 16 - Jelly Bean)",
            "Android 4.0.3 (API 15 - Ice Cream Sandwich MR1)",
            "Android 4.0 (API 14 - Ice Cream Sandwich)",
            "Android 3.2 (API 13 - Honeycomb MR2)",
            "Android 3.1 (API 12 - Honeycomb MR1)",
            "Android 3.0 (API 11 - Honeycomb)",
            "Android 2.3.3 (API 10 - Gingerbread MR1)",
            "Android 2.3 (API 9 - Gingerbread)",
            "Android 2.2 (API 8 - Froyo)",
            "Android 2.1 (API 7 - Eclair MR1)",
            "Android 2.0.1 (API 6 - Eclair 0.1)",
            "Android 2.0 (API 5 - Eclair)",
            "Android 1.6 (API 4 - Donut)"
        )
    }

    // Step 2 Configuration Fields — MUST start blank for manual user input!
    var appName by remember { mutableStateOf("") }
    var packageName by remember { mutableStateOf("") }
    var appNameTouched by remember { mutableStateOf(false) }
    var packageNameTouched by remember { mutableStateOf(false) }
    var hasAttemptedSubmit by remember { mutableStateOf(false) }
    val saveLocation = defaultProjectsDir
    var language by remember { mutableStateOf("Kotlin") }
    var minSdk by remember { mutableStateOf("Android 7.0 (API 24 - Nougat)") }

    var expandedLanguageDropdown by remember { mutableStateOf(false) }
    var expandedSdkDropdown by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedTemplate != null) {
        selectedTemplate = null
    }

    if (selectedTemplate == null) {
        // Step 1: Transparent Header + Expandable Pill Search + Filter bar + 2-Column Template Grid
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(theme.background)
                .statusBarsPadding()
                .imePadding()
        ) {
            IosHeaderBar(
                title = "القوالب",
                onBackClick = null,
                actions = {
                    IconButton(
                        onClick = {
                            val nextMode = if (isGlassCarouselMode) "GRID" else "GLASS_CAROUSEL"
                            activeViewMode = nextMode
                            onChangeTemplatesViewMode?.invoke(nextMode)
                        },
                        modifier = Modifier.testTag("templates_view_mode_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (isGlassCarouselMode) Icons.Default.GridView else Icons.Default.ViewCarousel,
                            contentDescription = if (isGlassCarouselMode) "العرض الشبكي" else "البطاقات الزجاجية",
                            tint = if (isGlassCarouselMode) theme.accent else theme.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (!isSearchExpanded) {
                        IconButton(
                            onClick = { isSearchExpanded = true },
                            modifier = Modifier.testTag("templates_search_toggle_btn")
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = "بحث في القوالب",
                                tint = theme.textPrimary,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                }
            )

            AnimatedVisibility(
                visible = isSearchExpanded,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { templatesViewModel.updateSearchQuery(it) },
                    placeholder = { Text("بحث في القوالب...", fontSize = 13.sp, color = theme.textTertiary) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = theme.accent, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                if (searchQuery.isNotEmpty()) {
                                    templatesViewModel.updateSearchQuery("")
                                } else {
                                    isSearchExpanded = false
                                }
                            },
                            modifier = Modifier.testTag("templates_search_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق البحث", tint = theme.textTertiary, modifier = Modifier.size(18.dp))
                        }
                    },
                    shape = CircleShape,
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = theme.accent,
                        unfocusedBorderColor = theme.cardBorder,
                        focusedContainerColor = theme.cardBackground,
                        unfocusedContainerColor = theme.cardBackground,
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .focusRequester(searchFocusRequester)
                        .testTag("templates_search_input")
                )
            }

            // Category Filter Chips
            androidx.compose.foundation.lazy.LazyRow(
                state = chipRowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = categories,
                    key = { it },
                    contentType = { "template_cat_chip" }
                ) { cat ->
                    val isSelected = selectedCategory == cat
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) theme.accent else theme.cardBackground,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) theme.accent else theme.cardBorder
                        ),
                        modifier = Modifier
                            .clickable { templatesViewModel.selectCategory(cat) }
                            .testTag("template_category_$cat")
                    ) {
                        Text(
                            text = cat,
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) theme.accentContent else theme.textSecondary
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            val onOpenTemplateSetup: (PredefinedTemplate) -> Unit = { tpl ->
                val supportedLangs = supportedLanguagesMap[tpl.id] ?: listOf("Kotlin")
                selectedTemplate = tpl
                templatesViewModel.selectTemplate(tpl)
                appName = ""
                packageName = ""
                appNameTouched = false
                packageNameTouched = false
                hasAttemptedSubmit = false
                language = supportedLangs.first()
                minSdk = allSupportedSdks.firstOrNull {
                    it.contains("API ${tpl.minSdk} ") || it.contains("API ${tpl.minSdk})")
                } ?: "Android 7.0 (API ${tpl.minSdk})"
            }

            if (templates.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = bottomBarClearance),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.SearchOff,
                            contentDescription = null,
                            tint = theme.textTertiary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "لا توجد قوالب مطابقة",
                            color = theme.textSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            } else if (isGlassCarouselMode) {
                GlassTemplatesCarousel(
                    templates = templates,
                    supportedLanguagesMap = supportedLanguagesMap,
                    bottomBarClearance = bottomBarClearance,
                    onOpenDetails = { tpl -> detailsModalTemplate = tpl },
                    onCreateProject = onOpenTemplateSetup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                // Templates Grid
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomBarClearance),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(
                        items = templates,
                        key = { it.id },
                        contentType = { "template_card" }
                    ) { tpl ->
                        val supportedLangs = supportedLanguagesMap[tpl.id] ?: listOf("Kotlin")
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTemplateSetup(tpl) }
                                .testTag("template_card_${tpl.id}")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(148.dp)
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TemplatePreviewContent(tpl.iconType)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = tpl.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = theme.textPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = "${tpl.category} • ${supportedLangs.joinToString("/")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.accent,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            detailsModalTemplate?.let { detailTpl ->
                TemplateDetailsDialog(
                    template = detailTpl,
                    supportedLanguages = supportedLanguagesMap[detailTpl.id] ?: listOf(detailTpl.defaultLanguage),
                    onDismiss = { detailsModalTemplate = null },
                    onCreate = {
                        detailsModalTemplate = null
                        onOpenTemplateSetup(detailTpl)
                    }
                )
            }
        }
    } else {
        // Step 2: Compact Project Setup (immediately visible without scrolling down, Create directly under Min SDK)
        val currentTpl = selectedTemplate!!
        val availableLanguages = remember(currentTpl) {
            templatesViewModel.supportedLanguages(currentTpl)
        }
        val filteredSdks = remember(currentTpl, allSupportedSdks) {
            allSupportedSdks.filter { sdkStr ->
                val apiNum = TEMPLATE_API_LEVEL_REGEX.find(sdkStr)?.groupValues?.get(1)?.toIntOrNull() ?: 21
                apiNum >= currentTpl.minSdk
            }.ifEmpty { listOf("API ${currentTpl.minSdk}") }
        }

        val appNameError = remember(appName, appNameTouched, hasAttemptedSubmit) {
            if (appNameTouched || hasAttemptedSubmit) ProjectTemplatesViewModel.validateAppName(appName) else null
        }
        val packageNameError = remember(packageName, packageNameTouched, hasAttemptedSubmit) {
            if (packageNameTouched || hasAttemptedSubmit) ProjectTemplatesViewModel.validatePackageName(packageName) else null
        }
        val isFormValid = ProjectTemplatesViewModel.validateAppName(appName) == null &&
            ProjectTemplatesViewModel.validatePackageName(packageName) == null

        var isScaffolding by remember { mutableStateOf(false) }
        var scaffoldProgress by remember { mutableIntStateOf(0) }
        var scaffoldStatusText by remember { mutableStateOf("") }
        val coroutineScope = rememberCoroutineScope()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(theme.background)
                .statusBarsPadding()
                .imePadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "إعداد ${currentTpl.title}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = theme.textPrimary,
                    fontSize = 19.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = bottomBarClearance),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. App Name
                OutlinedTextField(
                    value = appName,
                    onValueChange = {
                        appName = it
                        appNameTouched = true
                    },
                    label = { Text("اسم التطبيق (App Name)", color = theme.textSecondary, fontSize = 12.sp) },
                    placeholder = { Text("مثال: MyAwesomeApp", color = theme.textTertiary, fontSize = 12.sp) },
                    isError = appNameError != null,
                    supportingText = if (appNameError != null) {
                        { Text(appNameError, color = Color(0xFFFF6B6B), fontSize = 11.sp) }
                    } else null,
                    textStyle = TextStyle(color = theme.textPrimary, fontSize = 13.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = theme.accent,
                        unfocusedBorderColor = theme.cardBorder,
                        errorBorderColor = Color(0xFFFF5252),
                        focusedContainerColor = theme.cardBackground,
                        unfocusedContainerColor = theme.cardBackground,
                        errorContainerColor = theme.cardBackground
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_app_name_input")
                )

                // 2. Package Name
                OutlinedTextField(
                    value = packageName,
                    onValueChange = {
                        packageName = it
                        packageNameTouched = true
                    },
                    label = { Text("معرّف التطبيق (Package Name)", color = theme.textSecondary, fontSize = 12.sp) },
                    placeholder = { Text("مثال: com.company.myapp", color = theme.textTertiary, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                    isError = packageNameError != null,
                    supportingText = if (packageNameError != null) {
                        { Text(packageNameError, color = Color(0xFFFF6B6B), fontSize = 11.sp) }
                    } else null,
                    textStyle = TextStyle(
                        color = theme.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = theme.accent,
                        unfocusedBorderColor = theme.cardBorder,
                        errorBorderColor = Color(0xFFFF5252),
                        focusedContainerColor = theme.cardBackground,
                        unfocusedContainerColor = theme.cardBackground,
                        errorContainerColor = theme.cardBackground
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_package_name_input")
                )

                // 3. Compact Safe Save Location (LTR canonical single-line path, fixes // wrap)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = theme.cardBackground,
                    border = BorderStroke(1.dp, theme.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = theme.accent, modifier = Modifier.size(15.dp))
                        Text("مسار الحفظ:", color = theme.textSecondary, fontSize = 11.sp, maxLines = 1, softWrap = false)
                        Text(
                            text = saveLocation,
                            style = TextStyle(
                                color = theme.textPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                textDirection = TextDirection.Ltr
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 4 & 5. Language + Min SDK side-by-side so everything + Create button fits cleanly without scrolling
                val singleLanguageOnly = availableLanguages.size == 1
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Language Selector
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .let { mod ->
                                if (!singleLanguageOnly) mod.clickable { expandedLanguageDropdown = true }
                                else mod
                            }
                    ) {
                        OutlinedTextField(
                            value = language,
                            onValueChange = {},
                            readOnly = true,
                            enabled = false,
                            label = {
                                Text(
                                    text = if (singleLanguageOnly) "اللغة (حصري)" else "اللغة",
                                    color = theme.accent,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                if (singleLanguageOnly) {
                                    Icon(Icons.Default.Lock, contentDescription = "لغة مخصصة للقالب", tint = theme.accent, modifier = Modifier.size(15.dp))
                                } else {
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = theme.accent)
                                }
                            },
                            textStyle = TextStyle(color = theme.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                disabledBorderColor = theme.cardBorder,
                                disabledContainerColor = theme.cardBackground,
                                disabledTextColor = theme.textPrimary,
                                disabledLabelColor = theme.accent,
                                disabledTrailingIconColor = theme.accent
                            ),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("template_language_field")
                        )

                        if (!singleLanguageOnly) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clickable { expandedLanguageDropdown = true }
                            )

                            DropdownMenu(
                                expanded = expandedLanguageDropdown,
                                onDismissRequest = { expandedLanguageDropdown = false },
                                modifier = Modifier.background(theme.cardBackground)
                            ) {
                                availableLanguages.forEach { lang ->
                                    DropdownMenuItem(
                                        text = { Text(lang, color = theme.textPrimary, fontWeight = FontWeight.Medium) },
                                        onClick = {
                                            language = lang
                                            expandedLanguageDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Min SDK Dropdown
                    Box(
                        modifier = Modifier
                            .weight(1.25f)
                            .clickable { expandedSdkDropdown = true }
                    ) {
                        OutlinedTextField(
                            value = minSdk,
                            onValueChange = {},
                            readOnly = true,
                            enabled = false,
                            label = {
                                Text(
                                    "أدنى SDK (API)",
                                    color = theme.accent,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = theme.accent)
                            },
                            textStyle = TextStyle(color = theme.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                disabledBorderColor = theme.cardBorder,
                                disabledContainerColor = theme.cardBackground,
                                disabledTextColor = theme.textPrimary,
                                disabledLabelColor = theme.accent,
                                disabledTrailingIconColor = theme.accent
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { expandedSdkDropdown = true }
                        )

                        DropdownMenu(
                            expanded = expandedSdkDropdown,
                            onDismissRequest = { expandedSdkDropdown = false },
                            modifier = Modifier
                                .background(theme.cardBackground)
                                .heightIn(max = 340.dp)
                        ) {
                            filteredSdks.forEach { sdk ->
                                DropdownMenuItem(
                                    text = { Text(sdk, color = theme.textPrimary, fontSize = 12.sp) },
                                    onClick = {
                                        minSdk = sdk
                                        expandedSdkDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }

                // 6. Fixed Create Button directly under API/Language row (no Previous button, no opaque bar)
                Button(
                    onClick = {
                        hasAttemptedSubmit = true
                        appNameTouched = true
                        packageNameTouched = true
                        if (!isFormValid) return@Button

                        val minSdkInt = TEMPLATE_API_LEVEL_REGEX.find(minSdk)?.groupValues?.get(1)?.toIntOrNull()
                            ?: currentTpl.minSdk
                        val cleanName = appName.trim()
                        val cleanPkg = packageName.trim()
                        val tplId = currentTpl.id
                        isScaffolding = true
                        scaffoldProgress = 15
                        scaffoldStatusText = "توليد ملفات القالب ($tplId) وبنية الحزمة ($cleanPkg)..."
                        coroutineScope.launch {
                            val result = runCatching {
                                withContext(Dispatchers.Main) {
                                    com.omnidroid.ide.notifications.IdeNotificationManager.showScaffoldProgress(
                                        context, cleanName, 25, scaffoldStatusText
                                    )
                                }
                                val (proj, generatedFiles) = withContext(Dispatchers.IO) {
                                    com.omnidroid.ide.templates.TemplateManager.createProject(
                                        name = cleanName,
                                        packageName = cleanPkg,
                                        templateId = tplId,
                                        language = language,
                                        minSdk = minSdkInt,
                                        targetSdk = 36
                                    )
                                }
                                scaffoldProgress = 65
                                scaffoldStatusText = "تجهيز مساحة البناء ومزامنة ${generatedFiles.size} ملفاً على القرص..."
                                com.omnidroid.ide.notifications.IdeNotificationManager.showScaffoldProgress(
                                    context, cleanName, 65, scaffoldStatusText
                                )
                                withContext(Dispatchers.IO) {
                                    val dirManager = com.omnidroid.ide.compiler.BuildDirManager(context)
                                    val dirs = dirManager.prepareBuildDirectories(
                                        proj,
                                        com.omnidroid.ide.model.BuildType.DEBUG_APK,
                                        cleanIntermediates = false
                                    )
                                    dirManager.syncSourcesToWorkspace(dirs, generatedFiles)
                                }
                                scaffoldProgress = 100
                                scaffoldStatusText = "تم تجهيز ${generatedFiles.size} ملفات بنجاح!"
                                com.omnidroid.ide.notifications.IdeNotificationManager.showScaffoldProgress(
                                    context, cleanName, 100, scaffoldStatusText
                                )
                                proj to generatedFiles
                            }
                            isScaffolding = false
                            result.onSuccess { pair ->
                                onProjectCreated(pair.first, pair.second)
                            }.onFailure { err ->
                                scaffoldStatusText = "فشل تهيئة المشروع: ${err.localizedMessage ?: "خطأ غير متوقع"}"
                                android.widget.Toast.makeText(context, scaffoldStatusText, android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFormValid) theme.accent else theme.accent.copy(alpha = 0.55f),
                        contentColor = theme.accentContent
                    ),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("confirm_create_template_project")
                ) {
                    Text(
                        text = "إنشاء",
                        color = theme.accentContent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Scaffolding Progress Overlay
        if (isScaffolding) {
            AlertDialog(
                onDismissRequest = {},
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = IosColors.Peach, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("جاري تهيئة المشروع والحزم...", color = IosColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            progress = { scaffoldProgress / 100f },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = IosColors.Peach,
                            trackColor = IosColors.CardBorder
                        )
                        Text(
                            text = "$scaffoldProgress% • $scaffoldStatusText",
                            color = IosColors.TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                },
                confirmButton = {},
                containerColor = IosColors.CardBackground
            )
        }
    }
}

@Composable
private fun TemplatePreviewContent(type: String) {
    when (type) {
        "compose" -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF26A69A)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Layers, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                }
            }
        }
        "game" -> {
            Icon(Icons.Default.SportsEsports, contentDescription = null, tint = Color(0xFF00ACC1), modifier = Modifier.size(64.dp))
        }
        "java" -> {
            Icon(Icons.Default.Coffee, contentDescription = null, tint = Color(0xFFE53935), modifier = Modifier.size(60.dp))
        }
        "library" -> {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.width(10.dp).height(44.dp).background(Color(0xFFFFA000), RoundedCornerShape(4.dp)))
                Box(modifier = Modifier.width(10.dp).height(44.dp).background(Color(0xFFFFA000), RoundedCornerShape(4.dp)))
                Box(modifier = Modifier.width(10.dp).height(44.dp).background(Color(0xFFFFA000), RoundedCornerShape(4.dp)))
            }
        }
        "splash" -> {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF4CAF50)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Android, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
            }
        }
        "libgdx" -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("libGDX", color = Color(0xFFE53935), fontWeight = FontWeight.Bold, fontSize = 20.sp, fontFamily = FontFamily.SansSerif)
                Text("2D Game Engine", color = Color.DarkGray, fontSize = 10.sp)
            }
        }
        "admob" -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                Icon(Icons.Default.FeaturedVideo, contentDescription = null, tint = Color(0xFF1E88E5), modifier = Modifier.size(36.dp))
                Surface(
                    color = Color(0xFFE3F2FD),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.fillMaxWidth().height(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Test Ad Banner (AdMob)", color = Color(0xFF1976D2), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        "flutter" -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF02569B)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Devices, contentDescription = null, tint = Color(0xFF40C4FF), modifier = Modifier.size(32.dp))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Flutter SDK", color = Color(0xFF02569B), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("Dart 3.x", color = Color(0xFF546E7A), fontSize = 10.sp)
            }
        }
        "nav_drawer" -> {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .width(46.dp)
                        .fillMaxHeight()
                        .background(Color(0xFF065F46))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().height(14.dp).background(Color(0xFF34D399), RoundedCornerShape(3.dp)))
                    Box(modifier = Modifier.fillMaxWidth().height(6.dp).background(Color.White.copy(alpha = 0.7f), RoundedCornerShape(2.dp)))
                    Box(modifier = Modifier.fillMaxWidth().height(6.dp).background(Color.White.copy(alpha = 0.45f), RoundedCornerShape(2.dp)))
                    Box(modifier = Modifier.fillMaxWidth().height(6.dp).background(Color.White.copy(alpha = 0.45f), RoundedCornerShape(2.dp)))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color(0xFFF1F5F9))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .background(Color(0xFF059669)),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Icon(Icons.Default.Menu, contentDescription = null, tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(14.dp))
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                            .height(50.dp)
                            .background(Color.White, RoundedCornerShape(8.dp))
                    )
                }
            }
        }
        "bottom_nav" -> {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xFFF1F5F9)),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .background(Color(0xFF0284C7)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(modifier = Modifier.padding(start = 10.dp).width(44.dp).height(7.dp).background(Color.White, RoundedCornerShape(3.dp)))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .height(56.dp)
                        .background(Color.White, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.ViewCarousel, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(28.dp))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(Color.White)
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Home, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(16.dp))
                    Icon(Icons.Default.Explore, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                    Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                }
            }
        }
        "tabs_pager" -> {
            Column(modifier = Modifier.fillMaxSize().background(Color(0xFFF1F5F9))) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF7C3AED))
                        .padding(top = 8.dp, start = 8.dp, end = 8.dp, bottom = 6.dp)
                ) {
                    Box(modifier = Modifier.width(48.dp).height(7.dp).background(Color.White, RoundedCornerShape(3.dp)))
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.weight(1f).height(14.dp).background(Color.White, RoundedCornerShape(4.dp)))
                        Box(modifier = Modifier.weight(1f).height(14.dp).background(Color(0xFF4C1D95), RoundedCornerShape(4.dp)))
                        Box(modifier = Modifier.weight(1f).height(14.dp).background(Color(0xFF4C1D95), RoundedCornerShape(4.dp)))
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .background(Color.White, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Tab, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(32.dp))
                }
            }
        }
        "login_auth" -> {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xFFEFF6FF)).padding(14.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.LockPerson, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(30.dp))
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth().height(12.dp).background(Color.White, RoundedCornerShape(4.dp)))
                Spacer(modifier = Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth().height(12.dp).background(Color.White, RoundedCornerShape(4.dp)))
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth().height(18.dp).background(Color(0xFF1D4ED8), RoundedCornerShape(6.dp)))
            }
        }
        "settings_app" -> {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xFFF0FDFA)).padding(12.dp),
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.EditNote, contentDescription = null, tint = Color(0xFF0F766E), modifier = Modifier.size(26.dp))
                    Box(modifier = Modifier.width(28.dp).height(14.dp).background(Color(0xFF0F766E), CircleShape))
                }
                Box(modifier = Modifier.fillMaxWidth().height(14.dp).background(Color.White, RoundedCornerShape(4.dp)))
                Box(modifier = Modifier.fillMaxWidth().height(14.dp).background(Color.White, RoundedCornerShape(4.dp)))
                Box(modifier = Modifier.fillMaxWidth().height(20.dp).background(Color(0xFF0F766E), RoundedCornerShape(6.dp)))
            }
        }
        "viewbinding" -> {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xFFF5F3FF)).padding(14.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.Link, contentDescription = null, tint = Color(0xFF6D28D9), modifier = Modifier.size(34.dp))
                Spacer(modifier = Modifier.height(6.dp))
                Text("ViewBinding", color = Color(0xFF6D28D9), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("ActivityMainBinding", color = Color(0xFF64748B), fontSize = 9.sp)
            }
        }
        "rust_cli" -> {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xFF1F1612)).padding(12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDEA584)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Terminal, contentDescription = null, tint = Color(0xFF1F1612), modifier = Modifier.size(28.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Cargo CLI", color = Color(0xFFDEA584), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                Text("Rust 2021 Binary", color = Color(0xFFFDE8D7), fontSize = 9.sp)
            }
        }
        "rust_lib" -> {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xFF1D1714)).padding(12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFEA580C)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Inventory2, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Cargo Crate", color = Color(0xFFFDBA74), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                Text("rlib • cdylib", color = Color(0xFFE7D6C8), fontSize = 9.sp)
            }
        }
        "rust_android" -> {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xFF171822)).padding(12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFDEA584)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = Color(0xFF1F1612), modifier = Modifier.size(20.dp))
                    }
                    Icon(Icons.Default.SyncAlt, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF7C3AED)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Android, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Rust ↔ JNI", color = Color(0xFFDEA584), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                Text("Native cdylib + Kotlin", color = Color(0xFFCBD5E1), fontSize = 9.sp)
            }
        }
        else -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(Color(0xFF00897B)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Icon(Icons.Default.ArrowBack, contentDescription = null, tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp, bottom = 8.dp),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00897B)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

private fun glassPaletteForTemplate(tpl: PredefinedTemplate, fallbackAccent: Color): Triple<Color, Color, Color> {
    return when {
        tpl.type.isRustProject -> Triple(Color(0xFF432316), Color(0xFF1D120F), Color(0xFFDEA584))
        tpl.id == "compose" -> Triple(Color(0xFF0F3D38), Color(0xFF0B1F24), Color(0xFF34D399))
        tpl.id == "flutter" -> Triple(Color(0xFF0C345E), Color(0xFF091A2E), Color(0xFF38BDF8))
        tpl.id == "game" || tpl.id == "libgdx" -> Triple(Color(0xFF133B4B), Color(0xFF0E1B2B), Color(0xFF22D3EE))
        tpl.id == "tabs_pager" || tpl.id == "viewbinding" -> Triple(Color(0xFF321B57), Color(0xFF16112B), Color(0xFFA78BFA))
        tpl.id == "nav_drawer" || tpl.id == "settings_app" -> Triple(Color(0xFF0E3D31), Color(0xFF0C1E1B), Color(0xFF2DD4BF))
        tpl.id == "java_app" || tpl.id == "java_lib" -> Triple(Color(0xFF4A1E24), Color(0xFF1F1116), Color(0xFFF87171))
        else -> Triple(fallbackAccent.copy(alpha = 0.42f), Color(0xFF121826), fallbackAccent)
    }
}

@Composable
private fun GlassTemplatesCarousel(
    templates: List<PredefinedTemplate>,
    supportedLanguagesMap: Map<String, List<String>>,
    bottomBarClearance: Dp,
    onOpenDetails: (PredefinedTemplate) -> Unit,
    onCreateProject: (PredefinedTemplate) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { templates.size })

    LaunchedEffect(templates.size) {
        if (templates.isNotEmpty() && pagerState.currentPage >= templates.size) {
            pagerState.scrollToPage(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = bottomBarClearance),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 42.dp),
            pageSpacing = (-12).dp,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("templates_glass_pager")
        ) { page ->
            val tpl = templates[page]
            val supportedLangs = supportedLanguagesMap[tpl.id] ?: listOf(tpl.defaultLanguage)
            val (topGlow, bottomTint, badgeColor) = remember(tpl.id, theme.accent) {
                glassPaletteForTemplate(tpl, theme.accent)
            }
            val borderBrush = remember(badgeColor) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.46f),
                        badgeColor.copy(alpha = 0.35f),
                        Color.White.copy(alpha = 0.14f)
                    )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (pagerState.currentPage == page) 1.5f else 0.5f)
                    .graphicsLayer {
                        val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1.5f)
                        val scale = 1f - (absOffset.coerceIn(0f, 1f) * 0.13f)
                        scaleX = scale
                        scaleY = scale
                        rotationY = pageOffset.coerceIn(-1f, 1f) * 18f
                        alpha = (1f - (absOffset.coerceIn(0f, 1f) * 0.44f)).coerceIn(0.45f, 1f)
                        cameraDistance = 14f * density
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = Color.Transparent,
                    border = BorderStroke(
                        width = 1.25.dp,
                        brush = borderBrush
                    ),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onCreateProject(tpl) }
                        .testTag("glass_template_card_${tpl.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        topGlow.copy(alpha = 0.88f),
                                        bottomTint.copy(alpha = 0.94f)
                                    )
                                )
                            )
                    ) {
                        // Soft ambient glass highlights inside the card
                        Box(
                            modifier = Modifier
                                .size(210.dp)
                                .align(Alignment.TopEnd)
                                .offset(x = 55.dp, y = (-35).dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            badgeColor.copy(alpha = 0.34f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .size(190.dp)
                                .align(Alignment.BottomStart)
                                .offset(x = (-55).dp, y = 40.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.14f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Top Bar: Frosted Category Pill + 48dp More Info Menu Button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.34f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (tpl.type.isRustProject) Icons.Default.Memory else Icons.Default.Smartphone,
                                            contentDescription = null,
                                            tint = badgeColor,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = tpl.category,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { onOpenDetails(tpl) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("glass_more_btn_${tpl.id}")
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.36f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.MoreVert,
                                                contentDescription = "تفاصيل القالب",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Centerpiece: Glass Hero Art + Bold Title + Frosted Pill Tag
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = Color.White.copy(alpha = 0.94f),
                                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.65f)),
                                    shadowElevation = 10.dp,
                                    modifier = Modifier
                                        .fillMaxWidth(0.76f)
                                        .height(126.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        TemplatePreviewContent(tpl.iconType)
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = tpl.title,
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                val metaSubtitle = if (tpl.type.isPureRust) {
                                    "${supportedLangs.joinToString("/")} • Cargo 2021"
                                } else {
                                    "${supportedLangs.joinToString("/")} • API ${tpl.minSdk}+"
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.30f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f))
                                ) {
                                    Text(
                                        text = metaSubtitle,
                                        color = Color.White.copy(alpha = 0.92f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = tpl.description,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Bottom Stacked Frosted Pill Action Buttons
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onOpenDetails(tpl) },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White.copy(alpha = 0.20f),
                                        contentColor = Color.White
                                    ),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.34f)),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("glass_details_template_${tpl.id}")
                                ) {
                                    Text(
                                        text = "المميزات والتفاصيل",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Button(
                                    onClick = { onCreateProject(tpl) },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White.copy(alpha = 0.94f),
                                        contentColor = Color(0xFF10131A)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("glass_create_template_${tpl.id}")
                                ) {
                                    Text(
                                        text = "إنشاء المشروع",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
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

        // Bottom Swipe Navigation & Page Indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = {
                    val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                    scope.launch { pagerState.animateScrollToPage(prev) }
                },
                enabled = pagerState.currentPage > 0,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "القالب السابق",
                    tint = if (pagerState.currentPage > 0) theme.textPrimary else theme.textTertiary
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val maxDots = minOf(templates.size, 8)
                    val windowStart = (pagerState.currentPage - maxDots / 2)
                        .coerceIn(0, (templates.size - maxDots).coerceAtLeast(0))
                    for (idx in windowStart until (windowStart + maxDots)) {
                        val isCurrent = idx == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (isCurrent) 18.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isCurrent) theme.accent else theme.textTertiary.copy(alpha = 0.45f)
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${pagerState.currentPage + 1} / ${templates.size} • اسحب يميناً أو يساراً",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )
            }

            IconButton(
                onClick = {
                    val next = (pagerState.currentPage + 1).coerceAtMost(templates.lastIndex)
                    scope.launch { pagerState.animateScrollToPage(next) }
                },
                enabled = pagerState.currentPage < templates.lastIndex,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "القالب التالي",
                    tint = if (pagerState.currentPage < templates.lastIndex) theme.textPrimary else theme.textTertiary
                )
            }
        }
    }
}

@Composable
private fun TemplateDetailsDialog(
    template: PredefinedTemplate,
    supportedLanguages: List<String>,
    onDismiss: () -> Unit,
    onCreate: () -> Unit
) {
    val theme = LocalAppTheme.current
    val starterFeatures = remember(template.id) {
        when (template.type) {
            ProjectType.RUST_CLI -> listOf(
                "Cargo.toml مهيأ لإصدار Rust 2021 مع وصف الحزمة",
                "نقطة دخول src/main.rs مع معالجة أخطاء واختبارات #[test]",
                "دعم مباشر لأوامر cargo check / cargo test / crates.io"
            )
            ProjectType.RUST_LIB -> listOf(
                "حزمة مكتبة مزدوجة crate-type = [\"rlib\", \"cdylib\"]",
                "أنواع أخطاء مخصصة واختبارات تكامل في tests/integration_test.rs",
                "جاهز للتوسعة بمكتبات serde و thiserror و tokio من crates.io"
            )
            ProjectType.RUST_ANDROID -> listOf(
                "جسر FFI أصلي في rust/src/lib.rs متوافق مع JNI لأندرويد",
                "واجهة Kotlin Jetpack في MainActivity مع تحميل آمن لمكتبة native",
                "تحليل متزامن لملفات .rs و Cargo.toml و .kt في نفس مساحة العمل"
            )
            ProjectType.COMPOSE -> listOf(
                "بنية MVVM مع Jetpack Compose و Material 3 و StateFlow",
                "ملف ثيم مركزي ودعم الحالة التفاعلية بدون XML"
            )
            ProjectType.FLUTTER -> listOf(
                "مشروع Dart متكامل مع ملف pubspec.yaml والتحقق المباشر من pub.dev"
            )
            else -> listOf(
                "بنية مشروع متوافقة مع Gradle و SDK وأدوات الفحص اللحظي",
                "ملفات انطلاق جاهزة للتحرير والتجميع والتثبيت الفوري"
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.cardBackground,
        title = {
            Column {
                Text(
                    text = template.title,
                    color = theme.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${template.category} • ${supportedLanguages.joinToString("/")}",
                    color = theme.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = template.description,
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                HorizontalDivider(color = theme.cardBorder)
                Text(
                    text = "المميزات والملفات المضمنة:",
                    color = theme.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                starterFeatures.forEach { feat ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = theme.accent,
                            modifier = Modifier.padding(top = 2.dp).size(16.dp)
                        )
                        Text(
                            text = feat,
                            color = theme.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onCreate,
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent),
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = "إنشاء المشروع",
                    color = theme.accentContent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("إغلاق", color = theme.textSecondary, maxLines = 1, softWrap = false)
            }
        }
    )
}

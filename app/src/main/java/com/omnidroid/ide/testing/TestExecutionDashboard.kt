package com.omnidroid.ide.testing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.StudioEmptyState
import com.omnidroid.ide.ui.theme.StudioShapes

@Composable
fun TestExecutionDashboard(
    viewModel: TestRunnerViewModel,
    projectFiles: List<IdeFile> = emptyList(),
    onNavigateToFileLine: (String, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val suites by viewModel.suites.collectAsState()
    val isRunning by viewModel.isRunning.collectAsState()
    val currentFilter by viewModel.currentFilter.collectAsState()
    val selectedTestCase by viewModel.selectedTestCase.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

    LaunchedEffect(projectFiles) {
        viewModel.discoverTests(projectFiles)
    }

    val totalTests = suites.sumOf { it.totalCount }
    val totalPassed = suites.sumOf { it.passedCount }
    val totalFailed = suites.sumOf { it.failedCount }
    val totalDuration = suites.sumOf { it.totalDurationMs }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IosColors.Background)
            .padding(8.dp)
    ) {
        // Top Toolbar: Action Buttons & Run Status
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { viewModel.runAllTests(projectFiles) },
                    enabled = !isRunning,
                    shape = StudioShapes.Chip,
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("run_all_tests_button")
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(color = IosColors.AccentContent, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = IosColors.AccentContent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text("تشغيل الاختبارات (Verify & Test)", color = IosColors.AccentContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                if (totalFailed > 0) {
                    Button(
                        onClick = { viewModel.rerunFailedTests(projectFiles) },
                        enabled = !isRunning,
                        shape = StudioShapes.Chip,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("rerun_failed_tests_button")
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("إعادة الفاشلة ($totalFailed)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Status chip
            Surface(
                shape = StudioShapes.Chip,
                color = when {
                    totalFailed > 0 -> Color(0xFFFF5252).copy(alpha = 0.15f)
                    totalPassed > 0 && totalPassed == totalTests -> IosColors.Success.copy(alpha = 0.15f)
                    else -> IosColors.CardBackground
                },
                border = androidx.compose.foundation.BorderStroke(
                    0.75.dp,
                    when {
                        totalFailed > 0 -> Color(0xFFFF5252).copy(alpha = 0.5f)
                        totalPassed > 0 && totalPassed == totalTests -> IosColors.Success.copy(alpha = 0.5f)
                        else -> IosColors.CardBorder
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isRunning -> "جاري الفحص..."
                            totalTests == 0 -> "بانتظار التشغيل"
                            totalFailed > 0 -> "$totalFailed فاشل"
                            totalPassed == totalTests -> "جميعها ناجحة"
                            else -> "لم تُشغّل بعد"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            totalFailed > 0 -> Color(0xFFFF5252)
                            totalPassed > 0 && totalPassed == totalTests -> IosColors.Success
                            else -> IosColors.TextSecondary
                        }
                    )
                }
            }
        }

        // Stats Summary Ribbon
        Surface(
            shape = StudioShapes.Card,
            color = IosColors.Surface,
            border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("الإجمالي: $totalTests", fontSize = 11.sp, color = IosColors.TextPrimary, fontWeight = FontWeight.Bold)
                    Text("ناجح: $totalPassed", fontSize = 11.sp, color = IosColors.Success, fontWeight = FontWeight.Bold)
                    if (totalFailed > 0) {
                        Text("فاشل: $totalFailed", fontSize = 11.sp, color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                    }
                }
                Text("الزمن: ${totalDuration}ms", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = IosColors.Peach)
            }
        }

        // Filters and Search Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TestFilter.values().forEach { filter ->
                val isSelected = currentFilter == filter
                val label = when (filter) {
                    TestFilter.ALL -> "الكل"
                    TestFilter.FAILED_ONLY -> "الفاشلة فقط"
                    TestFilter.PASSED_ONLY -> "الناجحة فقط"
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { viewModel.setFilter(filter) },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = StudioShapes.Chip,
                        color = if (isSelected) IosColors.Peach else IosColors.CardBackground,
                        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder)
                    ) {
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) IosColors.AccentContent else IosColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = { Text("بحث في الاختبارات...", fontSize = 10.sp, color = IosColors.TextTertiary) },
                textStyle = androidx.compose.ui.text.TextStyle(color = IosColors.TextPrimary, fontSize = 11.sp),
                singleLine = true,
                shape = StudioShapes.InputPill,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = IosColors.Peach,
                    unfocusedBorderColor = IosColors.CardBorder,
                    focusedContainerColor = IosColors.CardBackground,
                    unfocusedContainerColor = IosColors.CardBackground,
                    cursorColor = IosColors.Peach
                ),
                modifier = Modifier.width(156.dp)
            )
        }

        // Main Content: Suites & Cases List + Stack Trace Inspector
        Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(
                modifier = Modifier
                    .weight(if (selectedTestCase?.status == TestStatus.FAILED) 0.55f else 1f)
                    .fillMaxHeight()
                    .padding(end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (suites.isEmpty()) {
                    item {
                        StudioEmptyState(
                            icon = Icons.Default.FactCheck,
                            title = "لا توجد اختبارات بعد",
                            subtitle = "انقر على «تشغيل الاختبارات» لاكتشاف اختبارات @Test وتشغيل فحص المشروع الفعلي.",
                            actionLabel = if (!isRunning) "تشغيل الاختبارات" else null,
                            onAction = if (!isRunning) ({ viewModel.runAllTests(projectFiles) }) else null
                        )
                    }
                }

                suites.forEach { suite ->
                    val filteredCases = suite.testCases.filter { tc ->
                        val matchesFilter = when (currentFilter) {
                            TestFilter.ALL -> true
                            TestFilter.FAILED_ONLY -> tc.status == TestStatus.FAILED
                            TestFilter.PASSED_ONLY -> tc.status == TestStatus.PASSED
                        }
                        val matchesSearch = searchQuery.isBlank() ||
                            tc.name.contains(searchQuery, true) ||
                            suite.name.contains(searchQuery, true)
                        matchesFilter && matchesSearch
                    }

                    if (filteredCases.isNotEmpty()) {
                        item(key = suite.name) {
                            Surface(
                                shape = StudioShapes.Card,
                                color = IosColors.Surface,
                                border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (suite.isEspresso) Icons.Default.TouchApp else Icons.Default.Science,
                                        contentDescription = null,
                                        tint = IosColors.Peach,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = suite.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = IosColors.TextPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(
                                        text = "${suite.passedCount}/${suite.totalCount}",
                                        fontSize = 10.sp,
                                        color = IosColors.TextSecondary,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }

                        items(filteredCases, key = { it.id }) { tc ->
                            val isSelected = selectedTestCase?.id == tc.id
                            Surface(
                                shape = StudioShapes.Chip,
                                color = if (isSelected) IosColors.Peach.copy(alpha = 0.14f) else IosColors.CardBackground,
                                border = androidx.compose.foundation.BorderStroke(0.75.dp, if (isSelected) IosColors.Peach else IosColors.CardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.selectTestCase(tc) }
                                    .testTag("test_case_${tc.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    when (tc.status) {
                                        TestStatus.PASSED -> Icon(Icons.Default.CheckCircle, contentDescription = null, tint = IosColors.Success, modifier = Modifier.size(14.dp))
                                        TestStatus.FAILED -> Icon(Icons.Default.Cancel, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(14.dp))
                                        TestStatus.RUNNING -> CircularProgressIndicator(color = IosColors.Peach, strokeWidth = 2.dp, modifier = Modifier.size(12.dp))
                                        else -> Icon(Icons.Default.Schedule, contentDescription = null, tint = IosColors.TextTertiary, modifier = Modifier.size(14.dp))
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = tc.name,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (tc.status == TestStatus.FAILED) Color(0xFFFF8A80) else IosColors.TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (tc.durationMs > 0) {
                                        Text(
                                            text = "${tc.durationMs}ms",
                                            fontSize = 9.sp,
                                            color = IosColors.TextSecondary,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (selectedTestCase != null) {
                val tc = selectedTestCase!!
                Surface(
                    shape = StudioShapes.Card,
                    color = IosColors.Surface,
                    border = androidx.compose.foundation.BorderStroke(0.75.dp, if (tc.status == TestStatus.FAILED) Color(0xFFFF5252).copy(alpha = 0.5f) else IosColors.CardBorder),
                    modifier = Modifier.weight(0.45f).fillMaxHeight().padding(start = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (tc.status == TestStatus.FAILED) Icons.Default.BugReport else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (tc.status == TestStatus.FAILED) Color(0xFFFF5252) else IosColors.Success,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تفاصيل الاختبار", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IosColors.TextPrimary)
                            }
                            IconButton(onClick = { viewModel.selectTestCase(null) }) {
                                Icon(Icons.Default.Close, contentDescription = "إغلاق التفاصيل", tint = IosColors.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = tc.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = IosColors.TextPrimary)
                        Text(text = "الفئة: ${tc.className}", fontSize = 10.sp, color = IosColors.TextSecondary)
                        Text(text = "زمن التنفيذ: ${tc.durationMs} ms", fontSize = 10.sp, color = IosColors.Peach)

                        if (tc.file != null && tc.line != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                shape = StudioShapes.Chip,
                                color = IosColors.CardBackground,
                                border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.Peach.copy(alpha = 0.5f)),
                                modifier = Modifier.clickable { onNavigateToFileLine(tc.file, tc.line) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("${tc.file}:${tc.line}", fontSize = 9.sp, color = IosColors.Peach, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }

                        if (tc.failureMessage != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("رسالة الخطأ:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF5252))
                            Surface(
                                shape = StudioShapes.Chip,
                                color = Color(0xFFFF5252).copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                            ) {
                                Text(
                                    text = tc.failureMessage,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = IosColors.TextPrimary,
                                    modifier = Modifier.padding(6.dp)
                                )
                            }
                        }

                        if (tc.stackTrace != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("سجل التتبع (Stack Trace):", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF5252))
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .background(IosColors.Background, StudioShapes.Chip)
                                    .padding(6.dp)
                            ) {
                                item {
                                    Text(
                                        text = tc.stackTrace,
                                        fontSize = 9.sp,
                                        lineHeight = 13.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFFEF9A9A)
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

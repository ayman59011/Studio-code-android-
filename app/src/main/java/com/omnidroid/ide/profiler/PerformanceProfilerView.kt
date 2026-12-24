package com.omnidroid.ide.profiler

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.StudioShapes
import java.util.Locale

@Composable
fun PerformanceProfilerView(
    viewModel: ProfilerViewModel,
    modifier: Modifier = Modifier
) {
    val metrics by viewModel.metrics.collectAsState()
    val traceState by viewModel.traceState.collectAsState()
    val traceElapsed by viewModel.traceElapsedSeconds.collectAsState()
    val lastTraceFile by viewModel.lastTraceFilePath.collectAsState()
    val lastTraceSizeBytes by viewModel.lastTraceFileSizeBytes.collectAsState()
    val selectedTab by viewModel.selectedMetricTab.collectAsState()

    val traceDuration = 10

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IosColors.Background)
            .padding(8.dp)
    ) {
        // Profiler Sub-tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("المعالج CPU", "الذاكرة RAM & Heap", "تصدير التتبع (Trace)").forEachIndexed { index, title ->
                val isSelected = selectedTab == index
                Surface(
                    shape = StudioShapes.Chip,
                    color = if (isSelected) IosColors.Peach else IosColors.CardBackground,
                    border = if (isSelected) null else androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable { viewModel.selectMetricTab(index) }
                        .testTag("profiler_tab_$index")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
                        Text(
                            text = title,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) IosColors.AccentContent else IosColors.TextPrimary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        }

        // Quick Stats Summary Ribbon (Real Process Metrics)
        Surface(
            shape = StudioShapes.Card,
            color = IosColors.Surface,
            border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("CPU", fontSize = 10.sp, color = IosColors.TextSecondary)
                    Text(
                        String.format(Locale.US, "%.1f%%", metrics.cpuPercentage),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (metrics.cpuPercentage > 80f) Color(0xFFFF5252) else Color(0xFF80D8FF),
                        fontFamily = FontFamily.Monospace
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("JVM Heap", fontSize = 10.sp, color = IosColors.TextSecondary)
                    Text(
                        "${metrics.usedMemoryMb} MB",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = IosColors.Success,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Native Heap", fontSize = 10.sp, color = IosColors.TextSecondary)
                    Text(
                        "${metrics.nativeMemoryMb} MB",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFD740),
                        fontFamily = FontFamily.Monospace
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("FPS", fontSize = 10.sp, color = IosColors.TextSecondary)
                    Text(
                        "${metrics.currentFps}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (metrics.currentFps >= 55) IosColors.Success else Color(0xFFFF5252),
                        fontFamily = FontFamily.Monospace
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Threads", fontSize = 10.sp, color = IosColors.TextSecondary)
                    Text(
                        "${metrics.activeThreadsCount}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = IosColors.TextPrimary,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        when (selectedTab) {
            0 -> {
                Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Text(
                        text = "استهلاك معالج العملية الفعلي (Process.getElapsedCpuTime):",
                        fontSize = 11.sp,
                        color = IosColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        shape = StudioShapes.Card,
                        color = IosColors.Surface,
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp)) {
                            val w = size.width
                            val h = size.height
                            val history = metrics.cpuHistory
                            if (history.size >= 2) {
                                val stepX = w / (history.size - 1)
                                val path = Path()
                                val fillPath = Path()

                                fillPath.moveTo(0f, h)
                                history.forEachIndexed { i, value ->
                                    val x = i * stepX
                                    val y = h - (value / 100f * h).coerceIn(0f, h)
                                    if (i == 0) {
                                        path.moveTo(x, y)
                                        fillPath.lineTo(x, y)
                                    } else {
                                        path.lineTo(x, y)
                                        fillPath.lineTo(x, y)
                                    }
                                }
                                fillPath.lineTo(w, h)
                                fillPath.close()

                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(Color(0xFF80D8FF).copy(alpha = 0.35f), Color.Transparent)
                                    )
                                )
                                drawPath(
                                    path = path,
                                    color = Color(0xFF80D8FF),
                                    style = Stroke(width = 3.dp.toPx())
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = StudioShapes.Card,
                        color = IosColors.CardBackground,
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("زمن عرض الإطار (Choreographer Frame Time):", fontSize = 11.sp, color = IosColors.TextPrimary, fontWeight = FontWeight.Bold)
                                Text(
                                    "${String.format(Locale.US, "%.1f", metrics.frameTimeMs)} ms / 16.6 ms",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (metrics.frameTimeMs <= 16.8f) IosColors.Success else Color(0xFFFFD740),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (metrics.frameTimeMs / 33.3f).coerceIn(0f, 1f) },
                                color = if (metrics.frameTimeMs <= 16.8f) IosColors.Success else Color(0xFFFF5252),
                                trackColor = IosColors.Divider,
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "إطارات تأخر الرسم المرصودة (Jank): ${metrics.jankFramesCount}",
                                fontSize = 10.sp,
                                color = IosColors.TextSecondary
                            )
                        }
                    }
                }
            }

            1 -> {
                Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "تحليل ذاكرة العملية (JVM & Native Heap):",
                            fontSize = 11.sp,
                            color = IosColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )

                        Button(
                            onClick = { viewModel.triggerGarbageCollection() },
                            colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                            shape = StudioShapes.Chip,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("trigger_gc_button")
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null, tint = IosColors.AccentContent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تشغيل GC", color = IosColors.AccentContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        shape = StudioShapes.Card,
                        color = IosColors.CardBackground,
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("JVM Heap المستخدم", fontSize = 11.sp, color = IosColors.TextSecondary)
                                Text(
                                    "${metrics.usedMemoryMb} MB من أصل ${metrics.maxMemoryMb} MB",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = IosColors.TextPrimary
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            val heapPct = (metrics.usedMemoryMb.toFloat() / metrics.maxMemoryMb.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { heapPct },
                                color = if (heapPct > 0.85f) Color(0xFFFF5252) else IosColors.Success,
                                trackColor = IosColors.Divider,
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        shape = StudioShapes.Card,
                        color = IosColors.Surface,
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp)) {
                            val w = size.width
                            val h = size.height
                            val history = metrics.memoryHistory
                            if (history.size >= 2) {
                                val stepX = w / (history.size - 1)
                                val path = Path()
                                val fillPath = Path()

                                fillPath.moveTo(0f, h)
                                history.forEachIndexed { i, value ->
                                    val x = i * stepX
                                    val y = h - (value / 100f * h).coerceIn(0f, h)
                                    if (i == 0) {
                                        path.moveTo(x, y)
                                        fillPath.lineTo(x, y)
                                    } else {
                                        path.lineTo(x, y)
                                        fillPath.lineTo(x, y)
                                    }
                                }
                                fillPath.lineTo(w, h)
                                fillPath.close()

                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(Color(0xFF00E676).copy(alpha = 0.35f), Color.Transparent)
                                    )
                                )
                                drawPath(
                                    path = path,
                                    color = Color(0xFF00E676),
                                    style = Stroke(width = 3.dp.toPx())
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Text(
                        text = "تسجيل وتصدير ملف تتبع الأداء الفعلي (Chrome / Perfetto JSON):",
                        fontSize = 11.sp,
                        color = IosColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        shape = StudioShapes.Card,
                        color = IosColors.CardBackground,
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("حالة جلسة التتبع", fontSize = 11.sp, color = IosColors.TextSecondary)
                                    Text(
                                        when (traceState) {
                                            PerfettoTraceState.IDLE -> "جاهز للتسجيل (Idle)"
                                            PerfettoTraceState.RECORDING -> "جاري تسجيل القياسات الفعلية... (${traceElapsed}s / ${traceDuration}s)"
                                            PerfettoTraceState.EXPORTED -> "تم حفظ ملف التتبع الفعلي (${lastTraceSizeBytes} bytes)"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when (traceState) {
                                            PerfettoTraceState.IDLE -> IosColors.TextPrimary
                                            PerfettoTraceState.RECORDING -> Color(0xFFFFB300)
                                            PerfettoTraceState.EXPORTED -> IosColors.Success
                                        }
                                    )
                                }

                                if (traceState == PerfettoTraceState.RECORDING) {
                                    Button(
                                        onClick = { viewModel.stopPerfettoTraceEarly() },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252)),
                                        shape = StudioShapes.Chip,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("إيقاف وحفظ", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.startPerfettoTrace(traceDuration) },
                                        colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                        shape = StudioShapes.Chip,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("start_perfetto_trace_button")
                                    ) {
                                        Icon(Icons.Default.FiberManualRecord, contentDescription = null, tint = IosColors.AccentContent, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("بدء تسجيل Trace", color = IosColors.AccentContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (traceState == PerfettoTraceState.RECORDING) {
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { (traceElapsed.toFloat() / traceDuration.toFloat()).coerceIn(0f, 1f) },
                                    color = Color(0xFFFFB300),
                                    trackColor = IosColors.Divider,
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                                )
                            }

                            if (lastTraceFile != null && traceState == PerfettoTraceState.EXPORTED) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = StudioShapes.Chip,
                                    color = IosColors.Success.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = IosColors.Success, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("تم توليد ملف التتبع الفعلي (${lastTraceSizeBytes} B):", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IosColors.Success)
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            lastTraceFile ?: "",
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = IosColors.TextPrimary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            "صيغة Chrome Trace JSON صالحة للفتح مباشرة عبر https://ui.perfetto.dev",
                                            fontSize = 10.sp,
                                            color = IosColors.Peach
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

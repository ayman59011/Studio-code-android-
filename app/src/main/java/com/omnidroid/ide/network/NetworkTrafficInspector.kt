package com.omnidroid.ide.network

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.StudioEmptyState
import com.omnidroid.ide.ui.theme.StudioShapes
import com.omnidroid.ide.ui.theme.copyTextToClipboard

@Composable
fun NetworkTrafficInspector(
    viewModel: NetworkInspectorViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val trafficList by viewModel.filteredTraffic.collectAsState()
    val selectedItem by viewModel.selectedItem.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedMethod by viewModel.selectedMethodFilter.collectAsState()
    val selectedStatus by viewModel.selectedStatusFilter.collectAsState()
    val isExecutingRequest by viewModel.isExecutingRequest.collectAsState()
    val lastRequestError by viewModel.lastRequestError.collectAsState()

    var showSendRequestDialog by remember { mutableStateOf(false) }
    var selectedDetailTab by remember { mutableIntStateOf(0) } // 0: Timing, 1: Request, 2: Response

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IosColors.Background)
            .padding(8.dp)
    ) {
        // Toolbar: Controls & Filters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { viewModel.toggleRecording() },
                    modifier = Modifier.testTag("network_record_toggle")
                ) {
                    Icon(
                        if (isRecording) Icons.Default.FiberManualRecord else Icons.Default.Pause,
                        contentDescription = "إيقاف أو تشغيل التسجيل",
                        tint = if (isRecording) Color(0xFFFF5252) else IosColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.clearTraffic() },
                    modifier = Modifier.testTag("network_clear_button")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "مسح السجل الشبكي", tint = IosColors.TextSecondary, modifier = Modifier.size(20.dp))
                }

                // Live HTTP Request Runner Button
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable {
                            viewModel.clearRequestError()
                            showSendRequestDialog = true
                        }
                        .testTag("network_live_request_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = StudioShapes.Chip,
                        color = IosColors.Peach.copy(alpha = 0.16f),
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.Peach.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(14.dp))
                            Text("Live HTTP", color = IosColors.Peach, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Text(
                text = "${trafficList.size} طلب",
                color = IosColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Search Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = { Text("تصفية بالرابط أو الحالة أو المحتوى...", fontSize = 11.sp, color = IosColors.TextTertiary) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("network_search_input"),
                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = IosColors.TextPrimary),
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "مسح البحث", tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = IosColors.Peach,
                    unfocusedBorderColor = IosColors.CardBorder,
                    focusedContainerColor = IosColors.CardBackground,
                    unfocusedContainerColor = IosColors.CardBackground,
                    cursorColor = IosColors.Peach
                ),
                shape = StudioShapes.InputPill
            )
        }

        // Method & Status Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedMethod == null && selectedStatus == null,
                onClick = {
                    viewModel.setMethodFilter(null)
                    viewModel.setStatusFilter(null)
                },
                label = { Text("الكل", fontSize = 11.sp) }
            )

            HttpMethod.values().forEach { method ->
                FilterChip(
                    selected = selectedMethod == method,
                    onClick = {
                        viewModel.setMethodFilter(if (selectedMethod == method) null else method)
                    },
                    label = { Text(method.name, fontSize = 11.sp) }
                )
            }

            HttpStatusCategory.values().forEach { cat ->
                val label = when (cat) {
                    HttpStatusCategory.INFO_1XX -> "1xx"
                    HttpStatusCategory.SUCCESS_2XX -> "2xx"
                    HttpStatusCategory.REDIRECT_3XX -> "3xx"
                    HttpStatusCategory.CLIENT_ERR_4XX -> "4xx"
                    HttpStatusCategory.SERVER_ERR_5XX -> "5xx"
                    HttpStatusCategory.FAILED -> "Failed"
                }
                FilterChip(
                    selected = selectedStatus == cat,
                    onClick = {
                        viewModel.setStatusFilter(if (selectedStatus == cat) null else cat)
                    },
                    label = { Text(label, fontSize = 11.sp) }
                )
            }
        }

        // Split View: Requests List + Details Panel
        Row(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .weight(1.1f)
                    .fillMaxHeight()
                    .border(0.75.dp, IosColors.CardBorder, StudioShapes.Card)
                    .background(IosColors.Surface, StudioShapes.Card)
            ) {
                if (trafficList.isEmpty()) {
                    item {
                        StudioEmptyState(
                            icon = Icons.Default.Http,
                            title = "لا توجد طلبات شبكية",
                            subtitle = "سيظهر هنا كل اتصال فعلي عبر Build أو SDK أو Git أو Live HTTP."
                        )
                    }
                }

                items(trafficList, key = { it.id }) { item ->
                    val isSelected = item.id == selectedItem?.id
                    TrafficItemRow(
                        item = item,
                        isSelected = isSelected,
                        onClick = { viewModel.selectItem(item) }
                    )
                    HorizontalDivider(color = IosColors.Divider, thickness = 0.5.dp)
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxHeight()
                    .border(0.75.dp, IosColors.CardBorder, StudioShapes.Card)
                    .background(IosColors.Surface, StudioShapes.Card)
            ) {
                val current = selectedItem
                if (current == null) {
                    StudioEmptyState(
                        icon = Icons.Default.TouchApp,
                        title = "اختر طلباً شبكياً",
                        subtitle = "لعرض تفاصيل التوقيت والترويسات والمحتوى.",
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = current.path,
                                    color = IosColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = current.host,
                                    color = IosColors.TextSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = {
                                    copyTextToClipboard(context, "cURL Command", current.toCurlCommand(), "تم نسخ أمر cURL")
                                },
                                modifier = Modifier.testTag("copy_curl_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "نسخ cURL", tint = IosColors.Peach, modifier = Modifier.size(18.dp))
                            }
                        }

                        TabRow(
                            selectedTabIndex = selectedDetailTab,
                            containerColor = IosColors.CardBackground,
                            contentColor = IosColors.Peach
                        ) {
                            Tab(selected = selectedDetailTab == 0, onClick = { selectedDetailTab = 0 }, text = { Text("Timing", fontSize = 11.sp) })
                            Tab(selected = selectedDetailTab == 1, onClick = { selectedDetailTab = 1 }, text = { Text("Request", fontSize = 11.sp) })
                            Tab(selected = selectedDetailTab == 2, onClick = { selectedDetailTab = 2 }, text = { Text("Response", fontSize = 11.sp) })
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        when (selectedDetailTab) {
                            0 -> TimingBreakdownView(current)
                            1 -> RequestInspectorView(current)
                            2 -> ResponseInspectorView(current)
                        }
                    }
                }
            }
        }
    }

    if (showSendRequestDialog) {
        LiveHttpRequestDialog(
            isExecuting = isExecutingRequest,
            errorText = lastRequestError,
            onDismiss = { if (!isExecutingRequest) showSendRequestDialog = false },
            onSend = { method, url, body ->
                viewModel.executeLiveRequest(method, url, body) { result ->
                    if (result.isSuccess) {
                        showSendRequestDialog = false
                    }
                }
            }
        )
    }
}

@Composable
private fun TrafficItemRow(
    item: NetworkTrafficItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val methodColor = when (item.method) {
        HttpMethod.GET -> Color(0xFF00E676)
        HttpMethod.POST -> Color(0xFF29B6F6)
        HttpMethod.PUT -> Color(0xFFFFB74D)
        HttpMethod.DELETE -> Color(0xFFFF5252)
        HttpMethod.PATCH -> Color(0xFFAB47BC)
        else -> Color(0xFFB0BEC5)
    }

    val statusColor = when (item.statusCategory) {
        HttpStatusCategory.SUCCESS_2XX -> Color(0xFF00E676)
        HttpStatusCategory.REDIRECT_3XX -> Color(0xFFFFD54F)
        HttpStatusCategory.CLIENT_ERR_4XX -> Color(0xFFFF7043)
        HttpStatusCategory.SERVER_ERR_5XX, HttpStatusCategory.FAILED -> Color(0xFFFF5252)
        else -> Color(0xFF90A4AE)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (isSelected) IosColors.Peach.copy(alpha = 0.14f) else Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = statusColor.copy(alpha = 0.2f),
            modifier = Modifier.width(36.dp).height(18.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = if (item.statusCode > 0) item.statusCode.toString() else "ERR",
                    color = statusColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Text(
            text = item.method.name,
            color = methodColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(42.dp)
        )

        Spacer(modifier = Modifier.width(4.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.path,
                color = IosColors.TextPrimary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${item.timing.totalDurationMs}ms",
                    color = IosColors.Peach,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "${item.responseSize} B",
                    color = IosColors.TextSecondary,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = item.formattedTime,
                    color = IosColors.TextTertiary,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun TimingBreakdownView(item: NetworkTrafficItem) {
    val timing = item.timing
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Total Duration: ${timing.totalDurationMs} ms", color = IosColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)

        TimingBarRow("DNS Lookup", timing.dnsMs, timing.totalDurationMs, Color(0xFF42A5F5))
        TimingBarRow("TCP Connect", timing.connectMs, timing.totalDurationMs, Color(0xFF66BB6A))
        TimingBarRow("SSL Handshake", timing.sslMs, timing.totalDurationMs, Color(0xFFFFA726))
        TimingBarRow("Server TTFB", timing.ttfbMs, timing.totalDurationMs, Color(0xFFAB47BC))
        TimingBarRow("Content Download", timing.downloadMs, timing.totalDurationMs, Color(0xFF26C6DA))

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = IosColors.Divider)

        Text("Connection Summary", color = IosColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text("Host: ${item.host}", color = IosColors.TextPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        Text("Full URL: ${item.url}", color = IosColors.TextSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Text("HTTP Status: ${item.statusCode} (${item.statusMessage})", color = IosColors.TextPrimary, fontSize = 10.sp)
        Text("Request Size: ${item.requestSize} bytes", color = IosColors.TextSecondary, fontSize = 10.sp)
        Text("Response Size: ${item.responseSize} bytes", color = IosColors.TextSecondary, fontSize = 10.sp)
        if (!item.error.isNullOrBlank()) {
            Text("Error: ${item.error}", color = Color(0xFFFF5252), fontSize = 10.sp)
        }
    }
}

@Composable
private fun TimingBarRow(label: String, durationMs: Long, totalMs: Long, barColor: Color) {
    val progress = (durationMs.toFloat() / (totalMs.coerceAtLeast(1))).coerceIn(0.03f, 1f)

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = IosColors.TextSecondary, fontSize = 10.sp)
            Text("${durationMs}ms", color = barColor, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(2.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = barColor,
            trackColor = IosColors.Divider
        )
    }
}

@Composable
private fun RequestInspectorView(item: NetworkTrafficItem) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Request Headers (${item.requestHeaders.size})", color = IosColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        item.requestHeaders.forEach { header ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${header.name}: ",
                    color = IosColors.Peach,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = header.value,
                    color = IosColors.TextPrimary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = IosColors.Divider)

        Text("Request Body", color = IosColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (item.requestBody.isNullOrBlank()) {
            Text("(Empty body)", color = IosColors.TextTertiary, fontSize = 10.sp)
        } else {
            Surface(
                shape = StudioShapes.Chip,
                color = IosColors.Background,
                border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = item.requestBody,
                    color = IosColors.TextPrimary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun ResponseInspectorView(item: NetworkTrafficItem) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Response Headers (${item.responseHeaders.size})", color = IosColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        item.responseHeaders.forEach { header ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${header.name}: ",
                    color = IosColors.Peach,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = header.value,
                    color = IosColors.TextPrimary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = IosColors.Divider)

        Text("Response Payload", color = IosColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (item.responseBody.isNullOrBlank()) {
            Text("(Empty payload)", color = IosColors.TextTertiary, fontSize = 10.sp)
        } else {
            Surface(
                shape = StudioShapes.Chip,
                color = IosColors.Background,
                border = androidx.compose.foundation.BorderStroke(0.75.dp, IosColors.CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = item.responseBody,
                    color = IosColors.TextPrimary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun LiveHttpRequestDialog(
    isExecuting: Boolean,
    errorText: String?,
    onDismiss: () -> Unit,
    onSend: (HttpMethod, String, String?) -> Unit
) {
    var method by remember { mutableStateOf(HttpMethod.GET) }
    var url by remember { mutableStateOf("https://dl.google.com/dl/android/maven2/androidx/core/core-ktx/maven-metadata.xml") }
    var body by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = StudioShapes.Modal,
        title = { Text("إرسال طلب HTTP/HTTPS مباشر", color = IosColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(HttpMethod.GET, HttpMethod.POST, HttpMethod.PUT, HttpMethod.DELETE).forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            enabled = !isExecuting,
                            label = { Text(m.name, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    enabled = !isExecuting,
                    shape = StudioShapes.Card,
                    label = { Text("رابط HTTPS المباشر", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = IosColors.TextPrimary)
                )

                if (method != HttpMethod.GET) {
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        enabled = !isExecuting,
                        shape = StudioShapes.Card,
                        label = { Text("محتوى الطلب (JSON)", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth().height(90.dp),
                        textStyle = LocalTextStyle.current.copy(fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = IosColors.TextPrimary)
                    )
                }

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText,
                        color = Color(0xFFFF5252),
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(method, url, if (method != HttpMethod.GET) body else null) },
                enabled = !isExecuting && url.isNotBlank(),
                shape = StudioShapes.Chip,
                colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                if (isExecuting) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = IosColors.AccentContent)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(if (isExecuting) "جاري الإرسال..." else "تنفيذ مباشر", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isExecuting, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("إلغاء", color = IosColors.TextSecondary)
            }
        },
        containerColor = IosColors.Surface
    )
}

package com.omnidroid.ide.compiler

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omnidroid.ide.model.BuildArtifact
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.LocalAppTheme
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ApkInspectorAndKeystoreModal(
    lastArtifact: BuildArtifact?,
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    // Inspector state
    var inspectionReport by remember { mutableStateOf<ApkInspectionReport?>(null) }
    var inspectionError by remember { mutableStateOf<String?>(null) }
    var isInspecting by remember { mutableStateOf(false) }

    // Keystore state
    var keystores by remember { mutableStateOf<List<ReleaseKeystoreInfo>>(emptyList()) }
    var ksFeedback by remember { mutableStateOf<String?>(null) }
    var ksError by remember { mutableStateOf<String?>(null) }
    var isCreatingKeystore by remember { mutableStateOf(false) }

    var showCreateForm by remember { mutableStateOf(false) }
    var ksFileName by remember { mutableStateOf("omnidroid-release") }
    var ksAlias by remember { mutableStateOf("release-key") }
    var ksStorePass by remember { mutableStateOf("") }
    var ksKeyPass by remember { mutableStateOf("") }
    var ksCommonName by remember { mutableStateOf("OmniDroid Developer") }
    var ksOrg by remember { mutableStateOf("OmniDroid Studio") }

    val safApkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isInspecting = true
            inspectionError = null
            val displayName = resolveDisplayName(context, uri) ?: "selected_package.apk"
            val result = context.contentResolver.openInputStream(uri)?.use { stream ->
                ApkInspector.inspectStream(displayName, stream)
            } ?: Result.failure(IllegalStateException("تعذر فتح الملف المختار."))
            result.onSuccess { report ->
                inspectionReport = report
            }.onFailure { err ->
                inspectionError = err.localizedMessage ?: "تعذر تحليل الحزمة المختارة."
            }
            isInspecting = false
        }
    }

    LaunchedEffect(lastArtifact?.filePath) {
        if (lastArtifact != null) {
            val f = File(lastArtifact.filePath)
            if (f.exists()) {
                isInspecting = true
                ApkInspector.inspectFile(f).onSuccess {
                    inspectionReport = it
                    inspectionError = null
                }.onFailure {
                    inspectionError = it.localizedMessage
                }
                isInspecting = false
            }
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 1) {
            keystores = KeystoreManager.listKeystores(context)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = IosColors.Surface,
            border = BorderStroke(1.dp, IosColors.CardBorder),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .testTag("apk_inspector_keystore_modal")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = theme.accent.copy(alpha = 0.16f)
                        ) {
                            Icon(
                                Icons.Default.VerifiedUser,
                                contentDescription = "فحص الحزم والتوقيع",
                                tint = theme.accent,
                                modifier = Modifier.padding(8.dp).size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "فاحص APK وتوقيع Release Keystore",
                                color = IosColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "تحليل الحزم المبنية والتحقق من شهادات PKCS#12",
                                color = IosColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = IosColors.TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IosColors.CardBackground, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TabPill(
                        label = "فاحص الحزم والأرشيف",
                        selected = selectedTab == 0,
                        modifier = Modifier.weight(1f).testTag("tab_apk_inspector"),
                        onClick = { selectedTab = 0 }
                    )
                    TabPill(
                        label = "مفاتيح Release Keystore",
                        selected = selectedTab == 1,
                        modifier = Modifier.weight(1f).testTag("tab_release_keystore"),
                        onClick = { selectedTab = 1 }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (selectedTab == 0) {
                    // ================= APK / AAB INSPECTOR TAB =================
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { safApkPicker.launch(arrayOf("*/*")) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.accent,
                                contentColor = theme.accentContent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_apk_saf_btn")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("اختيار حزمة (.apk/.aar/.jar)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        if (lastArtifact != null) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isInspecting = true
                                        ApkInspector.inspectFile(File(lastArtifact.filePath))
                                            .onSuccess {
                                                inspectionReport = it
                                                inspectionError = null
                                            }.onFailure {
                                                inspectionError = it.localizedMessage
                                            }
                                        isInspecting = false
                                    }
                                },
                                border = BorderStroke(1.dp, IosColors.CardBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("آخر بناء", color = IosColors.TextPrimary, fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (isInspecting) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = theme.accent)
                        }
                    } else if (inspectionError != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF2D1215),
                            border = BorderStroke(1.dp, Color(0xFFFF5252)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = inspectionError!!,
                                color = Color(0xFFFFCDD2),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else if (inspectionReport == null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = IosColors.CardBackground,
                            border = BorderStroke(1.dp, IosColors.CardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("لا توجد حزمة مفحوصة بعد", color = IosColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(
                                    "قم ببناء Debug/Release APK أو اختر ملف .apk / .aab من ذاكرة الهاتف لعرض مداخله، DEX، البصمات، والشهادة.",
                                    color = IosColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    } else {
                        val report = inspectionReport!!
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                InfoCard(title = "ملخص الحزمة (${report.format})") {
                                    KvRow("اسم الملف", report.archiveName)
                                    KvRow("الحجم الكلي", "${report.totalFileSizeBytes / 1024} KB (${report.totalFileSizeBytes} B)")
                                    KvRow("عدد الملفات", "${report.entryCount} مدخل")
                                    KvRow("ملفات DEX", "${report.dexFilesCount} (${report.dexVersionLabel ?: "غير مرصود"})")
                                    KvRow("جدول الموارد", if (report.hasResourcesArscOrPb) "متوفر (resources.arsc/pb)" else "غير موجود")
                                    KvRow("SHA-256", report.packageSha256.take(32) + "...")
                                }
                            }

                            item {
                                val sig = report.signatureReport
                                InfoCard(title = "التوقيع والشهادة الرقمية") {
                                    KvRow("نظام التوقيع", sig.schemeLabel)
                                    KvRow("المطابقة التشفيرية", if (sig.signatureVerifiedWithCert) "متطابقة وصحيحة (RSA-SHA256)" else "غير موثقة بشهادة مضمنة")
                                    if (!sig.signerSubject.isNullOrBlank()) {
                                        KvRow("صاحب الشهادة", sig.signerSubject)
                                    }
                                    if (!sig.certSha256.isNullOrBlank()) {
                                        KvRow("بصمة SHA-256", sig.certSha256.take(35) + "...")
                                    }
                                }
                            }

                            if (report.detectedPermissions.isNotEmpty() || report.manifestStrings.isNotEmpty()) {
                                item {
                                    InfoCard(title = "نصوص وصلاحيات AndroidManifest") {
                                        if (report.detectedPermissions.isNotEmpty()) {
                                            Text(
                                                "الأذونات: " + report.detectedPermissions.joinToString(", "),
                                                color = Color(0xFFFFD54F),
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        Text(
                                            report.manifestStrings.take(12).joinToString(" • "),
                                            color = IosColors.TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }

                            item {
                                Text(
                                    text = "محتويات الأرشيف (${report.entries.size} ملف):",
                                    color = theme.accent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }

                            items(report.entries.take(40)) { entry ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = IosColors.CardBackground,
                                    border = BorderStroke(0.5.dp, IosColors.CardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = entry.path,
                                            color = IosColors.TextPrimary,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${entry.uncompressedSize} B",
                                            color = IosColors.TextSecondary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // ================= RELEASE KEYSTORE MANAGER TAB =================
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "مستودعات التوقيع المتاحة (PKCS#12 / RSA-2048)",
                            color = IosColors.TextSecondary,
                            fontSize = 12.sp
                        )
                        Button(
                            onClick = { showCreateForm = !showCreateForm },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.accent,
                                contentColor = theme.accentContent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("toggle_create_keystore_btn")
                        ) {
                            Icon(if (showCreateForm) Icons.Default.Close else Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (showCreateForm) "إلغاء" else "إنشاء Keystore", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!ksFeedback.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF064E3B),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(ksFeedback!!, color = Color(0xFF34D399), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                        }
                    }
                    if (!ksError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF2D1215),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(ksError!!, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (showCreateForm) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = IosColors.CardBackground,
                                    border = BorderStroke(1.dp, theme.accent.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("توليد مفتاح وشهادة X.509 حقيقية (.p12)", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        KsInputField("اسم الملف (.p12)", ksFileName) { ksFileName = it }
                                        KsInputField("الاسم المستعار (Alias)", ksAlias) { ksAlias = it }
                                        KsInputField("كلمة مرور المستودع (6+ أحرف)", ksStorePass, isSecret = true) { ksStorePass = it }
                                        KsInputField("كلمة مرور المفتاح (اتركه للمطابقة)", ksKeyPass, isSecret = true) { ksKeyPass = it }
                                        KsInputField("الاسم الكامل (CN)", ksCommonName) { ksCommonName = it }
                                        KsInputField("المؤسسة (O)", ksOrg) { ksOrg = it }

                                        Button(
                                            onClick = {
                                                ksFeedback = null
                                                ksError = null
                                                scope.launch {
                                                    isCreatingKeystore = true
                                                    KeystoreManager.createReleaseKeystore(
                                                        context = context,
                                                        keystoreFileName = ksFileName,
                                                        alias = ksAlias,
                                                        storePassword = ksStorePass,
                                                        keyPassword = ksKeyPass,
                                                        commonName = ksCommonName,
                                                        organization = ksOrg
                                                    ).onSuccess { created ->
                                                        keystores = KeystoreManager.listKeystores(context)
                                                        showCreateForm = false
                                                        ksFeedback = "تم إنشاء وتفعيل ${created.fileName} (Alias: ${created.alias}) بنجاح!"
                                                    }.onFailure { err ->
                                                        ksError = err.localizedMessage ?: "فشل إنشاء Keystore"
                                                    }
                                                    isCreatingKeystore = false
                                                }
                                            },
                                            enabled = !isCreatingKeystore,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF10B981),
                                                contentColor = Color(0xFF052E16)
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("confirm_create_keystore_btn")
                                        ) {
                                            Text(
                                                if (isCreatingKeystore) "جاري التوليد..." else "توليد وحفظ كمفتاح Release النشط",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (keystores.isEmpty() && !showCreateForm) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = IosColors.CardBackground,
                                    border = BorderStroke(1.dp, IosColors.CardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("لا توجد مفاتيح Release Keystore محفوظة", color = IosColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(
                                            "أنشئ مفتاح PKCS#12 (.p12) حقيقياً بشهادة X.509 RSA-2048 لتوقيع إصدارات Release APK و AAB بدلاً من المفتاح المؤقت.",
                                            color = IosColors.TextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }

                        items(keystores) { ks ->
                            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = IosColors.CardBackground,
                                border = BorderStroke(1.dp, if (ks.isActive) Color(0xFF10B981) else IosColors.CardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ks.fileName, color = IosColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text("Alias: ${ks.alias} • حتى ${dateFmt.format(Date(ks.validUntilMillis))}", color = IosColors.TextSecondary, fontSize = 11.sp)
                                        }
                                        if (ks.isActive) {
                                            Surface(color = Color(0xFF064E3B), shape = RoundedCornerShape(8.dp)) {
                                                Text(
                                                    "مفعّل للبناء",
                                                    color = Color(0xFF34D399),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "SHA-256: ${ks.sha256Fingerprint}",
                                        color = IosColors.TextTertiary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = ks.subjectDn,
                                        color = IosColors.TextSecondary,
                                        fontSize = 10.sp
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (!ks.isActive) {
                                            OutlinedButton(
                                                onClick = {
                                                    val prefs = context.getSharedPreferences("omnidroid_keystores", android.content.Context.MODE_PRIVATE)
                                                    val sp = prefs.getString("store_pass_${ks.fileName}", "") ?: ""
                                                    val kp = prefs.getString("key_pass_${ks.fileName}", sp) ?: sp
                                                    KeystoreManager.setActiveKeystore(context, ks.fileName, ks.alias, sp, kp)
                                                    scope.launch {
                                                        keystores = KeystoreManager.listKeystores(context)
                                                        ksFeedback = "تم تفعيل ${ks.fileName} لتوقيع إصدارات Release."
                                                    }
                                                },
                                                modifier = Modifier.heightIn(min = 40.dp)
                                            ) {
                                                Text("تفعيل للتوقيع", fontSize = 11.sp)
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                KeystoreManager.deleteKeystore(context, ks.fileName)
                                                scope.launch {
                                                    keystores = KeystoreManager.listKeystores(context)
                                                    ksFeedback = "تم حذف ${ks.fileName}"
                                                }
                                            },
                                            modifier = Modifier.heightIn(min = 40.dp)
                                        ) {
                                            Text("حذف", color = Color(0xFFFF8A80), fontSize = 11.sp)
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

@Composable
private fun TabPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = LocalAppTheme.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) theme.accent else Color.Transparent,
        modifier = modifier
            .heightIn(min = 42.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(
                text = label,
                color = if (selected) theme.accentContent else IosColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun InfoCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = IosColors.CardBackground,
        border = BorderStroke(1.dp, IosColors.CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = LocalAppTheme.current.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            content()
        }
    }
}

@Composable
private fun KvRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = IosColors.TextSecondary, fontSize = 11.sp)
        Spacer(modifier = Modifier.width(8.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = value,
                color = IosColors.TextPrimary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun KsInputField(
    label: String,
    value: String,
    isSecret: Boolean = false,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        visualTransformation = if (isSecret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = LocalAppTheme.current.accent,
            unfocusedBorderColor = IosColors.CardBorder,
            focusedTextColor = IosColors.TextPrimary,
            unfocusedTextColor = IosColors.TextPrimary
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment
}

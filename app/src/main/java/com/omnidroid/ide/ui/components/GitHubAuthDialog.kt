package com.omnidroid.ide.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omnidroid.ide.github.DeviceOAuthUiState
import com.omnidroid.ide.github.GitHubApiClient
import com.omnidroid.ide.github.GitHubCoordinator
import com.omnidroid.ide.ui.theme.IosColors
import kotlinx.coroutines.launch

@Composable
fun GitHubAuthDialog(
    coordinator: GitHubCoordinator,
    onDismiss: () -> Unit,
    onConnected: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val session by coordinator.session.collectAsState()
    val deviceState by coordinator.deviceOAuthState.collectAsState()
    val isBusy by coordinator.isBusy.collectAsState()
    val errMsg by coordinator.errorMessage.collectAsState()

    var authTab by remember { mutableIntStateOf(0) } // 0: PAT, 1: OAuth Device Flow
    var patInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val deviceOAuthConfigured = remember { GitHubApiClient.isDeviceOAuthConfigured() }

    LaunchedEffect(session) {
        if (session != null && deviceState !is DeviceOAuthUiState.Idle) {
            onConnected()
        }
    }

    Dialog(
        onDismissRequest = {
            coordinator.cancelDeviceOAuthLogin()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = IosColors.Surface,
            border = BorderStroke(1.dp, IosColors.CardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF24292F),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Code, contentDescription = null, tint = Color.White)
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "ربط حساب GitHub",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = IosColors.TextPrimary
                            )
                            Text(
                                text = "للمستودعات الخاصة، الدفع، والإصدارات",
                                fontSize = 11.sp,
                                color = IosColors.TextSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            coordinator.cancelDeviceOAuthLogin()
                            onDismiss()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = IosColors.TextSecondary)
                    }
                }

                // Segmented Auth Mode Selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IosColors.Background, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (authTab == 0) IosColors.Peach else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clickable {
                                coordinator.cancelDeviceOAuthLogin()
                                authTab = 0
                                localError = null
                            }
                            .testTag("github_auth_tab_pat")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                text = "رمز الوصول (Token)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (authTab == 0) IosColors.AccentContent else IosColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (authTab == 1) IosColors.Peach else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clickable {
                                authTab = 1
                                localError = null
                            }
                            .testTag("github_auth_tab_oauth")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                text = "تسجيل عبر المتصفح",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (authTab == 1) IosColors.AccentContent else IosColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (authTab == 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = IosColors.CardBackground,
                        border = BorderStroke(1.dp, IosColors.CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "أنشئ Personal Access Token بصلاحية repo لقراءة المستودعات الخاصة، رفع الكود، وإنشاء الإصدارات:",
                                fontSize = 12.sp,
                                color = IosColors.TextSecondary
                            )
                            OutlinedButton(
                                onClick = {
                                    val url = "https://github.com/settings/tokens/new?scopes=repo,read:user,user:email&description=OmniDroid+Studio"
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }.onFailure {
                                        Toast.makeText(context, "تعذر فتح المتصفح", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إنشاء Token على GitHub", color = IosColors.Peach, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = patInput,
                        onValueChange = {
                            patInput = it
                            localError = null
                        },
                        enabled = !isBusy,
                        label = { Text("GitHub Personal Access Token", color = IosColors.TextSecondary) },
                        placeholder = { Text("ghp_xxxxxxxxxxxx أو github_pat_...", color = IosColors.TextTertiary, fontSize = 12.sp) },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "إظهار أو إخفاء الرمز",
                                    tint = IosColors.TextSecondary
                                )
                            }
                        },
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = IosColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = IosColors.Peach,
                            unfocusedBorderColor = IosColors.CardBorder,
                            focusedContainerColor = IosColors.CardBackground,
                            unfocusedContainerColor = IosColors.CardBackground
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_pat_input")
                    )

                    val shownError = localError ?: errMsg
                    if (!shownError.isNullOrBlank()) {
                        Text(shownError, color = Color(0xFFEF5350), fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            if (patInput.isBlank()) {
                                localError = "يرجى لصق رمز GitHub Token أولاً."
                            } else {
                                scope.launch {
                                    val res = coordinator.connectWithToken(patInput, "PAT")
                                    res.onSuccess {
                                        onConnected()
                                        onDismiss()
                                    }.onFailure { err ->
                                        localError = err.message ?: "فشل التحقق من الرمز"
                                    }
                                }
                            }
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("github_pat_connect_btn")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = IosColors.AccentContent, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (isBusy) "جاري التحقق..." else "حفظ والاتصال بـ GitHub",
                            color = IosColors.AccentContent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    // OAuth Device Flow Tab
                    if (!deviceOAuthConfigured) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF2D2318),
                            border = BorderStroke(1.dp, IosColors.Peach.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Info, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("مطلوب معرّف OAuth App (GITHUB_CLIENT_ID)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = IosColors.TextPrimary)
                                }
                                Text(
                                    text = "لتفعيل الدخول المباشر عبر المتصفح (Device Flow) بدون كلمة سر، يلزم إضافة GITHUB_CLIENT_ID لتطبيق OAuth على GitHub في لوحة Secrets. يمكنك استخدام تبويب Token في الأعلى فوراً الآن.",
                                    fontSize = 12.sp,
                                    color = IosColors.TextSecondary
                                )
                                TextButton(
                                    onClick = { authTab = 0 },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text("التبديل إلى Token", color = IosColors.Peach, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        when (val st = deviceState) {
                            DeviceOAuthUiState.Idle -> {
                                Text(
                                    text = "اضغط لبدء تسجيل الدخول الآمن عبر GitHub Device Flow في متصفحك.",
                                    fontSize = 12.sp,
                                    color = IosColors.TextSecondary
                                )
                                Button(
                                    onClick = { coordinator.startDeviceOAuthLogin(scope) },
                                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Login, contentDescription = null, tint = IosColors.AccentContent)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("بدء تسجيل الدخول عبر GitHub", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                                }
                            }
                            DeviceOAuthUiState.RequestingCode -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(color = IosColors.Peach, modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("جاري طلب رمز التحقق من GitHub...", color = IosColors.TextSecondary, fontSize = 12.sp)
                                }
                            }
                            is DeviceOAuthUiState.WaitingForAuthorization -> {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = IosColors.CardBackground,
                                    border = BorderStroke(1.dp, IosColors.Peach.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text("أدخل هذا الرمز في صفحة GitHub:", fontSize = 12.sp, color = IosColors.TextSecondary)
                                        Text(
                                            text = st.userCode,
                                            fontSize = 24.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = IosColors.Peach,
                                            textAlign = TextAlign.Center
                                        )
                                        Button(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(st.userCode))
                                                Toast.makeText(context, "تم نسخ الكود ${st.userCode}", Toast.LENGTH_SHORT).show()
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(st.verificationUri)))
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.OpenInNew, contentDescription = null, tint = IosColors.AccentContent)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("نسخ الرمز وفتح المتصفح", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), color = IosColors.Peach, strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("بانتظار تأكيدك في المتصفح...", fontSize = 11.sp, color = IosColors.TextSecondary)
                                        }
                                    }
                                }
                            }
                            is DeviceOAuthUiState.Error -> {
                                Text(st.message, color = Color(0xFFEF5350), fontSize = 12.sp)
                                Button(
                                    onClick = { coordinator.startDeviceOAuthLogin(scope) },
                                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text("إعادة المحاولة", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.omnidroid.ide.ui

import com.omnidroid.ide.ui.theme.IosColors

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.omnidroid.ide.editor.EditorTheme

@Composable
fun SettingsModal(
    currentTheme: EditorTheme,
    onThemeChange: (EditorTheme) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF101726),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF233048)),
            modifier = Modifier.fillMaxWidth().padding(8.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp).fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF80D8FF).copy(alpha = 0.2f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Settings, contentDescription = null, tint = Color(0xFF80D8FF), modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("IDE & Toolchain Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF90A4AE))
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Editor Theme
                    item {
                        Text("EDITOR THEME", style = MaterialTheme.typography.labelSmall, color = Color(0xFF90A4AE), fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        val themes = listOf(EditorTheme.AmoledStudio, EditorTheme.Dracula, EditorTheme.MonokaiPro)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            themes.forEach { th ->
                                val isSelected = currentTheme.name == th.name
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) IosColors.Peach.copy(alpha = 0.16f) else IosColors.Surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) Color(0xFF00E676) else Color(0xFF233048)),
                                    modifier = Modifier.weight(1f).clickable { onThemeChange(th) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(modifier = Modifier.size(24.dp).background(th.background, RoundedCornerShape(4.dp)))
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(th.name, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Keystore Status
                    item {
                        Text("ON-DEVICE CRYPTO KEYSTORE", style = MaterialTheme.typography.labelSmall, color = Color(0xFF90A4AE), fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = IosColors.Surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Debug Keystore (Auto-Generated)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Key Algorithm: RSA 2048-bit • SHA-256", color = Color(0xFF80D8FF), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                Text("Signing Schemes: v1 (JAR), v2 (APK Block), v3 (Android 9+)", color = Color(0xFF90A4AE), fontSize = 10.sp)
                            }
                        }
                    }

                    // Native Toolchain Info
                    item {
                        Text("BUILT-IN TOOLCHAIN", style = MaterialTheme.typography.labelSmall, color = Color(0xFF90A4AE), fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = IosColors.Surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("• AAPT2: Resource Compiler & ARSC Linker", color = Color(0xFFCFD8DC), fontSize = 11.sp)
                                Text("• D8/R8: Android Bytecode Dexer & Code Shrinker", color = Color(0xFFCFD8DC), fontSize = 11.sp)
                                Text("• ECJ / Kotlin: Abstract Syntax Tree & Parser", color = Color(0xFFCFD8DC), fontSize = 11.sp)
                                Text("• BundleTool: Android App Bundle (.aab) Generator", color = Color(0xFFCFD8DC), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.omnidroid.ide.keymap

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omnidroid.ide.data.SettingsManager
import com.omnidroid.ide.ui.theme.IosColors

data class KeymapActionBinding(
    val actionId: String,
    val actionName: String,
    val defaultKey: String,
    var customKey: String
)

@Composable
fun KeymapConfigDialog(
    settingsManager: SettingsManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currentSettings by settingsManager.settings.collectAsState()

    var selectedPreset by remember { mutableStateOf(currentSettings.editorKeymap) }

    // Editable actions list
    val actions = remember {
        mutableStateListOf(
            KeymapActionBinding("action.build", "Build Project", "Ctrl + F9", "Ctrl + F9"),
            KeymapActionBinding("action.run", "Run Application", "Shift + F10", "Shift + F10"),
            KeymapActionBinding("action.find", "Find in Files", "Ctrl + Shift + F", "Ctrl + Shift + F"),
            KeymapActionBinding("action.replace", "Replace in Files", "Ctrl + Shift + R", "Ctrl + Shift + R"),
            KeymapActionBinding("action.refactor", "Refactor / Rename", "Shift + F6", "Shift + F6"),
            KeymapActionBinding("action.format", "Format Code", "Ctrl + Alt + L", "Ctrl + Alt + L"),
            KeymapActionBinding("action.test", "Run Unit Tests", "Ctrl + Shift + T", "Ctrl + Shift + T"),
            KeymapActionBinding("action.terminal", "Toggle Terminal", "Alt + F12", "Alt + F12")
        )
    }

    var editingAction by remember { mutableStateOf<KeymapActionBinding?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.85f)
                .testTag("keymap_config_dialog"),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0F1522),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E2838))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IosColors.Surface)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(22.dp))
                        Column {
                            Text("Keymap Configuration", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Customize keymap presets and reassign editor actions", color = Color(0xFF90A4AE), fontSize = 11.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }

                // Preset selector bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF111724))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Keymap Preset Scheme", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "DEFAULT" to "Default (IntelliJ)",
                            "VIM" to "Vim Mode",
                            "VSCODE" to "VS Code",
                            "CUSTOM" to "Custom"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = selectedPreset == key,
                                onClick = {
                                    selectedPreset = key
                                    // Update presets
                                    when (key) {
                                        "VIM" -> {
                                            actions[0].customKey = ":make"
                                            actions[1].customKey = ":run"
                                            actions[2].customKey = "/"
                                            actions[3].customKey = ":%s"
                                            actions[4].customKey = "cw"
                                            actions[5].customKey = "gg=G"
                                            actions[6].customKey = ":test"
                                            actions[7].customKey = ":terminal"
                                        }
                                        "VSCODE" -> {
                                            actions[0].customKey = "Ctrl + Shift + B"
                                            actions[1].customKey = "F5"
                                            actions[2].customKey = "Ctrl + Shift + F"
                                            actions[3].customKey = "Ctrl + Shift + H"
                                            actions[4].customKey = "F2"
                                            actions[5].customKey = "Shift + Alt + F"
                                            actions[6].customKey = "Ctrl + ; T"
                                            actions[7].customKey = "Ctrl + `"
                                        }
                                        else -> {
                                            actions.forEach { it.customKey = it.defaultKey }
                                        }
                                    }
                                },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                // Actions Table
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("ACTION", color = Color(0xFF78909C), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("ASSIGNED SHORTCUT", color = Color(0xFF78909C), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    items(actions) { item ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = IosColors.Surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingAction = item
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.KeyboardAlt, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(16.dp))
                                    Text(item.actionName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color(0xFF222C3E),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF37474F))
                                    ) {
                                        Text(
                                            text = item.customKey,
                                            color = IosColors.Peach,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF78909C), modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }

                // Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IosColors.Surface)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            selectedPreset = "DEFAULT"
                            actions.forEach { it.customKey = it.defaultKey }
                        }
                    ) {
                        Text("Reset Defaults", color = Color(0xFF90A4AE), fontSize = 11.sp)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onDismiss,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                settingsManager.updateSettings { current ->
                                    current.copy(
                                        editorKeymap = selectedPreset,
                                        customKeymapBindings = actions.joinToString(";") { "${it.actionId}=${it.customKey}" }
                                    )
                                }
                                Toast.makeText(context, "Keymap saved and active!", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                            modifier = Modifier.testTag("save_keymap_button")
                        ) {
                            Text("Apply Keymap", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Modal to reassign shortcut for an action
    if (editingAction != null) {
        val action = editingAction!!
        var keyInput by remember { mutableStateOf(action.customKey) }

        AlertDialog(
            onDismissRequest = { editingAction = null },
            title = { Text("Reassign: ${action.actionName}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Type key combination or select modifiers below:", color = Color(0xFF90A4AE), fontSize = 11.sp)
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = Color.White)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Ctrl + ", "Alt + ", "Shift + ", "F5", "F9", "F10", "F6").forEach { mod ->
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFF1F2B3E),
                                modifier = Modifier.clickable {
                                    keyInput = if (keyInput.isBlank()) mod else "$keyInput + $mod"
                                }
                            ) {
                                Text(mod.trim(), color = Color(0xFF80D8FF), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        action.customKey = keyInput
                        selectedPreset = "CUSTOM"
                        editingAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach)
                ) {
                    Text("Assign", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingAction = null }) {
                    Text("Cancel", color = Color.White)
                }
            },
            containerColor = IosColors.Surface
        )
    }
}

package com.omnidroid.ide.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.templates.PredefinedTemplate
import com.omnidroid.ide.templates.ProjectTemplatesViewModel
import com.omnidroid.ide.templates.TemplateManager
import com.omnidroid.ide.ui.theme.IosColors

@Composable
fun ProjectTemplateSelector(
    viewModel: ProjectTemplatesViewModel,
    selectedTemplateId: String,
    onTemplateSelected: (templateId: String, type: ProjectType) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0: Pre-built, 1: Custom Templates
    var showSaveDialog by remember { mutableStateOf(false) }

    val predefinedTemplates = viewModel.allTemplates
    val customTemplates by viewModel.customTemplates.collectAsState()

    Column(modifier = modifier.fillMaxWidth()) {
        // Tab selector row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (activeTab == 0) IosColors.Peach else IosColors.CardBackground,
                    modifier = Modifier.clickable { activeTab = 0 }
                ) {
                    Text(
                        text = "القوالب الجاهزة (${predefinedTemplates.size})",
                        color = if (activeTab == 0) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (activeTab == 1) IosColors.Peach else IosColors.CardBackground,
                    modifier = Modifier.clickable { activeTab = 1 }
                ) {
                    Text(
                        text = "قوالبي المخصصة (${customTemplates.size})",
                        color = if (activeTab == 1) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Save custom template button
            IconButton(
                onClick = { showSaveDialog = true },
                modifier = Modifier.background(Color(0xFF00E676).copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                    .testTag("save_custom_template_button")
            ) {
                Icon(
                    Icons.Default.BookmarkAdd,
                    contentDescription = "Save Custom Template",
                    tint = Color(0xFF00E676),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (activeTab == 0) {
            // Predefined Scaffolds List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(predefinedTemplates) { tpl ->
                    val isSelected = selectedTemplateId == tpl.id
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) IosColors.Peach.copy(alpha = 0.16f) else IosColors.Surface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isSelected) IosColors.Peach else Color(0xFF233048)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTemplateSelected(tpl.id, tpl.type) }
                            .testTag("scaffold_${tpl.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tpl.type.iconEmoji, fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = tpl.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color(0xFF263238)
                                    ) {
                                        Text(
                                            text = tpl.defaultLanguage,
                                            fontSize = 9.sp,
                                            color = IosColors.Peach,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = tpl.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF90A4AE),
                                    fontSize = 11.sp,
                                    maxLines = 2
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = IosColors.Peach,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Custom Templates List
            if (customTemplates.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.BookmarkBorder,
                            contentDescription = null,
                            tint = Color(0xFF546E7A),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "لا توجد قوالب مخصصة محفوظة بعد",
                            color = Color(0xFF90A4AE),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "اضغط على زر الحفظ أعلاه لحفظ إعدادات قالبك المفضل.",
                            color = Color(0xFF546E7A),
                            fontSize = 11.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(customTemplates) { custom ->
                        val isSelected = selectedTemplateId == custom.baseTemplateId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) IosColors.Peach.copy(alpha = 0.16f) else IosColors.Surface,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) Color(0xFF00E676) else Color(0xFF233048)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTemplateSelected(custom.baseTemplateId, custom.type) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(custom.type.iconEmoji, fontSize = 24.sp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = custom.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = custom.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF90A4AE),
                                        fontSize = 11.sp
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deleteCustomTemplate(custom.id) }) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete",
                                        tint = Color(0xFFFF5252),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Save Custom Template Dialog
    if (showSaveDialog) {
        var customTitle by remember { mutableStateOf("") }
        var customDesc by remember { mutableStateOf("") }
        var selectedBaseType by remember { mutableStateOf(ProjectType.COMPOSE) }

        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("حفظ قالب مخصص جديد", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("احفظ إعداداتك وهيكلية مشروعك للبدء بها مستقبلاً بنقرة واحدة.", fontSize = 12.sp, color = Color(0xFF90A4AE))

                    OutlinedTextField(
                        value = customTitle,
                        onValueChange = { customTitle = it },
                        label = { Text("اسم القالب") },
                        placeholder = { Text("مثلاً: My Clean Architecture Scaffold") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = customDesc,
                        onValueChange = { customDesc = it },
                        label = { Text("الوصف") },
                        placeholder = { Text("وصف مختصر للتقنيات والمكتبات المدمجة") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("النوع الأساسي:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(ProjectType.COMPOSE, ProjectType.BOTTOM_NAV, ProjectType.NAV_DRAWER, ProjectType.TABS_PAGER).forEach { pType ->
                            val isChosen = selectedBaseType == pType
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isChosen) IosColors.Peach else Color(0xFF1E2838),
                                modifier = Modifier.clickable { selectedBaseType = pType }
                            ) {
                                Text(
                                    text = pType.displayName,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isChosen) Color.Black else Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (customTitle.isNotBlank()) {
                            val baseId = when (selectedBaseType) {
                                ProjectType.BOTTOM_NAV -> "bottom_nav"
                                ProjectType.NAV_DRAWER -> "nav_drawer"
                                ProjectType.TABS_PAGER -> "tabs_pager"
                                ProjectType.FLUTTER -> "flutter"
                                ProjectType.RUST_CLI -> "rust_cli"
                                ProjectType.RUST_LIB -> "rust_lib"
                                ProjectType.RUST_ANDROID -> "rust_android"
                                else -> "compose"
                            }
                            viewModel.saveCustomTemplate(
                                title = customTitle,
                                description = customDesc,
                                type = selectedBaseType,
                                baseTemplateId = baseId
                            )
                            showSaveDialog = false
                            activeTab = 1
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach)
                ) {
                    Text("حفظ القالب", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("إلغاء", color = Color(0xFF90A4AE))
                }
            },
            containerColor = Color(0xFF101726)
        )
    }
}

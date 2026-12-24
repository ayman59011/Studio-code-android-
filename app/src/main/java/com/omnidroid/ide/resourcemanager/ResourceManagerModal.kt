package com.omnidroid.ide.resourcemanager

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.ui.theme.IosColors
import com.omnidroid.ide.ui.theme.StudioModalHeader
import com.omnidroid.ide.ui.theme.StudioShapes

enum class ResourceCategory(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    STRINGS("Strings (النصوص)", Icons.Default.FormatQuote),
    DRAWABLES("Drawables (الصور والرسومات)", Icons.Default.Image),
    LAYOUTS("Layouts (التخطيطات)", Icons.Default.Dashboard),
    COLORS("Colors & Values (القيم والألوان)", Icons.Default.Palette)
}

data class ParsedStringResource(
    val name: String,
    val value: String,
    val sourceFile: IdeFile
)

data class ParsedColorResource(
    val name: String,
    val hexValue: String,
    val sourceFile: IdeFile
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResourceManagerModal(
    project: IdeProject,
    files: List<IdeFile>,
    onDismiss: () -> Unit,
    onOpenFile: (IdeFile) -> Unit,
    onUpdateFileContent: (IdeFile, String) -> Unit,
    onOpenLayoutInDesigner: ((IdeFile) -> Unit)? = null
) {
    var selectedCategory by remember { mutableStateOf(ResourceCategory.STRINGS) }
    var searchQuery by remember { mutableStateOf("") }

    // Parse String Resources from strings.xml
    val stringResources = remember(files) {
        val stringFiles = files.filter { it.name.endsWith(".xml") && it.path.contains("values") }
        val parsed = mutableListOf<ParsedStringResource>()
        val stringRegex = Regex("<string\\s+name=[\"']([^\"']+)[\"'][^>]*>(.*?)</string>")

        for (file in stringFiles) {
            for (match in stringRegex.findAll(file.content)) {
                parsed.add(
                    ParsedStringResource(
                        name = match.groupValues[1],
                        value = match.groupValues[2],
                        sourceFile = file
                    )
                )
            }
        }
        parsed
    }

    // Parse Color Resources from colors.xml
    val colorResources = remember(files) {
        val colorFiles = files.filter { it.name.endsWith(".xml") && it.path.contains("values") }
        val parsed = mutableListOf<ParsedColorResource>()
        val colorRegex = Regex("<color\\s+name=[\"']([^\"']+)[\"'][^>]*>(#[0-9A-Fa-f]{6,8})</color>")

        for (file in colorFiles) {
            for (match in colorRegex.findAll(file.content)) {
                parsed.add(
                    ParsedColorResource(
                        name = match.groupValues[1],
                        hexValue = match.groupValues[2],
                        sourceFile = file
                    )
                )
            }
        }
        parsed
    }

    // Drawable Files
    val drawableFiles = remember(files) {
        files.filter { file ->
            file.path.contains("drawable") || file.path.contains("mipmap") ||
                    file.name.endsWith(".png") || file.name.endsWith(".webp") ||
                    file.name.endsWith(".jpg") || (file.path.contains("res/drawable") && file.name.endsWith(".xml"))
        }
    }

    // Layout Files
    val layoutFiles = remember(files) {
        files.filter { it.path.contains("layout") && it.name.endsWith(".xml") }
    }

    // Add String Dialog State
    var showAddStringDialog by remember { mutableStateOf(false) }
    var newStringKey by remember { mutableStateOf("") }
    var newStringVal by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = StudioShapes.Modal,
            color = IosColors.Background
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                StudioModalHeader(
                    title = "مدير الموارد (Resource Manager)",
                    icon = Icons.Default.PermMedia,
                    onDismiss = onDismiss
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("بحث في الموارد (ID / الاسم / القيمة)...", fontSize = 12.sp, color = IosColors.TextTertiary) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(16.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = IosColors.TextTertiary, modifier = Modifier.size(14.dp))
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IosColors.Peach,
                        unfocusedBorderColor = IosColors.CardBorder,
                        focusedContainerColor = IosColors.Surface,
                        unfocusedContainerColor = IosColors.Surface
                    ),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Category Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IosColors.Surface, RoundedCornerShape(8.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ResourceCategory.values().forEach { cat ->
                        val isSelected = selectedCategory == cat
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isSelected) IosColors.Peach else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedCategory = cat }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    cat.icon,
                                    contentDescription = null,
                                    tint = if (isSelected) IosColors.AccentContent else IosColors.TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = cat.label.substringBefore(" ("),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) IosColors.AccentContent else IosColors.TextPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Content Panel
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedCategory) {
                        ResourceCategory.STRINGS -> {
                            val filtered = stringResources.filter {
                                searchQuery.isBlank() || it.name.contains(searchQuery, true) || it.value.contains(searchQuery, true)
                            }
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "إجمالي النصوص: ${filtered.size}",
                                        fontSize = 12.sp,
                                        color = IosColors.TextSecondary
                                    )
                                    Button(
                                        onClick = { showAddStringDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, tint = IosColors.AccentContent, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("إضافة نص جديد", color = IosColors.AccentContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                if (filtered.isEmpty()) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("لا توجد نصوص مطابقة", color = IosColors.TextTertiary, fontSize = 13.sp)
                                    }
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(filtered) { res ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = IosColors.Surface,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(10.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "@string/${res.name}",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp,
                                                            color = IosColors.Peach,
                                                            fontFamily = FontFamily.Monospace
                                                        )
                                                        Spacer(modifier = Modifier.height(2.dp))
                                                        Text(
                                                            text = res.value,
                                                            fontSize = 13.sp,
                                                            color = IosColors.TextPrimary
                                                        )
                                                        Text(
                                                            text = res.sourceFile.path,
                                                            fontSize = 10.sp,
                                                            color = IosColors.TextTertiary,
                                                            fontFamily = FontFamily.Monospace
                                                        )
                                                    }
                                                    IconButton(onClick = {
                                                        onOpenFile(res.sourceFile)
                                                        onDismiss()
                                                    }) {
                                                        Icon(Icons.Default.Edit, contentDescription = "Edit in XML", tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        ResourceCategory.DRAWABLES -> {
                            val filtered = drawableFiles.filter {
                                searchQuery.isBlank() || it.name.contains(searchQuery, true)
                            }

                            if (filtered.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("لا توجد ملفات رسومات أو صور في المشروع", color = IosColors.TextTertiary, fontSize = 13.sp)
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(filtered) { file ->
                                        val isXmlVector = file.name.endsWith(".xml")
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = IosColors.Surface,
                                            border = androidx.compose.foundation.BorderStroke(0.5.dp, IosColors.CardBorder),
                                            modifier = Modifier
                                                .clickable {
                                                    onOpenFile(file)
                                                    onDismiss()
                                                }
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .background(IosColors.Background, RoundedCornerShape(8.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = if (isXmlVector) Icons.Default.Brush else Icons.Default.Image,
                                                        contentDescription = null,
                                                        tint = if (isXmlVector) IosColors.Peach else Color(0xFF64B5F6),
                                                        modifier = Modifier.size(28.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                    text = file.name,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = IosColors.TextPrimary,
                                                    maxLines = 1,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                                Text(
                                                    text = if (isXmlVector) "Vector Drawable" else "Bitmap Asset",
                                                    fontSize = 10.sp,
                                                    color = IosColors.TextSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        ResourceCategory.LAYOUTS -> {
                            val filtered = layoutFiles.filter {
                                searchQuery.isBlank() || it.name.contains(searchQuery, true)
                            }

                            if (filtered.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("لا توجد ملفات تخطيط XML في مجلد layout", color = IosColors.TextTertiary, fontSize = 13.sp)
                                }
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(filtered) { file ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = IosColors.Surface,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onOpenFile(file)
                                                    onDismiss()
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Default.Dashboard, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(20.dp))
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column {
                                                        Text(
                                                            text = "@layout/${file.name.substringBeforeLast(".")}",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp,
                                                            color = IosColors.TextPrimary,
                                                            fontFamily = FontFamily.Monospace
                                                        )
                                                        Text(
                                                            text = file.path,
                                                            fontSize = 10.sp,
                                                            color = IosColors.TextSecondary,
                                                            fontFamily = FontFamily.Monospace
                                                        )
                                                    }
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (onOpenLayoutInDesigner != null) {
                                                        TextButton(
                                                            onClick = {
                                                                onOpenLayoutInDesigner(file)
                                                                onDismiss()
                                                            },
                                                            modifier = Modifier.testTag("resource_open_designer_${file.name}")
                                                        ) {
                                                            Icon(Icons.Default.DesignServices, contentDescription = null, tint = IosColors.Peach, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text("تصميم", color = IosColors.Peach, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                    IconButton(onClick = {
                                                        onOpenFile(file)
                                                        onDismiss()
                                                    }) {
                                                        Icon(Icons.Default.OpenInNew, contentDescription = "Open XML", tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        ResourceCategory.COLORS -> {
                            val filtered = colorResources.filter {
                                searchQuery.isBlank() || it.name.contains(searchQuery, true) || it.hexValue.contains(searchQuery, true)
                            }

                            if (filtered.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("لا توجد تعريفات ألوان في colors.xml", color = IosColors.TextTertiary, fontSize = 13.sp)
                                }
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(filtered) { res ->
                                        val parsedColor = try {
                                            val clean = res.hexValue.removePrefix("#")
                                            val fullHex = if (clean.length == 6) "FF$clean" else clean
                                            Color(fullHex.toLong(16))
                                        } catch (e: Exception) {
                                            Color.Gray
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = IosColors.Surface,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .background(parsedColor, RoundedCornerShape(6.dp))
                                                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "@color/${res.name}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = IosColors.TextPrimary,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                    Text(
                                                        text = res.hexValue.uppercase(),
                                                        fontSize = 11.sp,
                                                        color = IosColors.TextSecondary,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                }
                                                IconButton(onClick = {
                                                    onOpenFile(res.sourceFile)
                                                    onDismiss()
                                                }) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Edit in XML", tint = IosColors.TextSecondary, modifier = Modifier.size(16.dp))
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
    }

    // Add String Resource Modal
    if (showAddStringDialog) {
        val targetStringsFile = files.find { it.path.contains("values/strings.xml") }
        AlertDialog(
            onDismissRequest = { showAddStringDialog = false },
            title = { Text("إضافة نص جديد إلى strings.xml", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = IosColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newStringKey,
                        onValueChange = { newStringKey = it.lowercase().replace(" ", "_") },
                        label = { Text("مفتاح النص (name)") },
                        placeholder = { Text("welcome_title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newStringVal,
                        onValueChange = { newStringVal = it },
                        label = { Text("القيمة (value)") },
                        placeholder = { Text("مرحباً بك في التطبيق") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (targetStringsFile != null && newStringKey.isNotBlank()) {
                            val newTag = "    <string name=\"$newStringKey\">$newStringVal</string>\n</resources>"
                            val updatedContent = targetStringsFile.content.replace("</resources>", newTag)
                            onUpdateFileContent(targetStringsFile, updatedContent)
                            showAddStringDialog = false
                            newStringKey = ""
                            newStringVal = ""
                        }
                    },
                    enabled = newStringKey.isNotBlank() && targetStringsFile != null,
                    colors = ButtonDefaults.buttonColors(containerColor = IosColors.Peach)
                ) {
                    Text("حفظ في strings.xml", color = IosColors.AccentContent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddStringDialog = false }) {
                    Text("إلغاء", color = IosColors.TextSecondary)
                }
            },
            containerColor = IosColors.CardBackground
        )
    }
}

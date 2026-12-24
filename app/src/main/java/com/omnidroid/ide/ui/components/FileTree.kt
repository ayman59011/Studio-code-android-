package com.omnidroid.ide.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.ui.theme.IosColors

sealed class FileTreeNode {
    abstract val path: String
    abstract val name: String

    data class DirectoryNode(
        override val path: String,
        override val name: String,
        val convention: AndroidConvention = AndroidConvention.fromPath(path),
        val children: MutableList<FileTreeNode> = mutableListOf()
    ) : FileTreeNode()

    data class FileNode(
        override val path: String,
        override val name: String,
        val file: IdeFile
    ) : FileTreeNode()
}

enum class AndroidConvention(
    val badgeLabel: String,
    val badgeColor: Color,
    val icon: ImageVector
) {
    SOURCE_ROOT("src", Color(0xFF80D8FF), Icons.Default.Source),
    RESOURCES("res", Color(0xFFFFAB91), Icons.Default.Palette),
    LAYOUT("layout", Color(0xFFFFCC80), Icons.Default.Dashboard),
    VALUES("values", Color(0xFFFFE082), Icons.Default.FormatQuote),
    DRAWABLES("drawable", Color(0xFFA5D6A7), Icons.Default.Image),
    ASSETS("assets", Color(0xFFFFF59D), Icons.Default.FolderZip),
    LIBS("libs", Color(0xFFCE93D8), Icons.Default.LibraryBooks),
    BUILD_OUTPUT("build", Color(0xFF90A4AE), Icons.Default.Build),
    IDEA_CONFIG(".idea", Color(0xFF78909C), Icons.Default.Settings),
    STANDARD("folder", Color(0xFFFFB74D), Icons.Default.Folder);

    companion object {
        fun fromPath(path: String): AndroidConvention {
            val p = path.lowercase()
            return when {
                p.endsWith("src/main/java") || p.endsWith("src/main/kotlin") || p == "src" -> SOURCE_ROOT
                p.endsWith("res/layout") -> LAYOUT
                p.endsWith("res/values") -> VALUES
                p.endsWith("res/drawable") || p.endsWith("res/mipmap") -> DRAWABLES
                p.endsWith("res") || p.contains("/res/") -> RESOURCES
                p.endsWith("assets") || p.contains("/assets/") -> ASSETS
                p.endsWith("libs") || p.contains("/libs/") -> LIBS
                p == "build" || p.startsWith("build/") || p.contains("/build/") -> BUILD_OUTPUT
                p == ".idea" || p.startsWith(".idea/") -> IDEA_CONFIG
                else -> STANDARD
            }
        }
    }
}

@Composable
fun FileTree(
    nodes: List<FileTreeNode>,
    depth: Int = 0,
    activeFileId: String?,
    collapsedPaths: Set<String>,
    onToggleCollapse: (String) -> Unit,
    onFileSelected: (IdeFile) -> Unit,
    onActionClick: (FileTreeNode) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        for (node in nodes) {
            when (node) {
                is FileTreeNode.DirectoryNode -> {
                    val isCollapsed = collapsedPaths.contains(node.path)

                    DirectoryRow(
                        node = node,
                        depth = depth,
                        isCollapsed = isCollapsed,
                        onToggle = { onToggleCollapse(node.path) },
                        onAction = { onActionClick(node) }
                    )

                    AnimatedVisibility(
                        visible = !isCollapsed,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        // RECURSIVE CALL: renders children at depth + 1
                        FileTree(
                            nodes = node.children,
                            depth = depth + 1,
                            activeFileId = activeFileId,
                            collapsedPaths = collapsedPaths,
                            onToggleCollapse = onToggleCollapse,
                            onFileSelected = onFileSelected,
                            onActionClick = onActionClick
                        )
                    }
                }
                is FileTreeNode.FileNode -> {
                    val isSelected = node.file.id == activeFileId
                    FileRow(
                        node = node,
                        depth = depth,
                        isSelected = isSelected,
                        onSelect = { onFileSelected(node.file) },
                        onAction = { onActionClick(node) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectoryRow(
    node: FileTreeNode.DirectoryNode,
    depth: Int,
    isCollapsed: Boolean,
    onToggle: () -> Unit,
    onAction: () -> Unit
) {
    val indent = (depth * 14).dp
    val convention = node.convention

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(vertical = 1.dp)
            .testTag("dir_row_${node.name}")
    ) {
        Row(
            modifier = Modifier
                .padding(start = indent + 4.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (isCollapsed) Icons.Default.ChevronRight else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = IosColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )

            Spacer(modifier = Modifier.width(4.dp))

            Icon(
                convention.icon,
                contentDescription = null,
                tint = convention.badgeColor,
                modifier = Modifier.size(17.dp)
            )

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = node.name,
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = IosColors.TextPrimary
                ),
                modifier = Modifier.weight(1f)
            )

            if (convention != AndroidConvention.STANDARD) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = convention.badgeColor.copy(alpha = 0.15f),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = convention.badgeLabel,
                        color = convention.badgeColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            IconButton(
                onClick = onAction,
                modifier = Modifier.testTag("action_dir_${node.name}")
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "Options",
                    tint = IosColors.TextTertiary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun FileRow(
    node: FileTreeNode.FileNode,
    depth: Int,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onAction: () -> Unit
) {
    val indent = (depth * 14).dp
    val file = node.file
    val isManifest = file.name == "AndroidManifest.xml"
    val isGradle = file.name.endsWith(".gradle") || file.name.endsWith(".gradle.kts")

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isSelected) Color(0xFF2E2419) else Color.Transparent,
        border = if (isSelected) androidx.compose.foundation.BorderStroke(1.dp, IosColors.Peach) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .padding(vertical = 1.dp)
            .testTag("file_row_${file.name}")
    ) {
        Row(
            modifier = Modifier
                .padding(start = indent + 24.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconColor = when {
                isManifest -> Color(0xFFFFD54F)
                isGradle -> Color(0xFF80CBC4)
                file.name.endsWith(".kt") -> Color(0xFFB388FF)
                file.name.endsWith(".java") -> Color(0xFFFFCC80)
                file.name.endsWith(".xml") -> Color(0xFFFF8A65)
                file.name.endsWith(".dart") -> Color(0xFF80D8FF)
                file.name.endsWith(".rs") -> Color(0xFFDEA584)
                file.name == "Cargo.toml" || file.name.endsWith(".toml") -> Color(0xFFFFB74D)
                file.name.endsWith(".json") -> Color(0xFFFFE082)
                file.name.endsWith(".png") || file.name.endsWith(".webp") || file.name.endsWith(".jpg") -> Color(0xFFA5D6A7)
                else -> Color(0xFF90A4AE)
            }

            val icon = when {
                isManifest -> Icons.Default.Security
                isGradle -> Icons.Default.Code
                file.name.endsWith(".png") || file.name.endsWith(".webp") || file.name.endsWith(".jpg") -> Icons.Default.Image
                else -> Icons.Default.Description
            }

            Icon(
                icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(15.dp)
            )

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = file.name,
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) IosColors.Peach else IosColors.TextPrimary
                ),
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onAction,
                modifier = Modifier.testTag("action_file_${file.name}")
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "Options",
                    tint = IosColors.TextTertiary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

fun buildFileTreeStructure(files: List<IdeFile>): List<FileTreeNode> {
    val rootDirs = mutableMapOf<String, FileTreeNode.DirectoryNode>()
    val rootFiles = mutableListOf<FileTreeNode.FileNode>()

    for (file in files) {
        val cleanPath = file.path.trim().replace('\\', '/')
        if (cleanPath == com.omnidroid.ide.git.GitManager.STATE_FILE_PATH) continue
        val parts = cleanPath.split('/').filter { it.isNotBlank() }

        if (parts.size <= 1) {
            rootFiles.add(FileTreeNode.FileNode(cleanPath, file.name, file))
        } else {
            var currentPath = ""
            var currentParent: FileTreeNode.DirectoryNode? = null

            for (i in 0 until parts.size - 1) {
                val folderName = parts[i]
                currentPath = if (currentPath.isEmpty()) folderName else "$currentPath/$folderName"

                val existing = if (currentParent == null) {
                    rootDirs.getOrPut(currentPath) {
                        FileTreeNode.DirectoryNode(currentPath, folderName)
                    }
                } else {
                    val child = currentParent.children
                        .filterIsInstance<FileTreeNode.DirectoryNode>()
                        .find { it.path == currentPath }

                    child ?: FileTreeNode.DirectoryNode(currentPath, folderName).also {
                        currentParent.children.add(it)
                    }
                }

                currentParent = existing
            }

            currentParent?.children?.add(FileTreeNode.FileNode(cleanPath, file.name, file))
        }
    }

    val allRoots = mutableListOf<FileTreeNode>()
    allRoots.addAll(rootDirs.values.sortedBy { it.name })
    allRoots.addAll(rootFiles.sortedBy { it.name })
    return allRoots
}

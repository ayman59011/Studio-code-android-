package com.omnidroid.ide.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.model.Language

@Composable
internal fun EditorAutocompletePopup(
    language: Language,
    items: List<CodeCompletionItem>,
    selectedIndex: Int,
    listState: LazyListState,
    theme: EditorTheme,
    onSelect: (Int, CodeCompletionItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeSelectedIdx = selectedIndex.coerceIn(0, items.lastIndex)
    Surface(
        color = theme.surface,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                0.75.dp,
                theme.keywordColor.copy(alpha = 0.6f),
                RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
            )
            .testTag("editor_autocomplete_popup")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact VSCode-style header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.background.copy(alpha = 0.65f))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${language.displayName} • ${items.size} suggestion(s)  •  Enter/Tab to accept",
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = theme.lineNumberColor
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "✕",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = theme.lineNumberColor
                    ),
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 172.dp)
            ) {
                itemsIndexed(
                    items = items,
                    key = { idx, item -> "${item.kind.name}:${item.label}:$idx" }
                ) { idx, item ->
                    val isSelected = idx == safeSelectedIdx
                    val kindColor = when (item.kind) {
                        CompletionItemKind.FUNCTION -> theme.functionColor
                        CompletionItemKind.CLASS -> theme.typeColor
                        CompletionItemKind.VARIABLE, CompletionItemKind.PROPERTY -> theme.annotationColor
                        CompletionItemKind.KEYWORD -> theme.keywordColor
                        CompletionItemKind.SNIPPET -> Color(0xFF64B5F6)
                        CompletionItemKind.RESOURCE -> Color(0xFFFFB74D)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isSelected) theme.keywordColor.copy(alpha = 0.18f)
                                else Color.Transparent
                            )
                            .clickable { onSelect(idx, item) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left active selection indicator (VSCode style)
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(18.dp)
                                .background(
                                    if (isSelected) theme.keywordColor else Color.Transparent,
                                    RoundedCornerShape(2.dp)
                                )
                        )
                        Spacer(modifier = Modifier.width(6.dp))

                        // Kind icon badge
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = kindColor.copy(alpha = if (isSelected) 0.30f else 0.18f),
                            modifier = Modifier.width(30.dp)
                        ) {
                            Text(
                                text = item.kind.badge,
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = kindColor,
                                    textAlign = TextAlign.Center
                                ),
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = item.label,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = theme.textColor
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        if (item.detail.isNotBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = item.detail,
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = theme.lineNumberColor
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        if (isSelected) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(3.dp),
                                color = theme.keywordColor.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = "↵ Enter",
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = theme.keywordColor
                                    ),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

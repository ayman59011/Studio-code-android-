package com.omnidroid.ide.editor

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.model.Language

private val RUST_SYMBOLS = listOf(
    "::", "->", "=>", "&", "&mut ", "'", "#", "!", "{", "}", "(", ")", ";", "<", ">", "=", "\"", ":", ".", ",", "[", "]"
)
private val DEFAULT_SYMBOLS = listOf(
    "{", "}", "(", ")", ";", "<", ">", "=", "\"", "'", ":", ".", ",", "!", "&", "|", "->", "$", "[", "]"
)

@Composable
internal fun EditorSymbolBar(
    language: Language,
    theme: EditorTheme,
    onInsertSymbol: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = theme.surface,
        modifier = modifier
            .fillMaxWidth()
            .border(0.5.dp, theme.lineNumberColor.copy(alpha = 0.5f))
            .testTag("editor_symbol_shortcut_bar")
    ) {
        val symbols = if (language == Language.RUST) RUST_SYMBOLS else DEFAULT_SYMBOLS
        LazyRow(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(symbols, key = { it }) { sym ->
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = theme.currentLineBackground,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 38.dp, minHeight = 36.dp)
                        .clickable { onInsertSymbol(sym) }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = sym,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = theme.operatorColor
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

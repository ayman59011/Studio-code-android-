package com.omnidroid.ide.editor

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun EditorFindReplaceBar(
    findQuery: String,
    replaceQuery: String,
    theme: EditorTheme,
    onFindQueryChange: (String) -> Unit,
    onReplaceQueryChange: (String) -> Unit,
    onReplaceAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = theme.surface,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, theme.lineNumberColor)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = findQuery,
                    onValueChange = onFindQueryChange,
                    placeholder = { Text("Find...", color = theme.lineNumberColor, fontSize = 12.sp) },
                    textStyle = TextStyle(color = theme.textColor, fontSize = 12.sp),
                    modifier = Modifier.weight(1f).height(44.dp),
                    singleLine = true
                )
                Spacer(modifier = Modifier.width(6.dp))
                OutlinedTextField(
                    value = replaceQuery,
                    onValueChange = onReplaceQueryChange,
                    placeholder = { Text("Replace...", color = theme.lineNumberColor, fontSize = 12.sp) },
                    textStyle = TextStyle(color = theme.textColor, fontSize = 12.sp),
                    modifier = Modifier.weight(1f).height(44.dp),
                    singleLine = true
                )
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = onReplaceAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("All", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

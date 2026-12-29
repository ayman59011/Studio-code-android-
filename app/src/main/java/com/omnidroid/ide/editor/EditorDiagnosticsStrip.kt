package com.omnidroid.ide.editor

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.DiagnosticSeverity

@Composable
internal fun EditorDiagnosticsStrip(
    diagnostics: List<Diagnostic>,
    diagnosticsByLine: Map<Int, List<Diagnostic>>,
    activeLine: Int,
    theme: EditorTheme,
    onOpenDiagnosticsSheet: () -> Unit,
    onApplyQuickFix: (Diagnostic) -> Unit,
    onJumpToLine: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val lineDiags = diagnosticsByLine[activeLine].orEmpty()
    val featuredDiag = lineDiags.firstOrNull { it.severity == DiagnosticSeverity.ERROR }
        ?: lineDiags.firstOrNull()
    val accentColor = when {
        featuredDiag?.severity == DiagnosticSeverity.ERROR -> Color(0xFFFF5252)
        featuredDiag != null -> Color(0xFFFFB300)
        diagnostics.any { it.severity == DiagnosticSeverity.ERROR } -> Color(0xFFFF8A80)
        else -> Color(0xFFFFD54F)
    }

    Surface(
        color = theme.surface,
        modifier = modifier
            .fillMaxWidth()
            .border(0.5.dp, accentColor.copy(alpha = 0.45f))
            .testTag("editor_cursor_diagnostic_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (featuredDiag?.severity == DiagnosticSeverity.ERROR || diagnostics.any { it.severity == DiagnosticSeverity.ERROR }) {
                    Icons.Default.ErrorOutline
                } else {
                    Icons.Default.WarningAmber
                },
                contentDescription = "Diagnostic status",
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (featuredDiag != null) {
                    "L${featuredDiag.line}:${featuredDiag.column} — ${featuredDiag.message}"
                } else {
                    "${diagnostics.size} diagnostic(s) in file (L:$activeLine)"
                },
                color = theme.textColor,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        if (featuredDiag != null) {
                            onOpenDiagnosticsSheet()
                        } else {
                            diagnostics.firstOrNull()?.let { onJumpToLine(it.line) }
                        }
                    }
            )

            if (featuredDiag?.quickFix != null) {
                TextButton(
                    onClick = { onApplyQuickFix(featuredDiag) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("editor_quick_fix_button")
                ) {
                    Text(
                        text = "إصلاح سريع",
                        color = Color(0xFF69F0AE),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = {
                    val sorted = diagnostics.sortedBy { it.line }
                    val prev = sorted.lastOrNull { it.line < activeLine } ?: sorted.last()
                    onJumpToLine(prev.line)
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("editor_prev_issue_btn")
            ) {
                Icon(
                    Icons.Default.KeyboardArrowUp,
                    contentDescription = "Previous issue",
                    tint = theme.textColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = {
                    val sorted = diagnostics.sortedBy { it.line }
                    val next = sorted.firstOrNull { it.line > activeLine } ?: sorted.first()
                    onJumpToLine(next.line)
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("editor_next_issue_btn")
            ) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = "Next issue",
                    tint = theme.textColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

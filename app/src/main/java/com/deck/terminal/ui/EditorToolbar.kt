package com.deck.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.ui.theme.DeckColors

private data class EditorSymbolKey(val label: String, val insert: String)

private val EDITOR_SYMBOLS = listOf(
    EditorSymbolKey("TAB", "  "),
    EditorSymbolKey("{", "{"),
    EditorSymbolKey("}", "}"),
    EditorSymbolKey("(", "("),
    EditorSymbolKey(")", ")"),
    EditorSymbolKey("[", "["),
    EditorSymbolKey("]", "]"),
    EditorSymbolKey("\"", "\""),
    EditorSymbolKey("'", "'"),
    EditorSymbolKey("$", "$"),
    EditorSymbolKey("=", "="),
    EditorSymbolKey("/", "/"),
    EditorSymbolKey("-", "-"),
    EditorSymbolKey("_", "_"),
    EditorSymbolKey(";", ";"),
    EditorSymbolKey("|", "|"),
    EditorSymbolKey("\\", "\\"),
    EditorSymbolKey("<", "<"),
    EditorSymbolKey(">", ">")
)

@Composable
internal fun EditorSearchBar(
    query: String,
    matchCount: Int,
    activeIndex: Int,
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    val counter = when {
        query.isBlank() -> ""
        matchCount == 0 -> "0/0"
        else -> "${activeIndex + 1}/$matchCount"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeckColors.SurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(DeckColors.Surface)
                .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(6.dp))
                .padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                ),
                cursorBrush = SolidColor(DeckColors.Accent),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            text = com.deck.terminal.data.tr("Поиск по файлу...", "Search in file..."),
                            color = DeckColors.Muted,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 12.sp
                        )
                    }
                    inner()
                }
            )
        }

        if (counter.isNotEmpty()) {
            Text(
                text = counter,
                color = if (matchCount > 0) DeckColors.Foreground else DeckColors.Error,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false
            )
        }

        ToolbarIconButton(text = "↑", enabled = matchCount > 0, onClick = onPrev)
        ToolbarIconButton(text = "↓", enabled = matchCount > 0, onClick = onNext)
        ToolbarIconButton(text = "×", enabled = true, onClick = onClose)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(DeckColors.Border)
    )
}

@Composable
internal fun EditorSymbolBar(onInsert: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeckColors.Background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EDITOR_SYMBOLS.forEach { key ->
                val shape = RoundedCornerShape(6.dp)
                Box(
                    modifier = Modifier
                        .widthIn(min = 34.dp)
                        .height(32.dp)
                        .clip(shape)
                        .background(DeckColors.SurfaceElevated)
                        .border(1.dp, DeckColors.Border, shape)
                        .clickable { onInsert(key.insert) }
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = key.label,
                        color = DeckColors.Foreground,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
internal fun ToolbarIconButton(
    text: String,
    enabled: Boolean,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (active) DeckColors.Accent else DeckColors.SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (active) DeckColors.Accent else DeckColors.Border,
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = when {
                active -> DeckColors.OnAccent
                enabled -> DeckColors.Foreground
                else -> DeckColors.Muted.copy(alpha = 0.4f)
            },
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

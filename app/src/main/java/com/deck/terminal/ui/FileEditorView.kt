package com.deck.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.ui.theme.DeckColors
import java.io.File

@Composable
internal fun FileEditorView(
    file: File,
    displayPath: String,
    content: String,
    hasUnsavedChanges: Boolean,
    isLoading: Boolean,
    statusText: String?,
    onContentChange: (String) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    val language = remember(file.name) { detectCodeLanguage(file.name) }
    val visualTransformation = remember(language) { CodeSyntaxVisualTransformation(language) }
    val lineCount = remember(content) {
        if (content.isEmpty()) 1 else content.count { it == '\n' } + 1
    }
    var wordWrap by remember(file.absolutePath) { mutableStateOf(false) }
    var gutterLabels by remember(file.absolutePath) { mutableStateOf("1") }

    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "←",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    text = if (hasUnsavedChanges) "${file.name} *" else file.name,
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusText ?: displayPath,
                    color = if (statusText?.startsWith("Ошибка") == true) DeckColors.Error else DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (hasUnsavedChanges) DeckColors.Accent else DeckColors.SurfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (hasUnsavedChanges) DeckColors.Accent else DeckColors.Border,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable(enabled = hasUnsavedChanges, onClick = onSave)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Сохранить",
                    color = if (hasUnsavedChanges) DeckColors.OnAccent else DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DeckColors.Background)
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, RoundedCornerShape(5.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = language.badge,
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (wordWrap) DeckColors.Accent else DeckColors.SurfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (wordWrap) DeckColors.Accent else DeckColors.Border,
                        shape = RoundedCornerShape(5.dp)
                    )
                    .clickable { wordWrap = !wordWrap }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (wordWrap) "Перенос: вкл" else "Перенос: выкл",
                    color = if (wordWrap) DeckColors.OnAccent else DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    fontWeight = if (wordWrap) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "$lineCount строк",
                color = DeckColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )

        if (isLoading) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Чтение файла...",
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )
            }
        } else {
            val codeTextStyle = TextStyle(
                color = DeckColors.Foreground,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(DeckColors.Surface)
                    .verticalScroll(verticalScroll)
                    .padding(vertical = 12.dp)
            ) {
                Text(
                    text = gutterLabels,
                    color = DeckColors.Muted,
                    style = codeTextStyle.copy(
                        color = DeckColors.Muted,
                        textAlign = TextAlign.End
                    ),
                    modifier = Modifier
                        .widthIn(min = 38.dp)
                        .padding(start = 8.dp, end = 10.dp)
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    val minEditorWidth = maxWidth
                    val containerModifier = if (wordWrap) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(horizontalScroll)
                    }
                    val fieldModifier = if (wordWrap) {
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 420.dp)
                    } else {
                        Modifier
                            .widthIn(min = minEditorWidth)
                            .defaultMinSize(minHeight = 420.dp)
                    }

                    Box(modifier = containerModifier) {
                        BasicTextField(
                            value = content,
                            onValueChange = onContentChange,
                            modifier = fieldModifier,
                            textStyle = codeTextStyle,
                            cursorBrush = SolidColor(DeckColors.Accent),
                            visualTransformation = visualTransformation,
                            onTextLayout = { layoutResult ->
                                gutterLabels = buildGutterLabels(content, layoutResult)
                            },
                            decorationBox = { innerTextField ->
                                if (content.isEmpty()) {
                                    Text(
                                        text = "Пустой файл. Начни вводить код или текст...",
                                        color = DeckColors.Muted,
                                        style = codeTextStyle.copy(color = DeckColors.Muted)
                                    )
                                }
                                innerTextField()
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun buildGutterLabels(text: String, layout: TextLayoutResult): String {
    val visualCount = layout.lineCount.coerceAtLeast(1)
    val sb = StringBuilder(visualCount * 4)
    var logicalLine = 1
    for (i in 0 until visualCount) {
        if (i > 0) sb.append('\n')
        if (i == 0) {
            sb.append(logicalLine)
        } else {
            val start = layout.getLineStart(i)
            if (start in 1..text.length && text[start - 1] == '\n') {
                logicalLine++
                sb.append(logicalLine)
            }
        }
    }
    return sb.toString()
}

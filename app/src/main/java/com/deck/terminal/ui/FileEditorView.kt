package com.deck.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.data.FileEntry
import com.deck.terminal.data.formatFileSize
import com.deck.terminal.data.formatShortDate
import com.deck.terminal.ui.theme.DeckColors
import java.io.File
import java.util.Locale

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
    val lineCount = remember(content) {
        if (content.isEmpty()) 1 else content.count { it == '\n' } + 1
    }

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
                    text = statusText ?: "$lineCount строк · $displayPath",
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
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(DeckColors.Surface)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                BasicTextField(
                    value = content,
                    onValueChange = onContentChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 400.dp),
                    textStyle = TextStyle(
                        color = DeckColors.Foreground,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    ),
                    cursorBrush = SolidColor(DeckColors.Accent),
                    decorationBox = { innerTextField ->
                        if (content.isEmpty()) {
                            Text(
                                text = "Пустой файл. Начни вводить код или текст...",
                                color = DeckColors.Muted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp
                            )
                        }
                        innerTextField()
                    }
                )
            }
        }
    }
}

@Composable
internal fun ParentDirRow(onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.SurfaceElevated)
            .border(1.dp, DeckColors.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "..",
            color = DeckColors.Accent,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Уровень выше",
            color = DeckColors.Muted,
            fontFamily = FontFamily.SansSerif,
            fontSize = 13.sp
        )
    }
}

@Composable
internal fun FileEntryRow(
    entry: FileEntry,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val badgeText = remember(entry.name, entry.isDirectory) {
        if (entry.isDirectory) {
            "DIR"
        } else {
            entry.name.substringAfterLast('.', "")
                .uppercase(Locale.US)
                .take(4)
                .ifBlank { "FILE" }
        }
    }
    val metaText = remember(entry.isDirectory, entry.sizeBytes, entry.lastModified) {
        val date = formatShortDate(entry.lastModified)
        if (entry.isDirectory) "Папка · $date" else "${formatFileSize(entry.sizeBytes)} · $date"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (entry.isDirectory) DeckColors.SurfacePressed else DeckColors.SurfaceElevated)
                .border(
                    width = 1.dp,
                    color = if (entry.isDirectory) DeckColors.BorderStrong else DeckColors.Border,
                    shape = RoundedCornerShape(6.dp)
                )
                .padding(vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badgeText,
                color = if (entry.isDirectory) DeckColors.Accent else DeckColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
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
                text = entry.name,
                color = DeckColors.Foreground,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metaText,
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onRename)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Text(
                text = "Имя",
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onDelete)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Text(
                text = "×",
                color = DeckColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

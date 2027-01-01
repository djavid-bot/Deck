package com.deck.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.data.ClipboardOp
import com.deck.terminal.data.FileClipboardItem
import com.deck.terminal.data.FileEntry
import com.deck.terminal.data.formatFileSize
import com.deck.terminal.data.formatShortDate
import com.deck.terminal.ui.theme.DeckColors
import java.util.Locale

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
internal fun FileClipboardBanner(
    item: FileClipboardItem,
    busy: Boolean,
    onPaste: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    val badge = if (item.op == ClipboardOp.COPY) "COPY" else "MOVE"
    val hint = if (item.op == ClipboardOp.COPY) {
        "Перейди в нужную папку и нажми «Вставить»"
    } else {
        "Будет перемещено в открытую папку"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(shape)
            .background(DeckColors.SurfaceElevated)
            .border(1.dp, DeckColors.BorderStrong, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(DeckColors.Accent)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = badge,
                    color = DeckColors.OnAccent,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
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
                    text = item.source.name,
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = hint,
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (busy) DeckColors.SurfacePressed else DeckColors.Accent)
                    .clickable(enabled = !busy, onClick = onPaste)
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (busy) "Выполняется..." else "Вставить сюда",
                    color = if (busy) DeckColors.Muted else DeckColors.OnAccent,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.Background)
                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(7.dp))
                    .clickable(enabled = !busy, onClick = onCancel)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Отмена",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun FileEntryRow(
    entry: FileEntry,
    onClick: () -> Unit,
    onRun: (() -> Unit)? = null,
    onToggleExecutable: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onMove: (() -> Unit)? = null,
    onZip: (() -> Unit)? = null,
    onExtract: (() -> Unit)? = null,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val badgeText = remember(entry.name, entry.isDirectory, entry.isExecutable) {
        if (entry.isDirectory) {
            "DIR"
        } else {
            entry.name.substringAfterLast('.', "")
                .uppercase(Locale.US)
                .take(4)
                .ifBlank { if (entry.isExecutable) "EXEC" else "FILE" }
        }
    }
    val metaText = remember(entry.isDirectory, entry.sizeBytes, entry.lastModified, entry.isExecutable) {
        val date = formatShortDate(entry.lastModified)
        when {
            entry.isDirectory -> "Папка · $date"
            entry.isExecutable -> "${formatFileSize(entry.sizeBytes)} · $date · +x"
            else -> "${formatFileSize(entry.sizeBytes)} · $date"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (entry.isDirectory || entry.isExecutable) DeckColors.SurfacePressed else DeckColors.SurfaceElevated
                    )
                    .border(
                        width = 1.dp,
                        color = if (entry.isDirectory || entry.isExecutable) DeckColors.BorderStrong else DeckColors.Border,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    color = if (entry.isDirectory || entry.isExecutable) DeckColors.Accent else DeckColors.Muted,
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onRun != null) {
                FileActionChip(label = "▶ Запуск", highlighted = true, onClick = onRun)
            }
            if (onExtract != null) {
                FileActionChip(label = "Распак.", highlighted = true, onClick = onExtract)
            }
            if (onCopy != null) {
                FileActionChip(label = "Копир.", highlighted = false, onClick = onCopy)
            }
            if (onMove != null) {
                FileActionChip(label = "Перем.", highlighted = false, onClick = onMove)
            }
            if (onZip != null) {
                FileActionChip(label = "В .zip", highlighted = false, onClick = onZip)
            }
            if (onToggleExecutable != null) {
                FileActionChip(
                    label = "+x",
                    highlighted = entry.isExecutable,
                    monospace = true,
                    onClick = onToggleExecutable
                )
            }
            if (onShare != null) {
                FileActionChip(label = "Поделиться", highlighted = false, onClick = onShare)
            }
            FileActionChip(label = "Имя", highlighted = false, onClick = onRename)
        }
    }
}

@Composable
private fun FileActionChip(
    label: String,
    highlighted: Boolean,
    monospace: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (highlighted) DeckColors.Accent else DeckColors.SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (highlighted) DeckColors.Accent else DeckColors.Border,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (highlighted) DeckColors.OnAccent else DeckColors.Muted,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

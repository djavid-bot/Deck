package com.deck.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.deck.terminal.data.FileEntry
import com.deck.terminal.data.tr
import com.deck.terminal.ui.theme.DeckColors

@Composable
internal fun QuickPathChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) DeckColors.Accent else DeckColors.SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (selected) DeckColors.Accent else DeckColors.Border,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) DeckColors.OnAccent else DeckColors.Muted,
            fontFamily = FontFamily.SansSerif,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun CreateEntryDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, isFolder: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var isFolder by remember { mutableStateOf(false) }
    val trimmed = name.trim()
    val valid = trimmed.isNotEmpty() && !trimmed.contains('/') && trimmed != "." && trimmed != ".."

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DeckColors.Surface)
                .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(12.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = tr("Создать", "Create"),
                color = DeckColors.Foreground,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickPathChip(label = tr("Файл", "File"), selected = !isFolder, onClick = { isFolder = false })
                QuickPathChip(label = tr("Папка", "Folder"), selected = isFolder, onClick = { isFolder = true })
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = {
                    Text(
                        if (isFolder) tr("Имя папки (например, scripts)", "Folder name (e.g. scripts)")
                        else tr("Имя файла (например, main.py)", "File name (e.g. main.py)"),
                        fontSize = 13.sp
                    )
                },
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DeckColors.Accent,
                    unfocusedBorderColor = DeckColors.BorderStrong,
                    focusedTextColor = DeckColors.Foreground,
                    unfocusedTextColor = DeckColors.Foreground,
                    cursorColor = DeckColors.Accent,
                    focusedContainerColor = DeckColors.SurfaceElevated,
                    unfocusedContainerColor = DeckColors.SurfaceElevated,
                    focusedPlaceholderColor = DeckColors.Muted,
                    unfocusedPlaceholderColor = DeckColors.Muted
                )
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text(tr("Отмена", "Cancel"), color = DeckColors.Muted, fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { if (valid) onCreate(trimmed, isFolder) },
                    enabled = valid,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeckColors.Accent,
                        contentColor = DeckColors.OnAccent,
                        disabledContainerColor = DeckColors.SurfaceElevated,
                        disabledContentColor = DeckColors.Muted
                    )
                ) {
                    Text(tr("Создать", "Create"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun RenameEntryDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val trimmed = name.trim()
    val valid = trimmed.isNotEmpty() && !trimmed.contains('/') && trimmed != "." && trimmed != ".."

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DeckColors.Surface)
                .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(12.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = tr("Переименовать", "Rename"),
                color = DeckColors.Foreground,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DeckColors.Accent,
                    unfocusedBorderColor = DeckColors.BorderStrong,
                    focusedTextColor = DeckColors.Foreground,
                    unfocusedTextColor = DeckColors.Foreground,
                    cursorColor = DeckColors.Accent,
                    focusedContainerColor = DeckColors.SurfaceElevated,
                    unfocusedContainerColor = DeckColors.SurfaceElevated
                )
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text(tr("Отмена", "Cancel"), color = DeckColors.Muted, fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { if (valid) onConfirm(trimmed) },
                    enabled = valid,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeckColors.Accent,
                        contentColor = DeckColors.OnAccent,
                        disabledContainerColor = DeckColors.SurfaceElevated,
                        disabledContentColor = DeckColors.Muted
                    )
                ) {
                    Text(tr("Готово", "Done"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun DeleteEntryDialog(
    entry: FileEntry,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DeckColors.Surface)
                .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(12.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (entry.isDirectory) tr("Удалить папку?", "Delete folder?") else tr("Удалить файл?", "Delete file?"),
                color = DeckColors.Foreground,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
            Text(
                text = if (entry.isDirectory) {
                    tr(
                        "«${entry.name}» и всё её содержимое будут удалены безвозвратно.",
                        "\"${entry.name}\" and all of its contents will be permanently deleted."
                    )
                } else {
                    tr(
                        "«${entry.name}» будет удалён безвозвратно.",
                        "\"${entry.name}\" will be permanently deleted."
                    )
                },
                color = DeckColors.Muted,
                fontSize = 13.sp
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text(tr("Отмена", "Cancel"), color = DeckColors.Muted, fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeckColors.Error,
                        contentColor = DeckColors.OnAccent
                    )
                ) {
                    Text(tr("Удалить", "Delete"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun UnsavedChangesDialog(
    onDismiss: () -> Unit,
    onDiscard: () -> Unit,
    onSaveAndClose: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DeckColors.Surface)
                .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(12.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = tr("Есть несохранённые правки", "Unsaved changes"),
                color = DeckColors.Foreground,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
            Text(
                text = tr("Сохранить изменения перед выходом из редактора?", "Save changes before leaving the editor?"),
                color = DeckColors.Muted,
                fontSize = 13.sp
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDiscard) {
                    Text(tr("Не сохранять", "Discard"), color = DeckColors.Error, fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onSaveAndClose,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeckColors.Accent,
                        contentColor = DeckColors.OnAccent
                    )
                ) {
                    Text(tr("Сохранить", "Save"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

package com.deck.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.deck.terminal.data.CommandMacro
import com.deck.terminal.data.CommandRepository
import com.deck.terminal.ui.theme.DeckColors
import java.util.UUID

@Composable
fun CommandsScreen(
    onExecuteCommand: (CommandMacro) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember(context) { CommandRepository(context.applicationContext) }
    var commands by remember { mutableStateOf(repository.loadCommands()) }
    var editingMacro by remember { mutableStateOf<CommandMacro?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<CommandMacro?>(null) }

    fun persist(updated: List<CommandMacro>) {
        commands = updated
        repository.saveCommands(updated)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeckColors.Background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Команды",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp
                )
                Text(
                    text = "Нажми на карточку для запуска в терминале",
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeckColors.Accent)
                    .clickable {
                        editingMacro = null
                        showEditorDialog = true
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "+ Новая",
                    color = DeckColors.OnAccent,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )

        if (commands.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Список команд пуст",
                        color = DeckColors.Foreground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Добавь частые команды через кнопку «+ Новая»",
                        color = DeckColors.Muted,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(commands, key = { it.id }) { macro ->
                    CommandCard(
                        macro = macro,
                        onRun = { onExecuteCommand(macro) },
                        onEdit = {
                            editingMacro = macro
                            showEditorDialog = true
                        },
                        onDelete = { pendingDelete = macro }
                    )
                }
            }
        }
    }

    if (showEditorDialog) {
        CommandEditorDialog(
            initial = editingMacro,
            onDismiss = { showEditorDialog = false },
            onSave = { title, command, autoExecute ->
                val current = editingMacro
                val updated = if (current == null) {
                    listOf(
                        CommandMacro(
                            id = UUID.randomUUID().toString(),
                            title = title,
                            command = command,
                            autoExecute = autoExecute
                        )
                    ) + commands
                } else {
                    commands.map { item ->
                        if (item.id == current.id) {
                            item.copy(
                                title = title,
                                command = command,
                                autoExecute = autoExecute
                            )
                        } else {
                            item
                        }
                    }
                }
                persist(updated)
                showEditorDialog = false
            }
        )
    }

    pendingDelete?.let { macro ->
        DeleteCommandDialog(
            macro = macro,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                persist(commands.filterNot { it.id == macro.id })
                pendingDelete = null
            }
        )
    }
}

@Composable
private fun CommandCard(
    macro: CommandMacro,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .clickable(onClick = onRun)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = macro.title,
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (macro.autoExecute) "ENTER" else "ВСТАВКА",
                    color = if (macro.autoExecute) DeckColors.Foreground else DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onEdit)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Изм",
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(DeckColors.SurfaceElevated)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = macro.command,
                color = DeckColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CommandEditorDialog(
    initial: CommandMacro?,
    onDismiss: () -> Unit,
    onSave: (title: String, command: String, autoExecute: Boolean) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var command by remember(initial) { mutableStateOf(initial?.command.orEmpty()) }
    var autoExecute by remember(initial) { mutableStateOf(initial?.autoExecute ?: true) }
    val canSave = title.isNotBlank() && command.isNotBlank()

    val fieldColors = OutlinedTextFieldDefaults.colors(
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
                text = if (initial == null) "Новая команда" else "Редактировать команду",
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Название (например, Сборка APK)", fontSize = 13.sp) },
                textStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 14.sp
                ),
                shape = RoundedCornerShape(8.dp),
                colors = fieldColors
            )

            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
                placeholder = { Text("Команда (например, git status)", fontSize = 13.sp) },
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                ),
                shape = RoundedCornerShape(8.dp),
                colors = fieldColors
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Выполнять сразу (Enter)",
                        color = DeckColors.Foreground,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (autoExecute) "Запустится сразу после нажатия" else "Только вставит текст в строку",
                        color = DeckColors.Muted,
                        fontSize = 11.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = autoExecute,
                    onCheckedChange = { autoExecute = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = DeckColors.OnAccent,
                        checkedTrackColor = DeckColors.Accent,
                        uncheckedThumbColor = DeckColors.Muted,
                        uncheckedTrackColor = DeckColors.SurfaceElevated,
                        uncheckedBorderColor = DeckColors.BorderStrong
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "Отмена",
                        color = DeckColors.Muted,
                        fontSize = 13.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (canSave) {
                            onSave(title.trim(), command, autoExecute)
                        }
                    },
                    enabled = canSave,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeckColors.Accent,
                        contentColor = DeckColors.OnAccent,
                        disabledContainerColor = DeckColors.SurfaceElevated,
                        disabledContentColor = DeckColors.Muted
                    )
                ) {
                    Text(
                        text = "Сохранить",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun DeleteCommandDialog(
    macro: CommandMacro,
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
                text = "Удалить команду?",
                color = DeckColors.Foreground,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
            Text(
                text = "«${macro.title}» будет удалена из списка.",
                color = DeckColors.Muted,
                fontSize = 13.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Отмена", color = DeckColors.Muted, fontSize = 13.sp)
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
                    Text("Удалить", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

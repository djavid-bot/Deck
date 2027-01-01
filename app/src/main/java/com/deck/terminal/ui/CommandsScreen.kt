package com.deck.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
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
import com.deck.terminal.data.CommandCategories
import com.deck.terminal.data.CommandMacro
import com.deck.terminal.data.CommandRepository
import com.deck.terminal.data.displayTitle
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
    var selectedCategory by remember { mutableStateOf(CommandCategories.ALL) }
    var editingMacro by remember { mutableStateOf<CommandMacro?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<CommandMacro?>(null) }
    var showPackages by remember { mutableStateOf(false) }
    var showSysMonitor by remember { mutableStateOf(false) }

    val filteredCommands = remember(commands, selectedCategory) {
        if (selectedCategory == CommandCategories.ALL) {
            commands
        } else {
            commands.filter { it.category == selectedCategory }
        }
    }

    fun persist(updated: List<CommandMacro>) {
        commands = updated
        repository.saveCommands(updated)
    }

    if (showSysMonitor) {
        SystemMonitorScreen(onBack = { showSysMonitor = false })
        return
    }

    if (showPackages) {
        PackageManagerScreen(
            onRunCommand = { cmd ->
                showPackages = false
                onExecuteCommand(
                    CommandMacro(
                        title = "PKG",
                        command = cmd,
                        autoExecute = true
                    )
                )
            },
            onBack = { showPackages = false }
        )
        return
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = com.deck.terminal.data.tr("Команды", "Commands"),
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    maxLines = 1
                )
                Text(
                    text = com.deck.terminal.data.tr("Нажми для запуска в терминале", "Tap to run in terminal"),
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(8.dp))
                    .clickable { showSysMonitor = true }
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Text(
                    text = "SYS",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(8.dp))
                    .clickable { showPackages = true }
                    .padding(horizontal = 11.dp, vertical = 9.dp)
            ) {
                Text(
                    text = "PKG",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeckColors.Accent)
                    .clickable {
                        editingMacro = null
                        showEditorDialog = true
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(
                    text = com.deck.terminal.data.tr("+ Новая", "+ New"),
                    color = DeckColors.OnAccent,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CommandCategories.filters.forEach { category ->
                val isSelected = category == selectedCategory
                val chipShape = RoundedCornerShape(7.dp)
                Box(
                    modifier = Modifier
                        .clip(chipShape)
                        .background(if (isSelected) DeckColors.Accent else DeckColors.SurfaceElevated)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) DeckColors.Accent else DeckColors.Border,
                            shape = chipShape
                        )
                        .clickable { selectedCategory = category }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = CommandCategories.displayLabel(category),
                        color = if (isSelected) DeckColors.OnAccent else DeckColors.Muted,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )

        if (filteredCommands.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = com.deck.terminal.data.tr("В этой категории пусто", "No commands here"),
                        color = DeckColors.Foreground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = com.deck.terminal.data.tr("Добавь команду кнопкой «+ Новая»", "Add a command with + New"),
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
                items(filteredCommands, key = { it.id }) { macro ->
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
        val defaultCategory = if (selectedCategory in CommandCategories.editable) {
            selectedCategory
        } else {
            CommandCategories.SYSTEM
        }
        CommandEditorDialog(
            initial = editingMacro,
            defaultCategory = defaultCategory,
            onDismiss = { showEditorDialog = false },
            onSave = { title, command, autoExecute, category ->
                val current = editingMacro
                val updated = if (current == null) {
                    listOf(
                        CommandMacro(
                            id = UUID.randomUUID().toString(),
                            title = title,
                            command = command,
                            autoExecute = autoExecute,
                            category = category
                        )
                    ) + commands
                } else {
                    commands.map { item ->
                        if (item.id == current.id) {
                            item.copy(
                                title = title,
                                command = command,
                                autoExecute = autoExecute,
                                category = category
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
                text = macro.displayTitle(),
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
                    text = if (macro.autoExecute) "ENTER" else com.deck.terminal.data.tr("ВСТАВКА", "INSERT"),
                    color = if (macro.autoExecute) DeckColors.Foreground else DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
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
                    text = com.deck.terminal.data.tr("Изм", "Edit"),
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
    defaultCategory: String,
    onDismiss: () -> Unit,
    onSave: (title: String, command: String, autoExecute: Boolean, category: String) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.displayTitle().orEmpty()) }
    var command by remember(initial) { mutableStateOf(initial?.command.orEmpty()) }
    var autoExecute by remember(initial) { mutableStateOf(initial?.autoExecute ?: true) }
    var category by remember(initial, defaultCategory) {
        mutableStateOf(initial?.category ?: defaultCategory)
    }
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
                text = if (initial == null) com.deck.terminal.data.tr("Новая команда", "New command") else com.deck.terminal.data.tr("Редактировать команду", "Edit command"),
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
                placeholder = { Text(com.deck.terminal.data.tr("Название (например, Сборка APK)", "Title (e.g. Build APK)"), fontSize = 13.sp) },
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
                placeholder = { Text(com.deck.terminal.data.tr("Команда (например, git status)", "Command (e.g. git status)"), fontSize = 13.sp) },
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                ),
                shape = RoundedCornerShape(8.dp),
                colors = fieldColors
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CommandCategories.editable.forEach { item ->
                    val isSelected = item == category
                    val chipShape = RoundedCornerShape(6.dp)
                    Box(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(if (isSelected) DeckColors.Accent else DeckColors.SurfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) DeckColors.Accent else DeckColors.Border,
                                shape = chipShape
                            )
                            .clickable { category = item }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = CommandCategories.displayLabel(item),
                            color = if (isSelected) DeckColors.OnAccent else DeckColors.Muted,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = com.deck.terminal.data.tr("Выполнять сразу (Enter)", "Run immediately (Enter)"),
                        color = DeckColors.Foreground,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (autoExecute) com.deck.terminal.data.tr("Запустится сразу после нажатия", "Runs immediately when tapped") else com.deck.terminal.data.tr("Только вставит текст в строку", "Only inserts text into prompt"),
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
                        text = com.deck.terminal.data.tr("Отмена", "Cancel"),
                        color = DeckColors.Muted,
                        fontSize = 13.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (canSave) {
                            onSave(title.trim(), command, autoExecute, category)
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
                        text = com.deck.terminal.data.tr("Сохранить", "Save"),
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
                text = com.deck.terminal.data.tr("Удалить команду?", "Delete command?"),
                color = DeckColors.Foreground,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
            Text(
                text = com.deck.terminal.data.tr("«${macro.displayTitle()}» будет удалена из списка.", "${macro.displayTitle()} will be removed."),
                color = DeckColors.Muted,
                fontSize = 13.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(com.deck.terminal.data.tr("Отмена", "Cancel"), color = DeckColors.Muted, fontSize = 13.sp)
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
                    Text(com.deck.terminal.data.tr("Удалить", "Delete"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

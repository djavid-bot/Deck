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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.deck.terminal.data.SshProfile
import com.deck.terminal.ui.theme.DeckColors
import java.util.UUID

@Composable
internal fun SshProfileDialog(
    initial: SshProfile?,
    availableKeys: List<String>,
    onDismiss: () -> Unit,
    onSave: (SshProfile) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var host by remember(initial) { mutableStateOf(initial?.host.orEmpty()) }
    var user by remember(initial) { mutableStateOf(initial?.user ?: "root") }
    var portText by remember(initial) { mutableStateOf((initial?.port ?: 22).toString()) }
    var keyPath by remember(initial) { mutableStateOf(initial?.keyPath.orEmpty()) }
    var extraArgs by remember(initial) { mutableStateOf(initial?.extraArgs.orEmpty()) }

    val parsedPort = portText.trim().toIntOrNull()
    val isPortValid = parsedPort != null && parsedPort in 1..65535
    val canSave = host.trim().isNotEmpty() && isPortValid

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DeckColors.Surface)
                .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(12.dp))
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial == null) com.deck.terminal.data.tr("Новый SSH-сервер", "New SSH server") else com.deck.terminal.data.tr("Редактировать сервер", "Edit server"),
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )

            SshDialogInput(
                label = com.deck.terminal.data.tr("Название", "Name"),
                value = name,
                placeholder = com.deck.terminal.data.tr("Например: Мой VPS (необязательно)", "e.g. My VPS (optional)"),
                onValueChange = { name = it }
            )

            SshDialogInput(
                label = com.deck.terminal.data.tr("Хост или IP *", "Host or IP *"),
                value = host,
                placeholder = com.deck.terminal.data.tr("192.168.1.10 или server.com", "192.168.1.10 or server.com"),
                onValueChange = { host = it }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SshDialogInput(
                        label = com.deck.terminal.data.tr("Пользователь", "Username"),
                        value = user,
                        placeholder = "root",
                        onValueChange = { user = it }
                    )
                }
                Box(modifier = Modifier.width(88.dp)) {
                    SshDialogInput(
                        label = com.deck.terminal.data.tr("Порт", "Port"),
                        value = portText,
                        placeholder = "22",
                        keyboardType = KeyboardType.Number,
                        onValueChange = { input ->
                            portText = input.filter { it.isDigit() }.take(5)
                        }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SshDialogInput(
                    label = com.deck.terminal.data.tr("SSH-ключ (необязательно)", "SSH key (optional)"),
                    value = keyPath,
                    placeholder = "~/.ssh/id_ed25519",
                    onValueChange = { keyPath = it }
                )
                if (availableKeys.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableKeys.forEach { candidate ->
                            val selected = keyPath.trim() == candidate
                            val shape = RoundedCornerShape(6.dp)
                            Box(
                                modifier = Modifier
                                    .clip(shape)
                                    .background(if (selected) DeckColors.Accent else DeckColors.SurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (selected) DeckColors.Accent else DeckColors.Border,
                                        shape
                                    )
                                    .clickable { keyPath = if (selected) "" else candidate }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = candidate.substringAfterLast('/'),
                                    color = if (selected) DeckColors.OnAccent else DeckColors.Muted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            SshDialogInput(
                label = com.deck.terminal.data.tr("Доп. аргументы (необязательно)", "Extra args (optional)"),
                value = extraArgs,
                placeholder = "-L 8080:localhost:80",
                onValueChange = { extraArgs = it }
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                SshDialogButton(
                    label = com.deck.terminal.data.tr("Отмена", "Cancel"),
                    primary = false,
                    enabled = true,
                    onClick = onDismiss
                )
                Spacer(modifier = Modifier.width(8.dp))
                SshDialogButton(
                    label = com.deck.terminal.data.tr("Сохранить", "Save"),
                    primary = true,
                    enabled = canSave,
                    onClick = {
                        val trimmedHost = host.trim()
                        val safeName = name.trim().ifEmpty { trimmedHost }
                        onSave(
                            SshProfile(
                                id = initial?.id ?: UUID.randomUUID().toString(),
                                name = safeName,
                                host = trimmedHost,
                                user = user.trim(),
                                port = parsedPort ?: 22,
                                keyPath = keyPath.trim(),
                                extraArgs = extraArgs.trim()
                            )
                        )
                    }
                )
            }
        }
    }
}

@Composable
internal fun DeleteSshProfileDialog(
    profile: SshProfile,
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = com.deck.terminal.data.tr("Удалить сервер?", "Delete server?"),
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
            Text(
                text = com.deck.terminal.data.tr("${profile.name} (${profile.host}) будет удалён из списка сохранённых подключений.", "${profile.name} (${profile.host}) will be removed from saved connections."),
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                SshDialogButton(
                    label = com.deck.terminal.data.tr("Отмена", "Cancel"),
                    primary = false,
                    enabled = true,
                    onClick = onDismiss
                )
                Spacer(modifier = Modifier.width(8.dp))
                SshDialogButton(
                    label = com.deck.terminal.data.tr("Удалить", "Delete"),
                    primary = true,
                    enabled = true,
                    danger = true,
                    onClick = onConfirm
                )
            }
        }
    }
}

@Composable
private fun SshDialogInput(
    label: String,
    value: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onValueChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            color = DeckColors.Muted,
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.sp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(DeckColors.Background)
                .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 9.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                ),
                cursorBrush = SolidColor(DeckColors.Accent),
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = DeckColors.Muted.copy(alpha = 0.6f),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                    inner()
                }
            )
        }
    }
}

@Composable
private fun SshDialogButton(
    label: String,
    primary: Boolean,
    enabled: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    val bg = when {
        danger -> DeckColors.Error
        primary && enabled -> DeckColors.Accent
        else -> DeckColors.SurfaceElevated
    }
    val fg = when {
        danger -> DeckColors.Foreground
        primary && enabled -> DeckColors.OnAccent
        else -> DeckColors.Muted
    }
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, if (primary && enabled && !danger) DeckColors.Accent else DeckColors.Border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

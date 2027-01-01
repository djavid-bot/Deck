package com.deck.terminal.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.data.AppLanguages
import com.deck.terminal.data.CursorStyles
import com.deck.terminal.data.DeckI18n
import com.deck.terminal.data.DeckSettings
import com.deck.terminal.data.defaultBackupFileName
import com.deck.terminal.data.exportDeckBackup
import com.deck.terminal.data.importDeckBackup
import com.deck.terminal.data.tr
import com.deck.terminal.ui.theme.DeckColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    settings: DeckSettings,
    onUpdate: (DeckSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var backupIsError by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) { exportDeckBackup(context, uri) }
            res.onSuccess { stats ->
                backupIsError = false
                backupStatus = tr(
                    "Бэкап сохранён · команд: ${stats.commandsCount}, SSH:${stats.sshCount}",
                    "Backup saved · commands: ${stats.commandsCount}, SSH:${stats.sshCount}"
                )
            }.onFailure { err ->
                backupIsError = true
                backupStatus = tr(
                    "Ошибка экспорта: ${err.message ?: "нет доступа"}",
                    "Export error: ${err.message ?: "access denied"}"
                )
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) { importDeckBackup(context, uri) }
            res.onSuccess { restored ->
                onUpdate(restored.settings)
                backupIsError = false
                backupStatus = tr(
                    "Восстановлено · команд: ${restored.commandsCount}, SSH:${restored.sshCount}",
                    "Restored · commands: ${restored.commandsCount}, SSH:${restored.sshCount}"
                )
            }.onFailure { err ->
                backupIsError = true
                backupStatus = tr(
                    "Ошибка импорта: ${err.message ?: "неверный файл"}",
                    "Import error: ${err.message ?: "invalid file"}"
                )
            }
        }
    }

    val languageOptions = listOf(
        AppLanguages.AUTO to tr("Авто", "Auto"),
        AppLanguages.RU to "Русский",
        AppLanguages.EN to "English"
    )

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
                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                    .padding(start = 12.dp)
            ) {
                Text(
                    text = tr("Настройки", "Settings"),
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    maxLines = 1
                )
                Text(
                    text = tr("Терминал и управление", "Terminal and controls"),
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TerminalPreviewCard(settings = settings)

            SettingsCard(
                title = tr("Язык интерфейса", "App language"),
                subtitle = tr(
                    "По умолчанию подстраивается под язык телефона (RU / EN)",
                    "Follows system language by default (RU / EN)"
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    languageOptions.forEach { (langCode, label) ->
                        val selected = settings.language == langCode
                        val shape = RoundedCornerShape(7.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(if (selected) DeckColors.Accent else DeckColors.SurfaceElevated)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) DeckColors.Accent else DeckColors.Border,
                                    shape = shape
                                )
                                .clickable {
                                    DeckI18n.applyMode(langCode)
                                    onUpdate(settings.copy(language = langCode))
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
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
                }
            }

            SettingsCard(
                title = tr("Размер шрифта", "Font size"),
                subtitle = tr(
                    "Также меняется щипком двумя пальцами в терминале",
                    "Can also be pinched with two fingers in the terminal"
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StepButton(
                        label = "−",
                        enabled = settings.fontSizeSp > DeckSettings.MIN_FONT_SP,
                        onClick = { onUpdate(settings.copy(fontSizeSp = settings.fontSizeSp - 1)) }
                    )

                    Text(
                        text = "${settings.fontSizeSp} sp",
                        color = DeckColors.Foreground,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )

                    StepButton(
                        label = "+",
                        enabled = settings.fontSizeSp < DeckSettings.MAX_FONT_SP,
                        onClick = { onUpdate(settings.copy(fontSizeSp = settings.fontSizeSp + 1)) }
                    )
                }
            }

            SettingsCard(
                title = tr("Стиль курсора", "Cursor style"),
                subtitle = tr(
                    "Применяется сразу ко всем открытым сессиям",
                    "Applied immediately to all open sessions"
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CursorStyles.all.forEach { (styleCode, label) ->
                        val selected = settings.cursorStyle == styleCode
                        val shape = RoundedCornerShape(7.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(if (selected) DeckColors.Accent else DeckColors.SurfaceElevated)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) DeckColors.Accent else DeckColors.Border,
                                    shape = shape
                                )
                                .clickable { onUpdate(settings.copy(cursorStyle = styleCode)) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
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
                }
            }

            SettingsToggleCard(
                title = tr("Плавный ввод", "Smooth typing"),
                subtitle = tr(
                    "Скользящий курсор и мягкая печать/удаление букв",
                    "Gliding cursor with soft character typing and deletion"
                ),
                checked = settings.smoothInput,
                onCheckedChange = { onUpdate(settings.copy(smoothInput = it)) }
            )

            SettingsToggleCard(
                title = tr("Виброотклик клавиш", "Extra keys haptics"),
                subtitle = tr(
                    "Лёгкая отдача при нажатии ESC, TAB, CTRL и стрелок",
                    "Subtle vibration when tapping ESC, TAB, CTRL and arrows"
                ),
                checked = settings.hapticExtraKeys,
                onCheckedChange = { onUpdate(settings.copy(hapticExtraKeys = it)) }
            )

            SettingsToggleCard(
                title = tr("Не гасить экран", "Keep screen on"),
                subtitle = tr(
                    "Экран остаётся включённым, пока открыт терминал",
                    "Prevents display sleep while the terminal is open"
                ),
                checked = settings.keepScreenOn,
                onCheckedChange = { onUpdate(settings.copy(keepScreenOn = it)) }
            )

            SettingsCard(
                title = tr("Резервная копия", "Backup"),
                subtitle = tr(
                    "Настройки, библиотека команд и SSH-профили в одном JSON",
                    "Settings, command macros and SSH profiles in one JSON file"
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val btnShape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(btnShape)
                            .background(DeckColors.Accent)
                            .clickable { exportLauncher.launch(defaultBackupFileName()) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tr("Экспорт JSON", "Export JSON"),
                            color = DeckColors.OnAccent,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(btnShape)
                            .background(DeckColors.SurfaceElevated)
                            .border(1.dp, DeckColors.BorderStrong, btnShape)
                            .clickable {
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tr("Восстановить", "Restore"),
                            color = DeckColors.Foreground,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }

                if (!backupStatus.isNullOrBlank()) {
                    Text(
                        text = backupStatus.orEmpty(),
                        color = if (backupIsError) DeckColors.Error else DeckColors.Foreground,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val resetShape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(resetShape)
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, resetShape)
                    .clickable {
                        DeckI18n.applyMode(AppLanguages.AUTO)
                        onUpdate(DeckSettings())
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tr("Сбросить по умолчанию", "Reset to defaults"),
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun TerminalPreviewCard(settings: DeckSettings) {
    val cursorGlyph = when (settings.cursorStyle) {
        CursorStyles.UNDERLINE -> "_"
        CursorStyles.BAR -> "│"
        else -> "█"
    }
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Background)
            .border(1.dp, DeckColors.BorderStrong, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = tr("ПРЕДПРОСМОТР", "PREVIEW"),
            color = DeckColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "~/Deck \$ git status$cursorGlyph",
            color = DeckColors.Foreground,
            fontFamily = FontFamily.Monospace,
            fontSize = settings.fontSizeSp.sp,
            lineHeight = (settings.fontSizeSp + 6).sp
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp
            )
            Text(
                text = subtitle,
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.sp
            )
        }
        content()
    }
}

@Composable
private fun SettingsToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .clickable { onCheckedChange(!checked) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp
            )
            Text(
                text = subtitle,
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = DeckColors.OnAccent,
                checkedTrackColor = DeckColors.Accent,
                uncheckedThumbColor = DeckColors.Muted,
                uncheckedTrackColor = DeckColors.SurfaceElevated,
                uncheckedBorderColor = DeckColors.BorderStrong
            )
        )
    }
}

@Composable
private fun StepButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .width(48.dp)
            .height(36.dp)
            .clip(shape)
            .background(DeckColors.SurfaceElevated)
            .border(1.dp, DeckColors.BorderStrong, shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) DeckColors.Foreground else DeckColors.Muted.copy(alpha = 0.4f),
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )
    }
}

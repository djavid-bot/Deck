package com.deck.terminal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.data.AiChatMessage
import com.deck.terminal.data.AiConfig
import com.deck.terminal.data.AiConfigRepository
import com.deck.terminal.data.AiProvider
import com.deck.terminal.data.extractShellCommands
import com.deck.terminal.data.sendAiPrompt
import com.deck.terminal.ui.theme.DeckColors
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val QUICK_PROMPTS = listOf(
    "Найти 10 самых тяжёлых файлов",
    "Показать занятые сетевые порты",
    "Упаковать текущую папку в tar.gz",
    "Очистить кэш apt и проверить диск"
)

@Composable
fun AiAssistantScreen(
    session: TerminalSession?,
    onRunCommand: (command: String, autoExecute: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember(context) { AiConfigRepository(context.applicationContext) }

    var config by remember { mutableStateOf(repo.load()) }
    var showConfig by remember { mutableStateOf(config.provider.requiresKey && config.apiKey.isBlank()) }
    var showKeyText by remember { mutableStateOf(false) }

    var promptInput by remember { mutableStateOf("") }
    var attachTerminalContext by remember { mutableStateOf(false) }
    var messages by remember { mutableStateOf<List<AiChatMessage>>(emptyList()) }
    var isThinking by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun saveConfig(updated: AiConfig) {
        config = updated
        repo.save(updated)
    }

    fun readRecentTerminalTail(maxLines: Int): String {
        val raw = runCatching { session?.emulator?.screen?.transcriptText.orEmpty() }.getOrDefault("")
        val lines = raw.lineSequence().map { it.trimEnd() }.filter { it.isNotBlank() }.toList()
        return lines.takeLast(maxLines).joinToString("\n")
    }

    fun submitQuestion(displayText: String, payloadText: String) {
        val cleanDisplay = displayText.trim()
        if (cleanDisplay.isEmpty() || isThinking) return
        showConfig = false
        statusBanner = null
        val snapshotHistory = messages
        messages = messages + AiChatMessage(isUser = true, text = cleanDisplay)
        isThinking = true

        scope.launch {
            val res = withContext(Dispatchers.IO) {
                sendAiPrompt(config = config, history = snapshotHistory, userPrompt = payloadText)
            }
            isThinking = false
            res.onSuccess { reply ->
                val cmds = extractShellCommands(reply)
                messages = messages + AiChatMessage(isUser = false, text = reply, commands = cmds)
            }.onFailure { err ->
                messages = messages + AiChatMessage(
                    isUser = false,
                    text = err.message ?: "Не удалось получить ответ от AI",
                    isError = true
                )
            }
        }
    }

    fun analyzeTerminalError() {
        if (isThinking) return
        showConfig = false
        scope.launch {
            val tail = withContext(Dispatchers.IO) { readRecentTerminalTail(50) }
            if (tail.isBlank()) {
                statusBanner = "Вывод терминала пуст — сначала выполни команду"
                return@launch
            }
            val payload = "Разбери последний вывод терминала, найди ошибку (если есть) и предложи точную команду для исправления:\n\n```text\n$tail\n```"
            submitQuestion("⚡ Разобрать последний вывод терминала", payload)
        }
    }

    fun copyText(text: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText("Deck AI Command", text))
        statusBanner = "Команда скопирована"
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
                    text = "AI-ассистент",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1
                )
                Text(
                    text = "${config.provider.label} ·${config.model}",
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (messages.isNotEmpty() && !showConfig) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(DeckColors.SurfaceElevated)
                        .border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp))
                        .clickable { messages = emptyList() }
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "Очист.",
                        color = DeckColors.Muted,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            val cfgShape = RoundedCornerShape(7.dp)
            Box(
                modifier = Modifier
                    .clip(cfgShape)
                    .background(if (showConfig) DeckColors.Accent else DeckColors.SurfaceElevated)
                    .border(1.dp, if (showConfig) DeckColors.Accent else DeckColors.BorderStrong, cfgShape)
                    .clickable { showConfig = !showConfig }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "⚙ API",
                    color = if (showConfig) DeckColors.OnAccent else DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }

        if (!showConfig) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val dbgShape = RoundedCornerShape(7.dp)
                Box(
                    modifier = Modifier
                        .clip(dbgShape)
                        .background(DeckColors.Accent)
                        .clickable(enabled = !isThinking, onClick = ::analyzeTerminalError)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "⚡ Разобрать ошибку",
                        color = DeckColors.OnAccent,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }

                QuickPathChip(
                    label = if (attachTerminalContext) "Контекст терминала: вкл" else "+ Контекст терминала",
                    selected = attachTerminalContext,
                    onClick = { attachTerminalContext = !attachTerminalContext }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )

        if (!statusBanner.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DeckColors.SurfaceElevated)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusBanner.orEmpty(),
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "×",
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .clickable { statusBanner = null }
                        .padding(horizontal = 6.dp)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(DeckColors.Border)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                showConfig -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp)
                    ) {
                        AiConfigCard(
                            config = config,
                            showKeyText = showKeyText,
                            onToggleShowKey = { showKeyText = !showKeyText },
                            onChange = ::saveConfig,
                            onDone = { showConfig = false }
                        )
                    }
                }

                messages.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Спроси задачу — получи готовую команду",
                            color = DeckColors.Foreground,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Или нажми «⚡ Разобрать ошибку», чтобы починить последний вывод",
                            color = DeckColors.Muted,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        QUICK_PROMPTS.forEach { sample ->
                            val shape = RoundedCornerShape(9.dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(DeckColors.Surface)
                                    .border(1.dp, DeckColors.Border, shape)
                                    .clickable(enabled = !isThinking) { submitQuestion(sample, sample) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = sample,
                                    color = DeckColors.Foreground,
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(DeckColors.Background),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            AiMessageCard(
                                message = msg,
                                onRun = { cmd -> onRunCommand(cmd, true) },
                                onInsert = { cmd -> onRunCommand(cmd, false) },
                                onCopy = ::copyText
                            )
                        }
                        if (isThinking) {
                            item(key = "thinking") {
                                Text(
                                    text = "Думаю...",
                                    color = DeckColors.Muted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DeckColors.Surface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeckColors.Background)
                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    maxLines = 4,
                    enabled = !isThinking,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused && showConfig) {
                                showConfig = false
                            }
                        },
                    textStyle = TextStyle(
                        color = DeckColors.Foreground,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 13.sp
                    ),
                    cursorBrush = SolidColor(DeckColors.Accent),
                    decorationBox = { inner ->
                        if (promptInput.isEmpty()) {
                            Text(
                                text = "Опиши задачу для терминала...",
                                color = DeckColors.Muted,
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                )
            }

            val canSend = !isThinking && promptInput.isNotBlank()
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (canSend) DeckColors.Accent else DeckColors.SurfaceElevated)
                    .clickable(enabled = canSend) {
                        val rawQuestion = promptInput.trim()
                        promptInput = ""
                        if (attachTerminalContext) {
                            scope.launch {
                                val tail = withContext(Dispatchers.IO) { readRecentTerminalTail(35) }
                                val full = if (tail.isNotBlank()) {
                                    "$rawQuestion\n\nТекущий вывод терминала:\n```text\n$tail\n```"
                                } else {
                                    rawQuestion
                                }
                                submitQuestion(rawQuestion, full)
                            }
                        } else {
                            submitQuestion(rawQuestion, rawQuestion)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "→",
                    color = if (canSend) DeckColors.OnAccent else DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun AiConfigCard(
    config: AiConfig,
    showKeyText: Boolean,
    onToggleShowKey: () -> Unit,
    onChange: (AiConfig) -> Unit,
    onDone: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.BorderStrong, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AiProvider.entries.forEach { p ->
                QuickPathChip(
                    label = p.label,
                    selected = config.provider == p,
                    onClick = {
                        onChange(
                            config.copy(
                                providerId = p.id,
                                model = p.defaultModel,
                                baseUrl = p.defaultBaseUrl
                            )
                        )
                    }
                )
            }
        }

        AiCompactInput(
            label = if (config.provider.requiresKey) "API Key (${config.provider.label})" else "API Key (необязательно для Ollama)",
            value = config.apiKey,
            onValueChange = { onChange(config.copy(apiKey = it)) },
            secret = !showKeyText,
            trailingLabel = if (showKeyText) "Скрыть" else "Показ.",
            onTrailingClick = onToggleShowKey
        )

        AiCompactInput(
            label = "Модель",
            value = config.model,
            onValueChange = { onChange(config.copy(model = it)) }
        )

        AiCompactInput(
            label = "Base URL",
            value = config.baseUrl,
            onValueChange = { onChange(config.copy(baseUrl = it)) }
        )

        Box(
            modifier = Modifier
                .align(Alignment.End)
                .clip(RoundedCornerShape(7.dp))
                .background(DeckColors.Accent)
                .clickable(onClick = onDone)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Готово",
                color = DeckColors.OnAccent,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun AiCompactInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    secret: Boolean = false,
    trailingLabel: String? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            color = DeckColors.Muted,
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.sp
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(DeckColors.Background)
                .border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp))
                .padding(horizontal = 9.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                ),
                cursorBrush = SolidColor(DeckColors.Accent)
            )
            if (trailingLabel != null && onTrailingClick != null) {
                Text(
                    text = trailingLabel,
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clickable(onClick = onTrailingClick)
                        .padding(start = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun AiMessageCard(
    message: AiChatMessage,
    onRun: (String) -> Unit,
    onInsert: (String) -> Unit,
    onCopy: (String) -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val bg = if (message.isUser) DeckColors.SurfaceElevated else DeckColors.Surface
    val border = if (message.isError) DeckColors.Error else DeckColors.Border

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (message.isUser) "ВЫ" else if (message.isError) "ОШИБКА" else "AI",
            color = if (message.isError) DeckColors.Error else DeckColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp
        )

        Text(
            text = message.text,
            color = if (message.isError) DeckColors.Error else DeckColors.Foreground,
            fontFamily = FontFamily.SansSerif,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        message.commands.forEach { cmd ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeckColors.Background)
                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = cmd,
                    color = DeckColors.Accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(DeckColors.Accent)
                            .clickable { onRun(cmd) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "▶ Выполнить",
                            color = DeckColors.OnAccent,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(DeckColors.SurfaceElevated)
                            .border(1.dp, DeckColors.Border, RoundedCornerShape(6.dp))
                            .clickable { onInsert(cmd) }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Вставить",
                            color = DeckColors.Foreground,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(DeckColors.SurfaceElevated)
                            .border(1.dp, DeckColors.Border, RoundedCornerShape(6.dp))
                            .clickable { onCopy(cmd) }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Коп.",
                            color = DeckColors.Muted,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

        if (!showConfig) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(DeckColors.Accent)
                        .clickable(enabled = !isThinking, onClick = ::analyzeTerminalError)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(text = tr("⚡ Разобрать ошибку", "⚡ Debug error"), color = DeckColors.OnAccent, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
                }

                QuickPathChip(
                    label = if (attachTerminalContext) tr("Контекст терминала: вкл", "Terminal context: on") else tr("+ Контекст терминала", "+ Terminal context"),
                    selected = attachTerminalContext,
                    onClick = { attachTerminalContext = !attachTerminalContext }
                )
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeckColors.Border))

        if (!statusBanner.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth().background(DeckColors.SurfaceElevated).padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = statusBanner.orEmpty(), color = DeckColors.Foreground, fontFamily = FontFamily.SansSerif, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(text = "×", color = DeckColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 16.sp, modifier = Modifier.clickable { statusBanner = null }.padding(horizontal = 6.dp))
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeckColors.Border))
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                showConfig -> {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                        AiConfigCard(
                            config = config,
                            showKeyText = showKeyText,
                            onToggleShowKey = { showKeyText = !showKeyText },
                            onChange = ::saveConfig,
                            onDone = { showConfig = false }
                        )
                    }
                }

                messages.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = tr("Спроси задачу — получи готовую команду", "Describe a task — get a ready shell command"), color = DeckColors.Foreground, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        Text(text = tr("Или нажми «⚡ Разобрать ошибку», чтобы починить последний вывод", "Or tap \"⚡ Debug error\" to fix the latest output"), color = DeckColors.Muted, fontFamily = FontFamily.SansSerif, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        quickPrompts().forEach { sample ->
                            val shape = RoundedCornerShape(9.dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(DeckColors.Surface)
                                    .border(1.dp, DeckColors.Border, shape)
                                    .clickable(enabled = !isThinking) { submitQuestion(sample, sample) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(text = sample, color = DeckColors.Foreground, fontFamily = FontFamily.SansSerif, fontSize = 12.sp)
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().background(DeckColors.Background),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            AiMessageCard(
                                message = msg,
                                onRun = { cmd -> onRunCommand(cmd, true) },
                                onInsert = { cmd -> onRunCommand(cmd, false) },
                                onCopy = ::copyText
                            )
                        }
                        if (isThinking) {
                            item(key = "thinking") {
                                Text(text = tr("Думаю...", "Thinking..."), color = DeckColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeckColors.Border))

        Row(
            modifier = Modifier.fillMaxWidth().background(DeckColors.Surface).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeckColors.Background)
                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    maxLines = 4,
                    enabled = !isThinking,
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused && showConfig) showConfig = false },
                    textStyle = TextStyle(color = DeckColors.Foreground, fontFamily = FontFamily.SansSerif, fontSize = 13.sp),
                    cursorBrush = SolidColor(DeckColors.Accent),
                    decorationBox = { inner ->
                        if (promptInput.isEmpty()) {
                            Text(text = tr("Опиши задачу для терминала...", "Describe a terminal task..."), color = DeckColors.Muted, fontFamily = FontFamily.SansSerif, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                )
            }

            val canSend = !isThinking && promptInput.isNotBlank()
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (canSend) DeckColors.Accent else DeckColors.SurfaceElevated)
                    .clickable(enabled = canSend) {
                        val rawQuestion = promptInput.trim()
                        promptInput = ""
                        if (attachTerminalContext) {
                            scope.launch {
                                val tail = withContext(Dispatchers.IO) { readRecentTerminalTail(35) }
                                val full = if (tail.isNotBlank()) {
                                    "$rawQuestion\n\n${tr("Текущий вывод терминала:", "Current terminal output:")}\n```text\n$tail\n```"
                                } else {
                                    rawQuestion
                                }
                                submitQuestion(rawQuestion, full)
                            }
                        } else {
                            submitQuestion(rawQuestion, rawQuestion)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "→", color = if (canSend) DeckColors.OnAccent else DeckColors.Muted, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun AiConfigCard(
    config: AiConfig,
    showKeyText: Boolean,
    onToggleShowKey: () -> Unit,
    onChange: (AiConfig) -> Unit,
    onDone: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(shape).background(DeckColors.Surface).border(1.dp, DeckColors.BorderStrong, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AiProvider.entries.forEach { p ->
                QuickPathChip(
                    label = p.label,
                    selected = config.provider == p,
                    onClick = { onChange(config.copy(providerId = p.id, model = p.defaultModel, baseUrl = p.defaultBaseUrl)) }
                )
            }
        }

        AiCompactInput(
            label = if (config.provider.requiresKey) "API Key (${config.provider.label})" else tr("API Key (необязательно для Ollama)", "API Key (optional for Ollama)"),
            value = config.apiKey,
            onValueChange = { onChange(config.copy(apiKey = it)) },
            secret = !showKeyText,
            trailingLabel = if (showKeyText) tr("Скрыть", "Hide") else tr("Показ.", "Show"),
            onTrailingClick = onToggleShowKey
        )

        AiCompactInput(label = tr("Модель", "Model"), value = config.model, onValueChange = { onChange(config.copy(model = it)) })
        AiCompactInput(label = "Base URL", value = config.baseUrl, onValueChange = { onChange(config.copy(baseUrl = it)) })

        Box(
            modifier = Modifier
                .align(Alignment.End)
                .clip(RoundedCornerShape(7.dp))
                .background(DeckColors.Accent)
                .clickable(onClick = onDone)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(text = tr("Готово", "Done"), color = DeckColors.OnAccent, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        }
    }
}

@Composable
private fun AiCompactInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    secret: Boolean = false,
    trailingLabel: String? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(text = label, color = DeckColors.Muted, fontFamily = FontFamily.SansSerif, fontSize = 11.sp)
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(DeckColors.Background).border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp)).padding(horizontal = 9.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(color = DeckColors.Foreground, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                cursorBrush = SolidColor(DeckColors.Accent)
            )
            if (trailingLabel != null && onTrailingClick != null) {
                Text(text = trailingLabel, color = DeckColors.Muted, fontFamily = FontFamily.SansSerif, fontSize = 11.sp, modifier = Modifier.clickable(onClick = onTrailingClick).padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun AiMessageCard(
    message: AiChatMessage,
    onRun: (String) -> Unit,
    onInsert: (String) -> Unit,
    onCopy: (String) -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val bg = if (message.isUser) DeckColors.SurfaceElevated else DeckColors.Surface
    val border = if (message.isError) DeckColors.Error else DeckColors.Border

    Column(
        modifier = Modifier.fillMaxWidth().clip(shape).background(bg).border(1.dp, border, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (message.isUser) tr("ВЫ", "YOU") else if (message.isError) tr("ОШИБКА", "ERROR") else "AI",
            color = if (message.isError) DeckColors.Error else DeckColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp
        )

        Text(
            text = message.text,
            color = if (message.isError) DeckColors.Error else DeckColors.Foreground,
            fontFamily = FontFamily.SansSerif,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        message.commands.forEach { cmd ->
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(DeckColors.Background).border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(8.dp)).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = cmd, color = DeckColors.Accent, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(DeckColors.Accent).clickable { onRun(cmd) }.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(text = tr("▶ Выполнить", "▶ Run"), color = DeckColors.OnAccent, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                    }
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(DeckColors.SurfaceElevated).border(1.dp, DeckColors.Border, RoundedCornerShape(6.dp)).clickable { onInsert(cmd) }.padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(text = tr("Вставить", "Insert"), color = DeckColors.Foreground, fontFamily = FontFamily.SansSerif, fontSize = 11.sp)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(DeckColors.SurfaceElevated).border(1.dp, DeckColors.Border, RoundedCornerShape(6.dp)).clickable { onCopy(cmd) }.padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(text = tr("Коп.", "Copy"), color = DeckColors.Muted, fontFamily = FontFamily.SansSerif, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

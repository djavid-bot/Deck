package com.deck.terminal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.data.DeckProcessInfo
import com.deck.terminal.data.SystemSnapshot
import com.deck.terminal.data.collectSystemSnapshot
import com.deck.terminal.data.formatStorageGb
import com.deck.terminal.data.formatUptimeShort
import com.deck.terminal.data.killProcessByPid
import com.deck.terminal.data.tr
import com.deck.terminal.ui.theme.DeckColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun SystemMonitorScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var refreshTick by remember { mutableIntStateOf(0) }
    var snapshot by remember { mutableStateOf<SystemSnapshot?>(null) }
    var procQuery by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refreshTick) {
        snapshot = withContext(Dispatchers.IO) { collectSystemSnapshot(context) }
    }

    val filteredProcs = remember(snapshot, procQuery) {
        val list = snapshot?.processes.orEmpty()
        val q = procQuery.trim()
        if (q.isEmpty()) list else list.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.commandLine.contains(q, ignoreCase = true) ||
                it.pid.toString().contains(q)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeckColors.Background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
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
                Text(text = "←", color = DeckColors.Foreground, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, softWrap = false)
            }

            Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(text = tr("Монитор системы (SYS)", "System Monitor (SYS)"), color = DeckColors.Foreground, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                val meta = snapshot?.let {
                    tr(
                        "${it.androidVersion} · ${it.abi} · ${it.cpuCores} ядер · аптайм ${formatUptimeShort(it.uptimeMs)}",
                        "${it.androidVersion} · ${it.abi} · ${it.cpuCores} cores · uptime ${formatUptimeShort(it.uptimeMs)}"
                    )
                } ?: tr("Сбор метрик...", "Collecting metrics...")
                Text(text = meta, color = DeckColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp))
                    .clickable { statusBanner = null; refreshTick++ }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Text(text = "↻", color = DeckColors.Foreground, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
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

        val data = snapshot
        if (data == null) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(text = tr("Загрузка данных...", "Loading data..."), color = DeckColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "ram") {
                    val ratio = (data.ramUsedBytes.toFloat() / data.ramTotalBytes.toFloat()).coerceIn(0f, 1f)
                    MetricBarCard(
                        title = tr("Оперативная память (RAM)", "Memory (RAM)"),
                        valueText = "${formatStorageGb(data.ramUsedBytes)} / ${formatStorageGb(data.ramTotalBytes)}",
                        percent = (ratio * 100).toInt(),
                        progress = ratio
                    )
                }

                item(key = "storage") {
                    val ratio = (data.internalUsedBytes.toFloat() / data.internalTotalBytes.toFloat()).coerceIn(0f, 1f)
                    val free = (data.internalTotalBytes - data.internalUsedBytes).coerceAtLeast(0L)
                    MetricBarCard(
                        title = tr("Внутреннее хранилище", "Internal storage"),
                        valueText = tr(
                            "Свободно ${formatStorageGb(free)} из ${formatStorageGb(data.internalTotalBytes)}",
                            "${formatStorageGb(free)} free of ${formatStorageGb(data.internalTotalBytes)}"
                        ),
                        percent = (ratio * 100).toInt(),
                        progress = ratio
                    )
                }

                item(key = "network") {
                    val shape = RoundedCornerShape(10.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(DeckColors.Surface)
                            .border(1.dp, DeckColors.Border, shape)
                            .clickable {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cb?.setPrimaryClip(ClipData.newPlainText("Deck IP", data.localIp))
                                statusBanner = tr("IP скопирован: ${data.localIp}", "IP copied: ${data.localIp}")
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = tr("Локальный IP (Wi-Fi / LAN)", "Local IP (Wi-Fi / LAN)"), color = DeckColors.Muted, fontFamily = FontFamily.SansSerif, fontSize = 11.sp)
                            Text(text = data.localIp, color = DeckColors.Foreground, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Text(text = tr("Копировать", "Copy"), color = DeckColors.Muted, fontFamily = FontFamily.SansSerif, fontSize = 11.sp)
                    }
                }

                item(key = "proc_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tr("ПРОЦЕССЫ DECK (${filteredProcs.size})", "DECK PROCESSES (${filteredProcs.size})"),
                            color = DeckColors.Muted,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(DeckColors.Surface)
                                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(7.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                BasicTextField(
                                    value = procQuery,
                                    onValueChange = { procQuery = it },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    textStyle = TextStyle(color = DeckColors.Foreground, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                                    cursorBrush = SolidColor(DeckColors.Accent),
                                    decorationBox = { inner ->
                                        if (procQuery.isEmpty()) {
                                            Text(
                                                text = tr("Фильтр по PID или имени процесса...", "Filter by PID or process name..."),
                                                color = DeckColors.Muted,
                                                fontFamily = FontFamily.SansSerif,
                                                fontSize = 12.sp,
                                                maxLines = 1
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }
                            if (procQuery.isNotEmpty()) ToolbarIconButton(text = "×", enabled = true, onClick = { procQuery = "" })
                        }
                    }
                }

                items(filteredProcs, key = { it.pid }) { proc ->
                    ProcessRowCard(
                        proc = proc,
                        onKill = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { killProcessByPid(proc.pid) }
                                res.onSuccess {
                                    statusBanner = tr("Завершён процесс ${proc.name} (PID ${proc.pid})", "Killed ${proc.name} (PID ${proc.pid})")
                                    refreshTick++

cat << 'EOF' > ~/Deck/app/src/main/java/com/deck/terminal/ui/AiAssistantScreen.kt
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
import com.deck.terminal.data.DeckI18n
import com.deck.terminal.data.extractShellCommands
import com.deck.terminal.data.sendAiPrompt
import com.deck.terminal.data.tr
import com.deck.terminal.ui.theme.DeckColors
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun quickPrompts(): List<String> = if (DeckI18n.isRussian()) {
    listOf(
        "Найти 10 самых тяжёлых файлов",
        "Показать занятые сетевые порты",
        "Упаковать текущую папку в tar.gz",
        "Очистить кэш apt и проверить диск"
    )
} else {
    listOf(
        "Find the 10 largest files",
        "Show listening network ports",
        "Archive current folder into tar.gz",
        "Clean apt cache and check disk usage"
    )
}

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
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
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
                    text = err.message ?: tr("Не удалось получить ответ от AI", "Failed to get AI response"),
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
                statusBanner = tr("Вывод терминала пуст — сначала выполни команду", "Terminal output is empty — run a command first")
                return@launch
            }
            val payload = tr(
                "Разбери последний вывод терминала, найди ошибку (если есть) и предложи точную команду для исправления:\n\n```text\n$tail\n```",
                "Analyze the latest terminal output, identify any error, and suggest the exact fix command:\n\n```text\n$tail\n```"
            )
            submitQuestion(tr("⚡ Разобрать последний вывод терминала", "⚡ Debug latest terminal output"), payload)
        }
    }

    fun copyText(text: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText("Deck AI Command", text))
        statusBanner = tr("Команда скопирована", "Command copied")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeckColors.Background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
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
                Text(text = "←", color = DeckColors.Foreground, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, softWrap = false)
            }

            Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(text = tr("AI-ассистент", "AI Assistant"), color = DeckColors.Foreground, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                Text(text = "${config.provider.label} · ${config.model}", color = DeckColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    Text(text = tr("Очист.", "Clear"), color = DeckColors.Muted, fontFamily = FontFamily.SansSerif, fontSize = 11.sp, maxLines = 1)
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
                Text(text = "⚙ API", color = if (showConfig) DeckColors.OnAccent else DeckColors.Foreground, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1)
            }
        }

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.ui.theme.DeckColors
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_HISTORY_ITEMS = 600
private val HISTORY_MATCH_STYLE = SpanStyle(background = Color(0x66FACC15), color = Color.White)
private val PROMPT_CMD_REGEX = Regex("""^(?:~|/[^\s$#]*|\[[^\]]+\]|[^\s$#]+@[^\s$#]+[^\n$#]*)\s*[$#]\s+(.+)$""")

@Composable
fun CommandHistoryScreen(
    session: TerminalSession?,
    onSelectCommand: (command: String, autoExecute: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val homeDir = remember(context) { File(context.filesDir, "home") }

    var query by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var commands by remember { mutableStateOf<List<String>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(session?.mHandle, refreshTick) {
        isLoading = true
        val transcript = withContext(Dispatchers.IO) {
            runCatching { session?.emulator?.screen?.transcriptText.orEmpty() }.getOrDefault("")
        }
        commands = withContext(Dispatchers.IO) {
            loadCommandHistory(homeDir = homeDir, transcript = transcript)
        }
        isLoading = false
    }

    val filtered = remember(commands, query) {
        val q = query.trim()
        if (q.isEmpty()) commands else commands.filter { it.contains(q, ignoreCase = true) }
    }

    fun copyCommand(cmd: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Deck Command", cmd))
        statusBanner = com.deck.terminal.data.tr("Команда скопирована", "Command copied")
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
                    text = com.deck.terminal.data.tr("История команд", "Command history"),
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = com.deck.terminal.data.tr("Уникальных: ${commands.size}", "Unique: ${commands.size}"),
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp))
                    .clickable {
                        statusBanner = null
                        refreshTick++
                    }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "↻",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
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
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(
                        color = DeckColors.Foreground,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    ),
                    cursorBrush = SolidColor(DeckColors.Accent),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = com.deck.terminal.data.tr("Поиск по истории (например: git, apt, ssh)...", "Search history (e.g. git, apt, ssh)..."),
                                color = DeckColors.Muted,
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                )
            }

            if (query.isNotEmpty()) {
                Text(
                    text = "${filtered.size}",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
                ToolbarIconButton(text = "×", enabled = true, onClick = { query = "" })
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

        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = com.deck.terminal.data.tr("Чтение истории...", "Reading history..."),
                        color = DeckColors.Muted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                }
            }

            filtered.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (query.isBlank()) {
                            com.deck.terminal.data.tr("История пока пуста — выполни любую команду в терминале", "History is empty — run any command in the terminal")
                        } else {
                            com.deck.terminal.data.tr("По запросу «$query» ничего не найдено", "No results for '$query'")
                        },
                        color = DeckColors.Muted,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 13.sp
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(DeckColors.Surface),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(filtered, key = { idx, cmd -> "$idx:$cmd" }) { _, cmd ->
                        HistoryCommandCard(
                            command = cmd,
                            query = query.trim(),
                            onRun = { onSelectCommand(cmd, true) },
                            onInsert = { onSelectCommand(cmd, false) },
                            onCopy = { copyCommand(cmd) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCommandCard(
    command: String,
    query: String,
    onRun: () -> Unit,
    onInsert: () -> Unit,
    onCopy: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val highlighted = remember(command, query) { highlightHistoryMatches(command, query) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Background)
            .border(1.dp, DeckColors.Border, shape)
            .clickable(onClick = onRun)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = highlighted,
            color = DeckColors.Foreground,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HistoryActionChip(label = com.deck.terminal.data.tr("▶ Выполнить", "▶ Run"), primary = true, onClick = onRun)
            HistoryActionChip(label = com.deck.terminal.data.tr("Вставить", "Insert"), primary = false, onClick = onInsert)
            Spacer(modifier = Modifier.weight(1f))
            HistoryActionChip(label = com.deck.terminal.data.tr("Коп.", "Copy"), primary = false, onClick = onCopy)
        }
    }
}

@Composable
private fun HistoryActionChip(
    label: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (primary) DeckColors.Accent else DeckColors.SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (primary) DeckColors.Accent else DeckColors.Border,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (primary) DeckColors.OnAccent else DeckColors.Muted,
            fontFamily = FontFamily.SansSerif,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun loadCommandHistory(homeDir: File, transcript: String): List<String> {
    val seen = LinkedHashSet<String>()

    if (transcript.isNotBlank()) {
        val lines = transcript.lineSequence().toList()
        for (i in lines.lastIndex downTo 0) {
            val raw = lines[i].trim()
            val match = PROMPT_CMD_REGEX.matchEntire(raw) ?: continue
            val cmd = match.groupValues[1].trim()
            if (cmd.isNotEmpty() && !cmd.startsWith("#")) {
                seen.add(cmd)
                if (seen.size >= MAX_HISTORY_ITEMS) break
            }
        }
    }

    val bashHistory = File(homeDir, ".bash_history")
    if (bashHistory.isFile && bashHistory.canRead()) {
        val lines = runCatching { bashHistory.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
        for (i in lines.lastIndex downTo 0) {
            val cmd = lines[i].trim()
            if (cmd.isNotEmpty() && !cmd.startsWith("#")) {
                seen.add(cmd)
                if (seen.size >= MAX_HISTORY_ITEMS) break
            }
        }
    }

    val zshHistory = File(homeDir, ".zsh_history")
    if (zshHistory.isFile && zshHistory.canRead() && seen.size < MAX_HISTORY_ITEMS) {
        val lines = runCatching { zshHistory.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
        for (i in lines.lastIndex downTo 0) {
            val line = lines[i].trim()
            val cmd = if (line.startsWith(":") && ';' in line) {
                line.substringAfter(';').trim()
            } else {
                line
            }
            if (cmd.isNotEmpty()) {
                seen.add(cmd)
                if (seen.size >= MAX_HISTORY_ITEMS) break
            }
        }
    }

    return seen.toList()
}

private fun highlightHistoryMatches(text: String, query: String): AnnotatedString {
    if (query.isEmpty() || text.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        var idx = text.indexOf(query, startIndex = 0, ignoreCase = true)
        while (idx >= 0) {
            addStyle(HISTORY_MATCH_STYLE, idx, idx + query.length)
            idx = text.indexOf(query, startIndex = idx + query.length, ignoreCase = true)
        }
    }
}

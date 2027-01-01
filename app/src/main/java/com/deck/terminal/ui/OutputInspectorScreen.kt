package com.deck.terminal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.ui.theme.DeckColors
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_INSPECTOR_LINES = 1500
private val URL_REGEX = Regex("""https?://[^\s<>"'\)\]]+""")
private val LOCAL_HOST_REGEX = Regex("""\b(?:localhost|127\.0\.0\.1|0\.0\.0\.0):\d{2,5}(?:/[^\s<>"'\)\]]*)?""")
private val MATCH_HIGHLIGHT = SpanStyle(background = Color(0x66FACC15), color = Color.White)

private enum class InspectorMode(val labelRu: String, val labelEn: String) {
    Lines("Строки", "Lines"),
    Text("Текст", "Text"),
    Links("Ссылки", "Links"); val label: String get() = com.deck.terminal.data.tr(labelRu, labelEn)
}

private data class OutputLine(
    val number: Int,
    val text: String
)

private data class DetectedLink(
    val display: String,
    val url: String
)

@Composable
fun OutputInspectorScreen(
    session: TerminalSession?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var mode by remember { mutableStateOf(InspectorMode.Lines) }
    var searchQuery by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var lines by remember { mutableStateOf<List<OutputLine>>(emptyList()) }
    var fullText by remember { mutableStateOf("") }
    var links by remember { mutableStateOf<List<DetectedLink>>(emptyList()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    val listState = rememberLazyListState()
    val textScrollState = rememberScrollState()

    LaunchedEffect(session?.mHandle, refreshTick) {
        isLoading = true
        val raw = withContext(Dispatchers.IO) {
            runCatching { session?.emulator?.screen?.transcriptText.orEmpty() }.getOrDefault("")
        }
        val parsed = withContext(Dispatchers.Default) {
            val trimmed = raw.trimEnd('\n', '\r')
            if (trimmed.isEmpty()) {
                Triple(emptyList<OutputLine>(), "", emptyList<DetectedLink>())
            } else {
                val allLines = trimmed.split('\n')
                val offset = (allLines.size - MAX_INSPECTOR_LINES).coerceAtLeast(0)
                val visible = allLines.drop(offset).mapIndexed { i, text ->
                    OutputLine(number = offset + i + 1, text = text)
                }
                val joined = visible.joinToString("\n") { it.text }
                val foundLinks = extractLinks(joined)
                Triple(visible, joined, foundLinks)
            }
        }
        lines = parsed.first
        fullText = parsed.second
        links = parsed.third
        isLoading = false
    }

    val filteredLines = remember(lines, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) lines else lines.filter { it.text.contains(q, ignoreCase = true) }
    }

    LaunchedEffect(lines.size, mode, searchQuery) {
        if (mode == InspectorMode.Lines && searchQuery.isBlank() && filteredLines.isNotEmpty()) {
            listState.scrollToItem(filteredLines.lastIndex)
        } else if (mode == InspectorMode.Text && fullText.isNotEmpty()) {
            textScrollState.scrollTo(textScrollState.maxValue)
        }
    }

    fun copyToClipboard(label: String, text: String, banner: String) {
        if (text.isEmpty()) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        statusBanner = banner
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
                    text = com.deck.terminal.data.tr("Вывод терминала", "Terminal output"),
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = com.deck.terminal.data.tr("Строк: ${lines.size} · Ссылок: ${links.size}", "Lines: ${lines.size} · Links: ${links.size}"),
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

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (fullText.isNotEmpty()) DeckColors.Accent else DeckColors.SurfaceElevated)
                    .clickable(enabled = fullText.isNotEmpty()) {
                        val payload = if (searchQuery.isNotBlank() && mode == InspectorMode.Lines) {
                            filteredLines.joinToString("\n") { it.text }
                        } else {
                            fullText
                        }
                        copyToClipboard("Deck Output", payload, com.deck.terminal.data.tr("Вывод скопирован", "Output copied"))
                    }
                    .padding(horizontal = 11.dp, vertical = 8.dp)
            ) {
                Text(
                    text = com.deck.terminal.data.tr("Всё", "All"),
                    color = if (fullText.isNotEmpty()) DeckColors.OnAccent else DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InspectorMode.entries.forEach { tab ->
                val selected = mode == tab
                val label = if (tab == InspectorMode.Links && links.isNotEmpty()) {
                    "${tab.label} (${links.size})"
                } else {
                    tab.label
                }
                val shape = RoundedCornerShape(7.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(if (selected) DeckColors.Accent else DeckColors.SurfaceElevated)
                        .border(1.dp, if (selected) DeckColors.Accent else DeckColors.Border, shape)
                        .clickable { mode = tab }
                        .padding(vertical = 7.dp),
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

        if (mode == InspectorMode.Lines) {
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
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(
                            color = DeckColors.Foreground,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        ),
                        cursorBrush = SolidColor(DeckColors.Accent),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = com.deck.terminal.data.tr("Фильтр по выводу (тап по строке = копировать)...", "Filter output (tap a line to copy)..."),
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

                if (searchQuery.isNotEmpty()) {
                    Text(
                        text = "${filteredLines.size}",
                        color = DeckColors.Foreground,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                    ToolbarIconButton(text = "×", enabled = true, onClick = { searchQuery = "" })
                }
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
                        text = com.deck.terminal.data.tr("Чтение буфера...", "Reading buffer..."),
                        color = DeckColors.Muted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                }
            }

            lines.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = com.deck.terminal.data.tr("Буфер вывода пуст", "Output buffer is empty"),
                        color = DeckColors.Muted,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 14.sp
                    )
                }
            }

            mode == InspectorMode.Lines -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(DeckColors.Surface),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredLines, key = { it.number }) { line ->
                        OutputLineRow(
                            line = line,
                            query = searchQuery.trim(),
                            onClick = {
                                if (line.text.isNotBlank()) {
                                    copyToClipboard(
                                        label = "Line ${line.number}",
                                        text = line.text,
                                        banner = com.deck.terminal.data.tr("Строка #${line.number} скопирована", "Line #${line.number} copied")
                                    )
                                }
                            }
                        )
                    }
                }
            }

            mode == InspectorMode.Text -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(DeckColors.Surface)
                        .verticalScroll(textScrollState)
                        .padding(14.dp)
                ) {
                    SelectionContainer {
                        Text(
                            text = fullText,
                            color = DeckColors.Foreground,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            mode == InspectorMode.Links -> {
                if (links.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = com.deck.terminal.data.tr("Ссылки в выводе не найдены", "No links found in output"),
                            color = DeckColors.Muted,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(links, key = { it.url }) { link ->
                            LinkCard(
                                link = link,
                                onOpen = {
                                    if (!openExternalUrl(context, link.url)) {
                                        statusBanner = com.deck.terminal.data.tr("Не удалось открыть ссылку", "Failed to open link")
                                    }
                                },
                                onCopy = {
                                    copyToClipboard("Link", link.url, com.deck.terminal.data.tr("Ссылка скопирована", "Link copied"))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutputLineRow(
    line: OutputLine,
    query: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(6.dp)
    val annotated = remember(line.text, query) { highlightMatches(line.text, query) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Background)
            .border(1.dp, DeckColors.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = line.number.toString(),
            color = DeckColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            textAlign = TextAlign.End,
            modifier = Modifier
                .widthIn(min = 28.dp)
                .padding(end = 8.dp, top = 1.dp)
        )
        Text(
            text = annotated,
            color = DeckColors.Foreground,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun LinkCard(
    link: DetectedLink,
    onOpen: () -> Unit,
    onCopy: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = link.display,
            color = DeckColors.Foreground,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.Accent)
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = com.deck.terminal.data.tr("Открыть", "Open"),
                    color = DeckColors.OnAccent,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(7.dp))
                    .clickable(onClick = onCopy)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = com.deck.terminal.data.tr("Копировать", "Copy"),
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp
                )
            }
        }
    }
}

private fun highlightMatches(text: String, query: String): AnnotatedString {
    if (query.isEmpty() || text.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        var idx = text.indexOf(query, startIndex = 0, ignoreCase = true)
        while (idx >= 0) {
            addStyle(MATCH_HIGHLIGHT, idx, idx + query.length)
            idx = text.indexOf(query, startIndex = idx + query.length, ignoreCase = true)
        }
    }
}

private fun extractLinks(text: String): List<DetectedLink> {
    if (text.isEmpty()) return emptyList()
    val seen = LinkedHashSet<String>()
    val result = mutableListOf<DetectedLink>()

    for (match in URL_REGEX.findAll(text)) {
        val cleaned = match.value.trimEnd('.', ',', ';', ':', '!', '?')
        if (cleaned.isNotEmpty() && seen.add(cleaned)) {
            result.add(DetectedLink(display = cleaned, url = cleaned))
        }
    }
    for (match in LOCAL_HOST_REGEX.findAll(text)) {
        val cleaned = match.value.trimEnd('.', ',', ';', ':', '!', '?')
        val normalized = "http://$cleaned"
        if (cleaned.isNotEmpty() && seen.add(normalized)) {
            result.add(DetectedLink(display = cleaned, url = normalized))
        }
    }
    return result
}

private fun openExternalUrl(context: Context, url: String): Boolean {
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

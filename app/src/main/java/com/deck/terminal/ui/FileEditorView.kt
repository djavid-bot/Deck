package com.deck.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.ui.theme.DeckColors
import kotlinx.coroutines.launch
import java.io.File

private const val MAX_HISTORY_STEPS = 80

@Composable
internal fun FileEditorView(
    file: File,
    displayPath: String,
    content: String,
    hasUnsavedChanges: Boolean,
    isLoading: Boolean,
    statusText: String?,
    smoothInput: Boolean = true,
    canRun: Boolean = false,
    onRun: (() -> Unit)? = null,
    onContentChange: (String) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val language = remember(file.name) { detectCodeLanguage(file.name) }
    val fallbackCharWidthPx = remember(density) { with(density) { 8.dp.toPx() } }

    var fieldValue by remember(file.absolutePath) { mutableStateOf(TextFieldValue(content)) }
    var undoStack by remember(file.absolutePath) { mutableStateOf<List<TextFieldValue>>(emptyList()) }
    var redoStack by remember(file.absolutePath) { mutableStateOf<List<TextFieldValue>>(emptyList()) }

    var wordWrap by remember(file.absolutePath) { mutableStateOf(false) }
    var searchOpen by remember(file.absolutePath) { mutableStateOf(false) }
    var searchQuery by remember(file.absolutePath) { mutableStateOf("") }
    var activeMatchIndex by remember(file.absolutePath) { mutableIntStateOf(0) }

    var gutterLabels by remember(file.absolutePath) { mutableStateOf("1") }
    var textLayout by remember(file.absolutePath) { mutableStateOf<TextLayoutResult?>(null) }
    var isEditorFocused by remember(file.absolutePath) { mutableStateOf(false) }
    val editorParticles = remember(file.absolutePath) { mutableStateListOf<GlyphParticle>() }

    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    LaunchedEffect(content) {
        if (content != fieldValue.text) {
            val pos = fieldValue.selection.end.coerceIn(0, content.length)
            fieldValue = TextFieldValue(content, TextRange(pos))
        }
    }

    val activeQuery = if (searchOpen) searchQuery else ""
    val visualTransformation = remember(language, activeQuery) {
        CodeSyntaxVisualTransformation(language, activeQuery)
    }
    val matchRanges = remember(fieldValue.text, activeQuery) {
        findMatchRanges(fieldValue.text, activeQuery)
    }
    val lineCount = remember(fieldValue.text) {
        if (fieldValue.text.isEmpty()) 1 else fieldValue.text.count { it == '\n' } + 1
    }

    fun applyEdit(next: TextFieldValue) {
        if (next.text != fieldValue.text) {
            if (smoothInput) {
                textLayout?.let { layout ->
                    spawnEditorParticle(
                        oldValue = fieldValue,
                        newValue = next,
                        layout = layout,
                        particles = editorParticles,
                        fallbackCharWidthPx = fallbackCharWidthPx
                    )
                }
            }
            undoStack = (undoStack + fieldValue).takeLast(MAX_HISTORY_STEPS)
            redoStack = emptyList()
            fieldValue = next
            onContentChange(next.text)
        } else {
            fieldValue = next
        }
    }

    fun insertAtCursor(snippet: String) {
        val text = fieldValue.text
        val start = fieldValue.selection.min.coerceIn(0, text.length)
        val end = fieldValue.selection.max.coerceIn(0, text.length)
        val updated = text.substring(0, start) + snippet + text.substring(end)
        val cursor = start + snippet.length
        applyEdit(TextFieldValue(updated, TextRange(cursor)))
    }

    fun undo() {
        val prev = undoStack.lastOrNull() ?: return
        undoStack = undoStack.dropLast(1)
        redoStack = (redoStack + fieldValue).takeLast(MAX_HISTORY_STEPS)
        fieldValue = prev
        onContentChange(prev.text)
    }

    fun redo() {
        val next = redoStack.lastOrNull() ?: return
        redoStack = redoStack.dropLast(1)
        undoStack = (undoStack + fieldValue).takeLast(MAX_HISTORY_STEPS)
        fieldValue = next
        onContentChange(next.text)
    }

    fun jumpToMatch(index: Int) {
        if (matchRanges.isEmpty()) return
        val safeIdx = ((index % matchRanges.size) + matchRanges.size) % matchRanges.size
        activeMatchIndex = safeIdx
        val range = matchRanges[safeIdx]
        fieldValue = fieldValue.copy(selection = TextRange(range.first, range.last + 1))
        val layout = textLayout ?: return
        val line = layout.getLineForOffset(range.first.coerceIn(0, fieldValue.text.length))
        val targetY = (layout.getLineTop(line).toInt() - 120).coerceAtLeast(0)
        scope.launch { verticalScroll.animateScrollTo(targetY) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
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
                    text = if (hasUnsavedChanges) "${file.name} *" else file.name,
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusText ?: com.deck.terminal.data.tr("$lineCount строк · $displayPath", "$lineCount lines · $displayPath"),
                    color = if ((statusText?.startsWith("Ошибка") == true || statusText?.startsWith("Error") == true)) DeckColors.Error else DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (hasUnsavedChanges) DeckColors.Accent else DeckColors.SurfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (hasUnsavedChanges) DeckColors.Accent else DeckColors.Border,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable(enabled = hasUnsavedChanges, onClick = onSave)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = com.deck.terminal.data.tr("Сохранить", "Save"),
                    color = if (hasUnsavedChanges) DeckColors.OnAccent else DeckColors.Muted,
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
                .background(DeckColors.Background)
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, RoundedCornerShape(5.dp))
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                Text(
                    text = language.badge,
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (wordWrap) DeckColors.Accent else DeckColors.SurfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (wordWrap) DeckColors.Accent else DeckColors.Border,
                        shape = RoundedCornerShape(5.dp)
                    )
                    .clickable { wordWrap = !wordWrap }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (wordWrap) com.deck.terminal.data.tr("Перенос", "Wrap") else com.deck.terminal.data.tr("Без пер.", "No wrap"),
                    color = if (wordWrap) DeckColors.OnAccent else DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    fontWeight = if (wordWrap) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (canRun && onRun != null) {
                ToolbarIconButton(text = "▶", enabled = true, active = true, onClick = onRun)
            }
            ToolbarIconButton(text = "↶", enabled = undoStack.isNotEmpty(), onClick = ::undo)
            ToolbarIconButton(text = "↷", enabled = redoStack.isNotEmpty(), onClick = ::redo)
            ToolbarIconButton(
                text = com.deck.terminal.data.tr("Поиск", "Find"),
                enabled = true,
                active = searchOpen,
                onClick = { searchOpen = !searchOpen }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )

        if (searchOpen) {
            EditorSearchBar(
                query = searchQuery,
                matchCount = matchRanges.size,
                activeIndex = activeMatchIndex.coerceIn(0, (matchRanges.size - 1).coerceAtLeast(0)),
                onQueryChange = {
                    searchQuery = it
                    activeMatchIndex = 0
                },
                onPrev = { jumpToMatch(activeMatchIndex - 1) },
                onNext = { jumpToMatch(activeMatchIndex + 1) },
                onClose = {
                    searchOpen = false
                    searchQuery = ""
                }
            )
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = com.deck.terminal.data.tr("Чтение файла...", "Reading file..."),
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )
            }
        } else {
            val codeTextStyle = TextStyle(
                color = DeckColors.Foreground,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(DeckColors.Surface)
                    .verticalScroll(verticalScroll)
                    .padding(vertical = 12.dp)
            ) {
                Text(
                    text = gutterLabels,
                    color = DeckColors.Muted,
                    style = codeTextStyle.copy(
                        color = DeckColors.Muted,
                        textAlign = TextAlign.End
                    ),
                    modifier = Modifier
                        .widthIn(min = 38.dp)
                        .padding(start = 8.dp, end = 10.dp)
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    val minEditorWidth = maxWidth
                    val containerModifier = if (wordWrap) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(horizontalScroll)
                    }
                    val fieldModifier = (if (wordWrap) {
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 420.dp)
                    } else {
                        Modifier
                            .widthIn(min = minEditorWidth)
                            .defaultMinSize(minHeight = 420.dp)
                    }).onFocusChanged { isEditorFocused = it.isFocused }

                    val hideNativeCursor = smoothInput && isEditorFocused && fieldValue.selection.collapsed

                    Box(modifier = containerModifier) {
                        BasicTextField(
                            value = fieldValue,
                            onValueChange = ::applyEdit,
                            modifier = fieldModifier,
                            textStyle = codeTextStyle,
                            cursorBrush = SolidColor(
                                if (hideNativeCursor) Color.Transparent else DeckColors.Accent
                            ),
                            visualTransformation = visualTransformation,
                            onTextLayout = { layoutResult ->
                                textLayout = layoutResult
                                gutterLabels = buildGutterLabels(fieldValue.text, layoutResult)
                            },
                            decorationBox = { innerTextField ->
                                if (fieldValue.text.isEmpty()) {
                                    Text(
                                        text = com.deck.terminal.data.tr("Пустой файл. Начни вводить код или текст...", "Empty file. Start typing code or text..."),
                                        color = DeckColors.Muted,
                                        style = codeTextStyle.copy(color = DeckColors.Muted)
                                    )
                                }
                                innerTextField()
                            }
                        )

                        if (smoothInput) {
                            EditorSmoothOverlay(
                                fieldValue = fieldValue,
                                textLayout = textLayout,
                                isFocused = isEditorFocused,
                                fontSize = codeTextStyle.fontSize,
                                particles = editorParticles,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    }
                }
            }

            EditorSymbolBar(onInsert = ::insertAtCursor)
        }
    }
}

private fun spawnEditorParticle(
    oldValue: TextFieldValue,
    newValue: TextFieldValue,
    layout: TextLayoutResult,
    particles: MutableList<GlyphParticle>,
    fallbackCharWidthPx: Float
) {
    if (!oldValue.selection.collapsed || !newValue.selection.collapsed) return
    val oldText = oldValue.text
    val newText = newValue.text
    val layoutLen = layout.layoutInput.text.length
    val now = System.nanoTime()

    if (newText.length == oldText.length + 1) {
        val insertPos = newValue.selection.start - 1
        if (insertPos in 0..oldText.length &&
            oldText.regionMatches(0, newText, 0, insertPos) &&
            oldText.regionMatches(insertPos, newText, insertPos + 1, oldText.length - insertPos)
        ) {
            val ch = newText[insertPos]
            if (!ch.isWhitespace()) {
                val safePos = insertPos.coerceIn(0, layoutLen)
                val rect = runCatching { layout.getCursorRect(safePos) }.getOrNull() ?: return
                val line = runCatching { layout.getLineForOffset(safePos) }.getOrNull() ?: return
                val baseline = runCatching { layout.getLineBaseline(line) }.getOrNull() ?: return
                val charW = if (layoutLen > 0) {
                    runCatching { layout.getBoundingBox(0).width }.getOrNull()
                        ?.takeIf { it > 0.5f } ?: fallbackCharWidthPx
                } else {
                    fallbackCharWidthPx
                }
                addParticle(
                    particles,
                    GlyphParticle(
                        charText = ch.toString(),
                        left = rect.left,
                        top = rect.top,
                        width = charW,
                        height = rect.height,
                        baseline = baseline,
                        isInsertion = true,
                        startNanos = now
                    )
                )
            }
        }
    } else if (newText.length == oldText.length - 1) {
        val delPos = newValue.selection.start
        if (delPos in 0 until oldText.length &&
            delPos < layoutLen &&
            oldText.regionMatches(0, newText, 0, delPos) &&
            oldText.regionMatches(delPos + 1, newText, delPos, newText.length - delPos)
        ) {
            val ch = oldText[delPos]
            if (!ch.isWhitespace()) {
                val box = runCatching { layout.getBoundingBox(delPos) }.getOrNull() ?: return
                val line = runCatching { layout.getLineForOffset(delPos) }.getOrNull() ?: return
                val baseline = runCatching { layout.getLineBaseline(line) }.getOrNull() ?: return
                addParticle(
                    particles,
                    GlyphParticle(
                        charText = ch.toString(),
                        left = box.left,
                        top = box.top,
                        width = box.width.coerceAtLeast(fallbackCharWidthPx),
                        height = box.height,
                        baseline = baseline,
                        isInsertion = false,
                        startNanos = now
                    )
                )
            }
        }
    }
}

private fun findMatchRanges(text: String, query: String): List<IntRange> {
    if (query.isBlank() || text.isEmpty()) return emptyList()
    val result = mutableListOf<IntRange>()
    var idx = text.indexOf(query, startIndex = 0, ignoreCase = true)
    while (idx >= 0) {
        result.add(idx until (idx + query.length))
        idx = text.indexOf(query, startIndex = idx + query.length, ignoreCase = true)
    }
    return result
}

private fun buildGutterLabels(text: String, layout: TextLayoutResult): String {
    val visualCount = layout.lineCount.coerceAtLeast(1)
    val sb = StringBuilder(visualCount * 4)
    var logicalLine = 1
    for (i in 0 until visualCount) {
        if (i > 0) sb.append('\n')
        if (i == 0) {
            sb.append(logicalLine)
        } else {
            val start = layout.getLineStart(i)
            if (start in 1..text.length && text[start - 1] == '\n') {
                logicalLine++
                sb.append(logicalLine)
            }
        }
    }
    return sb.toString()
}

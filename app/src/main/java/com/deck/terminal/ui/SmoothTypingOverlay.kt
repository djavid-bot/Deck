package com.deck.terminal.ui

import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.deck.terminal.data.CursorStyles
import com.deck.terminal.ui.theme.DeckColors
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import java.lang.reflect.Field
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp

private const val INSERT_DURATION_NS = 115_000_000L
private const val DELETE_DURATION_NS = 135_000_000L
private const val MAX_PARTICLES = 16

private data class CellMetrics(
    val fontWidth: Float,
    val lineSpacing: Float,
    val lineSpacingAndAscent: Float,
    val topRow: Int
)

private data class TerminalSnapshot(
    val handle: String,
    val row: Int,
    val col: Int,
    val topRow: Int,
    val lineText: String
)

internal data class GlyphParticle(
    val charText: String,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val baseline: Float,
    val isInsertion: Boolean,
    val startNanos: Long
)

private object TerminalViewInspector {
    private val rendererField: Field? = runCatching {
        TerminalView::class.java.getDeclaredField("mRenderer").apply { isAccessible = true }
    }.getOrNull()

    private val topRowField: Field? = runCatching {
        TerminalView::class.java.getDeclaredField("mTopRow").apply { isAccessible = true }
    }.getOrNull()

    private val cursorVisibleMethod = runCatching {
        TerminalEmulator::class.java.getMethod("shouldCursorBeVisible")
    }.getOrNull() ?: runCatching {
        TerminalEmulator::class.java.getMethod("isCursorEnabled")
    }.getOrNull()

    private var rendererFieldsReady = false
    private var fontWidthField: Field? = null
    private var lineSpacingField: Field? = null
    private var lineSpacingAndAscentField: Field? = null

    fun readMetrics(view: TerminalView?, fallbackPaint: Paint): CellMetrics {
        if (view != null) {
            val topRow = runCatching { topRowField?.getInt(view) }.getOrNull() ?: 0
            val renderer = runCatching { rendererField?.get(view) }.getOrNull()
            if (renderer != null) {
                if (!rendererFieldsReady) {
                    val cls = renderer.javaClass
                    fontWidthField = runCatching {
                        cls.getDeclaredField("mFontWidth").apply { isAccessible = true }
                    }.getOrNull()
                    lineSpacingField = runCatching {
                        cls.getDeclaredField("mFontLineSpacing").apply { isAccessible = true }
                    }.getOrNull()
                    lineSpacingAndAscentField = runCatching {
                        cls.getDeclaredField("mFontLineSpacingAndAscent").apply { isAccessible = true }
                    }.getOrNull()
                    rendererFieldsReady = true
                }
                val fw = runCatching { fontWidthField?.getFloat(renderer) }.getOrNull()
                val ls = runCatching { lineSpacingField?.getInt(renderer) }.getOrNull()
                val lsa = runCatching { lineSpacingAndAscentField?.getInt(renderer) }.getOrNull()
                if (fw != null && fw > 0f && ls != null && ls > 0 && lsa != null) {
                    return CellMetrics(fw, ls.toFloat(), lsa.toFloat(), topRow)
                }
            }
        }
        val fw = fallbackPaint.measureText("X").coerceAtLeast(1f)
        val ls = ceil(fallbackPaint.fontSpacing).coerceAtLeast(1f)
        val ascent = ceil(fallbackPaint.ascent())
        return CellMetrics(fw, ls, ls + ascent, 0)
    }

    fun isCursorVisible(emulator: TerminalEmulator): Boolean {
        return runCatching {
            (cursorVisibleMethod?.invoke(emulator) as? Boolean) ?: true
        }.getOrDefault(true)
    }
}

@Composable
internal fun TerminalSmoothOverlay(
    terminalView: TerminalView?,
    session: TerminalSession?,
    screenUpdateVersion: Long,
    fontSizeSp: Int,
    cursorStyle: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val textSizePx = remember(context, fontSizeSp) {
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            fontSizeSp.toFloat(),
            context.resources.displayMetrics
        )
    }
    val textPaint = remember(textSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = textSizePx
            color = DeckColors.Foreground.toArgb()
        }
    }
    val cursorTextPaint = remember(textSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = textSizePx
            color = android.graphics.Color.BLACK
        }
    }

    val particles = remember { mutableStateListOf<GlyphParticle>() }
    var lastSnapshot by remember { mutableStateOf<TerminalSnapshot?>(null) }
    var charUnderCursor by remember { mutableStateOf<Char?>(null) }

    var animatedX by remember { mutableStateOf<Float?>(null) }
    var animatedY by remember { mutableStateOf<Float?>(null) }
    var lastMoveNanos by remember { mutableLongStateOf(0L) }
    var frameNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(session?.mHandle, screenUpdateVersion, fontSizeSp) {
        val emulator = session?.emulator ?: return@LaunchedEffect
        val metrics = TerminalViewInspector.readMetrics(terminalView, textPaint)
        val row = emulator.cursorRow
        val col = emulator.cursorCol
        val cols = emulator.mColumns.coerceAtLeast(1)
        val lineText = runCatching {
            emulator.screen.getSelectedText(0, row, cols - 1, row)
        }.getOrNull().orEmpty()

        charUnderCursor = lineText.getOrNull(col)?.takeIf { !it.isWhitespace() }

        val prev = lastSnapshot
        val now = System.nanoTime()
        if (prev != null && prev.handle == session.mHandle && prev.row == row && prev.topRow == metrics.topRow) {
            val screenRow = row - metrics.topRow
            val lengthDiff = abs(lineText.length - prev.lineText.length)
            if (screenRow in 0 until emulator.mRows && lengthDiff <= 2) {
                val cellTop = screenRow * metrics.lineSpacing
                val baseline = (screenRow + 1) * metrics.lineSpacing - metrics.lineSpacingAndAscent
                if (col == prev.col + 1) {
                    val typed = lineText.getOrNull(prev.col)
                    if (typed != null && !typed.isWhitespace()) {
                        addParticle(
                            particles,
                            GlyphParticle(
                                charText = typed.toString(),
                                left = prev.col * metrics.fontWidth,
                                top = cellTop,
                                width = metrics.fontWidth,
                                height = metrics.lineSpacing,
                                baseline = baseline,
                                isInsertion = true,
                                startNanos = now
                            )
                        )
                    }
                } else if (col == prev.col - 1) {
                    val deleted = prev.lineText.getOrNull(col)
                    if (deleted != null && !deleted.isWhitespace()) {
                        addParticle(
                            particles,
                            GlyphParticle(
                                charText = deleted.toString(),
                                left = col * metrics.fontWidth,
                                top = cellTop,
                                width = metrics.fontWidth,
                                height = metrics.lineSpacing,
                                baseline = baseline,
                                isInsertion = false,
                                startNanos = now
                            )
                        )
                    }
                }
            }
        } else if (prev != null && prev.handle != session.mHandle) {
            particles.clear()
            animatedX = null
            animatedY = null
        }

        lastSnapshot = TerminalSnapshot(
            handle = session.mHandle,
            row = row,
            col = col,
            topRow = metrics.topRow,
            lineText = lineText
        )
    }

    LaunchedEffect(session?.mHandle, fontSizeSp) {
        var prevFrame = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (prevFrame == 0L) 0.016f else ((now - prevFrame) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                prevFrame = now
                frameNanos = now

                val emulator = session?.emulator
                if (emulator != null) {
                    val metrics = TerminalViewInspector.readMetrics(terminalView, textPaint)
                    val screenRow = emulator.cursorRow - metrics.topRow
                    if (screenRow in 0 until emulator.mRows) {
                        val targetX = emulator.cursorCol * metrics.fontWidth
                        val targetY = screenRow * metrics.lineSpacing
                        val curX = animatedX
                        val curY = animatedY
                        if (curX == null || curY == null || abs(targetY - curY) > metrics.lineSpacing * 6f) {
                            animatedX = targetX
                            animatedY = targetY
                            lastMoveNanos = now
                        } else {
                            val dist = abs(targetX - curX) + abs(targetY - curY)
                            if (dist > 0.35f) {
                                val factor = 1f - exp(-28f * dt)
                                animatedX = curX + (targetX - curX) * factor
                                animatedY = curY + (targetY - curY) * factor
                                lastMoveNanos = now
                            } else {
                                animatedX = targetX
                                animatedY = targetY
                            }
                        }
                    }
                }

                pruneParticles(particles, now)
            }
        }
    }

    Canvas(modifier = modifier) {
        val now = frameNanos
        val emulator = session?.emulator ?: return@Canvas
        val metrics = TerminalViewInspector.readMetrics(terminalView, textPaint)
        val screenRow = emulator.cursorRow - metrics.topRow

        drawGlyphParticles(
            particles = particles,
            nowNanos = now,
            maskColor = Color.Black,
            paint = textPaint
        )

        val cx = animatedX
        val cy = animatedY
        if (cx != null && cy != null && screenRow in 0 until emulator.mRows && TerminalViewInspector.isCursorVisible(emulator)) {
            val alpha = computeCursorAlpha(now, lastMoveNanos)
            val padLeft = (terminalView?.paddingLeft ?: 0).toFloat()
            val padTop = (terminalView?.paddingTop ?: 0).toFloat()
            val left = padLeft + cx
            val top = padTop + cy

            when (cursorStyle) {
                CursorStyles.UNDERLINE -> {
                    val h = (metrics.lineSpacing * 0.14f).coerceAtLeast(3f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = alpha),
                        topLeft = Offset(left, top + metrics.lineSpacing - h),
                        size = Size(metrics.fontWidth, h),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }

                CursorStyles.BAR -> {
                    val w = (metrics.fontWidth * 0.22f).coerceAtLeast(3f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = alpha),
                        topLeft = Offset(left, top + 1f),
                        size = Size(w, (metrics.lineSpacing - 2f).coerceAtLeast(4f)),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }

                else -> {
                    drawRoundRect(
                        color = Color.White.copy(alpha = alpha),
                        topLeft = Offset(left, top + 1f),
                        size = Size(metrics.fontWidth, (metrics.lineSpacing - 2f).coerceAtLeast(4f)),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                    val ch = charUnderCursor
                    if (ch != null && alpha > 0.45f) {
                        val baseline = padTop + cy + metrics.lineSpacing - metrics.lineSpacingAndAscent
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawText(ch.toString(), left, baseline, cursorTextPaint)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditorSmoothOverlay(
    fieldValue: TextFieldValue,
    textLayout: TextLayoutResult?,
    isFocused: Boolean,
    fontSize: TextUnit,
    particles: MutableList<GlyphParticle>,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textSizePx = remember(density, fontSize) { with(density) { fontSize.toPx() } }
    val textPaint = remember(textSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = textSizePx
            color = DeckColors.Foreground.toArgb()
        }
    }

    var animatedX by remember { mutableStateOf<Float?>(null) }
    var animatedY by remember { mutableStateOf<Float?>(null) }
    var animatedH by remember { mutableStateOf<Float?>(null) }
    var lastMoveNanos by remember { mutableLongStateOf(0L) }
    var frameNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isFocused) {
        var prevFrame = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (prevFrame == 0L) 0.016f else ((now - prevFrame) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                prevFrame = now
                frameNanos = now

                val layout = textLayout
                if (isFocused && layout != null && fieldValue.selection.collapsed) {
                    val safeOffset = fieldValue.selection.start.coerceIn(0, layout.layoutInput.text.length)
                    val rect = runCatching { layout.getCursorRect(safeOffset) }.getOrNull()
                    if (rect != null) {
                        val curX = animatedX
                        val curY = animatedY
                        val h = rect.height.coerceAtLeast(textSizePx)
                        if (curX == null || curY == null || abs(rect.top - curY) > h * 8f) {
                            animatedX = rect.left
                            animatedY = rect.top
                            animatedH = h
                            lastMoveNanos = now
                        } else {
                            val dist = abs(rect.left - curX) + abs(rect.top - curY)
                            if (dist > 0.35f) {
                                val factor = 1f - exp(-28f * dt)
                                animatedX = curX + (rect.left - curX) * factor
                                animatedY = curY + (rect.top - curY) * factor
                                animatedH = h
                                lastMoveNanos = now
                            } else {
                                animatedX = rect.left
                                animatedY = rect.top
                                animatedH = h
                            }
                        }
                    }
                }

                pruneParticles(particles, now)
            }
        }
    }

    Canvas(modifier = modifier) {
        val now = frameNanos
        drawGlyphParticles(
            particles = particles,
            nowNanos = now,
            maskColor = DeckColors.Surface,
            paint = textPaint
        )

        val cx = animatedX
        val cy = animatedY
        val ch = animatedH
        if (isFocused && fieldValue.selection.collapsed && cx != null && cy != null && ch != null) {
            val alpha = computeCursorAlpha(now, lastMoveNanos)
            val widthPx = with(density) { 2.dp.toPx() }
            drawRoundRect(
                color = DeckColors.Accent.copy(alpha = alpha),
                topLeft = Offset(cx, cy),
                size = Size(widthPx, ch),
                cornerRadius = CornerRadius(widthPx, widthPx)
            )
        }
    }
}

internal fun addParticle(list: MutableList<GlyphParticle>, particle: GlyphParticle) {
    if (list.size >= MAX_PARTICLES) {
        list.removeAt(0)
    }
    list.add(particle)
}

private fun pruneParticles(list: MutableList<GlyphParticle>, nowNanos: Long) {
    var i = list.lastIndex
    while (i >= 0) {
        val p = list[i]
        val duration = if (p.isInsertion) INSERT_DURATION_NS else DELETE_DURATION_NS
        if (nowNanos - p.startNanos >= duration) {
            list.removeAt(i)
        }
        i--
    }
}

private fun computeCursorAlpha(nowNanos: Long, lastMoveNanos: Long): Float {
    val idleMs = ((nowNanos - lastMoveNanos) / 1_000_000L).coerceAtLeast(0L)
    if (idleMs < 350L) return 1f
    val phase = ((idleMs - 350L) % 1100L) / 1100.0 * (2.0 * PI)
    return (0.28f + 0.72f * (0.5f + 0.5f * cos(phase).toFloat())).coerceIn(0.28f, 1f)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlyphParticles(
    particles: List<GlyphParticle>,
    nowNanos: Long,
    maskColor: Color,
    paint: Paint
) {
    if (particles.isEmpty()) return
    for (p in particles) {
        val duration = if (p.isInsertion) INSERT_DURATION_NS else DELETE_DURATION_NS
        val progress = ((nowNanos - p.startNanos).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        if (progress >= 1f) continue

        if (p.isInsertion) {
            val inv = 1f - progress
            val ease = 1f - inv * inv * inv
            val maskAlpha = if (progress < 0.75f) 1f else ((1f - progress) / 0.25f).coerceIn(0f, 1f)
            drawRect(
                color = maskColor.copy(alpha = maskAlpha),
                topLeft = Offset(p.left, p.top),
                size = Size(p.width + 1f, p.height)
            )
            val scale = 0.86f + 0.14f * ease
            val offsetY = (1f - ease) * (p.height * 0.18f)
            paint.alpha = (ease * 255f).toInt().coerceIn(0, 255)
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.save()
                val pivotX = p.left + p.width * 0.5f
                val pivotY = p.top + p.height * 0.5f
                native.translate(0f, offsetY)
                native.scale(scale, scale, pivotX, pivotY)
                native.drawText(p.charText, p.left, p.baseline, paint)
                native.restore()
            }
        } else {
            val inv = 1f - progress
            val ease = 1f - inv * inv
            val scale = 1f - 0.26f * ease
            val offsetY = ease * (p.height * 0.2f)
            paint.alpha = ((1f - ease) * 230f).toInt().coerceIn(0, 255)
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.save()
                val pivotX = p.left + p.width * 0.5f
                val pivotY = p.top + p.height * 0.5f
                native.translate(0f, offsetY)
                native.scale(scale, scale, pivotX, pivotY)
                native.drawText(p.charText, p.left, p.baseline, paint)
                native.restore()
            }
        }
    }
    paint.alpha = 255
}

package com.deck.terminal.ui

import android.content.Context
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.deck.terminal.data.DeckSettings
import com.termux.terminal.TerminalSession
import com.termux.terminal.TextStyle
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient

@Composable
fun TerminalViewCompose(
    session: TerminalSession?,
    screenUpdateVersion: Long,
    fontSizeSp: Int,
    keepScreenOn: Boolean,
    smoothInput: Boolean,
    onFontSizeChanged: (Int) -> Unit,
    ctrlActiveState: State<Boolean>,
    altActiveState: State<Boolean>,
    onConsumeCtrl: () -> Unit,
    onConsumeAlt: () -> Unit,
    onTerminalViewReady: (TerminalView) -> Unit,
    modifier: Modifier = Modifier
) {
    var appliedFontSizeSp by remember { mutableIntStateOf(fontSizeSp) }
    var appliedSmoothInput by remember { mutableStateOf(smoothInput) }
    val latestFontSizeSp by rememberUpdatedState(fontSizeSp)
    val latestSmoothInput by rememberUpdatedState(smoothInput)
    val latestOnFontSizeChanged by rememberUpdatedState(onFontSizeChanged)
    val latestConsumeCtrl by rememberUpdatedState(onConsumeCtrl)
    val latestConsumeAlt by rememberUpdatedState(onConsumeAlt)
    val latestReady by rememberUpdatedState(onTerminalViewReady)

    AndroidView(
        modifier = modifier,
        factory = { context ->
            TerminalView(context, null).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                setTextSize(spToPx(context, fontSizeSp))
                isFocusable = true
                isFocusableInTouchMode = true
                setKeepScreenOn(keepScreenOn)

                setTerminalViewClient(
                    object : TerminalViewClient {
                        override fun onScale(scale: Float): Float {
                            if (scale < 0.9f || scale > 1.1f) {
                                val delta = if (scale > 1.0f) 1 else -1
                                val current = latestFontSizeSp
                                val nextSize = (current + delta).coerceIn(
                                    DeckSettings.MIN_FONT_SP,
                                    DeckSettings.MAX_FONT_SP
                                )
                                if (nextSize != current) {
                                    appliedFontSizeSp = nextSize
                                    setTextSize(spToPx(context, nextSize))
                                    post { latestOnFontSizeChanged(nextSize) }
                                }
                                return 1.0f
                            }
                            return scale
                        }

                        override fun onSingleTapUp(e: MotionEvent?) {
                            requestFocus()
                            showSoftKeyboard(context, this@apply)
                        }

                        override fun shouldBackButtonBeMappedToEscape(): Boolean = false

                        override fun shouldEnforceCharBasedInput(): Boolean = true

                        override fun shouldUseCtrlSpaceWorkaround(): Boolean = false

                        override fun isTerminalViewSelected(): Boolean = true

                        override fun copyModeChanged(copyMode: Boolean) {
                            // Текст выделяется встроенным обработчиком TerminalView
                        }

                        override fun onKeyDown(
                            keyCode: Int,
                            e: KeyEvent?,
                            session: TerminalSession?
                        ): Boolean {
                            if (keyCode == KeyEvent.KEYCODE_ENTER && session != null && !session.isRunning) {
                                return true
                            }
                            return false
                        }

                        override fun onKeyUp(keyCode: Int, e: KeyEvent?): Boolean = false

                        override fun onLongPress(event: MotionEvent?): Boolean = false

                        override fun readControlKey(): Boolean {
                            val active = ctrlActiveState.value
                            if (active) {
                                post { latestConsumeCtrl() }
                            }
                            return active
                        }

                        override fun readAltKey(): Boolean {
                            val active = altActiveState.value
                            if (active) {
                                post { latestConsumeAlt() }
                            }
                            return active
                        }

                        override fun readShiftKey(): Boolean = false

                        override fun readFnKey(): Boolean = false

                        override fun onCodePoint(
                            codePoint: Int,
                            ctrlDown: Boolean,
                            session: TerminalSession?
                        ): Boolean {
                            return false
                        }

                        override fun onEmulatorSet() {
                            applyOledColorScheme(this@apply, hideNativeCursor = latestSmoothInput)
                        }

                        override fun logError(tag: String?, message: String?) {
                            Log.e(tag ?: TAG, message ?: "")
                        }

                        override fun logWarn(tag: String?, message: String?) {
                            Log.w(tag ?: TAG, message ?: "")
                        }

                        override fun logInfo(tag: String?, message: String?) {
                            Log.i(tag ?: TAG, message ?: "")
                        }

                        override fun logDebug(tag: String?, message: String?) {
                            Log.d(tag ?: TAG, message ?: "")
                        }

                        override fun logVerbose(tag: String?, message: String?) {
                            Log.v(tag ?: TAG, message ?: "")
                        }

                        override fun logStackTraceWithMessage(
                            tag: String?,
                            message: String?,
                            e: Exception?
                        ) {
                            Log.e(tag ?: TAG, message ?: "", e)
                        }

                        override fun logStackTrace(tag: String?, e: Exception?) {
                            Log.e(tag ?: TAG, "TerminalView exception", e)
                        }
                    }
                )

                latestReady(this)

                post {
                    requestFocus()
                    showSoftKeyboard(context, this)
                }
            }
        },
        update = { view ->
            if (appliedFontSizeSp != fontSizeSp) {
                appliedFontSizeSp = fontSizeSp
                view.setTextSize(spToPx(view.context, fontSizeSp))
            }
            if (view.keepScreenOn != keepScreenOn) {
                view.keepScreenOn = keepScreenOn
            }
            if (appliedSmoothInput != smoothInput) {
                appliedSmoothInput = smoothInput
                applyOledColorScheme(view, hideNativeCursor = smoothInput)
            }
            if (session != null && view.currentSession !== session) {
                view.attachSession(session)
                applyOledColorScheme(view, hideNativeCursor = smoothInput)
                view.requestFocus()
            }
            if (screenUpdateVersion >= 0L) {
                view.onScreenUpdated()
            }
        }
    )
}

private fun applyOledColorScheme(terminalView: TerminalView, hideNativeCursor: Boolean) {
    val emulator = terminalView.currentSession?.emulator ?: return
    val colors = emulator.mColors.mCurrentColors
    colors[TextStyle.COLOR_INDEX_BACKGROUND] = 0xFF000000.toInt()
    colors[TextStyle.COLOR_INDEX_FOREGROUND] = 0xFFF4F4F5.toInt()
    colors[TextStyle.COLOR_INDEX_CURSOR] = if (hideNativeCursor) 0x00000000 else 0xFFFFFFFF.toInt()
    terminalView.setBackgroundColor(0xFF000000.toInt())
    terminalView.onScreenUpdated()
}

private fun showSoftKeyboard(context: Context, view: TerminalView) {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
}

private fun spToPx(context: Context, sp: Int): Int {
    return TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        sp.toFloat(),
        context.resources.displayMetrics
    ).toInt()
}

private const val TAG = "DeckTerminalView"

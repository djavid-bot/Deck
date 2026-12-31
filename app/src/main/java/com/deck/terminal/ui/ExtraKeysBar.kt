package com.deck.terminal.ui

import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.ui.theme.DeckColors

sealed interface ExtraKeyAction {
    data class Literal(val text: String) : ExtraKeyAction
    data class SpecialKey(val keyCode: Int, val fallbackSequence: String) : ExtraKeyAction
    data object ToggleCtrl : ExtraKeyAction
    data object ToggleAlt : ExtraKeyAction
}

private data class ExtraKeySpec(
    val label: String,
    val action: ExtraKeyAction,
    val isModifier: Boolean = false
)

private val DECK_EXTRA_KEYS = listOf(
    ExtraKeySpec(label = "ESC", action = ExtraKeyAction.Literal("\u001B")),
    ExtraKeySpec(label = "TAB", action = ExtraKeyAction.Literal("\t")),
    ExtraKeySpec(label = "CTRL", action = ExtraKeyAction.ToggleCtrl, isModifier = true),
    ExtraKeySpec(label = "ALT", action = ExtraKeyAction.ToggleAlt, isModifier = true),
    ExtraKeySpec(label = "/", action = ExtraKeyAction.Literal("/")),
    ExtraKeySpec(label = "-", action = ExtraKeyAction.Literal("-")),
    ExtraKeySpec(label = "|", action = ExtraKeyAction.Literal("|")),
    ExtraKeySpec(
        label = "←",
        action = ExtraKeyAction.SpecialKey(KeyEvent.KEYCODE_DPAD_LEFT, "\u001B[D")
    ),
    ExtraKeySpec(
        label = "↓",
        action = ExtraKeyAction.SpecialKey(KeyEvent.KEYCODE_DPAD_DOWN, "\u001B[B")
    ),
    ExtraKeySpec(
        label = "↑",
        action = ExtraKeyAction.SpecialKey(KeyEvent.KEYCODE_DPAD_UP, "\u001B[A")
    ),
    ExtraKeySpec(
        label = "→",
        action = ExtraKeyAction.SpecialKey(KeyEvent.KEYCODE_DPAD_RIGHT, "\u001B[C")
    )
)

@Composable
fun ExtraKeysBar(
    ctrlActive: Boolean,
    altActive: Boolean,
    hapticEnabled: Boolean = true,
    onKeyAction: (ExtraKeyAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val view = LocalView.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(DeckColors.Surface)
    ) {
        HorizontalDivider(thickness = 1.dp, color = DeckColors.Border)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DECK_EXTRA_KEYS.forEach { key ->
                val isActive = when (key.action) {
                    ExtraKeyAction.ToggleCtrl -> ctrlActive
                    ExtraKeyAction.ToggleAlt -> altActive
                    else -> false
                }

                ExtraKeyButton(
                    label = key.label,
                    active = isActive,
                    onClick = {
                        if (hapticEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        }
                        onKeyAction(key.action)
                    }
                )
            }
        }
    }
}

@Composable
private fun ExtraKeyButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(6.dp)
    val bgColor = if (active) DeckColors.Accent else DeckColors.SurfaceElevated
    val fgColor = if (active) DeckColors.OnAccent else DeckColors.Foreground
    val borderColor = if (active) DeckColors.Accent else DeckColors.Border

    Box(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 42.dp)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fgColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

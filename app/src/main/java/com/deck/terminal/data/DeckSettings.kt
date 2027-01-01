package com.deck.terminal.data

import android.content.Context

object CursorStyles {
    const val BLOCK = 0
    const val UNDERLINE = 1
    const val BAR = 2

    val all = listOf(
        BLOCK to "Блок",
        UNDERLINE to "Линия",
        BAR to "Полоска"
    )
}

data class DeckSettings(
    val fontSizeSp: Int = DEFAULT_FONT_SP,
    val cursorStyle: Int = CursorStyles.BLOCK,
    val hapticExtraKeys: Boolean = true,
    val keepScreenOn: Boolean = true,
    val smoothInput: Boolean = true
) {
    companion object {
        const val MIN_FONT_SP = 10
        const val MAX_FONT_SP = 28
        const val DEFAULT_FONT_SP = 14
    }
}

class DeckSettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): DeckSettings {
        val fontSize = prefs.getInt(KEY_FONT_SIZE, DeckSettings.DEFAULT_FONT_SP)
            .coerceIn(DeckSettings.MIN_FONT_SP, DeckSettings.MAX_FONT_SP)
        val cursorStyle = prefs.getInt(KEY_CURSOR_STYLE, CursorStyles.BLOCK)
            .takeIf { it in 0..2 } ?: CursorStyles.BLOCK
        val haptic = prefs.getBoolean(KEY_HAPTIC_EXTRA_KEYS, true)
        val keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
        val smoothInput = prefs.getBoolean(KEY_SMOOTH_INPUT, true)
        return DeckSettings(
            fontSizeSp = fontSize,
            cursorStyle = cursorStyle,
            hapticExtraKeys = haptic,
            keepScreenOn = keepScreenOn,
            smoothInput = smoothInput
        )
    }

    fun save(settings: DeckSettings) {
        prefs.edit()
            .putInt(
                KEY_FONT_SIZE,
                settings.fontSizeSp.coerceIn(DeckSettings.MIN_FONT_SP, DeckSettings.MAX_FONT_SP)
            )
            .putInt(KEY_CURSOR_STYLE, settings.cursorStyle.coerceIn(0, 2))
            .putBoolean(KEY_HAPTIC_EXTRA_KEYS, settings.hapticExtraKeys)
            .putBoolean(KEY_KEEP_SCREEN_ON, settings.keepScreenOn)
            .putBoolean(KEY_SMOOTH_INPUT, settings.smoothInput)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "deck_settings_prefs"
        private const val KEY_FONT_SIZE = "font_size_sp"
        private const val KEY_CURSOR_STYLE = "cursor_style"
        private const val KEY_HAPTIC_EXTRA_KEYS = "haptic_extra_keys"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_SMOOTH_INPUT = "smooth_input"
    }
}

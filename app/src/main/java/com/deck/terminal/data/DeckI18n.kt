package com.deck.terminal.data

import android.content.res.Resources
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

object AppLanguages {
    const val AUTO = "auto"
    const val RU = "ru"
    const val EN = "en"

    val all = listOf(AUTO, RU, EN)
}

object DeckI18n {
    var mode: String by mutableStateOf(AppLanguages.AUTO)
        private set

    fun applyMode(newMode: String) {
        mode = if (newMode in AppLanguages.all) newMode else AppLanguages.AUTO
    }

    fun isRussian(): Boolean {
        return when (mode) {
            AppLanguages.RU -> true
            AppLanguages.EN -> false
            else -> {
                val sysLocale = runCatching {
                    val locales = Resources.getSystem().configuration.locales
                    if (!locales.isEmpty) locales[0] else null
                }.getOrNull() ?: Locale.getDefault()
                sysLocale.language.equals("ru", ignoreCase = true)
            }
        }
    }

    fun isEnglish(): Boolean = !isRussian()
}

fun tr(ru: String, en: String): String = if (DeckI18n.isRussian()) ru else en

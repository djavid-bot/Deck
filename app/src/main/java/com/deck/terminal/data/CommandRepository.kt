package com.deck.terminal.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object CommandCategories {
    const val ALL = "Все"
    const val GIT = "Git"
    const val PACKAGES = "Пакеты"
    const val FILES = "Файлы"
    const val SYSTEM = "Система"

    val editable = listOf(GIT, PACKAGES, FILES, SYSTEM)
    val filters = listOf(ALL, GIT, PACKAGES, FILES, SYSTEM)
}

data class CommandMacro(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val command: String,
    val autoExecute: Boolean = true,
    val category: String = CommandCategories.SYSTEM
)

class CommandRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadCommands(): List<CommandMacro> {
        val raw = prefs.getString(KEY_COMMANDS, null)
        if (raw == null) {
            val defaults = defaultCommands()
            saveCommands(defaults)
            return defaults
        }
        return try {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val command = item.optString("command")
                    if (title.isNotEmpty() && command.isNotBlank()) {
                        val category = item.optString("category")
                            .takeIf { it in CommandCategories.editable }
                            ?: CommandCategories.SYSTEM
                        add(
                            CommandMacro(
                                id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                                title = title,
                                command = command,
                                autoExecute = item.optBoolean("autoExecute", true),
                                category = category
                            )
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            defaultCommands()
        }
    }

    fun saveCommands(commands: List<CommandMacro>) {
        val array = JSONArray()
        for (macro in commands) {
            val obj = JSONObject()
                .put("id", macro.id)
                .put("title", macro.title)
                .put("command", macro.command)
                .put("autoExecute", macro.autoExecute)
                .put("category", macro.category)
            array.put(obj)
        }
        prefs.edit().putString(KEY_COMMANDS, array.toString()).apply()
    }

    private fun defaultCommands(): List<CommandMacro> = listOf(
        // Git
        CommandMacro(
            title = "Статус Git",
            command = "git status",
            autoExecute = true,
            category = CommandCategories.GIT
        ),
        CommandMacro(
            title = "Изменения (diff)",
            command = "git --no-pager diff",
            autoExecute = true,
            category = CommandCategories.GIT
        ),
        CommandMacro(
            title = "История коммитов",
            command = "git log --oneline -n 10",
            autoExecute = true,
            category = CommandCategories.GIT
        ),
        CommandMacro(
            title = "Скачать ветку (pull)",
            command = "git pull",
            autoExecute = true,
            category = CommandCategories.GIT
        ),
        CommandMacro(
            title = "Быстрый push",
            command = "git add . && git commit -m \"update\" && git push",
            autoExecute = false,
            category = CommandCategories.GIT
        ),

        // Пакеты
        CommandMacro(
            title = "Обновить пакеты",
            command = "apt update && apt upgrade -y",
            autoExecute = true,
            category = CommandCategories.PACKAGES
        ),
        CommandMacro(
            title = "Установить пакет",
            command = "apt install -y ",
            autoExecute = false,
            category = CommandCategories.PACKAGES
        ),
        CommandMacro(
            title = "Поиск пакета",
            command = "apt search ",
            autoExecute = false,
            category = CommandCategories.PACKAGES
        ),
        CommandMacro(
            title = "Удалить пакет",
            command = "apt remove -y ",
            autoExecute = false,
            category = CommandCategories.PACKAGES
        ),

        // Файлы
        CommandMacro(
            title = "Список файлов",
            command = "ls -la",
            autoExecute = true,
            category = CommandCategories.FILES
        ),
        CommandMacro(
            title = "Дерево каталога",
            command = "tree -L 2",
            autoExecute = true,
            category = CommandCategories.FILES
        ),
        CommandMacro(
            title = "Размер папок",
            command = "du -sh * | sort -hr",
            autoExecute = true,
            category = CommandCategories.FILES
        ),
        CommandMacro(
            title = "Поиск файла",
            command = "find . -maxdepth 4 -iname ",
            autoExecute = false,
            category = CommandCategories.FILES
        ),

        // Система
        CommandMacro(
            title = "Очистить экран",
            command = "clear",
            autoExecute = true,
            category = CommandCategories.SYSTEM
        ),
        CommandMacro(
            title = "Свободное место",
            command = "df -h",
            autoExecute = true,
            category = CommandCategories.SYSTEM
        ),
        CommandMacro(
            title = "Активные процессы",
            command = "ps -ef",
            autoExecute = true,
            category = CommandCategories.SYSTEM
        ),
        CommandMacro(
            title = "Внешний IP",
            command = "curl -s ifconfig.me; echo",
            autoExecute = true,
            category = CommandCategories.SYSTEM
        )
    )

    companion object {
        private const val PREFS_NAME = "deck_commands_prefs"
        private const val KEY_COMMANDS = "commands_json"
    }
}

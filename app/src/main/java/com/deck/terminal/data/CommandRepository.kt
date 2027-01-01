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

    fun displayLabel(category: String): String = when (category) {
        ALL -> tr("Все", "All")
        GIT -> "Git"
        PACKAGES -> tr("Пакеты", "Packages")
        FILES -> tr("Файлы", "Files")
        SYSTEM -> tr("Система", "System")
        else -> category
    }
}

private val DEFAULT_COMMAND_TITLES = listOf(
    "Статус Git" to "Git status",
    "Изменения (diff)" to "Changes (diff)",
    "История коммитов" to "Commit log",
    "Скачать ветку (pull)" to "Pull branch",
    "Быстрый push" to "Quick push",
    "Обновить пакеты" to "Upgrade packages",
    "Установить пакет" to "Install package",
    "Поиск пакета" to "Search package",
    "Удалить пакет" to "Remove package",
    "Список файлов" to "List files",
    "Дерево каталога" to "Directory tree",
    "Размер папок" to "Folder sizes",
    "Поиск файла" to "Find file",
    "Очистить экран" to "Clear screen",
    "Свободное место" to "Disk space",
    "Активные процессы" to "Active processes",
    "Внешний IP" to "External IP"
)

data class CommandMacro(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val command: String,
    val autoExecute: Boolean = true,
    val category: String = CommandCategories.SYSTEM
)

fun CommandMacro.displayTitle(): String {
    val pair = DEFAULT_COMMAND_TITLES.firstOrNull { (ru, en) -> title == ru || title == en }
    return if (pair != null) tr(pair.first, pair.second) else title
}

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
            buildList<CommandMacro>(array.length()) {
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
        CommandMacro(title = tr("Статус Git", "Git status"), command = "git status", autoExecute = true, category = CommandCategories.GIT),
        CommandMacro(title = tr("Изменения (diff)", "Changes (diff)"), command = "git --no-pager diff", autoExecute = true, category = CommandCategories.GIT),
        CommandMacro(title = tr("История коммитов", "Commit log"), command = "git log --oneline -n 10", autoExecute = true, category = CommandCategories.GIT),
        CommandMacro(title = tr("Скачать ветку (pull)", "Pull branch"), command = "git pull", autoExecute = true, category = CommandCategories.GIT),
        CommandMacro(title = tr("Быстрый push", "Quick push"), command = "git add . && git commit -m \"update\" && git push", autoExecute = false, category = CommandCategories.GIT),
        CommandMacro(title = tr("Обновить пакеты", "Upgrade packages"), command = "apt update && apt upgrade -y", autoExecute = true, category = CommandCategories.PACKAGES),
        CommandMacro(title = tr("Установить пакет", "Install package"), command = "apt install -y ", autoExecute = false, category = CommandCategories.PACKAGES),
        CommandMacro(title = tr("Поиск пакета", "Search package"), command = "apt search ", autoExecute = false, category = CommandCategories.PACKAGES),
        CommandMacro(title = tr("Удалить пакет", "Remove package"), command = "apt remove -y ", autoExecute = false, category = CommandCategories.PACKAGES),
        CommandMacro(title = tr("Список файлов", "List files"), command = "ls -la", autoExecute = true, category = CommandCategories.FILES),
        CommandMacro(title = tr("Дерево каталога", "Directory tree"), command = "tree -L 2", autoExecute = true, category = CommandCategories.FILES),
        CommandMacro(title = tr("Размер папок", "Folder sizes"), command = "du -sh * | sort -hr", autoExecute = true, category = CommandCategories.FILES),
        CommandMacro(title = tr("Поиск файла", "Find file"), command = "find . -maxdepth 4 -iname ", autoExecute = false, category = CommandCategories.FILES),
        CommandMacro(title = tr("Очистить экран", "Clear screen"), command = "clear", autoExecute = true, category = CommandCategories.SYSTEM),
        CommandMacro(title = tr("Свободное место", "Disk space"), command = "df -h", autoExecute = true, category = CommandCategories.SYSTEM),
        CommandMacro(title = tr("Активные процессы", "Active processes"), command = "ps -ef", autoExecute = true, category = CommandCategories.SYSTEM),
        CommandMacro(title = tr("Внешний IP", "External IP"), command = "curl -s ifconfig.me; echo", autoExecute = true, category = CommandCategories.SYSTEM)
    )

    companion object {
        private const val PREFS_NAME = "deck_commands_prefs"
        private const val KEY_COMMANDS = "commands_json"
    }
}

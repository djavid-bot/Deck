package com.deck.terminal.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class CommandMacro(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val command: String,
    val autoExecute: Boolean = true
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
                        add(
                            CommandMacro(
                                id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                                title = title,
                                command = command,
                                autoExecute = item.optBoolean("autoExecute", true)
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
            array.put(obj)
        }
        prefs.edit().putString(KEY_COMMANDS, array.toString()).apply()
    }

    private fun defaultCommands(): List<CommandMacro> = listOf(
        CommandMacro(
            title = "Обновить пакеты",
            command = "apt update && apt upgrade -y",
            autoExecute = true
        ),
        CommandMacro(
            title = "Установить пакет",
            command = "apt install -y ",
            autoExecute = false
        ),
        CommandMacro(
            title = "Статус Git",
            command = "git status",
            autoExecute = true
        ),
        CommandMacro(
            title = "История коммитов",
            command = "git log --oneline -n 10",
            autoExecute = true
        ),
        CommandMacro(
            title = "Быстрый push",
            command = "git add . && git commit -m \"update\" && git push",
            autoExecute = false
        ),
        CommandMacro(
            title = "Список файлов",
            command = "ls -la",
            autoExecute = true
        ),
        CommandMacro(
            title = "Очистить экран",
            command = "clear",
            autoExecute = true
        )
    )

    companion object {
        private const val PREFS_NAME = "deck_commands_prefs"
        private const val KEY_COMMANDS = "commands_json"
    }
}

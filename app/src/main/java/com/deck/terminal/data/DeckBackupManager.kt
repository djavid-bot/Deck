package com.deck.terminal.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class BackupStats(
    val commandsCount: Int,
    val sshCount: Int
)

data class BackupRestoreResult(
    val settings: DeckSettings,
    val commandsCount: Int,
    val sshCount: Int
)

fun defaultBackupFileName(): String {
    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
    return "deck-backup-$stamp.json"
}

fun exportDeckBackup(context: Context, uri: Uri): Result<BackupStats> = runCatching {
    val appCtx = context.applicationContext
    val settings = DeckSettingsRepository(appCtx).load()
    val commands = CommandRepository(appCtx).loadCommands()
    val sshProfiles = SshProfileRepository(appCtx).load()

    val root = JSONObject().apply {
        put("app", "Deck")
        put("formatVersion", 1)
        put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))
        put(
            "settings",
            JSONObject().apply {
                put("fontSizeSp", settings.fontSizeSp)
                put("cursorStyle", settings.cursorStyle)
                put("hapticExtraKeys", settings.hapticExtraKeys)
                put("keepScreenOn", settings.keepScreenOn)
                put("smoothInput", settings.smoothInput)
                put("language", settings.language)
            }
        )
        put(
            "commands",
            JSONArray().apply {
                commands.forEach { macro ->
                    put(
                        JSONObject().apply {
                            put("id", macro.id)
                            put("title", macro.title)
                            put("command", macro.command)
                            put("autoExecute", macro.autoExecute)
                            put("category", macro.category)
                        }
                    )
                }
            }
        )
        put(
            "sshProfiles",
            JSONArray().apply {
                sshProfiles.forEach { profile ->
                    put(
                        JSONObject().apply {
                            put("id", profile.id)
                            put("name", profile.name)
                            put("host", profile.host)
                            put("user", profile.user)
                            put("port", profile.port)
                            put("keyPath", profile.keyPath)
                            put("extraArgs", profile.extraArgs)
                        }
                    )
                }
            }
        )
    }

    val payload = root.toString(2).toByteArray(Charsets.UTF_8)
    val stream = context.contentResolver.openOutputStream(uri)
        ?: error(tr("Не удалось открыть файл для записи", "Failed to open file for writing"))
    stream.use { it.write(payload) }

    BackupStats(commandsCount = commands.size, sshCount = sshProfiles.size)
}

fun importDeckBackup(context: Context, uri: Uri): Result<BackupRestoreResult> = runCatching {
    val stream = context.contentResolver.openInputStream(uri)
        ?: error(tr("Не удалось открыть файл бэкапа", "Failed to open backup file"))
    val raw = stream.use { it.readBytes().toString(Charsets.UTF_8) }
    val root = JSONObject(raw)

    val appCtx = context.applicationContext
    val settingsRepo = DeckSettingsRepository(appCtx)
    val currentSettings = settingsRepo.load()
    val settingsObj = root.optJSONObject("settings")
    val restoredSettings = if (settingsObj != null) {
        val lang = settingsObj.optString("language", currentSettings.language)
            .takeIf { it in AppLanguages.all } ?: currentSettings.language
        DeckSettings(
            fontSizeSp = settingsObj.optInt("fontSizeSp", currentSettings.fontSizeSp)
                .coerceIn(DeckSettings.MIN_FONT_SP, DeckSettings.MAX_FONT_SP),
            cursorStyle = settingsObj.optInt("cursorStyle", currentSettings.cursorStyle)
                .coerceIn(0, 2),
            hapticExtraKeys = settingsObj.optBoolean("hapticExtraKeys", currentSettings.hapticExtraKeys),
            keepScreenOn = settingsObj.optBoolean("keepScreenOn", currentSettings.keepScreenOn),
            smoothInput = settingsObj.optBoolean("smoothInput", currentSettings.smoothInput),
            language = lang
        )
    } else {
        currentSettings
    }

    val commandsArr = root.optJSONArray("commands")
    val restoredCommands: List<CommandMacro>? = if (commandsArr != null) {
        buildList<CommandMacro>(commandsArr.length()) {
            for (i in 0 until commandsArr.length()) {
                val obj = commandsArr.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                val command = obj.optString("command")
                if (title.isNotEmpty() && command.isNotBlank()) {
                    val category = obj.optString("category")
                        .takeIf { it in CommandCategories.editable }
                        ?: CommandCategories.SYSTEM
                    add(
                        CommandMacro(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            title = title,
                            command = command,
                            autoExecute = obj.optBoolean("autoExecute", true),
                            category = category
                        )
                    )
                }
            }
        }
    } else {
        null
    }

    val sshArr = root.optJSONArray("sshProfiles")
    val restoredSsh: List<SshProfile>? = if (sshArr != null) {
        buildList<SshProfile>(sshArr.length()) {
            for (i in 0 until sshArr.length()) {
                val obj = sshArr.optJSONObject(i) ?: continue
                val host = obj.optString("host").trim()
                if (host.isEmpty()) continue
                add(
                    SshProfile(
                        id = obj.optString("id").trim().ifEmpty { UUID.randomUUID().toString() },
                        name = obj.optString("name").trim().ifEmpty { host },
                        host = host,
                        user = obj.optString("user").trim(),
                        port = obj.optInt("port", 22).coerceIn(1, 65535),
                        keyPath = obj.optString("keyPath").trim(),
                        extraArgs = obj.optString("extraArgs").trim()
                    )
                )
            }
        }
    } else {
        null
    }

    if (settingsObj == null && restoredCommands == null && restoredSsh == null) {
        error(tr("Файл не похож на бэкап Deck", "File does not look like a Deck backup"))
    }

    settingsRepo.save(restoredSettings)
    val cmdRepo = CommandRepository(appCtx)
    val finalCmdCount = if (restoredCommands != null) {
        cmdRepo.saveCommands(restoredCommands)
        restoredCommands.size
    } else {
        cmdRepo.loadCommands().size
    }

    val sshRepo = SshProfileRepository(appCtx)
    val finalSshCount = if (restoredSsh != null) {
        sshRepo.save(restoredSsh)
        restoredSsh.size
    } else {
        sshRepo.load().size
    }

    BackupRestoreResult(
        settings = restoredSettings,
        commandsCount = finalCmdCount,
        sshCount = finalSshCount
    )
}

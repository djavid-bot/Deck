package com.deck.terminal.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SshProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val user: String = "root",
    val port: Int = 22,
    val keyPath: String = "",
    val extraArgs: String = ""
)

class SshProfileRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<SshProfile> {
        val raw = prefs.getString(KEY_PROFILES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val host = obj.optString("host").trim()
                    if (host.isEmpty()) continue
                    val name = obj.optString("name").trim().ifEmpty { host }
                    val user = obj.optString("user").trim()
                    val port = obj.optInt("port", 22).coerceIn(1, 65535)
                    val keyPath = obj.optString("keyPath").trim()
                    val extraArgs = obj.optString("extraArgs").trim()
                    val id = obj.optString("id").trim().ifEmpty { UUID.randomUUID().toString() }
                    add(
                        SshProfile(
                            id = id,
                            name = name,
                            host = host,
                            user = user,
                            port = port,
                            keyPath = keyPath,
                            extraArgs = extraArgs
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(profiles: List<SshProfile>) {
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(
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
        prefs.edit().putString(KEY_PROFILES, array.toString()).apply()
    }

    fun upsert(profile: SshProfile): List<SshProfile> {
        val current = load().toMutableList()
        val index = current.indexOfFirst { it.id == profile.id }
        if (index >= 0) {
            current[index] = profile
        } else {
            current.add(0, profile)
        }
        save(current)
        return current
    }

    fun delete(id: String): List<SshProfile> {
        val updated = load().filterNot { it.id == id }
        save(updated)
        return updated
    }

    companion object {
        private const val PREFS_NAME = "deck_ssh_prefs"
        private const val KEY_PROFILES = "profiles_json"
    }
}

fun buildSshCommand(profile: SshProfile): String {
    val parts = mutableListOf("ssh")
    if (profile.port in 1..65535 && profile.port != 22) {
        parts.add("-p")
        parts.add(profile.port.toString())
    }
    val key = profile.keyPath.trim()
    if (key.isNotEmpty()) {
        parts.add("-i")
        parts.add(formatShellPath(key))
    }
    val extra = profile.extraArgs.trim()
    if (extra.isNotEmpty()) {
        parts.add(extra)
    }
    val target = if (profile.user.isNotBlank()) {
        "${profile.user.trim()}@${profile.host.trim()}"
    } else {
        profile.host.trim()
    }
    parts.add(shellQuote(target))
    return parts.joinToString(" ")
}

fun isOpenSshInstalled(filesDir: File): Boolean {
    val sshBin = File(filesDir, "usr/bin/ssh")
    return sshBin.isFile && sshBin.canExecute()
}

fun findPublicSshKeyFile(homeDir: File): File? {
    val sshDir = File(homeDir, ".ssh")
    if (!sshDir.isDirectory) return null
    val preferred = listOf("id_ed25519.pub", "id_rsa.pub", "id_ecdsa.pub")
    preferred.forEach { name ->
        val file = File(sshDir, name)
        if (file.isFile && file.canRead()) return file
    }
    return sshDir.listFiles()
        ?.firstOrNull { it.isFile && it.name.endsWith(".pub") && it.canRead() }
}

fun listPrivateSshKeyPaths(homeDir: File): List<String> {
    val sshDir = File(homeDir, ".ssh")
    if (!sshDir.isDirectory) return emptyList()
    val ignored = setOf("config", "known_hosts", "known_hosts.old", "authorized_keys")
    return sshDir.listFiles()
        .orEmpty()
        .asSequence()
        .filter { it.isFile && !it.name.endsWith(".pub") && it.name !in ignored }
        .map { "~/.ssh/${it.name}" }
        .sorted()
        .toList()
}

private fun formatShellPath(path: String): String {
    return if (path.startsWith("~/")) {
        val rest = path.removePrefix("~/")
        "\"\$HOME/\"${shellQuote(rest)}"
    } else {
        shellQuote(path)
    }
}

private fun shellQuote(value: String): String {
    return "'${value.replace("'", "'\\''")}'"
}

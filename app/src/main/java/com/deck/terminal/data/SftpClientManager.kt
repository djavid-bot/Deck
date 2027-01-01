package com.deck.terminal.data

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.Properties

private const val SFTP_MAX_EDIT_BYTES = 512L * 1024L

data class RemoteFileEntry(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val modifiedMillis: Long,
    val permissionsText: String
)

class DeckSftpSession(
    private val session: Session,
    private val channel: ChannelSftp
) {
    val isConnected: Boolean
        get() = session.isConnected && channel.isConnected

    @Synchronized
    fun pwd(): String = runCatching { channel.pwd() }.getOrDefault("/")

    @Synchronized
    fun listDir(remotePath: String, showHidden: Boolean): Result<List<RemoteFileEntry>> = runCatching {
        val rawVector = channel.ls(remotePath)
        val result = mutableListOf<RemoteFileEntry>()
        for (item in rawVector) {
            val entry = item as? ChannelSftp.LsEntry ?: continue
            val name = entry.filename ?: continue
            if (name == "." || name == "..") continue
            if (!showHidden && name.startsWith(".")) continue
            val attrs = entry.attrs
            val isDir = attrs?.isDir == true
            result.add(
                RemoteFileEntry(
                    name = name,
                    fullPath = joinRemotePath(remotePath, name),
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else (attrs?.size ?: 0L),
                    modifiedMillis = (attrs?.mTime?.toLong() ?: 0L) * 1000L,
                    permissionsText = attrs?.permissionsString.orEmpty()
                )
            )
        }
        result.sortedWith(
            compareByDescending<RemoteFileEntry> { it.isDirectory }
                .thenBy { it.name.lowercase(Locale.US) }
        )
    }

    @Synchronized
    fun readTextFile(remotePath: String): Result<String> = runCatching {
        val attrs = channel.stat(remotePath)
        if (attrs.isDir) error(tr("Это папка, а не файл", "This is a folder, not a file"))
        if (attrs.size > SFTP_MAX_EDIT_BYTES) {
            error(
                tr(
                    "Файл слишком большой для редактора (${formatFileSize(attrs.size)}, лимит 512 КБ)",
                    "File is too large for editor (${formatFileSize(attrs.size)}, 512 KB limit)"
                )
            )
        }
        val baos = ByteArrayOutputStream()
        channel.get(remotePath, baos)
        val bytes = baos.toByteArray()
        val limit = minOf(bytes.size, 4096)
        for (i in 0 until limit) {
            if (bytes[i] == 0.toByte()) {
                error(tr("Бинарный файл нельзя открыть в текстовом редакторе", "Binary files cannot be opened in the text editor"))
            }
        }
        bytes.toString(Charsets.UTF_8)
    }

    @Synchronized
    fun writeTextFile(remotePath: String, content: String): Result<Unit> = runCatching {
        channel.put(ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)), remotePath, ChannelSftp.OVERWRITE)
    }

    @Synchronized
    fun createEmptyFile(remotePath: String): Result<Unit> = runCatching {
        channel.put(ByteArrayInputStream(ByteArray(0)), remotePath, ChannelSftp.OVERWRITE)
    }

    @Synchronized
    fun createDirectory(remotePath: String): Result<Unit> = runCatching { channel.mkdir(remotePath) }

    @Synchronized
    fun rename(oldPath: String, newPath: String): Result<Unit> = runCatching { channel.rename(oldPath, newPath) }

    @Synchronized
    fun delete(entry: RemoteFileEntry): Result<Unit> = runCatching {
        if (entry.isDirectory) deleteDirRecursive(entry.fullPath) else channel.rm(entry.fullPath)
    }

    private fun deleteDirRecursive(dirPath: String) {
        val rawVector = channel.ls(dirPath)
        for (item in rawVector) {
            val child = item as? ChannelSftp.LsEntry ?: continue
            val name = child.filename ?: continue
            if (name == "." || name == "..") continue
            val childPath = joinRemotePath(dirPath, name)
            if (child.attrs?.isDir == true) deleteDirRecursive(childPath) else channel.rm(childPath)
        }
        channel.rmdir(dirPath)
    }

    @Synchronized
    fun close() {
        runCatching { channel.disconnect() }
        runCatching { session.disconnect() }
    }
}

fun hasUsableSshKey(profile: SshProfile, homeDir: File): Boolean = resolveCandidateKeys(profile, homeDir).isNotEmpty()

fun connectSftp(
    profile: SshProfile,
    homeDir: File,
    password: String? = null,
    keyPassphrase: String? = null
): Result<DeckSftpSession> = runCatching {
    val host = profile.host.trim()
    if (host.isEmpty()) error(tr("Не указан адрес сервера", "Server host is required"))
    val user = profile.user.trim().ifEmpty { "root" }
    val port = profile.port.coerceIn(1, 65535)

    val jsch = JSch()
    val passBytes = keyPassphrase?.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
    resolveCandidateKeys(profile, homeDir).forEach { keyFile ->
        runCatching {
            if (passBytes != null) jsch.addIdentity(keyFile.absolutePath, passBytes)
            else jsch.addIdentity(keyFile.absolutePath)
        }
    }

    val session = jsch.getSession(user, host, port)
    val cleanPassword = password?.takeIf { it.isNotEmpty() }
    if (cleanPassword != null) session.setPassword(cleanPassword)
    session.userInfo = SftpPasswordUserInfo(cleanPassword, keyPassphrase)

    val config = Properties().apply {
        put("StrictHostKeyChecking", "no")
        put("PreferredAuthentications", "publickey,password,keyboard-interactive")
    }
    session.setConfig(config)
    session.connect(15_000)

    val channel = session.openChannel("sftp") as? ChannelSftp
        ?: run {
            session.disconnect()
            error(tr("Сервер не поддерживает SFTP", "Server does not support SFTP"))
        }
    try {
        channel.connect(15_000)
    } catch (t: Throwable) {
        runCatching { channel.disconnect() }
        runCatching { session.disconnect() }
        throw t
    }
    DeckSftpSession(session, channel)
}

fun joinRemotePath(dir: String, name: String): String {
    val cleanDir = dir.trimEnd('/')
    return if (cleanDir.isEmpty()) "/$name" else "$cleanDir/$name"
}

fun parentRemotePath(path: String): String? {
    val clean = path.trimEnd('/')
    if (clean.isEmpty() || clean == "/") return null
    val idx = clean.lastIndexOf('/')
    return if (idx <= 0) "/" else clean.substring(0, idx)
}

private fun resolveCandidateKeys(profile: SshProfile, homeDir: File): List<File> {
    val explicit = profile.keyPath.trim()
    if (explicit.isNotEmpty()) {
        val resolved = if (explicit.startsWith("~/")) File(homeDir, explicit.removePrefix("~/")) else File(explicit)
        return if (resolved.isFile && resolved.canRead()) listOf(resolved) else emptyList()
    }
    val sshDir = File(homeDir, ".ssh")
    if (!sshDir.isDirectory) return emptyList()
    return listOf("id_ed25519", "id_rsa", "id_ecdsa")
        .map { File(sshDir, it) }
        .filter { it.isFile && it.canRead() }
}

private class SftpPasswordUserInfo(
    private val pass: String?,
    private val phrase: String?
) : UserInfo, UIKeyboardInteractive {
    override fun getPassphrase(): String? = phrase
    override fun getPassword(): String? = pass
    override fun promptPassword(message: String?): Boolean = !pass.isNullOrEmpty()
    override fun promptPassphrase(message: String?): Boolean = !phrase.isNullOrEmpty()
    override fun promptYesNo(message: String?): Boolean = true
    override fun showMessage(message: String?) {}
    override fun promptKeyboardInteractive(
        destination: String?,
        name: String?,
        instruction: String?,
        prompt: Array<out String>?,
        echo: BooleanArray?
    ): Array<String>? {
        val p = pass ?: return null
        val count = prompt?.size ?: return null
        return Array(count) { p }
    }
}

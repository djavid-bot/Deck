package com.deck.terminal.data

import android.content.Context
import android.content.Intent
import android.system.Os
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_EDITABLE_BYTES = 512L * 1024L
private val SCRIPT_EXTENSIONS = setOf("sh", "bash", "zsh", "py", "js", "mjs", "cjs", "rb", "pl")

data class FileEntry(
    val file: File,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val isExecutable: Boolean = false
)

fun loadDirectoryEntries(dir: File, showHidden: Boolean): List<FileEntry> {
    val children = dir.listFiles() ?: return emptyList()
    return children
        .asSequence()
        .filter { showHidden || !it.name.startsWith(".") }
        .map { file ->
            val isDir = file.isDirectory
            FileEntry(
                file = file,
                name = file.name,
                isDirectory = isDir,
                sizeBytes = if (isDir) 0L else file.length(),
                lastModified = file.lastModified(),
                isExecutable = !isDir && file.canExecute()
            )
        }
        .sortedWith(
            compareByDescending<FileEntry> { it.isDirectory }
                .thenBy { it.name.lowercase(Locale.US) }
        )
        .toList()
}

fun readTextFileSafe(file: File): Result<String> = runCatching {
    if (!file.isFile || !file.canRead()) error(tr("Нет доступа к файлу", "Cannot access file"))
    val len = file.length()
    if (len > MAX_EDITABLE_BYTES) {
        error(tr("Файл слишком большой для редактора (${formatFileSize(len)}, лимит 512 КБ)", "File is too large for editor (${formatFileSize(len)}, 512 KB limit)"))
    }
    val bytes = file.readBytes()
    val sampleLimit = minOf(bytes.size, 4096)
    for (i in 0 until sampleLimit) {
        if (bytes[i] == 0.toByte()) {
            error(tr("Бинарный файл нельзя открыть в текстовом редакторе", "Binary files cannot be opened in the text editor"))
        }
    }
    bytes.toString(Charsets.UTF_8)
}

fun isRunnableFile(file: File): Boolean {
    if (!file.isFile) return false
    val ext = file.extension.lowercase(Locale.US)
    return ext in SCRIPT_EXTENSIONS || file.canExecute()
}

fun buildTerminalCdCommand(dir: File, filesRoot: File): String {
    val mappedPath = mapToTerminalPath(dir, filesRoot)
    return "cd ${quoteShellArg(mappedPath)}"
}

fun buildTerminalRunCommand(file: File, filesRoot: File): String {
    val parentDir = file.parentFile ?: filesRoot
    val mappedDir = mapToTerminalPath(parentDir, filesRoot)
    val quotedName = quoteShellArg(file.name)
    val ext = file.extension.lowercase(Locale.US)
    val runner = when (ext) {
        "sh", "bash" -> "bash $quotedName"
        "zsh" -> "zsh $quotedName"
        "py" -> "python3 $quotedName"
        "js", "mjs", "cjs" -> "node $quotedName"
        "rb" -> "ruby $quotedName"
        "pl" -> "perl $quotedName"
        else -> "./$quotedName"
    }
    return "cd ${quoteShellArg(mappedDir)} &&$runner"
}

fun toggleFileExecutable(file: File, enable: Boolean): Result<Boolean> = runCatching {
    if (!file.isFile) error(tr("Права +x можно менять только у файлов", "Only files can toggle +x permission"))
    val path = file.absolutePath
    val mode = runCatching { Os.stat(path).st_mode and 0xFFF }.getOrNull()
    if (mode != null) {
        val nextMode = if (enable) mode or 0x49 else mode and 0x49.inv()
        runCatching { Os.chmod(path, nextMode) }
    } else {
        file.setExecutable(enable, false)
    }
    val actual = file.canExecute()
    if (actual != enable) {
        error(tr("В этой папке (например /sdcard) нельзя менять +x", "Cannot toggle +x in this folder (e.g. /sdcard)"))
    }
    actual
}

fun shareFile(context: Context, file: File): Result<Unit> = runCatching {
    if (!file.isFile || !file.canRead()) error(tr("Нет доступа к файлу", "Cannot access file"))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val ext = file.extension.lowercase(Locale.US)
    val mimeType = when (ext) {
        "sh", "bash", "zsh", "py", "kt", "kts", "java", "js", "ts",
        "json", "yml", "yaml", "toml", "md", "log", "conf", "ini", "env" -> "text/plain"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, file.name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(sendIntent, tr("Поделиться: ${file.name}", "Share: ${file.name}")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

fun formatDisplayPath(target: File, homeDir: File, filesRoot: File): String {
    val targetPath = runCatching { target.canonicalPath }.getOrDefault(target.absolutePath)
    val homePath = runCatching { homeDir.canonicalPath }.getOrDefault(homeDir.absolutePath)
    val rootPath = runCatching { filesRoot.canonicalPath }.getOrDefault(filesRoot.absolutePath)
    val sdPath = runCatching { getSdCardDir().canonicalPath }.getOrDefault(getSdCardDir().absolutePath)
    return when {
        targetPath == homePath -> "~"
        targetPath.startsWith(homePath + File.separator) -> "~/" + targetPath.removePrefix(homePath + File.separator)
        targetPath == sdPath -> "/sdcard"
        targetPath.startsWith(sdPath + File.separator) -> "/sdcard/" + targetPath.removePrefix(sdPath + File.separator)
        targetPath == rootPath -> "files"
        targetPath.startsWith(rootPath + File.separator) -> targetPath.removePrefix(rootPath + File.separator)
        else -> targetPath
    }
}

fun isSameFile(a: File, b: File): Boolean {
    val ap = runCatching { a.canonicalPath }.getOrDefault(a.absolutePath)
    val bp = runCatching { b.canonicalPath }.getOrDefault(b.absolutePath)
    return ap == bp
}

fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

fun formatShortDate(millis: Long): String {
    if (millis <= 0L) return ""
    return SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date(millis))
}

private fun mapToTerminalPath(target: File, filesRoot: File): String {
    val root = runCatching { filesRoot.canonicalFile }.getOrElse { filesRoot.absoluteFile }
    val resolved = runCatching { target.canonicalFile }.getOrElse { target.absoluteFile }
    return if (resolved.path == root.path || resolved.path.startsWith(root.path + File.separator)) {
        val rel = resolved.relativeTo(root).path
        if (rel.isEmpty()) "/data/data/com.termux/files" else "/data/data/com.termux/files/$rel"
    } else {
        resolved.absolutePath
    }
}

private fun quoteShellArg(value: String): String = "'${value.replace("'", "'\\''")}'"

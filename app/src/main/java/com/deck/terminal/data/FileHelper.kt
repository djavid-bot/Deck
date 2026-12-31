package com.deck.terminal.data

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_EDITABLE_BYTES = 512L * 1024L

data class FileEntry(
    val file: File,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long
)

fun loadDirectoryEntries(dir: File, showHidden: Boolean): List<FileEntry> {
    val children = dir.listFiles() ?: return emptyList()
    return children
        .asSequence()
        .filter { showHidden || !it.name.startsWith(".") }
        .map { file ->
            FileEntry(
                file = file,
                name = file.name,
                isDirectory = file.isDirectory,
                sizeBytes = if (file.isDirectory) 0L else file.length(),
                lastModified = file.lastModified()
            )
        }
        .sortedWith(
            compareByDescending<FileEntry> { it.isDirectory }
                .thenBy { it.name.lowercase(Locale.US) }
        )
        .toList()
}

fun readTextFileSafe(file: File): Result<String> = runCatching {
    if (!file.isFile || !file.canRead()) error("Нет доступа к файлу")
    val len = file.length()
    if (len > MAX_EDITABLE_BYTES) {
        error("Файл слишком большой для редактора (${formatFileSize(len)}, лимит 512 КБ)")
    }
    val bytes = file.readBytes()
    val sampleLimit = minOf(bytes.size, 4096)
    for (i in 0 until sampleLimit) {
        if (bytes[i] == 0.toByte()) {
            error("Бинарный файл нельзя открыть в текстовом редакторе")
        }
    }
    bytes.toString(Charsets.UTF_8)
}

fun buildTerminalCdCommand(dir: File, filesRoot: File): String {
    val root = runCatching { filesRoot.canonicalFile }.getOrElse { filesRoot.absoluteFile }
    val target = runCatching { dir.canonicalFile }.getOrElse { dir.absoluteFile }
    val mappedPath = if (target.path == root.path || target.path.startsWith(root.path + File.separator)) {
        val rel = target.relativeTo(root).path
        if (rel.isEmpty()) "/data/data/com.termux/files" else "/data/data/com.termux/files/$rel"
    } else {
        target.absolutePath
    }
    val escaped = mappedPath.replace("'", "'\\''")
    return "cd '$escaped'"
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

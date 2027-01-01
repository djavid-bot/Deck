package com.deck.terminal.data

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class ClipboardOp {
    COPY,
    MOVE
}

data class FileClipboardItem(
    val source: File,
    val op: ClipboardOp
)

private val TAR_SUFFIXES = listOf(".tar.gz", ".tgz", ".tar.bz2", ".tbz2", ".tar.xz", ".txz", ".tar")

fun isZipLikeFile(file: File): Boolean {
    if (!file.isFile) return false
    val ext = file.extension.lowercase(Locale.US)
    return ext == "zip" || ext == "jar"
}

fun isArchiveFile(file: File): Boolean {
    if (!file.isFile) return false
    if (isZipLikeFile(file)) return true
    val lower = file.name.lowercase(Locale.US)
    return TAR_SUFFIXES.any { lower.endsWith(it) }
}

fun copyOrMoveEntry(source: File, targetDir: File, op: ClipboardOp): Result<File> = runCatching {
    if (!source.exists()) error(tr("Исходный файл уже не существует", "Source file no longer exists"))
    if (!targetDir.isDirectory || !targetDir.canWrite()) error(tr("Нет прав на запись в эту папку", "No write permission for this folder"))

    val srcCanon = runCatching { source.canonicalFile }.getOrElse { source.absoluteFile }
    val dirCanon = runCatching { targetDir.canonicalFile }.getOrElse { targetDir.absoluteFile }

    if (op == ClipboardOp.MOVE && srcCanon.parentFile?.path == dirCanon.path) {
        error(tr("Элемент уже находится в этой папке", "Item is already in this folder"))
    }
    if (srcCanon.isDirectory && (dirCanon.path == srcCanon.path || dirCanon.path.startsWith(srcCanon.path + File.separator))) {
        error(tr("Нельзя вставить папку внутрь самой себя", "Cannot paste a folder inside itself"))
    }

    val dest = resolveUniqueDestination(targetDir, source.name, isDir = source.isDirectory)

    if (op == ClipboardOp.MOVE) {
        if (source.renameTo(dest)) return@runCatching dest
        copyRecursive(source, dest)
        if (!source.deleteRecursively()) {
            error(tr("Скопировано, но не удалось удалить исходник", "Copied, but failed to delete original"))
        }
    } else {
        copyRecursive(source, dest)
    }
    dest
}

fun compressToZip(source: File, targetDir: File): Result<File> = runCatching {
    if (!source.exists()) error(tr("Файл не найден", "File not found"))
    if (!targetDir.isDirectory || !targetDir.canWrite()) error(tr("Нет прав на запись в эту папку", "No write permission for this folder"))

    val zipDest = resolveUniqueDestination(targetDir, "${source.name}.zip", isDir = false)
    ZipOutputStream(BufferedOutputStream(FileOutputStream(zipDest))).use { zos ->
        writeZipEntryRecursive(source, source.name, zos)
    }
    zipDest
}

fun extractZipFile(archive: File, targetDir: File): Result<File> = runCatching {
    if (!archive.isFile || !archive.canRead()) error(tr("Нет доступа к архиву", "Cannot access archive"))
    if (!targetDir.isDirectory || !targetDir.canWrite()) error(tr("Нет прав на запись в эту папку", "No write permission for this folder"))

    val baseName = archive.nameWithoutExtension.ifBlank { "extracted" }
    val outDir = resolveUniqueDestination(targetDir, baseName, isDir = true)
    if (!outDir.mkdirs()) error(tr("Не удалось создать папку для распаковки", "Failed to create extraction folder"))

    val outCanon = outDir.canonicalPath
    val buffer = ByteArray(65536)

    ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zis ->
        var entry: ZipEntry? = zis.nextEntry
        while (entry != null) {
            val outFile = File(outDir, entry.name)
            val fileCanon = outFile.canonicalPath
            if (fileCanon != outCanon && !fileCanon.startsWith(outCanon + File.separator)) {
                error(tr("Небезопасный путь внутри архива: ${entry.name}", "Unsafe path inside archive: ${entry.name}"))
            }
            if (entry.isDirectory) {
                outFile.mkdirs()
            } else {
                outFile.parentFile?.mkdirs()
                BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                    while (true) {
                        val read = zis.read(buffer)
                        if (read <= 0) break
                        bos.write(buffer, 0, read)
                    }
                }
            }
            zis.closeEntry()
            entry = zis.nextEntry
        }
    }
    outDir
}

fun buildTerminalExtractCommand(archive: File, filesRoot: File): String {
    val parent = archive.parentFile ?: filesRoot
    val mappedDir = mapFileToTerminalPath(parent, filesRoot)
    val folderName = stripArchiveSuffix(archive.name).ifBlank { "extracted" }
    return "cd ${quoteArg(mappedDir)} && mkdir -p${quoteArg(folderName)} && tar -xf ${quoteArg(archive.name)} -C${quoteArg(folderName)}"
}

private fun stripArchiveSuffix(name: String): String {
    val lower = name.lowercase(Locale.US)
    for (suffix in TAR_SUFFIXES) {
        if (lower.endsWith(suffix)) return name.dropLast(suffix.length)
    }
    return name.substringBeforeLast('.', name)
}

private fun resolveUniqueDestination(dir: File, desiredName: String, isDir: Boolean): File {
    val direct = File(dir, desiredName)
    if (!direct.exists()) return direct

    val dotIdx = if (!isDir) desiredName.lastIndexOf('.') else -1
    val base = if (dotIdx > 0) desiredName.substring(0, dotIdx) else desiredName
    val ext = if (dotIdx > 0) desiredName.substring(dotIdx) else ""

    var counter = 2
    while (counter < 1000) {
        val candidate = File(dir, "$base ($counter)$ext")
        if (!candidate.exists()) return candidate
        counter++
    }
    error(tr("Слишком много копий файла $desiredName", "Too many copies of $desiredName"))
}

private fun copyRecursive(src: File, dst: File) {
    if (src.isDirectory) {
        if (!dst.exists() && !dst.mkdirs()) {
            error(tr("Не удалось создать папку ${dst.name}", "Failed to create folder ${dst.name}"))
        }
        src.listFiles()?.forEach { child -> copyRecursive(child, File(dst, child.name)) }
    } else {
        dst.parentFile?.mkdirs()
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { output ->
                val buf = ByteArray(65536)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    output.write(buf, 0, read)
                }
            }
        }
        if (src.canExecute()) runCatching { dst.setExecutable(true, false) }
    }
}

private fun writeZipEntryRecursive(file: File, entryName: String, zos: ZipOutputStream) {
    if (file.isDirectory) {
        val dirEntry = if (entryName.endsWith("/")) entryName else "$entryName/"
        zos.putNextEntry(ZipEntry(dirEntry))
        zos.closeEntry()
        file.listFiles()?.forEach { child -> writeZipEntryRecursive(child, "$dirEntry${child.name}", zos) }
    } else {
        zos.putNextEntry(ZipEntry(entryName))
        BufferedInputStream(FileInputStream(file)).use { bis ->
            val buf = ByteArray(65536)
            while (true) {
                val read = bis.read(buf)
                if (read <= 0) break
                zos.write(buf, 0, read)
            }
        }
        zos.closeEntry()
    }
}

private fun mapFileToTerminalPath(target: File, filesRoot: File): String {
    val root = runCatching { filesRoot.canonicalFile }.getOrElse { filesRoot.absoluteFile }
    val resolved = runCatching { target.canonicalFile }.getOrElse { target.absoluteFile }
    return if (resolved.path == root.path || resolved.path.startsWith(root.path + File.separator)) {
        val rel = resolved.relativeTo(root).path
        if (rel.isEmpty()) "/data/data/com.termux/files" else "/data/data/com.termux/files/$rel"
    } else {
        resolved.absolutePath
    }
}

private fun quoteArg(value: String): String = "'${value.replace("'", "'\\''")}'"

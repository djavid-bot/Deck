package com.deck.terminal.data

import android.content.Context
import android.os.Build
import android.system.Os
import java.io.File
import java.io.FileOutputStream

data class GitFileChange(
    val statusCode: String,
    val path: String,
    val isStaged: Boolean,
    val isUntracked: Boolean
)

data class GitRepoSummary(
    val repoRoot: File,
    val branch: String,
    val ahead: Int = 0,
    val behind: Int = 0,
    val changes: List<GitFileChange> = emptyList(),
    val gitInstalled: Boolean = true,
    val error: String? = null
)

data class GitCmdResult(
    val exitCode: Int,
    val output: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

private const val TERMUX_PREFIX = "/data/data/com.termux/files/usr"
private const val TERMUX_HOME = "/data/data/com.termux/files/home"

fun findGitRoot(startDir: File, stopBoundary: File? = null): File? {
    var cursor: File? = runCatching { startDir.canonicalFile }.getOrElse { startDir.absoluteFile }
    val stopPath = stopBoundary?.let { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
    var depth = 0
    while (cursor != null && depth < 16) {
        val dotGit = File(cursor, ".git")
        if (dotGit.exists()) return cursor
        val curPath = cursor.path
        if (stopPath != null && curPath == stopPath) break
        if (curPath == "/" || curPath == "/sdcard" || curPath == "/storage/emulated/0") break
        cursor = cursor.parentFile
        depth++
    }
    return null
}

fun isGitBinaryInstalled(filesRoot: File): Boolean {
    val git = File(filesRoot, "usr/bin/git")
    return git.isFile && git.canExecute()
}

fun readBranchFromHead(repoRoot: File): String {
    val dotGit = File(repoRoot, ".git")
    val headFile = if (dotGit.isDirectory) File(dotGit, "HEAD") else return "HEAD"
    if (!headFile.isFile || !headFile.canRead()) return "HEAD"
    val raw = runCatching { headFile.readText(Charsets.UTF_8).trim() }.getOrDefault("")
    return when {
        raw.startsWith("ref: refs/heads/") -> raw.removePrefix("ref: refs/heads/")
        raw.startsWith("ref: ") -> raw.substringAfterLast('/')
        raw.length >= 7 -> raw.take(7)
        else -> "HEAD"
    }
}

fun loadGitRepoSummary(context: Context, repoRoot: File): GitRepoSummary {
    val filesRoot = context.filesDir
    val fallbackBranch = readBranchFromHead(repoRoot)
    if (!isGitBinaryInstalled(filesRoot)) {
        return GitRepoSummary(
            repoRoot = repoRoot,
            branch = fallbackBranch,
            gitInstalled = false
        )
    }

    val res = runGitCommand(
        context = context,
        repoRoot = repoRoot,
        gitArgs = arrayOf("status", "--porcelain=v1", "-b"),
        timeoutMs = 12_000L
    )
    if (!res.isSuccess) {
        return GitRepoSummary(
            repoRoot = repoRoot,
            branch = fallbackBranch,
            gitInstalled = true,
            error = res.output.lineSequence().firstOrNull { it.isNotBlank() } ?: "Ошибка git status"
        )
    }

    var branch = fallbackBranch
    var ahead = 0
    var behind = 0
    val changes = mutableListOf<GitFileChange>()

    for (line in res.output.lineSequence()) {
        if (line.isBlank()) continue
        if (line.startsWith("## ")) {
            val header = line.removePrefix("## ").trim()
            val branchPart = header.substringBefore("...").substringBefore(" [").trim()
            if (branchPart.isNotEmpty() && !branchPart.startsWith("No commits")) {
                branch = branchPart
            } else if (branchPart.startsWith("No commits on ")) {
                branch = branchPart.removePrefix("No commits on ").trim()
            }
            val bracket = header.substringAfter('[', "").substringBefore(']', "")
            if (bracket.isNotEmpty()) {
                Regex("""ahead (\d+)""").find(bracket)?.let { ahead = it.groupValues[1].toIntOrNull() ?: 0 }
                Regex("""behind (\d+)""").find(bracket)?.let { behind = it.groupValues[1].toIntOrNull() ?: 0 }
            }
        } else if (line.length >= 4) {
            val x = line[0]
            val y = line[1]
            val rawPath = line.substring(3).trim()
            val cleanPath = if (" -> " in rawPath) rawPath.substringAfter(" -> ") else rawPath
            val isUntracked = x == '?' && y == '?'
            val isStaged = !isUntracked && x != ' '
            val code = when {
                isUntracked -> "??"
                y != ' ' -> y.toString()
                else -> x.toString()
            }
            changes.add(
                GitFileChange(
                    statusCode = code,
                    path = cleanPath.removeSurrounding("\""),
                    isStaged = isStaged,
                    isUntracked = isUntracked
                )
            )
        }
    }

    return GitRepoSummary(
        repoRoot = repoRoot,
        branch = branch,
        ahead = ahead,
        behind = behind,
        changes = changes,
        gitInstalled = true
    )
}

fun loadGitDiffText(context: Context, repoRoot: File, change: GitFileChange? = null): String {
    if (change != null && change.isUntracked) {
        val target = File(repoRoot, change.path)
        if (!target.isFile || !target.canRead()) return "Новый файл (нет доступа для чтения)"
        if (target.length() > 256L * 1024L) return "Новый файл слишком большой для предпросмотра"
        val lines = runCatching { target.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
        val preview = lines.take(250).joinToString("\n") { "+$it" }
        val tail = if (lines.size > 250) "\n... (ещё ${lines.size - 250} строк)" else ""
        return "+++ b/${change.path} (новый файл)\n$preview$tail"
    }

    if (change != null) {
        val diffHead = runGitCommand(context, repoRoot, arrayOf("diff", "HEAD", "--", change.path))
        if (diffHead.isSuccess && diffHead.output.isNotBlank()) return diffHead.output
        val diffWork = runGitCommand(context, repoRoot, arrayOf("diff", "--", change.path))
        if (diffWork.output.isNotBlank()) return diffWork.output
        val diffCached = runGitCommand(context, repoRoot, arrayOf("diff", "--cached", "--", change.path))
        return diffCached.output.ifBlank { "Нет текстовых отличий для ${change.path}" }
    }

    val combined = buildString {
        val unstaged = runGitCommand(context, repoRoot, arrayOf("diff"))
        if (unstaged.output.isNotBlank()) append(unstaged.output.trimEnd())
        val staged = runGitCommand(context, repoRoot, arrayOf("diff", "--cached"))
        if (staged.output.isNotBlank()) {
            if (isNotEmpty()) append("\n\n")
            append(staged.output.trimEnd())
        }
    }
    return combined.ifBlank { "Нет изменений в отслеживаемых файлах" }
}

fun loadRecentGitCommits(context: Context, repoRoot: File): List<String> {
    val res = runGitCommand(
        context = context,
        repoRoot = repoRoot,
        gitArgs = arrayOf("log", "-n", "15", "--oneline", "--decorate=short")
    )
    if (!res.isSuccess) return emptyList()
    return res.output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
}

fun gitCommitAll(context: Context, repoRoot: File, message: String): GitCmdResult {
    val cleanMsg = message.trim()
    if (cleanMsg.isEmpty()) return GitCmdResult(1, "Введи текст коммита")
    val addRes = runGitCommand(context, repoRoot, arrayOf("add", "-A"), timeoutMs = 20_000L)
    if (!addRes.isSuccess) return addRes
    return runGitCommand(context, repoRoot, arrayOf("commit", "-m", cleanMsg), timeoutMs = 20_000L)
}

fun gitPush(context: Context, repoRoot: File): GitCmdResult {
    return runGitCommand(context, repoRoot, arrayOf("push"), timeoutMs = 35_000L)
}

fun gitPull(context: Context, repoRoot: File): GitCmdResult {
    return runGitCommand(context, repoRoot, arrayOf("pull"), timeoutMs = 35_000L)
}

fun runGitCommand(
    context: Context,
    repoRoot: File,
    gitArgs: Array<String>,
    timeoutMs: Long = 15_000L
): GitCmdResult {
    val filesDir = context.filesDir
    val prefixDir = File(filesDir, "usr")
    val tmpDir = File(prefixDir, "tmp").apply { if (!exists()) mkdirs() }
    val dataDir = filesDir.parentFile ?: File(context.applicationInfo.dataDir)
    val prootDir = ensureGitProotDir(context)
    val mappedRepo = mapRepoPathForTerminal(repoRoot, filesDir)

    val command = mutableListOf<String>()
    if (prootDir != null) {
        command += File(prootDir, "proot").absolutePath
        command += listOf("-b", "${dataDir.absolutePath}:/data/data/com.termux")
        command += listOf("-b", "${dataDir.absolutePath}:/data/user/0/com.termux")
        command += listOf("-w", mappedRepo)
        command += "$TERMUX_PREFIX/bin/git"
    } else {
        command += File(prefixDir, "bin/git").absolutePath
    }
    command += listOf("-c", "safe.directory=*")
    command += gitArgs

    return try {
        val pb = ProcessBuilder(command)
        pb.directory(repoRoot)
        pb.redirectErrorStream(true)
        val env = pb.environment()
        env["HOME"] = TERMUX_HOME
        env["PREFIX"] = TERMUX_PREFIX
        env["TMPDIR"] = "$TERMUX_PREFIX/tmp"
        env["PATH"] = "$TERMUX_PREFIX/bin:$TERMUX_PREFIX/bin/applets:/system/bin:/system/xbin"
        env["TERM"] = "xterm-256color"
        env["LANG"] = "en_US.UTF-8"
        env["GIT_TERMINAL_PROMPT"] = "0"
        env["GIT_EXEC_PATH"] = "$TERMUX_PREFIX/libexec/git-core"
        env["SSL_CERT_FILE"] = "$TERMUX_PREFIX/etc/tls/cert.pem"
        env["CURL_CA_BUNDLE"] = "$TERMUX_PREFIX/etc/tls/cert.pem"
        env["GIT_SSL_CAINFO"] = "$TERMUX_PREFIX/etc/tls/cert.pem"
        if (prootDir != null) {
            env["PROOT_TMP_DIR"] = tmpDir.absolutePath
            env["LD_LIBRARY_PATH"] = "${prootDir.absolutePath}:$TERMUX_PREFIX/lib"
            prootDir.listFiles()?.forEach { f ->
                val lower = f.name.lowercase()
                if ("loader" in lower && "32" in lower) {
                    env["PROOT_LOADER_32"] = f.absolutePath
                } else if ("loader" in lower) {
                    env["PROOT_LOADER"] = f.absolutePath

cat << 'EOF' > ~/Deck/app/src/main/java/com/deck/terminal/data/GitHelper.kt
package com.deck.terminal.data

import android.content.Context
import android.os.Build
import android.system.Os
import java.io.File
import java.io.FileOutputStream

data class GitFileChange(
    val statusCode: String,
    val path: String,
    val isStaged: Boolean,
    val isUntracked: Boolean
)

data class GitRepoSummary(
    val repoRoot: File,
    val branch: String,
    val ahead: Int = 0,
    val behind: Int = 0,
    val changes: List<GitFileChange> = emptyList(),
    val gitInstalled: Boolean = true,
    val error: String? = null
)

data class GitCmdResult(
    val exitCode: Int,
    val output: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

private const val TERMUX_PREFIX = "/data/data/com.termux/files/usr"
private const val TERMUX_HOME = "/data/data/com.termux/files/home"

fun findGitRoot(startDir: File, stopBoundary: File? = null): File? {
    var cursor: File? = runCatching { startDir.canonicalFile }.getOrElse { startDir.absoluteFile }
    val stopPath = stopBoundary?.let { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
    var depth = 0
    while (cursor != null && depth < 16) {
        val dotGit = File(cursor, ".git")
        if (dotGit.exists()) return cursor
        val curPath = cursor.path
        if (stopPath != null && curPath == stopPath) break
        if (curPath == "/" || curPath == "/sdcard" || curPath == "/storage/emulated/0") break
        cursor = cursor.parentFile
        depth++
    }
    return null
}

fun isGitBinaryInstalled(filesRoot: File): Boolean {
    val git = File(filesRoot, "usr/bin/git")
    return git.isFile && git.canExecute()
}

fun readBranchFromHead(repoRoot: File): String {
    val dotGit = File(repoRoot, ".git")
    val headFile = if (dotGit.isDirectory) File(dotGit, "HEAD") else return "HEAD"
    if (!headFile.isFile || !headFile.canRead()) return "HEAD"
    val raw = runCatching { headFile.readText(Charsets.UTF_8).trim() }.getOrDefault("")
    return when {
        raw.startsWith("ref: refs/heads/") -> raw.removePrefix("ref: refs/heads/")
        raw.startsWith("ref: ") -> raw.substringAfterLast('/')
        raw.length >= 7 -> raw.take(7)
        else -> "HEAD"
    }
}

fun loadGitRepoSummary(context: Context, repoRoot: File): GitRepoSummary {
    val filesRoot = context.filesDir
    val fallbackBranch = readBranchFromHead(repoRoot)
    if (!isGitBinaryInstalled(filesRoot)) {
        return GitRepoSummary(
            repoRoot = repoRoot,
            branch = fallbackBranch,
            gitInstalled = false
        )
    }

    val res = runGitCommand(
        context = context,
        repoRoot = repoRoot,
        gitArgs = arrayOf("status", "--porcelain=v1", "-b"),
        timeoutMs = 12_000L
    )
    if (!res.isSuccess) {
        return GitRepoSummary(
            repoRoot = repoRoot,
            branch = fallbackBranch,
            gitInstalled = true,
            error = res.output.lineSequence().firstOrNull { it.isNotBlank() } ?: "Ошибка git status"
        )
    }

    var branch = fallbackBranch
    var ahead = 0
    var behind = 0
    val changes = mutableListOf<GitFileChange>()

    for (line in res.output.lineSequence()) {
        if (line.isBlank()) continue
        if (line.startsWith("## ")) {
            val header = line.removePrefix("## ").trim()
            val branchPart = header.substringBefore("...").substringBefore(" [").trim()
            if (branchPart.isNotEmpty() && !branchPart.startsWith("No commits")) {
                branch = branchPart
            } else if (branchPart.startsWith("No commits on ")) {
                branch = branchPart.removePrefix("No commits on ").trim()
            }
            val bracket = header.substringAfter('[', "").substringBefore(']', "")
            if (bracket.isNotEmpty()) {
                Regex("""ahead (\d+)""").find(bracket)?.let { ahead = it.groupValues[1].toIntOrNull() ?: 0 }
                Regex("""behind (\d+)""").find(bracket)?.let { behind = it.groupValues[1].toIntOrNull() ?: 0 }
            }
        } else if (line.length >= 4) {
            val x = line[0]
            val y = line[1]
            val rawPath = line.substring(3).trim()
            val cleanPath = if (" -> " in rawPath) rawPath.substringAfter(" -> ") else rawPath
            val isUntracked = x == '?' && y == '?'
            val isStaged = !isUntracked && x != ' '
            val code = when {
                isUntracked -> "??"
                y != ' ' -> y.toString()
                else -> x.toString()
            }
            changes.add(
                GitFileChange(
                    statusCode = code,
                    path = cleanPath.removeSurrounding("\""),
                    isStaged = isStaged,
                    isUntracked = isUntracked
                )
            )
        }
    }

    return GitRepoSummary(
        repoRoot = repoRoot,
        branch = branch,
        ahead = ahead,
        behind = behind,
        changes = changes,
        gitInstalled = true
    )
}

fun loadGitDiffText(context: Context, repoRoot: File, change: GitFileChange? = null): String {
    if (change != null && change.isUntracked) {
        val target = File(repoRoot, change.path)
        if (!target.isFile || !target.canRead()) return "Новый файл (нет доступа для чтения)"
        if (target.length() > 256L * 1024L) return "Новый файл слишком большой для предпросмотра"
        val lines = runCatching { target.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
        val preview = lines.take(250).joinToString("\n") { "+$it" }
        val tail = if (lines.size > 250) "\n... (ещё ${lines.size - 250} строк)" else ""
        return "+++ b/${change.path} (новый файл)\n$preview$tail"
    }

    if (change != null) {
        val diffHead = runGitCommand(context, repoRoot, arrayOf("diff", "HEAD", "--", change.path))
        if (diffHead.isSuccess && diffHead.output.isNotBlank()) return diffHead.output
        val diffWork = runGitCommand(context, repoRoot, arrayOf("diff", "--", change.path))
        if (diffWork.output.isNotBlank()) return diffWork.output
        val diffCached = runGitCommand(context, repoRoot, arrayOf("diff", "--cached", "--", change.path))
        return diffCached.output.ifBlank { "Нет текстовых отличий для ${change.path}" }
    }

    val combined = buildString {
        val unstaged = runGitCommand(context, repoRoot, arrayOf("diff"))
        if (unstaged.output.isNotBlank()) append(unstaged.output.trimEnd())
        val staged = runGitCommand(context, repoRoot, arrayOf("diff", "--cached"))
        if (staged.output.isNotBlank()) {
            if (isNotEmpty()) append("\n\n")
            append(staged.output.trimEnd())
        }
    }
    return combined.ifBlank { "Нет изменений в отслеживаемых файлах" }
}

fun loadRecentGitCommits(context: Context, repoRoot: File): List<String> {
    val res = runGitCommand(
        context = context,
        repoRoot = repoRoot,
        gitArgs = arrayOf("log", "-n", "15", "--oneline", "--decorate=short")
    )
    if (!res.isSuccess) return emptyList()
    return res.output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
}

fun gitCommitAll(context: Context, repoRoot: File, message: String): GitCmdResult {
    val cleanMsg = message.trim()
    if (cleanMsg.isEmpty()) return GitCmdResult(1, "Введи текст коммита")
    val addRes = runGitCommand(context, repoRoot, arrayOf("add", "-A"), timeoutMs = 20_000L)
    if (!addRes.isSuccess) return addRes
    return runGitCommand(context, repoRoot, arrayOf("commit", "-m", cleanMsg), timeoutMs = 20_000L)
}

fun gitPush(context: Context, repoRoot: File): GitCmdResult {
    return runGitCommand(context, repoRoot, arrayOf("push"), timeoutMs = 35_000L)
}

fun gitPull(context: Context, repoRoot: File): GitCmdResult {
    return runGitCommand(context, repoRoot, arrayOf("pull"), timeoutMs = 35_000L)
}

fun runGitCommand(
    context: Context,
    repoRoot: File,
    gitArgs: Array<String>,
    timeoutMs: Long = 15_000L
): GitCmdResult {
    val filesDir = context.filesDir
    val prefixDir = File(filesDir, "usr")
    val tmpDir = File(prefixDir, "tmp").apply { if (!exists()) mkdirs() }
    val dataDir = filesDir.parentFile ?: File(context.applicationInfo.dataDir)
    val prootDir = ensureGitProotDir(context)
    val mappedRepo = mapRepoPathForTerminal(repoRoot, filesDir)

    val command = mutableListOf<String>()
    if (prootDir != null) {
        command += File(prootDir, "proot").absolutePath
        command += listOf("-b", "${dataDir.absolutePath}:/data/data/com.termux")
        command += listOf("-b", "${dataDir.absolutePath}:/data/user/0/com.termux")
        command += listOf("-w", mappedRepo)
        command += "$TERMUX_PREFIX/bin/git"
    } else {
        command += File(prefixDir, "bin/git").absolutePath
    }
    command += listOf("-c", "safe.directory=*")
    command += gitArgs

    return try {
        val pb = ProcessBuilder(command)
        pb.directory(repoRoot)
        pb.redirectErrorStream(true)
        val env = pb.environment()
        env["HOME"] = TERMUX_HOME
        env["PREFIX"] = TERMUX_PREFIX
        env["TMPDIR"] = "$TERMUX_PREFIX/tmp"
        env["PATH"] = "$TERMUX_PREFIX/bin:$TERMUX_PREFIX/bin/applets:/system/bin:/system/xbin"
        env["TERM"] = "xterm-256color"
        env["LANG"] = "en_US.UTF-8"
        env["GIT_TERMINAL_PROMPT"] = "0"
        env["GIT_EXEC_PATH"] = "$TERMUX_PREFIX/libexec/git-core"
        env["SSL_CERT_FILE"] = "$TERMUX_PREFIX/etc/tls/cert.pem"
        env["CURL_CA_BUNDLE"] = "$TERMUX_PREFIX/etc/tls/cert.pem"
        env["GIT_SSL_CAINFO"] = "$TERMUX_PREFIX/etc/tls/cert.pem"
        if (prootDir != null) {
            env["PROOT_TMP_DIR"] = tmpDir.absolutePath
            env["LD_LIBRARY_PATH"] = "${prootDir.absolutePath}:$TERMUX_PREFIX/lib"
            prootDir.listFiles()?.forEach { f ->
                val lower = f.name.lowercase()
                if ("loader" in lower && "32" in lower) {
                    env["PROOT_LOADER_32"] = f.absolutePath
                } else if ("loader" in lower) {
                    env["PROOT_LOADER"] = f.absolutePath
                }
            }
        } else {
            env["LD_LIBRARY_PATH"] = File(prefixDir, "lib").absolutePath
        }

        val process = pb.start()
        val outputBuf = StringBuilder()
        val readerThread = Thread {
            runCatching {
                process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val chunk = CharArray(2048)
                    var read = reader.read(chunk)
                    while (read != -1 && outputBuf.length < 200_000) {
                        outputBuf.append(chunk, 0, read)
                        read = reader.read(chunk)
                    }
                }
            }
        }.apply { start() }

        val deadline = System.currentTimeMillis() + timeoutMs
        var exitCode: Int? = null
        while (System.currentTimeMillis() < deadline) {
            val code = runCatching { process.exitValue() }.getOrNull()
            if (code != null) {
                exitCode = code
                break
            }
            Thread.sleep(35L)
        }
        if (exitCode == null) {
            process.destroyForcibly()
            readerThread.join(500L)
            return GitCmdResult(124, "Таймаут команды git (если нужен пароль — открой >_ терминал)")
        }
        readerThread.join(1000L)
        GitCmdResult(exitCode, outputBuf.toString().trimEnd())
    } catch (t: Throwable) {
        GitCmdResult(1, t.message ?: "Не удалось запустить git")
    }
}

private fun ensureGitProotDir(context: Context): File? {
    val isArm64 = Build.SUPPORTED_ABIS.any { it.equals("arm64-v8a", ignoreCase = true) }
    if (!isArm64) return null
    return runCatching {
        val assetFiles = context.assets.list("proot")?.filter { it.isNotBlank() }.orEmpty()
        if (!assetFiles.contains("proot")) return null
        val outDir = File(context.filesDir, "deck_proot").apply { if (!exists()) mkdirs() }
        for (name in assetFiles) {
            val outFile = File(outDir, name)
            if (!outFile.isFile || outFile.length() == 0L) {
                context.assets.open("proot/$name").use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                runCatching { Os.chmod(outFile.absolutePath, 0x1ED) }
                outFile.setExecutable(true, false)
            }
        }
        outDir
    }.getOrNull()
}

private fun mapRepoPathForTerminal(target: File, filesRoot: File): String {
    val root = runCatching { filesRoot.canonicalFile }.getOrElse { filesRoot.absoluteFile }
    val resolved = runCatching { target.canonicalFile }.getOrElse { target.absoluteFile }
    return if (resolved.path == root.path || resolved.path.startsWith(root.path + File.separator)) {
        val rel = resolved.relativeTo(root).path
        if (rel.isEmpty()) "/data/data/com.termux/files" else "/data/data/com.termux/files/$rel"
    } else {
        resolved.absolutePath
    }
}

package com.deck.terminal.bootstrap

import android.content.Context
import android.os.Build
import android.system.Os
import android.system.OsConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

sealed interface BootstrapState {
    data object Checking : BootstrapState
    data class Downloading(
        val abi: String,
        val releaseTag: String,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : BootstrapState {
        val progress: Float?
            get() = if (totalBytes > 0L) {
                (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class Extracting(
        val filesExtracted: Int,
        val currentEntry: String
    ) : BootstrapState

    data class Linking(
        val symlinksCreated: Int,
        val totalSymlinks: Int
    ) : BootstrapState

    data object ApplyingPermissions : BootstrapState
    data object Ready : BootstrapState
    data class Error(val message: String, val detail: String? = null) : BootstrapState
}

class BootstrapInstaller(private val context: Context) {

    private val _state = MutableStateFlow<BootstrapState>(BootstrapState.Checking)
    val state: StateFlow<BootstrapState> = _state.asStateFlow()

    val prefixDir: File
        get() = File(context.filesDir, "usr")

    val homeDir: File
        get() = File(context.filesDir, "home")

    private val stagingDir: File
        get() = File(context.filesDir, "usr-staging")

    private val markerFile: File
        get() = File(prefixDir, ".deck_bootstrap_installed")

    fun isInstalled(): Boolean {
        val bash = File(prefixDir, "bin/bash")
        val sh = File(prefixDir, "bin/sh")
        return markerFile.isFile && (bash.isFile || sh.isFile) && (bash.canExecute() || sh.canExecute())
    }

    fun detectBootstrapAbi(): String {
        val supportedAbis = Build.SUPPORTED_ABIS.orEmpty()
        if (supportedAbis.any { it.equals("arm64-v8a", ignoreCase = true) }) {
            return "aarch64"
        }
        for (abi in supportedAbis) {
            when (abi.lowercase()) {
                "armeabi-v7a" -> return "arm"
                "x86_64" -> return "x86_64"
                "x86" -> return "i686"
            }
        }
        return "aarch64"
    }

    suspend fun ensureInstalled() {
        withContext(Dispatchers.IO) {
            if (isInstalled()) {
                ensureRuntimeDirectories()
                _state.value = BootstrapState.Ready
                return@withContext
            }
            installInternal()
        }
    }

    suspend fun retryInstall() {
        withContext(Dispatchers.IO) {
            installInternal()
        }
    }

    private fun installInternal() {
        val abi = detectBootstrapAbi()
        val archiveFile = File(context.cacheDir, "bootstrap-$abi.zip")

        try {
            _state.value = BootstrapState.Downloading(
                abi = abi,
                releaseTag = com.deck.terminal.data.tr("Поиск релиза...", "Searching release..."),
                bytesDownloaded = 0L,
                totalBytes = -1L
            )

            val resolved = resolveDownloadTarget(abi)
            downloadWithRedirects(
                downloadUrl = resolved.url,
                destination = archiveFile,
                abi = abi,
                releaseTag = resolved.tag
            )

            if (stagingDir.exists()) {
                deleteRecursively(stagingDir)
            }
            if (!stagingDir.mkdirs()) {
                throw IllegalStateException(com.deck.terminal.data.tr("Не удалось создать каталог распаковки: ${stagingDir.absolutePath}", "Failed to create staging directory: ${stagingDir.absolutePath}"))
            }

            extractZipArchive(archiveFile, stagingDir)
            createSymlinksFromManifest(stagingDir)

            _state.value = BootstrapState.ApplyingPermissions
            applyExecutablePermissions(stagingDir)

            if (prefixDir.exists()) {
                deleteRecursively(prefixDir)
            }
            if (!stagingDir.renameTo(prefixDir)) {
                throw IllegalStateException(com.deck.terminal.data.tr("Не удалось перенести окружение в ${prefixDir.absolutePath}", "Failed to move environment to ${prefixDir.absolutePath}"))
            }

            ensureRuntimeDirectories()
            markerFile.writeText("abi=$abi\nrelease=${resolved.tag}\n")
            archiveFile.delete()

            _state.value = BootstrapState.Ready
        } catch (t: Throwable) {
            archiveFile.delete()
            if (stagingDir.exists()) {
                deleteRecursively(stagingDir)
            }
            _state.value = BootstrapState.Error(
                message = t.message ?: com.deck.terminal.data.tr("Ошибка установки Linux-окружения", "Linux environment install error"),
                detail = t.javaClass.simpleName
            )
        }
    }

    private data class ResolvedAsset(val url: String, val tag: String)

    private fun resolveDownloadTarget(abi: String): ResolvedAsset {
        val expectedFileName = "bootstrap-$abi.zip"
        try {
            val connection = openConnection(GITHUB_LATEST_RELEASE_API).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            try {
                if (connection.responseCode in 200..299) {
                    val payload = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(payload)
                    val tagName = json.optString("tag_name", "latest")
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            if (asset.optString("name") == expectedFileName) {
                                val browserUrl = asset.optString("browser_download_url")
                                if (browserUrl.isNotBlank()) {
                                    return ResolvedAsset(url = browserUrl, tag = tagName)
                                }
                            }
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: Throwable) {
            // Fallback ниже сработает без прерывания установки
        }

        val latestDirectUrl =
            "https://github.com/termux/termux-packages/releases/latest/download/$expectedFileName"
        if (isReachable(latestDirectUrl)) {
            return ResolvedAsset(url = latestDirectUrl, tag = "latest")
        }

        return ResolvedAsset(
            url = "$FALLBACK_RELEASE_BASE_URL/$expectedFileName",
            tag = FALLBACK_RELEASE_TAG
        )
    }

    private fun isReachable(targetUrl: String): Boolean {
        return try {
            val conn = openConnection(targetUrl).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = true
            }
            try {
                conn.responseCode in 200..399
            } finally {
                conn.disconnect()
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun downloadWithRedirects(
        downloadUrl: String,
        destination: File,
        abi: String,
        releaseTag: String
    ) {
        var currentUrl = downloadUrl
        var redirects = 0
        val maxRedirects = 8

        while (true) {
            val connection = openConnection(currentUrl).apply {
                instanceFollowRedirects = false
            }
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IllegalStateException(com.deck.terminal.data.tr("Сервер вернул редирект $code без заголовка Location", "Server returned redirect $code without Location header"))
                    redirects++
                    if (redirects > maxRedirects) {
                        throw IllegalStateException(com.deck.terminal.data.tr("Превышен лимит перенаправлений при загрузке bootstrap", "Too many redirects while downloading bootstrap"))
                    }
                    currentUrl = URL(URL(currentUrl), location).toString()
                    continue
                }

                if (code !in 200..299) {
                    throw IllegalStateException(com.deck.terminal.data.tr("HTTP $code при загрузке bootstrap-$abi.zip", "HTTP $code while downloading bootstrap-$abi.zip"))
                }

                val totalBytes = connection.contentLengthLong
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                var lastEmitTime = 0L

                BufferedInputStream(connection.inputStream).use { input ->
                    FileOutputStream(destination).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= 80L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastEmitTime = now
                                _state.value = BootstrapState.Downloading(
                                    abi = abi,
                                    releaseTag = releaseTag,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalBytes
                                )
                            }
                        }
                        output.fd.sync()
                    }
                }
                return
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun extractZipArchive(archiveFile: File, targetDir: File) {
        val canonicalRoot = targetDir.canonicalFile.path + File.separator
        val buffer = ByteArray(16 * 1024)
        var extractedCount = 0
        var lastEmitTime = 0L

        ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val outputFile = File(targetDir, entry.name)
                val canonicalTarget = outputFile.canonicalPath
                if (!canonicalTarget.startsWith(canonicalRoot) && canonicalTarget != targetDir.canonicalPath) {
                    throw SecurityException(com.deck.terminal.data.tr("Обнаружен небезопасный путь в архиве: ${entry.name}", "Unsafe path detected in archive: ${entry.name}"))
                }

                if (entry.isDirectory) {
                    if (!outputFile.exists() && !outputFile.mkdirs()) {
                        throw IllegalStateException(com.deck.terminal.data.tr("Не удалось создать директорию: ${outputFile.absolutePath}", "Failed to create directory: ${outputFile.absolutePath}"))
                    }
                } else {
                    val parent = outputFile.parentFile
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        throw IllegalStateException(com.deck.terminal.data.tr("Не удалось создать родительский каталог: ${parent.absolutePath}", "Failed to create parent directory: ${parent.absolutePath}"))
                    }
                    FileOutputStream(outputFile).use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read == -1) break
                            fos.write(buffer, 0, read)
                        }
                    }
                    extractedCount++
                    val now = System.currentTimeMillis()
                    if (now - lastEmitTime >= 60L) {
                        lastEmitTime = now
                        _state.value = BootstrapState.Extracting(
                            filesExtracted = extractedCount,
                            currentEntry = entry.name
                        )
                    }
                }
                zis.closeEntry()
            }
        }

        _state.value = BootstrapState.Extracting(
            filesExtracted = extractedCount,
            currentEntry = com.deck.terminal.data.tr("Завершение распаковки", "Finalizing extraction")
        )
    }

    private fun createSymlinksFromManifest(targetDir: File) {
        val symlinksFile = File(targetDir, "SYMLINKS.txt")
        if (!symlinksFile.isFile) {
            return
        }

        val lines = BufferedReader(InputStreamReader(FileInputStream(symlinksFile), Charsets.UTF_8))
            .use { reader -> reader.readLines().filter { it.isNotBlank() } }

        val total = lines.size
        var created = 0

        for (line in lines) {
            val parts = line.split(SYMLINK_DELIMITER)
            if (parts.size != 2) {
                throw IllegalStateException(com.deck.terminal.data.tr("Некорректная запись в SYMLINKS.txt: $line", "Invalid entry in SYMLINKS.txt: $line"))
            }
            val oldPath = parts[0]
            val newPathFile = File(targetDir, parts[1])
            val parent = newPathFile.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            if (newPathFile.exists() || isSymlink(newPathFile)) {
                newPathFile.delete()
            }
            Os.symlink(oldPath, newPathFile.absolutePath)
            created++

            if (created % 20 == 0 || created == total) {
                _state.value = BootstrapState.Linking(
                    symlinksCreated = created,
                    totalSymlinks = total
                )
            }
        }

        symlinksFile.delete()
    }

    private fun applyExecutablePermissions(rootDir: File) {
        val executableDirs = listOf(
            File(rootDir, "bin"),
            File(rootDir, "libexec"),
            File(rootDir, "lib/apt/methods")
        )

        for (dir in executableDirs) {
            if (!dir.exists()) continue
            chmodExecutableTree(dir)
        }
    }

    private fun chmodExecutableTree(node: File) {
        if (isSymlink(node)) {
            return
        }
        if (node.isDirectory) {
            Os.chmod(node.absolutePath, MODE_RWX_USER)
            node.listFiles()?.forEach { child -> chmodExecutableTree(child) }
        } else if (node.isFile) {
            Os.chmod(node.absolutePath, MODE_RWX_USER)
        }
    }

    private fun ensureRuntimeDirectories() {
        ensureWorkingAptMirror()
        val tmpDir = File(prefixDir, "tmp")
        if (!tmpDir.exists()) {
            tmpDir.mkdirs()
        }
        if (!homeDir.exists()) {
            homeDir.mkdirs()
        }
    }

    private fun ensureWorkingAptMirror() {
        runCatching {
            val sourcesList = File(prefixDir, "etc/apt/sources.list")
            val current = if (sourcesList.isFile) sourcesList.readText(Charsets.UTF_8) else ""
            val usesDefaultMirror = current.isBlank() ||
                current.contains("packages-cf.termux.dev") ||
                current.contains("packages.termux.dev") ||
                current.contains("packages-cf.termux.org") ||
                current.contains("packages.termux.org") ||
                current.contains("termux.net")
            if (usesDefaultMirror) {
                sourcesList.parentFile?.mkdirs()
                sourcesList.writeText("$DEFAULT_APT_MIRROR\n", Charsets.UTF_8)
            }
        }
    }

    private fun isSymlink(file: File): Boolean {
        return try {
            val stat = Os.lstat(file.absolutePath)
            OsConstants.S_ISLNK(stat.st_mode)
        } catch (_: Throwable) {
            false
        }
    }

    private fun deleteRecursively(file: File) {
        if (!isSymlink(file) && file.isDirectory) {
            file.listFiles()?.forEach { child -> deleteRecursively(child) }
        }
        file.delete()
    }

    private fun openConnection(url: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Deck-Terminal/0.1.0 (Android)")
        }
    }

    companion object {
        private const val DEFAULT_APT_MIRROR =
            "deb https://mirror.csclub.uwaterloo.ca/termux/termux-main stable main"
        private const val SYMLINK_DELIMITER = "←"
        private const val MODE_RWX_USER = 0x1C0 // 0700 (rwx------)
        private const val GITHUB_LATEST_RELEASE_API =
            "https://api.github.com/repos/termux/termux-packages/releases/latest"
        private const val FALLBACK_RELEASE_TAG = "bootstrap-2026.12.20-r1+apt.android-7"
        private const val FALLBACK_RELEASE_BASE_URL =
            "https://github.com/termux/termux-packages/releases/download/bootstrap-2026.12.20-r1%2Bapt.android-7"
    }
}

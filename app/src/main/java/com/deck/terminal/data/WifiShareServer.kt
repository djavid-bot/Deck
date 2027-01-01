package com.deck.terminal.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

data class WifiShareState(
    val isRunning: Boolean = false,
    val rootDir: File? = null,
    val url: String? = null,
    val port: Int = 8080,
    val uploadedCount: Int = 0,
    val lastEvent: String? = null,
    val error: String? = null
)

object WifiShareManager {
    private val _state = MutableStateFlow(WifiShareState())
    val state: StateFlow<WifiShareState> = _state.asStateFlow()

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var activeRoot: File? = null
    @Volatile private var running: Boolean = false
    private var acceptThread: Thread? = null

    @Synchronized
    fun start(rootDir: File) {
        stopInternal(clearError = true)
        if (!rootDir.isDirectory || !rootDir.canRead()) {
            _state.value = WifiShareState(error = tr("Нет доступа к папке для раздачи", "Cannot access folder for sharing"))
            return
        }
        val canonicalRoot = runCatching { rootDir.canonicalFile }.getOrElse { rootDir.absoluteFile }
        val socket = openAvailableSocket()
        if (socket == null) {
            _state.value = WifiShareState(error = tr("Не удалось открыть порт Wi-Fi сервера", "Failed to open Wi-Fi server port"))
            return
        }

        val ip = detectLanIpv4() ?: "127.0.0.1"
        val port = socket.localPort
        serverSocket = socket
        activeRoot = canonicalRoot
        running = true

        _state.value = WifiShareState(
            isRunning = true,
            rootDir = canonicalRoot,
            url = "http://$ip:$port",
            port = port,
            uploadedCount = 0,
            lastEvent = if (ip == "127.0.0.1") tr("Подключи Wi-Fi или точку доступа", "Connect Wi-Fi or enable hotspot") else null
        )

        acceptThread = Thread({
            while (running) {
                try {
                    val client = socket.accept()
                    Thread({ handleClient(client, canonicalRoot) }, "DeckWifiClient").apply {
                        isDaemon = true
                        start()
                    }
                } catch (_: Throwable) {
                    if (running) {
                        stopInternal(clearError = false)
                    }
                    break
                }
            }
        }, "DeckWifiAccept").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stop() {
        stopInternal(clearError = true)
    }

    private fun stopInternal(clearError: Boolean) {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        activeRoot = null
        acceptThread = null
        _state.value = if (clearError) WifiShareState() else _state.value.copy(isRunning = false)
    }

    private fun openAvailableSocket(): ServerSocket? {
        for (port in 8080..8095) {
            val s = runCatching {
                ServerSocket(port).apply { reuseAddress = true }
            }.getOrNull()
            if (s != null) return s
        }
        return runCatching { ServerSocket(0) }.getOrNull()
    }

    private fun handleClient(socket: Socket, root: File) {
        socket.use { client ->
            runCatching {
                client.soTimeout = 30_000
                val input = BufferedInputStream(client.getInputStream(), 65536)
                val output = BufferedOutputStream(client.getOutputStream(), 65536)

                val requestLine = readAsciiLine(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val rawTarget = parts[1]

                val headers = HashMap<String, String>()
                while (true) {
                    val line = readAsciiLine(input) ?: break
                    if (line.isEmpty()) break
                    val sep = line.indexOf(':')
                    if (sep > 0) {
                        headers[line.substring(0, sep).trim().lowercase(Locale.US)] =
                            line.substring(sep + 1).trim()
                    }
                }

                val pathPart = rawTarget.substringBefore('?')
                val queryPart = rawTarget.substringAfter('?', "")
                val params = parseQueryParams(queryPart)

                when {
                    pathPart == "/favicon.ico" -> sendSimpleResponse(output, 204, "No Content", "")
                    method == "GET" && pathPart == "/" -> {
                        val rel = params["dir"].orEmpty()
                        val targetDir = resolveSafeFile(root, rel)
                        if (targetDir == null || !targetDir.isDirectory) {
                            sendSimpleResponse(output, 404, "Not Found", tr("Папка не найдена", "Folder not found"))
                        } else {
                            val html = buildDirectoryHtml(root, targetDir, rel)
                            sendBytes(output, 200, "OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
                        }
                    }

                    method == "GET" && pathPart == "/download" -> {
                        val rel = params["path"].orEmpty()
                        val targetFile = resolveSafeFile(root, rel)
                        if (targetFile == null || !targetFile.isFile || !targetFile.canRead()) {
                            sendSimpleResponse(output, 404, "Not Found", tr("Файл не найден", "File not found"))
                        } else {
                            streamFileDownload(output, targetFile)
                        }
                    }

                    method == "POST" && pathPart == "/upload" -> {
                        val relDir = params["dir"].orEmpty()
                        val targetDir = resolveSafeFile(root, relDir)
                        val rawName = headers["x-filename"]?.let { decodeUrl(it) }.orEmpty()
                        val safeName = sanitizeFilename(rawName)
                        val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
                        if (targetDir == null || !targetDir.isDirectory || safeName.isEmpty() || contentLength < 0L) {
                            sendSimpleResponse(output, 400, "Bad Request", tr("Некорректный запрос загрузки", "Invalid upload request"))
                        } else {
                            val dest = File(targetDir, safeName)
                            saveUploadedBody(input, dest, contentLength)
                            _state.update { cur ->
                                cur.copy(
                                    uploadedCount = cur.uploadedCount + 1,
                                    lastEvent = tr("Загружен: $safeName (${formatFileSize(contentLength)})", "Uploaded: $safeName (${formatFileSize(contentLength)})")
                                )
                            }
                            sendSimpleResponse(output, 200, "OK", "OK")
                        }
                    }

                    else -> sendSimpleResponse(output, 404, "Not Found", "Not Found")
                }
            }
        }
    }

    private fun streamFileDownload(output: BufferedOutputStream, file: File) {
        val len = file.length()
        val encoded = encodeUrl(file.name)
        val asciiFallback = file.name.replace(Regex("""[^\x20-\x7E]|["\\]"""), "_")
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: application/octet-stream\r\n")
            append("Content-Length: $len\r\n")
            append("Content-Disposition: attachment; filename=\"$asciiFallback\"; filename*=UTF-8''$encoded\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(Charsets.ISO_8859_1))
        FileInputStream(file).use { fis ->
            val buf = ByteArray(65536)
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                output.write(buf, 0, read)
            }
        }
        output.flush()
    }

    private fun saveUploadedBody(input: BufferedInputStream, dest: File, contentLength: Long) {
        var remaining = contentLength
        val buf = ByteArray(65536)
        FileOutputStream(dest).use { fos ->
            while (remaining > 0L) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val read = input.read(buf, 0, toRead)
                if (read <= 0) break
                fos.write(buf, 0, read)
                remaining -= read.toLong()
            }
        }
    }

    private fun sendSimpleResponse(output: BufferedOutputStream, code: Int, reason: String, body: String) {
        sendBytes(output, code, reason, "text/plain; charset=utf-8", body.toByteArray(Charsets.UTF_8))
    }

    private fun sendBytes(output: BufferedOutputStream, code: Int, reason: String, contentType: String, body: ByteArray) {
        val header = "HTTP/1.1 $code$reason\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.ISO_8859_1))
        if (body.isNotEmpty()) output.write(body)
        output.flush()
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream(128)
        var gotAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (gotAny) baos.toString("ISO-8859-1") else null
            gotAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
            if (baos.size() > 16384) break
        }
        return baos.toString("ISO-8859-1")
    }

    private fun resolveSafeFile(root: File, relPath: String): File? {
        val clean = relPath.trim().trimStart('/')
        val candidate = if (clean.isEmpty()) root else File(root, clean)
        val rootPath = runCatching { root.canonicalPath }.getOrNull() ?: return null
        val candPath = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        return if (candPath == rootPath || candPath.startsWith(rootPath + File.separator)) candidate else null
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = HashMap<String, String>()
        query.split('&').forEach { pair ->
            if (pair.isNotEmpty()) {
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val k = decodeUrl(pair.substring(0, eq))
                    val v = decodeUrl(pair.substring(eq + 1))
                    result[k] = v
                }
            }
        }
        return result
    }

    private fun decodeUrl(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun encodeUrl(value: String): String = runCatching {
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }.getOrDefault(value)

    private fun sanitizeFilename(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
        if (base.isEmpty() || base == "." || base == "..") return ""
        return base.replace(Regex("""[\u0000-\u001F]"""), "")
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun detectLanIpv4(): String? {
        val candidates = mutableListOf<Pair<Int, String>>()
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase(Locale.US)
                val priority = when {
                    name.startsWith("wlan") -> 1
                    name.startsWith("ap") || name.startsWith("swlan") -> 2
                    name.startsWith("eth") -> 3
                    else -> 4
                }
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        if (!host.startsWith("169.254.")) {
                            candidates.add(priority to host)
                        }
                    }
                }
            }
        }
        return candidates.minByOrNull { it.first }?.second
    }

    private fun buildDirectoryHtml(root: File, dir: File, relDir: String): String {
        val cleanRel = relDir.trim().trim('/')
        val entries = (dir.listFiles()?.toList().orEmpty())
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase(Locale.US) })

        val rowsHtml = buildString {
            if (cleanRel.isNotEmpty()) {
                val parentRel = if ('/' in cleanRel) cleanRel.substringBeforeLast('/') else ""
                val href = if (parentRel.isEmpty()) "/" else "/?dir=${encodeUrl(parentRel)}"
                append("<a class='row' href='$href'><span class='tag'>..</span><span class='name'>${tr("Уровень выше", "Up one level")}</span><span class='meta'></span></a>")
            }
            entries.forEach { f ->
                val childRel = if (cleanRel.isEmpty()) f.name else "$cleanRel/${f.name}"
                if (f.isDirectory) {
                    append("<a class='row' href='/?dir=${encodeUrl(childRel)}'><span class='tag dir'>DIR</span><span class='name'>${escapeHtml(f.name)}</span><span class='meta'>${tr("Папка", "Folder")}</span></a>")
                } else {
                    append("<a class='row' href='/download?path=${encodeUrl(childRel)}'><span class='tag'>FILE</span><span class='name'>${escapeHtml(f.name)}</span><span class='meta'>${formatFileSize(f.length())}</span></a>")
                }
            }
            if (entries.isEmpty()) {
                append("<div class='empty'>${tr("Папка пуста", "Folder is empty")}</div>")
            }
        }

        val displayTitle = if (cleanRel.isEmpty()) root.name else "${root.name}/$cleanRel"
        val jsDir = encodeUrl(cleanRel)
        return """
            <!doctype html>
            <html lang="ru"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <title>Deck Wi-Fi · ${escapeHtml(displayTitle)}</title>
            <style>
            *{box-sizing:border-box}body{margin:0;background:#000;color:#f4f4f5;font-family:system-ui,-apple-system,sans-serif}
            .wrap{max-width:760px;margin:0 auto;padding:20px 16px 40px}
            h1{font-size:18px;margin:0 0 4px;font-family:monospace}.sub{color:#71717a;font-size:12px;margin-bottom:16px}
            .upload{display:flex;gap:8px;align-items:center;padding:12px;border:1px solid #27272a;border-radius:10px;background:#0a0a0b;margin-bottom:16px;flex-wrap:wrap}
            input[type=file]{color:#a1a1aa;font-size:13px;flex:1}
            button{background:#fff;color:#000;border:0;border-radius:7px;padding:8px 14px;font-weight:600;cursor:pointer}
            #st{width:100%;font-size:12px;color:#a1a1aa;font-family:monospace}
            .list{display:flex;flex-direction:column;gap:6px}
            .row{display:flex;align-items:center;gap:10px;padding:11px 12px;background:#0a0a0b;border:1px solid #1f1f23;border-radius:10px;text-decoration:none;color:#f4f4f5}
            .row:hover{border-color:#52525b}
            .tag{font-family:monospace;font-size:10px;padding:3px 6px;border-radius:5px;background:#18181b;color:#a1a1aa;border:1px solid #27272a;min-width:40px;text-align:center}
            .tag.dir{color:#fff;border-color:#3f3f46}.name{flex:1;font-family:monospace;font-size:13px;word-break:break-all}
            .meta{color:#71717a;font-size:12px;white-space:nowrap}.empty{color:#71717a;text-align:center;padding:28px}
            </style></head><body><div class="wrap">
            <h1>Deck · ${escapeHtml(displayTitle)}</h1>
            <div class="sub">Нажми на файл для скачивания или загрузи файлы с этого устройства</div>
            <div class="upload"><input id="f" type="file" multiple><button onclick="up()">${tr("Загрузить", "Upload")}</button><div id="st"></div></div>
            <div class="list">$rowsHtml</div></div>
            <script>
            async function up(){
              const files=document.getElementById('f').files;const st=document.getElementById('st');
              if(!files.length){st.textContent='Выбери файл';return;}
              for(let i=0;i<files.length;i++){
                const file=files[i];st.textContent='Загрузка ('+(i+1)+'/'+files.length+'): '+file.name+'...';
                const r=await fetch('/upload?dir=$jsDir',{method:'POST',headers:{'X-Filename':encodeURIComponent(file.name)},body:file});
                if(!r.ok){st.textContent='Ошибка загрузки: '+file.name;return;}
              }
              location.reload();
            }
            </script></body></html>
        """.trimIndent()
    }
}

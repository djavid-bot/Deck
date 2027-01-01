package com.deck.terminal.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.deck.terminal.BuildConfig
import com.deck.terminal.DeckApplication
import com.deck.terminal.MainActivity
import com.deck.terminal.R
import com.deck.terminal.data.DeckSettingsRepository
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileOutputStream

data class SessionTabInfo(
    val handle: String,
    val title: String,
    val isRunning: Boolean
)

class TerminalSessionService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): TerminalSessionService = this@TerminalSessionService
    }

    private val binder = LocalBinder()
    private val sessions = mutableListOf<TerminalSession>()
    private val sessionLabels = mutableMapOf<String, String>()
    private var sessionCounter = 0

    private val _sessionTabs = MutableStateFlow<List<SessionTabInfo>>(emptyList())
    val sessionTabs: StateFlow<List<SessionTabInfo>> = _sessionTabs.asStateFlow()

    private val _activeSession = MutableStateFlow<TerminalSession?>(null)
    val activeSession: StateFlow<TerminalSession?> = _activeSession.asStateFlow()

    private val _screenUpdateVersion = MutableStateFlow(0L)
    val screenUpdateVersion: StateFlow<Long> = _screenUpdateVersion.asStateFlow()

    private val _wakeLockHeld = MutableStateFlow(false)
    val wakeLockHeld: StateFlow<Boolean> = _wakeLockHeld.asStateFlow()
    private var wakeLock: PowerManager.WakeLock? = null

    private var onScreenUpdatedListener: (() -> Unit)? = null
    @Volatile private var cursorStyle: Int = TerminalEmulator.DEFAULT_TERMINAL_CURSOR_STYLE

    private val sessionClient = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {
            if (changedSession === _activeSession.value) {
                _screenUpdateVersion.update { it + 1L }
                onScreenUpdatedListener?.invoke()
            }
        }

        override fun onTitleChanged(changedSession: TerminalSession) {
            val dynamicTitle = changedSession.title?.trim().orEmpty()
            if (dynamicTitle.isNotEmpty()) {
                sessionLabels[changedSession.mHandle] = dynamicTitle
            }
            publishSessionTabs()
        }

        override fun onSessionFinished(finishedSession: TerminalSession) {
            publishSessionTabs()
            if (sessions.size > 1) {
                closeSession(finishedSession.mHandle)
            } else {
                updateForegroundNotification()
            }
        }

        override fun onCopyTextToClipboard(session: TerminalSession, text: String?) {
            if (text.isNullOrEmpty()) return
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Deck Terminal", text))
        }

        override fun onPasteTextFromClipboard(session: TerminalSession?) {
            val target = session ?: _activeSession.value ?: return
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clipText = clipboard?.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(this@TerminalSessionService)
                ?.toString()
            if (!clipText.isNullOrEmpty()) {
                target.write(clipText)
            }
        }

        override fun onBell(session: TerminalSession) {
            // Тихий режим без звукового сигнала
        }

        override fun onColorsChanged(session: TerminalSession) {
            if (session === _activeSession.value) {
                onScreenUpdatedListener?.invoke()
            }
        }

        override fun onTerminalCursorStateChange(state: Boolean) {
            onScreenUpdatedListener?.invoke()
        }

        override fun getTerminalCursorStyle(): Int {
            return cursorStyle
        }

        override fun logError(tag: String?, message: String?) {
            Log.e(tag ?: TAG, message ?: "")
        }

        override fun logWarn(tag: String?, message: String?) {
            Log.w(tag ?: TAG, message ?: "")
        }

        override fun logInfo(tag: String?, message: String?) {
            Log.i(tag ?: TAG, message ?: "")
        }

        override fun logDebug(tag: String?, message: String?) {
            Log.d(tag ?: TAG, message ?: "")
        }

        override fun logVerbose(tag: String?, message: String?) {
            Log.v(tag ?: TAG, message ?: "")
        }

        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {
            Log.e(tag ?: TAG, message ?: "", e)
        }

        override fun logStackTrace(tag: String?, e: Exception?) {
            Log.e(tag ?: TAG, "TerminalSession exception", e)
        }
    }

    override fun onCreate() {
        cursorStyle = DeckSettingsRepository(applicationContext).load().cursorStyle
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_EXIT_ALL) {
            releaseWakeLock()
            terminateAllSessions()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        updateForegroundNotification()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        releaseWakeLock()
        terminateAllSessions()
        super.onDestroy()
    }

    fun setCursorStyle(style: Int) {
        val normalized = style.coerceIn(0, 2)
        if (cursorStyle == normalized) return
        cursorStyle = normalized
        sessions.forEach { session ->
            session.emulator?.setCursorStyle()
        }
        onScreenUpdatedListener?.invoke()
    }

    fun toggleWakeLock() {
        if (_wakeLockHeld.value) releaseWakeLock() else acquireWakeLock()
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return@runCatching
            val lock = wakeLock ?: pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "Deck:TerminalWakeLock"
            ).apply {
                setReferenceCounted(false)
                wakeLock = this
            }
            if (!lock.isHeld) {
                lock.acquire()
            }
            _wakeLockHeld.value = lock.isHeld
        }.onFailure { t ->
            Log.e(TAG, "Failed to acquire WakeLock", t)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            val lock = wakeLock
            if (lock != null && lock.isHeld) {
                lock.release()
            }
        }.onFailure { t ->
            Log.e(TAG, "Failed to release WakeLock", t)
        }
        _wakeLockHeld.value = false
    }

    fun setOnScreenUpdatedListener(listener: (() -> Unit)?) {
        onScreenUpdatedListener = listener
    }

    fun ensureDefaultSession(): TerminalSession {
        return _activeSession.value ?: createNewSession()
    }

    fun createNewSession(): TerminalSession {
        val prefixDir = File(filesDir, "usr")
        val homeDir = File(filesDir, "home").apply { if (!exists()) mkdirs() }
        val tmpDir = File(prefixDir, "tmp").apply { if (!exists()) mkdirs() }

        val bashFile = File(prefixDir, "bin/bash")
        val shFile = File(prefixDir, "bin/sh")
        val prootDir = if (bashFile.isFile && bashFile.canExecute()) ensureProotDir() else null

        val executablePath: String
        val args: Array<String>
        val env: Array<String>

        if (prootDir != null) {
            executablePath = File(prootDir, "proot").absolutePath
            args = arrayOf(
                "proot",
                "-b", "${(filesDir.parentFile ?: File(applicationInfo.dataDir)).absolutePath}:/data/data/com.termux",
                "-b", "${(filesDir.parentFile ?: File(applicationInfo.dataDir)).absolutePath}:/data/user/0/com.termux",
                "-w", TERMUX_HOME,
                "$TERMUX_PREFIX/bin/bash",
                "--noprofile",
                "--norc"
            )
            env = buildProotEnvironment(
                prefixHostPath = prefixDir.absolutePath,
                tmpHostPath = tmpDir.absolutePath,
                prootDir = prootDir
            )
        } else {
            executablePath = when {
                bashFile.isFile && bashFile.canExecute() -> bashFile.absolutePath
                shFile.isFile && shFile.canExecute() -> shFile.absolutePath
                else -> "/system/bin/sh"
            }
            args = if (executablePath.endsWith("/bash")) {
                arrayOf("bash", "--noprofile", "--norc")
            } else {
                emptyArray()
            }
            env = buildEnvironment(
                prefixPath = prefixDir.absolutePath,
                homePath = homeDir.absolutePath,
                tmpPath = tmpDir.absolutePath
            )
        }

        val session = TerminalSession(
            executablePath,
            homeDir.absolutePath,
            args,
            env,
            TerminalEmulator.DEFAULT_TERMINAL_TRANSCRIPT_ROWS,
            sessionClient
        )

        sessionCounter++
        sessions.add(session)
        sessionLabels[session.mHandle] = "sh-$sessionCounter"
        _activeSession.value = session
        publishSessionTabs()
        updateForegroundNotification()
        return session
    }

    fun selectSession(handle: String) {
        val found = sessions.firstOrNull { it.mHandle == handle } ?: return
        _activeSession.value = found
        publishSessionTabs()
        onScreenUpdatedListener?.invoke()
    }

    fun closeSession(handle: String) {
        val index = sessions.indexOfFirst { it.mHandle == handle }
        if (index == -1) return

        val removed = sessions.removeAt(index)
        sessionLabels.remove(handle)
        if (removed.isRunning) {
            removed.finishIfRunning()
        }

        if (sessions.isEmpty()) {
            _activeSession.value = null
            createNewSession()
            return
        }

        if (_activeSession.value?.mHandle == handle) {
            val nextIndex = index.coerceAtMost(sessions.lastIndex)
            _activeSession.value = sessions[nextIndex]
        }

        publishSessionTabs()
        updateForegroundNotification()
        onScreenUpdatedListener?.invoke()
    }

    private fun ensureProotDir(): File? {
        val isArm64 = Build.SUPPORTED_ABIS.any { it.equals("arm64-v8a", ignoreCase = true) }
        if (!isArm64) return null

        return try {
            val assetFiles = assets.list("proot")?.filter { it.isNotBlank() }.orEmpty()
            if (!assetFiles.contains("proot")) return null

            val prootDir = File(filesDir, "proot").apply { if (!exists()) mkdirs() }
            val versionFile = File(prootDir, ".deck_version")
            val currentVersion = BuildConfig.VERSION_NAME
            val needsCopy = !versionFile.isFile || versionFile.readText() != currentVersion

            for (name in assetFiles) {
                val target = File(prootDir, name)
                if (needsCopy || !target.isFile || target.length() == 0L) {
                    assets.open("proot/$name").use { input ->
                        FileOutputStream(target).use { output ->
                            input.copyTo(output)
                        }
                    }
                    target.setReadable(true, false)
                    target.setExecutable(true, false)
                }
            }
            if (needsCopy) {
                versionFile.writeText(currentVersion)
            }

            val prootBin = File(prootDir, "proot")
            if (prootBin.isFile && prootBin.canExecute()) prootDir else null
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to prepare proot runtime", t)
            null
        }
    }

    private fun terminateAllSessions() {
        sessions.forEach { session ->
            if (session.isRunning) {
                session.finishIfRunning()
            }
        }
        sessions.clear()
        sessionLabels.clear()
        _activeSession.value = null
        _sessionTabs.value = emptyList()
    }

    private fun publishSessionTabs() {
        _sessionTabs.value = sessions.map { session ->
            SessionTabInfo(
                handle = session.mHandle,
                title = sessionLabels[session.mHandle] ?: "shell",
                isRunning = session.isRunning
            )
        }
    }

    private fun buildProotEnvironment(
        prefixHostPath: String,
        tmpHostPath: String,
        prootDir: File
    ): Array<String> {
        val envMap = linkedMapOf(
            "TERM" to "xterm-256color",
            "COLORTERM" to "truecolor",
            "HOME" to TERMUX_HOME,
            "PREFIX" to TERMUX_PREFIX,
            "TMPDIR" to "$TERMUX_PREFIX/tmp",
            "PATH" to "$TERMUX_PREFIX/bin:$TERMUX_PREFIX/bin/applets:/system/bin:/system/xbin",
            "LD_LIBRARY_PATH" to "$TERMUX_PREFIX/lib:$prefixHostPath/lib:${prootDir.absolutePath}",
            "PROOT_TMP_DIR" to tmpHostPath,
            "PROOT_NO_SECCOMP" to "1",
            "LANG" to "en_US.UTF-8",
            "LC_ALL" to "en_US.UTF-8",
            "PS1" to "\\w \\$ ",
            "ANDROID_ROOT" to (System.getenv("ANDROID_ROOT") ?: "/system"),
            "ANDROID_DATA" to (System.getenv("ANDROID_DATA") ?: "/data"),
            "EXTERNAL_STORAGE" to (System.getenv("EXTERNAL_STORAGE") ?: "/sdcard")
        )
        val loader = File(prootDir, "loader")
        if (loader.isFile) {
            envMap["PROOT_LOADER"] = loader.absolutePath
        }
        val loader32 = File(prootDir, "loader32")
        if (loader32.isFile) {
            envMap["PROOT_LOADER_32"] = loader32.absolutePath
        }
        return envMap.entries.map { (k, v) -> "$k=$v" }.toTypedArray()
    }

    private fun buildEnvironment(
        prefixPath: String,
        homePath: String,
        tmpPath: String
    ): Array<String> {
        val envMap = linkedMapOf(
            "TERM" to "xterm-256color",
            "COLORTERM" to "truecolor",
            "HOME" to homePath,
            "PREFIX" to prefixPath,
            "TMPDIR" to tmpPath,
            "PATH" to "$prefixPath/bin:$prefixPath/bin/applets:/system/bin:/system/xbin",
            "LD_LIBRARY_PATH" to "$prefixPath/lib",
            "LANG" to "en_US.UTF-8",
            "LC_ALL" to "en_US.UTF-8",
            "PS1" to "\\w \\$ ",
            "ANDROID_ROOT" to (System.getenv("ANDROID_ROOT") ?: "/system"),
            "ANDROID_DATA" to (System.getenv("ANDROID_DATA") ?: "/data"),
            "EXTERNAL_STORAGE" to (System.getenv("EXTERNAL_STORAGE") ?: "/sdcard")
        )
        return envMap.entries.map { (k, v) -> "$k=$v" }.toTypedArray()
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openPendingIntent = PendingIntent.getActivity(this, 0, openIntent, pendingFlags)

        val exitIntent = Intent(this, TerminalSessionService::class.java).apply {
            action = ACTION_EXIT_ALL
        }
        val exitPendingIntent = PendingIntent.getService(this, 1, exitIntent, pendingFlags)

        val count = sessions.size
        val contentText = when (count) {
            0 -> com.deck.terminal.data.tr("Окружение готово", "Environment ready")
            1 -> com.deck.terminal.data.tr("1 активная сессия", "1 active session")
            else -> com.deck.terminal.data.tr("$count активных сессий", "$count active sessions")
        }

        return NotificationCompat.Builder(this, DeckApplication.SESSION_NOTIFICATION_CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(0, com.deck.terminal.data.tr("Завершить", "Exit"), exitPendingIntent)
            .build()
    }

    private fun updateForegroundNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    companion object {
        private const val TAG = "DeckSessionService"
        private const val NOTIFICATION_ID = 1042
        const val ACTION_EXIT_ALL = "com.deck.terminal.action.EXIT_ALL"

        private const val TERMUX_PREFIX = "/data/data/com.termux/files/usr"
        private const val TERMUX_HOME = "/data/data/com.termux/files/home"

        fun startServiceIntent(context: Context): Intent {
            return Intent(context, TerminalSessionService::class.java)
        }
    }
}

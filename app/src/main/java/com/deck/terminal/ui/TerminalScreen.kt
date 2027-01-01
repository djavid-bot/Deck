package com.deck.terminal.ui

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.bootstrap.BootstrapState
import com.deck.terminal.data.DeckSettings
import com.deck.terminal.data.DeckSettingsRepository
import com.deck.terminal.service.TerminalSessionService
import com.deck.terminal.ui.theme.DeckColors
import com.termux.terminal.KeyHandler
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

private enum class DeckTab(val glyph: String, val labelRu: String, val labelEn: String) {
    Terminal(">_", "Терминал", "Terminal"),
    Files("~/", "Файлы", "Files"),
    Commands("#", "Команды", "Commands"),
    Ssh("@", "SSH", "SSH"); val label: String get() = com.deck.terminal.data.tr(labelRu, labelEn)
}

@Composable
fun TerminalScreen(
    bootstrapStateFlow: StateFlow<BootstrapState>,
    service: TerminalSessionService?,
    onRetryBootstrap: () -> Unit
) {
    val bootstrapState by bootstrapStateFlow.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeckColors.Background)
            .systemBarsPadding()
            .imePadding()
    ) {
        when (val state = bootstrapState) {
            is BootstrapState.Ready -> {
                if (service == null) {
                    BootstrapOverlay(
                        title = "Deck",
                        subtitle = com.deck.terminal.data.tr("Подключение к фоновому сервису сессий...", "Connecting to background session service..."),
                        progress = null,
                        detail = null,
                        error = null,
                        onRetry = null
                    )
                } else {
                    ActiveTerminalWorkspace(service = service)
                }
            }

            is BootstrapState.Checking -> {
                BootstrapOverlay(
                    title = "Deck",
                    subtitle = com.deck.terminal.data.tr("Проверка Linux-окружения...", "Checking Linux environment..."),
                    progress = null,
                    detail = null,
                    error = null,
                    onRetry = null
                )
            }

            is BootstrapState.Downloading -> {
                val downloadedMb = formatBytesToMb(state.bytesDownloaded)
                val sizeLabel = if (state.totalBytes > 0L) {
                    "$downloadedMb / ${formatBytesToMb(state.totalBytes)}"
                } else {
                    downloadedMb
                }
                val percent = state.progress?.let { "${(it * 100).toInt()}%" } ?: "..."
                BootstrapOverlay(
                    title = com.deck.terminal.data.tr("Инициализация окружения", "Setting up environment"),
                    subtitle = com.deck.terminal.data.tr("Загрузка bootstrap-${state.abi}.zip ($percent)", "Downloading bootstrap-${state.abi}.zip ($percent)"),
                    progress = state.progress,
                    detail = "${state.releaseTag} · $sizeLabel",
                    error = null,
                    onRetry = null
                )
            }

            is BootstrapState.Extracting -> {
                BootstrapOverlay(
                    title = com.deck.terminal.data.tr("Инициализация окружения", "Setting up environment"),
                    subtitle = com.deck.terminal.data.tr("Распаковка файлов (${state.filesExtracted})", "Extracting files (${state.filesExtracted})"),
                    progress = null,
                    detail = state.currentEntry,
                    error = null,
                    onRetry = null
                )
            }

            is BootstrapState.Linking -> {
                val ratio = if (state.totalSymlinks > 0) {
                    state.symlinksCreated.toFloat() / state.totalSymlinks.toFloat()
                } else {
                    null
                }
                BootstrapOverlay(
                    title = com.deck.terminal.data.tr("Инициализация окружения", "Setting up environment"),
                    subtitle = "Создание симлинков (${state.symlinksCreated} / ${state.totalSymlinks})",
                    progress = ratio,
                    detail = "SYMLINKS.txt → Os.symlink",
                    error = null,
                    onRetry = null
                )
            }

            is BootstrapState.ApplyingPermissions -> {
                BootstrapOverlay(
                    title = com.deck.terminal.data.tr("Инициализация окружения", "Setting up environment"),
                    subtitle = com.deck.terminal.data.tr("Настройка прав доступа (chmod 700)", "Applying permissions (chmod 700)"),
                    progress = 0.96f,
                    detail = "usr/bin · usr/libexec",
                    error = null,
                    onRetry = null
                )
            }

            is BootstrapState.Error -> {
                BootstrapOverlay(
                    title = com.deck.terminal.data.tr("Ошибка установки", "Installation error"),
                    subtitle = state.message,
                    progress = 0f,
                    detail = state.detail,
                    error = state.message,
                    onRetry = onRetryBootstrap
                )
            }
        }
    }
}

@Composable
private fun ActiveTerminalWorkspace(service: TerminalSessionService) {
    val context = LocalContext.current
    val settingsRepo = remember(context) { DeckSettingsRepository(context.applicationContext) }
    var settings by remember { mutableStateOf(settingsRepo.load()) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showInspector by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showAi by rememberSaveable { mutableStateOf(false) }

    val tabs by service.sessionTabs.collectAsState()
    val activeSession by service.activeSession.collectAsState()
    val screenVersion by service.screenUpdateVersion.collectAsState()
    val wakeLockHeld by service.wakeLockHeld.collectAsState()

    val ctrlActiveState = remember { mutableStateOf(false) }
    val altActiveState = remember { mutableStateOf(false) }
    var terminalView by remember { mutableStateOf<TerminalView?>(null) }
    var activeTab by rememberSaveable { mutableStateOf(DeckTab.Terminal) }
    var savedFilesDir by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSessionCommand by remember { mutableStateOf<Pair<String, String>?>(null) }

    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    fun updateSettings(updated: DeckSettings) {
        settings = updated
        settingsRepo.save(updated)
    }

    LaunchedEffect(service, settings.cursorStyle) {
        service.setCursorStyle(settings.cursorStyle)
    }

    LaunchedEffect(pendingSessionCommand) {
        val pending = pendingSessionCommand ?: return@LaunchedEffect
        val (targetHandle, command) = pending
        repeat(40) {
            val current = service.activeSession.value
            if (current != null && current.mHandle == targetHandle && current.isRunning) {
                delay(350L)
                if (current.isRunning) {
                    current.write(command)
                }
                pendingSessionCommand = null
                return@LaunchedEffect
            }
            delay(100L)
        }
        pendingSessionCommand = null
    }

    DisposableEffect(service, terminalView) {
        service.setOnScreenUpdatedListener {
            terminalView?.post { terminalView?.onScreenUpdated() }
        }
        onDispose {
            service.setOnScreenUpdatedListener(null)
        }
    }

    LaunchedEffect(activeTab, showSettings, showInspector, showHistory, showAi, terminalView) {
        val view = terminalView
        if (activeTab == DeckTab.Terminal && !showSettings && !showInspector && !showHistory && !showAi) {
            view?.visibility = View.VISIBLE
            view?.post { view.onScreenUpdated() }
        } else {
            keyboardController?.hide()
            view?.visibility = View.INVISIBLE
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                SessionTabsBar(
                    tabs = tabs,
                    activeHandle = activeSession?.mHandle,
                    wakeLockHeld = wakeLockHeld,
                    onToggleWakeLock = { service.toggleWakeLock() },
                    onOpenAi = { showAi = true },
                    onOpenHistory = { showHistory = true },
                    onOpenInspector = { showInspector = true },
                    onOpenSettings = { showSettings = true },
                    onSelectSession = { handle -> service.selectSession(handle) },
                    onCreateSession = { service.createNewSession() },
                    onCloseSession = { handle -> service.closeSession(handle) }
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(DeckColors.Background)
                ) {
                TerminalViewCompose(
                    session = activeSession,
                    screenUpdateVersion = screenVersion,
                    fontSizeSp = settings.fontSizeSp,
                    keepScreenOn = settings.keepScreenOn,
                    smoothInput = settings.smoothInput,
                    onFontSizeChanged = { newSize ->
                        updateSettings(settings.copy(fontSizeSp = newSize))
                    },
                    ctrlActiveState = ctrlActiveState,
                    altActiveState = altActiveState,
                    onConsumeCtrl = { ctrlActiveState.value = false },
                    onConsumeAlt = { altActiveState.value = false },
                    onTerminalViewReady = { view -> terminalView = view },
                    modifier = Modifier
                        .fillMaxSize()
                        .fillMaxWidth()
                        .background(DeckColors.Background)
                )
                    if (settings.smoothInput && activeTab == DeckTab.Terminal && !showSettings && !showInspector && !showHistory && !showAi) {
                        TerminalSmoothOverlay(
                            terminalView = terminalView,
                            session = activeSession,
                            screenUpdateVersion = screenVersion,
                            fontSizeSp = settings.fontSizeSp,
                            cursorStyle = settings.cursorStyle,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                ExtraKeysBar(
                    ctrlActive = ctrlActiveState.value,
                    altActive = altActiveState.value,
                    hapticEnabled = settings.hapticExtraKeys,
                    onKeyAction = { action ->
                        when (action) {
                            ExtraKeyAction.ToggleCtrl -> {
                                ctrlActiveState.value = !ctrlActiveState.value
                            }

                            ExtraKeyAction.ToggleAlt -> {
                                altActiveState.value = !altActiveState.value
                            }

                            is ExtraKeyAction.Literal -> {
                                val session = activeSession ?: return@ExtraKeysBar
                                dispatchLiteralWithModifiers(
                                    session = session,
                                    literal = action.text,
                                    ctrlActive = ctrlActiveState.value,
                                    altActive = altActiveState.value
                                )
                                ctrlActiveState.value = false
                                altActiveState.value = false
                            }

                            is ExtraKeyAction.SpecialKey -> {
                                val session = activeSession ?: return@ExtraKeysBar
                                dispatchSpecialKey(
                                    session = session,
                                    keyCode = action.keyCode,
                                    fallbackSequence = action.fallbackSequence,
                                    ctrlActive = ctrlActiveState.value,
                                    altActive = altActiveState.value
                                )
                                ctrlActiveState.value = false
                                altActiveState.value = false
                            }
                        }
                    }
                )
            }

            if (activeTab == DeckTab.Files) {
                FilesScreen(
                    savedDirPath = savedFilesDir,
                    smoothInput = settings.smoothInput,
                    onDirChanged = { savedFilesDir = it },
                    onOpenInTerminal = { cdCommand ->
                        val session = activeSession ?: service.ensureDefaultSession()
                        if (session.isRunning) {
                            session.write("$cdCommand\r")
                        }
                        activeTab = DeckTab.Terminal
                    }
                )
            }

            if (activeTab == DeckTab.Commands) {
                CommandsScreen(
                    onExecuteCommand = { macro ->
                        val session = activeSession ?: service.ensureDefaultSession()
                        if (session.isRunning) {
                            val normalized = macro.command.replace("\r\n", "\n")
                            val payload = if (macro.autoExecute) "$normalized\r" else normalized
                            session.write(payload)
                        }
                        activeTab = DeckTab.Terminal
                        if (!macro.autoExecute) {
                            terminalView?.post {
                                terminalView?.requestFocus()
                                keyboardController?.show()
                            }
                        }
                    }
                )
            }

            if (activeTab == DeckTab.Ssh) {
                SshScreen(
                    onConnect = { sshCommand ->
                        val newSession = service.createNewSession()
                        pendingSessionCommand = newSession.mHandle to "$sshCommand\r"
                        activeTab = DeckTab.Terminal
                    },
                    onRunCommand = { command ->
                        val session = activeSession ?: service.ensureDefaultSession()
                        if (session.isRunning) {
                            session.write("$command\r")
                        } else {
                            pendingSessionCommand = session.mHandle to "$command\r"
                        }
                        activeTab = DeckTab.Terminal
                    }
                )
            }

            if (showAi) {
                AiAssistantScreen(
                    session = activeSession,
                    onRunCommand = { cmd, autoExecute ->
                        showAi = false
                        activeSession?.write(if (autoExecute) "$cmd\r" else cmd)
                    },
                    onBack = { showAi = false }
                )
            }

            if (showHistory) {
                CommandHistoryScreen(
                    session = activeSession,
                    onSelectCommand = { cmd, autoExecute ->
                        showHistory = false
                        activeSession?.write(if (autoExecute) "$cmd\r" else cmd)
                    },
                    onBack = { showHistory = false }
                )
            }

            if (showInspector) {
                OutputInspectorScreen(
                    session = activeSession,
                    onBack = { showInspector = false }
                )
            }

            if (showSettings) {
                SettingsScreen(
                    settings = settings,
                    onUpdate = ::updateSettings,
                    onBack = { showSettings = false }
                )
            }
        }

        if (!isImeVisible && !showSettings && !showInspector && !showHistory && !showAi) {
            DeckBottomBar(
                activeTab = activeTab,
                onSelectTab = { activeTab = it }
            )
        }
    }
}

@Composable
private fun DeckBottomBar(
    activeTab: DeckTab,
    onSelectTab: (DeckTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeckColors.Background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            DeckTab.entries.forEach { tab ->
                val isSelected = tab == activeTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { onSelectTab(tab) }
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(0.55f)
                                .height(2.dp)
                                .background(DeckColors.Accent)
                        )
                    }
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = tab.glyph,
                            color = if (isSelected) DeckColors.Accent else DeckColors.Muted,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = tab.label,
                            color = if (isSelected) DeckColors.Foreground else DeckColors.Muted,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private fun dispatchLiteralWithModifiers(
    session: TerminalSession,
    literal: String,
    ctrlActive: Boolean,
    altActive: Boolean
) {
    if (!session.isRunning) return
    if (literal.length == 1) {
        val ch = literal[0]
        if (ctrlActive) {
            val ctrlByte = when {
                ch in 'a'..'z' -> ch.code - 'a'.code + 1
                ch in 'A'..'Z' -> ch.code - 'A'.code + 1
                ch == '/' || ch == '_' -> 0x1F
                ch == '[' -> 0x1B
                ch == '\\' -> 0x1C
                ch == ']' -> 0x1D
                else -> ch.code
            }
            session.write(byteArrayOf(ctrlByte.toByte()), 0, 1)
            return
        }
        if (altActive) {
            session.writeCodePoint(true, ch.code)
            return
        }
    }
    session.write(literal)
}

private fun dispatchSpecialKey(
    session: TerminalSession,
    keyCode: Int,
    fallbackSequence: String,
    ctrlActive: Boolean,
    altActive: Boolean
) {
    if (!session.isRunning) return
    val emulator = session.emulator
    var keyMod = 0
    if (ctrlActive) keyMod = keyMod or KeyHandler.KEYMOD_CTRL
    if (altActive) keyMod = keyMod or KeyHandler.KEYMOD_ALT

    val sequence = if (emulator != null) {
        KeyHandler.getCode(
            keyCode,
            keyMod,
            emulator.isCursorKeysApplicationMode,
            emulator.isKeypadApplicationMode
        ) ?: fallbackSequence
    } else {
        fallbackSequence
    }
    session.write(sequence)
}

@Composable
private fun BootstrapOverlay(
    title: String,
    subtitle: String,
    progress: Float?,
    detail: String?,
    error: String?,
    onRetry: (() -> Unit)?
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeckColors.Background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(DeckColors.Surface)
                .border(1.dp, DeckColors.Border, RoundedCornerShape(10.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                color = if (error != null) DeckColors.Error else DeckColors.Accent,
                fontFamily = FontFamily.SansSerif,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = subtitle,
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontSize = 14.sp
            )

            if (error == null) {
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = DeckColors.Accent,
                        trackColor = DeckColors.SurfaceElevated
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = DeckColors.Accent,
                        trackColor = DeckColors.SurfaceElevated
                    )
                }
            }

            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    maxLines = 2
                )
            }

            if (onRetry != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeckColors.Accent,
                        contentColor = DeckColors.OnAccent
                    )
                ) {
                    Text(
                        text = com.deck.terminal.data.tr("Повторить установку", "Retry installation"),
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

private fun formatBytesToMb(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

package com.deck.terminal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.deck.terminal.data.DeckSftpSession
import com.deck.terminal.data.RemoteFileEntry
import com.deck.terminal.data.SshProfile
import com.deck.terminal.data.connectSftp
import com.deck.terminal.data.formatFileSize
import com.deck.terminal.data.formatShortDate
import com.deck.terminal.data.hasUsableSshKey
import com.deck.terminal.data.joinRemotePath
import com.deck.terminal.data.parentRemotePath
import com.deck.terminal.ui.theme.DeckColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
internal fun SftpBrowserScreen(
    profile: SshProfile,
    homeDir: File,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val hasKey = remember(profile, homeDir) { hasUsableSshKey(profile, homeDir) }

    var sftpSession by remember { mutableStateOf<DeckSftpSession?>(null) }
    var isConnecting by remember { mutableStateOf(false) }
    var connectError by remember { mutableStateOf<String?>(null) }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var remoteHome by remember { mutableStateOf("/") }
    var currentPath by remember { mutableStateOf("/") }
    var showHidden by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<RemoteFileEntry>>(emptyList()) }
    var isLoadingDir by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    var editingEntry by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var editorText by remember { mutableStateOf("") }
    var originalText by remember { mutableStateOf("") }
    var editorLoading by remember { mutableStateOf(false) }
    var editorStatus by remember { mutableStateOf<String?>(null) }
    var showUnsavedDialog by remember { mutableStateOf(false) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<RemoteFileEntry?>(null) }

    val hasUnsavedChanges = editingEntry != null && editorText != originalText
    val parentPath = remember(currentPath) { parentRemotePath(currentPath) }

    fun disconnectAndExit() {
        val active = sftpSession
        sftpSession = null
        scope.launch(Dispatchers.IO) { active?.close() }
        onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            val active = sftpSession
            if (active != null) {
                Thread { active.close() }.start()
            }
        }
    }

    fun startConnect(pass: String?) {
        if (isConnecting) return
        isConnecting = true
        connectError = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                connectSftp(
                    profile = profile,
                    homeDir = homeDir,
                    password = pass,
                    keyPassphrase = pass
                )
            }
            isConnecting = false
            res.onSuccess { connected ->
                val startDir = withContext(Dispatchers.IO) { connected.pwd() }
                sftpSession = connected
                remoteHome = startDir
                currentPath = startDir
                refreshTick++
            }.onFailure { err ->
                connectError = err.message ?: com.deck.terminal.data.tr("Не удалось подключиться по SFTP", "SFTP connection failed")
            }
        }
    }

    LaunchedEffect(profile.id) {
        if (hasKey) {
            startConnect(null)
        }
    }

    LaunchedEffect(sftpSession, currentPath, showHidden, refreshTick) {
        val active = sftpSession ?: return@LaunchedEffect
        isLoadingDir = true
        val res = withContext(Dispatchers.IO) { active.listDir(currentPath, showHidden) }
        isLoadingDir = false
        res.onSuccess { list ->
            entries = list
        }.onFailure { err ->
            statusBanner = err.message ?: com.deck.terminal.data.tr("Ошибка чтения папки", "Failed to list directory")
        }
    }

    fun openRemoteFile(entry: RemoteFileEntry) {
        val active = sftpSession ?: return
        editorLoading = true
        editorStatus = null
        statusBanner = null
        scope.launch {
            val res = withContext(Dispatchers.IO) { active.readTextFile(entry.fullPath) }
            editorLoading = false
            res.onSuccess { text ->
                editingEntry = entry
                editorText = text
                originalText = text
            }.onFailure { err ->
                statusBanner = err.message ?: com.deck.terminal.data.tr("Не удалось открыть файл", "Failed to open file")
            }
        }
    }

    fun saveRemoteFile(closeAfterSave: Boolean = false) {
        val active = sftpSession ?: return
        val target = editingEntry ?: return
        editorStatus = com.deck.terminal.data.tr("Загрузка на сервер...", "Uploading to server...")
        scope.launch {
            val res = withContext(Dispatchers.IO) { active.writeTextFile(target.fullPath, editorText) }
            res.onSuccess {
                originalText = editorText
                refreshTick++
                if (closeAfterSave) {
                    editingEntry = null
                    editorStatus = null
                } else {
                    editorStatus = com.deck.terminal.data.tr("Сохранено на сервер", "Saved to server")
                }
            }.onFailure { err ->
                editorStatus = com.deck.terminal.data.tr("Ошибка: ${err.message ?: "нет доступа"}", "Error: ${err.message ?: "access denied"}")
            }
        }
    }

    fun requestCloseEditor() {
        if (hasUnsavedChanges) {
            showUnsavedDialog = true
        } else {
            editingEntry = null
            editorStatus = null
        }
    }

    BackHandler {
        when {
            editingEntry != null -> requestCloseEditor()
            sftpSession != null && parentPath != null -> {
                currentPath = parentPath
                statusBanner = null
            }
            else -> disconnectAndExit()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeckColors.Background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        val openRemote = editingEntry
        if (openRemote != null) {
            FileEditorView(
                file = File(openRemote.name),
                displayPath = "${profile.name}:${openRemote.fullPath}",
                content = editorText,
                hasUnsavedChanges = hasUnsavedChanges,
                isLoading = editorLoading,
                statusText = editorStatus,
                smoothInput = true,
                canRun = false,
                onRun = null,
                onContentChange = {
                    editorText = it
                    if (editorStatus != null) editorStatus = null
                },
                onBack = ::requestCloseEditor,
                onSave = { saveRemoteFile(closeAfterSave = false) }
            )
        } else if (sftpSession == null) {
            SftpConnectView(
                profile = profile,
                hasKey = hasKey,
                isConnecting = isConnecting,
                errorText = connectError,
                password = passwordInput,
                showPassword = showPassword,
                onPasswordChange = { passwordInput = it },
                onToggleShowPassword = { showPassword = !showPassword },
                onConnect = { startConnect(passwordInput) },
                onBack = ::disconnectAndExit
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(DeckColors.SurfaceElevated)
                            .border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp))
                            .clickable(onClick = ::disconnectAndExit)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "←",
                            color = DeckColors.Foreground,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = "SFTP · ${profile.name}",
                            color = DeckColors.Foreground,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentPath,
                            color = DeckColors.Muted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(DeckColors.Accent)
                            .clickable { showCreateDialog = true }
                            .padding(horizontal = 11.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = com.deck.terminal.data.tr("+ Создать", "+ New"),
                            color = DeckColors.OnAccent,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickPathChip(
                        label = "~ Home",
                        selected = currentPath == remoteHome,
                        onClick = { currentPath = remoteHome; statusBanner = null }
                    )
                    QuickPathChip(
                        label = "/",
                        selected = currentPath == "/",
                        onClick = { currentPath = "/"; statusBanner = null }
                    )
                    QuickPathChip(
                        label = "/etc",
                        selected = currentPath == "/etc",
                        onClick = { currentPath = "/etc"; statusBanner = null }
                    )
                    QuickPathChip(
                        label = "/var/log",
                        selected = currentPath == "/var/log",
                        onClick = { currentPath = "/var/log"; statusBanner = null }
                    )
                    QuickPathChip(
                        label = if (showHidden) com.deck.terminal.data.tr("Скрытые: вкл", "Hidden: on") else com.deck.terminal.data.tr("Скрытые: выкл", "Hidden: off"),
                        selected = showHidden,
                        onClick = { showHidden = !showHidden }
                    )
                    QuickPathChip(
                        label = com.deck.terminal.data.tr("Обновить", "Refresh"),
                        selected = false,
                        onClick = { statusBanner = null; refreshTick++ }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(DeckColors.Border)
                )

                if (!statusBanner.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DeckColors.SurfaceElevated)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusBanner.orEmpty(),
                            color = DeckColors.Foreground,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "×",
                            color = DeckColors.Muted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 16.sp,
                            modifier = Modifier
                                .clickable { statusBanner = null }
                                .padding(horizontal = 6.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(DeckColors.Border)
                    )
                }

                if (isLoadingDir) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = com.deck.terminal.data.tr("Чтение каталога...", "Reading directory..."),
                            color = DeckColors.Muted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (parentPath != null) {
                            item(key = "__parent__") {
                                ParentDirRow(onClick = {
                                    currentPath = parentPath
                                    statusBanner = null
                                })
                            }
                        }

                        if (entries.isEmpty()) {
                            item(key = "__empty__") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = com.deck.terminal.data.tr("Папка пуста", "Folder is empty"),
                                        color = DeckColors.Muted,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        } else {
                            items(entries, key = { it.fullPath }) { item ->
                                RemoteFileRow(
                                    entry = item,
                                    onClick = {
                                        if (item.isDirectory) {
                                            currentPath = item.fullPath
                                            statusBanner = null
                                        } else {
                                            openRemoteFile(item)
                                        }
                                    },
                                    onRename = { renameTarget = item },
                                    onDelete = { deleteTarget = item }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            onDismiss = { showUnsavedDialog = false },
            onDiscard = {
                showUnsavedDialog = false
                editingEntry = null
                editorStatus = null
            },
            onSaveAndClose = {
                showUnsavedDialog = false
                saveRemoteFile(closeAfterSave = true)
            }
        )
    }

    if (showCreateDialog) {
        CreateEntryDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, isFolder ->
                showCreateDialog = false
                val active = sftpSession ?: return@CreateEntryDialog
                val newPath = joinRemotePath(currentPath, name)
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        if (isFolder) active.createDirectory(newPath) else active.createEmptyFile(newPath)
                    }
                    res.onSuccess {
                        statusBanner = if (isFolder) com.deck.terminal.data.tr("Создана папка: $name", "Folder created: $name") else com.deck.terminal.data.tr("Создан файл: $name", "File created: $name")
                        refreshTick++
                    }.onFailure { err ->
                        statusBanner = err.message ?: com.deck.terminal.data.tr("Ошибка создания", "Creation failed")
                    }
                }
            }
        )
    }

    renameTarget?.let { target ->
        RenameEntryDialog(
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                renameTarget = null
                if (newName == target.name) return@RenameEntryDialog
                val active = sftpSession ?: return@RenameEntryDialog
                val newPath = joinRemotePath(currentPath, newName)
                scope.launch {
                    val res = withContext(Dispatchers.IO) { active.rename(target.fullPath, newPath) }
                    res.onSuccess {
                        statusBanner = com.deck.terminal.data.tr("Переименовано в $newName", "Renamed to $newName")
                        refreshTick++
                    }.onFailure { err ->
                        statusBanner = err.message ?: com.deck.terminal.data.tr("Ошибка переименования", "Rename failed")
                    }
                }
            }
        )
    }

    deleteTarget?.let { target ->
        RemoteDeleteDialog(
            entry = target,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                val active = sftpSession ?: return@RemoteDeleteDialog
                scope.launch {
                    val res = withContext(Dispatchers.IO) { active.delete(target) }
                    res.onSuccess {
                        statusBanner = com.deck.terminal.data.tr("Удалено: ${target.name}", "Deleted: ${target.name}")
                        refreshTick++
                    }.onFailure { err ->
                        statusBanner = err.message ?: com.deck.terminal.data.tr("Ошибка удаления", "Delete failed")
                    }
                }
            }
        )
    }
}

@Composable
private fun SftpConnectView(
    profile: SshProfile,
    hasKey: Boolean,
    isConnecting: Boolean,
    errorText: String?,
    password: String,
    showPassword: Boolean,
    onPasswordChange: (String) -> Unit,
    onToggleShowPassword: () -> Unit,
    onConnect: () -> Unit,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "←",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
            Column(modifier = Modifier.padding(start = 10.dp)) {
                Text(
                    text = "SFTP · ${profile.name}",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                Text(
                    text = "${profile.user.ifBlank { "root" }}@${profile.host}:${profile.port}",
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isConnecting) {
                    com.deck.terminal.data.tr("Подключение к серверу...", "Connecting to server...")
                } else if (hasKey) {
                    com.deck.terminal.data.tr("Введи пароль сервера или passphrase от SSH-ключа", "Enter server password or SSH key passphrase")
                } else {
                    com.deck.terminal.data.tr("Введи пароль для SFTP-подключения", "Enter password for SFTP connection")
                },
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.sp
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeckColors.Surface)
                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    singleLine = true,
                    enabled = !isConnecting,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.weight(1f),
                    textStyle = TextStyle(
                        color = DeckColors.Foreground,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    ),
                    cursorBrush = SolidColor(DeckColors.Accent),
                    decorationBox = { inner ->
                        if (password.isEmpty()) {
                            Text(
                                text = com.deck.terminal.data.tr("Пароль (или оставь пустым для ключа)...", "Password (or leave empty for key)..."),
                                color = DeckColors.Muted,
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 12.sp
                            )
                        }
                        inner()
                    }
                )
                Text(
                    text = if (showPassword) com.deck.terminal.data.tr("Скрыть", "Hide") else com.deck.terminal.data.tr("Показ.", "Show"),
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clickable(onClick = onToggleShowPassword)
                        .padding(start = 8.dp)
                )
            }

            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText,
                    color = DeckColors.Error,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isConnecting) DeckColors.SurfaceElevated else DeckColors.Accent)
                    .clickable(enabled = !isConnecting, onClick = onConnect)
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isConnecting) com.deck.terminal.data.tr("Подключение...", "Connecting...") else com.deck.terminal.data.tr("Подключиться по SFTP", "Connect via SFTP"),
                    color = if (isConnecting) DeckColors.Muted else DeckColors.OnAccent,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun RemoteFileRow(
    entry: RemoteFileEntry,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val badge = remember(entry.name, entry.isDirectory) {
        if (entry.isDirectory) {
            "DIR"
        } else {
            entry.name.substringAfterLast('.', "").uppercase(Locale.US).take(4).ifBlank { "FILE" }
        }
    }
    val meta = remember(entry) {
        val date = formatShortDate(entry.modifiedMillis)
        val perm = entry.permissionsText.take(10)
        if (entry.isDirectory) {
            com.deck.terminal.data.tr("Папка · $perm", "Folder · $perm")
        } else {
            "${formatFileSize(entry.sizeBytes)} · $date · $perm"
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (entry.isDirectory) DeckColors.SurfacePressed else DeckColors.SurfaceElevated)
                .border(
                    width = 1.dp,
                    color = if (entry.isDirectory) DeckColors.BorderStrong else DeckColors.Border,
                    shape = RoundedCornerShape(6.dp)
                )
                .padding(vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badge,
                color = if (entry.isDirectory) DeckColors.Accent else DeckColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                maxLines = 1
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
        ) {
            Text(
                text = entry.name,
                color = DeckColors.Foreground,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = meta,
                color = DeckColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onRename)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Text(
                text = com.deck.terminal.data.tr("Имя", "Rename"),
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.sp
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onDelete)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Text(
                text = "×",
                color = DeckColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 16.sp
            )
        }
    }
}

@Composable
private fun RemoteDeleteDialog(
    entry: RemoteFileEntry,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DeckColors.Surface)
                .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(12.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (entry.isDirectory) com.deck.terminal.data.tr("Удалить папку на сервере?", "Delete remote folder?") else com.deck.terminal.data.tr("Удалить файл на сервере?", "Delete remote file?"),
                color = DeckColors.Foreground,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
            Text(
                text = com.deck.terminal.data.tr("«${entry.fullPath}» будет удалён на удалённом сервере безвозвратно.", "${entry.fullPath} will be permanently deleted on the remote server."),
                color = DeckColors.Muted,
                fontSize = 13.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(com.deck.terminal.data.tr("Отмена", "Cancel"), color = DeckColors.Muted, fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeckColors.Error,
                        contentColor = DeckColors.OnAccent
                    )
                ) {
                    Text(com.deck.terminal.data.tr("Удалить", "Delete"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

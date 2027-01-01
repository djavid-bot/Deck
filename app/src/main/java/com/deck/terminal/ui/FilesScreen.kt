package com.deck.terminal.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.deck.terminal.data.FileEntry
import com.deck.terminal.data.ClipboardOp
import com.deck.terminal.data.FileClipboardItem
import com.deck.terminal.data.buildTerminalExtractCommand
import com.deck.terminal.data.compressToZip
import com.deck.terminal.data.copyOrMoveEntry
import com.deck.terminal.data.extractZipFile
import com.deck.terminal.data.isArchiveFile
import com.deck.terminal.data.isZipLikeFile
import com.deck.terminal.data.GitRepoSummary
import com.deck.terminal.data.WifiShareManager
import com.deck.terminal.data.findGitRoot
import com.deck.terminal.data.loadGitRepoSummary
import com.deck.terminal.data.buildTerminalCdCommand
import com.deck.terminal.data.ensureStorageSymlinks
import com.deck.terminal.data.formatDisplayPath
import com.deck.terminal.data.getDownloadsDir
import com.deck.terminal.data.getSdCardDir
import com.deck.terminal.data.hasStoragePermission
import com.deck.terminal.data.isSameFile
import com.deck.terminal.data.loadDirectoryEntries
import com.deck.terminal.data.openAllFilesAccessSettings
import com.deck.terminal.data.readTextFileSafe
import com.deck.terminal.data.buildTerminalRunCommand
import com.deck.terminal.data.isRunnableFile
import com.deck.terminal.data.shareFile
import com.deck.terminal.data.toggleFileExecutable
import com.deck.terminal.ui.theme.DeckColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun FilesScreen(
    savedDirPath: String?,
    onDirChanged: (String) -> Unit,
    onOpenInTerminal: (String) -> Unit,
    smoothInput: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val filesRoot = remember(context) { context.filesDir }
    val homeDir = remember(filesRoot) {
        File(filesRoot, "home").apply { if (!exists()) mkdirs() }
    }
    val usrDir = remember(filesRoot) { File(filesRoot, "usr") }
    val sdCardDir = remember { getSdCardDir() }
    val downloadsDir = remember { getDownloadsDir() }

    var currentDir by remember(savedDirPath) {
        val restored = savedDirPath?.let(::File)?.takeIf { it.isDirectory && it.canRead() }
        mutableStateOf(restored ?: homeDir)
    }
    var hasStorageAccess by remember { mutableStateOf(hasStoragePermission(context)) }
    var pendingStorageTarget by remember { mutableStateOf<File?>(null) }
    var showHidden by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    var editingFile by remember { mutableStateOf<File?>(null) }
    var editorText by remember { mutableStateOf("") }
    var originalText by remember { mutableStateOf("") }
    var editorLoading by remember { mutableStateOf(false) }
    var editorStatus by remember { mutableStateOf<String?>(null) }
    var showUnsavedDialog by remember { mutableStateOf(false) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<FileEntry?>(null) }
    var showGitPanel by remember { mutableStateOf(false) }
    var gitRepoRoot by remember { mutableStateOf<File?>(null) }
    var gitSummary by remember { mutableStateOf<GitRepoSummary?>(null) }
    val wifiState by WifiShareManager.state.collectAsState()
    var clipboardItem by remember { mutableStateOf<FileClipboardItem?>(null) }
    var fileOpBusy by remember { mutableStateOf(false) }

    val hasUnsavedChanges = editingFile != null && editorText != originalText
    val canGoUp = remember(currentDir, filesRoot, sdCardDir) {
        val currentPath = runCatching { currentDir.canonicalPath }.getOrDefault(currentDir.absolutePath)
        val rootPath = runCatching { filesRoot.canonicalPath }.getOrDefault(filesRoot.absolutePath)
        val sdPath = runCatching { sdCardDir.canonicalPath }.getOrDefault(sdCardDir.absolutePath)
        currentPath != rootPath && currentPath != sdPath && currentDir.parentFile?.canRead() == true
    }

    fun navigateTo(dir: File) {
        currentDir = dir
        onDirChanged(dir.absolutePath)
        statusBanner = null
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = hasStoragePermission(context)
        hasStorageAccess = granted
        val target = pendingStorageTarget
        pendingStorageTarget = null
        if (granted) {
            scope.launch(Dispatchers.IO) { ensureStorageSymlinks(homeDir) }
            if (target != null) {
                navigateTo(if (target.isDirectory) target else sdCardDir)
                refreshTick++
            }
        } else {
            statusBanner = com.deck.terminal.data.tr("Разрешение на доступ к памяти не выдано", "Storage permission not granted")
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = hasStoragePermission(context)
                hasStorageAccess = granted
                if (granted) {
                    scope.launch(Dispatchers.IO) { ensureStorageSymlinks(homeDir) }
                    val target = pendingStorageTarget
                    if (target != null) {
                        pendingStorageTarget = null
                        navigateTo(if (target.isDirectory) target else sdCardDir)
                        refreshTick++
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(hasStorageAccess) {
        if (hasStorageAccess) {
            withContext(Dispatchers.IO) { ensureStorageSymlinks(homeDir) }
        }
    }

    fun openStorageDir(target: File) {
        if (hasStoragePermission(context)) {
            hasStorageAccess = true
            scope.launch(Dispatchers.IO) { ensureStorageSymlinks(homeDir) }
            navigateTo(if (target.isDirectory) target else sdCardDir)
        } else {
            pendingStorageTarget = target
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (!openAllFilesAccessSettings(context)) {
                    pendingStorageTarget = null
                    statusBanner = com.deck.terminal.data.tr("Открой Настройки → Приложения → Deck → Разрешения", "Open Settings → Apps → Deck → Permissions")
                }
            } else {
                storagePermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    )
                )
            }
        }
    }

    fun openFileInEditor(file: File) {
        editorLoading = true
        editorStatus = null
        statusBanner = null
        scope.launch {
            val result: Result<String> = withContext(Dispatchers.IO) {
                readTextFileSafe(file)
            }
            editorLoading = false
            result.onSuccess { text ->
                editingFile = file
                editorText = text
                originalText = text
            }.onFailure { err ->
                statusBanner = err.message ?: com.deck.terminal.data.tr("Не удалось открыть файл", "Failed to open file")
            }
        }
    }

    fun saveCurrentFile(closeAfterSave: Boolean = false) {
        val target = editingFile ?: return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { target.writeText(editorText, Charsets.UTF_8) }
            }
            result.onSuccess {
                originalText = editorText
                refreshTick++
                if (closeAfterSave) {
                    editingFile = null
                    editorStatus = null
                } else {
                    editorStatus = com.deck.terminal.data.tr("Сохранено", "Saved")
                }
            }.onFailure { err ->
                editorStatus = com.deck.terminal.data.tr("Ошибка: ${err.message ?: "нет доступа"}", "Error: ${err.message ?: "access denied"}")
            }
        }
    }

    fun saveAndRunCurrentFile() {
        val target = editingFile ?: return
        scope.launch {
            if (hasUnsavedChanges) {
                val saved = withContext(Dispatchers.IO) {
                    runCatching { target.writeText(editorText, Charsets.UTF_8) }
                }
                if (saved.isFailure) {
                    editorStatus = com.deck.terminal.data.tr("Ошибка сохранения перед запуском", "Failed to save before running")
                    return@launch
                }
                originalText = editorText
                refreshTick++
            }
            onOpenInTerminal(buildTerminalRunCommand(target, filesRoot))
        }
    }

    fun requestCloseEditor() {
        if (hasUnsavedChanges) {
            showUnsavedDialog = true
        } else {
            editingFile = null
            editorStatus = null
        }
    }

    LaunchedEffect(wifiState.uploadedCount) {
        if (wifiState.uploadedCount > 0) refreshTick++
    }

    LaunchedEffect(currentDir, refreshTick) {
        val foundRoot = withContext(Dispatchers.IO) { findGitRoot(currentDir, filesRoot) }
        gitRepoRoot = foundRoot
        gitSummary = if (foundRoot != null) {
            withContext(Dispatchers.IO) { loadGitRepoSummary(context, foundRoot) }
        } else {
            showGitPanel = false
            null
        }
    }

    LaunchedEffect(currentDir, showHidden, refreshTick) {
        isLoading = true
        entries = withContext(Dispatchers.IO) {
            loadDirectoryEntries(currentDir, showHidden)
        }
        isLoading = false
    }

    BackHandler(enabled = showGitPanel || editingFile != null || canGoUp) {
        if (showGitPanel) {
            showGitPanel = false
            refreshTick++
        } else if (editingFile != null) {
            requestCloseEditor()
        } else if (canGoUp) {
            currentDir.parentFile?.let(::navigateTo)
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
        val openFile = editingFile
        val activeGitRoot = gitRepoRoot
        if (showGitPanel && activeGitRoot != null) {
            GitPanelScreen(
                repoRoot = activeGitRoot,
                onBack = {
                    showGitPanel = false
                    refreshTick++
                },
                onOpenTerminalCommand = { cmd ->
                    showGitPanel = false
                    onOpenInTerminal(cmd)
                }
            )
        } else if (openFile != null) {
            FileEditorView(
                file = openFile,
                displayPath = formatDisplayPath(openFile, homeDir, filesRoot),
                content = editorText,
                hasUnsavedChanges = hasUnsavedChanges,
                isLoading = editorLoading,
                statusText = editorStatus,
                smoothInput = smoothInput,
                canRun = isRunnableFile(openFile),
                onRun = ::saveAndRunCurrentFile,
                onContentChange = {
                    editorText = it
                    if (editorStatus != null) editorStatus = null
                },
                onBack = { requestCloseEditor() },
                onSave = { saveCurrentFile(closeAfterSave = false) }
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
                    ) {
                        Text(
                            text = com.deck.terminal.data.tr("Файлы", "Files"),
                            color = DeckColors.Foreground,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            maxLines = 1
                        )
                        Text(
                            text = formatDisplayPath(currentDir, homeDir, filesRoot),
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
                            .background(DeckColors.SurfaceElevated)
                            .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(8.dp))
                            .clickable {
                                onOpenInTerminal(buildTerminalCdCommand(currentDir, filesRoot))
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = ">_",
                            color = DeckColors.Foreground,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(DeckColors.Accent)
                            .clickable { showCreateDialog = true }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = com.deck.terminal.data.tr("+ Создать", "+ New"),
                            color = DeckColors.OnAccent,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickPathChip(
                        label = "~ Home",
                        selected = isSameFile(currentDir, homeDir),
                        onClick = { navigateTo(homeDir) }
                    )
                    QuickPathChip(
                        label = "SD",
                        selected = isSameFile(currentDir, sdCardDir),
                        onClick = { openStorageDir(sdCardDir) }
                    )
                    QuickPathChip(
                        label = com.deck.terminal.data.tr("Загрузки", "Downloads"),
                        selected = isSameFile(currentDir, downloadsDir),
                        onClick = { openStorageDir(downloadsDir) }
                    )
                    if (usrDir.isDirectory) {
                        QuickPathChip(
                            label = "usr",
                            selected = isSameFile(currentDir, usrDir),
                            onClick = { navigateTo(usrDir) }
                        )
                    }
                    QuickPathChip(
                        label = if (showHidden) com.deck.terminal.data.tr("Скрытые: вкл", "Hidden: on") else com.deck.terminal.data.tr("Скрытые: выкл", "Hidden: off"),
                        selected = showHidden,
                        onClick = { showHidden = !showHidden }
                    )
                    QuickPathChip(
                        label = if (wifiState.isRunning && wifiState.rootDir != null && isSameFile(wifiState.rootDir!!, currentDir)) com.deck.terminal.data.tr("Wi-Fi: вкл", "Wi-Fi: on") else "Wi-Fi",
                        selected = wifiState.isRunning,
                        onClick = {
                            val same = wifiState.rootDir?.let { isSameFile(it, currentDir) } == true
                            if (wifiState.isRunning && same) {
                                WifiShareManager.stop()
                            } else {
                                WifiShareManager.start(currentDir)
                            }
                        }
                    )
                    QuickPathChip(
                        label = com.deck.terminal.data.tr("Обновить", "Refresh"),
                        selected = false,
                        onClick = {
                            statusBanner = null
                            refreshTick++
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(DeckColors.Border)
                )

                    clipboardItem?.let { clip ->
                        FileClipboardBanner(
                            item = clip,
                            busy = fileOpBusy,
                            onPaste = {
                                if (fileOpBusy) return@FileClipboardBanner
                                fileOpBusy = true
                                statusBanner = if (clip.op == ClipboardOp.COPY) com.deck.terminal.data.tr("Копирование...", "Copying...") else com.deck.terminal.data.tr("Перемещение...", "Moving...")
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        copyOrMoveEntry(clip.source, currentDir, clip.op)
                                    }
                                    fileOpBusy = false
                                    res.onSuccess { dest ->
                                        val label = if (clip.op == ClipboardOp.COPY) com.deck.terminal.data.tr("Скопировано", "Copied") else com.deck.terminal.data.tr("Перемещено", "Moved")
                                        statusBanner = "$label: ${dest.name}"
                                        if (clip.op == ClipboardOp.MOVE) clipboardItem = null
                                        refreshTick++
                                    }.onFailure { err ->
                                        statusBanner = err.message ?: com.deck.terminal.data.tr("Ошибка операции", "Operation failed")
                                    }
                                }
                            },
                            onCancel = { clipboardItem = null }
                        )
                    }

                    if (wifiState.isRunning || wifiState.error != null) {
                        WifiShareBanner(
                            state = wifiState,
                            onStop = { WifiShareManager.stop() }
                        )
                    }

                    gitSummary?.let { summary ->
                        GitRepoBanner(
                            summary = summary,
                            onOpen = { showGitPanel = true }
                        )
                    }

                if (!statusBanner.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DeckColors.SurfaceElevated)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusBanner.orEmpty(),
                            color = DeckColors.Error,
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

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = com.deck.terminal.data.tr("Загрузка...", "Loading..."),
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
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (canGoUp) {
                            item(key = "__parent__") {
                                ParentDirRow(
                                    onClick = { currentDir.parentFile?.let(::navigateTo) }
                                )
                            }
                        }

                        if (entries.isEmpty()) {
                            item(key = "__empty__") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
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
                            items(entries, key = { it.file.absolutePath }) { entry ->
                                FileEntryRow(
                                    entry = entry,
                                    onClick = {
                                        if (entry.isDirectory) {
                                            navigateTo(entry.file)
                                        } else {
                                            openFileInEditor(entry.file)
                                        }
                                    },
                                    onRun = if (!entry.isDirectory && isRunnableFile(entry.file)) {
                                        { onOpenInTerminal(buildTerminalRunCommand(entry.file, filesRoot)) }
                                    } else null,
                                    onToggleExecutable = if (!entry.isDirectory) {
                                        {
                                            scope.launch {
                                                val res = withContext(Dispatchers.IO) {
                                                    toggleFileExecutable(entry.file, !entry.isExecutable)
                                                }
                                                res.onSuccess { enabled ->
                                                    statusBanner = if (enabled) "chmod +x: ${entry.name}" else "chmod -x: ${entry.name}"
                                                    refreshTick++
                                                }.onFailure { err ->
                                                    statusBanner = err.message ?: com.deck.terminal.data.tr("Не удалось изменить права", "Failed to change permissions")
                                                }
                                            }
                                        }
                                    } else null,
                                    onShare = if (!entry.isDirectory) {
                                        {
                                            shareFile(context, entry.file).onFailure { err ->
                                                statusBanner = err.message ?: com.deck.terminal.data.tr("Не удалось поделиться файлом", "Failed to share file")
                                            }
                                        }
                                    } else null,
                                    onCopy = {
                                        clipboardItem = FileClipboardItem(entry.file, ClipboardOp.COPY)
                                        statusBanner = com.deck.terminal.data.tr("Копировать: ${entry.name}", "Copy: ${entry.name}")
                                    },
                                    onMove = {
                                        clipboardItem = FileClipboardItem(entry.file, ClipboardOp.MOVE)
                                        statusBanner = com.deck.terminal.data.tr("Переместить: ${entry.name}", "Move: ${entry.name}")
                                    },
                                    onZip = {
                                        if (!fileOpBusy) {
                                            fileOpBusy = true
                                            statusBanner = com.deck.terminal.data.tr("Упаковка ${entry.name} в .zip...", "Zipping ${entry.name}...")
                                            scope.launch {
                                                val res = withContext(Dispatchers.IO) { compressToZip(entry.file, currentDir) }
                                                fileOpBusy = false
                                                res.onSuccess { zip ->
                                                    statusBanner = com.deck.terminal.data.tr("Создан архив: ${zip.name}", "Archive created: ${zip.name}")
                                                    refreshTick++
                                                }.onFailure { err ->
                                                    statusBanner = err.message ?: com.deck.terminal.data.tr("Ошибка создания архива", "Failed to create archive")
                                                }
                                            }
                                        }
                                    },
                                    onExtract = if (!entry.isDirectory && isArchiveFile(entry.file)) {
                                        {
                                            if (isZipLikeFile(entry.file)) {
                                                if (!fileOpBusy) {
                                                    fileOpBusy = true
                                                    statusBanner = com.deck.terminal.data.tr("Распаковка ${entry.name}...", "Extracting ${entry.name}...")
                                                    scope.launch {
                                                        val res = withContext(Dispatchers.IO) { extractZipFile(entry.file, currentDir) }
                                                        fileOpBusy = false
                                                        res.onSuccess { outDir ->
                                                            statusBanner = com.deck.terminal.data.tr("Распаковано в: ${outDir.name}", "Extracted to: ${outDir.name}")
                                                            refreshTick++
                                                        }.onFailure { err ->
                                                            statusBanner = err.message ?: com.deck.terminal.data.tr("Ошибка распаковки", "Extraction failed")
                                                        }
                                                    }
                                                }
                                            } else {
                                                onOpenInTerminal(buildTerminalExtractCommand(entry.file, filesRoot))
                                            }
                                        }
                                    } else null,
                                    onRename = { renameTarget = entry },
                                    onDelete = { deleteTarget = entry }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateEntryDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, isFolder ->
                showCreateDialog = false
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val target = File(currentDir, name)
                            if (target.exists()) error(com.deck.terminal.data.tr("Уже существует: $name", "Already exists: $name"))
                            if (isFolder) {
                                if (!target.mkdirs()) error(com.deck.terminal.data.tr("Не удалось создать папку", "Failed to create folder"))
                            } else {
                                target.parentFile?.mkdirs()
                                if (!target.createNewFile()) error(com.deck.terminal.data.tr("Не удалось создать файл", "Failed to create file"))
                            }
                            target
                        }
                    }
                    result.onSuccess { created ->
                        statusBanner = null
                        refreshTick++
                        if (!isFolder) openFileInEditor(created)
                    }.onFailure { err ->
                        statusBanner = err.message ?: com.deck.terminal.data.tr("Ошибка создания", "Creation failed")
                    }
                }
            }
        )
    }

    renameTarget?.let { entry ->
        RenameEntryDialog(
            initialName = entry.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                renameTarget = null
                if (newName == entry.name) return@RenameEntryDialog
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val dest = File(entry.file.parentFile, newName)
                            if (dest.exists()) error(com.deck.terminal.data.tr("Имя уже занято: $newName", "Name already exists: $newName"))
                            if (!entry.file.renameTo(dest)) error(com.deck.terminal.data.tr("Не удалось переименовать", "Failed to rename"))
                        }
                    }
                    result.onSuccess {
                        statusBanner = null
                        refreshTick++
                    }.onFailure { err ->
                        statusBanner = err.message ?: com.deck.terminal.data.tr("Ошибка переименования", "Rename failed")
                    }
                }
            }
        )
    }

    deleteTarget?.let { entry ->
        DeleteEntryDialog(
            entry = entry,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val ok = if (entry.isDirectory) {
                                entry.file.deleteRecursively()
                            } else {
                                entry.file.delete()
                            }
                            if (!ok) error(com.deck.terminal.data.tr("Не удалось удалить ${entry.name}", "Failed to delete ${entry.name}"))
                        }
                    }
                    result.onSuccess {
                        statusBanner = null
                        refreshTick++
                    }.onFailure { err ->
                        statusBanner = err.message ?: com.deck.terminal.data.tr("Ошибка удаления", "Delete failed")
                    }
                }
            }
        )
    }

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            onDismiss = { showUnsavedDialog = false },
            onDiscard = {
                showUnsavedDialog = false
                editingFile = null
                editorStatus = null
            },
            onSaveAndClose = {
                showUnsavedDialog = false
                saveCurrentFile(closeAfterSave = true)
            }
        )
    }
}

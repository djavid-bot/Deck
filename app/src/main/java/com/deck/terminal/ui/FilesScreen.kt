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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.deck.terminal.ui.theme.DeckColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_EDITABLE_BYTES = 512L * 1024L

private data class FileEntry(
    val file: File,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long
)

@Composable
fun FilesScreen(
    savedDirPath: String?,
    onDirChanged: (String) -> Unit,
    onOpenInTerminal: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val filesRoot = remember(context) { context.filesDir }
    val homeDir = remember(filesRoot) {
        File(filesRoot, "home").apply { if (!exists()) mkdirs() }
    }
    val usrDir = remember(filesRoot) { File(filesRoot, "usr") }

    var currentDir by remember(savedDirPath) {
        val restored = savedDirPath?.let(::File)?.takeIf { it.isDirectory && it.canRead() }
        mutableStateOf(restored ?: homeDir)
    }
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

    val hasUnsavedChanges = editingFile != null && editorText != originalText
    val canGoUp = remember(currentDir, filesRoot) {
        val currentPath = runCatching { currentDir.canonicalPath }.getOrDefault(currentDir.absolutePath)
        val rootPath = runCatching { filesRoot.canonicalPath }.getOrDefault(filesRoot.absolutePath)
        currentPath != rootPath && currentDir.parentFile?.canRead() == true
    }

    fun navigateTo(dir: File) {
        currentDir = dir
        onDirChanged(dir.absolutePath)
        statusBanner = null
    }

    fun openFileInEditor(file: File) {
        editorLoading = true
        editorStatus = null
        statusBanner = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                readTextFileSafe(file)
            }
            editorLoading = false
            result.onSuccess { text ->
                editingFile = file
                editorText = text
                originalText = text
            }.onFailure { err ->
                statusBanner = err.message ?: "Не удалось открыть файл"
            }
        }
    }

    fun saveCurrentFile(closeAfterSave: Boolean = false) {
        val target = editingFile ?: return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    target.writeText(editorText, Charsets.UTF_8)
                }
            }
            result.onSuccess {
                originalText = editorText
                refreshTick++
                if (closeAfterSave) {
                    editingFile = null
                    editorStatus = null
                } else {
                    editorStatus = "Сохранено"
                }
            }.onFailure { err ->
                editorStatus = "Ошибка: ${err.message ?: "нет доступа"}"
            }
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

    LaunchedEffect(currentDir, showHidden, refreshTick) {
        isLoading = true
        val loaded = withContext(Dispatchers.IO) {
            loadDirectoryEntries(currentDir, showHidden)
        }
        entries = loaded
        isLoading = false
    }

    BackHandler(enabled = editingFile != null || canGoUp) {
        if (editingFile != null) {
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
        if (openFile != null) {
            FileEditorView(
                file = openFile,
                displayPath = formatDisplayPath(openFile, homeDir, filesRoot),
                content = editorText,
                hasUnsavedChanges = hasUnsavedChanges,
                isLoading = editorLoading,
                statusText = editorStatus,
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
                            text = "Файлы",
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
                                val cdCmd = buildTerminalCdCommand(currentDir, filesRoot)
                                onOpenInTerminal(cdCmd)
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
                            text = "+ Создать",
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
                    if (usrDir.isDirectory) {
                        QuickPathChip(
                            label = "usr",
                            selected = isSameFile(currentDir, usrDir),
                            onClick = { navigateTo(usrDir) }
                        )
                    }
                    QuickPathChip(
                        label = if (showHidden) "Скрытые: вкл" else "Скрытые: выкл",
                        selected = showHidden,
                        onClick = { showHidden = !showHidden }
                    )
                    QuickPathChip(
                        label = "Обновить",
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
                            text = "Загрузка...",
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
                                        text = "Папка пуста",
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
                            if (target.exists()) error("Уже существует: $name")
                            if (isFolder) {
                                if (!target.mkdirs()) error("Не удалось создать папку")
                            } else {
                                target.parentFile?.mkdirs()
                                if (!target.createNewFile()) error("Не удалось создать файл")
                            }
                            target
                        }
                    }
                    result.onSuccess { created ->
                        statusBanner = null
                        refreshTick++
                        if (!isFolder) {
                            openFileInEditor(created)
                        }
                    }.onFailure { err ->
                        statusBanner = err.message ?: "Ошибка создания"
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
                            if (dest.exists()) error("Имя уже занято: $newName")
                            if (!entry.file.renameTo(dest)) error("Не удалось переименовать")
                        }
                    }
                    result.onSuccess {
                        statusBanner = null
                        refreshTick++
                    }.onFailure { err ->
                        statusBanner = err.message ?: "Ошибка переименования"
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
                            if (!ok) error("Не удалось удалить ${entry.name}")
                        }
                    }
                    result.onSuccess {
                        statusBanner = null
                        refreshTick++
                    }.onFailure { err ->
                        statusBanner = err.message ?: "Ошибка удаления"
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

@Composable
private fun FileEditorView(
    file: File,
    displayPath: String,
    content: String,
    hasUnsavedChanges: Boolean,
    isLoading: Boolean,
    statusText: String?,
    onContentChange: (String) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    val lineCount = remember(content) {
        if (content.isEmpty()) 1 else content.count { it == '\n' } + 1
    }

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
                    fontSize = 14.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    text = if (hasUnsavedChanges) "${file.name} *" else file.name,
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusText ?: "$lineCount строк · $displayPath",
                    color = if (statusText?.startsWith("Ошибка") == true) DeckColors.Error else DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (hasUnsavedChanges) DeckColors.Accent else DeckColors.SurfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (hasUnsavedChanges) DeckColors.Accent else DeckColors.Border,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable(enabled = hasUnsavedChanges, onClick = onSave)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Сохранить",
                    color = if (hasUnsavedChanges) DeckColors.OnAccent else DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )

        if (isLoading) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Чтение файла...",
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(DeckColors.Surface)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                BasicTextField(
                    value = content,
                    onValueChange = onContentChange,
                    modifier = Modifier.fillMaxSize(),
                    textStyle = TextStyle(
                        color = DeckColors.Foreground,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    ),
                    cursorBrush = SolidColor(DeckColors.Accent),
                    decorationBox = { innerTextField ->
                        if (content.isEmpty()) {
                            Text(
                                text = "Пустой файл. Начни вводить код или текст...",
                                color = DeckColors.Muted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp
                            )
                        }
                        innerTextField()
                    }
                )
            }
        }
    }
}

@Composable
private fun QuickPathChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) DeckColors.Accent else DeckColors.SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (selected) DeckColors.Accent else DeckColors.Border,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) DeckColors.OnAccent else DeckColors.Muted,
            fontFamily = FontFamily.SansSerif,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ParentDirRow(onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.SurfaceElevated)
            .border(1.dp, DeckColors.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "..",
            color = DeckColors.Accent,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Уровень выше",
            color = DeckColors.Muted,
            fontFamily = FontFamily.SansSerif,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun FileEntryRow(
    entry: FileEntry,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val badgeText = remember(entry.name, entry.isDirectory) {
        if (entry.isDirectory) {
            "DIR"
        } else {
            entry.name.substringAfterLast('.', "")
                .uppercase(Locale.US)
                .take(4)
                .ifBlank { "FILE" }
        }
    }
    val metaText = remember(entry.isDirectory, entry.sizeBytes, entry.lastModified) {
        val date = formatShortDate(entry.lastModified)
        if (entry.isDirectory) "Папка · $date" else "${formatFileSize(entry.sizeBytes)} ·$date"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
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
                text = badgeText,
                color = if (entry.isDirectory) DeckColors.Accent else DeckColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                maxLines = 1,
                softWrap = false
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
                text = metaText,
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 11.sp,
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
                text = "Имя",
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false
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
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CreateEntryDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, isFolder: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var isFolder by remember { mutableStateOf(false) }
    val trimmed = name.trim()
    val valid = trimmed.isNotEmpty() && !trimmed.contains('/') && trimmed != "." && trimmed != ".."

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
                text = "Создать",
                color = DeckColors.Foreground,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickPathChip(
                    label = "Файл",
                    selected = !isFolder,
                    onClick = { isFolder = false }
                )
                QuickPathChip(
                    label = "Папка",
                    selected = isFolder,
                    onClick = { isFolder

cat << 'EOF' > ~/Deck/app/src/main/java/com/deck/terminal/ui/TerminalScreen.kt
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.bootstrap.BootstrapState
import com.deck.terminal.service.TerminalSessionService
import com.deck.terminal.ui.theme.DeckColors
import com.termux.terminal.KeyHandler
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

private enum class DeckTab(val glyph: String, val label: String) {
    Terminal(">_", "Терминал"),
    Files("~/", "Файлы"),
    Commands("#", "Команды")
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
                        subtitle = "Подключение к фоновому сервису сессий...",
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
                    subtitle = "Проверка Linux-окружения...",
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
                    title = "Инициализация окружения",
                    subtitle = "Загрузка bootstrap-${state.abi}.zip ($percent)",
                    progress = state.progress,
                    detail = "${state.releaseTag} · $sizeLabel",
                    error = null,
                    onRetry = null
                )
            }

            is BootstrapState.Extracting -> {
                BootstrapOverlay(
                    title = "Инициализация окружения",
                    subtitle = "Распаковка файлов (${state.filesExtracted})",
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
                    title = "Инициализация окружения",
                    subtitle = "Создание симлинков (${state.symlinksCreated} / ${state.totalSymlinks})",
                    progress = ratio,
                    detail = "SYMLINKS.txt → Os.symlink",
                    error = null,
                    onRetry = null
                )
            }

            is BootstrapState.ApplyingPermissions -> {
                BootstrapOverlay(
                    title = "Инициализация окружения",
                    subtitle = "Настройка прав доступа (chmod 700)",
                    progress = 0.96f,
                    detail = "usr/bin · usr/libexec",
                    error = null,
                    onRetry = null
                )
            }

            is BootstrapState.Error -> {
                BootstrapOverlay(
                    title = "Ошибка установки",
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
    val tabs by service.sessionTabs.collectAsState()
    val activeSession by service.activeSession.collectAsState()
    val screenVersion by service.screenUpdateVersion.collectAsState()

    val ctrlActiveState = remember { mutableStateOf(false) }
    val altActiveState = remember { mutableStateOf(false) }
    var terminalView by remember { mutableStateOf<TerminalView?>(null) }
    var activeTab by rememberSaveable { mutableStateOf(DeckTab.Terminal) }
    var savedFilesDir by rememberSaveable { mutableStateOf<String?>(null) }

    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    DisposableEffect(service, terminalView) {
        service.setOnScreenUpdatedListener {
            terminalView?.post { terminalView?.onScreenUpdated() }
        }
        onDispose {
            service.setOnScreenUpdatedListener(null)
        }
    }

    LaunchedEffect(activeTab, terminalView) {
        val view = terminalView
        if (activeTab == DeckTab.Terminal) {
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
                    onSelectSession = { handle -> service.selectSession(handle) },
                    onCreateSession = { service.createNewSession() },
                    onCloseSession = { handle -> service.closeSession(handle) }
                )

                TerminalViewCompose(
                    session = activeSession,
                    screenUpdateVersion = screenVersion,
                    ctrlActiveState = ctrlActiveState,
                    altActiveState = altActiveState,
                    onConsumeCtrl = { ctrlActiveState.value = false },
                    onConsumeAlt = { altActiveState.value = false },
                    onTerminalViewReady = { view -> terminalView = view },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(DeckColors.Background)
                )

                ExtraKeysBar(
                    ctrlActive = ctrlActiveState.value,
                    altActive = altActiveState.value,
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
        }

        if (!isImeVisible) {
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
                .height(48.dp)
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
                                .fillMaxWidth(0.5f)
                                .height(2.dp)
                                .background(DeckColors.Accent)
                        )
                    }
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tab.glyph,
                            color = if (isSelected) DeckColors.Accent else DeckColors.Muted,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = tab.label,
                            color = if (isSelected) DeckColors.Foreground else DeckColors.Muted,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 12.sp,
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
                        text = "Повторить установку",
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

package com.deck.terminal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.deck.terminal.data.SshProfile
import com.deck.terminal.data.SshProfileRepository
import com.deck.terminal.data.buildSshCommand
import com.deck.terminal.data.findPublicSshKeyFile
import com.deck.terminal.data.isOpenSshInstalled
import com.deck.terminal.data.listPrivateSshKeyPaths
import com.deck.terminal.ui.theme.DeckColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SshScreen(
    onConnect: (String) -> Unit,
    onRunCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val repo = remember(context) { SshProfileRepository(context.applicationContext) }
    val filesDir = remember(context) { context.filesDir }
    val homeDir = remember(filesDir) { File(filesDir, "home") }

    var profiles by remember { mutableStateOf(repo.load()) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var openSshInstalled by remember { mutableStateOf(isOpenSshInstalled(filesDir)) }
    var pubKeyFile by remember { mutableStateOf<File?>(null) }
    var privateKeys by remember { mutableStateOf<List<String>>(emptyList()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<SshProfile?>(null) }
    var deleteTarget by remember { mutableStateOf<SshProfile?>(null) }
    var sftpTarget by remember { mutableStateOf<SshProfile?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refreshTick) {
        withContext(Dispatchers.IO) {
            val installed = isOpenSshInstalled(filesDir)
            val pub = findPublicSshKeyFile(homeDir)
            val keys = listPrivateSshKeyPaths(homeDir)
            withContext(Dispatchers.Main) {
                openSshInstalled = installed
                pubKeyFile = pub
                privateKeys = keys
            }
        }
    }

    fun copyPublicKey(file: File) {
        val content = runCatching { file.readText(Charsets.UTF_8).trim() }.getOrNull()
        if (content.isNullOrEmpty()) {
            statusBanner = com.deck.terminal.data.tr("Не удалось прочитать ${file.name}", "Failed to read ${file.name}")
            return
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("SSH Public Key", content))
        statusBanner = com.deck.terminal.data.tr("Скопирован ${file.name}", "Copied ${file.name}")
    }

    sftpTarget?.let { target ->
        SftpBrowserScreen(
            profile = target,
            homeDir = homeDir,
            onBack = { sftpTarget = null }
        )
        return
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
                        text = "SSH",
                        color = DeckColors.Foreground,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        maxLines = 1
                    )
                    Text(
                        text = if (profiles.isEmpty()) com.deck.terminal.data.tr("Менеджер серверов", "Server manager") else com.deck.terminal.data.tr("Серверов: ${profiles.size}", "Servers: ${profiles.size}"),
                        color = DeckColors.Muted,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(DeckColors.Accent)
                        .clickable { showCreateDialog = true }
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = com.deck.terminal.data.tr("+ Добавить", "+ Add"),
                        color = DeckColors.OnAccent,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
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

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!openSshInstalled) {
                    item(key = "__install_openssh__") {
                        OpenSshInstallCard(
                            onInstall = {
                                onRunCommand("apt update && apt install -y openssh")
                            }
                        )
                    }
                } else {
                    item(key = "__ssh_key_card__") {
                        SshKeyCard(
                            pubKeyFile = pubKeyFile,
                            onCopy = { file -> copyPublicKey(file) },
                            onGenerate = {
                                onRunCommand(
                                    "mkdir -p ~/.ssh && chmod 700 ~/.ssh && ssh-keygen -t ed25519 -f ~/.ssh/id_ed25519 -N \"\""
                                )
                            }
                        )
                    }
                }

                if (profiles.isEmpty()) {
                    item(key = "__empty__") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp, horizontal = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = com.deck.terminal.data.tr("Нет сохранённых серверов", "No saved servers"),
                                color = DeckColors.Foreground,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            Text(
                                text = com.deck.terminal.data.tr("Нажми «+ Добавить», чтобы подключиться к VPS или ПК в один тап", "Tap + Add to connect to a VPS or PC in one tap"),
                                color = DeckColors.Muted,
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    items(profiles, key = { it.id }) { profile ->
                        SshProfileCard(
                            profile = profile,
                            onConnect = {
                                if (!openSshInstalled) {
                                    statusBanner = com.deck.terminal.data.tr("Сначала установи OpenSSH кнопкой выше", "Install OpenSSH first using the button above")
                                } else {
                                    onConnect(buildSshCommand(profile))
                                }
                            },
                            onOpenFiles = { sftpTarget = profile },
                            onEdit = { editTarget = profile },
                            onDelete = { deleteTarget = profile }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        SshProfileDialog(
            initial = null,
            availableKeys = privateKeys,
            onDismiss = { showCreateDialog = false },
            onSave = { saved ->
                profiles = repo.upsert(saved)
                showCreateDialog = false
            }
        )
    }

    editTarget?.let { target ->
        SshProfileDialog(
            initial = target,
            availableKeys = privateKeys,
            onDismiss = { editTarget = null },
            onSave = { saved ->
                profiles = repo.upsert(saved)
                editTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        DeleteSshProfileDialog(
            profile = target,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                profiles = repo.delete(target.id)
                deleteTarget = null
            }
        )
    }
}

@Composable
private fun OpenSshInstallCard(onInstall: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.SurfaceElevated)
            .border(1.dp, DeckColors.BorderStrong, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = com.deck.terminal.data.tr("OpenSSH ещё не установлен", "OpenSSH is not installed yet"),
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Text(
                text = com.deck.terminal.data.tr("Нужен один раз для подключения к серверам и создания ключей", "Required once to connect to servers and generate keys"),
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.sp
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(DeckColors.Accent)
                .clickable(onClick = onInstall)
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(
                text = com.deck.terminal.data.tr("Установить OpenSSH", "Install OpenSSH"),
                color = DeckColors.OnAccent,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SshKeyCard(
    pubKeyFile: File?,
    onCopy: (File) -> Unit,
    onGenerate: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        ) {
            Text(
                text = if (pubKeyFile != null) com.deck.terminal.data.tr("SSH-ключ готов", "SSH key ready") else com.deck.terminal.data.tr("Нет SSH-ключа", "No SSH key"),
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                maxLines = 1
            )
            Text(
                text = pubKeyFile?.let { "~/.ssh/${it.name}" } ?: com.deck.terminal.data.tr("Создай ed25519 для входа без пароля", "Generate ed25519 key for passwordless login"),
                color = DeckColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val btnShape = RoundedCornerShape(7.dp)
        Box(
            modifier = Modifier
                .clip(btnShape)
                .background(DeckColors.SurfaceElevated)
                .border(1.dp, DeckColors.BorderStrong, btnShape)
                .clickable {
                    if (pubKeyFile != null) onCopy(pubKeyFile) else onGenerate()
                }
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Text(
                text = if (pubKeyFile != null) com.deck.terminal.data.tr("Копировать", "Copy") else com.deck.terminal.data.tr("Создать ключ", "Generate key"),
                color = DeckColors.Foreground,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SshProfileCard(
    profile: SshProfile,
    onConnect: () -> Unit,
    onOpenFiles: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val commandPreview = remember(profile) { buildSshCommand(profile) }
    val endpoint = remember(profile) {
        val target = if (profile.user.isNotBlank()) "${profile.user}@${profile.host}" else profile.host
        if (profile.port != 22) "$target:${profile.port}" else target
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .clickable(onClick = onConnect)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Text(
                    text = profile.name,
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = endpoint,
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(7.dp))
                    .clickable(onClick = onOpenFiles)
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Text(
                    text = com.deck.terminal.data.tr("Файлы", "Files"),
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.Accent)
                    .clickable(onClick = onConnect)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = com.deck.terminal.data.tr("Подкл.", "Connect"),
                    color = DeckColors.OnAccent,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = commandPreview,
                color = DeckColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onEdit)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = com.deck.terminal.data.tr("Изм.", "Edit"),
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.width(2.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onDelete)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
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
}

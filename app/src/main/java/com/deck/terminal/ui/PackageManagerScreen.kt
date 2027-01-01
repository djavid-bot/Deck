package com.deck.terminal.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.ui.theme.DeckColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class DeckPackageItem(
    val pkgName: String,
    val title: String,
    val description: String,
    val binNames: List<String>
)

private enum class PkgFilter(val label: String) {
    All("Все"),
    Installed("Установлены"),
    Available("Доступны")
}

private val CURATED_PACKAGES = listOf(
    DeckPackageItem("git", "Git", "Система контроля версий для репозиториев и Git-панели", listOf("git")),
    DeckPackageItem("python", "Python 3", "Интерпретатор Python и менеджер пакетов pip", listOf("python3", "python")),
    DeckPackageItem("nodejs", "Node.js", "Среда выполнения JavaScript и npm", listOf("node")),
    DeckPackageItem("openssh", "OpenSSH", "SSH-клиент, scp и генератор ключей ssh-keygen", listOf("ssh", "ssh-keygen")),
    DeckPackageItem("nano", "Nano", "Простой консольный текстовый редактор", listOf("nano")),
    DeckPackageItem("vim", "Vim", "Классический мощный консольный редактор", listOf("vim")),
    DeckPackageItem("curl", "cURL", "HTTP-запросы, тестирование API и скачивание", listOf("curl")),
    DeckPackageItem("wget", "Wget", "Загрузка файлов и зеркалирование по ссылкам", listOf("wget")),
    DeckPackageItem("jq", "jq", "Удобный парсер и форматирование JSON в консоли", listOf("jq")),
    DeckPackageItem("htop", "htop", "Интерактивный монитор процессов, CPU и памяти", listOf("htop")),
    DeckPackageItem("tmux", "tmux", "Мультиплексор терминала и фоновые сессии", listOf("tmux")),
    DeckPackageItem("clang", "Clang", "Компилятор C / C++ для локальной сборки", listOf("clang")),
    DeckPackageItem("ffmpeg", "FFmpeg", "Конвертация, обрезка и обработка видео и аудио", listOf("ffmpeg")),
    DeckPackageItem("tree", "tree", "Наглядное дерево файлов и папок в терминале", listOf("tree")),
    DeckPackageItem("zip", "zip / unzip", "Консольные утилиты для работы с ZIP-архивами", listOf("zip")),
    DeckPackageItem("ripgrep", "ripgrep (rg)", "Сверхбыстрый поиск по коду и файлам", listOf("rg"))
)

private val InstalledBadgeBg = Color(0xFF0E2918)
private val InstalledBadgeFg = Color(0xFF86EFAC)

@Composable
internal fun PackageManagerScreen(
    onRunCommand: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val filesDir = remember(context) { context.filesDir }

    var filter by remember { mutableStateOf(PkgFilter.All) }
    var query by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var installedSet by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(filesDir, refreshTick) {
        installedSet = withContext(Dispatchers.IO) {
            detectInstalledPackages(filesDir)
        }
    }

    val installedCount = remember(installedSet) {
        CURATED_PACKAGES.count { isPackageInstalled(it, filesDir, installedSet) }
    }

    val filteredPackages = remember(filter, query, installedSet) {
        val q = query.trim()
        CURATED_PACKAGES.filter { pkg ->
            val installed = isPackageInstalled(pkg, filesDir, installedSet)
            val matchesFilter = when (filter) {
                PkgFilter.All -> true
                PkgFilter.Installed -> installed
                PkgFilter.Available -> !installed
            }
            val matchesQuery = q.isEmpty() ||
                pkg.pkgName.contains(q, ignoreCase = true) ||
                pkg.title.contains(q, ignoreCase = true) ||
                pkg.description.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    val customPkgToken = remember(query) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty() && Regex("""^[a-zA-Z0-9][a-zA-Z0-9.+\-]{0,48}$""").matches(trimmed)) {
            trimmed
        } else {
            null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeckColors.Background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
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
                    text = "Пакеты (PKG)",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1
                )
                Text(
                    text = "Установлено: $installedCount из ${CURATED_PACKAGES.size}",
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp))
                    .clickable { refreshTick++ }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "↻",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeckColors.Accent)
                    .clickable { onRunCommand("apt update && apt upgrade -y") }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Upgrade",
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PkgFilter.entries.forEach { tab ->
                val selected = filter == tab
                val shape = RoundedCornerShape(7.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(if (selected) DeckColors.Accent else DeckColors.SurfaceElevated)
                        .border(1.dp, if (selected) DeckColors.Accent else DeckColors.Border, shape)
                        .clickable { filter = tab }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        color = if (selected) DeckColors.OnAccent else DeckColors.Muted,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.Surface)
                    .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(7.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(
                        color = DeckColors.Foreground,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    ),
                    cursorBrush = SolidColor(DeckColors.Accent),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = "Поиск или имя любого пакета apt...",
                                color = DeckColors.Muted,
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                )
            }

            if (query.isNotEmpty()) {
                ToolbarIconButton(text = "×", enabled = true, onClick = { query = "" })
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DeckColors.Border)
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (customPkgToken != null) {
                val exactMatch = CURATED_PACKAGES.any { it.pkgName.equals(customPkgToken, ignoreCase = true) }
                if (!exactMatch) {
                    item(key = "custom:$customPkgToken") {
                        val shape = RoundedCornerShape(10.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(DeckColors.SurfaceElevated)
                                .border(1.dp, DeckColors.BorderStrong, shape)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Установить пакет: $customPkgToken",
                                    color = DeckColors.Foreground,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "apt update && apt install -y $customPkgToken",
                                    color = DeckColors.Muted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(DeckColors.Accent)
                                    .clickable {
                                        onRunCommand("apt update && apt install -y $customPkgToken")
                                    }
                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "Установить",
                                    color = DeckColors.OnAccent,
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            items(filteredPackages, key = { it.pkgName }) { pkg ->
                val installed = isPackageInstalled(pkg, filesDir, installedSet)
                PackageRowCard(
                    item = pkg,
                    installed = installed,
                    onInstall = { onRunCommand("apt update && apt install -y ${pkg.pkgName}") },
                    onRemove = { onRunCommand("apt remove -y ${pkg.pkgName}") }
                )
            }
        }
    }
}

@Composable
private fun PackageRowCard(
    item: DeckPackageItem,
    installed: Boolean,
    onInstall: () -> Unit,
    onRemove: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeckColors.Surface)
            .border(1.dp, DeckColors.Border, shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.title,
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1
                )
                Text(
                    text = item.pkgName,
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1
                )
                if (installed) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(InstalledBadgeBg)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "OK",
                            color = InstalledBadgeFg,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            Text(
                text = item.description,
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        val btnShape = RoundedCornerShape(7.dp)
        if (installed) {
            Box(
                modifier = Modifier
                    .clip(btnShape)
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.BorderStrong, btnShape)
                    .clickable(onClick = onRemove)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Удалить",
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(btnShape)
                    .background(DeckColors.Accent)
                    .clickable(onClick = onInstall)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Установить",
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
}

private fun isPackageInstalled(
    item: DeckPackageItem,
    filesDir: File,
    dpkgInstalled: Set<String>
): Boolean {
    if (item.pkgName in dpkgInstalled) return true
    val binDir = File(filesDir, "usr/bin")
    return item.binNames.any { name ->
        val f = File(binDir, name)
        f.isFile && f.canExecute()
    }
}

private fun detectInstalledPackages(filesDir: File): Set<String> {
    val result = HashSet<String>()
    val statusFile = File(filesDir, "usr/var/lib/dpkg/status")
    if (!statusFile.isFile || !statusFile.canRead()) return result

    var currentPkg: String? = null
    runCatching {
        statusFile.forEachLine(Charsets.UTF_8) { line ->
            when {
                line.startsWith("Package: ") -> {
                    currentPkg = line.removePrefix("Package: ").trim()
                }
                line.startsWith("Status: ") -> {
                    val pkg = currentPkg
                    if (pkg != null && line.contains("install ok installed")) {
                        result.add(pkg)
                    }
                }
                line.isEmpty() -> {
                    currentPkg = null
                }
            }
        }
    }
    return result
}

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
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.data.GitFileChange
import com.deck.terminal.data.GitRepoSummary
import com.deck.terminal.data.buildTerminalCdCommand
import com.deck.terminal.data.gitCommitAll
import com.deck.terminal.data.gitPull
import com.deck.terminal.data.gitPush
import com.deck.terminal.data.loadGitDiffText
import com.deck.terminal.data.loadGitRepoSummary
import com.deck.terminal.data.loadRecentGitCommits
import com.deck.terminal.ui.theme.DeckColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class GitTab(val labelRu: String, val labelEn: String = labelRu) {
    Changes("Изменения", "Changes"),
    Diff("Diff"),
    Log("Коммиты", "Commits"); val label: String get() = com.deck.terminal.data.tr(labelRu, labelEn)
}

private val DiffAddedBg = Color(0xFF0E2918)
private val DiffAddedFg = Color(0xFF86EFAC)
private val DiffRemovedBg = Color(0xFF2D1215)
private val DiffRemovedFg = Color(0xFFFCA5A5)
private val DiffHunkFg = Color(0xFF93C5FD)

@Composable
internal fun GitRepoBanner(
    summary: GitRepoSummary,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    val syncText = buildString {
        if (summary.ahead > 0) append(" ↑${summary.ahead}")
        if (summary.behind > 0) append(" ↓${summary.behind}")
    }
    val statusLine = when {
        !summary.gitInstalled -> com.deck.terminal.data.tr("git не установлен · нажми для установки", "git is not installed · tap to install")
        summary.error != null -> summary.error
        summary.changes.isEmpty() -> com.deck.terminal.data.tr("Рабочее дерево чисто$syncText", "Working tree clean$syncText")
        else -> com.deck.terminal.data.tr("Изменено: ${summary.changes.size}$syncText", "Modified: ${summary.changes.size}$syncText")
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(shape)
            .background(DeckColors.SurfaceElevated)
            .border(1.dp, DeckColors.BorderStrong, shape)
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(DeckColors.Accent)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Text(
                text = "GIT",
                color = DeckColors.OnAccent,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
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
                text = "${summary.repoRoot.name} · ${summary.branch}",
                color = DeckColors.Foreground,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = statusLine,
                color = DeckColors.Muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = com.deck.terminal.data.tr("Открыть →", "Open →"),
            color = DeckColors.Foreground,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun GitPanelScreen(
    repoRoot: File,
    onBack: () -> Unit,
    onOpenTerminalCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val filesRoot = remember(context) { context.filesDir }

    var activeTab by remember { mutableStateOf(GitTab.Changes) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var summary by remember { mutableStateOf<GitRepoSummary?>(null) }
    var commits by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedChange by remember { mutableStateOf<GitFileChange?>(null) }
    var diffText by remember { mutableStateOf("") }
    var diffLoading by remember { mutableStateOf(false) }

    var commitMessage by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var bannerIsError by remember { mutableStateOf(false) }

    LaunchedEffect(repoRoot.absolutePath, refreshTick) {
        val loaded = withContext(Dispatchers.IO) { loadGitRepoSummary(context, repoRoot) }
        summary = loaded
        if (loaded.gitInstalled) {
            commits = withContext(Dispatchers.IO) { loadRecentGitCommits(context, repoRoot) }
        }
    }

    LaunchedEffect(activeTab, selectedChange, refreshTick, summary?.gitInstalled) {
        if (activeTab == GitTab.Diff && summary?.gitInstalled == true) {
            diffLoading = true
            diffText = withContext(Dispatchers.IO) {
                loadGitDiffText(context, repoRoot, selectedChange)
            }
            diffLoading = false
        }
    }

    fun runAction(label: String, block: suspend () -> com.deck.terminal.data.GitCmdResult) {
        if (isBusy) return
        isBusy = true
        statusBanner = "$label..."
        bannerIsError = false
        scope.launch {
            val res = withContext(Dispatchers.IO) { block() }
            isBusy = false
            bannerIsError = !res.isSuccess
            val firstLine = res.output.lineSequence().firstOrNull { it.isNotBlank() }
            statusBanner = if (res.isSuccess) {
                firstLine ?: com.deck.terminal.data.tr("$label: готово", "$label: done")
            } else {
                firstLine ?: com.deck.terminal.data.tr("Ошибка: $label", "Error: $label")
            }
            if (res.isSuccess && label == "Commit") {
                commitMessage = ""
            }
            refreshTick++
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
                    text = "Git · ${repoRoot.name}",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val s = summary
                val subtitle = if (s == null) {
                    com.deck.terminal.data.tr("Загрузка...", "Loading...")
                } else {
                    buildString {
                        append(com.deck.terminal.data.tr("Ветка: ${s.branch}", "Branch: ${s.branch}"))
                        if (s.ahead > 0) append(" · ↑${s.ahead}")
                        if (s.behind > 0) append(" · ↓${s.behind}")
                    }
                }
                Text(
                    text = subtitle,
                    color = DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp))
                    .clickable {
                        onOpenTerminalCommand(buildTerminalCdCommand(repoRoot, filesRoot))
                    }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Text(
                    text = ">_",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, RoundedCornerShape(7.dp))
                    .clickable(enabled = !isBusy) {
                        statusBanner = null
                        refreshTick++
                    }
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
        }

        if (summary?.gitInstalled == false) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = com.deck.terminal.data.tr("Пакет git не установлен в окружении Deck", "git package is not installed in Deck"),
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(DeckColors.Accent)
                        .clickable { onOpenTerminalCommand("apt update && apt install -y git") }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = com.deck.terminal.data.tr("Установить git в терминале", "Install git in terminal"),
                        color = DeckColors.OnAccent,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
            return
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val changeCount = summary?.changes?.size ?: 0
            GitTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val label = if (tab == GitTab.Changes && changeCount > 0) {
                    "${tab.label} ($changeCount)"
                } else {
                    tab.label
                }
                val shape = RoundedCornerShape(7.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(if (selected) DeckColors.Accent else DeckColors.SurfaceElevated)
                        .border(1.dp, if (selected) DeckColors.Accent else DeckColors.Border, shape)
                        .clickable { activeTab = tab }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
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
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusBanner.orEmpty(),
                    color = if (bannerIsError) DeckColors.Error else DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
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

        when (activeTab) {
            GitTab.Changes -> {
                val changes = summary?.changes.orEmpty()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DeckColors.Surface)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(DeckColors.Background)
                                .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            BasicTextField(
                                value = commitMessage,
                                onValueChange = { commitMessage = it },
                                singleLine = true,
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = TextStyle(
                                    color = DeckColors.Foreground,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp
                                ),
                                cursorBrush = SolidColor(DeckColors.Accent),
                                decorationBox = { inner ->
                                    if (commitMessage.isEmpty()) {
                                        Text(
                                            text = com.deck.terminal.data.tr("Сообщение коммита (git add -A && commit)...", "Commit message (git add -A && commit)..."),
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val canCommit = !isBusy && commitMessage.isNotBlank() && changes.isNotEmpty()
                            GitActionButton(
                                label = "Commit",
                                primary = true,
                                enabled = canCommit,
                                modifier = Modifier.weight(1f),
                                onClick = { runAction("Commit") { gitCommitAll(context, repoRoot, commitMessage) } }
                            )
                            GitActionButton(
                                label = "Pull",
                                primary = false,
                                enabled = !isBusy,
                                modifier = Modifier.weight(0.7f),
                                onClick = { runAction("Pull") { gitPull(context, repoRoot) } }
                            )
                            GitActionButton(
                                label = "Push",
                                primary = false,
                                enabled = !isBusy,
                                modifier = Modifier.weight(0.7f),
                                onClick = { runAction("Push") { gitPush(context, repoRoot) } }
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(DeckColors.Border)
                    )

                    if (changes.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = com.deck.terminal.data.tr("Нет несохранённых изменений", "No uncommitted changes"),
                                color = DeckColors.Muted,
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(changes, key = { "${it.statusCode}:${it.path}" }) { item ->
                                GitChangeRow(
                                    item = item,
                                    onClick = {
                                        selectedChange = item
                                        activeTab = GitTab.Diff
                                    }
                                )
                            }
                        }
                    }
                }
            }

            GitTab.Diff -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(DeckColors.Surface)
                ) {
                    if (selectedChange != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DeckColors.Background)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedChange?.path.orEmpty(),
                                color = DeckColors.Foreground,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            ToolbarIconButton(
                                text = com.deck.terminal.data.tr("Все файлы", "All files"),
                                enabled = true,
                                onClick = { selectedChange = null }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(DeckColors.Border)
                        )
                    }

                    if (diffLoading) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = com.deck.terminal.data.tr("Загрузка diff...", "Loading diff..."),
                                color = DeckColors.Muted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        val lines = remember(diffText) { diffText.split('\n') }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(vertical = 8.dp)
                        ) {
                            lines.forEach { line ->
                                val bg = when {
                                    line.startsWith("+") && !line.startsWith("+++") -> DiffAddedBg
                                    line.startsWith("-") && !line.startsWith("---") -> DiffRemovedBg
                                    else -> Color.Transparent
                                }
                                val fg = when {
                                    line.startsWith("+") && !line.startsWith("+++") -> DiffAddedFg
                                    line.startsWith("-") && !line.startsWith("---") -> DiffRemovedFg
                                    line.startsWith("@@") -> DiffHunkFg
                                    line.startsWith("diff ") || line.startsWith("+++") || line.startsWith("---") -> DeckColors.Foreground
                                    else -> DeckColors.Muted
                                }
                                Text(
                                    text = if (line.isEmpty()) " " else line,
                                    color = fg,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = if (line.startsWith("diff ")) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    softWrap = false,
                                    modifier = Modifier
                                        .background(bg)
                                        .padding(horizontal = 12.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            GitTab.Log -> {
                if (commits.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = com.deck.terminal.data.tr("Коммитов пока нет", "No commits yet"),
                            color = DeckColors.Muted,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(commits) { line ->
                            val hash = line.substringBefore(' ')
                            val msg = line.substringAfter(' ', "")
                            val shape = RoundedCornerShape(8.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(DeckColors.Surface)
                                    .border(1.dp, DeckColors.Border, shape)
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = hash,
                                    color = DeckColors.Accent,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = msg,
                                    color = DeckColors.Foreground,
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GitChangeRow(
    item: GitFileChange,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(9.dp)
    val badgeColor = when (item.statusCode) {
        "??", "A" -> DiffAddedFg
        "D" -> DiffRemovedFg
        else -> Color(0xFFFDE047)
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
                .width(30.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(DeckColors.SurfaceElevated)
                .border(1.dp, DeckColors.BorderStrong, RoundedCornerShape(5.dp))
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = item.statusCode,
                color = badgeColor,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = item.path,
            color = DeckColors.Foreground,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Spacer(modifier = Modifier.width(6.dp))

        Text(
            text = "diff →",
            color = DeckColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun GitActionButton(
    label: String,
    primary: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(7.dp)
    val bg = when {
        !enabled -> DeckColors.SurfaceElevated
        primary -> DeckColors.Accent
        else -> DeckColors.SurfaceElevated
    }
    val fg = when {
        !enabled -> DeckColors.Muted
        primary -> DeckColors.OnAccent
        else -> DeckColors.Foreground
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(
                width = 1.dp,
                color = if (primary && enabled) DeckColors.Accent else DeckColors.BorderStrong,
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

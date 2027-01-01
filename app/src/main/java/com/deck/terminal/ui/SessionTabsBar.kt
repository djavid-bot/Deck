package com.deck.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.terminal.service.SessionTabInfo
import com.deck.terminal.ui.theme.DeckColors

@Composable
fun SessionTabsBar(
    tabs: List<SessionTabInfo>,
    activeHandle: String?,
    wakeLockHeld: Boolean = false,
    onToggleWakeLock: () -> Unit = {},
    onOpenAi: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenInspector: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onSelectSession: (String) -> Unit,
    onCreateSession: () -> Unit,
    onCloseSession: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val chipShape = RoundedCornerShape(6.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(DeckColors.Surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    SessionTabItem(
                        tab = tab,
                        selected = tab.handle == activeHandle,
                        onSelect = { onSelectSession(tab.handle) },
                        onClose = { onCloseSession(tab.handle) }
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            TopBarChip(label = "AI", highlighted = true, onClick = onOpenAi)
            Spacer(modifier = Modifier.width(3.dp))
            TopBarChip(label = "HIST", highlighted = false, onClick = onOpenHistory)
            Spacer(modifier = Modifier.width(3.dp))
            TopBarChip(label = "LOG", highlighted = false, onClick = onOpenInspector)
            Spacer(modifier = Modifier.width(3.dp))
            TopBarChip(
                label = "WAKE",
                highlighted = wakeLockHeld,
                mutedWhenInactive = true,
                onClick = onToggleWakeLock
            )
            Spacer(modifier = Modifier.width(3.dp))

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(chipShape)
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, chipShape)
                    .clickable(onClick = onOpenSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = com.deck.terminal.data.tr("Настройки", "Settings"),
                    tint = DeckColors.Foreground,
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.width(3.dp))

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(chipShape)
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, chipShape)
                    .clickable(onClick = onCreateSession),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = com.deck.terminal.data.tr("Новая сессия", "New session"),
                    tint = DeckColors.Foreground,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.align(Alignment.BottomCenter),
            thickness = 1.dp,
            color = DeckColors.Border
        )
    }
}

@Composable
private fun TopBarChip(
    label: String,
    highlighted: Boolean,
    mutedWhenInactive: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .height(30.dp)
            .clip(shape)
            .background(if (highlighted) DeckColors.Accent else DeckColors.SurfaceElevated)
            .border(1.dp, if (highlighted) DeckColors.Accent else DeckColors.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = when {
                highlighted -> DeckColors.OnAccent
                mutedWhenInactive -> DeckColors.Muted
                else -> DeckColors.Foreground
            },
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun SessionTabItem(
    tab: SessionTabInfo,
    selected: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val shape = RoundedCornerShape(6.dp)
    val bgColor = if (selected) DeckColors.Accent else DeckColors.SurfaceElevated
    val fgColor = if (selected) DeckColors.OnAccent else DeckColors.Muted
    val borderColor = if (selected) DeckColors.Accent else DeckColors.Border

    Row(
        modifier = Modifier
            .height(30.dp)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onSelect)
            .padding(start = 8.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (tab.isRunning) tab.title else "${tab.title} (exit)",
            color = fgColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.width(4.dp))

        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = com.deck.terminal.data.tr("Закрыть сессию", "Close session"),
                tint = fgColor,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

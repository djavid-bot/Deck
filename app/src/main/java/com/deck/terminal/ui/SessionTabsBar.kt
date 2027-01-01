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
    onOpenHistory: () -> Unit = {},
    onOpenInspector: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onSelectSession: (String) -> Unit,
    onCreateSession: () -> Unit,
    onCloseSession: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(DeckColors.Surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab.handle == activeHandle
                    SessionTabItem(
                        tab = tab,
                        selected = isSelected,
                        onSelect = { onSelectSession(tab.handle) },
                        onClose = { onCloseSession(tab.handle) }
                    )
                }
            }

            Spacer(modifier = Modifier.width(5.dp))

            val chipShape = RoundedCornerShape(6.dp)
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(chipShape)
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, chipShape)
                    .clickable(onClick = onOpenHistory)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "HIST",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(chipShape)
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, chipShape)
                    .clickable(onClick = onOpenInspector)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "LOG",
                    color = DeckColors.Foreground,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(chipShape)
                    .background(if (wakeLockHeld) DeckColors.Accent else DeckColors.SurfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (wakeLockHeld) DeckColors.Accent else DeckColors.Border,
                        shape = chipShape
                    )
                    .clickable(onClick = onToggleWakeLock)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "WAKE",
                    color = if (wakeLockHeld) DeckColors.OnAccent else DeckColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = if (wakeLockHeld) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(chipShape)
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, chipShape)
                    .clickable(onClick = onOpenSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Настройки",
                    tint = DeckColors.Foreground,
                    modifier = Modifier.size(17.dp)
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(chipShape)
                    .background(DeckColors.SurfaceElevated)
                    .border(1.dp, DeckColors.Border, chipShape)
                    .clickable(onClick = onCreateSession),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Новая сессия",
                    tint = DeckColors.Foreground,
                    modifier = Modifier.size(18.dp)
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
            .height(32.dp)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onSelect)
            .padding(start = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (tab.isRunning) tab.title else "${tab.title} (exit)",
            color = fgColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Закрыть сессию",
                tint = fgColor,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

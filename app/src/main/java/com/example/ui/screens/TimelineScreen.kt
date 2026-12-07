package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BlockStatus
import com.example.data.TimeBlockEntity
import com.example.data.TimelineItem
import com.example.ui.components.CadenceDateSwitcherBar
import com.example.ui.components.CadenceScreenTopBar
import com.example.ui.components.CadenceTopActionButton
import com.example.ui.components.EmptyStateShowcaseCard
import com.example.ui.components.TimelineNodeColumn
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.parseHexColor
import com.example.util.DateTimeUtils
import com.example.viewmodel.CadenceUiState

@Composable
fun TimelineScreen(
    uiState: CadenceUiState,
    onSelectDate: (String) -> Unit,
    onShiftDate: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onOpenNewBlock: (startMinutes: Int?, endMinutes: Int?) -> Unit,
    onEditBlock: (TimeBlockEntity) -> Unit,
    onDuplicateBlock: (TimeBlockEntity) -> Unit,
    onDeleteBlock: (TimeBlockEntity) -> Unit,
    onToggleComplete: (TimelineItem.BlockItem) -> Unit,
    onOpenFocusTimer: (TimeBlockEntity) -> Unit,
    onOpenQuickShift: () -> Unit,
    onOpenSaveTemplate: () -> Unit,
    onNavigateToTemplates: () -> Unit,
    onOpenAlertCalendar: () -> Unit,
    onOpenLedger: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleMuteDate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isToday = uiState.selectedDateKey == uiState.todayDateKey
    val isDateMuted = uiState.preferences.isDateMuted(uiState.selectedDateKey)
    val use24h = uiState.preferences.use24HourFormat
    val dayTitle = DateTimeUtils.formatFriendlyDayTitle(uiState.selectedDateKey, uiState.todayDateKey)
    var overflowExpanded by remember { mutableStateOf(false) }

    val totalBlocks = uiState.selectedDayBlocks.size
    val totalMinutes = remember(uiState.selectedDayBlocks) {
        uiState.selectedDayBlocks.sumOf { it.durationMinutes }
    }
    val completedCount = remember(uiState.timelineItems) {
        uiState.timelineItems.count { it is TimelineItem.BlockItem && it.isCompleted }
    }
    val subtitleText = remember(totalBlocks, totalMinutes, completedCount, isDateMuted) {
        when {
            isDateMuted && totalBlocks > 0 -> "Holiday Mode · $totalBlocks blocks paused"
            isDateMuted -> "Holiday Mode · Alarms paused"
            totalBlocks == 0 -> "Open schedule · Tap + to plan"
            else -> "$totalBlocks blocks · ${DateTimeUtils.formatDuration(totalMinutes)} · $completedCount done"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CadenceScreenTopBar(
            title = dayTitle,
            subtitle = subtitleText,
            actions = {
                if (!isToday) {
                    CadenceTopActionButton(
                        icon = Icons.Default.Today,
                        contentDescription = "Jump to today",
                        onClick = onJumpToToday,
                        tint = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.testTag("jump_today_button")
                    )
                }

                CadenceTopActionButton(
                    icon = Icons.Default.AccountBalanceWallet,
                    contentDescription = "Open Hisab Book",
                    onClick = onOpenLedger,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("schedule_open_ledger_button")
                )

                CadenceTopActionButton(
                    icon = Icons.Default.CalendarMonth,
                    contentDescription = "Open Monthly Alert Calendar",
                    onClick = onOpenAlertCalendar,
                    tint = MaterialTheme.colorScheme.secondary,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.testTag("open_alert_calendar_button")
                )

                Box {
                    CadenceTopActionButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = "Schedule options",
                        onClick = { overflowExpanded = true },
                        modifier = Modifier.testTag("schedule_overflow_button")
                    )
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false }
                    ) {
                        if (uiState.selectedDayBlocks.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Quick Shift Blocks") },
                                leadingIcon = { Icon(Icons.Default.FastForward, contentDescription = null) },
                                onClick = {
                                    overflowExpanded = false
                                    onOpenQuickShift()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save Day as Template") },
                                leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null) },
                                onClick = {
                                    overflowExpanded = false
                                    onOpenSaveTemplate()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Hisab Ledger Book") },
                            leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenLedger()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenSettings()
                            }
                        )
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CadenceDateSwitcherBar(
                dateLabel = DateTimeUtils.formatShortDateWithYear(uiState.selectedDateKey),
                onPrevious = { onShiftDate(-1) },
                onNext = { onShiftDate(1) },
                onCenterClick = onOpenAlertCalendar,
                prevTestTag = "prev_day_button",
                nextTestTag = "next_day_button",
                centerTestTag = "date_pill_calendar_trigger"
            )

            // 1-Tap Holiday / Mute Day Toggle Strip (Elevated Tonal Pill)
            Surface(
                onClick = { onToggleMuteDate(uiState.selectedDateKey) },
                shape = RoundedCornerShape(16.dp),
                color = if (isDateMuted) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                },
                shadowElevation = if (isDateMuted) 2.dp else 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("holiday_mute_toggle_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isDateMuted) MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isDateMuted) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = if (isDateMuted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = if (isDateMuted) {
                                "Holiday Mode ON · Alarms paused for ${if (isToday) "today" else "this day"}"
                            } else {
                                "Holiday / Mute ${if (isToday) "Today's" else "This Day's"} Alarms"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isDateMuted) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isDateMuted) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isDateMuted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = if (isDateMuted) "Resume" else "Pause",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isDateMuted) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Timeline Scroll List with Native Rail + Elevated M3 Cards
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 14.dp, top = 2.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.timelineItems.isEmpty()) {
                item(key = "empty_state") {
                    EmptyStateShowcaseCard(
                        icon = Icons.Default.Schedule,
                        title = "No Blocks Scheduled",
                        description = "Add a single independent block or apply one or more Templates to organize this day.",
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onOpenNewBlock(null, null) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("empty_add_block_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Block")
                            }
                            FilledTonalButton(
                                onClick = onNavigateToTemplates,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("empty_apply_template_button")
                            ) {
                                Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Templates")
                            }
                        }
                    }
                }
            } else {
                val lastIdx = uiState.timelineItems.lastIndex
                itemsIndexed(
                    items = uiState.timelineItems,
                    key = { _, item ->
                        when (item) {
                            is TimelineItem.BlockItem -> "block_${item.block.id}"
                            is TimelineItem.FreeGapItem -> "gap_${item.startMinutes}_${item.endMinutes}"
                        }
                    }
                ) { index, item ->
                    when (item) {
                        is TimelineItem.BlockItem -> {
                            ScheduleBlockRow(
                                item = item,
                                use24h = use24h,
                                isFirst = index == 0,
                                isLast = index == lastIdx,
                                onEdit = { onEditBlock(item.block) },
                                onDuplicate = { onDuplicateBlock(item.block) },
                                onDelete = { onDeleteBlock(item.block) },
                                onToggleComplete = { onToggleComplete(item) },
                                onOpenFocus = { onOpenFocusTimer(item.block) }
                            )
                        }
                        is TimelineItem.FreeGapItem -> {
                            ScheduleFreeGapRow(
                                gap = item,
                                use24h = use24h,
                                isFirst = index == 0,
                                isLast = index == lastIdx,
                                onFillGap = { onOpenNewBlock(item.startMinutes, item.endMinutes) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleBlockRow(
    item: TimelineItem.BlockItem,
    use24h: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onToggleComplete: () -> Unit,
    onOpenFocus: () -> Unit
) {
    val block = item.block
    val pillColor = parseHexColor(item.tag?.colorHex ?: block.colorHex, MaterialTheme.colorScheme.primary)
    val pillEmoji = item.tag?.emoji ?: block.emoji
    val pillName = item.tag?.name ?: block.title
    val isActive = item.status == BlockStatus.ACTIVE
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Left Time Column
        Column(
            modifier = Modifier
                .width(58.dp)
                .padding(top = 10.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = DateTimeUtils.formatMinutesOfDay(block.startMinutes, use24h).lowercase(),
                style = MonoTimeStyle.copy(fontSize = 11.5.sp),
                color = if (isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = DateTimeUtils.formatMinutesOfDay(block.endMinutes, use24h).lowercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                maxLines = 1
            )
        }

        TimelineNodeColumn(
            nodeColor = pillColor,
            isLive = isActive,
            isCompleted = item.isCompleted,
            isFirst = isFirst,
            isLast = isLast
        )

        ElevatedCard(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.elevatedCardColors(
                containerColor = if (isActive) {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                }
            ),
            elevation = CardDefaults.elevatedCardElevation(
                defaultElevation = if (isActive) 5.dp else 2.dp
            ),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onEdit)
                .testTag("timeline_block_card_${block.id}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                // Crisp Left Color Accent Bar
                Box(
                    modifier = Modifier
                        .width(4.5.dp)
                        .fillMaxHeight()
                        .background(
                            if (isActive) MaterialTheme.colorScheme.secondary else pillColor
                        )
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = pillColor
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(text = pillEmoji, fontSize = 13.sp)
                                    Text(
                                        text = pillName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (isActive) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.secondary
                                ) {
                                    Text(
                                        text = "LIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onToggleComplete,
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("complete_ring_${block.id}")
                            ) {
                                Icon(
                                    imageVector = if (item.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (item.isCompleted) "Mark incomplete" else "Mark complete",
                                    tint = if (item.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "Block actions",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Focus Timer") },
                                        leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onOpenFocus()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Edit") },
                                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onEdit()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.duplicate)) },
                                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onDuplicate()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onDelete()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (block.title.isNotBlank() && !block.title.equals(pillName, ignoreCase = true)) {
                        Text(
                            text = block.title,
                            style = MaterialTheme.typography.titleSmall,
                            textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (item.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                text = DateTimeUtils.formatDuration(block.durationMinutes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        if (block.sourceTemplateId != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = "Template",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (isActive) {
                        Spacer(modifier = Modifier.height(2.dp))
                        LiveCountdownSlider(
                            progressFraction = item.progressFraction,
                            remainingSeconds = item.remainingSeconds,
                            accentColor = MaterialTheme.colorScheme.primary,
                            secondaryColor = MaterialTheme.colorScheme.secondary,
                            onOpenFocus = onOpenFocus,
                            modifier = Modifier.testTag("live_block_slider_${block.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveCountdownSlider(
    progressFraction: Float,
    remainingSeconds: Int,
    accentColor: Color,
    secondaryColor: Color,
    onOpenFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450),
        label = "live_block_slider_progress"
    )
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val thumbInner = MaterialTheme.colorScheme.surfaceContainerLowest
    val pct = (animatedProgress * 100f).toInt().coerceIn(0, 100)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$pct% elapsed",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = secondaryColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "⏳ ${DateTimeUtils.formatCountdown(remainingSeconds)}",
                            style = MonoTimeStyle.copy(fontSize = 11.5.sp),
                            color = secondaryColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accentColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenFocus)
                            .testTag("hero_focus_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Focus timer",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Focus",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
            ) {
                val trackHeight = 8.dp.toPx()
                val thumbRadius = 7.5.dp.toPx()
                val usableWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
                val startX = thumbRadius
                val centerY = size.height / 2f
                val trackTop = centerY - trackHeight / 2f
                val fillWidth = (usableWidth * animatedProgress).coerceIn(0f, usableWidth)

                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(startX, trackTop),
                    size = Size(usableWidth, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )

                if (fillWidth > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(accentColor, secondaryColor)),
                        topLeft = Offset(startX, trackTop),
                        size = Size(fillWidth.coerceAtLeast(trackHeight), trackHeight),
                        cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    )
                }

                val thumbCenter = Offset(startX + fillWidth, centerY)
                drawCircle(color = secondaryColor, radius = thumbRadius, center = thumbCenter)
                drawCircle(color = thumbInner, radius = thumbRadius * 0.42f, center = thumbCenter)
                drawCircle(
                    color = thumbInner,
                    radius = thumbRadius,
                    center = thumbCenter,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun ScheduleFreeGapRow(
    gap: TimelineItem.FreeGapItem,
    use24h: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onFillGap: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = DateTimeUtils.formatMinutesOfDay(gap.startMinutes, use24h).lowercase(),
            style = MonoTimeStyle.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
            modifier = Modifier.width(58.dp)
        )

        TimelineNodeColumn(
            nodeColor = MaterialTheme.colorScheme.outlineVariant,
            isSoftGap = true,
            isFirst = isFirst,
            isLast = isLast
        )

        Surface(
            onClick = onFillGap,
            shape = RoundedCornerShape(15.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Free · ${DateTimeUtils.formatDuration(gap.durationMinutes)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "+ Add",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
    modifier: Modifier = Modifier
) {
    val isToday = uiState.selectedDateKey == uiState.todayDateKey
    val use24h = uiState.preferences.use24HourFormat
    val dateStrip = remember(uiState.selectedDateKey) {
        DateTimeUtils.dateStripKeys(uiState.selectedDateKey)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Bold Clean Top Header
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isToday) "TODAY'S RHYTHM" else "SCHEDULE",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = DateTimeUtils.formatDateHeader(uiState.selectedDateKey),
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!isToday) {
                            AssistChip(
                                onClick = onJumpToToday,
                                label = { Text(stringResource(R.string.jump_to_today), style = MaterialTheme.typography.labelLarge) },
                                modifier = Modifier.testTag("jump_today_button")
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onOpenAlertCalendar,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("open_alert_calendar_button")
                        ) {
                            Icon(
                                Icons.Default.CalendarMonth,
                                contentDescription = "Open Monthly Alert Calendar",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // 7-Day Date Strip (bold & spacious)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { onShiftDate(-7) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Previous week")
                    }

                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        dateStrip.forEach { dk ->
                            val isSelected = dk == uiState.selectedDateKey
                            val isCurrentDay = dk == uiState.todayDateKey
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isCurrentDay -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                tonalElevation = if (isSelected) 0.dp else 1.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectDate(dk) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = DateTimeUtils.formatShortWeekday(dk).take(2).uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Text(
                                        text = DateTimeUtils.formatDayNumber(dk),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            isCurrentDay -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = { onShiftDate(7) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next week")
                    }
                }

                // Clean Quick Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onOpenQuickShift,
                        enabled = uiState.selectedDayBlocks.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_shift_button")
                    ) {
                        Icon(Icons.Default.FastForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.shift_schedule), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }

                    FilledTonalButton(
                        onClick = onOpenSaveTemplate,
                        enabled = uiState.selectedDayBlocks.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_day_template_button")
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.save_as_template), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }

        // Bold Live Hero Card
        if (uiState.selectedDayBlocks.isNotEmpty()) {
            item(key = "hero_status") {
                DayStatusHeroCard(
                    uiState = uiState,
                    use24h = use24h,
                    onOpenFocusTimer = onOpenFocusTimer
                )
            }
        }

        // Timeline Items or Empty State
        if (uiState.timelineItems.isEmpty()) {
            item(key = "empty_state") {
                EmptyTimelineCard(
                    onAddBlock = { onOpenNewBlock(null, null) },
                    onBrowseTemplates = onNavigateToTemplates
                )
            }
        } else {
            items(
                items = uiState.timelineItems,
                key = { item ->
                    when (item) {
                        is TimelineItem.BlockItem -> "block_${item.block.id}"
                        is TimelineItem.FreeGapItem -> "gap_${item.startMinutes}_${item.endMinutes}"
                    }
                }
            ) { item ->
                when (item) {
                    is TimelineItem.BlockItem -> {
                        TimelineBlockRow(
                            item = item,
                            use24h = use24h,
                            onEdit = { onEditBlock(item.block) },
                            onDuplicate = { onDuplicateBlock(item.block) },
                            onDelete = { onDeleteBlock(item.block) },
                            onToggleComplete = { onToggleComplete(item) },
                            onOpenFocus = { onOpenFocusTimer(item.block) }
                        )
                    }
                    is TimelineItem.FreeGapItem -> {
                        FreeTimeGapRow(
                            gap = item,
                            onFillGap = { onOpenNewBlock(item.startMinutes, item.endMinutes) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayStatusHeroCard(
    uiState: CadenceUiState,
    use24h: Boolean,
    onOpenFocusTimer: (TimeBlockEntity) -> Unit
) {
    val active = uiState.activeBlock
    val upcoming = uiState.upcomingBlock

    val accentColor = when {
        active != null -> parseHexColor(active.block.colorHex, MaterialTheme.colorScheme.primary)
        upcoming != null -> parseHexColor(upcoming.block.colorHex, MaterialTheme.colorScheme.secondary)
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            accentColor.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when {
                    active != null -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                                Text(
                                    text = stringResource(R.string.active_now),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accentColor
                                )
                            }
                            Text(
                                text = "${DateTimeUtils.formatCountdown(active.remainingSeconds)} left",
                                style = MonoTimeStyle,
                                color = accentColor
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${active.block.emoji} ${active.block.title}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${DateTimeUtils.formatMinutesOfDay(active.block.startMinutes, use24h)} – ${DateTimeUtils.formatMinutesOfDay(active.block.endMinutes, use24h)}",
                                    style = MonoTimeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { onOpenFocusTimer(active.block) },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("hero_focus_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.focus_timer_action), style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        LiveCountdownSlider(
                            progressFraction = active.progressFraction,
                            remainingSeconds = active.remainingSeconds,
                            accentColor = accentColor,
                            modifier = Modifier.testTag("hero_live_slider")
                        )
                    }

                    upcoming != null -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.up_next),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accentColor
                                )
                                Text(
                                    text = "${upcoming.block.emoji} ${upcoming.block.title}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val minsUntil = (upcoming.block.startMinutes - uiState.currentMinutesOfDay).coerceAtLeast(0)
                                Text(
                                    text = "In ${DateTimeUtils.formatDuration(minsUntil)} · ${DateTimeUtils.formatMinutesOfDay(upcoming.block.startMinutes, use24h)}",
                                    style = MonoTimeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { onOpenFocusTimer(upcoming.block) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Start focus timer")
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = "${uiState.selectedDayBlocks.size} Blocks Planned",
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                }

                // Clean Spacious Summary Metrics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricPill(
                        label = "Busy",
                        value = DateTimeUtils.formatDuration(uiState.selectedDayScheduledMinutes),
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Free",
                        value = DateTimeUtils.formatDuration(uiState.selectedDayFreeMinutes),
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Done",
                        value = "${uiState.selectedDayCompletedCount}/${uiState.selectedDayBlocks.size}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TimelineBlockRow(
    item: TimelineItem.BlockItem,
    use24h: Boolean,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onToggleComplete: () -> Unit,
    onOpenFocus: () -> Unit
) {
    val block = item.block
    val blockColor = parseHexColor(block.colorHex, MaterialTheme.colorScheme.primary)
    val isActive = item.status == BlockStatus.ACTIVE
    val isUpcoming = item.status == BlockStatus.UPCOMING
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Wider Bold Time Rail
        Column(
            modifier = Modifier
                .width(74.dp)
                .padding(top = 10.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = DateTimeUtils.formatMinutesOfDay(block.startMinutes, use24h),
                style = MonoTimeStyle.copy(fontSize = 14.sp),
                color = if (isActive) blockColor else MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = DateTimeUtils.formatDuration(block.durationMinutes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Clean Bold Block Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isActive) {
                    blockColor.copy(alpha = 0.09f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 3.dp else 1.dp),
            modifier = Modifier
                .weight(1f)
                .border(
                    width = if (isActive) 2.dp else 1.dp,
                    color = if (isActive) blockColor else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(20.dp)
                )
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onEdit)
                .testTag("timeline_block_card_${block.id}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                // Bold left accent strip stretching cleanly to card height
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .fillMaxHeight()
                        .background(blockColor)
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Clean Tag + Status + Actions Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isActive) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = blockColor
                                ) {
                                    Text(
                                        text = "LIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            } else if (isUpcoming) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "NEXT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            item.tag?.let { tag ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = parseHexColor(tag.colorHex).copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = tag.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = parseHexColor(tag.colorHex),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onToggleComplete,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (item.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (item.isCompleted) "Mark incomplete" else "Mark complete",
                                    tint = if (item.isCompleted) blockColor else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            IconButton(
                                onClick = onOpenFocus,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "Open focus timer",
                                    tint = blockColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "More block options",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Edit", style = MaterialTheme.typography.bodyLarge) },
                                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onEdit()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.duplicate), style = MaterialTheme.typography.bodyLarge) },
                                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onDuplicate()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.delete), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error) },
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

                    // Bold Title & Large Emoji
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(text = block.emoji, fontSize = 24.sp)
                        Text(
                            text = block.title,
                            style = MaterialTheme.typography.titleMedium,
                            textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (item.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Crisp Time Range
                    Text(
                        text = "${DateTimeUtils.formatMinutesOfDay(block.startMinutes, use24h)} – ${DateTimeUtils.formatMinutesOfDay(block.endMinutes, use24h)}",
                        style = MonoTimeStyle.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (block.notes.isNotBlank()) {
                        Text(
                            text = block.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Live Block Slider + Back-Timer Countdown
                    if (isActive) {
                        Spacer(modifier = Modifier.height(2.dp))
                        LiveCountdownSlider(
                            progressFraction = item.progressFraction,
                            remainingSeconds = item.remainingSeconds,
                            accentColor = blockColor,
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
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450),
        label = "live_block_slider_progress"
    )
    val trackBg = MaterialTheme.colorScheme.surfaceVariant
    val thumbInner = MaterialTheme.colorScheme.surface
    val pct = (animatedProgress * 100f).toInt().coerceIn(0, 100)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accentColor.copy(alpha = 0.08f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$pct% elapsed",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "⏳ ${DateTimeUtils.formatCountdown(remainingSeconds)} left",
                        style = MonoTimeStyle.copy(fontSize = 14.sp),
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Slider-style track that fills smoothly with time + circular thumb
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            ) {
                val trackHeight = 10.dp.toPx()
                val thumbRadius = 9.dp.toPx()
                val usableWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
                val startX = thumbRadius
                val centerY = size.height / 2f
                val trackTop = centerY - trackHeight / 2f
                val fillWidth = (usableWidth * animatedProgress).coerceIn(0f, usableWidth)

                // Unfilled remaining track
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(startX, trackTop),
                    size = Size(usableWidth, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )

                // Filled elapsed track
                if (fillWidth > 0f) {
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(startX, trackTop),
                        size = Size(fillWidth.coerceAtLeast(trackHeight), trackHeight),
                        cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    )
                }

                // Slider thumb knob at active progress point
                val thumbCenter = Offset(startX + fillWidth, centerY)
                drawCircle(
                    color = accentColor,
                    radius = thumbRadius,
                    center = thumbCenter
                )
                drawCircle(
                    color = thumbInner,
                    radius = thumbRadius * 0.45f,
                    center = thumbCenter
                )
                drawCircle(
                    color = thumbInner,
                    radius = thumbRadius,
                    center = thumbCenter,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun FreeTimeGapRow(
    gap: TimelineItem.FreeGapItem,
    onFillGap: () -> Unit
) {
    val dashColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(modifier = Modifier.width(74.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onFillGap)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
            ) {
                drawLine(
                    color = dashColor,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${DateTimeUtils.formatDuration(gap.durationMinutes)} free",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "+ ${stringResource(R.string.fill_gap_action)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
            ) {
                drawLine(
                    color = dashColor,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
            }
        }
    }
}

@Composable
private fun EmptyTimelineCard(
    onAddBlock: () -> Unit,
    onBrowseTemplates: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_routine_hero),
                contentDescription = "Daily routine illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
            )
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.empty_timeline_title),
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = stringResource(R.string.empty_timeline_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onAddBlock,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("empty_add_block_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.add_block), style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onBrowseTemplates,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("empty_apply_template_button")
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Templates", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

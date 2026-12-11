package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlarmOn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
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
import kotlinx.coroutines.flow.first
import kotlin.math.abs

@Composable
fun TimelineScreen(
    uiState: CadenceUiState,
    shouldAutoCenterLive: Boolean = false,
    onLiveBlockCentered: () -> Unit = {},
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
    onOpenSettings: () -> Unit,
    onToggleMuteDate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isToday = uiState.selectedDateKey == uiState.todayDateKey
    val isDateMuted = uiState.preferences.isDateMuted(uiState.selectedDateKey)
    val use24h = uiState.preferences.use24HourFormat
    val dayTitle = DateTimeUtils.formatFriendlyDayTitle(uiState.selectedDateKey, uiState.todayDateKey)

    val listState = rememberLazyListState()
    val activeLiveIndex = remember(uiState.timelineItems) {
        uiState.timelineItems.indexOfFirst {
            it is TimelineItem.BlockItem && it.status == BlockStatus.ACTIVE
        }
    }

    LaunchedEffect(shouldAutoCenterLive, activeLiveIndex, uiState.selectedDateKey, uiState.todayDateKey) {
        if (!shouldAutoCenterLive || activeLiveIndex < 0 || uiState.selectedDateKey != uiState.todayDateKey) {
            return@LaunchedEffect
        }
        snapshotFlow { listState.layoutInfo.viewportSize.height }
            .first { it > 0 }

        listState.scrollToItem(activeLiveIndex)
        withFrameNanos { }

        val layoutInfo = listState.layoutInfo
        val viewportHeight = layoutInfo.viewportSize.height
        val activeInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeLiveIndex }
        if (viewportHeight > 0 && activeInfo != null) {
            val desiredTop = ((viewportHeight - activeInfo.size) / 2).coerceAtLeast(0)
            val delta = (activeInfo.offset - desiredTop).toFloat()
            if (abs(delta) > 4f) {
                listState.animateScrollBy(
                    value = delta,
                    animationSpec = tween(durationMillis = 360)
                )
            }
        }
        onLiveBlockCentered()
    }

    val totalBlocks = uiState.selectedDayBlocks.size
    val totalMinutes = remember(uiState.selectedDayBlocks) {
        uiState.selectedDayBlocks.sumOf { it.durationMinutes }
    }
    val completedCount = remember(uiState.timelineItems) {
        uiState.timelineItems.count { it is TimelineItem.BlockItem && it.isCompleted }
    }
    val subtitleText = remember(totalBlocks, totalMinutes, completedCount, isDateMuted) {
        when {
            isDateMuted && totalBlocks > 0 -> "Holiday Mode · $totalBlocks blocks"
            isDateMuted -> "Holiday Mode"
            totalBlocks == 0 -> "No blocks"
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

                if (uiState.selectedDayBlocks.isNotEmpty()) {
                    CadenceTopActionButton(
                        icon = Icons.Default.FastForward,
                        contentDescription = "Quick shift blocks",
                        onClick = onOpenQuickShift,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("schedule_quick_shift_button")
                    )
                    CadenceTopActionButton(
                        icon = Icons.Default.BookmarkAdd,
                        contentDescription = stringResource(R.string.save_as_template),
                        onClick = onOpenSaveTemplate,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.testTag("schedule_save_day_template_button")
                    )
                }

                CadenceTopActionButton(
                    icon = Icons.Default.CalendarMonth,
                    contentDescription = "Open Monthly Alert Calendar",
                    onClick = onOpenAlertCalendar,
                    tint = MaterialTheme.colorScheme.secondary,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.testTag("open_alert_calendar_button")
                )

                CadenceTopActionButton(
                    icon = Icons.Default.MoreVert,
                    contentDescription = "Open Settings",
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("schedule_overflow_button")
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                shape = RoundedCornerShape(14.dp),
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
                        .padding(horizontal = 11.dp, vertical = 7.dp),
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
                                "Holiday Mode On"
                            } else {
                                "Holiday Mode"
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

        // Timeline Scroll List with Native Rail, Full 24h Empty Time & Elevated M3 Cards
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (uiState.timelineItems.isEmpty()) {
                item(key = "empty_state") {
                    EmptyStateShowcaseCard(
                        icon = Icons.Default.Schedule,
                        illustrationResId = R.drawable.img_empty_schedule_1796865121985,
                        title = "No Blocks Scheduled",
                        description = null,
                        modifier = Modifier.padding(top = 4.dp)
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
                item(key = "full_day_empty_time") {
                    ScheduleFreeGapRow(
                        gap = TimelineItem.FreeGapItem(startMinutes = 0, endMinutes = 1440),
                        use24h = use24h,
                        isFirst = true,
                        isLast = true,
                        onFillGap = { onOpenNewBlock(0, null) }
                    )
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

@OptIn(ExperimentalLayoutApi::class)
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
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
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
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isActive) {
                        // Horizontal accent line with centered LIVE capsule
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
                                                MaterialTheme.colorScheme.secondary
                                            )
                                        )
                                    )
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.testTag("live_capsule_${block.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                    Text(
                                        text = "LIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.secondary,
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
                                            )
                                        )
                                    )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = pillColor,
                            modifier = Modifier.weight(1f, fill = false)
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

                    if (isActive) {
                        val pctDone = (item.progressFraction.coerceIn(0f, 1f) * 100f).toInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = block.title.ifBlank { pillName },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                    color = if (item.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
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
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    ) {
                                        Text(
                                            text = "$pctDone% done",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    if (block.sourceTemplateId != null) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Text(
                                                text = "Template",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            LiveSquareCountdownTile(
                                remainingSeconds = item.remainingSeconds,
                                accentColor = MaterialTheme.colorScheme.primary,
                                secondaryColor = MaterialTheme.colorScheme.secondary,
                                onOpenFocus = onOpenFocus,
                                modifier = Modifier
                                    .size(92.dp)
                                    .aspectRatio(1f)
                                    .testTag("hero_focus_button")
                            )
                        }

                        LiveCountdownSlider(
                            progressFraction = item.progressFraction,
                            accentColor = MaterialTheme.colorScheme.primary,
                            secondaryColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp)
                                .testTag("live_countdown_slider_${block.id}")
                        )
                    } else {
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
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSquareCountdownTile(
    remainingSeconds: Int,
    accentColor: Color,
    secondaryColor: Color,
    onOpenFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val countdownText = DateTimeUtils.formatCountdown(remainingSeconds)
    val isLongHours = remainingSeconds >= 3600

    Surface(
        onClick = onOpenFocus,
        shape = RoundedCornerShape(18.dp),
        color = secondaryColor.copy(alpha = 0.11f),
        border = BorderStroke(1.5.dp, secondaryColor.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 3.dp.toPx()
                val pad = strokeWidth / 2f + 2.dp.toPx()
                val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                drawRoundRect(
                    color = secondaryColor.copy(alpha = 0.10f),
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "LEFT",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.9.sp),
                    color = secondaryColor,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = countdownText,
                    style = MonoTimeStyle.copy(
                        fontSize = if (isLongHours) 14.5.sp else 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp
                    ),
                    color = secondaryColor,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Focus timer",
                        tint = accentColor,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "FOCUS",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, letterSpacing = 0.5.sp),
                        color = accentColor,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveCountdownSlider(
    progressFraction: Float,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450),
        label = "live_slider_progress"
    )
    Canvas(
        modifier = modifier.height(14.dp)
    ) {
        val trackHeight = 6.dp.toPx()
        val trackTop = (size.height - trackHeight) / 2f
        val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

        drawRoundRect(
            color = secondaryColor.copy(alpha = 0.16f),
            topLeft = Offset(0f, trackTop),
            size = Size(size.width, trackHeight),
            cornerRadius = radius
        )

        val fillWidth = (size.width * animatedProgress).coerceAtLeast(if (animatedProgress > 0f) trackHeight else 0f)
        if (fillWidth > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(accentColor, secondaryColor)),
                topLeft = Offset(0f, trackTop),
                size = Size(fillWidth, trackHeight),
                cornerRadius = radius
            )
            val thumbCenter = Offset(fillWidth.coerceIn(5.dp.toPx(), size.width - 5.dp.toPx()), size.height / 2f)
            drawCircle(
                color = Color.White,
                radius = 5.dp.toPx(),
                center = thumbCenter
            )
            drawCircle(
                color = secondaryColor,
                radius = 5.dp.toPx(),
                center = thumbCenter,
                style = Stroke(width = 2.dp.toPx())
            )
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
        Column(
            modifier = Modifier.width(58.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = DateTimeUtils.formatMinutesOfDay(gap.startMinutes, use24h).lowercase(),
                style = MonoTimeStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = DateTimeUtils.formatMinutesOfDay(gap.endMinutes, use24h).lowercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                maxLines = 1
            )
        }

        TimelineNodeColumn(
            nodeColor = MaterialTheme.colorScheme.outlineVariant,
            isSoftGap = true,
            isFirst = isFirst,
            isLast = isLast
        )

        Surface(
            onClick = onFillGap,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .weight(1f)
                .testTag("empty_time_slot_${gap.startMinutes}_${gap.endMinutes}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "⏳", fontSize = 14.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "Empty Time",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = DateTimeUtils.formatDuration(gap.durationMinutes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                ) {
                    Text(
                        text = "+ Fill",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

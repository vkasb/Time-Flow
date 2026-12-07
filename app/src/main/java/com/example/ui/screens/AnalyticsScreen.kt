package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AnalyticsSnapshot
import com.example.data.DailyBarStat
import com.example.data.TagStatItem
import com.example.ui.components.CadenceDateSwitcherBar
import com.example.ui.components.CadenceScreenTopBar
import com.example.ui.components.CadenceTopActionButton
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.parseHexColor
import com.example.util.DateTimeUtils
import com.example.viewmodel.CadenceUiState
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    uiState: CadenceUiState,
    onShiftDate: (Int) -> Unit,
    onOpenAlertCalendar: () -> Unit,
    onOpenLedger: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedRangeIndex by remember { mutableIntStateOf(0) } // 0 = Day, 1 = 7 Days
    var overflowExpanded by remember { mutableStateOf(false) }

    val snapshot: AnalyticsSnapshot = if (selectedRangeIndex == 0) {
        uiState.selectedDayAnalytics
    } else {
        uiState.sevenDayAnalytics
    }

    val totalBlocks = snapshot.totalBlocksCount
    val completedBlocks = snapshot.completedBlocksCount
    val uncompletedBlocks = (totalBlocks - completedBlocks).coerceAtLeast(0)
    val completedPct = if (totalBlocks > 0) ((completedBlocks * 100f) / totalBlocks).roundToInt() else 0
    val uncompletedPct = if (totalBlocks > 0) (100 - completedPct).coerceAtLeast(0) else 0

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CadenceScreenTopBar(
            title = "Statistics",
            subtitle = "${DateTimeUtils.formatDuration(snapshot.totalScheduledMinutes)} scheduled · $completedPct% done",
            actions = {
                CadenceTopActionButton(
                    icon = Icons.Default.AccountBalanceWallet,
                    contentDescription = "Open Hisab Book",
                    onClick = onOpenLedger,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("stats_open_ledger_button")
                )
                Box {
                    CadenceTopActionButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = "Statistics options",
                        onClick = { overflowExpanded = true },
                        modifier = Modifier.testTag("stats_overflow_button")
                    )
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false }
                    ) {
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            CadenceDateSwitcherBar(
                dateLabel = if (selectedRangeIndex == 0) {
                    DateTimeUtils.formatShortDateWithYear(uiState.selectedDateKey)
                } else {
                    "7 Days · ${DateTimeUtils.formatDateHeader(uiState.selectedDateKey)}"
                },
                onPrevious = { onShiftDate(-1) },
                onNext = { onShiftDate(1) },
                onCenterClick = onOpenAlertCalendar
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Day / 7-Day Selector
            item(key = "range_toggle") {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("analytics_range_selector")
                ) {
                    val options = listOf("Day", stringResource(R.string.analytics_7days))
                    options.forEachIndexed { index, label ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                            onClick = { selectedRangeIndex = index },
                            selected = selectedRangeIndex == index
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Ring / Donut Hero Card + Share Button
            item(key = "ring_chart_card") {
                ElevatedCard(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statistics_donut_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            StatisticsRingChart(
                                tagStats = snapshot.tagStats,
                                scheduledMinutes = snapshot.totalScheduledMinutes,
                                emptyMinutes = snapshot.totalFreeMinutes
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Activity Distribution",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${snapshot.tagStats.size} categories · $totalBlocks blocks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Button(
                                onClick = {
                                    val periodLabel = if (selectedRangeIndex == 0) {
                                        DateTimeUtils.formatShortDateWithYear(uiState.selectedDateKey)
                                    } else {
                                        "Last 7 Days ending ${DateTimeUtils.formatShortDateWithYear(uiState.selectedDateKey)}"
                                    }
                                    val shareBody = buildStatsShareText(periodLabel, snapshot)
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareBody)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share Schedule Statistics"))
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("statistics_share_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // 2-Column KPI Completion Card
            item(key = "completion_card") {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statistics_completion_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Completed",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "$completedBlocks ($completedPct%)",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Remaining",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "$uncompletedBlocks ($uncompletedPct%)",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Activity Pills Breakdown + Progress Bars inside ElevatedCard
            item(key = "activity_breakdown_list") {
                val maxStatMins = (snapshot.tagStats.maxOfOrNull { it.minutes } ?: 1).coerceAtLeast(1)
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "Time Breakdown",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        snapshot.tagStats.forEach { stat ->
                            val color = parseHexColor(stat.tag.colorHex, MaterialTheme.colorScheme.primary)
                            val fraction = (stat.minutes.toFloat() / maxStatMins.toFloat()).coerceIn(0.06f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = color
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Text(text = stat.tag.emoji, fontSize = 14.sp)
                                            Text(
                                                text = stat.tag.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = DateTimeUtils.formatDuration(stat.minutes),
                                        style = MonoTimeStyle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(color)
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Empty time",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Text(
                                    text = DateTimeUtils.formatDuration(snapshot.totalFreeMinutes),
                                    style = MonoTimeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 7-Day Daily Bars Card (shown when 7-Day mode is selected)
            if (selectedRangeIndex == 1) {
                item(key = "seven_day_bars") {
                    ElevatedCard(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.daily_rhythm),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "24h",
                                    style = MonoTimeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SevenDayStackedBarChart(
                                bars = uiState.sevenDayAnalytics.dailyBars,
                                todayDateKey = uiState.todayDateKey,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatisticsRingChart(
    tagStats: List<TagStatItem>,
    scheduledMinutes: Int,
    emptyMinutes: Int
) {
    val emptyTrack = MaterialTheme.colorScheme.surfaceContainerHigh
    val totalDay = (scheduledMinutes + emptyMinutes).coerceAtLeast(1)

    Box(
        modifier = Modifier.size(210.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 38.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = emptyTrack,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth)
            )

            val totalTagMins = tagStats.sumOf { it.minutes }.coerceAtLeast(1)
            val totalScheduledSweep = ((scheduledMinutes.toFloat() / totalDay.toFloat()) * 360f).coerceIn(0f, 360f)

            var startAngle = -90f
            val gapDeg = if (tagStats.size > 1) 1.8f else 0f
            tagStats.forEach { stat ->
                val rawSweep = (stat.minutes.toFloat() / totalTagMins.toFloat()) * totalScheduledSweep
                val drawSweep = (rawSweep - gapDeg).coerceAtLeast(1.5f)
                drawArc(
                    color = parseHexColor(stat.tag.colorHex),
                    startAngle = startAngle,
                    sweepAngle = drawSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                startAngle += rawSweep
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = DateTimeUtils.formatDuration(scheduledMinutes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Scheduled",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SevenDayStackedBarChart(
    bars: List<DailyBarStat>,
    todayDateKey: String,
    modifier: Modifier = Modifier
) {
    if (bars.isEmpty()) return
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val primaryColor = MaterialTheme.colorScheme.primary

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val count = bars.size
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.48f).coerceIn(16.dp.toPx(), 32.dp.toPx())
            val maxHeight = size.height

            bars.forEachIndexed { idx, day ->
                val centerX = slotWidth * idx + slotWidth / 2f
                val left = centerX - barWidth / 2f

                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, maxHeight),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                )

                val totalDayTagMins = day.tagMinutes.sumOf { it.second }.coerceAtLeast(1)
                val scheduledHeight = (day.scheduledMinutes.toFloat() / 1440f).coerceIn(0f, 1f) * maxHeight
                var currentBottom = maxHeight

                if (day.tagMinutes.isNotEmpty() && scheduledHeight > 1f) {
                    day.tagMinutes.forEach { (hex, mins) ->
                        val segHeight = (mins.toFloat() / totalDayTagMins.toFloat()) * scheduledHeight
                        val topY = (currentBottom - segHeight).coerceAtLeast(0f)
                        drawRoundRect(
                            color = parseHexColor(hex, primaryColor),
                            topLeft = Offset(left, topY),
                            size = Size(barWidth, segHeight.coerceAtLeast(2f)),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                        currentBottom = topY
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            bars.forEach { day ->
                val isToday = day.dateKey == todayDateKey
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = day.shortDayLabel.take(3),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (day.scheduledMinutes > 0) "${(day.scheduledMinutes / 60f).roundToInt()}h" else "0h",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun buildStatsShareText(periodLabel: String, snapshot: AnalyticsSnapshot): String {
    val sb = StringBuilder()
    sb.appendLine("📊 Cadence Statistics — $periodLabel")
    sb.appendLine("Scheduled: ${DateTimeUtils.formatDuration(snapshot.totalScheduledMinutes)}")
    sb.appendLine("Empty time: ${DateTimeUtils.formatDuration(snapshot.totalFreeMinutes)}")
    sb.appendLine("Completed: ${snapshot.completedBlocksCount}/${snapshot.totalBlocksCount} blocks")
    if (snapshot.tagStats.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("Activities:")
        snapshot.tagStats.forEach { stat ->
            sb.appendLine("• ${stat.tag.emoji} ${stat.tag.name}: ${DateTimeUtils.formatDuration(stat.minutes)}")
        }
    }
    return sb.toString().trim()
}

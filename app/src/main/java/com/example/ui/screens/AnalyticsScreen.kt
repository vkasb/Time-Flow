package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AnalyticsSnapshot
import com.example.data.DailyBarStat
import com.example.data.TagStatItem
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.parseHexColor
import com.example.util.DateTimeUtils
import com.example.viewmodel.CadenceUiState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    uiState: CadenceUiState,
    modifier: Modifier = Modifier
) {
    var selectedRangeIndex by remember { mutableIntStateOf(0) } // 0 = Today, 1 = Last 7 Days
    val snapshot: AnalyticsSnapshot = if (selectedRangeIndex == 0) {
        uiState.todayAnalytics
    } else {
        uiState.sevenDayAnalytics
    }

    val totalCapacity = (snapshot.totalScheduledMinutes + snapshot.totalFreeMinutes).coerceAtLeast(1)
    val busyPct = ((snapshot.totalScheduledMinutes.toFloat() / totalCapacity) * 100f).roundToInt()
    val emptyPct = (100 - busyPct).coerceAtLeast(0)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "analytics_header") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "INSIGHTS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.analytics_title),
                    style = MaterialTheme.typography.displayMedium
                )

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("analytics_range_selector")
                ) {
                    val options = listOf(
                        stringResource(R.string.analytics_today),
                        stringResource(R.string.analytics_7days)
                    )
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
        }

        // Bold Summary Cards
        item(key = "summary_metrics") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryStatCard(
                    label = "Busy Time",
                    value = DateTimeUtils.formatDuration(snapshot.totalScheduledMinutes),
                    sub = "$busyPct% used",
                    highlight = true,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatCard(
                    label = "Empty Time",
                    value = DateTimeUtils.formatDuration(snapshot.totalFreeMinutes),
                    sub = "$emptyPct% free",
                    highlight = false,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatCard(
                    label = "Done",
                    value = "${snapshot.completedBlocksCount}/${snapshot.totalBlocksCount}",
                    sub = "blocks",
                    highlight = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // NEW: Busy vs. Empty Time Filled Pie Chart Card
        item(key = "busy_empty_pie_card") {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("busy_empty_pie_card")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Busy vs. Empty Time",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "$busyPct% Busy",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    BusyVsEmptyPieChart(
                        busyMinutes = snapshot.totalScheduledMinutes,
                        emptyMinutes = snapshot.totalFreeMinutes,
                        busyPct = busyPct,
                        emptyPct = emptyPct
                    )
                }
            }
        }

        // Donut Chart Card: Time Distribution by Tag
        item(key = "donut_card") {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Text(
                        text = stringResource(R.string.tag_breakdown),
                        style = MaterialTheme.typography.headlineSmall
                    )

                    if (snapshot.tagStats.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No blocks scheduled in this period yet. Add blocks or apply a Day Template to view your tag breakdown.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(22.dp)
                            )
                        }
                    } else {
                        TagDonutChart(
                            tagStats = snapshot.tagStats,
                            totalScheduledMinutes = snapshot.totalScheduledMinutes,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(225.dp)
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            snapshot.tagStats.forEach { stat ->
                                TagBreakdownRow(stat = stat)
                            }
                        }
                    }
                }
            }
        }

        // 7-Day Bar Chart Card: Scheduled vs Free Time
        item(key = "bar_chart_card") {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.daily_rhythm),
                            style = MaterialTheme.typography.headlineSmall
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
                            .height(210.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BusyVsEmptyPieChart(
    busyMinutes: Int,
    emptyMinutes: Int,
    busyPct: Int,
    emptyPct: Int
) {
    val busyColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)
    val emptyLegendDot = MaterialTheme.colorScheme.secondary
    val dividerColor = MaterialTheme.colorScheme.surface
    val total = (busyMinutes + emptyMinutes).coerceAtLeast(1)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Box(
            modifier = Modifier.size(210.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val diameter = size.minDimension
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val pieSize = Size(diameter, diameter)

                val busySweep = (busyMinutes.toFloat() / total.toFloat()) * 360f
                val emptySweep = 360f - busySweep

                // Empty Time slice
                if (emptySweep > 0f) {
                    drawArc(
                        color = emptyColor,
                        startAngle = -90f + busySweep,
                        sweepAngle = emptySweep,
                        useCenter = true,
                        topLeft = topLeft,
                        size = pieSize
                    )
                }

                // Busy Time slice
                if (busySweep > 0f) {
                    drawArc(
                        color = busyColor,
                        startAngle = -90f,
                        sweepAngle = busySweep,
                        useCenter = true,
                        topLeft = topLeft,
                        size = pieSize
                    )
                }

                // Crisp outer ring
                drawCircle(
                    color = dividerColor,
                    radius = diameter / 2f,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }

        // Bold Legend Cards for Busy vs Empty
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = busyColor.copy(alpha = 0.12f),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(busyColor)
                        )
                        Text(
                            text = "Busy Time",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = DateTimeUtils.formatDuration(busyMinutes),
                        style = MaterialTheme.typography.headlineSmall,
                        color = busyColor
                    )
                    Text(
                        text = "$busyPct% scheduled",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(emptyLegendDot)
                        )
                        Text(
                            text = "Empty Time",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = DateTimeUtils.formatDuration(emptyMinutes),
                        style = MaterialTheme.typography.headlineSmall,
                        color = emptyLegendDot
                    )
                    Text(
                        text = "$emptyPct% available",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    sub: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TagDonutChart(
    tagStats: List<TagStatItem>,
    totalScheduledMinutes: Int,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val totalMins = tagStats.sumOf { it.minutes }.coerceAtLeast(1)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(210.dp)) {
            val strokeWidth = 28.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth)
            )

            var startAngle = -90f
            val gapDegrees = if (tagStats.size > 1) 3f else 0f
            tagStats.forEach { stat ->
                val rawSweep = (stat.minutes.toFloat() / totalMins.toFloat()) * 360f
                val drawSweep = (rawSweep - gapDegrees).coerceAtLeast(2f)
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
                text = DateTimeUtils.formatDuration(totalScheduledMinutes),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Scheduled",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TagBreakdownRow(stat: TagStatItem) {
    val color = parseHexColor(stat.tag.colorHex)
    val pctText = String.format(Locale.US, "%.0f%%", stat.percentageOfScheduled)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Text(
                    text = "${stat.tag.emoji} ${stat.tag.name}",
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Text(
                text = "${DateTimeUtils.formatDuration(stat.minutes)} · $pctText",
                style = MonoTimeStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        LinearProgressIndicator(
            progress = { (stat.percentageOfScheduled / 100f).coerceIn(0f, 1f) },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun SevenDayStackedBarChart(
    bars: List<DailyBarStat>,
    todayDateKey: String,
    modifier: Modifier = Modifier
) {
    if (bars.isEmpty()) return
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val count = bars.size
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.50f).coerceIn(18.dp.toPx(), 36.dp.toPx())
            val maxHeight = size.height

            bars.forEachIndexed { idx, day ->
                val centerX = slotWidth * idx + slotWidth / 2f
                val left = centerX - barWidth / 2f

                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, maxHeight),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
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
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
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
                        style = MaterialTheme.typography.labelMedium,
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

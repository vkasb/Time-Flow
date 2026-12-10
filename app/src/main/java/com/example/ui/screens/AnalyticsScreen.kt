package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AnalyticsBucketBar
import com.example.data.AnalyticsPeriod
import com.example.data.AnalyticsSnapshot
import com.example.data.TagStatItem
import com.example.data.TimeOfDayStat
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
    onSelectPeriod: (AnalyticsPeriod) -> Unit,
    onShiftDate: (Int) -> Unit,
    onOpenAlertCalendar: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val selectedPeriod = uiState.selectedAnalyticsPeriod
    val snapshot: AnalyticsSnapshot = uiState.periodAnalytics

    val totalBlocks = snapshot.totalBlocksCount
    val completedBlocks = snapshot.completedBlocksCount
    val uncompletedBlocks = (totalBlocks - completedBlocks).coerceAtLeast(0)
    val completedPct = if (totalBlocks > 0) ((completedBlocks * 100f) / totalBlocks).roundToInt() else 0
    val uncompletedPct = if (totalBlocks > 0) (100 - completedPct).coerceAtLeast(0) else 0
    val utilizationPct = if (snapshot.totalCapacityMinutes > 0) {
        ((snapshot.totalScheduledMinutes * 100f) / snapshot.totalCapacityMinutes).roundToInt().coerceIn(0, 100)
    } else 0
    val shiftStepDays = when (selectedPeriod) {
        AnalyticsPeriod.DAILY -> 1
        AnalyticsPeriod.WEEKLY -> 7
        AnalyticsPeriod.MONTHLY -> 30
        AnalyticsPeriod.HALF_YEARLY -> 180
        AnalyticsPeriod.YEARLY -> 365
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CadenceScreenTopBar(
            title = "Statistics",
            subtitle = "${selectedPeriod.label} · ${DateTimeUtils.formatDuration(snapshot.totalScheduledMinutes)} · $completedPct% done",
            actions = {
                CadenceTopActionButton(
                    icon = Icons.Default.MoreVert,
                    contentDescription = "Open Settings",
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("stats_overflow_button")
                )
            }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            CadenceDateSwitcherBar(
                dateLabel = snapshot.periodRangeLabel.ifBlank {
                    DateTimeUtils.formatShortDateWithYear(uiState.selectedDateKey)
                },
                onPrevious = { onShiftDate(-shiftStepDays) },
                onNext = { onShiftDate(shiftStepDays) },
                onCenterClick = onOpenAlertCalendar
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 5-Timeframe Selector (Daily / Weekly / Monthly / 6 Mon / Yearly)
            item(key = "range_toggle") {
                AnalyticsPeriodSelector(
                    selectedPeriod = selectedPeriod,
                    onSelectPeriod = onSelectPeriod,
                    modifier = Modifier.testTag("analytics_range_selector")
                )
            }

            // Ring / Donut Hero Card + Utilization & Share Button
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
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            StatisticsRingChart(
                                tagStats = snapshot.tagStats,
                                scheduledMinutes = snapshot.totalScheduledMinutes,
                                emptyMinutes = snapshot.totalFreeMinutes,
                                utilizationPct = utilizationPct
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MiniHeroPill(
                                label = "Scheduled",
                                value = DateTimeUtils.formatDuration(snapshot.totalScheduledMinutes),
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                valueColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            MiniHeroPill(
                                label = "Empty Time",
                                value = DateTimeUtils.formatDuration(snapshot.totalFreeMinutes),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            MiniHeroPill(
                                label = "Utilization",
                                value = "$utilizationPct%",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                valueColor = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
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
                                    val shareBody = buildStatsShareText(snapshot)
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
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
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

            // Advanced 2x2 KPI Performance & Streak Matrix
            item(key = "advanced_kpi_matrix") {
                val activeDayPct = ((snapshot.activeDaysCount * 100f) / snapshot.totalDaysCount.coerceAtLeast(1)).roundToInt()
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Performance & Consistency",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = selectedPeriod.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdvancedKpiTile(
                                icon = Icons.Default.CheckCircle,
                                label = "Completed",
                                value = "$completedBlocks ($completedPct%)",
                                sublabel = "$uncompletedBlocks pending ($uncompletedPct%)",
                                accentColor = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                                modifier = Modifier.weight(1f)
                            )
                            AdvancedKpiTile(
                                icon = Icons.Default.LocalFireDepartment,
                                label = "Streak",
                                value = "${snapshot.currentStreakDays}d",
                                sublabel = "Best: ${snapshot.bestStreakDays}d",
                                accentColor = MaterialTheme.colorScheme.secondary,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdvancedKpiTile(
                                icon = Icons.Default.CalendarToday,
                                label = "Active Days",
                                value = "${snapshot.activeDaysCount}/${snapshot.totalDaysCount}",
                                sublabel = "$activeDayPct% scheduled",
                                accentColor = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.weight(1f)
                            )
                            AdvancedKpiTile(
                                icon = Icons.Default.TrendingUp,
                                label = "Daily Average",
                                value = DateTimeUtils.formatDuration(snapshot.avgDailyScheduledMinutes),
                                sublabel = "Peak: ${snapshot.peakBucketLabel}",
                                accentColor = MaterialTheme.colorScheme.secondary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Multi-Period Trend & Stacked Activity Bar Chart (Shown for ALL 5 Timeframes)
            item(key = "trend_bar_chart") {
                val chartTitle = when (selectedPeriod) {
                    AnalyticsPeriod.DAILY -> "24-Hour Density Rhythm"
                    AnalyticsPeriod.WEEKLY -> "7-Day Schedule Rhythm"
                    AnalyticsPeriod.MONTHLY -> "30-Day Consistency Chart"
                    AnalyticsPeriod.HALF_YEARLY -> "6-Month Trajectory"
                    AnalyticsPeriod.YEARLY -> "12-Month Annual Overview"
                }
                val rightSubtitle = if (snapshot.peakBucketMinutes > 0) {
                    "Peak: ${snapshot.peakBucketLabel} (${DateTimeUtils.formatDuration(snapshot.peakBucketMinutes)})"
                } else {
                    "No blocks yet"
                }

                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statistics_trend_chart_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = chartTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = rightSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        MultiPeriodStackedBarChart(
                            period = selectedPeriod,
                            bars = snapshot.trendBars,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(185.dp)
                        )
                    }
                }
            }

            // Time-of-Day Energy Window Analytics
            item(key = "time_of_day_card") {
                val peakWindow = snapshot.timeOfDayStats.maxByOrNull { it.minutes }
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statistics_time_of_day_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Time-of-Day Focus",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (peakWindow != null && peakWindow.minutes > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = "${peakWindow.emoji} Peak: ${peakWindow.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        val todColors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.secondary,
                            MaterialTheme.colorScheme.tertiary,
                            MaterialTheme.colorScheme.outline
                        )

                        snapshot.timeOfDayStats.forEachIndexed { idx, stat ->
                            TimeOfDayRow(
                                stat = stat,
                                barColor = todColors[idx % todColors.size],
                                isPeak = peakWindow != null && peakWindow.minutes > 0 && stat.label == peakWindow.label
                            )
                        }
                    }
                }
            }

            // Weekday vs Weekend Split (Multi-day views)
            if (selectedPeriod != AnalyticsPeriod.DAILY) {
                item(key = "weekday_weekend_card") {
                    WeekdayWeekendSplitCard(
                        weekdayMinutes = snapshot.weekdayScheduledMinutes,
                        weekendMinutes = snapshot.weekendScheduledMinutes
                    )
                }
            }

            // Activity Pills Breakdown + Progress Bars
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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${stat.percentageOfScheduled.roundToInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = DateTimeUtils.formatDuration(stat.minutes),
                                            style = MonoTimeStyle,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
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
        }
    }
}

@Composable
private fun AnalyticsPeriodSelector(
    selectedPeriod: AnalyticsPeriod,
    onSelectPeriod: (AnalyticsPeriod) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnalyticsPeriod.entries.forEach { period ->
                val selected = period == selectedPeriod
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shadowElevation = if (selected) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectPeriod(period) }
                        .testTag("period_tab_${period.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = period.shortLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniHeroPill(
    label: String,
    value: String,
    containerColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MonoTimeStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = valueColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AdvancedKpiTile(
    icon: ImageVector,
    label: String,
    value: String,
    sublabel: String,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TimeOfDayRow(
    stat: TimeOfDayStat,
    barColor: Color,
    isPeak: Boolean
) {
    val pct = stat.percentageOfScheduled.roundToInt().coerceIn(0, 100)
    val fraction = if (stat.minutes > 0) (stat.percentageOfScheduled / 100f).coerceIn(0.05f, 1f) else 0f

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(text = stat.emoji, fontSize = 14.sp)
                Text(
                    text = stat.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isPeak) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stat.timeRange,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isPeak) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = DateTimeUtils.formatDuration(stat.minutes),
                    style = MonoTimeStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(barColor)
                )
            }
        }
    }
}

@Composable
private fun WeekdayWeekendSplitCard(
    weekdayMinutes: Int,
    weekendMinutes: Int
) {
    val total = (weekdayMinutes + weekendMinutes).coerceAtLeast(1)
    val weekdayPct = if (weekdayMinutes + weekendMinutes > 0) ((weekdayMinutes * 100f) / total).roundToInt() else 0
    val weekendPct = if (weekdayMinutes + weekendMinutes > 0) (100 - weekdayPct).coerceAtLeast(0) else 0
    val weekdayFrac = if (weekdayMinutes + weekendMinutes > 0) (weekdayMinutes.toFloat() / total).coerceIn(0.05f, 0.95f) else 0.5f

    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Weekday vs Weekend Balance",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                if (weekdayMinutes + weekendMinutes > 0) {
                    Box(
                        modifier = Modifier
                            .weight(weekdayFrac)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Box(
                        modifier = Modifier
                            .weight((1f - weekdayFrac).coerceAtLeast(0.05f))
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.secondary)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Text(
                        text = "Weekdays: ${DateTimeUtils.formatDuration(weekdayMinutes)} ($weekdayPct%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.secondary)
                    )
                    Text(
                        text = "Weekend: ${DateTimeUtils.formatDuration(weekendMinutes)} ($weekendPct%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun StatisticsRingChart(
    tagStats: List<TagStatItem>,
    scheduledMinutes: Int,
    emptyMinutes: Int,
    utilizationPct: Int
) {
    val emptyTrack = MaterialTheme.colorScheme.surfaceContainerHigh
    val totalDay = (scheduledMinutes + emptyMinutes).coerceAtLeast(1)

    Box(
        modifier = Modifier.size(204.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 36.dp.toPx()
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
                text = "$utilizationPct% active",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MultiPeriodStackedBarChart(
    period: AnalyticsPeriod,
    bars: List<AnalyticsBucketBar>,
    modifier: Modifier = Modifier
) {
    if (bars.isEmpty()) return
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val primaryColor = MaterialTheme.colorScheme.primary
    val maxScaleMinutes = remember(bars, period) {
        when (period) {
            AnalyticsPeriod.DAILY -> 240
            AnalyticsPeriod.WEEKLY,
            AnalyticsPeriod.MONTHLY -> 1440
            AnalyticsPeriod.HALF_YEARLY,
            AnalyticsPeriod.YEARLY -> (bars.maxOfOrNull { it.scheduledMinutes } ?: 1).coerceAtLeast(60)
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val count = bars.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = when {
                count <= 7 -> (slotWidth * 0.48f).coerceIn(16.dp.toPx(), 32.dp.toPx())
                count <= 14 -> (slotWidth * 0.56f).coerceIn(10.dp.toPx(), 20.dp.toPx())
                else -> (slotWidth * 0.62f).coerceIn(4.dp.toPx(), 10.dp.toPx())
            }
            val barRadius = if (count > 14) 3.dp.toPx() else 7.dp.toPx()
            val maxHeight = size.height

            bars.forEachIndexed { idx, bucket ->
                val centerX = slotWidth * idx + slotWidth / 2f
                val left = centerX - barWidth / 2f

                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, maxHeight),
                    cornerRadius = CornerRadius(barRadius, barRadius)
                )

                val totalTagMins = bucket.tagMinutes.sumOf { it.second }.coerceAtLeast(1)
                val heightRatio = (bucket.scheduledMinutes.toFloat() / maxScaleMinutes.toFloat()).coerceIn(0f, 1f)
                val scheduledHeight = heightRatio * maxHeight
                var currentBottom = maxHeight

                if (bucket.tagMinutes.isNotEmpty() && scheduledHeight > 1f) {
                    bucket.tagMinutes.forEach { (hex, mins) ->
                        val segHeight = (mins.toFloat() / totalTagMins.toFloat()) * scheduledHeight
                        val topY = (currentBottom - segHeight).coerceAtLeast(0f)
                        drawRoundRect(
                            color = parseHexColor(hex, primaryColor),
                            topLeft = Offset(left, topY),
                            size = Size(barWidth, segHeight.coerceAtLeast(2f)),
                            cornerRadius = CornerRadius((barRadius * 0.6f), (barRadius * 0.6f))
                        )
                        currentBottom = topY
                    }
                }
            }
        }

        if (period == AnalyticsPeriod.MONTHLY) {
            val indicesToShow = listOf(0, 7, 14, 21, bars.lastIndex).distinct().filter { it in bars.indices }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                indicesToShow.forEach { idx ->
                    val b = bars[idx]
                    Text(
                        text = "${b.label} (${(b.scheduledMinutes / 60f).roundToInt()}h)",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (b.isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (b.isCurrent) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth()) {
                bars.forEach { bucket ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (period == AnalyticsPeriod.YEARLY) bucket.label.take(1) else bucket.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (period == AnalyticsPeriod.DAILY) 9.5.sp else 10.5.sp
                            ),
                            color = if (bucket.isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (bucket.isCurrent) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                        Text(
                            text = formatCompactHours(bucket.scheduledMinutes),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private fun formatCompactHours(minutes: Int): String {
    if (minutes <= 0) return "0h"
    val hours = minutes / 60f
    return if (hours < 1f) "${minutes}m" else "${hours.roundToInt()}h"
}

private fun buildStatsShareText(snapshot: AnalyticsSnapshot): String {
    val sb = StringBuilder()
    sb.appendLine("📊 Time Flow ${snapshot.period.label} Statistics — ${snapshot.periodRangeLabel}")
    sb.appendLine("Scheduled: ${DateTimeUtils.formatDuration(snapshot.totalScheduledMinutes)}")
    sb.appendLine("Empty time: ${DateTimeUtils.formatDuration(snapshot.totalFreeMinutes)}")
    sb.appendLine("Completed: ${snapshot.completedBlocksCount}/${snapshot.totalBlocksCount} blocks")
    sb.appendLine("Active Days: ${snapshot.activeDaysCount}/${snapshot.totalDaysCount} · Streak: ${snapshot.currentStreakDays}d (Best: ${snapshot.bestStreakDays}d)")
    sb.appendLine("Daily Avg: ${DateTimeUtils.formatDuration(snapshot.avgDailyScheduledMinutes)}")
    if (snapshot.tagStats.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("Activities:")
        snapshot.tagStats.forEach { stat ->
            sb.appendLine("• ${stat.tag.emoji} ${stat.tag.name}: ${DateTimeUtils.formatDuration(stat.minutes)}")
        }
    }
    return sb.toString().trim()
}

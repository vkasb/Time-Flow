package com.example.ui.ledger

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LedgerAnalyticsRange
import com.example.data.LedgerPeriodBar
import com.example.util.CurrencyUtils
import com.example.viewmodel.LedgerUiState
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun LedgerAnalyticsScreen(
    uiState: LedgerUiState,
    onSelectRange: (LedgerAnalyticsRange) -> Unit,
    modifier: Modifier = Modifier
) {
    val snapshot = uiState.analytics
    val totalVolume = (snapshot.totalGave + snapshot.totalGot).coerceAtLeast(0.0)
    val gavePct = if (totalVolume > 0.0) ((snapshot.totalGave / totalVolume) * 100.0).roundToInt() else 50
    val gotPct = if (totalVolume > 0.0) (100 - gavePct).coerceAtLeast(0) else 50

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "FINANCIAL INSIGHTS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Hisab Analysis",
                    style = MaterialTheme.typography.displayMedium
                )

                val ranges = LedgerAnalyticsRange.entries
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("ledger_analytics_range")
                ) {
                    ranges.forEachIndexed { idx, range ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = ranges.size),
                            selected = uiState.analyticsRange == range,
                            onClick = { onSelectRange(range) }
                        ) {
                            Text(
                                text = when (range) {
                                    LedgerAnalyticsRange.TODAY -> "Today"
                                    LedgerAnalyticsRange.SEVEN_DAYS -> "7 Days"
                                    LedgerAnalyticsRange.MONTH -> "Month"
                                    LedgerAnalyticsRange.ALL_TIME -> "All"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 2x2 Summary KPI Grid
        item(key = "kpis") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnalyticsKpiCard(
                        label = "UDHAR DIYA (GAVE)",
                        value = CurrencyUtils.formatRupees(snapshot.totalGave),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        valueColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsKpiCard(
                        label = "JAMA / LIYA (GOT)",
                        value = CurrencyUtils.formatRupees(snapshot.totalGot),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        valueColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val net = snapshot.netFlow
                    AnalyticsKpiCard(
                        label = "NET FLOW",
                        value = when {
                            net > 0.01 -> "+${CurrencyUtils.formatRupees(net)} Lena"
                            net < -0.01 -> "${CurrencyUtils.formatRupees(abs(net))} Dena"
                            else -> "₹0 Balanced"
                        },
                        containerColor = MaterialTheme.colorScheme.surface,
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsKpiCard(
                        label = "TOTAL ENTRIES",
                        value = "${snapshot.transactionCount}",
                        containerColor = MaterialTheme.colorScheme.surface,
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Pie Chart Card: Gave vs Got
        item(key = "pie_chart") {
            val gaveColor = MaterialTheme.colorScheme.primary
            val gotColor = MaterialTheme.colorScheme.secondary
            val trackColor = MaterialTheme.colorScheme.surfaceVariant

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Cashflow Split (Diya vs Liya)",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(144.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                if (totalVolume <= 0.0) {
                                    drawArc(
                                        color = trackColor,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = true
                                    )
                                } else {
                                    val gaveSweep = ((snapshot.totalGave / totalVolume) * 360.0).toFloat()
                                    val gotSweep = 360f - gaveSweep
                                    drawArc(
                                        color = gaveColor,
                                        startAngle = -90f,
                                        sweepAngle = gaveSweep,
                                        useCenter = true
                                    )
                                    drawArc(
                                        color = gotColor,
                                        startAngle = -90f + gaveSweep,
                                        sweepAngle = gotSweep,
                                        useCenter = true
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PieLegendItem(
                                color = gaveColor,
                                title = "Udhar Diya ($gavePct%)",
                                amount = CurrencyUtils.formatRupees(snapshot.totalGave)
                            )
                            PieLegendItem(
                                color = gotColor,
                                title = "Jama / Liya ($gotPct%)",
                                amount = CurrencyUtils.formatRupees(snapshot.totalGot)
                            )
                        }
                    }
                }
            }
        }

        // Grouped Bar Chart
        item(key = "bar_chart") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "${uiState.analyticsRange.label} Activity",
                        style = MaterialTheme.typography.titleLarge
                    )
                    GroupedBarChart(bars = snapshot.periodBars)
                }
            }
        }

        // Top Parties Breakdown
        item(key = "top_parties") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Top Parties (${uiState.analyticsRange.label})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (snapshot.topParties.isEmpty()) {
                        Text(
                            text = "No transactions recorded in this period yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        snapshot.topParties.forEach { stat ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stat.partyName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Volume: ${CurrencyUtils.formatRupees(stat.totalVolume)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        stat.netBalance > 0.01 -> MaterialTheme.colorScheme.secondaryContainer
                                        stat.netBalance < -0.01 -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    val label = when {
                                        stat.netBalance > 0.01 -> "${CurrencyUtils.formatRupees(stat.netBalance)} Lena"
                                        stat.netBalance < -0.01 -> "${CurrencyUtils.formatRupees(abs(stat.netBalance))} Dena"
                                        else -> "Settled"
                                    }
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            stat.netBalance > 0.01 -> MaterialTheme.colorScheme.secondary
                                            stat.netBalance < -0.01 -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
private fun AnalyticsKpiCard(
    label: String,
    value: String,
    containerColor: androidx.compose.ui.graphics.Color,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PieLegendItem(
    color: androidx.compose.ui.graphics.Color,
    title: String,
    amount: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(color)
        )
        Column {
            Text(text = title, style = MaterialTheme.typography.labelLarge)
            Text(text = amount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun GroupedBarChart(bars: List<LedgerPeriodBar>) {
    val gaveColor = MaterialTheme.colorScheme.primary
    val gotColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val maxVal = bars.maxOfOrNull { maxOf(it.gaveAmount, it.gotAmount) }?.coerceAtLeast(1.0) ?: 1.0

    if (bars.isEmpty()) {
        Text("No bar data available", style = MaterialTheme.typography.bodyMedium)
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        ) {
            val groupCount = bars.size.coerceAtLeast(1)
            val groupWidth = size.width / groupCount
            val barWidth = (groupWidth * 0.28f).coerceIn(8f, 34f)
            val gap = (barWidth * 0.25f).coerceAtLeast(4f)
            val chartHeight = size.height - 8f

            bars.forEachIndexed { idx, item ->
                val centerX = (idx * groupWidth) + (groupWidth / 2f)
                val gaveHeight = ((item.gaveAmount / maxVal) * chartHeight).toFloat().coerceAtLeast(4f)
                val gotHeight = ((item.gotAmount / maxVal) * chartHeight).toFloat().coerceAtLeast(4f)

                // Background track
                drawRoundRect(
                    color = trackColor.copy(alpha = 0.35f),
                    topLeft = Offset(centerX - barWidth - gap / 2f, 0f),
                    size = Size(barWidth * 2 + gap, chartHeight),
                    cornerRadius = CornerRadius(10f, 10f)
                )

                // Gave bar
                drawRoundRect(
                    color = gaveColor,
                    topLeft = Offset(centerX - barWidth - gap / 2f, chartHeight - gaveHeight),
                    size = Size(barWidth, if (item.gaveAmount > 0) gaveHeight else 4f),
                    cornerRadius = CornerRadius(8f, 8f)
                )

                // Got bar
                drawRoundRect(
                    color = gotColor,
                    topLeft = Offset(centerX + gap / 2f, chartHeight - gotHeight),
                    size = Size(barWidth, if (item.gotAmount > 0) gotHeight else 4f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            bars.forEach { bar ->
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = bar.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

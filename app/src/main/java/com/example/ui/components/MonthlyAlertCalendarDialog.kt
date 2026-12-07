package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.LedgerReminderEntity
import com.example.data.TimeBlockEntity
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.parseHexColor
import com.example.util.CurrencyUtils
import com.example.util.DateTimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class CalendarDayCell(
    val dateKey: String,
    val dayNumber: Int,
    val alertCount: Int,
    val totalBlocksCount: Int
)

@Composable
fun MonthlyAlertCalendarDialog(
    initialDateKey: String,
    todayDateKey: String,
    use24HourFormat: Boolean,
    blocksForDateProvider: (String) -> List<TimeBlockEntity>,
    ledgerReminders: List<LedgerReminderEntity>,
    onDismiss: () -> Unit,
    onJumpToDate: (String) -> Unit,
    onOpenBlockOnDate: (String, TimeBlockEntity) -> Unit,
    onOpenLedgerReminders: () -> Unit
) {
    val initialCal = remember(initialDateKey) { DateTimeUtils.dateKeyToCalendar(initialDateKey) }
    var displayYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var displayMonthZeroBased by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var focusedDateKey by remember { mutableStateOf(initialDateKey) }

    val monthTitle = remember(displayYear, displayMonthZeroBased) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    val remindersByDate = remember(ledgerReminders) {
        ledgerReminders.filter { !it.isCompleted }.groupBy { it.dateKey }
    }

    val (leadingEmptyCells, dayCells) = remember(displayYear, displayMonthZeroBased, ledgerReminders) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
        }
        val firstDateKey = DateTimeUtils.calendarToDateKey(cal)
        val leading = (DateTimeUtils.dayOfWeekIso(firstDateKey) - 1).coerceIn(0, 6)
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val cells = (1..daysInMonth).map { day ->
            cal.set(Calendar.DAY_OF_MONTH, day)
            val dk = DateTimeUtils.calendarToDateKey(cal)
            val blocks = blocksForDateProvider(dk)
            val routineAlerts = blocks.count { it.reminderEnabled }
            val paymentAlerts = remindersByDate[dk]?.size ?: 0
            CalendarDayCell(
                dateKey = dk,
                dayNumber = day,
                alertCount = routineAlerts + paymentAlerts,
                totalBlocksCount = blocks.size
            )
        }
        leading to cells
    }

    val focusedBlocks = remember(focusedDateKey) { blocksForDateProvider(focusedDateKey) }
    val focusedPaymentReminders = remindersByDate[focusedDateKey].orEmpty()
    val focusedAlertTotal = focusedBlocks.count { it.reminderEnabled } + focusedPaymentReminders.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 18.dp)
                .testTag("monthly_alert_calendar_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ALERT CALENDAR",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = monthTitle,
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                val tCal = DateTimeUtils.dateKeyToCalendar(todayDateKey)
                                displayYear = tCal.get(Calendar.YEAR)
                                displayMonthZeroBased = tCal.get(Calendar.MONTH)
                                focusedDateKey = todayDateKey
                            }
                        ) {
                            Text("Today")
                        }
                        IconButton(onClick = {
                            if (displayMonthZeroBased == 0) {
                                displayMonthZeroBased = 11
                                displayYear -= 1
                            } else {
                                displayMonthZeroBased -= 1
                            }
                        }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month")
                        }
                        IconButton(onClick = {
                            if (displayMonthZeroBased == 11) {
                                displayMonthZeroBased = 0
                                displayYear += 1
                            } else {
                                displayMonthZeroBased += 1
                            }
                        }) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next month")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close calendar")
                        }
                    }
                }

                // Weekday Labels
                Row(modifier = Modifier.fillMaxWidth()) {
                    (1..7).forEach { iso ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = DateTimeUtils.weekdayLabelShort(iso).take(3),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Month Grid
                val totalGridSlots = leadingEmptyCells + dayCells.size
                val rowCount = (totalGridSlots + 6) / 7
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0 until rowCount) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (c in 0 until 7) {
                                val slotIdx = r * 7 + c
                                val cellIdx = slotIdx - leadingEmptyCells
                                if (cellIdx !in dayCells.indices) {
                                    Spacer(modifier = Modifier.weight(1f).height(48.dp))
                                } else {
                                    val cell = dayCells[cellIdx]
                                    val isSelected = cell.dateKey == focusedDateKey
                                    val isToday = cell.dateKey == todayDateKey
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                when {
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                                }
                                            )
                                            .border(
                                                width = if (isToday && !isSelected) 1.5.dp else 0.dp,
                                                color = if (isToday && !isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .clickable { focusedDateKey = cell.dateKey },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "${cell.dayNumber}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (cell.alertCount > 0) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.secondary
                                                ) {
                                                    Text(
                                                        text = "${cell.alertCount}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.onSecondary,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            } else if (cell.totalBlocksCount > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                            else MaterialTheme.colorScheme.outline
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Focused Date Summary & Direct Jump List
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = DateTimeUtils.formatDateHeader(focusedDateKey),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "$focusedAlertTotal alert(s) · ${focusedBlocks.size} routine block(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            onJumpToDate(focusedDateKey)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("calendar_open_day_button")
                    ) {
                        Text("Open Day")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 210.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (focusedBlocks.isEmpty() && focusedPaymentReminders.isEmpty()) {
                        item(key = "empty_day") {
                            Text(
                                text = "No alerts or routine blocks on this date.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }

                    items(focusedBlocks, key = { "blk_${it.id}" }) { block ->
                        Surface(
                            onClick = {
                                onOpenBlockOnDate(focusedDateKey, block)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(block.colorHex))
                                )
                                Text(text = block.emoji, fontSize = 18.sp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = block.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${DateTimeUtils.formatMinutesOfDay(block.startMinutes, use24HourFormat)} – ${DateTimeUtils.formatMinutesOfDay(block.endMinutes, use24HourFormat)}",
                                        style = MonoTimeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (block.reminderEnabled) {
                                    Icon(
                                        Icons.Default.NotificationsActive,
                                        contentDescription = "Alert active",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    if (block.alertVoice) {
                                        Icon(
                                            Icons.Default.RecordVoiceOver,
                                            contentDescription = "Voice active",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(focusedPaymentReminders, key = { "rem_${it.id}" }) { rem ->
                        Surface(
                            onClick = {
                                onOpenLedgerReminders()
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(text = "💰", fontSize = 18.sp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rem.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(DateTimeUtils.formatMinutesOfDay(rem.timeMinutes, use24HourFormat))
                                            if (rem.amount > 0.01) append(" · ${CurrencyUtils.formatRupees(rem.amount)}")
                                            if (rem.partyName.isNotBlank()) append(" · ${rem.partyName}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = "Payment reminder",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

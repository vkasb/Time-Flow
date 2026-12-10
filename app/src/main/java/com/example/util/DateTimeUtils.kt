package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Pure API 24-safe date & time utilities (no java.time API 26 dependency).
 * Canonical DateKey format: "YYYY-MM-DD"
 * ISO Day of Week: 1 = Mon, 2 = Tue, ..., 7 = Sun
 */
object DateTimeUtils {

    fun todayDateKey(): String {
        val cal = Calendar.getInstance()
        return calendarToDateKey(cal)
    }

    fun calendarToDateKey(cal: Calendar): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun dateKeyToCalendar(dateKey: String): Calendar {
        val parts = dateKey.split("-")
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (parts.size == 3) {
            val y = parts[0].toIntOrNull() ?: cal.get(Calendar.YEAR)
            val m = (parts[1].toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)) - 1
            val d = parts[2].toIntOrNull() ?: cal.get(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.YEAR, y)
            cal.set(Calendar.MONTH, m)
            cal.set(Calendar.DAY_OF_MONTH, d)
        }
        return cal
    }

    fun addDays(dateKey: String, deltaDays: Int): String {
        val cal = dateKeyToCalendar(dateKey)
        cal.add(Calendar.DAY_OF_YEAR, deltaDays)
        return calendarToDateKey(cal)
    }

    /** Returns ISO weekday: 1 = Monday .. 7 = Sunday */
    fun dayOfWeekIso(dateKey: String): Int {
        val cal = dateKeyToCalendar(dateKey)
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun weekdayLabelShort(isoDay: Int): String = when (isoDay) {
        1 -> "Mon"
        2 -> "Tue"
        3 -> "Wed"
        4 -> "Thu"
        5 -> "Fri"
        6 -> "Sat"
        7 -> "Sun"
        else -> ""
    }

    fun weekdayInitial(isoDay: Int): String = when (isoDay) {
        1 -> "M"
        2 -> "T"
        3 -> "W"
        4 -> "T"
        5 -> "F"
        6 -> "S"
        7 -> "S"
        else -> ""
    }

    /** Whole calendar days between startDateKey and endDateKey (end - start). */
    fun daysBetween(startDateKey: String, endDateKey: String): Int {
        val start = dateKeyToCalendar(startDateKey)
        val end = dateKeyToCalendar(endDateKey)
        val diffMillis = end.timeInMillis - start.timeInMillis
        return Math.round(diffMillis / 86_400_000.0).toInt()
    }

    fun formatDateHeader(dateKey: String): String {
        val cal = dateKeyToCalendar(dateKey)
        val fmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        return fmt.format(cal.time)
    }

    fun formatShortDateWithYear(dateKey: String): String {
        val cal = dateKeyToCalendar(dateKey)
        val fmt = SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault())
        return fmt.format(cal.time)
    }

    fun formatFriendlyDayTitle(dateKey: String, todayKey: String): String {
        return when (daysBetween(todayKey, dateKey)) {
            0 -> "Today"
            1 -> "Tomorrow"
            -1 -> "Yesterday"
            else -> formatDateHeader(dateKey)
        }
    }

    fun formatFullDate(dateKey: String): String {
        val cal = dateKeyToCalendar(dateKey)
        val fmt = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
        return fmt.format(cal.time)
    }

    fun formatShortWeekday(dateKey: String): String {
        val cal = dateKeyToCalendar(dateKey)
        val fmt = SimpleDateFormat("EEE", Locale.getDefault())
        return fmt.format(cal.time)
    }

    fun formatDayNumber(dateKey: String): String {
        val cal = dateKeyToCalendar(dateKey)
        return cal.get(Calendar.DAY_OF_MONTH).toString()
    }

    fun currentMinutesOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun currentSecondOfMinute(): Int {
        return Calendar.getInstance().get(Calendar.SECOND)
    }

    fun currentSecondsOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 3600 +
            cal.get(Calendar.MINUTE) * 60 +
            cal.get(Calendar.SECOND)
    }

    fun formatMinutesOfDay(totalMinutes: Int, use24h: Boolean = false): String {
        val clamped = totalMinutes.coerceIn(0, 1440)
        val normalized = if (clamped == 1440) 0 else clamped
        val h24 = normalized / 60
        val m = normalized % 60
        return if (use24h) {
            if (clamped == 1440) "24:00"
            else String.format(Locale.US, "%02d:%02d", h24, m)
        } else {
            val amPm = if (h24 < 12) "AM" else "PM"
            val h12 = when {
                h24 == 0 -> 12
                h24 > 12 -> h24 - 12
                else -> h24
            }
            String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
        }
    }

    fun formatDuration(minutes: Int): String {
        val safe = abs(minutes)
        val h = safe / 60
        val m = safe % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun formatCountdown(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return if (h > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun last7DateKeys(endDateKey: String = todayDateKey()): List<String> {
        return (-6..0).map { offset -> addDays(endDateKey, offset) }
    }

    fun dateKeysInLastDays(endDateKey: String = todayDateKey(), daysCount: Int): List<String> {
        val count = daysCount.coerceAtLeast(1)
        return (-(count - 1)..0).map { offset -> addDays(endDateKey, offset) }
    }

    data class MonthDateRange(
        val shortLabel: String,
        val fullLabel: String,
        val dateKeys: List<String>,
        val isCurrentMonth: Boolean
    )

    fun monthRangesEndingAt(endDateKey: String = todayDateKey(), monthCount: Int): List<MonthDateRange> {
        val count = monthCount.coerceAtLeast(1)
        val endCal = dateKeyToCalendar(endDateKey)
        val endYear = endCal.get(Calendar.YEAR)
        val endMonth = endCal.get(Calendar.MONTH)
        val endDayOfMonth = endCal.get(Calendar.DAY_OF_MONTH)
        val monthShortFmt = SimpleDateFormat("MMM", Locale.getDefault())
        val monthFullFmt = SimpleDateFormat("MMM yyyy", Locale.getDefault())

        return (-(count - 1)..0).map { offset ->
            val monthCal = dateKeyToCalendar(endDateKey).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, offset)
            }
            val year = monthCal.get(Calendar.YEAR)
            val month = monthCal.get(Calendar.MONTH)
            val isTargetEndMonth = (year == endYear && month == endMonth)
            val maxDay = if (isTargetEndMonth) {
                endDayOfMonth.coerceAtMost(monthCal.getActualMaximum(Calendar.DAY_OF_MONTH))
            } else {
                monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
            }
            val keys = (1..maxDay).map { day ->
                String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
            }
            MonthDateRange(
                shortLabel = monthShortFmt.format(monthCal.time),
                fullLabel = monthFullFmt.format(monthCal.time),
                dateKeys = keys,
                isCurrentMonth = isTargetEndMonth
            )
        }
    }

    fun formatMonthDayShort(dateKey: String): String {
        val cal = dateKeyToCalendar(dateKey)
        val fmt = SimpleDateFormat("d MMM", Locale.getDefault())
        return fmt.format(cal.time)
    }

    fun formatMonthYear(dateKey: String): String {
        val cal = dateKeyToCalendar(dateKey)
        val fmt = SimpleDateFormat("MMM yyyy", Locale.getDefault())
        return fmt.format(cal.time)
    }

    fun dateStripKeys(centerDateKey: String): List<String> {
        return (-3..3).map { offset -> addDays(centerDateKey, offset) }
    }
}

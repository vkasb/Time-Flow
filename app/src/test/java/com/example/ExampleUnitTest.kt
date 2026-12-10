package com.example

import com.example.util.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun midnight_bounds_format_as_12_am() {
        assertEquals("12:00 AM", DateTimeUtils.formatMinutesOfDay(0, use24h = false))
        assertEquals("12:00 AM", DateTimeUtils.formatMinutesOfDay(1440, use24h = false))
        assertEquals("00:00", DateTimeUtils.formatMinutesOfDay(0, use24h = true))
        assertEquals("24:00", DateTimeUtils.formatMinutesOfDay(1440, use24h = true))
    }

    @Test
    fun date_keys_last_30_days_returns_exact_ordered_window() {
        val keys = DateTimeUtils.dateKeysInLastDays("2026-12-09", 30)
        assertEquals(30, keys.size)
        assertEquals("2026-11-10", keys.first())
        assertEquals("2026-12-09", keys.last())
    }

    @Test
    fun month_ranges_for_half_year_and_year_are_ordered_and_bounded() {
        val halfYear = DateTimeUtils.monthRangesEndingAt("2026-12-09", 6)
        assertEquals(6, halfYear.size)
        assertEquals("2026-07-01", halfYear.first().dateKeys.first())
        assertEquals("2026-12-09", halfYear.last().dateKeys.last())
        assertTrue(halfYear.last().isCurrentMonth)

        val fullYear = DateTimeUtils.monthRangesEndingAt("2026-12-09", 12)
        assertEquals(12, fullYear.size)
        assertEquals("2026-01-01", fullYear.first().dateKeys.first())
        assertEquals("2026-12-09", fullYear.last().dateKeys.last())
    }
}

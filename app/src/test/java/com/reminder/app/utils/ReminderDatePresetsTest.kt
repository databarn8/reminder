package com.reminder.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ReminderDatePresetsTest {

    private val today: LocalDate = LocalDate.of(2026, 12, 11) // Friday

    @Test
    fun `preset offsets from a fixed today`() {
        assertEquals(LocalDate.of(2026, 12, 18), DatePreset.ONE_WEEK.dateFrom(today))
        assertEquals(LocalDate.of(2026, 12, 25), DatePreset.TWO_WEEKS.dateFrom(today))
        assertEquals(LocalDate.of(2027, 1, 11), DatePreset.ONE_MONTH.dateFrom(today))
        assertEquals(LocalDate.of(2027, 2, 11), DatePreset.TWO_MONTHS.dateFrom(today))
        assertEquals(LocalDate.of(2027, 3, 11), DatePreset.THREE_MONTHS.dateFrom(today))
        assertEquals(LocalDate.of(2027, 6, 11), DatePreset.SIX_MONTHS.dateFrom(today))
        assertEquals(LocalDate.of(2027, 12, 11), DatePreset.ONE_YEAR.dateFrom(today))
    }

    @Test
    fun `week presets are exact day counts`() {
        assertEquals(today.plusDays(7), DatePreset.ONE_WEEK.dateFrom(today))
        assertEquals(today.plusDays(14), DatePreset.TWO_WEEKS.dateFrom(today))
    }

    @Test
    fun `month preset clamps at month end`() {
        assertEquals(
            LocalDate.of(2026, 2, 28),
            DatePreset.ONE_MONTH.dateFrom(LocalDate.of(2026, 1, 31))
        )
        assertEquals(
            LocalDate.of(2026, 4, 30),
            DatePreset.ONE_MONTH.dateFrom(LocalDate.of(2026, 3, 31))
        )
    }

    @Test
    fun `year preset clamps leap day`() {
        assertEquals(
            LocalDate.of(2029, 2, 28),
            DatePreset.ONE_YEAR.dateFrom(LocalDate.of(2028, 2, 29))
        )
    }

    @Test
    fun `one year plus nine days reaches 2027-12-20`() {
        val oneYear = DatePreset.ONE_YEAR.dateFrom(today)
        val adjusted = ReminderDateUtils.shiftDays(oneYear, 9)
        assertEquals(LocalDate.of(2027, 12, 20), adjusted)
        assertEquals("Mon, Dec 20, 2027", ReminderDateUtils.longDate(adjusted))
        assertEquals("in 374 days", ReminderDateUtils.relativeLabel(adjusted, today))
    }

    @Test
    fun `day label is unambiguous beyond tomorrow`() {
        assertEquals("Today", ReminderDateUtils.dayLabel(today, today))
        assertEquals("Tomorrow", ReminderDateUtils.dayLabel(today.plusDays(1), today))
        assertEquals("Fri, Dec 18, 2026", ReminderDateUtils.dayLabel(today.plusDays(7), today))
        assertEquals("Mon, Dec 20, 2027", ReminderDateUtils.dayLabel(today.plusDays(374), today))
    }

    @Test
    fun `matching preset highlights only the exact date`() {
        assertEquals(DatePreset.ONE_WEEK, ReminderDateUtils.matchingPreset(today.plusDays(7), today))
        assertEquals(DatePreset.ONE_YEAR, ReminderDateUtils.matchingPreset(today.plusYears(1), today))
        assertNull(ReminderDateUtils.matchingPreset(today.plusDays(3), today))
    }

    @Test
    fun `time format matches app convention`() {
        assertEquals("12:00 PM", ReminderDateUtils.time(LocalTime.NOON))
        assertEquals("9:05 AM", ReminderDateUtils.time(LocalTime.of(9, 5)))
        assertEquals("11:59 PM", ReminderDateUtils.time(LocalTime.of(23, 59)))
    }

    @Test
    fun `lead up gives one alert per day before the due date`() {
        val due = java.time.LocalDateTime.of(2027, 12, 20, 9, 0)
        val now = java.time.LocalDateTime.of(2026, 12, 12, 10, 0)
        val times = ReminderDateUtils.leadUpTimes(due, 7, now)

        assertEquals(7, times.size)
        assertEquals(7 to java.time.LocalDateTime.of(2027, 12, 13, 9, 0), times.first())
        assertEquals(1 to java.time.LocalDateTime.of(2027, 12, 19, 9, 0), times.last())
    }

    @Test
    fun `lead up skips times that are already past`() {
        val due = java.time.LocalDateTime.of(2026, 12, 14, 9, 0)
        val now = java.time.LocalDateTime.of(2026, 12, 12, 10, 0)
        val times = ReminderDateUtils.leadUpTimes(due, 3, now)

        assertEquals(1, times.size)
        assertEquals(1 to java.time.LocalDateTime.of(2026, 12, 13, 9, 0), times.first())
    }

    @Test
    fun `lead up is capped`() {
        val due = java.time.LocalDateTime.of(2028, 12, 31, 9, 0)
        val now = java.time.LocalDateTime.of(2026, 12, 12, 0, 0)
        assertEquals(
            ReminderDateUtils.MAX_LEAD_UP_DAYS,
            ReminderDateUtils.leadUpTimes(due, 100, now).size
        )
    }

    @Test
    fun `zero lead up means off`() {
        val due = java.time.LocalDateTime.of(2027, 12, 20, 9, 0)
        val now = java.time.LocalDateTime.of(2026, 12, 12, 0, 0)
        assertEquals(0, ReminderDateUtils.leadUpTimes(due, 0, now).size)
        assertEquals(0, ReminderDateUtils.leadUpTimes(due, -5, now).size)
    }

    @Test
    fun `repeat alert times follow the interval`() {
        val first = 1_800_000_000_000L
        val times = ReminderDateUtils.repeatAlertTimes(first, 5, 3, first - 1)
        assertEquals(
            listOf(1 to first + 5 * 60_000L, 2 to first + 10 * 60_000L),
            times
        )
    }

    @Test
    fun `single alert has no repeats`() {
        val first = 1_800_000_000_000L
        assertEquals(0, ReminderDateUtils.repeatAlertTimes(first, 5, 1, 0).size)
        assertEquals(0, ReminderDateUtils.repeatAlertTimes(first, 0, 5, 0).size)
    }

    @Test
    fun `repeat alerts in the past are skipped`() {
        val first = 1_800_000_000_000L
        val times = ReminderDateUtils.repeatAlertTimes(first, 5, 5, first + 7 * 60_000L)
        assertEquals(
            listOf(
                2 to first + 10 * 60_000L,
                3 to first + 15 * 60_000L,
                4 to first + 20 * 60_000L
            ),
            times
        )
    }

    @Test
    fun `repeat count is capped`() {
        val first = 1_800_000_000_000L
        assertEquals(
            ReminderDateUtils.MAX_ALERT_REPEATS - 1,
            ReminderDateUtils.repeatAlertTimes(first, 5, 999, 0).size
        )
    }

    @Test
    fun `next repeat keeps the interval`() {
        val scheduled = 1_800_000_000_000L
        assertEquals(
            scheduled + 60_000L,
            ReminderDateUtils.nextRepeatTime(scheduled, 1, scheduled + 500L)
        )
    }

    @Test
    fun `late repeat delivery restarts from now`() {
        val scheduled = 1_800_000_000_000L
        val now = scheduled + 7 * 60_000L
        assertEquals(
            now + 5 * 60_000L,
            ReminderDateUtils.nextRepeatTime(scheduled, 5, now)
        )
    }

    @Test
    fun `next repeat with no interval is null`() {
        assertEquals(null, ReminderDateUtils.nextRepeatTime(1_800_000_000_000L, 0, 0))
    }
}

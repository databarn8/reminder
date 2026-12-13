package com.reminder.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Reference clock: Sunday, 2026-12-13 at 10:00, so every expected date/time is
 * fixed and independent of when the suite runs.
 */
class VoiceDateTimeParserTest {

    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 13, 10, 0)
    private val today: LocalDate = now.toLocalDate()

    private fun parse(text: String) = VoiceDateTimeParser.parse(text, now)

    // ------------------------------------------------------------ the basics --

    @Test
    fun `spoken day and am pm time`() {
        val s = parse("remind me to call mom tomorrow at 3pm")
        assertEquals(LocalDate.of(2026, 12, 14), s.date)
        assertEquals(LocalTime.of(15, 0), s.time)
        assertFalse(s.timeInferred)
        assertEquals("tomorrow", s.dateSource)
    }

    @Test
    fun `same sentence typed with a space before pm`() {
        val s = parse("call mom tomorrow at 3 pm")
        assertEquals(LocalDate.of(2026, 12, 14), s.date)
        assertEquals(LocalTime.of(15, 0), s.time)
    }

    @Test
    fun `explicit hour and minute`() {
        val s = parse("call mom tomorrow at 9:30am")
        assertEquals(LocalTime.of(9, 30), s.time)
        assertFalse(s.timeInferred)
    }

    @Test
    fun `twenty four hour clock is not a guess`() {
        val s = parse("call mom tomorrow at 15:30")
        assertEquals(LocalTime.of(15, 30), s.time)
        assertFalse(s.timeInferred)
    }

    // ---------------------------------------------------------- bare hours ----

    @Test
    fun `bare afternoon hour is read as pm and flagged`() {
        val s = parse("call mom tomorrow at 3")
        assertEquals(LocalTime.of(15, 0), s.time)
        assertTrue(s.timeInferred)
    }

    @Test
    fun `bare colon time without am pm is flagged`() {
        val s = parse("call mom tomorrow at 3:30")
        assertEquals(LocalTime.of(15, 30), s.time)
        assertTrue(s.timeInferred)
    }

    @Test
    fun `bare morning hour stays am`() {
        val s = parse("call mom tomorrow at 9")
        assertEquals(LocalTime.of(9, 0), s.time)
        assertTrue(s.timeInferred)
    }

    @Test
    fun `o clock is a bare hour too`() {
        val s = parse("pick up the parcel at 3 o'clock")
        assertEquals(LocalTime.of(15, 0), s.time)
        assertTrue(s.timeInferred)
    }

    @Test
    fun `o clock with pm is explicit`() {
        val s = parse("pick up the parcel at 3 o'clock pm")
        assertEquals(LocalTime.of(15, 0), s.time)
        assertFalse(s.timeInferred)
    }

    @Test
    fun `noon and midnight`() {
        assertEquals(LocalTime.NOON, parse("call mom at noon").time)
        assertEquals(LocalTime.MIDNIGHT, parse("call mom at midnight").time)
    }

    @Test
    fun `twelve am and pm`() {
        assertEquals(LocalTime.MIDNIGHT, parse("call mom at 12am").time)
        assertEquals(LocalTime.NOON, parse("call mom at 12pm").time)
    }

    // ------------------------------------------------------------- periods ----

    @Test
    fun `period words map to a clock time and are flagged`() {
        assertEquals(LocalTime.of(9, 0), parse("call mom tomorrow morning").time)
        assertEquals(LocalTime.of(14, 0), parse("call mom tomorrow afternoon").time)
        assertEquals(LocalTime.of(19, 0), parse("call mom tomorrow evening").time)
        assertEquals(LocalTime.of(21, 0), parse("call mom tomorrow night").time)
        assertTrue(parse("call mom tomorrow morning").timeInferred)
        assertEquals("morning", parse("call mom tomorrow morning").timeSource)
    }

    @Test
    fun `period word disambiguates a bare hour`() {
        assertEquals(LocalTime.of(19, 0), parse("call mom tomorrow evening at 7").time)
        assertEquals(LocalTime.of(15, 0), parse("call mom tomorrow at 3 in the afternoon").time)
        assertEquals(LocalTime.of(21, 0), parse("call mom tomorrow night at 9").time)
        assertEquals(LocalTime.of(2, 0), parse("call mom tomorrow night at 2").time)
        assertFalse(parse("call mom tomorrow evening at 7").timeInferred)
    }

    @Test
    fun `explicit am pm wins over a period word`() {
        val s = parse("call mom tomorrow morning at 7am")
        assertEquals(LocalTime.of(7, 0), s.time)
        assertFalse(s.timeInferred)
    }

    // ---------------------------------------------------------------- dates ---

    @Test
    fun `weekday means the next occurrence`() {
        val s = parse("call mom friday at 9:30am")
        assertEquals(LocalDate.of(2026, 12, 18), s.date)
        assertEquals(LocalTime.of(9, 30), s.time)
    }

    @Test
    fun `weekday that is today means today`() {
        assertEquals(today, parse("call mom sunday at 5pm").date)
    }

    @Test
    fun `next monday is the coming monday`() {
        assertEquals(LocalDate.of(2026, 12, 14), parse("call mom next monday at 9am").date)
    }

    @Test
    fun `next week month and year`() {
        assertEquals(today.plusWeeks(1), parse("call mom next week").date)
        assertEquals(today.plusMonths(1), parse("call mom next month").date)
        assertEquals(today.plusYears(1), parse("call mom next year").date)
        assertNull(parse("call mom next week").time)
    }

    @Test
    fun `in n days weeks months`() {
        assertEquals(LocalDate.of(2026, 12, 16), parse("call mom in 3 days at 9am").date)
        assertEquals(LocalDate.of(2026, 12, 27), parse("call mom in 2 weeks").date)
        assertEquals(LocalDate.of(2027, 1, 13), parse("call mom in 1 month").date)
        assertEquals(LocalTime.of(9, 0), parse("call mom in 3 days at 9am").time)
    }

    @Test
    fun `day after tomorrow`() {
        assertEquals(LocalDate.of(2026, 12, 15), parse("call mom the day after tomorrow").date)
    }

    @Test
    fun `month and day next occurrence`() {
        assertEquals(LocalDate.of(2026, 12, 20), parse("call mom on dec 20 at 10am").date)
        assertEquals(LocalDate.of(2026, 12, 20), parse("call mom on december 20").date)
        assertEquals(LocalDate.of(2026, 12, 20), parse("call mom on 20 december").date)
        assertEquals(LocalTime.of(10, 0), parse("call mom on dec 20 at 10am").time)
    }

    @Test
    fun `month and day already passed rolls to next year`() {
        assertEquals(LocalDate.of(2027, 12, 5), parse("call mom on dec 5").date)
    }

    @Test
    fun `explicit year and iso date`() {
        assertEquals(LocalDate.of(2027, 12, 20), parse("call mom on dec 20, 2027").date)
        assertEquals(LocalDate.of(2027, 1, 5), parse("call mom on 2027-01-05 at 8am").date)
        assertEquals(LocalTime.of(8, 0), parse("call mom on 2027-01-05 at 8am").time)
    }

    @Test
    fun `the nth of the month`() {
        assertEquals(LocalDate.of(2026, 12, 20), parse("call mom on the 20th at 10am").date)
        assertEquals(LocalDate.of(2027, 1, 5), parse("call mom on the 5th").date)
    }

    // -------------------------------------------------------------- negative --

    @Test
    fun `plain text produces no schedule`() {
        val s = parse("buy 3 apples and milk")
        assertNull(s.date)
        assertNull(s.time)
        assertFalse(s.timeInferred)
    }

    @Test
    fun `text after at without a number is not a time`() {
        assertNull(parse("pick up the parcel at the store").time)
    }

    @Test
    fun `impossible clock is rejected`() {
        assertNull(parse("meet at 25:00").time)
    }

    @Test
    fun `blank input produces no schedule`() {
        val s = parse("   ")
        assertNull(s.date)
        assertNull(s.time)
    }

    // ------------------------------------------------------------ the chips ---

    @Test
    fun `time chips resolve to a clock time`() {
        assertEquals(LocalTime.of(9, 0), VoiceDateTimeParser.timeForPeriod("Morning"))
        assertEquals(LocalTime.of(14, 0), VoiceDateTimeParser.timeForPeriod("Afternoon"))
        assertEquals(LocalTime.of(19, 0), VoiceDateTimeParser.timeForPeriod("Evening"))
        assertEquals(LocalTime.of(21, 0), VoiceDateTimeParser.timeForPeriod("Night"))
        assertNull(VoiceDateTimeParser.timeForPeriod("9:00 AM"))
    }
}

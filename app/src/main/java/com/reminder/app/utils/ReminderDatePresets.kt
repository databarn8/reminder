package com.reminder.app.utils

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Quick long-range date presets for the reminder editor.
 *
 * Months and years use calendar arithmetic (Jan 31 + 1 month = Feb 28/29),
 * while weeks are exact 7-day steps. Pure functions so they can be unit tested
 * without an Android device.
 */
enum class DatePreset(val label: String, val description: String) {
    ONE_WEEK("1W", "1 week"),
    TWO_WEEKS("2W", "2 weeks"),
    ONE_MONTH("1M", "1 month"),
    TWO_MONTHS("2M", "2 months"),
    THREE_MONTHS("3M", "3 months"),
    SIX_MONTHS("6M", "6 months"),
    ONE_YEAR("1Y", "1 year");

    fun dateFrom(today: LocalDate): LocalDate = when (this) {
        ONE_WEEK -> today.plusWeeks(1)
        TWO_WEEKS -> today.plusWeeks(2)
        ONE_MONTH -> today.plusMonths(1)
        TWO_MONTHS -> today.plusMonths(2)
        THREE_MONTHS -> today.plusMonths(3)
        SIX_MONTHS -> today.plusMonths(6)
        ONE_YEAR -> today.plusYears(1)
    }
}

object ReminderDateUtils {
    /** Upper bound so a single reminder cannot flood AlarmManager. */
    const val MAX_LEAD_UP_DAYS: Int = 60

    /** Maximum number of alert fires (first alert + repeats). */
    const val MAX_ALERT_REPEATS: Int = 20

    private val LONG_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")
    private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    /** Unambiguous date for long-range reminders, e.g. "Mon, Dec 20, 2027". */
    fun longDate(date: LocalDate): String = date.format(LONG_DATE)

    fun time(time: LocalTime): String = time.format(TIME_FORMAT)

    /** "Today", "Tomorrow", or the unambiguous long date. */
    fun dayLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> longDate(date)
    }

    /** "Today", "Tomorrow", "in N days" or "N days ago". */
    fun relativeLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String {
        val days = ChronoUnit.DAYS.between(today, date)
        return when {
            days == 0L -> "Today"
            days == 1L -> "Tomorrow"
            days > 0L -> "in $days days"
            else -> "${-days} days ago"
        }
    }

    /** A preset matches exactly when it produces the currently selected date. */
    fun matchingPreset(date: LocalDate, today: LocalDate = LocalDate.now()): DatePreset? =
        DatePreset.values().firstOrNull { it.dateFrom(today) == date }

    fun shiftDays(date: LocalDate, days: Long): LocalDate = date.plusDays(days)

    /**
     * Extra daily reminder times leading up to [due]: one per day for [days] days
     * before the due date down to 1 day before, skipping any already in the past.
     * Ordered earliest first; each pair is (daysBefore, triggerTime).
     */
    fun leadUpTimes(
        due: LocalDateTime,
        days: Int,
        now: LocalDateTime = LocalDateTime.now()
    ): List<Pair<Int, LocalDateTime>> {
        if (days <= 0) return emptyList()
        return (1..days.coerceAtMost(MAX_LEAD_UP_DAYS))
            .map { k -> k to due.minusDays(k.toLong()) }
            .filter { (_, time) -> time.isAfter(now) }
            .sortedBy { (_, time) -> time }
    }

    /**
     * Next alarm time for an endless repeat chain. If the intended next time is
     * already in the past (late delivery), fall back to now + interval.
     */
    fun nextRepeatTime(
        scheduledAtMs: Long,
        intervalMinutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Long? {
        if (intervalMinutes <= 0) return null
        val candidate = scheduledAtMs + intervalMinutes * 60_000L
        return if (candidate > nowMs) candidate else nowMs + intervalMinutes * 60_000L
    }

    /**
     * Repeat-alert trigger times after the first alert: every [intervalMinutes]
     * minutes, for [count] total alerts (including the first). Times already in
     * the past are skipped. Each pair is (alertIndex, triggerMs) where the first
     * alert is index 0.
     */
    fun repeatAlertTimes(
        firstTriggerMs: Long,
        intervalMinutes: Int,
        count: Int,
        nowMs: Long = System.currentTimeMillis()
    ): List<Pair<Int, Long>> {
        if (intervalMinutes <= 0 || count <= 1) return emptyList()
        val capped = count.coerceAtMost(MAX_ALERT_REPEATS)
        return (1 until capped)
            .map { i -> i to firstTriggerMs + i * intervalMinutes * 60_000L }
            .filter { (_, triggerMs) -> triggerMs > nowMs }
    }
}

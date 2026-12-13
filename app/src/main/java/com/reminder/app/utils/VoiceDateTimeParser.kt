package com.reminder.app.utils

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.util.Locale

/**
 * Result of reading a date and/or a clock time out of a reminder sentence.
 *
 * A null [date] means the sentence said nothing about the day (the editor keeps
 * its own default), and a null [time] means it said nothing about the clock.
 *
 * [timeInferred] is true when the clock time was assumed rather than spoken:
 * either a bare hour ("at 3" -> 3:00 PM) or a period word ("morning" -> 9:00 AM).
 * The editor shows a note in that case so the guess is never silent.
 */
data class VoiceSchedule(
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val dateSource: String? = null,
    val timeSource: String? = null,
    val timeInferred: Boolean = false
)

/**
 * Pure parser for spoken/typed reminder text ("call mom tomorrow at 3pm").
 *
 * Kept free of Android APIs and of the clock so it can be unit tested: every
 * entry point takes the reference [now].
 *
 * Date grammar: today, tonight, tomorrow, the day after tomorrow, weekday names
 * (next occurrence, today included), "next week/month/year", "in N days/weeks/
 * months/years", "the 20th", month + day ("Dec 20", "20 December"), and ISO
 * "2026-12-20". A month+day without a year picks the next occurrence.
 *
 * Time grammar: "9pm", "9:30 pm", "21:30", "9 o'clock", bare "at 9", noon,
 * midnight, and the period words morning (9:00), afternoon (14:00),
 * evening (19:00), night (21:00), tonight (20:00).
 *
 * Bare-hour policy: an hour without am/pm is read the way people speak it —
 * 1-6 -> PM, 7-11 -> AM, 12 -> noon. It is flagged [VoiceSchedule.timeInferred]
 * and the editor offers the number back, so "at 3" is never silently wrong.
 * An explicit am/pm always wins over a period word ("tomorrow morning at 7am"
 * is 7:00, not 9:00).
 */
object VoiceDateTimeParser {

    private val MONTHS: Map<String, Month> = buildMap {
        Month.values().forEach { month ->
            val name = month.name.lowercase(Locale.US)
            put(name, month)
            put(name.take(3), month)
        }
        put("sept", Month.SEPTEMBER)
    }

    // Full names only, plus the spellings speech recognition actually produces.
    // "sat"/"sun"/"mon" are left out on purpose: they are ordinary words too.
    private val WEEKDAYS: Map<String, DayOfWeek> = buildMap {
        DayOfWeek.values().forEach { day ->
            put(day.name.lowercase(Locale.US), day)
        }
        put("tues", DayOfWeek.TUESDAY)
        put("weds", DayOfWeek.WEDNESDAY)
        put("thur", DayOfWeek.THURSDAY)
        put("thurs", DayOfWeek.THURSDAY)
    }

    private const val MONTH_WORD =
        "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|" +
            "aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"

    private const val WEEKDAY_WORD =
        "monday|tuesday|wednesday|thursday|friday|saturday|sunday|" +
            "tues|weds|thur|thurs"

    private val ISO_DATE = Regex("""(?<!\d)(\d{4})-(\d{1,2})-(\d{1,2})(?!\d)""")
    private val MONTH_DAY = Regex(
        """(?<!\d)\b($MONTH_WORD)\.?\s+(\d{1,2})(?:st|nd|rd|th)?\b(?:,?\s*(\d{4}))?""",
        RegexOption.IGNORE_CASE
    )
    private val DAY_MONTH = Regex(
        """(?<!\d)\b(\d{1,2})(?:st|nd|rd|th)?\s+(?:of\s+)?($MONTH_WORD)\b(?:,?\s*(\d{4}))?""",
        RegexOption.IGNORE_CASE
    )
    private val THE_DAY = Regex(
        """\b(?:on\s+)?the\s+(\d{1,2})(?:st|nd|rd|th)\b""",
        RegexOption.IGNORE_CASE
    )
    private val IN_N = Regex(
        """\bin\s+(\d{1,2})\s+(day|week|month|year)s?\b""",
        RegexOption.IGNORE_CASE
    )
    private val WEEKDAY = Regex("""\b($WEEKDAY_WORD)\b""", RegexOption.IGNORE_CASE)

    private val CLOCK = Regex("""(?<!\d)(\d{1,2}):(\d{2})(?!\d)\s*(am|pm|a\.m\.|p\.m\.)?""", RegexOption.IGNORE_CASE)
    private val AMPM = Regex("""(?<![\d:])(\d{1,2})\s*(am|pm|a\.m\.|p\.m\.)\b""", RegexOption.IGNORE_CASE)
    private val OCLOCK = Regex("""(?<![\d:])(\d{1,2})\s*o'?\s?clock\s*(am|pm)?""", RegexOption.IGNORE_CASE)
    private val AT_HOUR = Regex("""\bat\s+(\d{1,2})(?!\s*(?::|\d|st|nd|rd|th|am|pm))""", RegexOption.IGNORE_CASE)

    /** Clock time that a period word stands for. */
    private val PERIODS = listOf(
        "morning" to LocalTime.of(9, 0),
        "afternoon" to LocalTime.of(14, 0),
        "evening" to LocalTime.of(19, 0),
        "night" to LocalTime.of(21, 0),
        "tonight" to LocalTime.of(20, 0)
    )

    fun parse(text: String, now: LocalDateTime = LocalDateTime.now()): VoiceSchedule {
        if (text.isBlank()) return VoiceSchedule()
        val lower = text.lowercase(Locale.US)
        val date = findDate(lower, now.toLocalDate())
        val time = findTime(lower)
        return VoiceSchedule(
            date = date?.first,
            time = time?.first,
            dateSource = date?.second,
            timeSource = time?.second,
            timeInferred = time?.third ?: false
        )
    }

    /** Convenience for a fixed clock time, e.g. the "Morning" chip. */
    fun timeForPeriod(word: String): LocalTime? =
        PERIODS.firstOrNull { it.first.equals(word.trim(), ignoreCase = true) }?.second

    // ---------------------------------------------------------------- date ---

    private fun findDate(text: String, today: LocalDate): Pair<LocalDate, String>? {
        ISO_DATE.find(text)?.let { m ->
            val (y, mo, d) = m.destructured
            runCatching { LocalDate.of(y.toInt(), mo.toInt(), d.toInt()) }.getOrNull()?.let {
                return it to m.value.trim()
            }
        }

        if (text.contains("day after tomorrow")) {
            return today.plusDays(2) to "day after tomorrow"
        }

        MONTH_DAY.find(text)?.let { m ->
            val month = MONTHS[m.groupValues[1].lowercase(Locale.US).removeSuffix(".")] ?: return@let
            val day = m.groupValues[2].toIntOrNull() ?: return@let
            if (day !in 1..month.maxLength()) return@let
            val year = m.groupValues[3].toIntOrNull()
            return resolveMonthDay(month, day, year, today) to m.value.trim()
        }

        DAY_MONTH.find(text)?.let { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return@let
            val month = MONTHS[m.groupValues[2].lowercase(Locale.US).removeSuffix(".")] ?: return@let
            if (day !in 1..month.maxLength()) return@let
            val year = m.groupValues[3].toIntOrNull()
            return resolveMonthDay(month, day, year, today) to m.value.trim()
        }

        THE_DAY.find(text)?.let { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return@let
            val thisMonth = runCatching { today.withDayOfMonth(day) }.getOrNull() ?: return@let
            val date = if (thisMonth.isBefore(today)) runCatching { thisMonth.plusMonths(1) }
                .getOrNull() ?: thisMonth else thisMonth
            return date to m.value.trim()
        }

        IN_N.find(text)?.let { m ->
            val n = m.groupValues[1].toLongOrNull() ?: return@let
            val amount = n.coerceAtMost(3650)
            val date = when (m.groupValues[2].lowercase(Locale.US)) {
                "day" -> today.plusDays(amount)
                "week" -> today.plusWeeks(amount)
                "month" -> today.plusMonths(amount)
                else -> today.plusYears(amount)
            }
            return date to m.value.trim()
        }

        if (Regex("""\btomorrow\b""").containsMatchIn(text)) return today.plusDays(1) to "tomorrow"
        if (Regex("""\btonight\b""").containsMatchIn(text)) return today to "tonight"
        if (Regex("""\btoday\b""").containsMatchIn(text)) return today to "today"

        WEEKDAY.find(text)?.let { m ->
            val target = WEEKDAYS[m.groupValues[1].lowercase(Locale.US)] ?: return@let
            var date = today
            while (date.dayOfWeek != target) date = date.plusDays(1)
            return date to m.value.trim()
        }

        if (Regex("""\bnext\s+week\b""").containsMatchIn(text)) return today.plusWeeks(1) to "next week"
        if (Regex("""\bnext\s+month\b""").containsMatchIn(text)) return today.plusMonths(1) to "next month"
        if (Regex("""\bnext\s+year\b""").containsMatchIn(text)) return today.plusYears(1) to "next year"

        return null
    }

    private fun resolveMonthDay(month: Month, day: Int, year: Int?, today: LocalDate): LocalDate {
        if (year != null) {
            return runCatching { LocalDate.of(year, month, day) }.getOrDefault(today)
        }
        val thisYear = runCatching { LocalDate.of(today.year, month, day) }.getOrNull()
            ?: return today
        return if (thisYear.isBefore(today)) {
            runCatching { LocalDate.of(today.year + 1, month, day) }.getOrElse { thisYear }
        } else thisYear
    }

    // ---------------------------------------------------------------- time ---

    private fun findTime(text: String): Triple<LocalTime, String, Boolean>? {
        if (Regex("""\bnoon\b|\bmidday\b""").containsMatchIn(text)) {
            return Triple(LocalTime.NOON, "noon", false)
        }
        if (Regex("""\bmidnight\b""").containsMatchIn(text)) {
            return Triple(LocalTime.MIDNIGHT, "midnight", false)
        }

        // A period word disambiguates a bare hour ("evening at 7" is 7 PM), so it
        // is looked up first and every no-am/pm branch below consults it.
        val period = findPeriod(text)

        CLOCK.find(text)?.let { m ->
            val hour = m.groupValues[1].toIntOrNull() ?: return@let
            val minute = m.groupValues[2].toIntOrNull() ?: return@let
            val ampm = m.groupValues[3].ifBlank { null }
            val parsed = if (ampm != null) {
                resolveHour(hour, minute, ampm) ?: return@let
            } else {
                resolveBareHour(hour, minute, period?.first) ?: return@let
            }
            return Triple(parsed, m.value.trim(), ampm == null && period == null && hour <= 12)
        }

        AMPM.find(text)?.let { m ->
            val hour = m.groupValues[1].toIntOrNull() ?: return@let
            val parsed = resolveHour(hour, 0, m.groupValues[2]) ?: return@let
            return Triple(parsed, m.value.trim(), false)
        }

        OCLOCK.find(text)?.let { m ->
            val hour = m.groupValues[1].toIntOrNull() ?: return@let
            val ampm = m.groupValues[2].ifBlank { null }
            val parsed = if (ampm != null) {
                resolveHour(hour, 0, ampm) ?: return@let
            } else {
                resolveBareHour(hour, 0, period?.first) ?: return@let
            }
            return Triple(parsed, m.value.trim(), ampm == null && period == null && hour <= 12)
        }

        AT_HOUR.find(text)?.let { m ->
            val hour = m.groupValues[1].toIntOrNull() ?: return@let
            val parsed = resolveBareHour(hour, 0, period?.first) ?: return@let
            return Triple(parsed, m.value.trim(), period == null)
        }

        period?.let { (word, time) ->
            return Triple(time, word, true)
        }

        return null
    }

    private fun findPeriod(text: String): Pair<String, LocalTime>? {
        var best: Pair<String, LocalTime>? = null
        var bestIndex = Int.MAX_VALUE
        PERIODS.forEach { (word, time) ->
            val index = Regex("""\b$word\b""").find(text)?.range?.first ?: -1
            if (index in 0 until bestIndex) {
                bestIndex = index
                best = word to time
            }
        }
        return best
    }

    /**
     * Turn the spoken hour into a wall-clock time. Returns null when the numbers
     * cannot be a time at all, so "buy 25 apples" is not read as 25:00.
     */
    private fun resolveHour(hour: Int, minute: Int, ampm: String): LocalTime? {
        if (minute !in 0..59) return null
        if (hour !in 1..12) return null
        val isPm = ampm.startsWith("p", ignoreCase = true)
        val h = when {
            isPm && hour == 12 -> 12
            isPm -> hour + 12
            hour == 12 -> 0
            else -> hour
        }
        return LocalTime.of(h, minute)
    }

    /**
     * A bare hour ("at 3", "15:30"). 24-hour numbers are taken literally; a
     * 12-hour number is read through the period word when there is one, else by
     * the spoken convention: 1-6 PM, 7-11 AM, 12 noon.
     */
    private fun resolveBareHour(hour: Int, minute: Int, period: String?): LocalTime? {
        if (minute !in 0..59) return null
        if (hour !in 0..23) return null
        if (hour > 12) return LocalTime.of(hour, minute)
        val h = when {
            period == "morning" -> if (hour == 12) 0 else hour
            period == "afternoon" || period == "evening" ->
                if (hour == 12) 12 else hour + 12
            period == "night" || period == "tonight" ->
                if (hour in 6..11) hour + 12 else hour
            hour in 1..6 -> hour + 12
            else -> hour
        }
        return LocalTime.of(h, minute)
    }
}

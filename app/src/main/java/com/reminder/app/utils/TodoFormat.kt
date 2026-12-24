package com.reminder.app.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Friendly label for a to-do deadline: Today 9:00 PM / Tomorrow 9:00 AM / Dec 25 9:00 AM. */
fun formatTodoDeadline(deadline: Long?): String {
    if (deadline == null) return ""
    val cal = Calendar.getInstance().apply { timeInMillis = deadline }
    val now = Calendar.getInstance()
    val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
    val sameYear = cal.get(Calendar.YEAR) == now.get(Calendar.YEAR)
    val sameDay = sameYear && cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    val isTomorrow = cal.get(Calendar.YEAR) == tomorrow.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == tomorrow.get(Calendar.DAY_OF_YEAR)
    val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    val dateFmt = SimpleDateFormat(if (sameYear) "MMM d" else "MMM d, yyyy", Locale.getDefault())
    val time = timeFmt.format(Date(deadline))
    return when {
        sameDay -> "Today $time"
        isTomorrow -> "Tomorrow $time"
        else -> "${dateFmt.format(Date(deadline))} $time"
    }
}

fun isTodoOverdue(deadline: Long?, done: Boolean): Boolean =
    !done && deadline != null && deadline < System.currentTimeMillis()

/** Stable date-only label for the original due day: Dec 24 / Dec 24, 2025. */
fun formatTodoDueDay(timestamp: Long?): String {
    if (timestamp == null) return ""
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val now = Calendar.getInstance()
    val sameYear = cal.get(Calendar.YEAR) == now.get(Calendar.YEAR)
    return SimpleDateFormat(if (sameYear) "MMM d" else "MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
}

/** Short date/time for recorded timestamps: Dec 24, 12:38 AM (year shown if different). */
fun formatTodoTimestamp(timestamp: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val now = Calendar.getInstance()
    val sameYear = cal.get(Calendar.YEAR) == now.get(Calendar.YEAR)
    val pattern = if (sameYear) "MMM d, h:mm a" else "MMM d, yyyy h:mm a"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestamp))
}

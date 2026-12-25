package com.reminder.app.utils

/** Turns the raw Yahoo Mail notification text into a clean reminder title/body. */
object EmailAlertReminderContent {
    const val CATEGORY_EMAIL_REMINDER = "Yahoo Mail"

    private val TECHNICAL_PART = Regex(
        """^(?:androidx\.|android\.app\.|NotificationCompat\$|.*NotificationCompat\$.*)""",
        RegexOption.IGNORE_CASE
    )
    private val NEW_MESSAGE_COUNT = Regex("""^\d+\s+new\s+messages?$""", RegexOption.IGNORE_CASE)

    fun buildReminderContent(rawNotificationText: String, targetSender: String): String {
        val target = targetSender.trim()
        val parts = rawNotificationText
            .replace('\u00A0', ' ')
            .split(" | ")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .filterNot { TECHNICAL_PART.matches(it) || NEW_MESSAGE_COUNT.matches(it) }

        val subjects = mutableListOf<String>()
        for ((index, part) in parts.withIndex()) {
            val at = part.indexOf(target, ignoreCase = true)
            if (at < 0) continue
            var rest = part.substring(at + target.length).trim()
            rest = rest.trimStart(':', '-', '–', '—', ' ', '\t').trim()
            if (rest.isEmpty()) {
                val next = parts.getOrNull(index + 1)?.trim().orEmpty()
                if (next.isNotEmpty() && !next.equals(target, ignoreCase = true)) rest = next
            }
            if (rest.isNotEmpty() && !rest.equals(target, ignoreCase = true)) {
                if (subjects.none { it.equals(rest, ignoreCase = true) }) subjects.add(rest)
            }
        }

        val fallback = parts
            .filterNot { it.equals(target, ignoreCase = true) }
            .filterNot { it.equals(EmailAlertMatcher.YAHOO_ACCOUNT, ignoreCase = true) }
            .filterNot { it.contains(target, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .joinToString(" | ")
            .take(300)

        val detail = when {
            subjects.isNotEmpty() -> subjects.joinToString("; ")
            fallback.isNotBlank() -> fallback
            else -> "New Yahoo Mail message"
        }
        val sender = if (target.isBlank()) "Yahoo Mail" else target
        return "New email from $sender\n$detail"
    }
}

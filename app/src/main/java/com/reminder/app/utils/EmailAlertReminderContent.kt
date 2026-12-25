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
        val aliases = targetSender.split(',', ';', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val target = aliases.firstOrNull() ?: targetSender.trim()
        val parts = rawNotificationText
            .replace('\u00A0', ' ')
            .split(" | ")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .filterNot { TECHNICAL_PART.matches(it) || NEW_MESSAGE_COUNT.matches(it) }

        val subjects = mutableListOf<String>()
        for ((index, part) in parts.withIndex()) {
            val matchedAlias = aliases.firstOrNull { alias ->
                part.indexOf(alias, ignoreCase = true) >= 0
            } ?: continue
            val at = part.indexOf(matchedAlias, ignoreCase = true)
            var rest = part.substring(at + matchedAlias.length).trim()
            rest = rest.trimStart(':', '-', '–', '—', ' ', '\t').trim()
            if (rest.isEmpty()) {
                val next = parts.getOrNull(index + 1)?.trim().orEmpty()
                if (next.isNotEmpty() && aliases.none { it.equals(next, ignoreCase = true) }) {
                    rest = next
                }
            }
            if (rest.isNotEmpty() && aliases.none { it.equals(rest, ignoreCase = true) }) {
                if (subjects.none { it.equals(rest, ignoreCase = true) }) subjects.add(rest)
            }
        }

        val fallback = parts
            .filterNot { part -> aliases.any { it.equals(part, ignoreCase = true) } }
            .filterNot { it.equals(EmailAlertMatcher.YAHOO_ACCOUNT, ignoreCase = true) }
            .filterNot { part -> aliases.any { part.contains(it, ignoreCase = true) } }
            .distinctBy { it.lowercase() }
            .joinToString(" | ")
            .take(300)

        val detail = when {
            subjects.isNotEmpty() -> subjects.joinToString("; ")
            fallback.isNotBlank() -> fallback
            else -> "Yahoo Mail message"
        }
        val subject = detail.removePrefix("Email:").trim()
        return "Email: $subject"
    }

    /** Normalizes both new "Email: subject" and older "New email from ...\\nsubject" rows. */
    fun displayEmailMessage(rawContent: String): String {
        val lines = rawContent
            .replace('\u00A0', ' ')
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val first = lines.firstOrNull() ?: return "Email:"
        if (first.startsWith("Email:", ignoreCase = true)) return first
        if (first.startsWith("New email from ", ignoreCase = true) && lines.size > 1) {
            return "Email: ${lines[1]}"
        }
        return "Email: $first"
    }
}

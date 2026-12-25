package com.reminder.app.utils

import java.util.Locale

/**
 * Pure matching rules for Yahoo Mail notification text. Kept free of Android
 * APIs so sender matching and duplicate signatures are unit-tested.
 */
object EmailAlertMatcher {
    const val YAHOO_PACKAGE = "com.yahoo.mobile.client.android.mail"
    const val YAHOO_ACCOUNT = "xu100@yahoo.com"
    const val DEFAULT_TARGET_SENDER = "ohis.test@gmail.com"

    /**
     * True when the notification text names any target entry (full email), or
     * an entry's local part/display name as a standalone token. Multiple aliases
     * can be comma/semicolon/newline separated — e.g. the email address plus the
     * Gmail display name Yahoo may show instead of the address.
     */
    fun matchesTarget(notificationText: String, targetSender: String): Boolean {
        val entries = targetSender.split(',', ';', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (entries.isEmpty()) return false
        return entries.any { matchesSingle(notificationText, it) }
    }

    private fun matchesSingle(notificationText: String, target: String): Boolean {
        val cleanTarget = target.trim().lowercase(Locale.US)
        if (cleanTarget.isEmpty()) return false
        val haystack = notificationText.lowercase(Locale.US)
        if (haystack.contains(cleanTarget)) return true

        if (cleanTarget.contains('@')) {
            val local = cleanTarget.substringBefore('@')
            if (local.length >= 3) {
                val pattern = Regex(
                    "(?<![a-z0-9._%+-])" + Regex.escape(local) + "(?![a-z0-9._%+-])"
                )
                if (pattern.containsMatchIn(haystack)) return true
            }
        }
        return false
    }

    /** Same notification key + text -> same signature; used to skip updates. */
    fun signature(notificationKey: String, notificationText: String): String =
        "$notificationKey|${notificationText.hashCode()}"
}

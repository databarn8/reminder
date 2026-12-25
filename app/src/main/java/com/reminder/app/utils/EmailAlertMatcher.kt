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
     * True when the notification text names [targetSender] (full email), or
     * its local part as a standalone token (Yahoo sometimes shows just the
     * contact name / local part when the address is not a saved contact).
     */
    fun matchesTarget(notificationText: String, targetSender: String): Boolean {
        val target = targetSender.trim().lowercase(Locale.US)
        if (target.isEmpty()) return false
        val haystack = notificationText.lowercase(Locale.US)
        if (haystack.contains(target)) return true

        if (target.contains('@')) {
            val local = target.substringBefore('@')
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

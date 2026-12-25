package com.reminder.app.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class EmailAlertReminderContentTest {

    @Test
    fun `extracts subject from yahoo inbox-style notification text`() {
        val raw = "1 new messages | xu100@yahoo.com | ohis.test@gmail.com : aistock: notification test 6 | androidx.core.app.NotificationCompat\$InboxStyle"
        val content = EmailAlertReminderContent.buildReminderContent(raw, "ohis.test@gmail.com")
        assertEquals(
            "New email from ohis.test@gmail.com\naistock: notification test 6",
            content
        )
    }

    @Test
    fun `deduplicates repeated sender lines and removes technical noise`() {
        val raw = "2 new messages | xu100@yahoo.com | ohis.test@gmail.com : aistock: test 5 | ohis.test@gmail.com : aistock: test 6 | androidx.core.app.NotificationCompat\$InboxStyle"
        val content = EmailAlertReminderContent.buildReminderContent(raw, "ohis.test@gmail.com")
        assertEquals(
            "New email from ohis.test@gmail.com\naistock: test 5; aistock: test 6",
            content
        )
    }

    @Test
    fun `works with a single sender and subject`() {
        val content = EmailAlertReminderContent.buildReminderContent(
            "ohis.test@gmail.com : Hello from Kiro",
            "ohis.test@gmail.com"
        )
        assertEquals("New email from ohis.test@gmail.com\nHello from Kiro", content)
    }

    @Test
    fun `display-name alias extracts the subject and uses primary email as sender`() {
        val content = EmailAlertReminderContent.buildReminderContent(
            "L Hockey : test from web | androidx.core.app.NotificationCompat\$InboxStyle",
            "ohis.test@gmail.com, L Hockey"
        )
        assertEquals("New email from ohis.test@gmail.com\ntest from web", content)
    }

    @Test
    fun `falls back to readable text when no sender subject pair exists`() {
        val content = EmailAlertReminderContent.buildReminderContent(
            "xu100@yahoo.com | Your package is arriving",
            "ohis.test@gmail.com"
        )
        assertEquals("New email from ohis.test@gmail.com\nYour package is arriving", content)
    }
}

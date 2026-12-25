package com.reminder.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailAlertMatcherTest {

    private val target = "ohis.test@gmail.com"

    @Test
    fun `full sender email matches case-insensitively inside notification text`() {
        assertTrue(
            EmailAlertMatcher.matchesTarget(
                "Yahoo Mail | OHIS.TEST@GMAIL.COM | Return code 1234",
                target
            )
        )
    }

    @Test
    fun `local part matches as a standalone token`() {
        assertTrue(
            EmailAlertMatcher.matchesTarget(
                "Yahoo Mail | ohis.test | New message",
                target
            )
        )
        assertTrue(
            EmailAlertMatcher.matchesTarget(
                "ohis.test sent you a message",
                target
            )
        )
    }

    @Test
    fun `similar names and other senders do not match`() {
        assertFalse(EmailAlertMatcher.matchesTarget("Yahoo Mail | other@gmail.com | Hi", target))
        assertFalse(EmailAlertMatcher.matchesTarget("Yahoo Mail | ohis.tester | Hi", target))
        assertFalse(EmailAlertMatcher.matchesTarget("Yahoo Mail | myohis.test | Hi", target))
        assertFalse(EmailAlertMatcher.matchesTarget("Yahoo Mail | ohis.test2 | Hi", target))
    }

    @Test
    fun `multiple aliases match either email or display name`() {
        val aliases = "ohis.test@gmail.com, L Hockey"
        assertTrue(EmailAlertMatcher.matchesTarget("L Hockey : test from web", aliases))
        assertTrue(EmailAlertMatcher.matchesTarget("ohis.test@gmail.com : aistock: test", aliases))
        assertFalse(EmailAlertMatcher.matchesTarget("Someone Else : test", aliases))
    }

    @Test
    fun `blank target never matches`() {
        assertFalse(EmailAlertMatcher.matchesTarget("ohis.test@gmail.com", ""))
        assertFalse(EmailAlertMatcher.matchesTarget("ohis.test@gmail.com", "   "))
    }

    @Test
    fun `signature is stable for same key and text and differs otherwise`() {
        val a = EmailAlertMatcher.signature("key-1", "ohis.test@gmail.com | Hi")
        val b = EmailAlertMatcher.signature("key-1", "ohis.test@gmail.com | Hi")
        val c = EmailAlertMatcher.signature("key-1", "ohis.test@gmail.com | Different")
        val d = EmailAlertMatcher.signature("key-2", "ohis.test@gmail.com | Hi")
        assertEquals(a, b)
        assertTrue(a != c)
        assertTrue(a != d)
    }
}

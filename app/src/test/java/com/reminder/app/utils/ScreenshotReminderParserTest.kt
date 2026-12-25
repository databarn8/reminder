package com.reminder.app.utils

import com.reminder.app.utils.ScreenshotReminderParser.BarcodeHit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ScreenshotReminderParserTest {

    private val now = LocalDateTime.of(2026, 12, 24, 11, 30)

    @Test
    fun `amazon return screenshot gets its code, category and return-by date`() {
        val parsed = ScreenshotReminderParser.parse(
            ocrText = """
                11:25
                Amazon
                Returns
                Return code: 1234 5678
                Whole Foods Market
                Return by Dec 26
                Show this code at the counter
            """.trimIndent(),
            barcodes = listOf(BarcodeHit("12345678", "QR_CODE")),
            now = now
        )

        assertTrue(parsed.isAmazonReturn)
        assertEquals(ScreenshotReminderParser.CATEGORY_AMAZON_RETURNS, parsed.category)
        assertEquals("Amazon return — 1234 5678", parsed.title)
        assertTrue(parsed.content.contains("QR/Barcode (QR_CODE): 12345678"))
        assertTrue(parsed.content.contains("Return code: 1234 5678"))
        assertTrue(parsed.content.contains("Screenshot text:"))
        assertEquals(LocalDateTime.of(2026, 12, 26, 9, 0), parsed.dueDateTime)
    }

    @Test
    fun `qr-only amazon return still lands in the Amazon Returns category`() {
        val parsed = ScreenshotReminderParser.parse(
            ocrText = "",
            barcodes = listOf(
                BarcodeHit("https://www.amazon.com/returns/abc?code=98765", "QR_CODE")
            ),
            now = now
        )

        assertTrue(parsed.isAmazonReturn)
        assertEquals("Amazon Returns", parsed.category)
        assertEquals("Amazon return", parsed.title)
        assertTrue(parsed.content.contains("https://www.amazon.com/returns/abc?code=98765"))
        assertEquals(now.plusMinutes(15), parsed.dueDateTime)
    }

    @Test
    fun `plain screenshot uses first useful line and reads its deadline`() {
        val parsed = ScreenshotReminderParser.parse(
            ocrText = """
                11:25
                Buy milk tomorrow at 5pm
                Bring coupons
            """.trimIndent(),
            now = now
        )

        assertFalse(parsed.isAmazonReturn)
        assertEquals("Photo OCR", parsed.category)
        assertEquals("Buy milk tomorrow at 5pm", parsed.title)
        assertEquals(LocalDateTime.of(2026, 12, 25, 17, 0), parsed.dueDateTime)
        assertTrue(parsed.content.contains("Bring coupons"))
    }

    @Test
    fun `return code on the line after the label is picked up`() {
        val parsed = ScreenshotReminderParser.parse(
            ocrText = """
                Whole Foods
                Return code
                A1B2C3
                Return by 2026-12-30 at 5:30 PM
            """.trimIndent(),
            now = now
        )

        assertTrue(parsed.isAmazonReturn)
        assertEquals("Amazon return — A1B2C3", parsed.title)
        assertEquals(LocalDateTime.of(2026, 12, 30, 17, 30), parsed.dueDateTime)
    }

    @Test
    fun `empty image still yields a usable fallback reminder`() {
        val parsed = ScreenshotReminderParser.parse(
            ocrText = "",
            barcodes = emptyList(),
            now = now
        )

        assertEquals("Shared screenshot", parsed.title)
        assertEquals("Photo OCR", parsed.category)
        assertEquals(now.plusMinutes(15), parsed.dueDateTime)
        assertTrue(parsed.content.contains("No readable text found"))
    }

    @Test
    fun `barcode values are deduplicated and blank ones ignored`() {
        val parsed = ScreenshotReminderParser.parse(
            ocrText = "Battery 42%",
            barcodes = listOf(
                BarcodeHit("  ", "QR_CODE"),
                BarcodeHit("1234567890", "QR_CODE"),
                BarcodeHit("1234567890", "QR_CODE")
            ),
            now = now
        )

        assertEquals(1, Regex("QR/Barcode \\(QR_CODE\\): 1234567890").findAll(parsed.content).count())
        assertEquals("Code: 1234567890", parsed.title)
    }
}

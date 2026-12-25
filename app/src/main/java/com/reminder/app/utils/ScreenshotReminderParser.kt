package com.reminder.app.utils

import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

/**
 * Turns text read from a shared screenshot/photo (OCR) plus any decoded
 * QR/barcode values into a ready-to-save reminder.
 *
 * Pure Kotlin so the title/code/category/deadline rules are unit-tested
 * without Android. Order matters: the image exists first, then the reminder
 * is created from it (the reverse of adding a photo after writing a reminder).
 */
object ScreenshotReminderParser {
    const val CATEGORY_AMAZON_RETURNS = "Amazon Returns"
    const val CATEGORY_DEFAULT = "Photo OCR"

    private const val MAX_DETAILS_CHARS = 3000
    private const val MAX_BARCODE_CHARS = 1200
    private const val MAX_TITLE_CHARS = 80

    data class BarcodeHit(
        val value: String,
        val format: String = ""
    )

    data class ParsedScreenshot(
        val title: String,
        /** First line is the title; following lines hold QR/barcode and OCR text. */
        val content: String,
        val category: String,
        val isAmazonReturn: Boolean,
        val dueDateTime: LocalDateTime,
        val scheduleSource: String?
    )

    private val RETURN_CODE_LABEL = Regex(
        """(?i)\b(?:return|pickup|drop[\s-]?off|refund|confirmation)\s*(?:code|number|no\.?|id|#)\b\s*[:\-]?\s*(.*)$"""
    )
    private val DEADLINE_CUE = Regex(
        """(?i)\b(?:return|returns|by|before|due|until|expires?|expiry|drop\s*off|last\s+day|deadline|refund|pick\s*up|pickup)\b"""
    )
    private val TITLE_KEYWORDS = listOf(
        "return", "refund", "code", "order", "pickup", "drop off",
        "confirmation", "appointment", "amazon", "whole foods"
    )
    private val STATUS_TIME = Regex("""^\d{1,2}:\d{2}(?:\s*(?:AM|PM))?$""", RegexOption.IGNORE_CASE)
    private val BATTERY = Regex("""^\d{1,3}%$""")
    private val BATTERY_STATUS = Regex("""^(?:battery|charging)\s*\d{1,3}%$""", RegexOption.IGNORE_CASE)
    private val PURE_SYMBOLS = Regex("""^[\p{Punct}\p{S}\s]+$""")

    fun parse(
        ocrText: String,
        barcodes: List<BarcodeHit> = emptyList(),
        sharedText: String? = null,
        now: LocalDateTime = LocalDateTime.now()
    ): ParsedScreenshot {
        val cleanedOcr = cleanOcr(ocrText)
        val cleanShared = sharedText?.trim()?.takeIf { it.isNotBlank() }
        val barcodeHits = barcodes
            .mapNotNull { hit ->
                val value = hit.value.replace('\u00A0', ' ').trim()
                if (value.isBlank()) null else BarcodeHit(value, hit.format.trim())
            }
            .distinctBy { it.value }

        val lines = if (cleanedOcr.isBlank()) emptyList() else cleanedOcr.lines()
        val combinedLower = buildString {
            append(cleanedOcr)
            append('\n')
            append(cleanShared.orEmpty())
            append('\n')
            barcodeHits.forEach { append(it.value).append('\n') }
        }.lowercase(Locale.US)

        val mentionsAmazon = combinedLower.contains("amazon") ||
            combinedLower.contains("amzn") ||
            combinedLower.contains("whole foods") ||
            combinedLower.contains("wholefoods")
        val mentionsReturn = combinedLower.contains("return") ||
            combinedLower.contains("refund") ||
            combinedLower.contains("drop off") ||
            combinedLower.contains("drop-off") ||
            combinedLower.contains("dropoff")
        val isAmazonReturn = mentionsAmazon && mentionsReturn
        val category = if (isAmazonReturn) CATEGORY_AMAZON_RETURNS else CATEGORY_DEFAULT

        val code = extractReturnCode(lines) ?: barcodeAsCode(barcodeHits)
        val title = buildTitle(isAmazonReturn, code, lines, cleanShared, barcodeHits)

        val detailParts = mutableListOf<String>()
        if (cleanShared != null) {
            detailParts += "Shared text:\n${cleanShared.take(600)}"
        }
        if (barcodeHits.isNotEmpty()) {
            val barcodeText = barcodeHits.joinToString("\n") { hit ->
                val format = if (hit.format.isBlank()) "" else " (${hit.format})"
                "QR/Barcode$format: ${hit.value.take(MAX_BARCODE_CHARS)}"
            }
            detailParts += barcodeText
        }
        if (cleanedOcr.isNotBlank()) {
            detailParts += "Screenshot text:\n${cleanedOcr.take(MAX_DETAILS_CHARS)}"
        }
        if (detailParts.isEmpty()) {
            detailParts += "No readable text found. Image attached."
        }

        val details = detailParts.joinToString("\n\n")
        val content = "$title\n\n$details"
        val schedule = resolveDueDate(lines, cleanShared, now)

        return ParsedScreenshot(
            title = title,
            content = content,
            category = category,
            isAmazonReturn = isAmazonReturn,
            dueDateTime = schedule.first,
            scheduleSource = schedule.second
        )
    }

    private fun cleanOcr(raw: String): String {
        if (raw.isBlank()) return ""
        return raw.replace('\u00A0', ' ')
            .lines()
            .map { line ->
                line.replace(Regex("[ \\t]+"), " ").trim()
            }
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }

    private fun buildTitle(
        isAmazonReturn: Boolean,
        code: String?,
        lines: List<String>,
        sharedText: String?,
        barcodes: List<BarcodeHit>
    ): String {
        if (isAmazonReturn) {
            val raw = if (code != null) "Amazon return — $code" else "Amazon return"
            return truncate(raw, MAX_TITLE_CHARS)
        }
        val keywordLine = lines.firstOrNull { line ->
            TITLE_KEYWORDS.any { line.contains(it, ignoreCase = true) } && isTitleLine(line)
        }
        val line = keywordLine ?: lines.firstOrNull { isTitleLine(it) }
        if (line != null) return truncate(line, MAX_TITLE_CHARS)

        val sharedLine = sharedText
            ?.lines()
            ?.map { it.trim() }
            ?.firstOrNull { it.isNotBlank() && isTitleLine(it) }
        if (sharedLine != null) return truncate(sharedLine, MAX_TITLE_CHARS)

        val shortBarcode = barcodes.firstOrNull { hit ->
            val value = hit.value
            value.length in 3..60 && !value.startsWith("http", ignoreCase = true) && value.any { it.isDigit() }
        }
        if (shortBarcode != null) return truncate("Code: ${shortBarcode.value}", MAX_TITLE_CHARS)
        return "Shared screenshot"
    }

    private fun isTitleLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.length < 2) return false
        if (isStatusLine(trimmed)) return false
        if (PURE_SYMBOLS.matches(trimmed)) return false
        return trimmed.any { it.isLetter() } || trimmed.any { it.isDigit() }
    }

    private fun isStatusLine(line: String): Boolean {
        val trimmed = line.trim()
        return STATUS_TIME.matches(trimmed) ||
            BATTERY.matches(trimmed) ||
            BATTERY_STATUS.matches(trimmed)
    }

    private fun extractReturnCode(lines: List<String>): String? {
        for (index in lines.indices) {
            val line = lines[index]
            val match = RETURN_CODE_LABEL.find(line) ?: continue
            val fromSameLine = cleanCodeValue(match.groupValues[1])
            if (fromSameLine != null) return fromSameLine
            val nextLine = lines.getOrNull(index + 1)
            if (nextLine != null) {
                cleanCodeValue(nextLine)?.let { return it }
            }
        }
        return null
    }

    private fun cleanCodeValue(raw: String): String? {
        var text = raw.trim()
        text = text.replace(Regex("""^(?:is\s+)""", RegexOption.IGNORE_CASE), "")
        text = text.trimStart(':', '#', ' ', '\t')
        val tokens = text.split(Regex("\\s+"))
            .map { it.trim(',', '.', ';', ':', '#') }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val first = tokens.first()
        if (!looksLikeCode(first)) return null
        val second = tokens.getOrNull(1)
        if (second != null &&
            first.any { it.isDigit() } &&
            second.any { it.isDigit() } &&
            second.length <= 12 &&
            second.all { it.isLetterOrDigit() || it == '-' }
        ) {
            return "$first $second"
        }
        return first
    }

    private fun looksLikeCode(token: String): Boolean =
        token.length in 2..60 &&
            token.any { it.isDigit() } &&
            token.all { it.isLetterOrDigit() || it == '-' }

    private fun barcodeAsCode(barcodes: List<BarcodeHit>): String? =
        barcodes.firstOrNull { hit ->
            val value = hit.value.trim()
            value.length in 3..40 &&
                !value.startsWith("http", ignoreCase = true) &&
                value.any { it.isDigit() }
        }?.value?.trim()

    private fun resolveDueDate(
        lines: List<String>,
        sharedText: String?,
        now: LocalDateTime
    ): Pair<LocalDateTime, String?> {
        // Ignore screenshot status-bar noise so its clock (e.g. 11:25) never
        // overrides a real time written in the screenshot.
        val contentLines = lines.filterNot { isStatusLine(it) }
        val deadlineText = contentLines
            .filter { DEADLINE_CUE.containsMatchIn(it) }
            .joinToString(" ")
        var schedule = VoiceDateTimeParser.parse(deadlineText, now)
        if (schedule.date == null && schedule.time == null) {
            val fallbackText = listOf(
                contentLines.joinToString("\n"),
                sharedText.orEmpty()
            ).filter { it.isNotBlank() }.joinToString(" ")
            schedule = VoiceDateTimeParser.parse(fallbackText, now)
        }

        val source = listOfNotNull(schedule.dateSource, schedule.timeSource)
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ")

        val due = when {
            schedule.date != null -> {
                val time = schedule.time ?: LocalTime.of(9, 0)
                val candidate = LocalDateTime.of(schedule.date, time)
                if (candidate.isAfter(now)) {
                    candidate
                } else {
                    now.plusMinutes(15).withSecond(0).withNano(0)
                }
            }
            schedule.time != null -> {
                val today = now.toLocalDate()
                var candidate = LocalDateTime.of(today, schedule.time)
                if (!candidate.isAfter(now)) {
                    candidate = LocalDateTime.of(today.plusDays(1), schedule.time)
                }
                candidate
            }
            else -> now.plusMinutes(15).withSecond(0).withNano(0)
        }
        return due to source
    }

    private fun truncate(value: String, max: Int): String =
        if (value.length <= max) value else value.take(max - 1) + "…"
}

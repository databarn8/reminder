package com.reminder.app.utils

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.reminder.app.data.AlertLevel

/** Color + size choices shared by the alert flash, AlarmActivity and settings UI. */
object AlertAppearance {
    const val SIZE_TINY = "TINY"
    const val SIZE_ONE_THIRD = "ONE_THIRD"
    const val SIZE_FULL = "FULL"

    const val COLOR_YELLOW = "YELLOW"
    const val COLOR_ORANGE = "ORANGE"
    const val COLOR_RED = "RED"
    const val COLOR_GREEN = "GREEN"
    const val COLOR_BLUE = "BLUE"
    const val COLOR_PURPLE = "PURPLE"
    const val COLOR_TEAL = "TEAL"
    const val COLOR_PINK = "PINK"

    data class ColorOption(val key: String, val label: String, val color: Color)
    data class SizeOption(val key: String, val label: String)

    val colors = listOf(
        ColorOption(COLOR_YELLOW, "Yellow", Color(0xFFFFEB3B)),
        ColorOption(COLOR_ORANGE, "Orange", Color(0xFFFF9800)),
        ColorOption(COLOR_RED, "Red", Color(0xFFE53935)),
        ColorOption(COLOR_GREEN, "Green", Color(0xFF43A047)),
        ColorOption(COLOR_BLUE, "Blue", Color(0xFF1E88E5)),
        ColorOption(COLOR_PURPLE, "Purple", Color(0xFF8E24AA)),
        ColorOption(COLOR_TEAL, "Teal", Color(0xFF00897B)),
        ColorOption(COLOR_PINK, "Pink", Color(0xFFD81B60))
    )

    val sizes = listOf(
        SizeOption(SIZE_TINY, "Tiny"),
        SizeOption(SIZE_ONE_THIRD, "1/3 screen"),
        SizeOption(SIZE_FULL, "Full screen")
    )

    fun colorForKey(key: String?): Color? =
        colors.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) }?.color

    fun normalizeColorKey(key: String?): String =
        colors.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) }?.key ?: COLOR_YELLOW

    fun normalizeSize(key: String?): String {
        val clean = key?.trim()?.uppercase() ?: return SIZE_FULL
        return when (clean) {
            SIZE_TINY, SIZE_ONE_THIRD, SIZE_FULL -> clean
            else -> SIZE_FULL
        }
    }

    /** Existing per-alert-level flash colors, used when no custom color is chosen. */
    fun defaultFlashColor(alertLevel: AlertLevel): Color = when (alertLevel) {
        AlertLevel.LOW -> Color(0xFFFFFF00) // Yellow
        AlertLevel.HIGH -> Color(0xFFFF8C00) // Dark orange
        AlertLevel.URGENT -> Color(0xFF8B0000) // Dark red
    }

    /** Existing full-screen AlarmActivity background colors. */
    fun defaultAlertBackground(alertLevel: AlertLevel): Color = when (alertLevel) {
        AlertLevel.LOW -> Color(0xFFFFA500) // Orange
        AlertLevel.HIGH -> Color(0xFFFF6B35) // Dark orange
        AlertLevel.URGENT -> Color(0xFF8B0000) // Dark red
    }

    fun resolveFlashColor(configuredKey: String?, alertLevel: AlertLevel): Color =
        colorForKey(configuredKey) ?: defaultFlashColor(alertLevel)

    fun resolveAlertBackground(configuredKey: String?, alertLevel: AlertLevel): Color =
        colorForKey(configuredKey) ?: defaultAlertBackground(alertLevel)

    fun contrastColor(background: Color): Color =
        if (background.luminance() > 0.5f) Color.Black else Color.White
}

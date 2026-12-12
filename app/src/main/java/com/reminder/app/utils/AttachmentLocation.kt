package com.reminder.app.utils

import java.util.Locale

/**
 * A location line stored inside a reminder's content, e.g.
 * "📍 Location: 41.034210,-73.762880". Kept as a simple text marker so no
 * database migration is needed and old content keeps working.
 */
object AttachmentLocation {
    private val LOCATION_REGEX =
        Regex("📍 Location:\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)")

    fun format(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "📍 Location: %.6f,%.6f", latitude, longitude)

    fun parse(content: String): Pair<Double, Double>? {
        val match = LOCATION_REGEX.find(content) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lng = match.groupValues[2].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        return lat to lng
    }

    /** Removes the location marker (for display, or before writing a new one). */
    fun strip(content: String): String = content
        .replace(LOCATION_REGEX, "")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
}

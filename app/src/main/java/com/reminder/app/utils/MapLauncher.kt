package com.reminder.app.utils

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Opens the installed maps app at a saved location. Prefers walking navigation
 * (for short distances such as finding a parked car), then a map pin, then the
 * Google Maps web fallback.
 */
object MapLauncher {

    fun walkTo(context: Context, latitude: Double, longitude: Double, label: String = "Reminder") {
        val nav = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("google.navigation:q=$latitude,$longitude&mode=w")
        ).setPackage("com.google.android.apps.maps")

        val geo = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(label)})")
        )

        val web = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(
                "https://www.google.com/maps/dir/?api=1" +
                    "&destination=$latitude,$longitude&travelmode=walking"
            )
        )

        if (tryStart(context, nav)) return
        if (tryStart(context, geo)) return
        tryStart(context, web)
    }

    fun showOnMap(context: Context, latitude: Double, longitude: Double, label: String = "Reminder") {
        val geo = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(label)})")
        )
        if (!tryStart(context, geo)) {
            tryStart(
                context,
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/search/?api=1&query=$latitude,$longitude")
                )
            )
        }
    }

    /** Intent for a notification action or a PendingIntent (map pin). */
    fun mapIntent(latitude: Double, longitude: Double, label: String = "Saved place"): Intent =
        Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(label)})")
        )

    /** Share a Maps link (lets the user save it to Keep/Notes or send it). */
    fun shareLocation(context: Context, latitude: Double, longitude: Double, label: String = "Saved place") {
        val url = "https://www.google.com/maps/search/?api=1&query=$latitude,$longitude"
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "$label\n$url")
        }
        try {
            context.startActivity(
                Intent.createChooser(send, "Save or share location")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            android.util.Log.e("MapLauncher", "Share failed: ${e.message}")
        }
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            false
        }
    }
}

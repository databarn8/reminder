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

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            false
        }
    }
}

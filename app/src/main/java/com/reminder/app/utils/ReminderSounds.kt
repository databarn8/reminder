package com.reminder.app.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import com.reminder.app.R
import com.reminder.app.data.AlertLevel
import com.reminder.app.data.SoundType

/**
 * One owner for the four user-facing sound strengths:
 * Very soft -> Soft -> Strong -> Super strong.
 *
 * The SoundType enum names are kept for saved-data compatibility:
 * GENTLE = Very soft, CHIME = Soft, ALARM = Strong, URGENT = Super strong.
 */
object ReminderSounds {
    data class Choice(val type: SoundType, val label: String)

    fun choices(): List<Choice> = listOf(
        Choice(SoundType.GENTLE, "Very soft"),
        Choice(SoundType.CHIME, "Soft"),
        Choice(SoundType.ALARM, "Strong"),
        Choice(SoundType.URGENT, "Super strong")
    )

    fun label(type: SoundType): String =
        choices().firstOrNull { it.type == type }?.label ?: "Soft"

    fun rawResFor(type: SoundType, alertLevel: AlertLevel = AlertLevel.LOW): Int = when (type) {
        SoundType.GENTLE -> R.raw.gentle_chime
        SoundType.CHIME -> R.raw.soft_bell
        SoundType.ALARM -> R.raw.strong_alarm
        SoundType.URGENT -> R.raw.urgent_alarm
        else -> when (alertLevel) {
            AlertLevel.LOW -> R.raw.gentle_chime
            AlertLevel.HIGH -> R.raw.soft_bell
            AlertLevel.URGENT -> R.raw.urgent_alarm
        }
    }

    private var previewPlayer: MediaPlayer? = null

    /** Plays the selected sound once at the configured volume for the Test button. */
    fun playPreview(context: Context, type: SoundType, volume: Float = 0.8f) {
        stopPreview()
        try {
            val uri = Uri.parse("android.resource://${context.packageName}/${rawResFor(type)}")
            val player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            player.setDataSource(context, uri)
            val v = volume.coerceIn(0f, 1f)
            player.setVolume(v, v)
            player.setOnCompletionListener { mp ->
                mp.release()
                if (previewPlayer === mp) previewPlayer = null
            }
            player.setOnErrorListener { mp, _, _ ->
                mp.release()
                if (previewPlayer === mp) previewPlayer = null
                true
            }
            player.prepare()
            player.start()
            previewPlayer = player
        } catch (e: Exception) {
            Log.e("ReminderSounds", "Sound preview failed: ${e.message}")
        }
    }

    fun stopPreview() {
        val p = previewPlayer
        previewPlayer = null
        try {
            if (p != null) {
                if (p.isPlaying) p.stop()
                p.release()
            }
        } catch (e: Exception) {
            Log.e("ReminderSounds", "Stopping preview failed: ${e.message}")
        }
    }
}

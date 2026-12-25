package com.reminder.app.utils

import android.app.Notification
import android.app.Person
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.reminder.app.data.AlertConfig
import com.reminder.app.data.AlertType
import com.reminder.app.data.Reminder
import com.reminder.app.data.ReminderDatabase
import com.reminder.app.data.RepeatPattern
import com.reminder.app.data.SoundConfig
import com.reminder.app.data.SoundType
import com.reminder.app.data.VibrationConfig
import com.reminder.app.data.VibrationIntensity
import com.reminder.app.data.VibrationPattern
import com.reminder.app.ui.screens.AlarmActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId

/**
 * Option 1 email alert: reads Yahoo Mail app notifications (no Yahoo password,
 * no mailbox login), plays a sound when the notification mentions the
 * configured sender, and optionally creates a repeating reminder.
 */
object EmailAlertManager {
    private const val PREFS = "email_alerts_prefs"

    private const val KEY_ENABLED = "enabled"
    private const val KEY_TARGET_SENDER = "target_sender"
    private const val KEY_SOUND_TYPE = "sound_type"
    private const val KEY_AUTO_REMINDER_ENABLED = "auto_reminder_enabled"
    private const val KEY_FLASH_COLOR = "flash_color"
    private const val KEY_FLASH_SIZE = "flash_size"
    private const val KEY_FLASH_ENABLED = "flash_enabled"

    private const val KEY_LAST_YAHOO_TEXT = "last_yahoo_text"
    private const val KEY_LAST_YAHOO_AT = "last_yahoo_at"
    private const val KEY_LAST_MATCH = "last_match"
    private const val KEY_LAST_ALERT_AT = "last_alert_at"
    private const val KEY_ALERT_COUNT = "alert_count"
    private const val KEY_LAST_SIGNATURE = "last_signature"
    private const val KEY_LAST_SKIP_NOTE = "last_skip_note"
    private const val KEY_LAST_ALERT_SOUND = "last_alert_sound"
    private const val KEY_LISTENER_CONNECTED = "listener_connected"
    private const val KEY_LISTENER_AT = "listener_at"
    private const val KEY_LAST_REMINDER_ID = "last_reminder_id"
    private const val KEY_LAST_REMINDER_AT = "last_reminder_at"
    private const val KEY_LAST_REMINDER_ERROR = "last_reminder_error"

    /** Alerts disabled or duplicate notifications are skipped inside this window. */
    private const val DUPLICATE_WINDOW_MS = 45_000L
    /** Two different matching notifications in the same instant only sound once. */
    private const val MIN_ALERT_GAP_MS = 2_500L

    const val REMINDER_REPEAT_MINUTES = 5
    /** Total reminder alerts including the first (alerts at +5, +10, +15, +20, +25 min). */
    const val REMINDER_REPEAT_COUNT = 5

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    data class Diagnostic(
        val listenerConnected: Boolean,
        val listenerAt: Long,
        val lastYahooText: String,
        val lastYahooAt: Long,
        val lastMatched: Boolean,
        val lastAlertAt: Long,
        val alertCount: Int,
        val lastAlertSound: SoundType?,
        val skipNote: String,
        val lastReminderId: Long,
        val lastReminderAt: Long,
        val lastReminderError: String
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled && !flashEnabled(context)) stopActiveEmailReminderAlarms(context)
    }

    /** Separate visual-alert toggle (flash). */
    fun flashEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FLASH_ENABLED, true)

    fun setFlashEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FLASH_ENABLED, enabled).apply()
        if (!enabled && !isEnabled(context)) stopActiveEmailReminderAlarms(context)
    }

    fun targetSender(context: Context): String {
        val stored = prefs(context).getString(KEY_TARGET_SENDER, null)?.trim()
        return if (stored.isNullOrEmpty()) EmailAlertMatcher.DEFAULT_TARGET_SENDER else stored
    }

    fun setTargetSender(context: Context, sender: String) {
        val clean = sender.trim()
        prefs(context).edit()
            .putString(
                KEY_TARGET_SENDER,
                clean.ifEmpty { EmailAlertMatcher.DEFAULT_TARGET_SENDER }
            )
            .apply()
    }

    fun soundType(context: Context): SoundType {
        val raw = prefs(context).getString(KEY_SOUND_TYPE, SoundType.ALARM.name)
        return runCatching { SoundType.valueOf(raw ?: SoundType.ALARM.name) }
            .getOrDefault(SoundType.ALARM)
    }

    fun setSoundType(context: Context, type: SoundType) {
        prefs(context).edit().putString(KEY_SOUND_TYPE, type.name).apply()
    }

    /** Whether matched mail also creates a reminder repeating every 5 minutes. */
    fun autoReminderEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_REMINDER_ENABLED, true)

    fun setAutoReminderEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_REMINDER_ENABLED, enabled).apply()
        if (!enabled) stopActiveEmailReminderAlarms(context)
    }

    fun flashColor(context: Context): String =
        AlertAppearance.normalizeColorKey(
            prefs(context).getString(KEY_FLASH_COLOR, AlertAppearance.COLOR_BLUE)
        )

    fun setFlashColor(context: Context, colorKey: String) {
        prefs(context).edit()
            .putString(KEY_FLASH_COLOR, AlertAppearance.normalizeColorKey(colorKey))
            .apply()
    }

    fun flashSize(context: Context): String =
        AlertAppearance.normalizeSize(
            prefs(context).getString(KEY_FLASH_SIZE, AlertAppearance.SIZE_TINY)
        )

    fun setFlashSize(context: Context, sizeKey: String) {
        prefs(context).edit()
            .putString(KEY_FLASH_SIZE, AlertAppearance.normalizeSize(sizeKey))
            .apply()
    }

    fun hasNotificationAccess(context: Context): Boolean {
        val enabled = NotificationManagerCompat.getEnabledListenerPackages(context)
        return enabled.contains(context.packageName)
    }

    fun openNotificationAccessSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("EmailAlertManager", "Could not open notification access: ${e.message}")
        }
    }

    /** Called by the listener service's onListenerConnected. */
    fun onListenerConnected(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_LISTENER_CONNECTED, true)
            .putLong(KEY_LISTENER_AT, System.currentTimeMillis())
            .apply()
    }

    /** Called by the listener service's onListenerDisconnected. */
    fun onListenerDisconnected(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_LISTENER_CONNECTED, false)
            .apply()
    }

    fun playAlertSound(context: Context, type: SoundType = soundType(context)) {
        // The app's own alert tones (same sounds as reminder alerts) are audible
        // even when the notification volume is low, because they use USAGE_ALARM.
        ReminderSounds.playPreview(context.applicationContext, type, 0.9f)
    }

    /** Test the sound alone from the diagnostic screen. */
    fun testSound(context: Context) {
        playAlertSound(context, soundType(context))
    }

    /**
     * Simulate a matching Yahoo notification using the exact same matcher and
     * sound path, without waiting for an email or creating a real reminder.
     */
    fun simulateMatch(context: Context): Boolean {
        val target = targetSender(context)
        val text = "Yahoo Mail | $target : aistock: test email notification | androidx.core.app.NotificationCompat\$InboxStyle"
        return processYahooText(
            context = context,
            rawText = text,
            notificationKey = "manual-test-${System.currentTimeMillis()}",
            now = System.currentTimeMillis(),
            groupSummary = false,
            createReminder = false
        )
    }

    /** Preview the configured alert color/size without sound or vibration. */
    fun previewAlertStyle(context: Context) {
        try {
            val config = buildAlertConfig(
                context,
                includeSound = false,
                includeFlash = true
            ).copy(
                vibration = VibrationConfig(enabled = false),
                flashEnabled = true
            )
            val intent = Intent(context, AlarmActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("alarm_title", "Email alert style preview")
                putExtra("alarm_content", "Color + size preview. Tap DISMISS when done.")
                putExtra("reminder_id", -999)
                putExtra("alert_level", "HIGH")
                putExtra("alert_config", Json.encodeToString(AlertConfig.serializer(), config))
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("EmailAlertManager", "Could not preview alert style: ${e.message}")
        }
    }

    /** Entry point from [YahooMailNotificationListener]. */
    fun handleYahooNotification(context: Context, sbn: StatusBarNotification) {
        if (sbn.packageName != EmailAlertMatcher.YAHOO_PACKAGE) return
        if (sbn.isOngoing) return
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val text = extractNotificationText(extras)
        if (text.isBlank()) return
        val groupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        processYahooText(
            context = context,
            rawText = text,
            notificationKey = sbn.key ?: "yahoo",
            now = System.currentTimeMillis(),
            groupSummary = groupSummary,
            createReminder = true
        )
    }

    /**
     * Shared processing path for real Yahoo notifications and the diagnostic
     * simulation. Returns true when the target matched and was processed.
     */
    fun processYahooText(
        context: Context,
        rawText: String,
        notificationKey: String,
        now: Long,
        groupSummary: Boolean = false,
        createReminder: Boolean = true
    ): Boolean {
        val text = rawText.trim()
        if (text.isBlank()) return false
        val target = targetSender(context)
        val matched = EmailAlertMatcher.matchesTarget(text, target)
        val enabled = isEnabled(context)
        val p = prefs(context)

        p.edit()
            .putString(KEY_LAST_YAHOO_TEXT, text.take(1200))
            .putLong(KEY_LAST_YAHOO_AT, now)
            .putBoolean(KEY_LAST_MATCH, matched)
            .apply()

        if (!matched) {
            p.edit().putString(KEY_LAST_SKIP_NOTE, "Target sender not found in notification").apply()
            return false
        }
        if (groupSummary) {
            p.edit().putString(KEY_LAST_SKIP_NOTE, "Yahoo group summary skipped").apply()
            return false
        }

        val signature = EmailAlertMatcher.signature(notificationKey, text)
        val lastSignature = p.getString(KEY_LAST_SIGNATURE, null)
        val lastAlertAt = p.getLong(KEY_LAST_ALERT_AT, 0L)
        val elapsedSinceAlert = now - lastAlertAt
        if (signature == lastSignature && elapsedSinceAlert in 0 until DUPLICATE_WINDOW_MS) {
            p.edit().putString(KEY_LAST_SKIP_NOTE, "Duplicate Yahoo notification skipped").apply()
            return false
        }
        if (elapsedSinceAlert in 0 until MIN_ALERT_GAP_MS) {
            p.edit().putString(KEY_LAST_SKIP_NOTE, "Another alert just played").apply()
            return false
        }

        val sound = soundType(context)
        val soundOn = enabled
        val flashOn = flashEnabled(context)
        val shouldCreateReminder = createReminder && autoReminderEnabled(context)
        p.edit()
            .putString(KEY_LAST_SIGNATURE, signature)
            .putLong(KEY_LAST_ALERT_AT, now)
            .putInt(KEY_ALERT_COUNT, p.getInt(KEY_ALERT_COUNT, 0) + 1)
            .putString(KEY_LAST_SKIP_NOTE, "")
            .putString(KEY_LAST_ALERT_SOUND, sound.name)
            .apply()

        if (soundOn) playAlertSound(context, sound)
        if (shouldCreateReminder) {
            val app = context.applicationContext
            scope.launch {
                try {
                    createEmailReminder(app, text, target, now, soundOn, flashOn)
                } catch (e: Exception) {
                    android.util.Log.e("EmailAlertManager", "Could not create email reminder: ${e.message}", e)
                    prefs(app).edit().putString(KEY_LAST_REMINDER_ERROR, e.message ?: "unknown error").apply()
                }
            }
        }
        return soundOn || shouldCreateReminder
    }

    private fun buildAlertConfig(
        context: Context,
        includeSound: Boolean = true,
        includeFlash: Boolean = true
    ): AlertConfig {
        val effectiveSound = includeSound && isEnabled(context)
        return AlertConfig(
            alertType = AlertType.NOTIFICATION_SOUND,
            vibration = VibrationConfig(
                enabled = effectiveSound,
                pattern = VibrationPattern.DOUBLE,
                intensity = VibrationIntensity.STRONG
            ),
            sound = SoundConfig(
                enabled = effectiveSound,
                type = soundType(context),
                volume = 0.9f,
                repeatCount = 1
            ),
            flashColor = flashColor(context),
            flashSize = flashSize(context),
            flashEnabled = includeFlash && flashEnabled(context)
        )
    }

    private suspend fun createEmailReminder(
        context: Context,
        rawText: String,
        targetSender: String,
        now: Long,
        soundOn: Boolean,
        flashOn: Boolean
    ) {
        val app = context.applicationContext
        val dueMs = now + REMINDER_REPEAT_MINUTES * 60_000L
        val zone = ZoneId.systemDefault()
        val nowDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val dueDateTime = Instant.ofEpochMilli(dueMs).atZone(zone).toLocalDateTime()
        val config = buildAlertConfig(app, includeSound = soundOn, includeFlash = flashOn)
        val repeatPattern = RepeatPattern(
            alertRepeatIntervalMinutes = REMINDER_REPEAT_MINUTES,
            alertRepeatCount = REMINDER_REPEAT_COUNT
        )
        val reminder = Reminder(
            content = EmailAlertReminderContent.buildReminderContent(rawText, targetSender),
            category = EmailAlertReminderContent.CATEGORY_EMAIL_REMINDER,
            importance = 5,
            reminderTime = dueMs,
            whenDay = ReminderDateUtils.dayLabel(dueDateTime.toLocalDate(), nowDate),
            whenTime = ReminderDateUtils.time(dueDateTime.toLocalTime()),
            voiceInput = rawText.take(1200),
            isProcessed = true,
            alertConfig = Json.encodeToString(AlertConfig.serializer(), config),
            alertLevel = "HIGH",
            repeatType = "none",
            repeatInterval = 1,
            repeatPattern = Json.encodeToString(RepeatPattern.serializer(), repeatPattern),
            isCaptured = true
        )
        val dao = ReminderDatabase.getDatabase(app).reminderDao()
        val id = dao.insertReminder(reminder)
        val saved = reminder.copy(id = id.toInt())
        if (soundOn || flashOn) {
            try {
                NotificationScheduler.scheduleReminder(app, saved)
            } catch (e: Exception) {
                android.util.Log.e("EmailAlertManager", "Could not schedule email reminder: ${e.message}", e)
            }
        } else {
            android.util.Log.d("EmailAlertManager", "Email reminder $id created with sound & flash both OFF (no alarms)")
        }
        prefs(app).edit()
            .putLong(KEY_LAST_REMINDER_ID, id)
            .putLong(KEY_LAST_REMINDER_AT, now)
            .remove(KEY_LAST_REMINDER_ERROR)
            .apply()
        android.util.Log.d(
            "EmailAlertManager",
            "Created email reminder $id (${saved.category}) due=${java.util.Date(dueMs)} alerts=${REMINDER_REPEAT_COUNT} every ${REMINDER_REPEAT_MINUTES}m"
        )
    }

    /** Cancels repeat/primary alarms for active auto-created Yahoo Mail reminders. */
    fun stopActiveEmailReminderAlarms(context: Context) {
        val app = context.applicationContext
        scope.launch {
            try {
                val dao = ReminderDatabase.getDatabase(app).reminderDao()
                val active = dao.getActiveRemindersByCategoryOnce(
                    EmailAlertReminderContent.CATEGORY_EMAIL_REMINDER
                )
                active.forEach { reminder ->
                    NotificationScheduler.cancelReminder(app, reminder.id)
                }
                android.util.Log.d(
                    "EmailAlertManager",
                    "Cancelled alarms for ${active.size} active Yahoo Mail reminder(s)"
                )
            } catch (e: Exception) {
                android.util.Log.e("EmailAlertManager", "Could not stop email reminders: ${e.message}", e)
            }
        }
    }

    fun diagnostic(context: Context): Diagnostic {
        val p = prefs(context)
        val sound = p.getString(KEY_LAST_ALERT_SOUND, null)
            ?.let { runCatching { SoundType.valueOf(it) }.getOrNull() }
        return Diagnostic(
            listenerConnected = p.getBoolean(KEY_LISTENER_CONNECTED, false),
            listenerAt = p.getLong(KEY_LISTENER_AT, 0L),
            lastYahooText = p.getString(KEY_LAST_YAHOO_TEXT, "").orEmpty(),
            lastYahooAt = p.getLong(KEY_LAST_YAHOO_AT, 0L),
            lastMatched = p.getBoolean(KEY_LAST_MATCH, false),
            lastAlertAt = p.getLong(KEY_LAST_ALERT_AT, 0L),
            alertCount = p.getInt(KEY_ALERT_COUNT, 0),
            lastAlertSound = sound,
            skipNote = p.getString(KEY_LAST_SKIP_NOTE, "").orEmpty(),
            lastReminderId = p.getLong(KEY_LAST_REMINDER_ID, -1L),
            lastReminderAt = p.getLong(KEY_LAST_REMINDER_AT, 0L),
            lastReminderError = p.getString(KEY_LAST_REMINDER_ERROR, "").orEmpty()
        )
    }

    fun clearDiagnostic(context: Context) {
        prefs(context).edit()
            .remove(KEY_LAST_YAHOO_TEXT)
            .remove(KEY_LAST_YAHOO_AT)
            .remove(KEY_LAST_MATCH)
            .remove(KEY_LAST_ALERT_AT)
            .remove(KEY_ALERT_COUNT)
            .remove(KEY_LAST_SIGNATURE)
            .remove(KEY_LAST_SKIP_NOTE)
            .remove(KEY_LAST_ALERT_SOUND)
            .remove(KEY_LAST_REMINDER_ID)
            .remove(KEY_LAST_REMINDER_AT)
            .remove(KEY_LAST_REMINDER_ERROR)
            .apply()
    }

    /**
     * Flattens every readable text field in a notification, including
     * MessagingStyle per-message sender/text bundles, so the sender email can be
     * matched even when Yahoo puts it in a line or a message sub-bundle.
     */
    fun extractNotificationText(extras: Bundle): String {
        val parts = LinkedHashSet<String>()

        fun addValue(value: Any?) {
            when (value) {
                null -> Unit
                is CharSequence -> {
                    val text = value.toString().trim()
                    if (text.isNotEmpty()) parts.add(text)
                }
                is Array<*> -> value.forEach { addValue(it) }
                is Bundle -> {
                    val keys = listOf(
                        "sender", "sender_person", "title", "text", "message",
                        "bigText", "subText", "summaryText", "name"
                    )
                    for (key in keys) {
                        if (value.containsKey(key)) addValue(value.get(key))
                    }
                }
                is Person -> {
                    val name = value.name?.toString()?.trim()
                    if (!name.isNullOrEmpty()) parts.add(name)
                }
            }
        }

        val knownKeys = listOf(
            Notification.EXTRA_TITLE,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_SUMMARY_TEXT,
            Notification.EXTRA_INFO_TEXT,
            Notification.EXTRA_TEXT_LINES,
            Notification.EXTRA_MESSAGES,
            Notification.EXTRA_TITLE_BIG
        )
        for (key in knownKeys) {
            if (extras.containsKey(key)) addValue(extras.get(key))
        }
        // Pick up custom text extras too (avoid Android internals/templates).
        for (key in extras.keySet()) {
            if (key in knownKeys) continue
            if (key.startsWith("android.")) continue
            addValue(extras.get(key))
        }
        return parts.joinToString(" | ")
    }
}

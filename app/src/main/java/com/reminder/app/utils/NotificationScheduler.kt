package com.reminder.app.utils

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.reminder.app.R
import com.reminder.app.MainActivity
import com.reminder.app.data.Reminder
import com.reminder.app.data.AlertConfig
import com.reminder.app.utils.EnhancedEmailService
import com.reminder.app.ui.screens.AlarmActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONException
import com.reminder.app.data.RepeatType

class NotificationScheduler : BroadcastReceiver() {
    
    override fun onReceive(context: Context, intent: Intent) {
        android.util.Log.d("NotificationScheduler", "Alarm received!")
        
        val title = intent.getStringExtra(EXTRA_REMINDER_TITLE) ?: return
        var content = intent.getStringExtra(EXTRA_REMINDER_CONTENT) ?: return
        val reminderId = intent.getIntExtra(EXTRA_REMINDER_ID, -1)
        val reminderJson = intent.getStringExtra(EXTRA_REMINDER_JSON)
        val triggerType = intent.getStringExtra(EXTRA_TRIGGER_TYPE) ?: "AT_DUE_TIME"
        val enableFlash = intent.getBooleanExtra(EXTRA_ENABLE_FLASH, true)
        val enableSound = intent.getBooleanExtra(EXTRA_ENABLE_SOUND, true)
        val enableVibration = intent.getBooleanExtra(EXTRA_ENABLE_VIBRATION, true)
        val leadUpDaysRemaining = intent.getIntExtra(EXTRA_LEAD_UP_DAYS, 0)
        val repeatIndex = intent.getIntExtra(EXTRA_REPEAT_INDEX, 0)
        val repeatTotal = intent.getIntExtra(EXTRA_REPEAT_TOTAL, 0)
        val repeatIntervalMin = intent.getIntExtra(EXTRA_REPEAT_INTERVAL_MIN, 0)
        val repeatEndless = intent.getBooleanExtra(EXTRA_REPEAT_ENDLESS, false)
        val repeatScheduledAt = intent.getLongExtra(EXTRA_REPEAT_SCHEDULED_AT, 0L)
        val alertConfigExtra = intent.getStringExtra(EXTRA_ALERT_CONFIG) ?: ""
        val isTodoDeadline = intent.getBooleanExtra(EXTRA_TODO_DEADLINE, false)
        val earlyReminder = reminderJson?.let { runCatching { parseReminderFromJson(it) }.getOrNull() }
        val reminderHasSetupMetadata = reminderJson?.let { raw ->
            runCatching { JSONObject(raw).optInt("v", 0) >= 2 }.getOrDefault(false)
        } ?: false
        // Resolve at fire time so setup edits and the current default apply
        // without rescheduling alarms.
        val alertConfigJson = if (earlyReminder != null && reminderHasSetupMetadata) {
            AlertSetupStore.configJsonFor(context, earlyReminder)
        } else {
            alertConfigExtra
        }
        val alertConfig = alertConfigJson
            .takeIf { it.isNotBlank() }
            ?.let { AlertConfig.fromJson(it) }
        val soundEnabled = alertConfig?.sound?.enabled ?: true
        val vibrationEnabled = alertConfig?.vibration?.enabled ?: true

        val baseTitle = if (leadUpDaysRemaining > 0) {
            val noun = if (leadUpDaysRemaining == 1) "day" else "days"
            "⏳ In $leadUpDaysRemaining $noun: $title"
        } else {
            title
        }
        val displayTitle = when {
            repeatEndless && repeatIndex > 0 -> "$baseTitle · alert ${repeatIndex + 1}"
            repeatTotal > 1 -> "$baseTitle · alert ${repeatIndex + 1}/$repeatTotal"
            else -> baseTitle
        }
        
        // Check meeting mode and adjust behavior
        val meetingModeManager = MeetingModeManager.getInstance(context)
        val isMeetingMode = meetingModeManager.isMeetingModeEnabled()
        
        // Truncate content to first 10 words if in meeting mode
        if (isMeetingMode) {
            content = meetingModeManager.truncateMessage(content)
            android.util.Log.d("NotificationScheduler", "Meeting mode enabled - truncated content: $content")
        }
        
        // Adjust alert features based on meeting mode
        val shouldShowNotification = meetingModeManager.shouldShowFullNotification()
        val shouldEnableFlash = meetingModeManager.shouldEnableFlash()
        val shouldEnableSound = meetingModeManager.shouldEnableSound()
        val shouldEnableVibration = meetingModeManager.shouldEnableVibration()
        
        android.util.Log.d("NotificationScheduler", "Showing notification for: $displayTitle")
        android.util.Log.d("NotificationScheduler", "Reminder ID: $reminderId")
        android.util.Log.d("NotificationScheduler", "Trigger type: $triggerType")
        android.util.Log.d("NotificationScheduler", "Meeting mode: $isMeetingMode")
        android.util.Log.d("NotificationScheduler", "Show notification: $shouldShowNotification, Flash: $shouldEnableFlash, Sound: $shouldEnableSound, Vibration: $shouldEnableVibration")
        
        // Trigger screen flash if enabled
        if (enableFlash && shouldEnableFlash && alertConfig?.flashEnabled != false) {
            val configuredColor = AlertAppearance.colorForKey(alertConfig?.flashColor)
            val flashColor = configuredColor ?: when (triggerType) {
                "MINUTES_BEFORE" -> androidx.compose.ui.graphics.Color(android.graphics.Color.YELLOW)
                "HOURS_BEFORE" -> androidx.compose.ui.graphics.Color(android.graphics.Color.BLUE)
                "DAYS_BEFORE" -> androidx.compose.ui.graphics.Color(android.graphics.Color.GREEN)
                "WEEKS_BEFORE" -> androidx.compose.ui.graphics.Color(android.graphics.Color.MAGENTA)
                else -> androidx.compose.ui.graphics.Color(android.graphics.Color.RED)
            }
            ScreenFlashManager.triggerFlash(
                context = context,
                flashColor = flashColor,
                flashDurationMs = 800, // Increased duration
                flashCount = when (triggerType) {
                    "MINUTES_BEFORE" -> 4
                    "HOURS_BEFORE" -> 6
                    "DAYS_BEFORE" -> 8
                    "WEEKS_BEFORE" -> 10
                    else -> 6 // Increased counts
                },
                intervalMs = 150, // Reduced interval for more intense flashing
                playSound = false, vibrate = false, // handled below with the reminder's Alert style
                flashSize = AlertAppearance.normalizeSize(alertConfig?.flashSize)
            )
        }
        
        // Trigger vibration if enabled (per-reminder Alert style wins)
        if (enableVibration && vibrationEnabled && shouldEnableVibration) {
            val vibrationPattern = when (triggerType) {
                "MINUTES_BEFORE" -> longArrayOf(0, 100, 50, 100)
                "HOURS_BEFORE" -> longArrayOf(0, 200, 100, 200, 100, 200)
                "DAYS_BEFORE" -> longArrayOf(0, 300, 150, 300, 150, 300)
                "WEEKS_BEFORE" -> longArrayOf(0, 400, 200, 400, 200, 400, 200, 400)
                else -> longArrayOf(0, 200, 100, 200, 100, 200)
            }
            ScreenFlashManager.triggerVibration(context, vibrationPattern)
        }
        
        // Launch alarm activity for immediate alerts
        val reminder = earlyReminder
        val capturedTab = if (reminder?.isCaptured == true) capturedTabFor(reminder.category) else null
        launchAlarmActivity(context, displayTitle, content, reminderId, reminder, repeatIndex, repeatTotal, repeatIntervalMin, alertConfigJson, capturedTab)
        
        // Show notification only if not in meeting mode
        if (shouldShowNotification) {
            showNotification(context, displayTitle, content, reminderId, reminder?.alertLevel, repeatIndex, repeatTotal, repeatIntervalMin, soundEnabled, alertConfigJson, capturedTab)
        } else {
            android.util.Log.d("NotificationScheduler", "Meeting mode enabled - skipping full notification")
        }

        // Endless repeat: chain the next alert when this one fires
        if (repeatEndless && repeatIntervalMin > 0 && reminderId >= 0) {
            val next = ReminderDateUtils.nextRepeatTime(
                if (repeatScheduledAt > 0) repeatScheduledAt else System.currentTimeMillis(),
                repeatIntervalMin
            )
            if (next != null) {
                scheduleRepeatAlarm(
                    context,
                    reminderId,
                    title,
                    title,
                    reminderJson ?: "",
                    next,
                    repeatIndex + 1,
                    -1,
                    repeatIntervalMin,
                    alertConfigJson
                )
                android.util.Log.d(
                    "NotificationScheduler",
                    "Endless repeat: next alert scheduled at ${java.util.Date(next)}"
                )
            }
        }
        
        // Email only for the real due alert, not for lead-up, repeat or checklist deadlines
        if (!isTodoDeadline && leadUpDaysRemaining == 0 && repeatIndex == 0) reminderJson?.let { json ->
            try {
                val reminder = parseReminderFromJson(json)
                val emailService = EnhancedEmailService()
                CoroutineScope(Dispatchers.IO).launch {
                    emailService.sendReminderEmail(context, reminder)
                }
            } catch (e: Exception) {
                // Log error but don't crash notification
                android.util.Log.e("NotificationScheduler", "Error sending email: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "reminder_channel"
        private const val CHANNEL_ID_SILENT = "reminder_channel_visual"
        private const val CHANNEL_NAME = "Reminders"
        private const val CHANNEL_NAME_SILENT = "Reminders (visual only)"
        private const val EXTRA_TODO_DEADLINE = "todo_deadline"
        private const val TODO_PREFS = "todo_deadline_prefs"
        private const val EXTRA_REMINDER_TITLE = "reminder_title"
        private const val EXTRA_REMINDER_CONTENT = "reminder_content"
        private const val EXTRA_REMINDER_ID = "reminder_id"
        private const val EXTRA_REMINDER_JSON = "reminder_json"
        private const val EXTRA_TRIGGER_TYPE = "trigger_type"
        private const val EXTRA_ENABLE_FLASH = "enable_flash"
        private const val EXTRA_ENABLE_SOUND = "enable_sound"
        private const val EXTRA_ENABLE_VIBRATION = "enable_vibration"
        private const val EXTRA_LEAD_UP_DAYS = "lead_up_days"
        private const val EXTRA_ALERT_CONFIG = "alert_config"
        private const val EXTRA_REPEAT_INDEX = "repeat_index"
        private const val EXTRA_REPEAT_TOTAL = "repeat_total"
        private const val EXTRA_REPEAT_INTERVAL_MIN = "repeat_interval_min"
        private const val EXTRA_REPEAT_ENDLESS = "repeat_endless"
        private const val EXTRA_REPEAT_SCHEDULED_AT = "repeat_scheduled_at"

        fun scheduleReminder(context: Context, reminder: Reminder) {
            val triggerPoints = reminder.getTriggerPointsList()
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val reminderJson = reminderToJson(reminder)
            
            android.util.Log.d("NotificationScheduler", "Scheduling reminder: ${reminder.content}")
            android.util.Log.d("NotificationScheduler", "Reminder ID: ${reminder.id}")
            android.util.Log.d("NotificationScheduler", "Number of trigger points: ${triggerPoints.size}")
            android.util.Log.d("NotificationScheduler", "Repeat type: ${reminder.repeatType}, interval: ${reminder.repeatInterval}")
            
            // Check exact alarm permission for Android 12+
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                if (!alarmManager.canScheduleExactAlarms()) {
                    android.util.Log.e("NotificationScheduler", "EXACT_ALARM permission not granted - alarms may not work reliably")
                    // Show toast to user
                    try {
                        android.widget.Toast.makeText(context, "Please enable exact alarm permission for reliable reminders", android.widget.Toast.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        android.util.Log.e("NotificationScheduler", "Could not show toast: ${e.message}")
                    }
                } else {
                    android.util.Log.d("NotificationScheduler", "EXACT_ALARM permission granted")
                }
            }
            
            // Cancel existing alarms for this reminder
            cancelReminder(context, reminder.id)
            
            // FIX: Only schedule primary alarm (AT_DUE_TIME) to prevent multiple alarms for same reminder
            // This prevents visual repetition issue where same reminder appears multiple times
            val primaryTriggerPoint = triggerPoints.find { it.type == com.reminder.app.data.TriggerType.AT_DUE_TIME }
                ?: triggerPoints.firstOrNull() // Fallback to first trigger point if AT_DUE_TIME not found
            
            primaryTriggerPoint?.let { triggerPoint ->
                val triggerTime = triggerPoint.calculateTriggerTime(reminder.reminderTime)
                val currentTime = System.currentTimeMillis()
                
                // Only schedule if trigger time is in future
                if (triggerTime > currentTime) {
                    val intent = Intent(context, NotificationScheduler::class.java).apply {
                        putExtra(EXTRA_REMINDER_TITLE, reminder.content)
                        putExtra(EXTRA_REMINDER_CONTENT, reminder.content)
                        putExtra(EXTRA_REMINDER_ID, reminder.id)
                        putExtra(EXTRA_REMINDER_JSON, reminderJson)
                        putExtra(EXTRA_TRIGGER_TYPE, triggerPoint.type.name)
                        putExtra(EXTRA_ENABLE_FLASH, triggerPoint.enableFlash)
                        putExtra(EXTRA_ENABLE_SOUND, triggerPoint.enableSound)
                        putExtra(EXTRA_ENABLE_VIBRATION, triggerPoint.enableVibration)
                        putExtra(EXTRA_ALERT_CONFIG, AlertSetupStore.configJsonFor(context, reminder))
                        putExtra(EXTRA_REPEAT_INDEX, 0)
                        putExtra(
                            EXTRA_REPEAT_TOTAL,
                            reminder.getRepeatPatternData().let { rp ->
                                when {
                                    rp.alertRepeatIntervalMinutes <= 0 -> 0
                                    rp.alertRepeatCount == 0 -> -1
                                    else -> rp.alertRepeatCount.coerceAtMost(ReminderDateUtils.MAX_ALERT_REPEATS)
                                }
                            }
                        )
                        putExtra(EXTRA_REPEAT_INTERVAL_MIN, reminder.getRepeatPatternData().alertRepeatIntervalMinutes)
                    }

                    // Use unique request code for primary trigger
                    val requestCode = "${reminder.id}_primary".hashCode()
                    val pendingIntent = PendingIntent.getBroadcast(
                        context,
                        requestCode,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val timeUntilTrigger = triggerTime - currentTime
                    
                    android.util.Log.d("NotificationScheduler", "Primary trigger: ${triggerPoint.getDescription()}")
                    android.util.Log.d("NotificationScheduler", "Trigger time: ${java.util.Date(triggerTime)}")
                    android.util.Log.d("NotificationScheduler", "Time until trigger: ${timeUntilTrigger}ms (${timeUntilTrigger / 1000 / 60} minutes)")

                    try {
                        // Verify alarm can be scheduled
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            if (!alarmManager.canScheduleExactAlarms()) {
                                android.util.Log.w("NotificationScheduler", "Cannot schedule exact alarms - permission missing")
                                // Fall back to inexact alarm
                                alarmManager.setAndAllowWhileIdle(
                                    AlarmManager.RTC_WAKEUP,
                                    triggerTime,
                                    pendingIntent
                                )
                                android.util.Log.d("NotificationScheduler", "Primary alarm scheduled with setAndAllowWhileIdle (fallback)")
                            } else {
                                alarmManager.setExactAndAllowWhileIdle(
                                    AlarmManager.RTC_WAKEUP,
                                    triggerTime,
                                    pendingIntent
                                )
                                android.util.Log.d("NotificationScheduler", "Primary alarm scheduled with setExactAndAllowWhileIdle (API 31+)")
                            }
                        } else {
                            alarmManager.setExact(
                                AlarmManager.RTC_WAKEUP,
                                triggerTime,
                                pendingIntent
                            )
                            android.util.Log.d("NotificationScheduler", "Primary alarm scheduled with setExact (pre-API 31)")
                        }
                        
                        // Verify alarm was set
                        android.util.Log.d("NotificationScheduler", "Primary alarm verification - Request code: $requestCode, Target time: ${java.util.Date(triggerTime)}")
                        
                    } catch (e: SecurityException) {
                        android.util.Log.e("NotificationScheduler", "SecurityException for primary alarm: ${e.message}")
                        try {
                            alarmManager.setAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                triggerTime,
                                pendingIntent
                            )
                            android.util.Log.d("NotificationScheduler", "Primary alarm scheduled with setAndAllowWhileIdle (security fallback)")
                        } catch (e2: Exception) {
                            android.util.Log.e("NotificationScheduler", "Final fallback to set for primary alarm: ${e2.message}")
                            try {
                                alarmManager.set(
                                    AlarmManager.RTC_WAKEUP,
                                    triggerTime,
                                    pendingIntent
                                )
                                android.util.Log.d("NotificationScheduler", "Primary alarm scheduled with set (inexact fallback)")
                            } catch (e3: Exception) {
                                android.util.Log.e("NotificationScheduler", "All alarm scheduling methods failed for primary alarm: ${e3.message}")
                                e3.printStackTrace()
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("NotificationScheduler", "Failed to schedule primary alarm: ${e.message}")
                        e.printStackTrace()
                    }
                } else {
                    android.util.Log.d("NotificationScheduler", "Skipping primary trigger - time is in the past")
                }
            } ?: run {
                android.util.Log.w("NotificationScheduler", "No valid trigger points found for reminder ${reminder.id}")
            }
            
            // Schedule the repeating alert: first alert + N-1 repeats
            val firstTriggerTime = primaryTriggerPoint?.calculateTriggerTime(reminder.reminderTime) ?: reminder.reminderTime
            scheduleAlertRepeats(context, reminder, firstTriggerTime)

            // Schedule daily lead-up alarms before the due date (if enabled)
            scheduleLeadUpAlarms(context, reminder)

            // Schedule a one-off alarm for each checklist item that has a deadline
            scheduleTodoDeadlineAlarms(context, reminder)
        }
        
        /**
         * Repeating alert: every alertRepeatIntervalMinutes minutes for
         * alertRepeatCount total alerts (the first is the primary alarm).
         */
        private fun scheduleAlertRepeats(context: Context, reminder: Reminder, firstTriggerTime: Long) {
            val pattern = reminder.getRepeatPatternData()
            val intervalMinutes = pattern.alertRepeatIntervalMinutes
            if (intervalMinutes <= 0) return

            val count = pattern.alertRepeatCount
            val reminderJson = reminderToJson(reminder)
            val now = System.currentTimeMillis()

            if (count == 0) {
                // Endless: schedule the first repeat now; each firing chains the next
                val firstRepeat = firstTriggerTime + intervalMinutes * 60_000L
                if (firstRepeat > now) {
                    scheduleRepeatAlarm(
                        context, reminder.id, reminder.content, reminder.content,
                        reminderJson, firstRepeat, 1, -1, intervalMinutes, AlertSetupStore.configJsonFor(context, reminder)
                    )
                }
                return
            }

            if (count <= 1) return
            val times = ReminderDateUtils.repeatAlertTimes(firstTriggerTime, intervalMinutes, count)
            times.forEach { (index, triggerTime) ->
                scheduleRepeatAlarm(
                    context, reminder.id, reminder.content, reminder.content, reminderJson,
                    triggerTime, index,
                    count.coerceAtMost(ReminderDateUtils.MAX_ALERT_REPEATS),
                    intervalMinutes, AlertSetupStore.configJsonFor(context, reminder)
                )
            }
        }

        /**
         * Schedules one repeat alert. For endless repeats (repeatTotal = -1) the
         * receiver chains the next alarm when this one fires.
         */
        private fun scheduleRepeatAlarm(
            context: Context,
            reminderId: Int,
            title: String,
            content: String,
            reminderJson: String,
            triggerTime: Long,
            repeatIndex: Int,
            repeatTotal: Int,
            intervalMinutes: Int,
            alertConfigJson: String
        ) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, NotificationScheduler::class.java).apply {
                putExtra(EXTRA_REMINDER_TITLE, title)
                putExtra(EXTRA_REMINDER_CONTENT, content)
                putExtra(EXTRA_REMINDER_ID, reminderId)
                putExtra(EXTRA_REMINDER_JSON, reminderJson)
                putExtra(EXTRA_TRIGGER_TYPE, "REPEAT_ALERT")
                putExtra(EXTRA_ENABLE_FLASH, true)
                putExtra(EXTRA_ENABLE_SOUND, true)
                putExtra(EXTRA_ENABLE_VIBRATION, true)
                putExtra(EXTRA_ALERT_CONFIG, alertConfigJson)
                putExtra(EXTRA_REPEAT_INDEX, repeatIndex)
                putExtra(EXTRA_REPEAT_TOTAL, repeatTotal)
                putExtra(EXTRA_REPEAT_INTERVAL_MIN, intervalMinutes)
                putExtra(EXTRA_REPEAT_ENDLESS, repeatTotal < 0)
                putExtra(EXTRA_REPEAT_SCHEDULED_AT, triggerTime)
            }

            val requestCode = "${reminderId}_repeat_alert_$repeatIndex".hashCode()
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            try {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    if (!alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                    } else {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                    }
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                }
                android.util.Log.d(
                    "NotificationScheduler",
                    "Repeat alert ${repeatIndex + 1} scheduled at ${java.util.Date(triggerTime)} (endless=${repeatTotal < 0})"
                )
            } catch (e: Exception) {
                android.util.Log.e("NotificationScheduler", "Failed to schedule repeat alert ${repeatIndex + 1}: ${e.message}")
            }
        }

        /**
         * Extra daily alarms in the leadUpDays days before the due date, at the same
         * time of day, so a long-range reminder is not missed.
         */
        private fun scheduleLeadUpAlarms(context: Context, reminder: Reminder) {
            val leadUpDays = reminder.getRepeatPatternData().leadUpDays
            if (leadUpDays <= 0) return

            val zone = java.time.ZoneId.systemDefault()
            val due = java.time.Instant.ofEpochMilli(reminder.reminderTime)
                .atZone(zone)
                .toLocalDateTime()
            val times = ReminderDateUtils.leadUpTimes(due, leadUpDays)

            if (times.isEmpty()) {
                android.util.Log.d("NotificationScheduler", "No future lead-up alarms for reminder ${reminder.id}")
                return
            }

            android.util.Log.d(
                "NotificationScheduler",
                "Scheduling ${times.size} lead-up alarm(s) for reminder ${reminder.id} (leadUpDays=$leadUpDays)"
            )

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val reminderJson = reminderToJson(reminder)

            times.forEach { (daysBefore, localTime) ->
                val triggerTime = localTime.atZone(zone).toInstant().toEpochMilli()

                val intent = Intent(context, NotificationScheduler::class.java).apply {
                    putExtra(EXTRA_REMINDER_TITLE, reminder.content)
                    putExtra(EXTRA_REMINDER_CONTENT, reminder.content)
                    putExtra(EXTRA_REMINDER_ID, reminder.id)
                    putExtra(EXTRA_REMINDER_JSON, reminderJson)
                    putExtra(EXTRA_TRIGGER_TYPE, "DAYS_BEFORE")
                    putExtra(EXTRA_ENABLE_FLASH, true)
                    putExtra(EXTRA_ENABLE_SOUND, true)
                    putExtra(EXTRA_ENABLE_VIBRATION, true)
                    putExtra(EXTRA_ALERT_CONFIG, AlertSetupStore.configJsonFor(context, reminder))
                    putExtra(EXTRA_LEAD_UP_DAYS, daysBefore)
                }

                val requestCode = "${reminder.id}_lead_$daysBefore".hashCode()
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                try {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        if (!alarmManager.canScheduleExactAlarms()) {
                            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                        } else {
                            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                        }
                    } else {
                        alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                    }
                    android.util.Log.d(
                        "NotificationScheduler",
                        "Lead-up alarm in $daysBefore day(s) scheduled at ${java.util.Date(triggerTime)}"
                    )
                } catch (e: Exception) {
                    android.util.Log.e(
                        "NotificationScheduler",
                        "Failed to schedule lead-up alarm in $daysBefore day(s): ${e.message}"
                    )
                }
            }
        }

        /**
         * One-off alarms for checklist item deadlines. Request codes are kept
         * in SharedPreferences per reminder so the next update (or deletion)
         * can cancel every old item even when items were removed/edited.
         */
        private fun scheduleTodoDeadlineAlarms(context: Context, reminder: Reminder) {
            cancelTodoDeadlineAlarms(context, reminder.id)
            val items = reminder.getTodoList()
            if (items.isEmpty()) return

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val now = System.currentTimeMillis()
            val reminderJson = reminderToJson(reminder)
            val prefs = context.getSharedPreferences(TODO_PREFS, Context.MODE_PRIVATE)
            val codes = mutableListOf<String>()

            items.forEach { item ->
                val deadline = item.deadline ?: return@forEach
                if (item.done || deadline <= now) return@forEach
                val code = "${reminder.id}_todo_${item.id}".hashCode()
                codes.add(code.toString())
                val intent = Intent(context, NotificationScheduler::class.java).apply {
                    putExtra(EXTRA_REMINDER_TITLE, item.text)
                    putExtra(EXTRA_REMINDER_CONTENT, item.text)
                    putExtra(EXTRA_REMINDER_ID, reminder.id)
                    putExtra(EXTRA_REMINDER_JSON, reminderJson)
                    putExtra(EXTRA_TRIGGER_TYPE, "TODO_DEADLINE")
                    putExtra(EXTRA_ENABLE_FLASH, true)
                    putExtra(EXTRA_ENABLE_SOUND, true)
                    putExtra(EXTRA_ENABLE_VIBRATION, true)
                    putExtra(EXTRA_ALERT_CONFIG, AlertSetupStore.configJsonFor(context, reminder))
                    putExtra(EXTRA_TODO_DEADLINE, true)
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    code,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                try {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        if (!alarmManager.canScheduleExactAlarms()) {
                            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadline, pendingIntent)
                        } else {
                            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadline, pendingIntent)
                        }
                    } else {
                        alarmManager.setExact(AlarmManager.RTC_WAKEUP, deadline, pendingIntent)
                    }
                    android.util.Log.d(
                        "NotificationScheduler",
                        "Checklist deadline for '${item.text}' scheduled at ${java.util.Date(deadline)}"
                    )
                } catch (e: Exception) {
                    android.util.Log.e(
                        "NotificationScheduler",
                        "Failed to schedule checklist deadline '${item.text}': ${e.message}"
                    )
                }
            }
            prefs.edit().putString("codes_${reminder.id}", codes.joinToString(",")).apply()
        }

        private fun cancelTodoDeadlineAlarms(context: Context, reminderId: Int) {
            val prefs = context.getSharedPreferences(TODO_PREFS, Context.MODE_PRIVATE)
            val raw = prefs.getString("codes_$reminderId", null)
            if (!raw.isNullOrBlank()) {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                raw.split(",").mapNotNull { it.toIntOrNull() }.forEach { code ->
                    val pendingIntent = PendingIntent.getBroadcast(
                        context,
                        code,
                        Intent(context, NotificationScheduler::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    alarmManager.cancel(pendingIntent)
                }
                prefs.edit().remove("codes_$reminderId").apply()
            }
        }

        fun cancelReminder(context: Context, reminderId: Int) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

            // Cancel checklist item deadlines first
            cancelTodoDeadlineAlarms(context, reminderId)
            
            // Cancel multiple potential alarms for this reminder (for different trigger points)
            for (i in 0..10) { // Cancel up to 10 potential trigger points
                val requestCode = "${reminderId}_${i}".hashCode()
                val intent = Intent(context, NotificationScheduler::class.java)
                
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                
                alarmManager.cancel(pendingIntent)
            }
            
            // Cancel lead-up alarms (one per day before the due date)
            for (k in 0..ReminderDateUtils.MAX_LEAD_UP_DAYS) {
                val requestCode = "${reminderId}_lead_$k".hashCode()
                val intent = Intent(context, NotificationScheduler::class.java)
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.cancel(pendingIntent)
            }

            // Cancel the primary and repeat alarms as well
            val extraCodes = mutableListOf("${reminderId}_primary")
            for (i in 0..10) extraCodes.add("${reminderId}_repeat_$i")
            extraCodes.forEach { code ->
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    code.hashCode(),
                    Intent(context, NotificationScheduler::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.cancel(pendingIntent)
            }

            // Cancel any pending repeat-alert alarms
            for (i in 0..ReminderDateUtils.MAX_ALERT_REPEATS) {
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    "${reminderId}_repeat_alert_$i".hashCode(),
                    Intent(context, NotificationScheduler::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.cancel(pendingIntent)
            }

            android.util.Log.d("NotificationScheduler", "Cancelled all alarms for reminder ID: $reminderId")
        }

        /**
         * Stops the repeating alert for [reminderId] from [fromIndex] onward.
         * Called from the alarm screen's "STOP REPEATING" button.
         */
        fun cancelRepeatAlarms(context: Context, reminderId: Int, fromIndex: Int) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            for (i in fromIndex..ReminderDateUtils.MAX_ALERT_REPEATS) {
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    "${reminderId}_repeat_alert_$i".hashCode(),
                    Intent(context, NotificationScheduler::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.cancel(pendingIntent)
            }
            android.util.Log.d(
                "NotificationScheduler",
                "Cancelled repeat alerts for reminder $reminderId from index $fromIndex"
            )
        }

        private fun showNotification(
            context: Context,
            title: String,
            content: String,
            reminderId: Int,
            alertLevel: String? = null,
            repeatIndex: Int = 0,
            repeatTotal: Int = 0,
            repeatIntervalMinutes: Int = 0,
            soundEnabled: Boolean = true,
            alertConfigJson: String = "",
            capturedTab: String? = null
        ) {
            createNotificationChannel(context)
            val channelId = if (soundEnabled) CHANNEL_ID else CHANNEL_ID_SILENT
    
            // Create full-screen intent for AlarmActivity
            val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
                putExtra("alarm_title", title)
                putExtra("alarm_content", content)
                putExtra("reminder_id", reminderId)
                putExtra("alert_level", alertLevel ?: "LOW")
                putExtra("repeat_index", repeatIndex)
                putExtra("repeat_total", repeatTotal)
                putExtra("repeat_interval_min", repeatIntervalMinutes)
                putExtra("alert_config", alertConfigJson)
                if (capturedTab != null) putExtra("captured_category", capturedTab)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
    
            val fullScreenPendingIntent = PendingIntent.getActivity(
                context,
                reminderId,
                alarmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            
            // Also create regular intent for notification tap
            val regularIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                if (capturedTab != null) {
                    putExtra("open_captured_category", capturedTab)
                    putExtra("open_reminder_id", reminderId)
                }
            }
    
            val pendingIntent = PendingIntent.getActivity(
                context,
                reminderId + 1000, // Different code to avoid conflicts
                regularIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
    
            // Use system alarm sound for urgent notifications
            val alarmSoundUri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM)

            // Show the saved place in the notification, with a direct Maps action
            val location = AttachmentLocation.anyLocation(content)
            val cleaned = AttachmentLocation.strip(AttachmentLocation.stripAttachments(content))
            val notificationText = buildString {
                append(cleaned.ifBlank { content })
                if (location != null) {
                    append("\n📍 ")
                    append(
                        String.format(
                            java.util.Locale.US,
                            "%.5f, %.5f",
                            location.first,
                            location.second
                        )
                    )
                }
            }
            
            val notificationBuilder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(notificationText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(notificationText))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setDefaults(NotificationCompat.DEFAULT_LIGHTS) // Only enable lights by default
                .setOngoing(false) // Make sure it's not ongoing
                .setOnlyAlertOnce(false) // Alert every time
                .setWhen(System.currentTimeMillis()) // Show timestamp
                .setShowWhen(true) // Display timestamp
                .setLights(android.graphics.Color.RED, 1000, 1000) // Blink lights
                .apply {
                    if (soundEnabled) {
                        setVibrate(longArrayOf(0, 500, 200, 500))
                        setSound(alarmSoundUri)
                    } else {
                        setSilent(true)
                    }
                }
                .setFullScreenIntent(fullScreenPendingIntent, true) // This should trigger AlarmActivity
                .setPriority(NotificationCompat.PRIORITY_MAX) // Maximum priority
                .setCategory(NotificationCompat.CATEGORY_ALARM) // Use alarm category for higher priority

            if (location != null) {
                val mapPendingIntent = PendingIntent.getActivity(
                    context,
                    reminderId + 7000 + repeatIndex,
                    MapLauncher.mapIntent(location.first, location.second, title),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                notificationBuilder.addAction(
                    R.drawable.ic_notification,
                    "Walk to it",
                    mapPendingIntent
                )
            }

            val notification = notificationBuilder.build()

            val notificationManager = NotificationManagerCompat.from(context)
            
            // Check if we have notification permission
            if (notificationManager.areNotificationsEnabled()) {
                android.util.Log.d("NotificationScheduler", "Notifications are enabled, showing notification")
                try {
                    notificationManager.notify(reminderId, notification)
                    android.util.Log.d("NotificationScheduler", "Notification displayed successfully for reminder: $title")
                } catch (e: Exception) {
                    android.util.Log.e("NotificationScheduler", "Error showing notification: ${e.message}")
                    e.printStackTrace()
                }
            } else {
                android.util.Log.w("NotificationScheduler", "Notifications are DISABLED - cannot show notification")
                // Try to create a system toast as fallback
                try {
                    android.widget.Toast.makeText(context, "Reminder: $title", android.widget.Toast.LENGTH_LONG).show()
                    android.util.Log.d("NotificationScheduler", "Fallback toast displayed")
                } catch (e: Exception) {
                    android.util.Log.e("NotificationScheduler", "Even toast failed: ${e.message}")
                }
            }
        }

        private fun capturedTabFor(category: String?): String? = when (category) {
            "Yahoo Mail" -> "EMAIL"
            "Amazon Returns" -> "RETURNS"
            "Photo OCR" -> "PHOTOS"
            else -> null
        }

        private fun launchAlarmActivity(context: Context, title: String, content: String, reminderId: Int, reminder: Reminder? = null, repeatIndex: Int = 0, repeatTotal: Int = 0, repeatIntervalMinutes: Int = 0, alertConfigJson: String = "", capturedTab: String? = null) {
            try {
                val intent = android.content.Intent(context, AlarmActivity::class.java).apply {
                    putExtra("alarm_title", title)
                    putExtra("alarm_content", content)
                    putExtra("reminder_id", reminderId)
                    putExtra("repeat_index", repeatIndex)
                    putExtra("repeat_total", repeatTotal)
                    putExtra("repeat_interval_min", repeatIntervalMinutes)
                    // Per-reminder Alert style ("With sound" / "Visual only"): the
                    // direct launch path must carry the same config as the
                    // full-screen notification intent, otherwise AlarmActivity
                    // falls back to the global alert level and "With sound" is lost.
                    putExtra("alert_config", alertConfigJson)
                    if (capturedTab != null) putExtra("captured_category", capturedTab)
                    // Pass alert level information
                    reminder?.let {
                        putExtra("alert_level", it.alertLevel)
                    }
                    flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                
                // For Android 11+, use a different approach to start activity from background
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    // Create a pending intent with high priority
                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        reminderId,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    
                    // Try to send the pending intent
                    try {
                        pendingIntent.send()
                        android.util.Log.d("NotificationScheduler", "AlarmActivity launched via PendingIntent for reminder: $title")
                    } catch (e: Exception) {
                        android.util.Log.e("NotificationScheduler", "Failed to send PendingIntent: ${e.message}")
                        // Fallback to regular startActivity
                        context.startActivity(intent)
                        android.util.Log.d("NotificationScheduler", "AlarmActivity launched via fallback for reminder: $title")
                    }
                } else {
                    // For older Android versions, use regular startActivity
                    context.startActivity(intent)
                    android.util.Log.d("NotificationScheduler", "AlarmActivity launched for reminder: $title")
                }
                
                reminder?.let {
                    android.util.Log.d("NotificationScheduler", "Alert level: ${it.alertLevel}")
                }
            } catch (e: Exception) {
                android.util.Log.e("NotificationScheduler", "Failed to launch AlarmActivity: ${e.message}")
                e.printStackTrace()
            }
        }

        private fun createNotificationChannel(context: Context) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val soundAttributes = android.media.AudioAttributes.Builder()
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                    .build()
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Channel for reminder notifications"
                    enableVibration(true)
                    enableLights(true)
                    lightColor = android.graphics.Color.RED
                    setShowBadge(true)
                    setBypassDnd(true) // Bypass Do Not Disturb for reminders
                    setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION), soundAttributes)
                    vibrationPattern = longArrayOf(0, 500, 200, 500)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    importance = NotificationManager.IMPORTANCE_HIGH
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        setBypassDnd(true)
                        enableLights(true)
                        enableVibration(true)
                        lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    }
                }

                // Separate quiet channel for the per-reminder "Visual only" Alert style.
                val silentChannel = NotificationChannel(
                    CHANNEL_ID_SILENT,
                    CHANNEL_NAME_SILENT,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Visual-only reminder alerts (no sound or vibration)"
                    enableVibration(false)
                    enableLights(true)
                    lightColor = android.graphics.Color.RED
                    setShowBadge(true)
                    setBypassDnd(true)
                    setSound(null, null)
                    vibrationPattern = null
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    importance = NotificationManager.IMPORTANCE_HIGH
                }

                val notificationManager = context.getSystemService(NotificationManager::class.java)
                listOf(channel to CHANNEL_ID, silentChannel to CHANNEL_ID_SILENT).forEach { (ch, id) ->
                    if (notificationManager.getNotificationChannel(id) != null) {
                        android.util.Log.d("NotificationScheduler", "Updating existing notification channel $id")
                        notificationManager.deleteNotificationChannel(id)
                    }
                    notificationManager.createNotificationChannel(ch)
                }
                android.util.Log.d("NotificationScheduler", "Notification channels created/updated with HIGH importance")

                val createdChannel = notificationManager.getNotificationChannel(CHANNEL_ID)
                if (createdChannel != null) {
                    android.util.Log.d("NotificationScheduler", "Channel verification - Importance: ${createdChannel.importance}, BypassDND: ${createdChannel.canBypassDnd()}")
                } else {
                    android.util.Log.e("NotificationScheduler", "Failed to create notification channel!")
                }
            }
        }
        
        /**
         * Convert Reminder object to JSON string for passing in Intent
         */
        private fun reminderToJson(reminder: Reminder): String {
            return try {
                JSONObject().apply {
                    // v2: carries the fields needed to resolve the live alert
                    // setup at fire time (alertSetupId / alertConfig / captured).
                    put("v", 2)
                    put("id", reminder.id)
                    put("content", reminder.content)
                    put("category", reminder.category)
                    put("importance", reminder.importance)
                    put("reminderTime", reminder.reminderTime)
                    put("whenDay", reminder.whenDay ?: "")
                    put("whenTime", reminder.whenTime ?: "")
                    put("repeatType", reminder.repeatType)
                    put("repeatInterval", reminder.repeatInterval)
                    put("alertLevel", reminder.alertLevel)
                    put("createdAt", reminder.createdAt)
                    put("isCaptured", reminder.isCaptured)
                    put("alertSetupId", reminder.alertSetupId ?: "")
                    put("alertConfig", reminder.alertConfig ?: "")
                }.toString()
            } catch (e: JSONException) {
                ""
            }
        }
        
        /**
         * Test function to trigger alarm immediately (for debugging)
         */
        fun testAlarm(context: Context) {
            android.util.Log.d("NotificationScheduler", "Testing alarm with immediate trigger")
            
            // Test 1: Direct flash trigger (immediate)
            android.util.Log.d("NotificationScheduler", "Testing direct flash trigger")
            ScreenFlashManager.triggerFlash(
                context = context,
                flashColor = androidx.compose.ui.graphics.Color.Red,
                flashDurationMs = 800,
                flashCount = 8,
                intervalMs = 150,
                playSound = false,
                vibrate = false
            )
            
            // Test 2: Vibration trigger
            android.util.Log.d("NotificationScheduler", "Testing vibration trigger")
            ScreenFlashManager.triggerVibration(context, longArrayOf(0, 200, 100, 200, 100, 200))
            
            // Test 3: Sound trigger
            android.util.Log.d("NotificationScheduler", "Testing sound trigger")
            ScreenFlashManager.triggerSound(context)
            
            // Test 4: Also schedule a quick alarm (2 seconds from now) to test alarm system
            android.util.Log.d("NotificationScheduler", "Testing scheduled alarm (2 seconds from now)")
            val triggerPointsJson = org.json.JSONArray().apply {
                put(org.json.JSONObject().apply {
                    put("type", "AT_DUE_TIME")
                    put("value", 0)
                    put("customOffsetMs", 0)
                    put("enableFlash", true)
                    put("enableSound", true)
                    put("enableVibration", true)
                })
            }.toString()
            
            val testReminder = Reminder(
                id = 999999,
                content = "Test Screen Flash - Scheduled",
                category = "test",
                importance = 5,
                reminderTime = System.currentTimeMillis() + 2000, // 2 seconds from now
                whenDay = null,
                whenTime = null,
                repeatType = "none",
                repeatInterval = 0,
                createdAt = System.currentTimeMillis(),
                triggerPoints = triggerPointsJson
            )
            
            scheduleReminder(context, testReminder)
        }

        /**
         * Parse Reminder object from JSON string
         */
        private fun parseReminderFromJson(json: String): Reminder {
            return try {
                val jsonObject = JSONObject(json)
                Reminder(
                    id = jsonObject.getInt("id"),
                    content = jsonObject.getString("content"),
                    category = jsonObject.getString("category"),
                    importance = jsonObject.getInt("importance"),
                    reminderTime = jsonObject.getLong("reminderTime"),
                    whenDay = jsonObject.getString("whenDay").takeIf { it.isNotEmpty() },
                    whenTime = jsonObject.getString("whenTime").takeIf { it.isNotEmpty() },
                    repeatType = jsonObject.getString("repeatType"),
                    repeatInterval = jsonObject.getInt("repeatInterval"),
                    alertLevel = jsonObject.optString("alertLevel", "LOW"),
                    createdAt = jsonObject.getLong("createdAt"),
                    isCaptured = jsonObject.optBoolean("isCaptured", false),
                    alertSetupId = jsonObject.optString("alertSetupId", "").takeIf { it.isNotBlank() },
                    alertConfig = jsonObject.optString("alertConfig", "").takeIf { it.isNotBlank() }
                )
            } catch (e: JSONException) {
                throw IllegalArgumentException("Invalid reminder JSON format", e)
            }
        }
    }
}
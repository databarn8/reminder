package com.reminder.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminder.app.ui.theme.ReminderAppTheme
import com.reminder.app.data.AlertLevel
import com.reminder.app.data.AlertLevelConfig
import com.reminder.app.data.AlertLevelOption
import com.reminder.app.data.AlertConfig
import com.reminder.app.data.VibrationConfig
import com.reminder.app.data.VibrationPattern
import com.reminder.app.data.SoundConfig
import com.reminder.app.data.SoundType
import com.reminder.app.utils.ScreenFlashManager
import com.reminder.app.utils.ScreenFlashOverlay
import com.reminder.app.utils.AlertAppearance
import com.reminder.app.utils.EmailAlertReminderContent
import com.reminder.app.utils.ReminderSounds
import com.reminder.app.data.Reminder
import com.reminder.app.data.ReminderDatabase
import com.reminder.app.utils.NotificationScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.reminder.app.utils.MeetingModeManager
import com.reminder.app.utils.AttachmentLocation
import com.reminder.app.utils.MapLauncher
import com.reminder.app.R
import kotlinx.coroutines.delay
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput

class AlarmActivity : ComponentActivity() {
    
    private var mediaPlayer: MediaPlayer? = null
    private var handler: Handler? = null
    private var capturedTab: String? = null
    private var isAlarmDismissed = false
    private var alarmCount = 0
    private val maxAlarms = 5
    private var isReleased = false
    private var isActivityInitialized = false
    private var shouldStopSound = false
    private var currentRingtone: android.media.Ringtone? = null
    private var soundPlaybackRunnable: Runnable? = null
    
    // Add static flag to coordinate sound stopping across instances
    companion object {
        private var globalSoundStopRequested = false
        private var activeMediaPlayer: MediaPlayer? = null
        private var activeRingtone: android.media.Ringtone? = null
        private var activeHandler: Handler? = null
        private var activeSoundRunnable: Runnable? = null
        
        // Global sound stop method that can be called from anywhere
        fun stopAllSoundsGlobally() {
            android.util.Log.d("AlarmActivity", "=== GLOBAL SOUND STOP REQUESTED ===")
            globalSoundStopRequested = true
            stopActiveSounds()
            android.util.Log.d("AlarmActivity", "=== GLOBAL SOUND STOP COMPLETED ===")
        }

        /**
         * Stops whatever is currently playing without marking the alarm as
         * stopped. playAlarmSound() needs this before starting the new sound:
         * calling stopAllSoundsGlobally() there set the stop flag and made the
         * sound play only once (or not at all) and suppressed every repeat.
         */
        private fun stopActiveSounds() {
            // Stop active media player
            activeMediaPlayer?.let { player ->
                try {
                    player.stop()
                    android.util.Log.d("AlarmActivity", "Global: Media player STOPPED")
                    player.release()
                    android.util.Log.d("AlarmActivity", "Global: Media player RELEASED")
                } catch (e: Exception) {
                    android.util.Log.e("AlarmActivity", "Global: Error stopping media player: ${e.message}")
                }
            }
            activeMediaPlayer = null

            // Stop active ringtone
            activeRingtone?.let { ringtone ->
                try {
                    ringtone.stop()
                    android.util.Log.d("AlarmActivity", "Global: Ringtone STOPPED")
                } catch (e: Exception) {
                    android.util.Log.e("AlarmActivity", "Global: Error stopping ringtone: ${e.message}")
                }
            }
            activeRingtone = null

            // Clear all pending callbacks
            activeHandler?.let { handler ->
                handler.removeCallbacksAndMessages(null)
                android.util.Log.d("AlarmActivity", "Global: All callbacks cleared")
            }
            activeHandler = null
            activeSoundRunnable = null

            // Also stop ScreenFlashManager sounds
            try {
                ScreenFlashManager.stopAllSounds()
                android.util.Log.d("AlarmActivity", "Global: ScreenFlashManager sounds stopped")
            } catch (e: Exception) {
                android.util.Log.e("AlarmActivity", "Global: Error stopping ScreenFlashManager sounds: ${e.message}")
            }
        }
        
        // Reset global state when new alarm starts
        fun resetGlobalSoundState() {
            globalSoundStopRequested = false
            android.util.Log.d("AlarmActivity", "Global sound state reset")
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Set flags to show alarm over lock screen
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        
        var title = intent.getStringExtra("alarm_title") ?: "Reminder"
        var content = intent.getStringExtra("alarm_content") ?: "Your reminder is due!"
        val alertLevelString = intent.getStringExtra("alert_level") ?: "LOW"
        val alertLevel = try {
            AlertLevel.valueOf(alertLevelString)
        } catch (e: Exception) {
            AlertLevel.LOW
        }

        val reminderId = intent.getIntExtra("reminder_id", -1)
        val repeatIndex = intent.getIntExtra("repeat_index", 0)
        val repeatTotal = intent.getIntExtra("repeat_total", 0)
        val repeatIntervalMin = intent.getIntExtra("repeat_interval_min", 0)
        capturedTab = intent.getStringExtra("captured_category")
            ?: if (content.startsWith("Email:") || content.startsWith("New email from ")) "EMAIL" else null
        
        // Check if this is a test sound stop request
        val isTestSoundStop = intent.getBooleanExtra("TEST_SOUND_STOP", false)
        if (isTestSoundStop) {
            android.util.Log.d("AlarmActivity", "=== TEST SOUND STOP REQUEST DETECTED ===")
            title = "DEBUG TEST"
            content = "Testing sound stop functionality"
        }
        
        // Check meeting mode and adjust content
        val meetingModeManager = MeetingModeManager.getInstance(this)
        val isMeetingMode = meetingModeManager.isMeetingModeEnabled()
        
        // Always truncate to first 100 words for flash and notification (enhanced for note-taking)
        content = truncateToFirst100Words(content)
        android.util.Log.d("AlarmActivity", "Content truncated to first 100 words: $content")
        
        // Load alert level config
        val alertLevelConfig = loadAlertLevelConfig(this)
        
        // Per-reminder alert style (sound on/off) overrides the global level config
        val alertConfigJson = intent.getStringExtra("alert_config")
        val alertConfig = alertConfigJson
            ?.takeIf { it.isNotBlank() }
            ?.let { AlertConfig.fromJson(it) }
            ?: getAlertConfigForLevel(alertLevelConfig, alertLevel)
        val configuredAlertColor = AlertAppearance.colorForKey(alertConfig.flashColor)
        val alertFlashColor = configuredAlertColor ?: AlertAppearance.defaultFlashColor(alertLevel)
        val alertBackgroundColor = configuredAlertColor ?: AlertAppearance.defaultAlertBackground(alertLevel)
        val alertFlashSize = AlertAppearance.normalizeSize(alertConfig.flashSize)
        if (!alertConfig.flashEnabled && !alertConfig.sound.enabled) {
            // Both visual flash and sound are disabled: no alert interruption.
            finish()
            return
        }
        handler = Handler(Looper.getMainLooper())
        if (!alertConfig.flashEnabled) {
            // Sound-only alert: play the configured sound, show no visual window.
            startRepeatingAlarm(alertConfig, alertLevel, reminderId)
            handler?.postDelayed({
                if (!isAlarmDismissed) {
                    isAlarmDismissed = true
                    stopAlarmSoundOnly()
                    finish()
                }
            }, 5000L)
            return
        }
        
        setContent {
            ReminderAppTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    AlarmScreen(
                        title = title,
                        content = content,
                        alertLevel = alertLevel,
                        alertConfig = alertConfig,
                        onDismiss = {
                            if (capturedTab == "EMAIL") deleteEmailReminderAndDismiss(reminderId)
                            else dismissAlarm()
                        },
                        onStopSound = {
                            if (isTestSoundStop) {
                                android.util.Log.d("AlarmActivity", "=== TEST STOP SOUND TRIGGERED FROM UI ===")
                            }
                            stopAlarmSoundOnly()
                        },
                        alarmCount = alarmCount,
                        maxAlarms = maxAlarms,
                        repeatIndex = repeatIndex,
                        repeatTotal = repeatTotal,
                        repeatIntervalMinutes = repeatIntervalMin,
                        onStopRepeating = { stopRepeatingAlerts(reminderId, repeatIndex) },
                        alertBackgroundColor = alertBackgroundColor,
                        flashColor = alertFlashColor,
                        flashSize = alertFlashSize,
                        simpleEmail = capturedTab == "EMAIL"
                    )
                    // Draw the flash over the alarm screen too; previously it only
                    // lived in MainActivity and relied on the overlay permission.
                    ScreenFlashOverlay()
                }
            }
        }
        
        // Start repeating alarm
        if (!isTestSoundStop) {
            startRepeatingAlarm(alertConfig, alertLevel, reminderId)
        } else {
            android.util.Log.d("AlarmActivity", "=== SKIPPING ALARM START FOR TEST ===")
        }
        
        // REMOVED: Don't schedule repeat alarms from AlarmActivity
        // This was causing the 4x repetition issue
        // Repeat alarms are now handled by NotificationScheduler.scheduleRepeatAlarms()
        // which is called when reminders are first created
    }
    
    private fun startRepeatingAlarm(alertConfig: AlertConfig, alertLevel: AlertLevel, reminderId: Int = -1) {
        if (isAlarmDismissed) return
        
        // Reset global sound state for new alarm
        resetGlobalSoundState()
        
        // Check meeting mode settings
        val meetingModeManager = MeetingModeManager.getInstance(this)
        val isMeetingMode = meetingModeManager.isMeetingModeEnabled()
        
        // Apply alert configuration based on meeting mode
        if (alertConfig.vibration.enabled && meetingModeManager.shouldEnableVibration()) {
            triggerVibration(alertConfig.vibration)
        }
        
        if (alertConfig.sound.enabled && meetingModeManager.shouldEnableSound()) {
            // Use individual alert level sound repeat count instead of global setting
            val soundTimes = alertConfig.sound.repeatCount
            playAlarmSound(alertConfig.sound, alertLevel, soundTimes)
        }
        
        // Only trigger screen flash if enabled and not in meeting mode
        if (alertConfig.flashEnabled && meetingModeManager.shouldEnableFlash()) {
            triggerScreenFlash(alertConfig, alertLevel)
        }
        
        // Always cancel notification to avoid confusion when alarm is active
        try {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            // The scheduler posts with the reminder id; older code also used 0.
            if (reminderId >= 0) notificationManager.cancel(reminderId)
            notificationManager.cancel(0)
            android.util.Log.d("AlarmActivity", "Cancelled notification to avoid confusion with alarm screen")
        } catch (e: Exception) {
            android.util.Log.e("AlarmActivity", "Error cancelling notification: ${e.message}")
        }
        
        android.util.Log.d("AlarmActivity", "Alarm started - Meeting mode: $isMeetingMode")
        
        alarmCount = 1 // Set to 1 since this is a single alarm for this reminder
        
        // Don't schedule next alarm - this should be a single alarm per reminder
        // The repetition should only happen for recurring reminders (daily, weekly, etc.)
        // which is handled by the scheduleNextRepeatOccurrence function
    }
    
    private fun triggerVibration(vibrationConfig: VibrationConfig) {
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val effect = when (vibrationConfig.pattern) {
                    VibrationPattern.SINGLE -> android.os.VibrationEffect.createOneShot(200, android.os.VibrationEffect.DEFAULT_AMPLITUDE)
                    VibrationPattern.DOUBLE -> android.os.VibrationEffect.createWaveform(longArrayOf(200, 100, 200), intArrayOf(android.os.VibrationEffect.DEFAULT_AMPLITUDE, 0, android.os.VibrationEffect.DEFAULT_AMPLITUDE), -1)
                    VibrationPattern.TRIPLE -> android.os.VibrationEffect.createWaveform(longArrayOf(200, 100, 200, 100, 200), intArrayOf(android.os.VibrationEffect.DEFAULT_AMPLITUDE, 0, android.os.VibrationEffect.DEFAULT_AMPLITUDE, 0, android.os.VibrationEffect.DEFAULT_AMPLITUDE), -1)
                    VibrationPattern.LONG -> android.os.VibrationEffect.createOneShot(500, android.os.VibrationEffect.DEFAULT_AMPLITUDE)
                    VibrationPattern.PULSE -> android.os.VibrationEffect.createWaveform(longArrayOf(200, 100, 200, 100, 200, 100, 200), intArrayOf(android.os.VibrationEffect.DEFAULT_AMPLITUDE, 0, android.os.VibrationEffect.DEFAULT_AMPLITUDE, 0, android.os.VibrationEffect.DEFAULT_AMPLITUDE, 0, android.os.VibrationEffect.DEFAULT_AMPLITUDE), -1)
                    else -> android.os.VibrationEffect.createOneShot(200, android.os.VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrator.vibrate(effect)
            } else {
                vibrator.vibrate(200)
            }
        } catch (e: Exception) {
            android.util.Log.e("AlarmActivity", "Vibration failed: ${e.message}")
        }
    }
    
    private fun triggerScreenFlash(alertConfig: AlertConfig, alertLevel: AlertLevel) {
        try {
            if (!alertConfig.flashEnabled) return
            val flashColor = AlertAppearance.resolveFlashColor(alertConfig.flashColor, alertLevel)
            val flashSize = AlertAppearance.normalizeSize(alertConfig.flashSize)
            
            android.util.Log.d("AlarmActivity", "Triggering flash for $alertLevel color=$flashColor size=$flashSize")
            
            // Visual flash only here: AlarmActivity already plays the configured
            // sound and vibration, so do not add ScreenFlashManager's default
            // notification sound/vibration (which ignored "Visual only").
            ScreenFlashManager.triggerFlash(
                this,
                flashColor,
                350,
                5,
                150,
                playSound = false,
                vibrate = false,
                flashSize = flashSize
            )
        } catch (e: Exception) {
            android.util.Log.e("AlarmActivity", "Screen flash failed: ${e.message}")
        }
    }
    
    private fun playAlarmSound(soundConfig: SoundConfig, alertLevel: AlertLevel, soundTimes: Int = 2) {
        try {
            // Check if global stop was requested
            if (globalSoundStopRequested) {
                android.util.Log.d("AlarmActivity", "Global sound stop requested, skipping sound playback")
                return
            }
            
            // Stop any existing sound first, without flipping the stop flag.
            stopActiveSounds()
            
            // First try to use the configured sound type
            val alarmUri = if (soundConfig.enabled) {
                val soundResourceId = ReminderSounds.rawResFor(soundConfig.type, alertLevel)
                try {
                    android.net.Uri.parse("android.resource://${packageName}/$soundResourceId")
                } catch (e: Exception) {
                    android.util.Log.e("AlarmActivity", "Could not load sound for ${soundConfig.type}: ${e.message}")
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                }
            } else {
                // Sound disabled, use fallback based on alert level
                val soundResourceId = ReminderSounds.rawResFor(SoundType.GENTLE, alertLevel)
                try {
                    android.net.Uri.parse("android.resource://${packageName}/$soundResourceId")
                } catch (e: Exception) {
                    android.util.Log.e("AlarmActivity", "Could not load custom sound: ${e.message}")
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                }
            }
            
            mediaPlayer = MediaPlayer().apply {
                setDataSource(applicationContext, alarmUri)
                isLooping = false
                setAudioStreamType(AudioManager.STREAM_ALARM)
                setVolume(soundConfig.volume, soundConfig.volume)
                prepare()
                start()
                
                // Store in global variables
                activeMediaPlayer = this
                activeHandler = handler
                
                android.util.Log.d("AlarmActivity", "Playing custom sound for $alertLevel: $alarmUri")
                
                // Play sound multiple times based on soundTimes setting
                playSoundMultipleTimes(this@AlarmActivity, alarmUri, soundConfig.volume, soundTimes)
            }
        } catch (e: Exception) {
            // Fallback to system sound
            try {
                val ringtone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                currentRingtone = ringtone
                activeRingtone = ringtone  // Store in global variable
                ringtone?.play()
                
                android.util.Log.e("AlarmActivity", "Fallback to system alarm sound: ${e.message}")
                
                // Play ringtone multiple times
                playRingtoneMultipleTimes(ringtone, soundTimes)
            } catch (e2: Exception) {
                android.util.Log.e("AlarmActivity", "Could not play alarm sound: ${e2.message}")
            }
        }
    }
    
    private fun playSoundMultipleTimes(context: Context, uri: android.net.Uri, volume: Float, times: Int) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(context, uri)
                isLooping = false
                setAudioStreamType(AudioManager.STREAM_ALARM)
                setVolume(volume, volume)
                prepare()
                
                // Store in global variables
                activeMediaPlayer = this
                activeHandler = handler
                
                var currentPlayCount = 0
                
                setOnCompletionListener {
                    // Check if global stop was requested
                    if (globalSoundStopRequested) {
                        android.util.Log.d("AlarmActivity", "Global stop requested, not replaying sound")
                        release()
                        isReleased = true
                        return@setOnCompletionListener
                    }
                    
                    currentPlayCount++
                    if (currentPlayCount < times) {
                        // Play again after a short delay
                        val runnable = Runnable {
                            try {
                                if (!globalSoundStopRequested) {
                                    start()
                                    android.util.Log.d("AlarmActivity", "Replaying sound, play ${currentPlayCount + 1}/$times")
                                }
                            } catch (e: Exception) {
                                android.util.Log.e("AlarmActivity", "Error replaying sound: ${e.message}")
                            }
                        }
                        activeSoundRunnable = runnable
                        handler?.postDelayed(runnable, 1000) // 1 second delay between plays
                    } else {
                        // All plays completed
                        release()
                        isReleased = true
                        activeMediaPlayer = null
                        android.util.Log.d("AlarmActivity", "All sound plays completed")
                    }
                }
                
                start()
                android.util.Log.d("AlarmActivity", "Playing sound $times times, current play: ${currentPlayCount + 1}")
            }
        } catch (e: Exception) {
            android.util.Log.e("AlarmActivity", "Error playing sound multiple times: ${e.message}")
        }
    }
    
    private fun playRingtoneMultipleTimes(ringtone: android.media.Ringtone?, times: Int) {
        try {
            var currentPlayCount = 0
            
            fun playNext() {
                // Check if global stop was requested
                if (globalSoundStopRequested) {
                    android.util.Log.d("AlarmActivity", "Global stop requested, not replaying ringtone")
                    return
                }
                
                if (currentPlayCount < times && ringtone != null && !shouldStopSound) {
                    currentPlayCount++
                    ringtone.play()
                    android.util.Log.d("AlarmActivity", "Playing ringtone $times times, current play: $currentPlayCount")
                    
                    // Schedule next play after current sound finishes (approximate)
                    val runnable = Runnable { playNext() }
                    soundPlaybackRunnable = runnable
                    activeSoundRunnable = runnable
                    handler?.postDelayed(runnable, 2000) // 2 seconds between plays
                }
            }
            
            playNext()
        } catch (e: Exception) {
            android.util.Log.e("AlarmActivity", "Error playing ringtone multiple times: ${e.message}")
        }
    }
    
    private fun truncateToFirst100Words(text: String): String {
        val words = text.split(" ").take(100)
        return if (words.size < 100) {
            text
        } else {
            "${words.joinToString(" ")}..."
        }
    }
    
    private fun stopAlarmSoundOnly() {
        try {
            android.util.Log.d("AlarmActivity", "=== STOP SOUND CALLED ===")
            android.util.Log.d("AlarmActivity", "Stopping alarm sound only")
            
            // Use global sound stop method for comprehensive stopping
            stopAllSoundsGlobally()
            
            // Also clear local references
            soundPlaybackRunnable = null
            mediaPlayer = null
            currentRingtone = null
            isReleased = true
            
        } catch (e: Exception) {
            android.util.Log.e("AlarmActivity", "Error stopping alarm sound: ${e.message}")
        }
        
        android.util.Log.d("AlarmActivity", "=== SOUND STOP COMPLETED ===")
        android.util.Log.d("AlarmActivity", "Final state - mediaPlayer: ${mediaPlayer != null}, ringtone: ${currentRingtone != null}")
    }
    
    private fun deleteEmailReminderAndDismiss(reminderId: Int) {
        if (reminderId >= 0) {
            try {
                NotificationScheduler.cancelReminder(applicationContext, reminderId)
            } catch (e: Exception) {
                android.util.Log.e("AlarmActivity", "Could not cancel email reminder alarms: ${e.message}")
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ReminderDatabase.getDatabase(applicationContext).reminderDao()
                        .deleteReminderById(reminderId)
                } catch (e: Exception) {
                    android.util.Log.e("AlarmActivity", "Could not delete email reminder: ${e.message}")
                }
            }
        }
        dismissAlarm()
    }

    private fun dismissAlarm() {
        isAlarmDismissed = true
        shouldStopSound = true
        
        // Clear the alarm handling state
        val prefs = this.getSharedPreferences("alarm_activity_state", Context.MODE_PRIVATE)
        prefs.edit().remove("current_handling_id").apply()
        
        // Stop sound using the same method as stopAlarmSoundOnly
        stopAlarmSoundOnly()
        
        // Captured (email/photo) reminders open their category page after handling
        val tab = capturedTab
        if (!tab.isNullOrBlank()) {
            try {
                val openIntent = Intent(this, com.reminder.app.MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra("open_captured_category", tab)
                }
                startActivity(openIntent)
            } catch (e: Exception) {
                android.util.Log.e("AlarmActivity", "Could not open captured page: ${e.message}")
            }
        }
        
        // Finish activity
        finish()
    }

    /** Cancels the remaining repeats for this reminder ("STOP REPEATING"). */
    private fun stopRepeatingAlerts(reminderId: Int, currentIndex: Int) {
        if (reminderId < 0) return
        NotificationScheduler.cancelRepeatAlarms(this, reminderId, currentIndex + 1)
        android.util.Log.d(
            "AlarmActivity",
            "Stopped repeating alerts for reminder $reminderId from index ${currentIndex + 1}"
        )
    }
    
    override fun onDestroy() {
        super.onDestroy()
        // Stop all sounds when activity is destroyed
        stopAllSoundsGlobally()
    }
    
    
    override fun onBackPressed() {
        // Handle back button as dismiss
        dismissAlarm()
    }
    
    // Test function for adb debugging
    private fun testSoundStop() {
        android.util.Log.d("AlarmActivity", "=== TEST SOUND STOP TRIGGERED ===")
        stopAlarmSoundOnly()
    }
}

@Composable
fun AlarmScreen(
    title: String,
    content: String,
    alertLevel: AlertLevel,
    alertConfig: AlertConfig,
    onDismiss: () -> Unit,
    onStopSound: () -> Unit,
    alarmCount: Int,
    maxAlarms: Int,
    repeatIndex: Int = 0,
    repeatTotal: Int = 0,
    repeatIntervalMinutes: Int = 0,
    onStopRepeating: () -> Unit = {},
    alertBackgroundColor: Color = Color(0xFFFFA500),
    flashColor: Color = Color(0xFFFFFF00),
    flashSize: String = AlertAppearance.SIZE_FULL,
    simpleEmail: Boolean = false
) {
    val context = LocalContext.current
    var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }
    var repeatsStopped by remember { mutableStateOf(false) }
    // Keeps the STOP SOUND button visibly marked as pressed/stopped after the
    // user has stopped the sound, instead of looking unchanged.
    var soundStopped by remember { mutableStateOf(false) }
    fun stopSoundAndMark() {
        if (!soundStopped) {
            soundStopped = true
            onStopSound()
        }
    }
    val repeatEndless = repeatTotal < 0
    val repeatRemaining = if (repeatsStopped) 0 else (repeatTotal - (repeatIndex + 1)).coerceAtLeast(0)
    
    // Sound times will come from alertConfig.sound.repeatCount, not global preferences
    var soundTimes by remember { mutableStateOf(alertConfig.sound.repeatCount) }
    LaunchedEffect(alertConfig.sound.repeatCount) {
        soundTimes = alertConfig.sound.repeatCount
    }
    
    // Update time every second
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            currentTime = System.currentTimeMillis()
        }
    }
    
    val timeString = java.text.SimpleDateFormat("hh:mm:ss a", java.util.Locale.getDefault()).format(java.util.Date(currentTime))
    
    val backgroundColor = alertBackgroundColor
    val normalizedFlashSize = AlertAppearance.normalizeSize(flashSize)
    if (simpleEmail) {
        SimpleEmailAlert(
            content = content,
            color = flashColor,
            fullColor = backgroundColor,
            sizeKey = normalizedFlashSize,
            onDelete = onDismiss
        )
        return
    }
    if (normalizedFlashSize != AlertAppearance.SIZE_FULL) {
        CompactAlarmAlert(
            title = title,
            content = content,
            color = flashColor,
            sizeKey = normalizedFlashSize,
            timeString = timeString,
            soundStopped = soundStopped,
            onStopSound = { stopSoundAndMark() },
            onDismiss = onDismiss,
            repeatEndless = repeatEndless,
            repeatRemaining = repeatRemaining,
            repeatIndex = repeatIndex,
            repeatTotal = repeatTotal,
            repeatIntervalMinutes = repeatIntervalMinutes,
            repeatsStopped = repeatsStopped,
            onStopRepeatingClick = {
                onStopRepeating()
                repeatsStopped = true
            }
        )
        return
    }
    val onBackground = AlertAppearance.contrastColor(backgroundColor)
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .padding(24.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { _ ->
                        android.util.Log.d("AlarmActivity", "=== SCREEN TOUCHED (POINTER INPUT) - CALLING STOP SOUND ===")
                        stopSoundAndMark()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    android.util.Log.d("AlarmActivity", "=== CARD CLICKED - CALLING STOP SOUND ===")
                    stopSoundAndMark()
                },
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // Current time
                Text(
                    text = timeString,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = backgroundColor,
                    textAlign = TextAlign.Center
                )
                
                // Alarm icon and level
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "⏰",
                        fontSize = 48.sp
                    )
                    Text(
                        text = "$alertLevel Level Alert",
                        fontSize = 16.sp,
                        color = Color.Gray,
                        fontWeight = FontWeight.Medium
                    )
                }
                
                // Reminder title
                Text(
                    text = title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    textAlign = TextAlign.Center
                )
                
                // Reminder content
                Text(
                    text = content,
                    fontSize = 18.sp,
                    color = Color.DarkGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                
                // Walk to a location captured with a photo, if present
                val savedLocation = remember(content) { AttachmentLocation.anyLocation(content) }
                if (savedLocation != null) {
                    OutlinedButton(
                        onClick = {
                            MapLauncher.walkTo(
                                context,
                                savedLocation.first,
                                savedLocation.second,
                                title
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
                    ) {
                        Text("🧭 WALK TO IT", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Dismiss button
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = backgroundColor,
                        contentColor = onBackground
                    )
                ) {
                    Icon(
                        Icons.Default.Stop,
                        contentDescription = "Stop Alarm",
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "DISMISS ALARM",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Repeating alert status and stop control
                if (repeatEndless || repeatTotal > 1) {
                    val status = when {
                        repeatsStopped -> "repeats stopped"
                        repeatEndless -> "repeating every ${repeatIntervalMinutes} min until you stop"
                        repeatRemaining > 0 -> "$repeatRemaining more to come"
                        repeatIndex + 1 >= repeatTotal -> "last alert"
                        else -> ""
                    }
                    Text(
                        text = if (repeatEndless) {
                            "Alert ${repeatIndex + 1} · $status"
                        } else {
                            "Alert ${repeatIndex + 1} of $repeatTotal · $status"
                        },
                        fontSize = 13.sp,
                        color = Color.Gray,
                        textAlign = TextAlign.Center
                    )
                    if (!repeatsStopped && (repeatEndless || repeatRemaining > 0)) {
                        OutlinedButton(
                            onClick = {
                                onStopRepeating()
                                repeatsStopped = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
                        ) {
                            Text("STOP REPEATING", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Stop Sound Only button (for when user wants to stop sound but keep alarm visible)
                Button(
                    onClick = {
                        // Just stop the sound without dismissing the alarm
                        android.util.Log.d("AlarmActivity", "=== STOP SOUND BUTTON PRESSED - CALLING STOP SOUND ===")
                        stopSoundAndMark()
                    },
                    enabled = !soundStopped,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp), // Made button taller for easier tapping
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Black, // Changed to black for high contrast
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFF2E7D32), // stopped state = green
                        disabledContentColor = Color.White
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp) // Added elevation for better visibility
                ) {
                    Icon(
                        imageVector = if (soundStopped) Icons.Default.Check else Icons.Default.Stop,
                        contentDescription = if (soundStopped) "Sound Stopped" else "Stop Sound",
                        modifier = Modifier.size(24.dp) // Made icon larger
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (soundStopped) "✓ SOUND STOPPED" else "STOP SOUND",
                        fontSize = 18.sp, // Made text larger
                        fontWeight = FontWeight.Bold
                    )
                }
                
                
                // Sound Duration Display
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color.White
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Sound Times: ${soundTimes}x",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        
                        Spacer(modifier = Modifier.height(4.dp))
                        
                        Text(
                            text = "Individual setting for ${alertLevel.name.lowercase()} level",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                
                // Instructions
                Text(
                    text = "Tap DISMISS to stop this reminder alarm",
                    fontSize = 14.sp,
                    color = Color.Gray,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        }
    } // Close main Box
}

/**
 * Small / one-third-screen alert card for work-friendly alerts. The rest of
 * the screen stays transparent so the underlying app remains visible.
 */
@Composable
private fun CompactAlarmAlert(
    title: String,
    content: String,
    color: Color,
    sizeKey: String,
    timeString: String,
    soundStopped: Boolean,
    onStopSound: () -> Unit,
    onDismiss: () -> Unit,
    repeatEndless: Boolean,
    repeatRemaining: Int,
    repeatIndex: Int,
    repeatTotal: Int,
    repeatIntervalMinutes: Int,
    repeatsStopped: Boolean,
    onStopRepeatingClick: () -> Unit
) {
    val tiny = AlertAppearance.normalizeSize(sizeKey) == AlertAppearance.SIZE_TINY
    val onColor = AlertAppearance.contrastColor(color)
    val shape = RoundedCornerShape(if (tiny) 14.dp else 18.dp)
    val hasRepeat = (repeatEndless || repeatRemaining > 0) && !repeatsStopped

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (tiny) 0.06f else 0.25f)),
        contentAlignment = if (tiny) Alignment.TopCenter else Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (tiny) {
                        Modifier
                            .padding(top = 36.dp, start = 14.dp, end = 14.dp)
                            .widthIn(max = 240.dp)
                            .fillMaxWidth()
                    } else {
                        Modifier
                            .padding(horizontal = 8.dp)
                            .fillMaxWidth()
                            .fillMaxHeight(0.34f)
                    }
                )
                .background(color, shape)
                .padding(if (tiny) 8.dp else 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if (tiny) 1.dp else 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "⏰ $timeString",
                        color = onColor,
                        fontSize = if (tiny) 8.sp else 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    if (hasRepeat) {
                        Text(
                            text = if (repeatEndless) "every ${repeatIntervalMinutes}m"
                            else "alert ${repeatIndex + 1}/$repeatTotal",
                            color = onColor.copy(alpha = 0.85f),
                            fontSize = if (tiny) 8.sp else 11.sp,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = title,
                    color = onColor,
                    fontSize = if (tiny) 12.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = if (tiny) 1 else 2,
                    lineHeight = if (tiny) 14.sp else 22.sp
                )
                Text(
                    text = content,
                    color = onColor.copy(alpha = 0.9f),
                    fontSize = if (tiny) 9.sp else 13.sp,
                    maxLines = if (tiny) 1 else 4,
                    lineHeight = if (tiny) 11.sp else 17.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (tiny) 3.dp else 8.dp)
                ) {
                    Button(
                        onClick = onStopSound,
                        enabled = !soundStopped,
                        modifier = Modifier.height(if (tiny) 26.dp else 38.dp),
                        contentPadding = PaddingValues(horizontal = if (tiny) 4.dp else 10.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Black.copy(alpha = 0.30f),
                            contentColor = onColor,
                            disabledContainerColor = Color(0xFF2E7D32),
                            disabledContentColor = Color.White
                        )
                    ) {
                        Text(
                            text = if (soundStopped) "✓ STOPPED" else "STOP SOUND",
                            fontSize = if (tiny) 7.sp else 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.height(if (tiny) 26.dp else 38.dp),
                        contentPadding = PaddingValues(horizontal = if (tiny) 4.dp else 10.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Black.copy(alpha = 0.30f),
                            contentColor = onColor
                        )
                    ) {
                        Text(
                            text = "DISMISS",
                            fontSize = if (tiny) 7.sp else 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    if (hasRepeat) {
                        TextButton(
                            onClick = onStopRepeatingClick,
                            modifier = Modifier.height(if (tiny) 26.dp else 38.dp),
                            contentPadding = PaddingValues(horizontal = if (tiny) 2.dp else 8.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = "STOP REPEAT",
                                fontSize = if (tiny) 6.sp else 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = onColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Minimal email alert: just "Email: <subject>" and one DELETE button.
 * No level, timestamps, stop-sound, repeat counters or other setup chrome.
 */
@Composable
private fun SimpleEmailAlert(
    content: String,
    color: Color,
    fullColor: Color,
    sizeKey: String,
    onDelete: () -> Unit
) {
    val normalized = AlertAppearance.normalizeSize(sizeKey)
    val tiny = normalized == AlertAppearance.SIZE_TINY
    val oneThird = normalized == AlertAppearance.SIZE_ONE_THIRD
    val panelColor = if (normalized == AlertAppearance.SIZE_FULL) fullColor else color
    val onColor = AlertAppearance.contrastColor(panelColor)
    val shape = RoundedCornerShape(if (tiny) 14.dp else 18.dp)
    val message = remember(content) {
        EmailAlertReminderContent.displayEmailMessage(content)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (normalized == AlertAppearance.SIZE_FULL) panelColor
                else Color.Black.copy(alpha = if (tiny) 0.06f else 0.25f)
            ),
        contentAlignment = when {
            normalized == AlertAppearance.SIZE_FULL -> Alignment.Center
            tiny -> Alignment.TopCenter
            else -> Alignment.Center
        }
    ) {
        Box(
            modifier = Modifier
                .then(
                    when {
                        normalized == AlertAppearance.SIZE_FULL -> Modifier.fillMaxSize()
                        tiny -> Modifier
                            .padding(top = 36.dp, start = 14.dp, end = 14.dp)
                            .widthIn(max = 240.dp)
                            .fillMaxWidth()
                        else -> Modifier
                            .padding(horizontal = 8.dp)
                            .fillMaxWidth()
                            .fillMaxHeight(0.34f)
                    }
                )
                .background(panelColor, shape)
                .padding(
                    when {
                        normalized == AlertAppearance.SIZE_FULL -> 24.dp
                        tiny -> 8.dp
                        else -> 14.dp
                    }
                )
        ) {
            if (normalized == AlertAppearance.SIZE_FULL) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = message,
                        color = onColor,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Button(
                        onClick = onDelete,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Black.copy(alpha = 0.30f),
                            contentColor = onColor
                        )
                    ) {
                        Text("DELETE", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(if (tiny) 4.dp else 10.dp)
                ) {
                    Text(
                        text = message,
                        color = onColor,
                        fontSize = if (tiny) 12.sp else 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (tiny) 3 else 4
                    )
                    Button(
                        onClick = onDelete,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (tiny) 28.dp else 38.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Black.copy(alpha = 0.30f),
                            contentColor = onColor
                        )
                    ) {
                        Text(
                            "DELETE",
                            fontSize = if (tiny) 9.sp else 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

// Helper functions for alert level configuration
private fun loadAlertLevelConfig(context: Context): AlertLevelConfig {
    val prefs = context.getSharedPreferences("alert_level_config", Context.MODE_PRIVATE)
    val json = prefs.getString("alert_level_config", null)
    return if (json != null) {
        try {
            AlertLevelConfig.Companion.fromJson(json)
        } catch (e: Exception) {
            AlertLevelConfig() // Default if parsing fails
        }
    } else {
        AlertLevelConfig() // Default
    }
}

private fun getAlertConfigForLevel(levelConfig: AlertLevelConfig, level: AlertLevel): AlertConfig {
    return when (level) {
        AlertLevel.LOW -> levelConfig.lowLevel
        AlertLevel.HIGH -> levelConfig.highLevel
        AlertLevel.URGENT -> levelConfig.urgentLevel
    }
}
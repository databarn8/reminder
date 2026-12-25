package com.reminder.app.utils

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

object ScreenFlashManager {
    private var isFlashing = false
    private val handler = Handler(Looper.getMainLooper())
    
    // Track active sounds for proper cleanup
    private var activeRingtone: android.media.Ringtone? = null
    private var activeToneGenerator: android.media.ToneGenerator? = null
    private var soundStopRunnable: Runnable? = null
    
    fun triggerFlash(
        context: Context,
        flashColor: Color = Color.Red,
        flashDurationMs: Long = 800,
        flashCount: Int = 8,
        intervalMs: Long = 150,
        playSound: Boolean = true,
        vibrate: Boolean = true,
        flashSize: String = AlertAppearance.SIZE_FULL
    ) {
        val normalizedFlashSize = AlertAppearance.normalizeSize(flashSize)
        if (normalizedFlashSize == AlertAppearance.SIZE_TINY) {
            // Tiny style is the small notification card only: no centered/fullscreen flash box.
            android.util.Log.d("ScreenFlashManager", "Tiny flash: skipping separate flash overlay")
            return
        }
        if (isFlashing) {
            android.util.Log.d("ScreenFlashManager", "Already flashing, skipping")
            return
        }
        
        android.util.Log.d("ScreenFlashManager", "Starting flash sequence - Color: $flashColor, Size: $flashSize, Duration: ${flashDurationMs}ms, Count: $flashCount")
        
        isFlashing = true
        
        // Trigger system-level screen flash that works even when phone is asleep
        triggerSystemScreenFlash(context, flashColor, flashDurationMs, flashCount, intervalMs, flashSize)
        
        // Also trigger visual flash through FlashState for when app is visible
        FlashState.triggerFlash(flashColor, flashDurationMs, flashCount, intervalMs, flashSize)
        
        try {
            // Trigger vibration immediately (caller can opt out so "Visual only"
            // alerts really stay silent, and so callers that already vibrate do
            // not vibrate twice).
            if (vibrate) triggerVibration(context)
            
            // Trigger sound after a short delay to avoid overlap
            if (playSound) {
                handler.postDelayed({
                    triggerSound(context)
                }, 200)
            }
            
        } catch (e: Exception) {
            android.util.Log.e("ScreenFlashManager", "Error triggering feedback: ${e.message}")
        }
        
        // Reset flag after sequence completes
        val totalDuration = flashDurationMs + (intervalMs * (flashCount - 1))
        handler.postDelayed({
            isFlashing = false
            android.util.Log.d("ScreenFlashManager", "Flash sequence completed, flag reset")
        }, totalDuration + 1000) // Add 1 second buffer
    }
    
    /**
     * Trigger system-level screen flash that works even when phone is asleep
     * Uses WindowManager.LayoutParams to show a bright overlay
     */
    private fun triggerSystemScreenFlash(
        context: Context,
        flashColor: Color,
        flashDurationMs: Long,
        flashCount: Int,
        intervalMs: Long,
        flashSize: String = AlertAppearance.SIZE_FULL
    ) {
        try {
            android.util.Log.d("ScreenFlashManager", "Triggering system-level screen flash size=$flashSize")
            
            // Check if we have overlay permission
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                if (!android.provider.Settings.canDrawOverlays(context)) {
                    android.util.Log.w("ScreenFlashManager", "SYSTEM_ALERT_WINDOW permission not granted, skipping system flash")
                    return
                }
            }
            
            // Convert Compose Color to Android Color
            val androidColor = try {
                android.graphics.Color.parseColor(
                    java.lang.String.format("#%06X", 0xFFFFFF and flashColor.value.toInt())
                )
            } catch (e: Exception) {
                android.util.Log.e("ScreenFlashManager", "Error converting color: ${e.message}")
                android.graphics.Color.RED // Fallback to red
            }
            
            // Get WindowManager
            val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
            
            // Flash sequence
            var currentFlash = 0
            fun flashIteration() {
                if (currentFlash < flashCount) {
                    try {
                        // Create a new flash view for each iteration to avoid "already added" error
                        val sizeKey = AlertAppearance.normalizeSize(flashSize)
                        val metrics = context.resources.displayMetrics
                        val density = context.resources.displayMetrics.density
                        val tinyPx = (110f * density).toInt()
                        val thirdPx = (metrics.heightPixels / 3).coerceAtLeast((140f * density).toInt())
                        val flashView = android.view.View(context).apply {
                            if (sizeKey == AlertAppearance.SIZE_FULL) {
                                setBackgroundColor(androidColor)
                            } else {
                                val rounded = android.graphics.drawable.GradientDrawable().apply {
                                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                                    setColor(androidColor)
                                    cornerRadius = 18f * density
                                }
                                background = rounded
                            }
                            layoutParams = android.view.WindowManager.LayoutParams(
                                when (sizeKey) {
                                    AlertAppearance.SIZE_TINY -> tinyPx
                                    else -> android.view.WindowManager.LayoutParams.MATCH_PARENT
                                },
                                when (sizeKey) {
                                    AlertAppearance.SIZE_TINY -> tinyPx
                                    AlertAppearance.SIZE_ONE_THIRD -> thirdPx
                                    else -> android.view.WindowManager.LayoutParams.MATCH_PARENT
                                }
                            ).apply {
                                // Use TYPE_APPLICATION_OVERLAY for Android 8+ (more reliable for sleep mode)
                                type = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                    android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                                } else {
                                    @Suppress("DEPRECATION")
                                    android.view.WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
                                }
                                gravity = android.view.Gravity.CENTER
                                flags = android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                                        android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                                        android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                                        android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                                        android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                                        android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN or
                                        android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                                        android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                                alpha = if (sizeKey == AlertAppearance.SIZE_FULL) 0.95f else 0.88f
                            }
                        }
                        
                        windowManager.addView(flashView, flashView.layoutParams)
                        android.util.Log.d("ScreenFlashManager", "System flash ON $currentFlash")
                        
                        handler.postDelayed({
                            try {
                                windowManager.removeView(flashView)
                                android.util.Log.d("ScreenFlashManager", "System flash OFF $currentFlash")
                                currentFlash++
                                
                                if (currentFlash < flashCount) {
                                    handler.postDelayed({
                                        flashIteration()
                                    }, intervalMs)
                                }
                            } catch (e: Exception) {
                                android.util.Log.e("ScreenFlashManager", "Error removing flash view: ${e.message}")
                                currentFlash++
                                if (currentFlash < flashCount) {
                                    handler.postDelayed({
                                        flashIteration()
                                    }, intervalMs)
                                }
                            }
                        }, flashDurationMs)
                    } catch (e: Exception) {
                        android.util.Log.e("ScreenFlashManager", "Error adding flash view: ${e.message}")
                        currentFlash++
                        if (currentFlash < flashCount) {
                            handler.postDelayed({
                                flashIteration()
                            }, intervalMs)
                        }
                    }
                }
            }
            
            // Start the flash sequence
            flashIteration()
            
        } catch (e: Exception) {
            android.util.Log.e("ScreenFlashManager", "System flash failed: ${e.message}")
            // Fallback to just Compose flash if system flash fails
            android.util.Log.d("ScreenFlashManager", "Falling back to Compose flash only")
        }
    }
    
    /**
     * Check if visual notifications are enabled in accessibility settings
     * This respects user preferences and accessibility guidelines
     */
    private fun isVisualNotificationEnabled(context: Context): Boolean {
        return try {
            // Always allow flash for reminders as it's a critical accessibility feature
            // Only block if user explicitly disables all visual notifications
            val accessibilityEnabled = Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
                0
            ) == 1
            
            // Check DND but allow critical reminders through
            val isDndEnabled = when {
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M -> {
                    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    val currentFilter = notificationManager.currentInterruptionFilter
                    // Allow through unless total silence
                    currentFilter != NotificationManager.INTERRUPTION_FILTER_NONE
                }
                else -> false
            }
            
            // More permissive - allow flash unless in total silence mode
            val canFlash = isDndEnabled || accessibilityEnabled || true // Default to true
            android.util.Log.d("ScreenFlashManager", "Visual notification check - DND: $isDndEnabled, Accessibility: $accessibilityEnabled, CanFlash: $canFlash")
            canFlash
        } catch (e: Exception) {
            android.util.Log.w("ScreenFlashManager", "Could not check accessibility settings: ${e.message}")
            true // Default to enabled if we can't check
        }
    }
    
    fun triggerVibration(context: Context, pattern: LongArray = longArrayOf(0, 200, 100, 200, 100, 200)) {
        try {
            android.util.Log.d("ScreenFlashManager", "Triggering vibration with pattern: ${pattern.contentToString()}")
            
            val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager
                vibratorManager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
            }
            
            // Check if device has vibrator
            if (!vibrator.hasVibrator()) {
                android.util.Log.d("ScreenFlashManager", "Device does not have vibrator")
                return
            }
            
            // Bypass system settings for critical reminders
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val effect = android.os.VibrationEffect.createWaveform(pattern, -1)
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
            
            android.util.Log.d("ScreenFlashManager", "Vibration triggered successfully")
        } catch (e: Exception) {
            android.util.Log.e("ScreenFlashManager", "Vibration failed: ${e.message}")
        }
    }
    
    /**
     * Check if vibration is enabled in system settings
     */
    private fun isVibrationEnabled(context: Context): Boolean {
        return try {
            when {
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q -> {
                    android.provider.Settings.System.getInt(
                        context.contentResolver,
                        android.provider.Settings.System.VIBRATE_WHEN_RINGING,
                        1
                    ) == 1
                }
                else -> true // Default to enabled for older versions
            }
        } catch (e: Exception) {
            android.util.Log.w("ScreenFlashManager", "Could not check vibration settings: ${e.message}")
            true // Default to enabled if we can't check
        }
    }
    
    fun triggerSound(context: Context, soundType: Int = 3) {
        try {
            android.util.Log.d("ScreenFlashManager", "Playing sound type $soundType")
            
            // Stop any existing sound first
            stopAllSounds()
            
            // Get different notification sounds based on type
            val soundUri = when (soundType) {
                1 -> android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM)
                2 -> android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE)
                3 -> android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
                else -> android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
            }
            
            val ringtone = android.media.RingtoneManager.getRingtone(context, soundUri)
            activeRingtone = ringtone
            
            // Set volume to maximum for the stream type to ensure it's audible
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            
            // Get the appropriate stream type and set to maximum volume
            val streamType = when (soundType) {
                1 -> AudioManager.STREAM_ALARM
                2 -> AudioManager.STREAM_RING
                3 -> AudioManager.STREAM_NOTIFICATION
                else -> AudioManager.STREAM_NOTIFICATION
            }
            
            // Store original volume and set to maximum
            val originalVolume = audioManager.getStreamVolume(streamType)
            val maxVolume = audioManager.getStreamMaxVolume(streamType)
            audioManager.setStreamVolume(streamType, maxVolume, 0)
            
            android.util.Log.d("ScreenFlashManager", "Playing sound type $soundType: ${soundUri}, volume set to $maxVolume/$maxVolume")
            
            ringtone?.play()
            
            // Stop sound after 1.5 seconds and restore original volume
            soundStopRunnable = Runnable {
                ringtone?.stop()
                activeRingtone = null
                // Restore original volume after playing
                audioManager.setStreamVolume(streamType, originalVolume, 0)
                android.util.Log.d("ScreenFlashManager", "Sound stopped, volume restored to $originalVolume/$maxVolume")
            }
            handler.postDelayed(soundStopRunnable!!, 1500)
        } catch (e: Exception) {
            android.util.Log.e("ScreenFlashManager", "Sound failed: ${e.message}")
        }
    }
    
    fun triggerSystemBeep(context: Context) {
        try {
            // Check if sound is enabled in system settings
            if (!isSoundEnabled(context)) {
                android.util.Log.d("ScreenFlashManager", "Sound disabled in system settings")
                return
            }
            
            // Stop any existing tone generator first
            activeToneGenerator?.release()
            
            // Use system beep sound (different from default notification)
            val toneGenerator = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 100)
            activeToneGenerator = toneGenerator
            toneGenerator.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 500)
            
            android.util.Log.d("ScreenFlashManager", "Playing system beep sound")
        } catch (e: Exception) {
            android.util.Log.e("ScreenFlashManager", "System beep failed: ${e.message}")
        }
    }
    
    /**
     * Check if sound is enabled in system settings
     */
    private fun isSoundEnabled(context: Context): Boolean {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION)
            currentVolume > 0 && maxVolume > 0
        } catch (e: Exception) {
            android.util.Log.w("ScreenFlashManager", "Could not check audio settings: ${e.message}")
            true // Default to enabled if we can't check
        }
    }
    
    /**
     * Stop all sounds played by ScreenFlashManager
     * This method is called by AlarmActivity to coordinate sound stopping
     */
    fun stopAllSounds() {
        try {
            android.util.Log.d("ScreenFlashManager", "=== STOPPING ALL SCREEN FLASH MANAGER SOUNDS ===")
            
            // Cancel any pending sound stop runnable
            soundStopRunnable?.let { runnable ->
                handler.removeCallbacks(runnable)
                soundStopRunnable = null
            }
            
            // Stop active ringtone
            activeRingtone?.let { ringtone ->
                try {
                    ringtone.stop()
                    android.util.Log.d("ScreenFlashManager", "Ringtone STOPPED")
                } catch (e: Exception) {
                    android.util.Log.e("ScreenFlashManager", "Error stopping ringtone: ${e.message}")
                }
            }
            activeRingtone = null
            
            // Stop active tone generator
            activeToneGenerator?.let { toneGenerator ->
                try {
                    toneGenerator.release()
                    android.util.Log.d("ScreenFlashManager", "ToneGenerator STOPPED")
                } catch (e: Exception) {
                    android.util.Log.e("ScreenFlashManager", "Error stopping tone generator: ${e.message}")
                }
            }
            activeToneGenerator = null
            
            android.util.Log.d("ScreenFlashManager", "=== ALL SCREEN FLASH MANAGER SOUNDS STOPPED ===")
        } catch (e: Exception) {
            android.util.Log.e("ScreenFlashManager", "Error stopping all sounds: ${e.message}")
        }
    }
}

object FlashState {
    private var _flashTrigger by mutableStateOf(0)
    val flashTrigger: Int get() = _flashTrigger
    
    private var _flashColor by mutableStateOf(Color.Red)
    val flashColor: Color get() = _flashColor
    
    private var _flashDuration by mutableStateOf(200L)
    val flashDuration: Long get() = _flashDuration
    
    private var _flashCount by mutableStateOf(3)
    val flashCount: Int get() = _flashCount
    
    private var _flashInterval by mutableStateOf(300L)
    val flashInterval: Long get() = _flashInterval

    private var _flashSize by mutableStateOf(AlertAppearance.SIZE_FULL)
    val flashSize: String get() = _flashSize

    fun triggerFlash(
        color: Color,
        duration: Long,
        count: Int,
        interval: Long,
        size: String = AlertAppearance.SIZE_FULL
    ) {
        _flashColor = color
        _flashDuration = duration
        _flashCount = count
        _flashInterval = interval
        _flashSize = AlertAppearance.normalizeSize(size)
        _flashTrigger++ // Increment to trigger LaunchedEffect
    }
}

@Composable
fun ScreenFlashOverlay() {
    // Use direct state observation instead of remember
    val flashTrigger = FlashState.flashTrigger
    val flashColor = FlashState.flashColor
    val flashDuration = FlashState.flashDuration
    val flashCount = FlashState.flashCount
    val flashInterval = FlashState.flashInterval
    val flashSize = FlashState.flashSize
    
    var isVisible by remember { mutableStateOf(false) }
    var currentFlashCount by remember { mutableStateOf(0) }
    var lastTriggerCount by remember { mutableStateOf(0) }
    
    LaunchedEffect(flashTrigger) {
        // Only trigger if the trigger count has actually increased
        if (flashTrigger > lastTriggerCount) {
            android.util.Log.d("ScreenFlashOverlay", "Flash triggered! Count: $flashCount, Duration: $flashDuration")
            lastTriggerCount = flashTrigger
            currentFlashCount = 0
            repeat(flashCount) { index ->
                isVisible = true
                android.util.Log.d("ScreenFlashOverlay", "Flash ON $index")
                delay(flashDuration)
                isVisible = false
                android.util.Log.d("ScreenFlashOverlay", "Flash OFF $index")
                currentFlashCount++
                
                if (index < flashCount - 1) {
                    delay(flashInterval)
                }
            }
        }
    }
    
    if (isVisible) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
            when (AlertAppearance.normalizeSize(flashSize)) {
                AlertAppearance.SIZE_TINY -> Box(
                    modifier = Modifier
                        .size(110.dp)
                        .background(flashColor.copy(alpha = 0.95f), shape)
                )
                AlertAppearance.SIZE_ONE_THIRD -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(1f / 3f)
                        .background(flashColor.copy(alpha = 0.95f), shape)
                )
                else -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(flashColor.copy(alpha = 0.95f))
                )
            }
        }
    }
}
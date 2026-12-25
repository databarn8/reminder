package com.reminder.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.reminder.app.data.ReminderDatabase
import com.reminder.app.data.NewsDatabase
import com.reminder.app.data.NewsItem
import com.reminder.app.data.Reminder
import com.reminder.app.repository.NewsRepository
import com.reminder.app.repository.ReminderRepository
import com.reminder.app.ui.screens.NewsScreen
import com.reminder.app.viewmodel.ComposeDraft
import com.reminder.app.viewmodel.NewsViewModel
import com.reminder.app.viewmodel.NewsViewModelFactory
import com.reminder.app.viewmodel.TodoViewModel
import com.reminder.app.viewmodel.TodoViewModelFactory
import com.reminder.app.ui.screens.TodoListScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.reminder.app.ui.screens.CalendarScreen
import com.reminder.app.ui.screens.ConfirmationScreen
import com.reminder.app.ui.screens.EmailSettingsScreen
import com.reminder.app.ui.screens.EmailAlertsScreen
import com.reminder.app.ui.screens.EmailAlertStyleScreen
import com.reminder.app.ui.screens.CapturedScreen
import com.reminder.app.ui.screens.NewsSetupScreen
import com.reminder.app.ui.screens.InputScreen
import com.reminder.app.ui.screens.ReminderListScreen
import com.reminder.app.ui.screens.AlertSettingsScreenFixed
import com.reminder.app.ui.screens.ArchiveRestoreScreen
import com.reminder.app.ui.screens.BackupSettingsScreen
import com.reminder.app.ui.screens.SettingsScreen
import com.reminder.app.ui.screens.TaskCompletionScreen
import com.reminder.app.ui.theme.ReminderAppTheme
import com.reminder.app.utils.EnhancedEmailService
import com.reminder.app.utils.GoogleSignInHelper
import com.reminder.app.utils.ImageReminderImporter
import com.reminder.app.utils.NotificationScheduler
import com.reminder.app.utils.ReminderDateUtils
import com.reminder.app.utils.VoiceDateTimeParser
import java.io.File
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.ActivityResultLauncher
import com.reminder.app.utils.ScreenFlashManager
import com.reminder.app.utils.ScreenFlashOverlay
import com.reminder.app.utils.SpeechManager
import com.reminder.app.viewmodel.ReminderViewModel
import com.reminder.app.viewmodel.ArchiveRestoreViewModel
import com.reminder.app.viewmodel.TaskCompletionViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.remember
import com.reminder.app.data.EmailPreferencesManager

class MainActivity : ComponentActivity() {
    private lateinit var speechManager: SpeechManager
    private lateinit var emailService: EnhancedEmailService
    private lateinit var emailPreferencesManager: EmailPreferencesManager
    private lateinit var googleSignInHelper: GoogleSignInHelper
    private lateinit var signInLauncher: ActivityResultLauncher<Intent>
    
    // File picker launcher for file attachments
    var filePickerLauncher: ActivityResultLauncher<Intent>? = null

    private var pendingCameraFile: File? = null
    private val pendingCapturedCategory = mutableStateOf<String?>(null)

    private val pickImageForReminderLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            ImageReminderImporter.importFromUri(
                this,
                uri,
                ImageReminderImporter.Source.GALLERY
            ) { result ->
                if (result != null) {
                    pendingCapturedCategory.value = categoryTab(result.parsed.category)
                }
            }
        }
    }

    private val takePhotoForReminderLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null && file.length() > 0L) {
            ImageReminderImporter.importFromFile(
                this,
                file,
                ImageReminderImporter.Source.CAMERA
            ) { result ->
                if (result != null) {
                    pendingCapturedCategory.value = categoryTab(result.parsed.category)
                }
            }
        } else {
            file?.delete()
        }
    }

    private fun categoryTab(category: String?): String = when (category) {
        "Yahoo Mail" -> "EMAIL"
        "Amazon Returns" -> "RETURNS"
        "Photo OCR" -> "PHOTOS"
        else -> "ALL"
    }

    private fun captureIntentExtras(intent: Intent?) {
        val tab = intent?.getStringExtra("open_captured_category") ?: return
        pendingCapturedCategory.value = tab
    }
    
    companion object {
        // Static properties to hold file picker results
        var selectedFileUri: Uri? = null
        var selectedFileUris: List<Uri>? = null
    }
    
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        speechManager.onPermissionResult(isGranted)
    }
    
    private val emailIntentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // For email intents, we want to capture user's choice regardless of result code
        // since RESULT_OK might not be returned when user just selects an app
        result.data?.let { intent ->
            // Update email preference based on user's choice
            emailService.updateEmailPreference(this@MainActivity, intent)
        }
        
        // Always return to the reminder app regardless of result
        // This prevents getting stuck in email client
        // Check if we're currently in a different app (like email client)
        val currentApp = result.data?.`package` ?: result.data?.component?.packageName
        val isReminderApp = currentApp == packageName
        
        android.util.Log.d("EmailTest", "Email result - resultCode: ${result.resultCode}, data: ${result.data}, isReminderApp: $isReminderApp")
        
        // If we're not in the reminder app, bring it back to front
        if (!isReminderApp) {
            val bringToFrontIntent = Intent(this@MainActivity, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            startActivity(bringToFrontIntent)
        }
    }
    
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        // Handle notification permission result
        if (isGranted) {
            android.util.Log.d("MainActivity", "Notification permission GRANTED")
            // Test notification system immediately
            NotificationScheduler.testAlarm(this)
        } else {
            android.util.Log.w("MainActivity", "Notification permission DENIED - reminders may not work properly")
            // Show toast to user about importance of notifications
            android.widget.Toast.makeText(this, "Notifications are required for reminders to work properly", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    
    private val systemAlertWindowPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            android.util.Log.d("MainActivity", "SYSTEM_ALERT_WINDOW permission granted")
        } else {
            android.util.Log.w("MainActivity", "SYSTEM_ALERT_WINDOW permission denied")
        }
    }
    
    private val alarmPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        // Handle alarm permission result
        if (!isGranted) {
            android.util.Log.d("MainActivity", "Exact alarm permission denied")
        }
    }
    
    // Initialize signInLauncher in onCreate
    private fun initSignInLauncher() {
        signInLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val task = com.google.android.gms.auth.api.signin.GoogleSignIn.getSignedInAccountFromIntent(result.data)
            googleSignInHelper.handleSignInResult(task)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        speechManager = SpeechManager(this)
        speechManager.setActivity(this)
        emailService = EnhancedEmailService()
        emailPreferencesManager = EmailPreferencesManager(this)
        googleSignInHelper = GoogleSignInHelper(this)
        initSignInLauncher()
        
        // Initialize file picker launcher
        filePickerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.let { data ->
                // Check for multiple files
                val clipData = data.clipData
                if (clipData != null) {
                    // Multiple files selected
                    val uris = mutableListOf<Uri>()
                    for (i in 0 until clipData.itemCount) {
                        clipData.getItemAt(i)?.uri?.let { uri ->
                            uris.add(uri)
                        }
                    }
                    selectedFileUris = uris
                } else {
                    // Single file selected
                    data.data?.let { uri ->
                        selectedFileUri = uri
                    }
                }
            }
        }
        
        // Check and request necessary permissions
        if (!speechManager.hasAudioPermission()) {
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        
        // Request notification permission for Android 13+
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                android.util.Log.d("MainActivity", "Requesting POST_NOTIFICATIONS permission")
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                android.util.Log.d("MainActivity", "POST_NOTIFICATIONS permission already granted")
            }
        }
        
        // Request exact alarm permission for Android 12+
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            alarmPermissionLauncher.launch(Manifest.permission.SCHEDULE_EXACT_ALARM)
        }
        
        // Request SYSTEM_ALERT_WINDOW permission for screen flash when phone is asleep
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            if (!Settings.canDrawOverlays(this)) {
                android.util.Log.d("MainActivity", "Requesting SYSTEM_ALERT_WINDOW permission")
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName"))
                systemAlertWindowPermissionLauncher.launch(Manifest.permission.SYSTEM_ALERT_WINDOW)
            } else {
                android.util.Log.d("MainActivity", "SYSTEM_ALERT_WINDOW permission already granted")
            }
        }
        
        // Handle voice actions from Google Assistant and keyboard input, plus image shares
        if (savedInstanceState == null) {
            handleIntent(intent)
            captureIntentExtras(intent)
        }
        
        setContent {
            ReminderAppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    // Screen flash overlay for reminder notifications
                    ScreenFlashOverlay()
                    val navController = rememberNavController()
                    val database = ReminderDatabase.getDatabase(this)
                    val repository = ReminderRepository(database.reminderDao())
                    val viewModel: ReminderViewModel = viewModel(
                        factory = ReminderViewModelFactory(repository, application)
                    )
                    val newsRepository = remember {
                        NewsRepository(NewsDatabase.getDatabase(this).newsDao())
                    }
                    val newsViewModel: NewsViewModel = viewModel(
                        factory = NewsViewModelFactory(newsRepository, applicationContext)
                    )
                    val todoViewModel: TodoViewModel = viewModel(
                        factory = TodoViewModelFactory(
                            database.todoDao(),
                            database.reminderDao(),
                            application
                        )
                    )
                    val newsItems by newsViewModel.items.collectAsState()
                    val todoItems by todoViewModel.items.collectAsState()
                    val newsCounts = remember(newsItems) {
                        newsItems.groupingBy { it.publishedDate }.eachCount()
                    }
                    
                    LaunchedEffect(pendingCapturedCategory.value) {
                        val tab = pendingCapturedCategory.value
                        if (tab != null) {
                            pendingCapturedCategory.value = null
                            navController.navigate("captured?category=$tab") { launchSingleTop = true }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = "reminder_list"
                    ) {
                        composable("reminder_list") {
                            ReminderListScreen(
                                viewModel = viewModel,
                                onAddReminder = { navController.navigate("input_screen") },
                                onReminderClick = { reminder ->
                                    navController.navigate("input_screen?reminderId=${reminder.id}")
                                },
                                onEditClick = { reminder ->
                                    navController.navigate("input_screen?reminderId=${reminder.id}")
                                },
                                onCloneClick = { reminder ->
                                    viewModel.cloneReminder(reminder) { newId ->
                                        navController.navigate("input_screen?reminderId=$newId")
                                    }
                                },
                                onCalendarClick = {
                                    android.util.Log.d("CalendarTest", "Calendar button clicked!")
                                    navController.navigate("calendar")
                                },
                                onEmailClick = { reminder ->
                                    // Always use the launcher to capture user choice
                                    // This ensures we can update the preference regardless of whether
                                    // a preferred client is already set or not
                                    emailService.sendReminderEmailWithLauncher(
                                        this@MainActivity,
                                        reminder,
                                        emailIntentLauncher
                                    )
                                },
                                onAlertSettingsClick = {
                                    android.util.Log.d("AlertTest", "Alert settings button clicked!")
                                    navController.navigate("alert_settings")
                                },
                                onEmailSettingsClick = {
                                    android.util.Log.d("EmailSettingsTest", "Email settings button clicked!")
                                    navController.navigate("email_settings")
                                },
                                onBackupSettingsClick = {
                                    android.util.Log.d("BackupTest", "Backup settings button clicked!")
                                    navController.navigate("backup_settings")
                                },
                                onTaskCompletionClick = {
                                    android.util.Log.d("TaskCompletionTest", "Task Completion button clicked!")
                                    navController.navigate("task_completion")
                                },
                                onArchiveRestoreClick = {
                                    android.util.Log.d("ArchiveTest", "Archive/Restore button clicked!")
                                    navController.navigate("archive_restore")
                                },
                                onSettingsClick = {
                                    android.util.Log.d("SettingsTest", "General settings button clicked!")
                                    navController.navigate("settings")
                                },
                                onHomeClick = {
                                    android.util.Log.d("HomeTest", "Home button clicked!")
                                    // Already on home screen
                                },
                                onGpsTownClick = {
                                    android.util.Log.d("GpsTownTest", "GPS Town button clicked!")
                                    launchGpsTownApp()
                                },
                                onNewsClick = { navController.navigate("news") },
                                onTodoListClick = { navController.navigate("todo_list") },
                                onCapturedClick = { navController.navigate("captured?category=ALL") },
                                onLinkedTodoClick = { reminder ->
                                    reminder.linkedTodoId?.let { todoId ->
                                        navController.navigate("todo_list/open/$todoId")
                                    } ?: navController.navigate("todo_list")
                                },
                                newsUnread = newsItems.count { !it.read }
                            )
                        }

                        composable("captured?category={category}", arguments = listOf(
                            navArgument("category") {
                                type = NavType.StringType
                                defaultValue = "ALL"
                            }
                        )) { backStackEntry ->
                            val initialCategory = backStackEntry.arguments?.getString("category") ?: "ALL"
                            CapturedScreen(
                                viewModel = viewModel,
                                initialCategory = initialCategory,
                                onBack = { navController.popBackStack() },
                                onHomeClick = { navController.popBackStack("reminder_list", false) },
                                onTakePhoto = { launchCameraForReminder() },
                                onPickImage = { launchGalleryForReminder() },
                                onOpenReminder = { reminder ->
                                    navController.navigate("input_screen?reminderId=${reminder.id}")
                                },
                                onStyleClick = { navController.navigate("email_alert_style") }
                            )
                        }

                        composable("email_alert_style") {
                            EmailAlertStyleScreen(
                                onBack = { navController.popBackStack() },
                                onHomeClick = { navController.popBackStack("reminder_list", false) }
                            )
                        }

                        composable("todo_list") {
                            TodoListScreen(
                                viewModel = todoViewModel,
                                onBack = { navController.popBackStack() },
                                onHomeClick = { navController.popBackStack("reminder_list", false) }
                            )
                        }

                        composable("todo_list/open/{todoId}") { backStackEntry ->
                            val todoId = backStackEntry.arguments?.getString("todoId")
                            TodoListScreen(
                                viewModel = todoViewModel,
                                onBack = { navController.popBackStack() },
                                onHomeClick = { navController.popBackStack("reminder_list", false) },
                                openTodoId = todoId
                            )
                        }

                        composable("news") {
                            NewsScreen(
                                viewModel = newsViewModel,
                                onBack = { navController.popBackStack() },
                                onOpenCalendar = { navController.navigate("calendar") },
                                onOpenSetup = { navController.navigate("news_setup") },
                                onAddReminder = { item ->
                                    // A reminder for a headline is a follow-up task, not a
                                    // replay of the publication time: next hour, or 9am
                                    // tomorrow when it is already late.
                                    val now = java.time.LocalDateTime.now()
                                    val whenToRead = if (now.hour >= 20) {
                                        now.toLocalDate().plusDays(1).atTime(9, 0)
                                    } else {
                                        now.plusHours(1).withMinute(0).withSecond(0).withNano(0)
                                    }
                                    val body = buildString {
                                        append(item.title)
                                        append("\n\n")
                                        append(item.source)
                                        append(" · ")
                                        append(item.publishedDate.format(
                                            java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy")
                                        ))
                                        append("\n")
                                        append(item.link)
                                    }
                                    viewModel.offerDraft(
                                        ComposeDraft(body, whenToRead.toLocalDate(), whenToRead.toLocalTime())
                                    )
                                    navController.navigate("input_screen")
                                }
                            )
                        }

                        composable("news_setup") {
                            NewsSetupScreen(
                                viewModel = newsViewModel,
                                onBack = { navController.popBackStack() },
                                onHomeClick = { navController.popBackStack("reminder_list", false) }
                            )
                        }
                        
                        composable("calendar") {
                            android.util.Log.d("CalendarTest", "Calendar screen navigated!")
                            CalendarScreen(
                                viewModel = viewModel,
                                newsCounts = newsCounts,
                                todoItems = todoItems,
                                onTodoClick = { todo ->
                                    navController.navigate("todo_list/open/${todo.id}")
                                },
                                onBack = { navController.popBackStack() },
                                onAddReminder = { navController.navigate("input_screen") },
                                onReminderClick = { reminder ->
                                    navController.navigate("input_screen?reminderId=${reminder.id}")
                                },
                                onAddReminderWithDate = { date ->
                                    navController.navigate("input_screen?selectedDate=${date.toString()}")
                                },
                                onHomeClick = {
                                    android.util.Log.d("HomeTest", "Home button clicked from calendar!")
                                    navController.popBackStack("reminder_list", false)
                                }
                            )
                        }
                        
                        composable("input_screen?reminderId={reminderId}&selectedDate={selectedDate}") { backStackEntry ->
                            val reminderId = backStackEntry.arguments?.getString("reminderId")?.toIntOrNull()
                            val selectedDateString = backStackEntry.arguments?.getString("selectedDate")
                            val selectedDate = selectedDateString?.let {
                                try {
                                    java.time.LocalDate.parse(it)
                                } catch (e: Exception) {
                                    null
                                }
                            }
                            InputScreen(
                                viewModel = viewModel,
                                speechManager = speechManager,
                                reminderId = reminderId,
                                onBack = { navController.popBackStack() },
                                onConfirm = { _, _ ->
                                    // InputScreen handles reminder creation internally
                                    // This callback is only used for navigation back
                                    navController.popBackStack()
                                },
                                onCalendarClick = { navController.navigate("calendar") },
                                onHomeClick = {
                                    android.util.Log.d("HomeTest", "Home button clicked from input screen!")
                                    navController.popBackStack("reminder_list", false)
                                }
                            )
                        }
                        
                        composable("confirmation_screen/{text}") { backStackEntry ->
                            val text = backStackEntry.arguments?.getString("text") ?: ""
                            ConfirmationScreen(
                                initialText = text,
                                speechManager = speechManager,
                                onConfirm = { confirmedText ->
                                    // Save reminder to database
                                    val reminder = Reminder(
                                        content = confirmedText,
                                        category = "Personal",
                                        importance = 5,
                                        reminderTime = System.currentTimeMillis() + 15 * 60 * 1000, // 15 minutes from now
                                        repeatType = "none",
                                        repeatInterval = 1
                                    )
                                    viewModel.addReminder(reminder)
                                    navController.popBackStack()
                                },
                                onBack = { navController.popBackStack() },
                                onCalendarClick = { navController.navigate("calendar") }
                            )
                        }
                        
                        composable("alert_settings") {
                            android.util.Log.d("AlertTest", "Alert settings screen navigated!")
                            AlertSettingsScreenFixed(
                                onBack = { navController.popBackStack() },
                                onHomeClick = {
                                    android.util.Log.d("HomeTest", "Home button clicked from alert settings!")
                                    navController.popBackStack("reminder_list", false)
                                }
                            )
                        }
                        
                        composable("email_settings") {
                            android.util.Log.d("EmailSettingsTest", "Email settings screen navigated!")
                            EmailSettingsScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("email_alerts") {
                            EmailAlertsScreen(
                                onBack = { navController.popBackStack() },
                                onHomeClick = { navController.popBackStack("reminder_list", false) },
                                onOpenStyle = { navController.navigate("email_alert_style") }
                            )
                        }
                        
                        composable("backup_settings") {
                            android.util.Log.d("BackupTest", "Backup settings screen navigated!")
                            BackupSettingsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        
                        composable("settings") {
                            android.util.Log.d("SettingsTest", "Settings screen navigated!")
                            SettingsScreen(
                                onBack = { navController.popBackStack() },
                                onAlertSettingsClick = {
                                    android.util.Log.d("SettingsTest", "Navigating to alert settings from settings screen!")
                                    navController.navigate("alert_settings")
                                },
                                onEmailSettingsClick = {
                                    android.util.Log.d("SettingsTest", "Navigating to email settings from settings screen!")
                                    navController.navigate("email_settings")
                                },
                                onEmailAlertsClick = {
                                    navController.navigate("email_alerts")
                                },
                                onBackupSettingsClick = {
                                    android.util.Log.d("SettingsTest", "Navigating to backup settings from settings screen!")
                                    navController.navigate("backup_settings")
                                },
                                onHomeClick = {
                                    android.util.Log.d("HomeTest", "Home button clicked from settings!")
                                    navController.popBackStack("reminder_list", false)
                                }
                            )
                        }
                        
                        composable("archive_restore") {
                            android.util.Log.d("ArchiveTest", "Archive/Restore screen navigated!")
                            val database = ReminderDatabase.getDatabase(this@MainActivity)
                            val repository = ReminderRepository(database.reminderDao())
                            val archiveViewModel: ArchiveRestoreViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                                factory = com.reminder.app.ReminderViewModelFactory(repository, this@MainActivity.application)
                            )
                            ArchiveRestoreScreen(
                                viewModel = archiveViewModel,
                                onReminderRestored = { viewModel.refreshReminders() },
                                onBack = { navController.popBackStack() },
                                onHomeClick = {
                                    android.util.Log.d("HomeTest", "Home button clicked from archive restore!")
                                    navController.popBackStack("reminder_list", false)
                                }
                            )
                        }
                        
                        composable("task_completion") {
                            android.util.Log.d("TaskCompletionTest", "Task Completion screen navigated!")
                            val database = ReminderDatabase.getDatabase(this@MainActivity)
                            val repository = ReminderRepository(database.reminderDao())
                            val taskCompletionViewModel: TaskCompletionViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                                factory = com.reminder.app.ReminderViewModelFactory(repository, this@MainActivity.application)
                            )
                            val mainViewModel: ReminderViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                                factory = com.reminder.app.ReminderViewModelFactory(repository, this@MainActivity.application)
                            )
                            TaskCompletionScreen(
                                viewModel = taskCompletionViewModel,
                                onBack = { navController.popBackStack() },
                                onReminderRestored = {
                                    // Go directly to reminder list instead of archive page
                                    navController.popBackStack("reminder_list", false)
                                },
                                onHomeClick = {
                                    android.util.Log.d("HomeTest", "Home button clicked from task completion!")
                                    navController.popBackStack("reminder_list", false)
                                }
                            )
                        }
                        
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        captureIntentExtras(intent)
    }

    private fun launchCameraForReminder() {
        try {
            pendingCameraFile?.delete()
            val file = ImageReminderImporter.createCameraOutputFile(this)
            pendingCameraFile = file
            takePhotoForReminderLauncher.launch(ImageReminderImporter.fileUri(this, file))
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "Camera unavailable for photo reminder: ${e.message}")
            android.widget.Toast.makeText(this, "Camera unavailable", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchGalleryForReminder() {
        try {
            pickImageForReminderLauncher.launch("image/*")
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "Gallery unavailable for photo reminder: ${e.message}")
            android.widget.Toast.makeText(this, "Could not open pictures", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun sharedImageUri(intent: Intent): Uri? {
        val extra = intent.extras?.get(Intent.EXTRA_STREAM)
        if (extra is Uri) return extra
        if (extra is String) return Uri.parse(extra)
        val clip = intent.clipData
        if (clip != null && clip.itemCount > 0) return clip.getItemAt(0).uri
        return null
    }

    private fun handleIntent(intent: Intent?) {
        intent?.let {
            if (it.action == Intent.ACTION_SEND) {
                val imageUri = sharedImageUri(it)
                if (imageUri != null) {
                    val mime = it.type ?: contentResolver.getType(imageUri)
                    if (mime == null || mime.startsWith("image/")) {
                        val sharedText = it.getStringExtra(Intent.EXTRA_TEXT)
                            ?: it.getStringExtra("android.intent.extra.TEXT")
                        ImageReminderImporter.importFromUri(
                            applicationContext,
                            imageUri,
                            ImageReminderImporter.Source.SHARED_IMAGE,
                            sharedText
                        ) { result ->
                            if (result != null) {
                                pendingCapturedCategory.value = categoryTab(result.parsed.category)
                            }
                        }
                        return
                    }
                }
            }
            when (it.action) {
                "android.intent.action.CREATE_NOTE",
                "com.google.android.gms.actions.CREATE_NOTE",
                "com.reminder.app.CREATE_REMINDER",
                "android.intent.action.SEND",
                "android.intent.action.SENDTO" -> {
                    val text = it.getStringExtra(Intent.EXTRA_TEXT) ?: 
                               it.getStringExtra("android.intent.extra.TEXT") ?: return
                    if (text.isNotBlank()) {
                        createReminderFromVoice(text)
                        // Show confirmation that reminder was created
                        showReminderCreatedConfirmation()
                    }
                }
                "com.reminder.app.VOICE_INPUT" -> {
                    val voiceInput = it.getStringExtra("voice_input")
                    if (!voiceInput.isNullOrBlank()) {
                        // Navigate to input screen with the voice input pre-filled
                        // This will be handled by the navigation system
                        // For now, create's reminder directly
                        createReminderFromVoice(voiceInput)
                        showReminderCreatedConfirmation()
                    }
                }
            }
        }
    }
    
    private fun showReminderCreatedConfirmation() {
        // You could show a Toast or Snackbar here
        // For now, reminder appearing in the list is confirmation enough
    }
    
    private fun createReminderFromVoice(text: String) {
        // Assistant / "take a note" / share: there is no editor to confirm in, so
        // read the spoken schedule here. A time without a date that has already
        // passed rolls to tomorrow, because a past alarm is never scheduled.
        val now = java.time.LocalDateTime.now()
        val schedule = VoiceDateTimeParser.parse(text, now)
        var date = schedule.date ?: now.toLocalDate()
        var time = schedule.time ?: now.toLocalTime().plusMinutes(15)
        var due = java.time.LocalDateTime.of(date, time)
        if (!due.isAfter(now)) {
            date = date.plusDays(1)
            due = java.time.LocalDateTime.of(date, time)
        }

        val reminder = Reminder(
            content = text,
            category = "Personal",
            importance = 5,
            reminderTime = due.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            whenDay = ReminderDateUtils.dayLabel(date),
            whenTime = ReminderDateUtils.time(time),
            voiceInput = text,
            repeatType = "none",
            repeatInterval = 1
        )
        
        // Get ViewModel and save reminder
        val database = ReminderDatabase.getDatabase(this)
        val repository = ReminderRepository(database.reminderDao())
        val viewModel = ReminderViewModel(repository, application)
        viewModel.addReminder(reminder)
    }

    override fun onDestroy() {
        super.onDestroy()
        speechManager.destroy()
    }
    
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        
        // Handle speech manager results
        speechManager.handleActivityResult(requestCode, resultCode, data)
        // The editor owns the system speech dialog now (rememberLauncherForActivityResult),
        // so a recognised phrase fills the text box and its date/time are parsed there.
        // There is deliberately no request code here that saves a reminder at now + 15 min.
    }
    
    private fun launchGpsTownApp() {
        try {
            // Try to launch GPS Town app by package name first
            val packageManager = packageManager
            val intent = packageManager.getLaunchIntentForPackage("com.gpstown.gpstown")
                ?: // Fallback: try to find GPS Town by app name
                Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    // Try different possible app names
                    setPackage("com.gpstown.gpstown")
                }
            
            startActivity(intent)
            android.util.Log.d("GpsTownTest", "Attempting to launch GPS Town app")
        } catch (e: Exception) {
            android.util.Log.e("GpsTownTest", "Failed to launch GPS Town app: ${e.message}")
            // Show toast to user if GPS Town is not installed
            android.widget.Toast.makeText(
                this,
                "GPS Town app not found. Please install GPS Town first.",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }
}
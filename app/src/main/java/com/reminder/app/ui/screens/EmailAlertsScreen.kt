package com.reminder.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminder.app.utils.AlertAppearance
import com.reminder.app.utils.EmailAlertManager
import com.reminder.app.utils.EmailAlertMatcher
import com.reminder.app.utils.ReminderSounds
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmailAlertsScreen(
    onBack: () -> Unit,
    onHomeClick: () -> Unit
) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(EmailAlertManager.isEnabled(context)) }
    var targetInput by remember { mutableStateOf(EmailAlertManager.targetSender(context)) }
    var soundType by remember { mutableStateOf(EmailAlertManager.soundType(context)) }
    var autoReminder by remember { mutableStateOf(EmailAlertManager.autoReminderEnabled(context)) }
    var flashColorKey by remember { mutableStateOf(EmailAlertManager.flashColor(context)) }
    var flashSizeKey by remember { mutableStateOf(EmailAlertManager.flashSize(context)) }
    var hasAccess by remember { mutableStateOf(EmailAlertManager.hasNotificationAccess(context)) }
    var diag by remember { mutableStateOf(EmailAlertManager.diagnostic(context)) }

    fun refresh() {
        hasAccess = EmailAlertManager.hasNotificationAccess(context)
        diag = EmailAlertManager.diagnostic(context)
    }

    LaunchedEffect(Unit) {
        refresh()
        while (true) {
            delay(1000)
            refresh()
        }
    }

    fun timestamp(ms: Long): String {
        if (ms <= 0L) return "—"
        return SimpleDateFormat("MMM d, yyyy h:mm:ss a", Locale.getDefault()).format(Date(ms))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Email Alerts", fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    Row {
                        IconButton(onClick = onHomeClick) {
                            Icon(
                                Icons.Default.Home,
                                contentDescription = "Home",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Yahoo Mail → sound alert",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Reads Yahoo Mail app notifications on this phone — no Yahoo password or mailbox login is used.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 1. Notification access
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "1. Notification access",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hasAccess) "Access: ON" else "Access: OFF",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (hasAccess) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { EmailAlertManager.openNotificationAccessSettings(context) }) {
                            Text(if (hasAccess) "Manage" else "Enable")
                        }
                    }
                    Text(
                        text = "Turn on Reminder email alerts in the Notification access list. Yahoo Mail notifications for ${EmailAlertMatcher.YAHOO_ACCOUNT} must also be turned on, with sender/subject shown.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Listener service: " + if (diag.listenerConnected) "Connected" else "Not connected yet",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (diag.listenerConnected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Alert settings
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "2. Alert settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Play sound for matching mail",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Yahoo account: ${EmailAlertMatcher.YAHOO_ACCOUNT} (Yahoo Mail app)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = {
                                enabled = it
                                EmailAlertManager.setEnabled(context, it)
                            }
                        )
                    }

                    OutlinedTextField(
                        value = targetInput,
                        onValueChange = { targetInput = it },
                        label = { Text("Alert sender email / display name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "You can add comma-separated aliases, e.g. ohis.test@gmail.com, L Hockey (a name Yahoo shows instead of the address).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Default: ${EmailAlertMatcher.DEFAULT_TARGET_SENDER}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            targetInput = EmailAlertMatcher.DEFAULT_TARGET_SENDER
                            EmailAlertManager.setTargetSender(context, targetInput)
                            Toast.makeText(context, "Sender reset", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("Reset")
                        }
                        Button(onClick = {
                            EmailAlertManager.setTargetSender(context, targetInput)
                            targetInput = EmailAlertManager.targetSender(context)
                            Toast.makeText(context, "Sender saved", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("Save")
                        }
                    }

                    Text(
                        text = "Alert sound: ${ReminderSounds.label(soundType)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReminderSounds.choices().forEach { choice ->
                            FilterChip(
                                selected = soundType == choice.type,
                                onClick = {
                                    soundType = choice.type
                                    EmailAlertManager.setSoundType(context, choice.type)
                                    EmailAlertManager.playAlertSound(context, choice.type)
                                },
                                label = { Text(choice.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto reminder — ${EmailAlertManager.REMINDER_REPEAT_COUNT} alerts, ${EmailAlertManager.REMINDER_REPEAT_MINUTES} min apart",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Adds a \"Yahoo Mail\" reminder and shows it ${EmailAlertManager.REMINDER_REPEAT_COUNT} times (${EmailAlertManager.REMINDER_REPEAT_MINUTES} min apart) until STOP REPEATING / dismissed. Turning off cancels active email reminder alarms.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoReminder,
                            onCheckedChange = {
                                autoReminder = it
                                EmailAlertManager.setAutoReminderEnabled(context, it)
                                if (!it) {
                                    Toast.makeText(
                                        context,
                                        "Repeating email reminders stopped",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                    }
                    OutlinedButton(onClick = {
                        EmailAlertManager.stopActiveEmailReminderAlarms(context)
                        Toast.makeText(context, "Active email reminder alarms stopped", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Stop active email reminder alarms")
                    }

                    Text(
                        text = "Notification color: " +
                            (AlertAppearance.colors.firstOrNull { it.key == flashColorKey }?.label ?: flashColorKey),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AlertAppearance.colors.forEach { option ->
                            FilterChip(
                                selected = flashColorKey == option.key,
                                onClick = {
                                    flashColorKey = option.key
                                    EmailAlertManager.setFlashColor(context, option.key)
                                },
                                label = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .background(option.color, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(option.label, fontSize = 12.sp)
                                    }
                                }
                            )
                        }
                    }
                    Text(
                        text = "Flash size: " +
                            (AlertAppearance.sizes.firstOrNull { it.key == flashSizeKey }?.label ?: flashSizeKey),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AlertAppearance.sizes.forEach { option ->
                            FilterChip(
                                selected = flashSizeKey == option.key,
                                onClick = {
                                    flashSizeKey = option.key
                                    EmailAlertManager.setFlashSize(context, option.key)
                                },
                                label = { Text(option.label, fontSize = 12.sp) }
                            )
                        }
                    }
                    OutlinedButton(onClick = { EmailAlertManager.previewAlertStyle(context) }) {
                        Text("Preview alert style")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { EmailAlertManager.testSound(context) }) {
                            Text("Test sound")
                        }
                        OutlinedButton(onClick = {
                            val played = EmailAlertManager.simulateMatch(context)
                            refresh()
                            Toast.makeText(
                                context,
                                if (played) "Match test: sound played"
                                else "Match test: no sound (check sender / alerts on)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }) {
                            Text("Test match + sound")
                        }
                    }
                }
            }

            // 3. Diagnostic
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "3. Diagnostic",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Last Yahoo Mail notification: ${timestamp(diag.lastYahooAt)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (diag.lastYahooText.isNotBlank()) {
                        Text(
                            text = diag.lastYahooText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Target matched: " + if (diag.lastMatched) "YES" else "NO",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = if (diag.lastMatched) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text(
                            text = "No Yahoo Mail notification seen yet. Send an email from ${EmailAlertMatcher.DEFAULT_TARGET_SENDER} to ${EmailAlertMatcher.YAHOO_ACCOUNT}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Last alert: ${timestamp(diag.lastAlertAt)} · count ${diag.alertCount}" +
                            (diag.lastAlertSound?.let { " · ${ReminderSounds.label(it)}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Last email reminder: " +
                            if (diag.lastReminderId >= 0)
                                "#${diag.lastReminderId} · ${timestamp(diag.lastReminderAt)}"
                            else "—",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (diag.lastReminderError.isNotBlank()) {
                        Text(
                            text = "Reminder error: ${diag.lastReminderError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (diag.skipNote.isNotBlank()) {
                        Text(
                            text = "Note: ${diag.skipNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = {
                        EmailAlertManager.clearDiagnostic(context)
                        refresh()
                    }) {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear diagnostic")
                    }
                    Text(
                        text = "If a real Yahoo notification does not contain the sender address here, turn on Yahoo Mail sender/subject preview and try again.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

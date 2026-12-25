package com.reminder.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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

/**
 * Compact setup page just for the Yahoo Mail reminder alert look:
 * flash color, flash size, preview, and auto-reminder toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmailAlertStyleScreen(
    onBack: () -> Unit,
    onHomeClick: () -> Unit
) {
    val context = LocalContext.current
    var colorKey by remember { mutableStateOf(EmailAlertManager.flashColor(context)) }
    var sizeKey by remember { mutableStateOf(EmailAlertManager.flashSize(context)) }
    var autoReminder by remember { mutableStateOf(EmailAlertManager.autoReminderEnabled(context)) }
    var soundOn by remember { mutableStateOf(EmailAlertManager.isEnabled(context)) }
    var flashOn by remember { mutableStateOf(EmailAlertManager.flashEnabled(context)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Email flash style", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    Row {
                        IconButton(onClick = onHomeClick) {
                            Icon(Icons.Default.Home, contentDescription = "Home", tint = MaterialTheme.colorScheme.primary)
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Yahoo Mail reminder alert",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "5 alerts, 5 minutes apart. Applies to email reminders only.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Color", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AlertAppearance.colors.forEach { option ->
                            FilterChip(
                                selected = colorKey == option.key,
                                onClick = {
                                    colorKey = option.key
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
                    Text("Flash size", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AlertAppearance.sizes.forEach { option ->
                            FilterChip(
                                selected = sizeKey == option.key,
                                onClick = {
                                    sizeKey = option.key
                                    EmailAlertManager.setFlashSize(context, option.key)
                                },
                                label = { Text(option.label, fontSize = 12.sp) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sound",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Play sound when this sender's mail arrives",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = soundOn,
                            onCheckedChange = {
                                soundOn = it
                                EmailAlertManager.setEnabled(context, it)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Flash",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Show the visual email alert (Tiny / 1/3 / Full)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = flashOn,
                            onCheckedChange = {
                                flashOn = it
                                EmailAlertManager.setFlashEnabled(context, it)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto reminder",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Create a Yahoo Mail reminder (5 alerts)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoReminder,
                            onCheckedChange = {
                                autoReminder = it
                                EmailAlertManager.setAutoReminderEnabled(context, it)
                            }
                        )
                    }
                    Button(
                        onClick = { EmailAlertManager.previewAlertStyle(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Preview alert style")
                    }
                    OutlinedButton(
                        onClick = { EmailAlertManager.testSound(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Test sound")
                    }
                }
            }
        }
    }
}

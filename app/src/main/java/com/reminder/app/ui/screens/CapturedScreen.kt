package com.reminder.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminder.app.data.Reminder
import com.reminder.app.utils.AlertAppearance
import com.reminder.app.utils.EmailAlertManager
import com.reminder.app.utils.EmailAlertReminderContent
import com.reminder.app.utils.AttachmentLocation
import com.reminder.app.viewmodel.ReminderViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CapturedFilter(val key: String, val label: String) {
    ALL("ALL", "All"),
    EMAIL("EMAIL", "Email"),
    PHOTOS("PHOTOS", "Photos / OCR"),
    RETURNS("RETURNS", "Returns")
}

private fun filterForCategory(category: String?): CapturedFilter = when (category) {
    "Yahoo Mail" -> CapturedFilter.EMAIL
    "Amazon Returns" -> CapturedFilter.RETURNS
    "Photo OCR" -> CapturedFilter.PHOTOS
    else -> CapturedFilter.ALL
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapturedScreen(
    viewModel: ReminderViewModel,
    initialCategory: String? = null,
    onBack: () -> Unit,
    onHomeClick: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickImage: () -> Unit,
    onOpenReminder: (Reminder) -> Unit,
    onStyleClick: () -> Unit
) {
    val captured by viewModel.capturedReminders.collectAsState()
    var filter by remember(initialCategory) {
        mutableStateOf(
            CapturedFilter.values().firstOrNull { it.key.equals(initialCategory, ignoreCase = true) }
                ?: CapturedFilter.ALL
        )
    }
    val visible = captured.filter { reminder ->
        when (filter) {
            CapturedFilter.ALL -> true
            CapturedFilter.EMAIL -> reminder.category == "Yahoo Mail"
            CapturedFilter.RETURNS -> reminder.category == "Amazon Returns"
            CapturedFilter.PHOTOS -> reminder.category != "Yahoo Mail" && reminder.category != "Amazon Returns"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Captured", fontWeight = FontWeight.Bold)
                        Text(
                            "Email & photo OCR · ${captured.size} item${if (captured.size != 1) "s" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    Row {
                        IconButton(onClick = onHomeClick) {
                            Icon(Icons.Default.Home, contentDescription = "Home", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    TextButton(onClick = onStyleClick) {
                        Text("Flash style", fontSize = 12.sp)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CapturedFilter.values().forEach { option ->
                    val count = when (option) {
                        CapturedFilter.ALL -> captured.size
                        CapturedFilter.EMAIL -> captured.count { it.category == "Yahoo Mail" }
                        CapturedFilter.RETURNS -> captured.count { it.category == "Amazon Returns" }
                        CapturedFilter.PHOTOS -> captured.count { it.category != "Yahoo Mail" && it.category != "Amazon Returns" }
                    }
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text("${option.label} ($count)", fontSize = 11.sp) }
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTakePhoto,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Take photo", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onPickImage,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Choose image", fontSize = 12.sp)
                }
            }
            Text(
                text = "Flash style: ${AlertAppearance.colors.firstOrNull { it.key == EmailAlertManager.flashColor(androidx.compose.ui.platform.LocalContext.current) }?.label ?: "Blue"} · " +
                    (AlertAppearance.sizes.firstOrNull { it.key == EmailAlertManager.flashSize(androidx.compose.ui.platform.LocalContext.current) }?.label ?: "Tiny"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onStyleClick)
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            )

            if (visible.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (captured.isEmpty()) "No captured email or photo reminders yet."
                        else "No items in this category.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(visible, key = { it.id }) { reminder ->
                        if (reminder.category == "Yahoo Mail") {
                            SimpleCapturedEmailCard(
                                reminder = reminder,
                                onDelete = { viewModel.deleteReminder(reminder) }
                            )
                        } else {
                            CapturedCard(
                                reminder = reminder,
                                onOpen = { onOpenReminder(reminder) },
                                onArchive = { viewModel.archiveReminder(reminder.id) },
                                onDelete = { viewModel.deleteReminder(reminder) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleCapturedEmailCard(
    reminder: Reminder,
    onDelete: () -> Unit
) {
    val message = remember(reminder.content) {
        EmailAlertReminderContent.displayEmailMessage(
            AttachmentLocation.stripAttachments(reminder.content)
        )
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun CapturedCard(
    reminder: Reminder,
    onOpen: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val clean = remember(reminder.content) {
        AttachmentLocation.stripAttachments(reminder.content)
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
    val title = clean.firstOrNull() ?: reminder.category
    val detail = clean.drop(1)
        .filterNot { it.equals("Screenshot text:", ignoreCase = true) }
        .joinToString(" · ")
        .take(240)
    val timeText = remember(reminder.reminderTime) {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(reminder.reminderTime))
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = reminder.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onOpen, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onArchive, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Archive, contentDescription = "Archive", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            }
        }
    }
}

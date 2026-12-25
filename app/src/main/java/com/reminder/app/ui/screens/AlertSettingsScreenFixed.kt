package com.reminder.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminder.app.data.AlertConfig
import com.reminder.app.data.VibrationPattern
import com.reminder.app.utils.AlertAppearance
import com.reminder.app.utils.AlertSetup
import com.reminder.app.utils.AlertSetups
import com.reminder.app.utils.AlertSetupStore
import com.reminder.app.utils.AlertSetupState
import com.reminder.app.utils.MeetingModeManager
import com.reminder.app.utils.ReminderSounds

/**
 * Alert Settings: named alert setups S1, S2, ... Each setup holds the full
 * alert style (flash color/size, sound, vibration). One setup is the default;
 * every reminder can pick a setup, otherwise the default is used.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertSettingsScreenFixed(
    onBack: () -> Unit,
    onHomeClick: () -> Unit = {}
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(AlertSetupStore.load(context)) }
    var selectedId by remember { mutableStateOf(state.defaultId) }
    var showSaveConfirmation by remember { mutableStateOf(false) }

    val meetingModeManager = remember { MeetingModeManager.getInstance(context) }
    var meetingModeEnabled by remember { mutableStateOf(meetingModeManager.isMeetingModeEnabled()) }

    val selected = state.find(selectedId) ?: state.defaultSetup

    fun persist(newState: AlertSetupState, selectId: String? = selectedId) {
        val normalized = AlertSetups.normalize(newState)
        state = normalized
        AlertSetupStore.save(context, normalized)
        selectedId = normalized.find(selectId)?.id ?: normalized.defaultId
        showSaveConfirmation = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Alert Settings")
                        Text(
                            "Setups S1, S2, …",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    Row {
                        IconButton(onClick = onHomeClick, modifier = Modifier.size(40.dp)) {
                            Icon(
                                Icons.Default.Home,
                                contentDescription = "Home",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize()) {
            if (showSaveConfirmation) {
                LaunchedEffect(showSaveConfirmation) {
                    kotlinx.coroutines.delay(1500)
                    showSaveConfirmation = false
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .align(Alignment.TopCenter),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                    ) {
                        Text(
                            text = "✓ Alert setup saved",
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    MeetingModeSection(
                        meetingModeEnabled = meetingModeEnabled,
                        onMeetingModeToggle = { enabled: Boolean ->
                            meetingModeEnabled = enabled
                            meetingModeManager.setMeetingMode(enabled)
                            showSaveConfirmation = true
                        }
                    )
                }
                item {
                    AlertSetupSelectorCard(
                        state = state,
                        selectedId = selected.id,
                        onSelect = { selectedId = it },
                        onAdd = {
                            val next = AlertSetups.addSetup(state, copyFromId = selected.id)
                            persist(next, next.setups.last().id)
                        },
                        onMakeDefault = {
                            persist(AlertSetups.setDefault(state, selected.id), selected.id)
                        },
                        onDelete = {
                            val next = AlertSetups.deleteSetup(state, selected.id)
                            persist(next, next.defaultId)
                        }
                    )
                }
                item {
                    AlertSetupConfigurationCard(
                        setup = selected,
                        isDefault = selected.id == state.defaultId,
                        onConfigChanged = { newConfig ->
                            persist(AlertSetups.updateConfig(state, selected.id, newConfig), selected.id)
                        }
                    )
                }
                item {
                    Text(
                        text = "Every reminder has an “Alert setup” selector. " +
                            "“Default” uses ${state.defaultSetup.name}; pick S1, S2, … to use a specific setup. " +
                            "Changes apply to future alerts immediately.",
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertSetupSelectorCard(
    state: AlertSetupState,
    selectedId: String,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onMakeDefault: () -> Unit,
    onDelete: () -> Unit
) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Alert setups",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "One setup = flash color & size, sound, vibration. " +
                    "Pick one below to edit. Reminders that do not pick a setup use the default (★).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.setups.forEach { setup ->
                    FilterChip(
                        selected = setup.id == selectedId,
                        onClick = { onSelect(setup.id) },
                        label = {
                            Text(
                                if (setup.id == state.defaultId) "${setup.name} ★" else setup.name,
                                fontSize = 12.sp
                            )
                        }
                    )
                }
            }
            Text(
                text = "Default: ${state.defaultSetup.name} · ${configSummary(state.defaultSetup.config)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onAdd,
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) { Text("+ Add ${AlertSetups.nextName(state.setups)}", fontSize = 11.sp, maxLines = 1) }
                OutlinedButton(
                    onClick = onMakeDefault,
                    enabled = selectedId != state.defaultId,
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) { Text("Make default", fontSize = 11.sp, maxLines = 1) }
                OutlinedButton(
                    onClick = onDelete,
                    enabled = state.setups.size > 1,
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) { Text("Delete", fontSize = 11.sp, maxLines = 1) }
            }
        }
    }
}

private fun configSummary(config: AlertConfig): String {
    val color = AlertAppearance.colors.firstOrNull {
        it.key.equals(config.flashColor, ignoreCase = true)
    }?.label ?: AlertAppearance.colors.first { it.key == AlertAppearance.normalizeColorKey(config.flashColor) }.label
    val size = AlertAppearance.sizes.firstOrNull {
        it.key == AlertAppearance.normalizeSize(config.flashSize)
    }?.label ?: "Full screen"
    val flash = if (config.flashEnabled) "$color · $size" else "off"
    val sound = if (config.sound.enabled) {
        ReminderSounds.choices().firstOrNull { it.type == config.sound.type }?.label ?: config.sound.type.name
    } else "off"
    return "Flash $flash · Sound $sound"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertSetupConfigurationCard(
    setup: AlertSetup,
    isDefault: Boolean,
    onConfigChanged: (AlertConfig) -> Unit
) {
    val context = LocalContext.current
    val alertConfig = setup.config

    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Configuration for ${setup.name}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (isDefault) {
                    Text(
                        text = "DEFAULT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Flashing style: color, size, on/off
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Flash",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Switch(
                            checked = alertConfig.flashEnabled,
                            onCheckedChange = {
                                onConfigChanged(alertConfig.copy(flashEnabled = it))
                            },
                            modifier = Modifier.scale(0.8f)
                        )
                    }
                    if (alertConfig.flashEnabled) {
                        Text(
                            text = "Flash color",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val currentColorKey = AlertAppearance.normalizeColorKey(alertConfig.flashColor)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AlertAppearance.colors.forEach { option ->
                                FilterChip(
                                    selected = currentColorKey == option.key,
                                    onClick = {
                                        onConfigChanged(alertConfig.copy(flashColor = option.key))
                                    },
                                    label = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .background(option.color, CircleShape)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(option.label, fontSize = 12.sp)
                                        }
                                    }
                                )
                            }
                        }
                        Text(
                            text = "Flash size",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val currentSizeKey = AlertAppearance.normalizeSize(alertConfig.flashSize)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AlertAppearance.sizes.forEach { option ->
                                FilterChip(
                                    selected = currentSizeKey == option.key,
                                    onClick = {
                                        onConfigChanged(alertConfig.copy(flashSize = option.key))
                                    },
                                    label = { Text(option.label, fontSize = 12.sp) }
                                )
                            }
                        }
                        Text(
                            text = "Flash: ${configSummary(alertConfig).removePrefix("Flash ").substringBefore(" · Sound")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Flash is off for this setup — sound/vibration only.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Vibration Settings Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Vibration",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Switch(
                            checked = alertConfig.vibration.enabled,
                            onCheckedChange = {
                                onConfigChanged(
                                    alertConfig.copy(
                                        vibration = alertConfig.vibration.copy(enabled = it)
                                    )
                                )
                            },
                            modifier = Modifier.scale(0.8f)
                        )
                    }
                    if (alertConfig.vibration.enabled) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Pattern",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VibrationPattern.values()
                                .filter { it != VibrationPattern.CUSTOM && it != VibrationPattern.PULSE }
                                .forEach { pattern ->
                                    Row(
                                        modifier = Modifier.selectable(
                                            selected = alertConfig.vibration.pattern == pattern,
                                            onClick = {
                                                onConfigChanged(
                                                    alertConfig.copy(
                                                        vibration = alertConfig.vibration.copy(pattern = pattern)
                                                    )
                                                )
                                            }
                                        ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = alertConfig.vibration.pattern == pattern,
                                            onClick = null,
                                            modifier = Modifier.scale(0.75f)
                                        )
                                        Text(
                                            text = pattern.name.replace("_", " ")
                                                .lowercase()
                                                .replaceFirstChar { it.uppercase() },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                        }
                    }
                }
            }

            // Sound Settings Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sound",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Switch(
                            checked = alertConfig.sound.enabled,
                            onCheckedChange = {
                                onConfigChanged(
                                    alertConfig.copy(sound = alertConfig.sound.copy(enabled = it))
                                )
                            },
                            modifier = Modifier.scale(0.8f)
                        )
                    }
                    if (alertConfig.sound.enabled) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Type",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    ReminderSounds.playPreview(
                                        context,
                                        alertConfig.sound.type,
                                        alertConfig.sound.volume
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("▶ Test sound", fontSize = 11.sp)
                            }
                        }
                        ReminderSounds.choices().chunked(2).forEach { rowChoices ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                rowChoices.forEach { choice ->
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .selectable(
                                                selected = alertConfig.sound.type == choice.type,
                                                onClick = {
                                                    onConfigChanged(
                                                        alertConfig.copy(
                                                            sound = alertConfig.sound.copy(type = choice.type)
                                                        )
                                                    )
                                                    ReminderSounds.playPreview(
                                                        context,
                                                        choice.type,
                                                        alertConfig.sound.volume
                                                    )
                                                }
                                            ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = alertConfig.sound.type == choice.type,
                                            onClick = null,
                                            modifier = Modifier.scale(0.75f)
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text(
                                            text = choice.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Sound Times: ${alertConfig.sound.repeatCount}x",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    if (alertConfig.sound.repeatCount > 1) {
                                        onConfigChanged(
                                            alertConfig.copy(
                                                sound = alertConfig.sound.copy(
                                                    repeatCount = alertConfig.sound.repeatCount - 1
                                                )
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.size(40.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                )
                            ) { Text("-", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                            Text(
                                text = "${alertConfig.sound.repeatCount}x",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Button(
                                onClick = {
                                    if (alertConfig.sound.repeatCount < 10) {
                                        onConfigChanged(
                                            alertConfig.copy(
                                                sound = alertConfig.sound.copy(
                                                    repeatCount = alertConfig.sound.repeatCount + 1
                                                )
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.size(40.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) { Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                        }
                        Text(
                            text = "Control how many times alert sounds play (1-10 times)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Volume: ${(alertConfig.sound.volume * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = alertConfig.sound.volume,
                            onValueChange = {
                                onConfigChanged(
                                    alertConfig.copy(sound = alertConfig.sound.copy(volume = it))
                                )
                            },
                            valueRange = 0f..1f,
                            steps = 9
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MeetingModeSection(
    meetingModeEnabled: Boolean,
    onMeetingModeToggle: (Boolean) -> Unit
) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.MeetingRoom,
                        contentDescription = "Meeting Mode",
                        modifier = Modifier.size(20.dp),
                        tint = if (meetingModeEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Meeting Mode",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
                Switch(
                    checked = meetingModeEnabled,
                    onCheckedChange = onMeetingModeToggle,
                    modifier = Modifier.scale(0.8f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "When in meeting mode: only vibration works, no flash or sound. In normal mode: flash and sound work.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

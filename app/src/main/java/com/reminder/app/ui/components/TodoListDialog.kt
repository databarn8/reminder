@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.reminder.app.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.reminder.app.data.TodoItem
import com.reminder.app.data.todoLinesFromInput
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Friendly label for a deadline: Today 3:00 PM / Tomorrow 9:00 AM / Jan 5 8:00 AM. */
fun formatTodoDeadline(deadline: Long?): String {
    if (deadline == null) return ""
    val cal = Calendar.getInstance().apply { timeInMillis = deadline }
    val now = Calendar.getInstance()
    val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
    val sameYear = cal.get(Calendar.YEAR) == now.get(Calendar.YEAR)
    val sameDay = sameYear && cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    val isTomorrow = cal.get(Calendar.YEAR) == tomorrow.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == tomorrow.get(Calendar.DAY_OF_YEAR)
    val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    val dateFmt = SimpleDateFormat(if (sameYear) "MMM d" else "MMM d, yyyy", Locale.getDefault())
    val time = timeFmt.format(Date(deadline))
    return when {
        sameDay -> "Today $time"
        isTomorrow -> "Tomorrow $time"
        else -> "${dateFmt.format(Date(deadline))} $time"
    }
}

fun isTodoOverdue(item: TodoItem): Boolean =
    !item.done && item.deadline != null && item.deadline < System.currentTimeMillis()

private fun pickDeadline(context: Context, initial: Long?, onPicked: (Long) -> Unit) {
    val cal = Calendar.getInstance().apply { timeInMillis = initial ?: System.currentTimeMillis() }
    DatePickerDialog(context, { _, year, month, day ->
        val chosen = Calendar.getInstance().apply {
            timeInMillis = cal.timeInMillis
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
        }
        TimePickerDialog(context, { _, hour, minute ->
            chosen.set(Calendar.HOUR_OF_DAY, hour)
            chosen.set(Calendar.MINUTE, minute)
            chosen.set(Calendar.SECOND, 0)
            chosen.set(Calendar.MILLISECOND, 0)
            onPicked(chosen.timeInMillis)
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false).show()
    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
}

/**
 * Popup checklist editor: checkbox = done, tap a row to edit its text or set/change
 * its deadline, type one or more lines and press Add to append tasks.
 */
@Composable
fun TodoListDialog(
    items: List<TodoItem>,
    onItemsChange: (List<TodoItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var newText by remember { mutableStateOf("") }
    var newDeadline by remember { mutableStateOf<Long?>(null) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var editingText by remember { mutableStateOf("") }
    var editingDeadline by remember { mutableStateOf<Long?>(null) }

    // Typed lines must not be lost if the user taps Done or back instead of + Add.
    fun addPendingLines() {
        val lines = todoLinesFromInput(newText)
        if (lines.isNotEmpty()) {
            onItemsChange(items + lines.map { TodoItem(text = it, deadline = newDeadline) })
            newText = ""
            newDeadline = null
        }
    }
    fun closeWithCommit() {
        addPendingLines()
        onDismiss()
    }

    Dialog(onDismissRequest = { closeWithCommit() }) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .imePadding(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "✅ To-do list",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(onClick = { closeWithCommit() }) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
                val doneCount = items.count { it.done }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (items.isEmpty()) "No tasks yet" else "$doneCount of ${items.size} done",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (items.any { it.done }) {
                        TextButton(
                            onClick = { onItemsChange(items.filter { !it.done }) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) { Text("Clear completed", fontSize = 11.sp) }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Divider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(4.dp))

                if (items.isEmpty()) {
                    Text(
                        text = "Add your first task below. Type several lines to add several tasks at once.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        items.forEach { item ->
                            if (editingId == item.id) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    OutlinedTextField(
                                        value = editingText,
                                        onValueChange = { editingText = it },
                                        label = { Text("Task") },
                                        modifier = Modifier.fillMaxWidth(),
                                        maxLines = 3
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                pickDeadline(context, editingDeadline) { editingDeadline = it }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                if (editingDeadline == null) "⏰ Set deadline"
                                                else "⏰ ${formatTodoDeadline(editingDeadline)}",
                                                fontSize = 12.sp
                                            )
                                        }
                                        if (editingDeadline != null) {
                                            TextButton(onClick = { editingDeadline = null }) {
                                                Text("Clear", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { editingId = null }) { Text("Cancel") }
                                        Button(
                                            onClick = {
                                                val trimmed = editingText.trim()
                                                if (trimmed.isNotEmpty()) {
                                                    onItemsChange(items.map {
                                                        if (it.id == item.id) it.copy(
                                                            text = trimmed,
                                                            deadline = editingDeadline
                                                        ) else it
                                                    })
                                                }
                                                editingId = null
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) { Text("Save") }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = item.done,
                                        onCheckedChange = { checked ->
                                            onItemsChange(items.map {
                                                if (it.id == item.id) it.copy(done = checked) else it
                                            })
                                        }
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                editingId = item.id
                                                editingText = item.text
                                                editingDeadline = item.deadline
                                            }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = item.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                                            color = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (item.deadline != null) {
                                            Text(
                                                text = "⏰ ${formatTodoDeadline(item.deadline)}" +
                                                        if (isTodoOverdue(item)) " · overdue" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isTodoOverdue(item)) MaterialTheme.colorScheme.error
                                                else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            editingId = item.id
                                            editingText = item.text
                                            editingDeadline = item.deadline
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = "Edit task",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            onItemsChange(items.filter { it.id != item.id })
                                            if (editingId == item.id) editingId = null
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete task",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                            Divider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Add a task (one per line) · tap Add or Done",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = newText,
                    onValueChange = { newText = it },
                    placeholder = { Text("e.g., Buy milk\nCall the bank", fontSize = 14.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { pickDeadline(context, newDeadline) { newDeadline = it } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            if (newDeadline == null) "⏰ Deadline (optional)"
                            else "⏰ ${formatTodoDeadline(newDeadline)}",
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    if (newDeadline != null) {
                        TextButton(onClick = { newDeadline = null }) { Text("Clear", fontSize = 11.sp) }
                    }
                    Button(
                        onClick = { addPendingLines() },
                        enabled = newText.isNotBlank(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("Add", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/**
 * Compact summary shown in the reminder editor. Tapping Manage opens the popup;
 * the checkboxes and deadline labels stay visible without opening anything.
 */
@Composable
fun TodoSummaryCard(
    items: List<TodoItem>,
    onItemsChange: (List<TodoItem>) -> Unit,
    onOpenDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDialog),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "✅ To-do list",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (items.isEmpty()) "No tasks yet — add a checklist"
                        else "${items.count { it.done }} of ${items.size} done",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onOpenDialog,
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Text(if (items.isEmpty()) "Add tasks" else "Manage", fontSize = 11.sp)
                }
            }
            if (items.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                items.take(5).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.done,
                            onCheckedChange = { checked ->
                                onItemsChange(items.map {
                                    if (it.id == item.id) it.copy(done = checked) else it
                                })
                            }
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpenDialog() }
                        ) {
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodySmall,
                                textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface
                            )
                            if (item.deadline != null) {
                                Text(
                                    text = "⏰ ${formatTodoDeadline(item.deadline)}" +
                                            if (isTodoOverdue(item)) " · overdue" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isTodoOverdue(item)) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                if (items.size > 5) {
                    TextButton(onClick = onOpenDialog) {
                        Text("View all ${items.size} tasks", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

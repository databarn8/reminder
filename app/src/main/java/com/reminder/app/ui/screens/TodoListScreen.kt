@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.reminder.app.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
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
import com.reminder.app.data.TodoRecord
import com.reminder.app.data.todoLinesFromInput
import com.reminder.app.utils.formatTodoDeadline
import com.reminder.app.utils.isTodoOverdue
import com.reminder.app.viewmodel.TodoViewModel
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.UUID

private enum class TodoFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    THREE_DAYS("3 days"),
    SEVEN_DAYS("7 days"),
    THIRTY_DAYS("30 days"),
    DONE("Done")
}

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoListScreen(
    viewModel: TodoViewModel,
    onBack: () -> Unit,
    onHomeClick: () -> Unit = {}
) {
    val items by viewModel.items.collectAsState()
    var filter by remember { mutableStateOf(TodoFilter.ALL) }
    var showEditor by remember { mutableStateOf(false) }
    var editingTodo by remember { mutableStateOf<TodoRecord?>(null) }

    val now = System.currentTimeMillis()
    val todayEnd = remember(now) {
        LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val filtered = remember(items, filter) {
        when (filter) {
            TodoFilter.ALL -> items
            TodoFilter.DONE -> items.filter { it.done }
            TodoFilter.TODAY -> items.filter {
                !it.done && it.deadline != null && it.deadline < todayEnd
            }
            TodoFilter.THREE_DAYS -> items.filter {
                !it.done && it.deadline != null && it.deadline < todayEnd + 2 * 86_400_000L
            }
            TodoFilter.SEVEN_DAYS -> items.filter {
                !it.done && it.deadline != null && it.deadline < todayEnd + 6 * 86_400_000L
            }
            TodoFilter.THIRTY_DAYS -> items.filter {
                !it.done && it.deadline != null && it.deadline < todayEnd + 29 * 86_400_000L
            }
        }
    }
    val openCount = items.count { !it.done }
    val doneCount = items.count { it.done }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("To-do list", fontWeight = FontWeight.Bold)
                        Text(
                            "$openCount open · $doneCount done",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                },
                actions = {
                    if (doneCount > 0) {
                        TextButton(onClick = { viewModel.clearCompleted() }) {
                            Text("Clear done", fontSize = 12.sp)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingTodo = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add to-do", tint = MaterialTheme.colorScheme.onPrimary)
            }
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
                TodoFilter.values().forEach { range ->
                    FilterChip(
                        selected = filter == range,
                        onClick = { filter = range },
                        label = { Text(range.label, fontSize = 12.sp) }
                    )
                }
            }

            Text(
                text = "A deadline automatically creates a linked reminder. No alert setup is needed here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (items.isEmpty()) {
                            "No tasks yet.\nTap + to add tasks; set a deadline to create a reminder automatically."
                        } else {
                            "No tasks in this view."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(filtered, key = { it.id }) { todo ->
                        TodoRow(
                            todo = todo,
                            onCheckedChange = { viewModel.setDone(todo.id, it) },
                            onEdit = {
                                editingTodo = todo
                                showEditor = true
                            },
                            onDelete = { viewModel.deleteTodo(todo) }
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        TodoEditDialog(
            todo = editingTodo,
            onDismiss = { showEditor = false },
            onDelete = { todo ->
                viewModel.deleteTodo(todo)
                showEditor = false
            },
            onSave = { textLines, deadline ->
                val current = editingTodo
                if (current != null) {
                    val text = textLines.firstOrNull()?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        viewModel.updateTodo(current.copy(text = text, deadline = deadline))
                    }
                } else {
                    viewModel.addTodos(textLines, deadline)
                }
                showEditor = false
            }
        )
    }
}

@Composable
private fun TodoRow(
    todo: TodoRecord,
    onCheckedChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val overdue = isTodoOverdue(todo.deadline, todo.done)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = todo.done,
                onCheckedChange = onCheckedChange
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onEdit)
                    .padding(vertical = 6.dp)
            ) {
                Text(
                    text = todo.text,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (todo.done) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (todo.done) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface
                )
                Column(
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    if (todo.deadline != null) {
                        Text(
                            text = "⏰ ${formatTodoDeadline(todo.deadline)}" +
                                    if (overdue) " · overdue" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (overdue) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = "No deadline",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (todo.reminderId != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "🔗 reminder created",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "Edit to-do",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Delete to-do",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun TodoEditDialog(
    todo: TodoRecord?,
    onDismiss: () -> Unit,
    onDelete: (TodoRecord) -> Unit,
    onSave: (List<String>, Long?) -> Unit
) {
    val context = LocalContext.current
    var text by remember(todo?.id) { mutableStateOf(todo?.text ?: "") }
    var deadline by remember(todo?.id) { mutableStateOf(todo?.deadline) }
    val isEdit = todo != null

    Dialog(onDismissRequest = onDismiss) {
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
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isEdit) "Edit to-do" else "Add to-do",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isEdit) {
                        TextButton(onClick = { todo?.let { onDelete(it) } }) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (isEdit) "Task" else "Tasks (one per line)") },
                    placeholder = {
                        Text(
                            "e.g., Buy milk\nCall the bank",
                            fontSize = 14.sp
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 5,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Deadline (optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { pickDeadline(context, deadline) { deadline = it } },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            if (deadline == null) "⏰ Set deadline"
                            else "⏰ ${formatTodoDeadline(deadline)}",
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                    if (deadline != null) {
                        TextButton(onClick = { deadline = null }) {
                            Text("Clear", fontSize = 12.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (deadline == null) {
                        "No reminder until a deadline is set. A deadline creates a reminder automatically."
                    } else {
                        "Saving with this deadline automatically creates a reminder linked to this task."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            if (isEdit) {
                                onSave(listOf(text), deadline)
                            } else {
                                onSave(todoLinesFromInput(text), deadline)
                            }
                        },
                        enabled = text.isNotBlank()
                    ) {
                        Text(if (isEdit) "Save" else "Add")
                    }
                }
            }
        }
    }
}

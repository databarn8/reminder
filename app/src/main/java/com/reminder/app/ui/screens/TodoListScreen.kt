@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.reminder.app.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.reminder.app.data.TodoListRecord
import com.reminder.app.data.TodoRecord
import com.reminder.app.data.TodoSubtask
import com.reminder.app.data.TodoSubtaskCodec
import com.reminder.app.data.todoLinesFromInput
import com.reminder.app.utils.formatTodoDeadline
import com.reminder.app.utils.formatTodoDueDay
import com.reminder.app.utils.formatTodoTimestamp
import com.reminder.app.utils.isTodoOverdue
import com.reminder.app.viewmodel.TodoViewModel
import java.util.Calendar

private enum class TodoFilter(val label: String) {
    ALL("All"),
    DEADLINE("Deadline")
}

private enum class ListGroupFilter(val label: String) {
    ALL("All"),
    WORK("Work"),
    PERSONAL("Personal")
}

private enum class TodoSort(val label: String) {
    DUE("Due soonest"),
    NEWEST("Newest added")
}

private fun filterTodos(all: List<TodoRecord>, filter: TodoFilter): List<TodoRecord> =
    when (filter) {
        TodoFilter.ALL -> all
        TodoFilter.DEADLINE -> all.filter { it.deadline != null }
    }

private fun sortTodos(all: List<TodoRecord>, sort: TodoSort): List<TodoRecord> =
    when (sort) {
        TodoSort.DUE -> all.sortedWith(
            compareBy<TodoRecord> { it.deadline == null }
                .thenBy { it.deadline ?: Long.MAX_VALUE }
                .thenByDescending { it.createdAt }
        )
        TodoSort.NEWEST -> all.sortedByDescending { it.createdAt }
    }

private fun addDays(timestamp: Long, days: Int): Long =
    Calendar.getInstance().apply {
        timeInMillis = timestamp
        add(Calendar.DAY_OF_YEAR, days)
    }.timeInMillis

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
 * To-do lists overview -> tap a list to see and edit its tasks.
 * Every task has its own optional deadline; setting it auto-creates a linked reminder.
 */
@Composable
fun TodoListScreen(
    viewModel: TodoViewModel,
    onBack: () -> Unit,
    onHomeClick: () -> Unit = {},
    openTodoId: String? = null
) {
    val lists by viewModel.lists.collectAsState()
    val allTodos by viewModel.items.collectAsState()

    var selectedListId by remember { mutableStateOf<String?>(null) }
    var showArchived by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<TodoListRecord?>(null) }
    var archiveTarget by remember { mutableStateOf<TodoListRecord?>(null) }
    var showTaskEditor by remember { mutableStateOf(false) }
    var editingTodo by remember { mutableStateOf<TodoRecord?>(null) }

    val selectedList = selectedListId?.let { id -> lists.firstOrNull { it.id == id } }

    // Opening from a reminder's "From To-do list" link goes straight to that task's list.
    LaunchedEffect(openTodoId, lists, allTodos) {
        if (selectedListId == null && !openTodoId.isNullOrBlank()) {
            val listId = allTodos.firstOrNull { it.id == openTodoId }?.listId
            if (listId != null && lists.any { it.id == listId }) {
                selectedListId = listId
            }
        }
    }

    BackHandler(enabled = selectedListId != null) {
        selectedListId = null
    }

    if (selectedList != null) {
        TodoListDetail(
            list = selectedList,
            allTodos = allTodos,
            viewModel = viewModel,
            onBack = { selectedListId = null },
            onHomeClick = onHomeClick,
            onRenameList = {
                editingList = selectedList
                showNameDialog = true
            },
            onArchiveList = { archiveTarget = selectedList },
            onUnarchiveList = { viewModel.setListArchived(selectedList, false) },
            onAddTask = {
                editingTodo = null
                showTaskEditor = true
            },
            onEditTask = { todo ->
                editingTodo = todo
                showTaskEditor = true
            }
        )
    } else {
        TodoListsOverview(
            lists = lists,
            allTodos = allTodos,
            showArchived = showArchived,
            onShowArchivedChange = { showArchived = it },
            onOpenList = { selectedListId = it.id },
            onNewList = {
                editingList = null
                showNameDialog = true
            },
            onRenameList = {
                editingList = it
                showNameDialog = true
            },
            onArchiveList = { archiveTarget = it },
            onUnarchiveList = { viewModel.setListArchived(it, false) },
            onBack = onBack,
            onHomeClick = onHomeClick
        )
    }

    if (showNameDialog) {
        TodoListNameDialog(
            list = editingList,
            onDismiss = { showNameDialog = false },
            onSave = { title, isWork ->
                val current = editingList
                if (current != null) {
                    viewModel.renameList(current, title, isWork)
                } else {
                    val newId = viewModel.createList(title, isWork)
                    showArchived = false
                    selectedListId = newId
                }
                showNameDialog = false
            }
        )
    }

    archiveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { archiveTarget = null },
            title = { Text("Archive list?") },
            text = {
                Text(
                    "\"${target.title}\" will move to Archived. Its tasks and linked reminders stay as they are; you can restore it any time."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setListArchived(target, true)
                    archiveTarget = null
                    if (selectedListId == target.id) selectedListId = null
                }) { Text("Archive") }
            },
            dismissButton = {
                TextButton(onClick = { archiveTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showTaskEditor && selectedList != null) {
        TodoEditDialog(
            todo = editingTodo,
            listTitle = selectedList.title,
            listIsWork = selectedList.isWork,
            onDismiss = { showTaskEditor = false },
            onDelete = { todo ->
                viewModel.deleteTodo(todo)
                showTaskEditor = false
            },
            onSave = { textLines, deadline, note, originalDeadline, subtasks, isWork ->
                val current = editingTodo
                val cleanNote = note?.trim()?.ifBlank { null }
                if (current != null) {
                    val text = textLines.firstOrNull()?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        viewModel.updateTodo(
                            current.copy(
                                text = text,
                                deadline = deadline,
                                note = cleanNote,
                                originalDeadline = originalDeadline,
                                subtasks = TodoSubtaskCodec.encode(subtasks),
                                isWork = isWork
                            )
                        )
                    }
                } else {
                    viewModel.addTodos(selectedList.id, textLines, deadline, cleanNote, isWork)
                }
                showTaskEditor = false
            }
        )
    }
}

@Composable
private fun TodoListsOverview(
    lists: List<TodoListRecord>,
    allTodos: List<TodoRecord>,
    showArchived: Boolean,
    onShowArchivedChange: (Boolean) -> Unit,
    onOpenList: (TodoListRecord) -> Unit,
    onNewList: () -> Unit,
    onRenameList: (TodoListRecord) -> Unit,
    onArchiveList: (TodoListRecord) -> Unit,
    onUnarchiveList: (TodoListRecord) -> Unit,
    onBack: () -> Unit,
    onHomeClick: () -> Unit
) {
    val activeLists = lists.filter { !it.isArchived }
    val archivedLists = lists.filter { it.isArchived }
    val workLists = activeLists.filter { it.isWork }
    val personalLists = activeLists.filter { !it.isWork }
    var groupFilter by remember { mutableStateOf(ListGroupFilter.ALL) }
    val activeIds = remember(activeLists) { activeLists.map { it.id }.toSet() }
    val openActive = allTodos.count { !it.done && it.listId in activeIds }

    val visibleLists = when {
        showArchived -> archivedLists
        groupFilter == ListGroupFilter.ALL -> activeLists
        groupFilter == ListGroupFilter.WORK -> workLists
        else -> personalLists
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("To-do lists", fontWeight = FontWeight.Bold)
                        Text(
                            "$openActive open · ${workLists.size} work · ${personalLists.size} personal",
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
                    IconButton(onClick = { onShowArchivedChange(!showArchived) }) {
                        Icon(
                            Icons.Default.Archive,
                            contentDescription = if (showArchived) "Back to active lists" else "Archived lists",
                            tint = if (showArchived) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (!showArchived) {
                FloatingActionButton(
                    onClick = onNewList,
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "New to-do list",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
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
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = !showArchived && groupFilter == ListGroupFilter.ALL,
                    onClick = {
                        onShowArchivedChange(false)
                        groupFilter = ListGroupFilter.ALL
                    },
                    label = { Text("All (${activeLists.size})", fontSize = 12.sp) }
                )
                FilterChip(
                    selected = !showArchived && groupFilter == ListGroupFilter.WORK,
                    onClick = {
                        onShowArchivedChange(false)
                        groupFilter = ListGroupFilter.WORK
                    },
                    label = { Text("Work (${workLists.size})", fontSize = 12.sp) }
                )
                FilterChip(
                    selected = !showArchived && groupFilter == ListGroupFilter.PERSONAL,
                    onClick = {
                        onShowArchivedChange(false)
                        groupFilter = ListGroupFilter.PERSONAL
                    },
                    label = { Text("Personal (${personalLists.size})", fontSize = 12.sp) }
                )
            }
            Text(
                text = if (showArchived) {
                    "Archived lists — tap Unarchive on a list to move it back."
                } else {
                    "Filter All, Work or Personal — tap a list title to open its tasks and detailed items."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )

            if (visibleLists.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            showArchived -> "No archived lists yet."
                            groupFilter == ListGroupFilter.WORK -> "No Work lists yet.\nTap + to create one and choose Work."
                            groupFilter == ListGroupFilter.PERSONAL -> "No Personal lists yet.\nTap + to create one."
                            else -> "No to-do lists yet.\nTap + to create one, e.g. Shopping."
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
                    if (showArchived) {
                        items(archivedLists, key = { it.id }) { list ->
                            TodoListCard(
                                list = list,
                                todos = allTodos.filter { it.listId == list.id },
                                onOpen = { onOpenList(list) },
                                onRename = { onRenameList(list) },
                                onArchive = { onArchiveList(list) },
                                onUnarchive = { onUnarchiveList(list) }
                            )
                        }
                    } else if (groupFilter == ListGroupFilter.ALL) {
                        if (workLists.isNotEmpty()) {
                            item { TodoListGroupHeader("Work", workLists.size) }
                            items(workLists, key = { it.id }) { list ->
                                TodoListCard(
                                    list = list,
                                    todos = allTodos.filter { it.listId == list.id },
                                    onOpen = { onOpenList(list) },
                                    onRename = { onRenameList(list) },
                                    onArchive = { onArchiveList(list) },
                                    onUnarchive = { onUnarchiveList(list) }
                                )
                            }
                        }
                        if (personalLists.isNotEmpty()) {
                            item { TodoListGroupHeader("Personal", personalLists.size) }
                            items(personalLists, key = { it.id }) { list ->
                                TodoListCard(
                                    list = list,
                                    todos = allTodos.filter { it.listId == list.id },
                                    onOpen = { onOpenList(list) },
                                    onRename = { onRenameList(list) },
                                    onArchive = { onArchiveList(list) },
                                    onUnarchive = { onUnarchiveList(list) }
                                )
                            }
                        }
                    } else {
                        val sectionLists = if (groupFilter == ListGroupFilter.WORK) workLists else personalLists
                        items(sectionLists, key = { it.id }) { list ->
                            TodoListCard(
                                list = list,
                                todos = allTodos.filter { it.listId == list.id },
                                onOpen = { onOpenList(list) },
                                onRename = { onRenameList(list) },
                                onArchive = { onArchiveList(list) },
                                onUnarchive = { onUnarchiveList(list) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoListGroupHeader(title: String, count: Int) {
    Text(
        text = "$title · $count list${if (count != 1) "s" else ""}",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 2.dp)
    )
}

@Composable
private fun TodoListCard(
    list: TodoListRecord,
    todos: List<TodoRecord>,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onArchive: () -> Unit,
    onUnarchive: () -> Unit
) {
    val open = todos.count { !it.done }
    val done = todos.count { it.done }
    val nextDeadline = todos.filter { !it.done && it.deadline != null }.minOfOrNull { it.deadline!! }
    val overdue = nextDeadline != null && nextDeadline < System.currentTimeMillis()
    val isWorkList = list.isWork
    val workBackground = if (isSystemInDarkTheme()) Color(0xFF183B28) else Color(0xFFB7E8C9)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .clickable(onClick = onOpen),
        colors = if (isWorkList) {
            CardDefaults.cardColors(containerColor = workBackground)
        } else {
            CardDefaults.cardColors()
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = list.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (list.isArchived) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f),
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "ARCHIVED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = "$open open · $done done",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (nextDeadline != null) {
                    Text(
                        text = "⏰ next: ${formatTodoDeadline(nextDeadline)}" +
                                if (overdue) " · overdue" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (overdue) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                    )
                } else if (todos.isEmpty()) {
                    Text(
                        text = "No tasks yet",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (list.isArchived) {
                TextButton(onClick = onUnarchive) {
                    Text("Unarchive", fontSize = 12.sp)
                }
            } else {
                IconButton(
                    onClick = onRename,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Rename list",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onArchive,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        Icons.Default.Archive,
                        contentDescription = "Archive list",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TodoListDetail(
    list: TodoListRecord,
    allTodos: List<TodoRecord>,
    viewModel: TodoViewModel,
    onBack: () -> Unit,
    onHomeClick: () -> Unit,
    onRenameList: () -> Unit,
    onArchiveList: () -> Unit,
    onUnarchiveList: () -> Unit,
    onAddTask: () -> Unit,
    onEditTask: (TodoRecord) -> Unit
) {
    val listTodos = allTodos.filter { it.listId == list.id }
    // All is the default; Deadline shows only tasks with a deadline.
    // Sort defaults to due-soonest: overdue first, then nearest upcoming, undated last.
    var filter by remember(list.id) { mutableStateOf(TodoFilter.ALL) }
    var sortMode by remember(list.id) { mutableStateOf(TodoSort.DUE) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val filtered = remember(listTodos, filter, sortMode) {
        sortTodos(filterTodos(listTodos, filter), sortMode)
    }
    val openCount = listTodos.count { !it.done }
    val doneCount = listTodos.count { it.done }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = list.title,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "$openCount open · $doneCount done" + if (list.isArchived) " · archived" else "",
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
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back to lists")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onRenameList) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Rename list",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (list.isArchived) {
                        TextButton(onClick = onUnarchiveList) {
                            Text("Unarchive", fontSize = 12.sp)
                        }
                    } else {
                        IconButton(onClick = onArchiveList) {
                            Icon(
                                Icons.Default.Archive,
                                contentDescription = "Archive list",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddTask,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Add task to ${list.title}",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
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
                Box {
                    TextButton(
                        onClick = { sortMenuExpanded = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("Sort: ${sortMode.label} ▾", fontSize = 12.sp)
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        TodoSort.values().forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    sortMode = option
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (list.isArchived) {
                        "Archived list — still editable. Tap Unarchive to move it back to Active."
                    } else {
                        "Plan your tasks here. Use the Deadline filter to see only tasks with a deadline."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (doneCount > 0) {
                    TextButton(
                        onClick = { viewModel.clearCompleted(list.id) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("Clear done", fontSize = 11.sp)
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (listTodos.isEmpty()) {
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
                            onEdit = { onEditTask(todo) },
                            onDelete = { viewModel.deleteTodo(todo) },
                            onSubtasksChange = { subs ->
                                viewModel.updateTodo(
                                    todo.copy(subtasks = TodoSubtaskCodec.encode(subs))
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoRow(
    todo: TodoRecord,
    onCheckedChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSubtasksChange: (List<TodoSubtask>) -> Unit = {}
) {
    val overdue = isTodoOverdue(todo.deadline, todo.done)
    val subtasks = remember(todo.subtasks) { todo.subtaskList() }
    val overdueBackground = if (isSystemInDarkTheme()) Color(0xFF4A2F1F) else Color(0xFFFFF0D9)
    val workBackground = if (isSystemInDarkTheme()) Color(0xFF183B28) else Color(0xFFB7E8C9)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        colors = when {
            overdue -> CardDefaults.cardColors(containerColor = overdueBackground)
            todo.isWork -> CardDefaults.cardColors(containerColor = workBackground)
            else -> CardDefaults.cardColors()
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // A task that has detailed items is a heading for those items:
            // the detailed items carry the circular checks, so the parent
            // circle is removed. Ordinary tasks keep their own circle.
            if (subtasks.isEmpty()) {
                IconButton(
                    onClick = { onCheckedChange(!todo.done) },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = if (todo.done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (todo.done) "Mark as not done" else "Mark as done",
                        tint = if (todo.done) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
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
                if (todo.isWork) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "💼 Work",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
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
                        if (todo.originalDeadline != null && todo.originalDeadline != todo.deadline) {
                            Text(
                                text = "↩ Original due: ${formatTodoDueDay(todo.originalDeadline)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = "No deadline",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!todo.note.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "📝 ${todo.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (todo.done) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "📝 Tap to add a note about what was done",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (subtasks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        subtasks.forEach { sub ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSubtasksChange(
                                            subtasks.map {
                                                if (it.id == sub.id) it.copy(done = !it.done) else it
                                            }
                                        )
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (sub.done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (sub.done) "Detailed task done" else "Detailed task not done",
                                    tint = if (sub.done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = sub.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    textDecoration = if (sub.done) TextDecoration.LineThrough else TextDecoration.None,
                                    color = if (sub.done) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    val checkedLabel = if (todo.done) {
                        " · Checked " + (todo.checkedAt?.let { formatTodoTimestamp(it) } ?: "time not recorded")
                    } else {
                        ""
                    }
                    Text(
                        text = "🕒 Created ${formatTodoTimestamp(todo.createdAt)}$checkedLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
private fun TodoListNameDialog(
    list: TodoListRecord?,
    onDismiss: () -> Unit,
    onSave: (String, Boolean) -> Unit
) {
    var title by remember(list?.id) { mutableStateOf(list?.title ?: "") }
    var isWork by remember(list?.id) { mutableStateOf(list?.isWork ?: false) }
    val isEdit = list != null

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
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isEdit) "Rename list" else "New to-do list",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("Cancel", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { onSave(title, isWork) },
                        enabled = title.isNotBlank(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(if (isEdit) "Save" else "Create", fontSize = 13.sp)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("List title") },
                        placeholder = { Text("e.g., Shopping, Tell wife, Call Lauren", fontSize = 14.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "List type",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = isWork,
                            onClick = { isWork = true },
                            label = { Text("💼 Work", fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = !isWork,
                            onClick = { isWork = false },
                            label = { Text("Personal", fontSize = 12.sp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoEditDialog(
    todo: TodoRecord?,
    listTitle: String,
    listIsWork: Boolean,
    onDismiss: () -> Unit,
    onDelete: (TodoRecord) -> Unit,
    onSave: (List<String>, Long?, String?, Long?, List<TodoSubtask>, Boolean) -> Unit
) {
    val context = LocalContext.current
    var text by remember(todo?.id) { mutableStateOf(todo?.text ?: "") }
    var deadline by remember(todo?.id) { mutableStateOf(todo?.deadline) }
    var originalDeadline by remember(todo?.id) {
        mutableStateOf(todo?.originalDeadline ?: todo?.deadline)
    }
    var note by remember(todo?.id) { mutableStateOf(todo?.note ?: "") }
    var subtasks by remember(todo?.id) { mutableStateOf(todo?.subtaskList().orEmpty()) }
    var newSubtask by remember(todo?.id) { mutableStateOf("") }
    var isWork by remember(todo?.id) {
        mutableStateOf(todo?.isWork ?: listIsWork)
    }
    val isEdit = todo != null

    fun applyDeadline(newDeadline: Long?) {
        if (newDeadline == null) {
            deadline = null
            originalDeadline = null
        } else {
            if (originalDeadline == null) originalDeadline = newDeadline
            deadline = newDeadline
        }
    }
    fun extendBy(days: Int) {
        deadline?.let { applyDeadline(addDays(it, days)) }
    }
    fun saveCurrent() {
        if (isEdit) {
            onSave(listOf(text), deadline, note, originalDeadline, subtasks, isWork)
        } else {
            onSave(todoLinesFromInput(text), deadline, note, originalDeadline, emptyList(), isWork)
        }
    }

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
                modifier = Modifier.padding(14.dp)
            ) {
                // Save/Add stays at the top, above the keyboard and long lists.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isEdit) "Edit to-do" else "Add to $listTitle",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isEdit) {
                        IconButton(
                            onClick = { todo?.let { onDelete(it) } },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete to-do",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("Cancel", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { saveCurrent() },
                        enabled = text.isNotBlank(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(if (isEdit) "Save" else "Add", fontSize = 13.sp)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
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
                Spacer(modifier = Modifier.height(6.dp))
                FilterChip(
                    selected = isWork,
                    onClick = { isWork = !isWork },
                    label = { Text("💼 Work", fontSize = 12.sp) }
                )
                if (!isEdit) {
                    Text(
                        text = "After adding, tap the task to add detailed items.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isEdit) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Detailed tasks",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (subtasks.isEmpty()) {
                        Text(
                            text = "No detailed tasks yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    subtasks.forEach { sub ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    subtasks = subtasks.map {
                                        if (it.id == sub.id) it.copy(done = !it.done) else it
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (sub.done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (sub.done) "Detailed task done" else "Detailed task not done",
                                    tint = if (sub.done) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = sub.text,
                                style = MaterialTheme.typography.bodySmall,
                                textDecoration = if (sub.done) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (sub.done) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { subtasks = subtasks.filter { it.id != sub.id } },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete detailed task",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newSubtask,
                            onValueChange = { newSubtask = it },
                            placeholder = { Text("Add detailed task…", fontSize = 13.sp) },
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
                        )
                        Button(
                            onClick = {
                                val lines = todoLinesFromInput(newSubtask)
                                if (lines.isNotEmpty()) {
                                    subtasks = subtasks + lines.map { TodoSubtask(text = it) }
                                    newSubtask = ""
                                }
                            },
                            enabled = newSubtask.isNotBlank(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("+ Add item", fontSize = 11.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Note (optional — what was done)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("e.g., Paid the bill, called back", fontSize = 14.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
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
                        onClick = { pickDeadline(context, deadline) { applyDeadline(it) } },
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
                        TextButton(onClick = { applyDeadline(null) }) {
                            Text("Clear", fontSize = 12.sp)
                        }
                    }
                }
                if (deadline != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Extend:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf("+1 day" to 1, "+3 days" to 3, "+1 week" to 7).forEach { (label, days) ->
                            OutlinedButton(
                                onClick = { extendBy(days) },
                                modifier = Modifier.height(32.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(label, fontSize = 11.sp)
                            }
                        }
                    }
                    val orig = originalDeadline
                    if (orig != null && orig != deadline) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "↩ Original due kept: ${formatTodoDueDay(orig)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (deadline == null) {
                        "No deadline set."
                    } else {
                        "Deadline is optional — use the Deadline filter to see dated tasks."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (todo != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = buildString {
                            append("🕒 Created: ${formatTodoTimestamp(todo.createdAt)}")
                            todo.updatedAt?.let { append("\n✏️ Last updated: ${formatTodoTimestamp(it)}") }
                            append(
                                when {
                                    todo.done && todo.checkedAt != null ->
                                        "\n✅ Checked: ${formatTodoTimestamp(todo.checkedAt)}"
                                    todo.done -> "\n✅ Checked: time not recorded"
                                    else -> "\n⬜ Checked: not yet"
                                }
                            )
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            }
        }
    }
}

package com.reminder.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminder.app.data.Reminder
import com.reminder.app.data.TodoRecord
import com.reminder.app.ui.calendar.CalendarViewType
import com.reminder.app.ui.calendar.CalendarUtils
import com.reminder.app.viewmodel.ReminderViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private fun todoDate(todo: TodoRecord): LocalDate? =
    todo.deadline?.let {
        java.time.Instant.ofEpochMilli(it)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
    }

private fun todosOnDate(todos: List<TodoRecord>, date: LocalDate): List<TodoRecord> =
    todos.filter { todoDate(it) == date }

@Composable
private fun todoAccentColor(): Color =
    if (isSystemInDarkTheme()) Color(0xFF4DB6AC) else Color(0xFF00796B)

@Composable
private fun todoDayContainerColor(): Color =
    if (isSystemInDarkTheme()) Color(0xFF123C3A) else Color(0xFFE0F2F1)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    viewModel: ReminderViewModel,
    onBack: () -> Unit,
    onAddReminder: () -> Unit,
    onReminderClick: (Reminder) -> Unit,
    onAddReminderWithDate: (LocalDate) -> Unit = { onAddReminder() },
    onHomeClick: () -> Unit = {},
    newsCounts: Map<LocalDate, Int> = emptyMap(),
    todoItems: List<TodoRecord> = emptyList(),
    onTodoClick: (TodoRecord) -> Unit = {}
) {
    val reminders by viewModel.reminders.collectAsState()
    var currentDate by remember { mutableStateOf(LocalDate.now()) }
    var currentViewType by remember { mutableStateOf(CalendarViewType.MONTHLY) }
    
    // Helper function to get reminders for a specific date
    fun getRemindersForDate(date: LocalDate): List<Reminder> {
        return reminders.filter { reminder ->
            val reminderDate = java.time.Instant.ofEpochMilli(reminder.reminderTime)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
            reminderDate == date
        }
    }
    fun getTodosForDate(date: LocalDate): List<TodoRecord> = todosOnDate(todoItems, date)
    
    val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    // Empty title - no text
                },
                navigationIcon = {
                    Row {
                        // Home icon - first position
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
                    Row {
                        // View toggle buttons - icons only
                        FilterChip(
                            onClick = { currentViewType = CalendarViewType.DAILY },
                            label = { Icon(Icons.Default.ViewDay, contentDescription = "Day", modifier = Modifier.size(16.dp)) },
                            selected = currentViewType == CalendarViewType.DAILY,
                            modifier = Modifier.height(32.dp).padding(end = 2.dp)
                        )
                        FilterChip(
                            onClick = { currentViewType = CalendarViewType.WEEKLY },
                            label = { Icon(Icons.Default.ViewWeek, contentDescription = "Week", modifier = Modifier.size(16.dp)) },
                            selected = currentViewType == CalendarViewType.WEEKLY,
                            modifier = Modifier.height(32.dp).padding(end = 2.dp)
                        )
                        FilterChip(
                            onClick = { currentViewType = CalendarViewType.MONTHLY },
                            label = { Icon(Icons.Default.CalendarMonth, contentDescription = "Month", modifier = Modifier.size(16.dp)) },
                            selected = currentViewType == CalendarViewType.MONTHLY,
                            modifier = Modifier.height(32.dp).padding(end = 2.dp)
                        )
                        FilterChip(
                            onClick = { currentViewType = CalendarViewType.YEARLY },
                            label = { Icon(Icons.Default.Event, contentDescription = "Year", modifier = Modifier.size(16.dp)) },
                            selected = currentViewType == CalendarViewType.YEARLY,
                            modifier = Modifier.height(32.dp)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddReminder
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Reminder")
            }
        }
        ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) {
            // Navigation controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    currentDate = when (currentViewType) {
                        CalendarViewType.DAILY -> currentDate.minusDays(1)
                        CalendarViewType.WEEKLY -> currentDate.minusWeeks(1)
                        CalendarViewType.MONTHLY -> currentDate.minusMonths(1)
                        CalendarViewType.YEARLY -> currentDate.minusYears(1)
                        else -> currentDate.minusMonths(1) // Default to monthly navigation
                    }
                }) {
                    Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Previous")
                }

                Text(
                    text = "${reminders.size} reminder${if (reminders.size != 1) "s" else ""} · " +
                            "${todoItems.count { it.deadline != null }} to-do" +
                            if (todoItems.count { it.deadline != null } != 1) "s" else "",
                    style = MaterialTheme.typography.bodyMedium
                )

                IconButton(onClick = {
                    currentDate = when (currentViewType) {
                        CalendarViewType.DAILY -> currentDate.plusDays(1)
                        CalendarViewType.WEEKLY -> currentDate.plusWeeks(1)
                        CalendarViewType.MONTHLY -> currentDate.plusMonths(1)
                        CalendarViewType.YEARLY -> currentDate.plusYears(1)
                        else -> currentDate.plusMonths(1) // Default to monthly navigation
                    }
                }) {
                    Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Next")
                }
            }

            // Today button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    onClick = { currentDate = LocalDate.now() },
                    label = { 
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Event,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).padding(end = 4.dp)
                            )
                            Text("Today")
                        }
                    },
                    selected = currentDate == LocalDate.now()
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            
            // Show different views based on selected view type
            when (currentViewType) {
                CalendarViewType.DAILY -> {
                    DailyView(
                        currentDate = currentDate,
                        reminders = getRemindersForDate(currentDate),
                        todos = getTodosForDate(currentDate),
                        onReminderClick = onReminderClick,
                        onTodoClick = onTodoClick,
                        onDateClick = { date -> currentDate = date }
                    )
                }
                CalendarViewType.WEEKLY -> {
                    WeeklyView(
                        currentDate = currentDate,
                        reminders = reminders,
                        todoItems = todoItems,
                        onReminderClick = onReminderClick,
                        onTodoClick = onTodoClick,
                        onDateClick = { date -> currentDate = date }
                    )
                }
                 CalendarViewType.MONTHLY -> {
                    MonthlyView(
                        currentDate = currentDate,
                        reminders = reminders,
                        todoItems = todoItems,
                        onReminderClick = onReminderClick,
                        currentViewType = currentViewType,
                        newsCounts = newsCounts,
                        onDateClick = { date ->
                            val dayReminders = getRemindersForDate(date)
                            val dayTodos = getTodosForDate(date)
                            currentDate = date
                            if (dayReminders.isNotEmpty()) {
                                onReminderClick(dayReminders.first())
                            } else if (dayTodos.isNotEmpty()) {
                                // A day with only to-dos opens its day view.
                                currentViewType = CalendarViewType.DAILY
                            } else {
                                onAddReminderWithDate(date)
                            }
                        }
                    )
                }
                 CalendarViewType.YEARLY -> {
                    YearlyView(
                        currentDate = currentDate,
                        reminders = reminders,
                        todoItems = todoItems,
                        onReminderClick = onReminderClick,
                        onDateClick = { date ->
                            android.util.Log.d("CalendarTest", "CalendarScreen YearlyView onDateClick: $date - switching to monthly view")
                            currentDate = date
                            currentViewType = CalendarViewType.MONTHLY
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun DailyView(
    currentDate: LocalDate,
    reminders: List<Reminder>,
    todos: List<TodoRecord> = emptyList(),
    onReminderClick: (Reminder) -> Unit,
    onTodoClick: (TodoRecord) -> Unit = {},
    onDateClick: (LocalDate) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = currentDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                textAlign = TextAlign.Center
            )
            
            Text(
                text = "${reminders.size} reminder${if (reminders.size != 1) "s" else ""} · " +
                        "${todos.size} to-do${if (todos.size != 1) "s" else ""}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            
            if (reminders.isEmpty() && todos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.EventBusy,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No reminders or to-dos for this day",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(reminders.size) { index ->
                        val reminder = reminders[index]
                        ReminderItem(
                            reminder = reminder,
                            onClick = { onReminderClick(reminder) }
                        )
                    }
                    if (todos.isNotEmpty()) {
                        item {
                            Text(
                                text = "To-dos",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(todos.size) { index ->
                            val todo = todos[index]
                            TodoCalendarItem(
                                todo = todo,
                                onClick = { onTodoClick(todo) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WeeklyView(
    currentDate: LocalDate,
    reminders: List<Reminder>,
    todoItems: List<TodoRecord> = emptyList(),
    onReminderClick: (Reminder) -> Unit,
    onTodoClick: (TodoRecord) -> Unit = {},
    onDateClick: (LocalDate) -> Unit
) {
    val weekStart = currentDate.with(java.time.DayOfWeek.MONDAY)
    val dayHeaders = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    
    // Helper function to get reminders for a specific date
    fun getRemindersForDate(date: LocalDate): List<Reminder> {
        return reminders.filter { reminder ->
            val reminderDate = java.time.Instant.ofEpochMilli(reminder.reminderTime)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
            reminderDate == date
        }
    }
    
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = currentDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                textAlign = TextAlign.Center
            )
            
            LazyVerticalGrid(
                columns = GridCells.Fixed(7),
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Day headers
                items(dayHeaders) { day ->
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
                
                // Week days
                items((0..6).toList()) { dayOffset ->
                    val date = weekStart.plusDays(dayOffset.toLong())
                    val dayReminders = getRemindersForDate(date)
                    val dayTodos = todosOnDate(todoItems, date)
                    val isToday = date == LocalDate.now()
                    
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.8f)
                            .clickable(
                                onClick = { 
                                    onDateClick(date)
                                    android.util.Log.d("CalendarTest", "Week view clicked: $date with ${dayReminders.size} reminders")
                                },
                                enabled = true,
                                onClickLabel = "Select date $date"
                            )
                            .pointerInput(date) {
                                detectTapGestures(
                                    onTap = {
                                        android.util.Log.d("CalendarTest", "Week view TAP DETECTED for date: $date")
                                        onDateClick(date)
                                    }
                                )
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = when {
                                isToday -> MaterialTheme.colorScheme.primaryContainer
                                dayReminders.isNotEmpty() -> MaterialTheme.colorScheme.secondaryContainer
                                dayTodos.isNotEmpty() -> todoDayContainerColor()
                                else -> MaterialTheme.colorScheme.surface
                            }
                        ),
                        elevation = CardDefaults.cardElevation(
                            defaultElevation = if (isToday) 4.dp else 1.dp
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                            )
                            
                            if (dayReminders.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary,
                                            CircleShape
                                        )
                                )
                                Text(
                                    text = "${dayReminders.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 8.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (dayTodos.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Checklist,
                                        contentDescription = "To-dos",
                                        tint = todoAccentColor(),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${dayTodos.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = todoAccentColor()
                                    )
                                }
                            }
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Selected day details
            val selectedDayReminders = getRemindersForDate(currentDate)
            val selectedDayTodos = todosOnDate(todoItems, currentDate)
            Text(
                text = "Reminders & to-dos for ${currentDate.format(DateTimeFormatter.ofPattern("EEEE, MMMM d"))}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            
            if (selectedDayReminders.isEmpty() && selectedDayTodos.isEmpty()) {
                Text(
                    text = "No reminders or to-dos selected",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(200.dp)
                ) {
                    items(selectedDayReminders.size) { index ->
                        val reminder = selectedDayReminders[index]
                        ReminderItem(
                            reminder = reminder,
                            onClick = { onReminderClick(reminder) }
                        )
                    }
                    items(selectedDayTodos.size) { index ->
                        val todo = selectedDayTodos[index]
                        TodoCalendarItem(
                            todo = todo,
                            onClick = { onTodoClick(todo) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MonthlyView(
    currentDate: LocalDate,
    reminders: List<Reminder>,
    todoItems: List<TodoRecord> = emptyList(),
    onReminderClick: (Reminder) -> Unit,
    currentViewType: CalendarViewType,
    onDateClick: (LocalDate) -> Unit,
    newsCounts: Map<LocalDate, Int> = emptyMap()
) {
    // Helper function to get reminders for a specific date
    fun getRemindersForDate(date: LocalDate): List<Reminder> {
        return reminders.filter { reminder ->
            val reminderDate = java.time.Instant.ofEpochMilli(reminder.reminderTime)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
            reminderDate == date
        }
    }
    
    val yearMonth = YearMonth.from(currentDate)
    val daysInMonth = yearMonth.lengthOfMonth()
    val firstDayOfMonth = currentDate.withDayOfMonth(1)
    // Fix: Convert dayOfWeek (1=Monday, 7=Sunday) to 0-based index with Sunday=6
    // Java's DayOfWeek: Monday=1, Tuesday=2, ..., Sunday=7
    // We want: Monday=0, Tuesday=1, ..., Saturday=5, Sunday=6
    val firstDayOfWeek = firstDayOfMonth.dayOfWeek.value - 1  // This correctly maps Monday(1)->0, Tuesday(2)->1, ..., Sunday(7)->6
    val calendarDays = (0 until firstDayOfWeek).map { null } + (1..daysInMonth).toList()
    val dayHeaders = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // Show dynamic date text in shaded area for all views with different formats
            when (currentViewType) {
                CalendarViewType.DAILY -> {
                    Text(
                        text = currentDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        textAlign = TextAlign.Center
                    )
                }
                CalendarViewType.WEEKLY -> {
                    Text(
                        text = currentDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        textAlign = TextAlign.Center
                    )
                }
                CalendarViewType.MONTHLY -> {
                    Text(
                        text = currentDate.format(DateTimeFormatter.ofPattern("MMM yyyy")),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        textAlign = TextAlign.Center
                    )
                }
                CalendarViewType.YEARLY -> {
                    Text(
                        text = currentDate.format(DateTimeFormatter.ofPattern("yyyy")),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Legend so the to-do icon on day cells is easy to recognise
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Reminders",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(16.dp))
                Icon(
                    Icons.Default.Checklist,
                    contentDescription = null,
                    tint = todoAccentColor(),
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "To-dos (deadline day)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(7),
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Day headers
                items(dayHeaders) { day ->
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
                
                // Calendar days
                items(calendarDays) { day ->
                    if (day != null) {
                        val date = currentDate.withDayOfMonth(day)
                        val dayReminders = getRemindersForDate(date)
                        val dayTodos = todosOnDate(todoItems, date)
                        val isToday = date == LocalDate.now()
                        
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.92f),
                            colors = CardDefaults.cardColors(
                                containerColor = when {
                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                    dayReminders.isNotEmpty() -> MaterialTheme.colorScheme.secondaryContainer
                                    dayTodos.isNotEmpty() -> todoDayContainerColor()
                                    else -> MaterialTheme.colorScheme.surface
                                }
                            ),
                            elevation = CardDefaults.cardElevation(
                                defaultElevation = if (isToday) 4.dp else 1.dp
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        onClick = { 
                                            android.util.Log.d("CalendarTest", "BOX CLICKED: $date with ${dayReminders.size} reminders")
                                            android.util.Log.d("CalendarTest", "Click timestamp: ${System.currentTimeMillis()}")
                                            onDateClick(date)
                                            android.util.Log.d("CalendarTest", "onDateClick completed")
                                        },
                                        enabled = true,
                                        onClickLabel = "Select date $date"
                                    )
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onTap = {
                                                android.util.Log.d("CalendarTest", "TAP DETECTED for date: $date")
                                                onDateClick(date)
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = day.toString(),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                                    )
                                    
                                    if (dayReminders.isNotEmpty()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            repeat(minOf(3, dayReminders.size)) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(4.dp)
                                                        .background(
                                                            MaterialTheme.colorScheme.primary,
                                                            CircleShape
                                                        )
                                                )
                                            }
                                        }
                                        if (dayReminders.size > 3) {
                                            Text(
                                                text = "+${dayReminders.size - 3}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 6.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        
                                        // Show first reminder preview if there's space
                                        if (dayReminders.size == 1) {
                                            Text(
                                                text = dayReminders.first().content.take(8) + if (dayReminders.first().content.length > 8) "..." else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(top = 2.dp)
                                            )
                                        }
                                    }
                                    if (dayTodos.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .background(
                                                    todoAccentColor().copy(alpha = 0.18f),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .padding(horizontal = 4.dp, vertical = 1.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Checklist,
                                                contentDescription = "To-dos due this day",
                                                tint = todoAccentColor(),
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "${dayTodos.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = todoAccentColor()
                                            )
                                        }
                                    }
                                    val newsToday = newsCounts[date] ?: 0
                                    if (newsToday > 0) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(top = 2.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(4.dp)
                                                    .background(Color(0xFF1565C0), CircleShape)
                                            )
                                            Text(
                                                text = "$newsToday",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 6.sp,
                                                color = Color(0xFF1565C0),
                                                modifier = Modifier.padding(start = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Empty cell for alignment
                        Spacer(modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun YearlyView(
    currentDate: LocalDate,
    reminders: List<Reminder>,
    todoItems: List<TodoRecord> = emptyList(),
    onReminderClick: (Reminder) -> Unit,
    onDateClick: (LocalDate) -> Unit
) {
    val year = currentDate.year
    val months = (1..12).toList()
    val monthNames = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
    
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = currentDate.format(DateTimeFormatter.ofPattern("yyyy")),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                textAlign = TextAlign.Center
            )
            
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(months) { month ->
                    val monthReminders = reminders.filter { reminder ->
                        val reminderDate = java.time.Instant.ofEpochMilli(reminder.reminderTime)
                            .atZone(java.time.ZoneId.systemDefault())
                            .toLocalDate()
                        reminderDate.year == year && reminderDate.monthValue == month
                    }
                    val monthTodos = todoItems.filter { todo ->
                        val d = todoDate(todo)
                        d != null && d.year == year && d.monthValue == month
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.2f)
                            .clickable(
                                onClick = { 
                                    android.util.Log.d("CalendarTest", "Year view CLICKED: month $month with ${monthReminders.size} reminders")
                                    val newDate = CalendarUtils.dateForMonthSelection(currentDate, month)
                                    android.util.Log.d("CalendarTest", "Year view calling onDateClick with: $newDate")
                                    onDateClick(newDate)
                                    android.util.Log.d("CalendarTest", "Year view onDateClick returned")
                                },
                                enabled = true,
                                onClickLabel = "Select month $month"
                            )
                            .pointerInput(month) {
                                detectTapGestures(
                                    onTap = {
                                        android.util.Log.d("CalendarTest", "Year view TAP DETECTED for month: $month")
                                        val newDate = CalendarUtils.dateForMonthSelection(currentDate, month)
                                        onDateClick(newDate)
                                    }
                                )
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = monthNames[month - 1],
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            
                            if (monthReminders.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary,
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${monthReminders.size}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                                
                                // Show first reminder preview
                                monthReminders.firstOrNull()?.let { reminder ->
                                    Text(
                                        text = reminder.content.take(12) + if (reminder.content.length > 12) "..." else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                                if (monthReminders.size > 1) {
                                    Text(
                                        text = "+${monthReminders.size - 1} more",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(
                                            MaterialTheme.colorScheme.surfaceVariant,
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "0",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (monthTodos.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Checklist,
                                        contentDescription = "To-dos",
                                        tint = todoAccentColor(),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${monthTodos.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = todoAccentColor()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TodoCalendarItem(
    todo: TodoRecord,
    onClick: () -> Unit
) {
    val deadline = todo.deadline
    val deadlineText = if (deadline != null) {
        java.time.Instant.ofEpochMilli(deadline)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDateTime()
            .format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))
    } else {
        "No deadline"
    }
    val workBackground = if (isSystemInDarkTheme()) Color(0xFF183B28) else Color(0xFFB7E8C9)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (todo.isWork) workBackground else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Checklist,
                contentDescription = "To-do",
                tint = todoAccentColor(),
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = todo.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = (if (todo.done) "Done · " else "To-do · ") + deadlineText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (todo.isWork) {
                Text(
                    text = "💼 Work",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun ReminderItem(
    reminder: Reminder,
    onClick: () -> Unit
) {
    val reminderTime = java.time.Instant.ofEpochMilli(reminder.reminderTime)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalDateTime()
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = reminder.content,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = reminderTime.format(DateTimeFormatter.ofPattern("MMM d, h:mm a")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // Priority indicator
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        when (reminder.importance) {
                            in 8..10 -> Color.Red
                            in 6..7 -> Color(0xFFFFA500)
                            in 4..5 -> Color.Blue
                            else -> Color.Green
                        },
                        CircleShape
                    )
            )
        }
    }
}
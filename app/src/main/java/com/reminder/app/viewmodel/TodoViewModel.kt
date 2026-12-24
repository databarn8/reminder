package com.reminder.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.reminder.app.data.Reminder
import com.reminder.app.data.ReminderDao
import com.reminder.app.data.TodoDao
import com.reminder.app.data.TodoListRecord
import com.reminder.app.data.TodoRecord
import com.reminder.app.utils.NotificationScheduler
import com.reminder.app.utils.ReminderDateUtils
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Standalone to-do list. No alarm/alert setup lives here: a to-do only gets
 * an optional deadline, and setting that deadline creates (or updates) a
 * normal reminder linked back to this to-do row.
 */
class TodoViewModel(
    private val todoDao: TodoDao,
    private val reminderDao: ReminderDao,
    private val application: Application
) : AndroidViewModel(application) {

    val lists: StateFlow<List<TodoListRecord>> = todoDao.lists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val items: StateFlow<List<TodoRecord>> = todoDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // Migrated/imported to-dos can have a deadline without a reminder yet.
        viewModelScope.launch {
            todoDao.needingReminder().forEach { todo ->
                runCatching { syncReminder(todo) }
                    .onFailure { android.util.Log.e("TodoViewModel", "Could not link reminder: ${it.message}") }
            }
        }
    }

    /** Creates a named list and returns its id so the screen can open it. */
    fun createList(title: String): String {
        val clean = title.trim()
        val id = UUID.randomUUID().toString()
        viewModelScope.launch {
            todoDao.insertList(
                TodoListRecord(
                    id = id,
                    title = clean,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
        return id
    }

    fun renameList(list: TodoListRecord, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val updated = list.copy(title = clean)
            todoDao.updateList(updated)
            // Keep the origin label on linked reminder cards in step
            val category = "To-do · $clean"
            todoDao.itemsOnceForList(list.id).forEach { item ->
                val reminderId = item.reminderId ?: return@forEach
                val reminder = reminderDao.getReminderById(reminderId) ?: return@forEach
                reminderDao.updateReminder(reminder.copy(category = category))
            }
        }
    }

    fun setListArchived(list: TodoListRecord, archived: Boolean) {
        viewModelScope.launch {
            todoDao.setListArchived(
                list.id,
                archived,
                if (archived) System.currentTimeMillis() else null
            )
        }
    }

    fun addTodos(listId: String, lines: List<String>, deadline: Long?, note: String? = null) {
        if (lines.isEmpty()) return
        val cleanNote = note?.trim()?.ifBlank { null }
        viewModelScope.launch {
            lines.forEach { line ->
                val text = line.trim()
                if (text.isEmpty()) return@forEach
                val now = System.currentTimeMillis()
                val todo = TodoRecord(
                    id = UUID.randomUUID().toString(),
                    text = text,
                    deadline = deadline,
                    createdAt = now,
                    listId = listId,
                    note = cleanNote,
                    updatedAt = now,
                    originalDeadline = deadline
                )
                todoDao.insert(todo)
                if (deadline != null) syncReminder(todo)
            }
        }
    }

    fun updateTodo(todo: TodoRecord) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val normalized = when {
                todo.deadline == null -> todo.copy(originalDeadline = null, updatedAt = now)
                todo.originalDeadline == null -> todo.copy(originalDeadline = todo.deadline, updatedAt = now)
                else -> todo.copy(updatedAt = now)
            }
            todoDao.update(normalized)
            syncReminder(normalized)
        }
    }

    fun setDone(id: String, done: Boolean) {
        viewModelScope.launch {
            val todo = todoDao.byId(id) ?: return@launch
            val now = System.currentTimeMillis()
            val updated = todo.copy(
                done = done,
                checkedAt = if (done) now else null,
                updatedAt = now
            )
            todoDao.update(updated)
            syncReminder(updated)
        }
    }

    fun deleteTodo(todo: TodoRecord) {
        viewModelScope.launch {
            deleteLinkedReminder(todo.reminderId)
            todoDao.delete(todo)
        }
    }

    fun clearCompleted(listId: String) {
        viewModelScope.launch {
            items.value.filter { it.listId == listId && it.done }.forEach { todo ->
                deleteLinkedReminder(todo.reminderId)
                todoDao.delete(todo)
            }
        }
    }

    private suspend fun deleteLinkedReminder(reminderId: Int?) {
        if (reminderId == null) return
        val reminder = reminderDao.getReminderById(reminderId) ?: return
        NotificationScheduler.cancelReminder(application, reminder.id)
        reminderDao.deleteReminder(reminder)
    }

    /**
     * Keeps the linked reminder in step with the to-do:
     * - deadline present and not done -> create one (or update time/text)
     * - no deadline or done -> remove the reminder and clear the link
     */
    private suspend fun syncReminder(todo: TodoRecord) {
        val existing = todo.reminderId?.let { reminderDao.getReminderById(it) }
        val shouldHaveReminder = !todo.done && todo.deadline != null

        if (!shouldHaveReminder) {
            if (existing != null) {
                NotificationScheduler.cancelReminder(application, existing.id)
                reminderDao.deleteReminder(existing)
            }
            if (todo.reminderId != null) {
                todoDao.update(todo.copy(reminderId = null))
            }
            return
        }

        val deadline = todo.deadline!!
        val dateTime = Instant.ofEpochMilli(deadline)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
        val listTitle = todo.listId?.let { todoDao.listById(it)?.title } ?: "General"
        val category = "To-do · $listTitle"
        val base = existing ?: Reminder(
            content = todo.text,
            category = category,
            importance = 5,
            reminderTime = deadline,
            whenDay = ReminderDateUtils.dayLabel(dateTime.toLocalDate()),
            whenTime = ReminderDateUtils.time(dateTime.toLocalTime()),
            repeatType = "none",
            repeatInterval = 1,
            alertLevel = "LOW",
            linkedTodoId = todo.id
        )
        val linkedReminder = base.copy(
            content = todo.text,
            category = category,
            reminderTime = deadline,
            whenDay = ReminderDateUtils.dayLabel(dateTime.toLocalDate()),
            whenTime = ReminderDateUtils.time(dateTime.toLocalTime()),
            linkedTodoId = todo.id,
            isCompleted = false,
            completedDate = null,
            isArchived = false,
            archivedDate = null,
            isDeleted = false,
            deletedDate = null
        )

        if (existing != null) {
            reminderDao.updateReminder(linkedReminder)
            NotificationScheduler.cancelReminder(application, existing.id)
            NotificationScheduler.scheduleReminder(application, linkedReminder)
        } else {
            val newId = reminderDao.insertReminder(linkedReminder).toInt()
            val created = linkedReminder.copy(id = newId)
            NotificationScheduler.scheduleReminder(application, created)
            todoDao.update(todo.copy(reminderId = newId))
        }
    }
}

class TodoViewModelFactory(
    private val todoDao: TodoDao,
    private val reminderDao: ReminderDao,
    private val application: Application
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        TodoViewModel(todoDao, reminderDao, application) as T
}

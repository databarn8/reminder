package com.reminder.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A standalone to-do task. It is not nested inside a reminder: a reminder is
 * created (and linked by [reminderId]) only when a deadline is set.
 */
@Entity(tableName = "todo_items")
data class TodoRecord(
    @PrimaryKey val id: String,
    val text: String,
    val done: Boolean = false,
    val deadline: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val reminderId: Int? = null,
    val listId: String? = null,
    val note: String? = null,
    val updatedAt: Long? = null,
    val checkedAt: Long? = null,
    val originalDeadline: Long? = null,
    val subtasks: String? = null,
    @ColumnInfo(defaultValue = "0") val isWork: Boolean = false
) {
    fun subtaskList(): List<TodoSubtask> = TodoSubtaskCodec.parse(subtasks)
}

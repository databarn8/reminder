package com.reminder.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** A named to-do list, e.g. Shopping, Tell wife, Call Lauren. */
@Entity(tableName = "todo_lists")
data class TodoListRecord(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val isWork: Boolean = false
)

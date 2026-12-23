package com.reminder.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TodoDao {
    @Query("SELECT * FROM todo_items ORDER BY done ASC, CASE WHEN deadline IS NULL THEN 1 ELSE 0 END, deadline ASC, createdAt DESC")
    fun getAll(): Flow<List<TodoRecord>>

    @Query("SELECT * FROM todo_items WHERE id = :id")
    suspend fun byId(id: String): TodoRecord?

    @Query("SELECT * FROM todo_items WHERE done = 0 AND deadline IS NOT NULL AND reminderId IS NULL")
    suspend fun needingReminder(): List<TodoRecord>

    @Insert
    suspend fun insert(todo: TodoRecord)

    @Update
    suspend fun update(todo: TodoRecord)

    @Delete
    suspend fun delete(todo: TodoRecord)
}

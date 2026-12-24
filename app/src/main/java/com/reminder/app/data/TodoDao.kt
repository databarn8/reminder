package com.reminder.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TodoDao {
    @Query("SELECT * FROM todo_lists ORDER BY isArchived ASC, createdAt DESC")
    fun lists(): Flow<List<TodoListRecord>>

    @Query("SELECT * FROM todo_lists WHERE id = :id")
    suspend fun listById(id: String): TodoListRecord?

    @Insert
    suspend fun insertList(list: TodoListRecord)

    @Update
    suspend fun updateList(list: TodoListRecord)

    @Query("UPDATE todo_lists SET isArchived = :archived, archivedAt = :archivedAt WHERE id = :id")
    suspend fun setListArchived(id: String, archived: Boolean, archivedAt: Long?)

    @Query("SELECT * FROM todo_items ORDER BY done ASC, CASE WHEN deadline IS NULL THEN 1 ELSE 0 END, deadline ASC, createdAt DESC")
    fun getAll(): Flow<List<TodoRecord>>

    @Query("SELECT * FROM todo_items WHERE id = :id")
    suspend fun byId(id: String): TodoRecord?

    @Query("SELECT * FROM todo_items WHERE listId = :listId")
    suspend fun itemsOnceForList(listId: String): List<TodoRecord>

    @Query("SELECT * FROM todo_items WHERE done = 0 AND deadline IS NOT NULL AND reminderId IS NULL")
    suspend fun needingReminder(): List<TodoRecord>

    @Insert
    suspend fun insert(todo: TodoRecord)

    @Update
    suspend fun update(todo: TodoRecord)

    @Delete
    suspend fun delete(todo: TodoRecord)
}

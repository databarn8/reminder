package com.reminder.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * One task inside a reminder's checklist. [deadline] is epoch millis and is
 * optional; [done] is the checkbox state.
 */
@Serializable
data class TodoItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val done: Boolean = false,
    val deadline: Long? = null
)

/** JSON codec for the Reminder.todoItems column. */
object TodoItemCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }
    private val listSerializer = ListSerializer(TodoItem.serializer())

    fun parse(raw: String?): List<TodoItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString(listSerializer, raw)
        } catch (e: Exception) {
            android.util.Log.e("TodoItemCodec", "Could not parse todo list: ${e.message}")
            emptyList()
        }
    }

    fun encode(items: List<TodoItem>): String? {
        if (items.isEmpty()) return null
        return try {
            json.encodeToString(listSerializer, items)
        } catch (e: Exception) {
            android.util.Log.e("TodoItemCodec", "Could not encode todo list: ${e.message}")
            null
        }
    }
}

/** Splits text typed/pasted as several lines into individual task labels. */
fun todoLinesFromInput(raw: String): List<String> =
    raw.split('\n', '\r')
        .map { it.trim().removePrefix("-").removePrefix("•").trim() }
        .filter { it.isNotEmpty() }

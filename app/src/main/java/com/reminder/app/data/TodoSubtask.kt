package com.reminder.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

/** One detailed task inside a to-do item (a checklist line under the heading task). */
@Serializable
data class TodoSubtask(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val done: Boolean = false
)

object TodoSubtaskCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }
    private val listSerializer = ListSerializer(TodoSubtask.serializer())

    fun parse(raw: String?): List<TodoSubtask> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString(listSerializer, raw)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun encode(items: List<TodoSubtask>): String? {
        if (items.isEmpty()) return null
        return try {
            json.encodeToString(listSerializer, items)
        } catch (e: Exception) {
            null
        }
    }
}

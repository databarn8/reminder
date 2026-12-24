package com.reminder.app.data

import java.util.UUID

/** One promoted list plus the tasks created from its parent task's detailed items. */
data class FlattenedWorkList(
    val sourceItemId: String,
    val list: TodoListRecord,
    val tasks: List<TodoRecord>
)

/** Result of flattening legacy generic "Work" master lists. */
data class LegacyWorkFlattenPlan(
    val lists: List<FlattenedWorkList>,
    val promotedItemIds: Set<String>,
    val deleteListIds: Set<String>
)

/**
 * The generic "Work" list used to be a master whose parent tasks each held
 * their own detailed items. Promote every such parent task into its own Work
 * list so the to-do lists page shows the real list titles directly.
 *
 * - Detailed items become the new list's tasks (keeping text, done and order).
 * - The parent's deadline / originalDue and Work flag are carried to the tasks
 *   so the calendar and Work styling keep working.
 * - A parent note moves to the first promoted task rather than being lost.
 * - Parent tasks without detailed items stay in the old Work list; that list
 *   is deleted only when nothing would remain in it.
 */
fun planLegacyWorkFlattening(
    lists: List<TodoListRecord>,
    items: List<TodoRecord>,
    now: Long = System.currentTimeMillis(),
    newId: () -> String = { UUID.randomUUID().toString() }
): LegacyWorkFlattenPlan {
    val itemsByList = items.groupBy { it.listId }
    val flattened = mutableListOf<FlattenedWorkList>()
    val promoted = mutableSetOf<String>()
    val deleteLists = mutableSetOf<String>()

    for (master in lists) {
        if (!master.isWork || !master.title.trim().equals("work", ignoreCase = true)) continue
        val listItems = itemsByList[master.id].orEmpty()
        var kept = 0

        for (item in listItems) {
            val detailed = item.subtaskList().filter { it.text.isNotBlank() }
            if (detailed.isEmpty()) {
                kept++
                continue
            }

            val newList = TodoListRecord(
                id = newId(),
                title = item.text.trim().ifBlank { "Work list" },
                createdAt = item.createdAt,
                isArchived = master.isArchived,
                archivedAt = master.archivedAt,
                isWork = true
            )
            val tasks = detailed.mapIndexed { index, sub ->
                val done = sub.done
                TodoRecord(
                    id = newId(),
                    text = sub.text.trim(),
                    done = done,
                    deadline = item.deadline,
                    // Slightly later timestamps for earlier detailed items so
                    // "newest first" tie-breaking keeps the original checklist order.
                    createdAt = item.createdAt + (detailed.size - index),
                    reminderId = null,
                    listId = newList.id,
                    note = if (index == 0) item.note?.trim()?.ifBlank { null } else null,
                    updatedAt = item.updatedAt ?: item.createdAt,
                    checkedAt = if (done) (item.checkedAt ?: item.updatedAt ?: now) else null,
                    originalDeadline = item.deadline?.let { item.originalDeadline ?: it },
                    subtasks = null,
                    isWork = true
                )
            }

            flattened += FlattenedWorkList(item.id, newList, tasks)
            promoted += item.id
        }

        if (kept == 0) deleteLists += master.id
    }

    return LegacyWorkFlattenPlan(
        lists = flattened,
        promotedItemIds = promoted,
        deleteListIds = deleteLists
    )
}

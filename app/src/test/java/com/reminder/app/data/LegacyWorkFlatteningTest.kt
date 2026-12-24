package com.reminder.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyWorkFlatteningTest {

    private val workListId = "9a8a6a39-429d-4a2c-a78b-f7882f6e238b"
    private val personalListId = "default-todo-list"

    private val workMaster = TodoListRecord(
        id = workListId,
        title = "Work",
        createdAt = 1798099574732L,
        isWork = true
    )
    private val personalList = TodoListRecord(
        id = personalListId,
        title = "General",
        createdAt = 1797067146000L,
        isWork = false
    )
    private val personalTask = TodoRecord(
        id = "personal-task",
        text = "Pay rent",
        deadline = 1798304220000L,
        createdAt = 1798045046419L,
        originalDeadline = 1798304220000L,
        listId = personalListId
    )

    private val testWorkParent = TodoRecord(
        id = "92c02d32-def3-4c5b-a7a5-01e2e707c7d6",
        text = "test work list",
        deadline = null,
        createdAt = 1798099616103L,
        listId = workListId,
        updatedAt = 1798124346312L,
        originalDeadline = null,
        subtasks = """[{"id":"3c23c2a6-de07-40ab-bb76-888abc70a640","text":"Review work priorities","done":true},{"id":"b29b1b92-4392-4127-8087-4d5d9ca6a7d4","text":"test1","done":false},{"id":"2b82489a-653c-4118-a0fd-305ec5d44d20","text":"teet2","done":false}]""",
        isWork = true
    )

    private val dayDec25Parent = TodoRecord(
        id = "1bd4fce8-8ee6-4a8b-82f5-c586f31421a7",
        text = "Day dec 25",
        deadline = 1798249800000L,
        createdAt = 1798124196290L,
        listId = workListId,
        updatedAt = 1798124283843L,
        originalDeadline = 1798249800000L,
        subtasks = """[{"id":"2f31123a-fadb-40ad-93b0-0084149360f7","text":"eat hotpot","done":false},{"id":"a1786f52-26fd-454f-9b98-a21afd325761","text":"drink wine","done":false},{"id":"7e622d74-917b-4f25-a6d2-2b8e2bd95283","text":"tell jokes","done":false},{"id":"89ec93ff-df64-4f7b-8e6e-44463569e186","text":"red bags","done":false}]""",
        isWork = true
    )

    private fun plannerIds(): () -> String {
        val ids = ArrayDeque(
            listOf(
                "new-list-test",
                "new-task-review",
                "new-task-test1",
                "new-task-teet2",
                "new-list-day",
                "new-task-hotpot",
                "new-task-wine",
                "new-task-jokes",
                "new-task-bags"
            )
        )
        return { ids.removeFirst() }
    }

    @Test
    fun `the two detailed Work task lists become separate Work lists`() {
        val plan = planLegacyWorkFlattening(
            lists = listOf(personalList, workMaster),
            items = listOf(personalTask, testWorkParent, dayDec25Parent),
            now = 1799000000000L,
            newId = plannerIds()
        )

        assertEquals(listOf("test work list", "Day dec 25"), plan.lists.map { it.list.title })
        assertTrue(plan.lists.all { it.list.isWork && !it.list.isArchived })
        assertEquals(
            listOf("new-list-test", "new-list-day"),
            plan.lists.map { it.list.id }
        )
        assertEquals(
            setOf(testWorkParent.id, dayDec25Parent.id),
            plan.promotedItemIds
        )
        assertEquals(setOf(workListId), plan.deleteListIds)

        val firstList = plan.lists[0]
        assertEquals(
            listOf("Review work priorities", "test1", "teet2"),
            firstList.tasks.map { it.text }
        )
        assertEquals(listOf(true, false, false), firstList.tasks.map { it.done })
        assertTrue(firstList.tasks.all { it.listId == "new-list-test" })
        assertTrue(firstList.tasks.all { it.isWork })
        assertTrue(firstList.tasks.all { it.reminderId == null })
        assertTrue(firstList.tasks.all { it.subtasks == null })
        assertTrue(firstList.tasks.all { it.deadline == null && it.originalDeadline == null })
        // Earlier detailed items keep an earlier position in deadline-order tie-breaks.
        assertTrue(firstList.tasks[0].createdAt > firstList.tasks[1].createdAt)
        assertTrue(firstList.tasks[1].createdAt > firstList.tasks[2].createdAt)
        // The done detailed item keeps the parent's last known time as checkedAt.
        assertEquals(1798124346312L, firstList.tasks[0].checkedAt)
        assertNull(firstList.tasks[1].checkedAt)

        val dayList = plan.lists[1]
        assertEquals(
            listOf("eat hotpot", "drink wine", "tell jokes", "red bags"),
            dayList.tasks.map { it.text }
        )
        assertTrue(dayList.tasks.all { it.listId == "new-list-day" })
        assertTrue(dayList.tasks.all { it.deadline == 1798249800000L })
        assertTrue(dayList.tasks.all { it.originalDeadline == 1798249800000L })
        assertTrue(dayList.tasks.all { it.isWork })
        assertTrue(dayList.tasks.all { !it.done && it.checkedAt == null })
    }

    @Test
    fun `parent task without detailed items keeps the Work list alive`() {
        val plain = TodoRecord(
            id = "plain-work-task",
            text = "Send invoice",
            createdAt = 1798120000000L,
            listId = workListId,
            isWork = true
        )
        var counter = 0
        val plan = planLegacyWorkFlattening(
            lists = listOf(workMaster),
            items = listOf(plain, testWorkParent),
            newId = { "generated-${counter++}" }
        )

        assertEquals(listOf("test work list"), plan.lists.map { it.list.title })
        assertEquals(setOf(testWorkParent.id), plan.promotedItemIds)
        assertTrue(plan.deleteListIds.isEmpty())
    }

    @Test
    fun `non-Work lists and Work lists with their own titles are untouched`() {
        val project = TodoListRecord(
            id = "project-list",
            title = "Project A",
            isWork = true
        )
        val projectTask = TodoRecord(
            id = "project-task",
            text = "Phase 1",
            listId = project.id,
            subtasks = """[{"text":"Plan","done":false}]""",
            isWork = true
        )
        val plan = planLegacyWorkFlattening(
            lists = listOf(personalList, project),
            items = listOf(personalTask, projectTask)
        )

        assertTrue(plan.lists.isEmpty())
        assertTrue(plan.promotedItemIds.isEmpty())
        assertTrue(plan.deleteListIds.isEmpty())
    }

    @Test
    fun `empty generic Work list is removed`() {
        val plan = planLegacyWorkFlattening(
            lists = listOf(workMaster),
            items = emptyList()
        )

        assertTrue(plan.lists.isEmpty())
        assertEquals(setOf(workListId), plan.deleteListIds)
    }

    @Test
    fun `blank detailed items are skipped and parent note lands on the first task`() {
        val parent = TodoRecord(
            id = "note-parent",
            text = "Project kickoff",
            createdAt = 1798120000000L,
            listId = workListId,
            note = "Bring the printed agenda",
            updatedAt = 1798121111000L,
            subtasks = """[{"text":" ","done":false},{"text":"Book room","done":false},{"text":"Send invite","done":true}]""",
            isWork = true
        )
        var counter = 0
        val plan = planLegacyWorkFlattening(
            lists = listOf(workMaster),
            items = listOf(parent),
            now = 1799000000000L,
            newId = { "id-${counter++}" }
        )

        val tasks = plan.lists.single().tasks
        assertEquals(listOf("Book room", "Send invite"), tasks.map { it.text })
        assertEquals("Bring the printed agenda", tasks[0].note)
        assertNull(tasks[1].note)
        assertEquals(1798121111000L, tasks[1].checkedAt)
    }
}

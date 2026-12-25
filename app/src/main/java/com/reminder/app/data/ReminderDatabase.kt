package com.reminder.app.data

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context

@Database(entities = [Reminder::class, TodoRecord::class, TodoListRecord::class], version = 25, exportSchema = false)
abstract class ReminderDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao
    abstract fun todoDao(): TodoDao

    companion object {
        @Volatile
        private var INSTANCE: ReminderDatabase? = null

        /** Preserves every existing reminder when adding the checklist column. */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE reminders ADD COLUMN todoItems TEXT")
            }
        }

        /**
         * Moves the old per-reminder checklist JSON into the standalone
         * todo_items table and adds the reminder -> todo link column.
         * Existing reminders are preserved.
         */
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS `todo_items` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, `done` INTEGER NOT NULL, `deadline` INTEGER, `createdAt` INTEGER NOT NULL, `reminderId` INTEGER, PRIMARY KEY(`id`))")
                database.execSQL("ALTER TABLE reminders ADD COLUMN linkedTodoId TEXT")

                val now = System.currentTimeMillis()
                val cursor = database.query("SELECT id, todoItems FROM reminders WHERE todoItems IS NOT NULL AND todoItems != '' AND todoItems != '[]'")
                try {
                    while (cursor.moveToNext()) {
                        val legacy = cursor.getString(1) ?: continue
                        try {
                            val array = org.json.JSONArray(legacy)
                            for (i in 0 until array.length()) {
                                val obj = array.optJSONObject(i) ?: continue
                                val text = obj.optString("text", "").trim()
                                if (text.isEmpty()) continue
                                val id = obj.optString("id", "").ifBlank {
                                    java.util.UUID.randomUUID().toString()
                                }
                                val done = if (obj.optBoolean("done", false)) 1 else 0
                                val deadline = if (obj.has("deadline") && !obj.isNull("deadline")) {
                                    obj.optLong("deadline")
                                } else null
                                database.execSQL(
                                    "INSERT OR REPLACE INTO todo_items (id, text, done, deadline, createdAt, reminderId) VALUES (?, ?, ?, ?, ?, ?)",
                                    arrayOf(id, text, done, deadline, now, null)
                                )
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("ReminderDatabase", "Could not migrate checklist: ${e.message}")
                        }
                    }
                } finally {
                    cursor.close()
                }
                database.execSQL("UPDATE reminders SET todoItems = NULL")
            }
        }

        /**
         * Adds named to-do lists. Existing to-do items move into one editable
         * default list ("General"); all reminders and existing to-dos stay.
         */
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS `todo_lists` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, `archivedAt` INTEGER, PRIMARY KEY(`id`))")
                database.execSQL("ALTER TABLE todo_items ADD COLUMN listId TEXT")
                val now = System.currentTimeMillis()
                database.execSQL(
                    "INSERT OR IGNORE INTO todo_lists (id, title, createdAt, isArchived, archivedAt) VALUES (?, ?, ?, 0, NULL)",
                    arrayOf("default-todo-list", "General", now)
                )
                database.execSQL("UPDATE todo_items SET listId = 'default-todo-list' WHERE listId IS NULL")
                database.execSQL("UPDATE reminders SET category = 'To-do · General' WHERE linkedTodoId IS NOT NULL AND category = 'To-do'")
            }
        }

        /** Adds an optional "what was done" note to every to-do task. */
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE todo_items ADD COLUMN note TEXT")
            }
        }

        /** Records when a to-do was last edited and when it was checked/unchecked. */
        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE todo_items ADD COLUMN updatedAt INTEGER")
                database.execSQL("ALTER TABLE todo_items ADD COLUMN checkedAt INTEGER")
            }
        }

        /** Keeps the first due deadline when a task is extended/postponed. */
        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE todo_items ADD COLUMN originalDeadline INTEGER")
                database.execSQL("UPDATE todo_items SET originalDeadline = deadline WHERE deadline IS NOT NULL")
            }
        }

        /** Adds detailed sub-tasks and a Work flag to every to-do item. */
        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE todo_items ADD COLUMN subtasks TEXT")
                database.execSQL("ALTER TABLE todo_items ADD COLUMN isWork INTEGER NOT NULL DEFAULT 0")
                database.execSQL("UPDATE todo_items SET isWork = 1 WHERE listId IN (SELECT id FROM todo_lists WHERE LOWER(title) = 'work')")
            }
        }

        /** Adds a Work/Personal flag to each whole to-do list. */
        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE todo_lists ADD COLUMN isWork INTEGER NOT NULL DEFAULT 0")
                database.execSQL("UPDATE todo_lists SET isWork = 1 WHERE LOWER(title) = 'work' OR id IN (SELECT DISTINCT listId FROM todo_items WHERE isWork = 1)")
            }
        }

        /**
         * Flattens the generic "Work" master list into its real task-list titles.
         * Each parent task with detailed items becomes its own Work list and the
         * detailed items become that list's tasks. Reminders and all other lists
         * are untouched; the Work list is removed only when it would be empty.
         */
        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(database: SupportSQLiteDatabase) {
                val workLists = mutableListOf<TodoListRecord>()
                database.query(
                    "SELECT id, title, createdAt, isArchived, archivedAt, isWork FROM todo_lists " +
                        "WHERE isWork = 1 AND LOWER(TRIM(title)) = 'work'"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        workLists += TodoListRecord(
                            id = cursor.getString(0),
                            title = cursor.getString(1),
                            createdAt = cursor.getLong(2),
                            isArchived = cursor.getInt(3) != 0,
                            archivedAt = if (cursor.isNull(4)) null else cursor.getLong(4),
                            isWork = cursor.getInt(5) != 0
                        )
                    }
                }
                if (workLists.isEmpty()) return

                val items = mutableListOf<TodoRecord>()
                for (list in workLists) {
                    database.query(
                        "SELECT id, text, done, deadline, createdAt, reminderId, listId, note, updatedAt, checkedAt, originalDeadline, subtasks, isWork " +
                            "FROM todo_items WHERE listId = ?",
                        arrayOf(list.id)
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            items += TodoRecord(
                                id = cursor.getString(0),
                                text = cursor.getString(1),
                                done = cursor.getInt(2) != 0,
                                deadline = if (cursor.isNull(3)) null else cursor.getLong(3),
                                createdAt = cursor.getLong(4),
                                reminderId = if (cursor.isNull(5)) null else cursor.getInt(5),
                                listId = if (cursor.isNull(6)) null else cursor.getString(6),
                                note = if (cursor.isNull(7)) null else cursor.getString(7),
                                updatedAt = if (cursor.isNull(8)) null else cursor.getLong(8),
                                checkedAt = if (cursor.isNull(9)) null else cursor.getLong(9),
                                originalDeadline = if (cursor.isNull(10)) null else cursor.getLong(10),
                                subtasks = if (cursor.isNull(11)) null else cursor.getString(11),
                                isWork = cursor.getInt(12) != 0
                            )
                        }
                    }
                }

                val plan = planLegacyWorkFlattening(workLists, items)
                for (flattened in plan.lists) {
                    val list = flattened.list
                    database.execSQL(
                        "INSERT INTO todo_lists (id, title, createdAt, isArchived, archivedAt, isWork) VALUES (?, ?, ?, ?, ?, ?)",
                        arrayOf(
                            list.id,
                            list.title,
                            list.createdAt,
                            if (list.isArchived) 1 else 0,
                            list.archivedAt,
                            if (list.isWork) 1 else 0
                        )
                    )
                    for (task in flattened.tasks) {
                        database.execSQL(
                            "INSERT INTO todo_items (id, text, done, deadline, createdAt, reminderId, listId, note, updatedAt, checkedAt, originalDeadline, subtasks, isWork) " +
                                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                            arrayOf(
                                task.id,
                                task.text,
                                if (task.done) 1 else 0,
                                task.deadline,
                                task.createdAt,
                                task.reminderId,
                                task.listId,
                                task.note,
                                task.updatedAt,
                                task.checkedAt,
                                task.originalDeadline,
                                task.subtasks,
                                if (task.isWork) 1 else 0
                            )
                        )
                    }
                }
                for (itemId in plan.promotedItemIds) {
                    database.execSQL("DELETE FROM todo_items WHERE id = ?", arrayOf(itemId))
                }
                for (listId in plan.deleteListIds) {
                    database.execSQL("DELETE FROM todo_lists WHERE id = ?", arrayOf(listId))
                }
            }
        }

        /**
         * Moves auto-captured email and photo/OCR reminders off the main
         * reminder page into the Captured page. Existing picture-first
         * reminders are detected by their OCR/attachment markers; ordinary
         * reminders (even ones with manually added photos) stay on the main list.
         */
        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE reminders ADD COLUMN isCaptured INTEGER NOT NULL DEFAULT 0")
                database.execSQL(
                    "UPDATE reminders SET category = 'Photo OCR' WHERE " +
                        "(content LIKE '%Screenshot text:%' OR content LIKE '%Shared screenshot%' " +
                        "OR content LIKE '%📎 File: picture_%' OR content LIKE '%📎 File: shared_%') " +
                        "AND category NOT IN ('Amazon Returns', 'Yahoo Mail')"
                )
                database.execSQL(
                    "UPDATE reminders SET isCaptured = 1 WHERE " +
                        "category IN ('Yahoo Mail', 'Amazon Returns', 'Photo OCR') " +
                        "OR content LIKE '%Screenshot text:%' OR content LIKE '%Shared screenshot%' " +
                        "OR content LIKE '%📎 File: picture_%' OR content LIKE '%📎 File: shared_%'"
                )
            }
        }

        /** Per-reminder alert setup selection (S1, S2, ...); null uses the default setup. */
        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE reminders ADD COLUMN alertSetupId TEXT")
            }
        }

        fun getDatabase(context: Context): ReminderDatabase {
            return INSTANCE ?: synchronized(this) {
                // Check if we need to clear database due to schema issues
                try {
                    val instance = Room.databaseBuilder(
                        context.applicationContext,
                        ReminderDatabase::class.java,
                        "reminder_database"
                    ).addMigrations(MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25)
                    .fallbackToDestructiveMigration() // This will recreate DB on other schema changes
                    .build()
                    INSTANCE = instance
                    instance
                } catch (e: java.lang.IllegalStateException) {
                    if (e.message?.contains("Migration didn't properly handle") == true) {
                        android.util.Log.w("ReminderDatabase", "Schema migration failed, clearing database")
                        // Clear the database and try again
                        clearDatabase(context)
                        val instance = Room.databaseBuilder(
                            context.applicationContext,
                            ReminderDatabase::class.java,
                            "reminder_database"
                        ).addMigrations(MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25)
                        .fallbackToDestructiveMigration()
                        .build()
                        INSTANCE = instance
                        instance
                    } else {
                        throw e
                    }
                }
            }
        }
        
        // Helper function to clear database for debugging
        fun clearDatabase(context: Context) {
            context.deleteDatabase("reminder_database")
            INSTANCE = null
        }
    }
}
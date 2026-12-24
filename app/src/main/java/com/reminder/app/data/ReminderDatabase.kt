package com.reminder.app.data

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context

@Database(entities = [Reminder::class, TodoRecord::class, TodoListRecord::class], version = 22, exportSchema = false)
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

        fun getDatabase(context: Context): ReminderDatabase {
            return INSTANCE ?: synchronized(this) {
                // Check if we need to clear database due to schema issues
                try {
                    val instance = Room.databaseBuilder(
                        context.applicationContext,
                        ReminderDatabase::class.java,
                        "reminder_database"
                    ).addMigrations(MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22)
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
                        ).addMigrations(MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22)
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
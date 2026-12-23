package com.reminder.app.data

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context

@Database(entities = [Reminder::class], version = 15, exportSchema = false)
abstract class ReminderDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao

    companion object {
        @Volatile
        private var INSTANCE: ReminderDatabase? = null

        /** Preserves every existing reminder when adding the checklist column. */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE reminders ADD COLUMN todoItems TEXT")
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
                    ).addMigrations(MIGRATION_14_15)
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
                        ).addMigrations(MIGRATION_14_15)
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
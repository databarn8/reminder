package com.reminder.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * One headline pulled from a feed and kept on the device.
 *
 * Everything needed to read it offline is stored here (title, summary, source,
 * date). [storyKey] groups follow-ups of the same story; it is derived from the
 * title when the item is followed.
 */
@Entity(
    tableName = "news_items",
    indices = [
        Index(value = ["guid"], unique = true),
        Index("publishedAt"),
        Index("storyKey")
    ]
)
data class NewsItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val guid: String,
    val title: String,
    val link: String,
    val source: String,
    val summary: String = "",
    val publishedAt: Long,
    val fetchedAt: Long = System.currentTimeMillis(),
    val storyKey: String? = null,
    val followed: Boolean = false,
    val read: Boolean = false,
    /** User bucket: "", "GOOD", "REVIEW" or "JUNK" (junk hidden from News). */
    val bucket: String = ""
) {
    val publishedDate: LocalDate
        get() = Instant.ofEpochMilli(publishedAt).atZone(ZoneId.systemDefault()).toLocalDate()

    val publishedTime: LocalTime
        get() = Instant.ofEpochMilli(publishedAt).atZone(ZoneId.systemDefault()).toLocalTime()
}

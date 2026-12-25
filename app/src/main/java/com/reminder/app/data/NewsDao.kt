package com.reminder.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NewsDao {

    /** Newest first; the list screen shows this much and no more. */
    @Query("SELECT * FROM news_items ORDER BY publishedAt DESC LIMIT 600")
    fun recent(): Flow<List<NewsItem>>

    @Query("SELECT * FROM news_items WHERE id = :id")
    suspend fun byId(id: Int): NewsItem?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<NewsItem>): List<Long>

    @Query("UPDATE news_items SET followed = :followed WHERE id = :id")
    suspend fun setFollowed(id: Int, followed: Boolean)

    @Query("UPDATE news_items SET storyKey = :key WHERE id = :id")
    suspend fun setStoryKey(id: Int, key: String)

    @Query("UPDATE news_items SET storyKey = :key WHERE id IN (:ids)")
    suspend fun setStoryKeyFor(ids: List<Int>, key: String)

    @Query("UPDATE news_items SET read = 1 WHERE id = :id")
    suspend fun markRead(id: Int)

    @Query("UPDATE news_items SET bucket = :bucket WHERE id = :id")
    suspend fun setBucket(id: Int, bucket: String)

    @Query("DELETE FROM news_items WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM news_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Int>)

    /** Story keys the user is following, used to attach fresh headlines to them. */
    @Query("SELECT DISTINCT storyKey FROM news_items WHERE followed = 1 AND storyKey IS NOT NULL")
    suspend fun followedStoryKeys(): List<String>

    @Query("SELECT * FROM news_items WHERE storyKey = :key AND id != :exceptId ORDER BY publishedAt ASC")
    suspend fun story(key: String, exceptId: Int): List<NewsItem>

    @Query("SELECT * FROM news_items")
    suspend fun allOnce(): List<NewsItem>

    @Query("DELETE FROM news_items WHERE publishedAt < :cutoff")
    suspend fun pruneBefore(cutoff: Long)
}

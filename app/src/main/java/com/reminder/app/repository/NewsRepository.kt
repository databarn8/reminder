package com.reminder.app.repository

import com.reminder.app.data.NewsDao
import com.reminder.app.data.NewsItem
import com.reminder.app.utils.NewsFeed
import com.reminder.app.utils.NewsFetcher
import com.reminder.app.utils.NewsFilterRules
import com.reminder.app.utils.NewsNoiseFilter
import com.reminder.app.utils.NewsSettings
import com.reminder.app.utils.NewsSources
import com.reminder.app.utils.MajorNewsClassifier
import com.reminder.app.utils.StoryMatcher
import kotlinx.coroutines.flow.Flow

data class RefreshReport(
    val added: Int,
    val failedFeeds: List<String>,
    val skippedJunk: Int = 0,
    val skippedRoutine: Int = 0
)

class NewsRepository(private val dao: NewsDao) {

    val items: Flow<List<NewsItem>> = dao.recent()

    /**
     * Pulls the selected feeds, keeps what is new (and fits the optional
     * keep-words), skips junk/noise headlines, removes previously saved auto-junk,
     * and files follow-ups under a followed story.
     */
    suspend fun refresh(
        feeds: List<NewsFeed> = NewsSources.feeds,
        keywordsRaw: String = "",
        junkSettings: NewsSettings = NewsSettings()
    ): RefreshReport {
        if (feeds.isEmpty()) return RefreshReport(0, emptyList(), 0)
        val outcome = NewsFetcher.fetchAll(feeds)
        if (outcome.headlines.isEmpty()) return RefreshReport(0, outcome.errors, 0)

        val storyKeys = dao.followedStoryKeys()
        val now = System.currentTimeMillis()
        var skipped = 0
        var skippedRoutine = 0
        val fresh = outcome.headlines.mapNotNull { headline ->
            val item = headline.item
            if (item.title.isBlank() || item.link.isBlank()) return@mapNotNull null
            if (!NewsFilterRules.matchesKeywords(item.title, item.summary, keywordsRaw)) {
                return@mapNotNull null
            }
            if (NewsNoiseFilter.isJunk(item.title, junkSettings, headline.source)) {
                skipped++
                return@mapNotNull null
            }
            if (junkSettings.majorOnly && !MajorNewsClassifier.isEarthShaking(item.title)) {
                skippedRoutine++
                return@mapNotNull null
            }
            val story = storyKeys.firstOrNull { StoryMatcher.matches(it, item.title) }
            NewsItem(
                guid = item.guid.ifBlank { item.link },
                title = item.title,
                link = item.link,
                source = headline.source,
                summary = item.summary,
                publishedAt = item.publishedAt,
                fetchedAt = now,
                storyKey = story
            )
        }
        val ids = dao.insertAll(fresh)
        val removedOldJunk = purgeAutoJunkInternal(junkSettings)
        dao.pruneBefore(now - KEEP_DAYS * 86_400_000L)
        return RefreshReport(
            added = ids.count { it != -1L },
            failedFeeds = outcome.errors,
            skippedJunk = skipped + removedOldJunk,
            skippedRoutine = skippedRoutine
        )
    }

    /** Deletes already-saved auto-detected junk; user buckets and followed stories stay. */
    suspend fun purgeAutoJunk(settings: NewsSettings): Int = purgeAutoJunkInternal(settings)

    private suspend fun purgeAutoJunkInternal(settings: NewsSettings): Int {
        if (!settings.junkEnabled) return 0
        val junkIds = dao.allOnce()
            .filter { item ->
                item.bucket.isEmpty() &&
                    !item.followed &&
                    NewsNoiseFilter.isJunk(item.title, settings, item.source)
            }
            .map { it.id }
        if (junkIds.isNotEmpty()) dao.deleteByIds(junkIds)
        return junkIds.size
    }

    suspend fun setBucket(item: NewsItem, bucket: String) {
        dao.setBucket(item.id, bucket)
    }

    suspend fun deleteItem(item: NewsItem) {
        dao.deleteById(item.id)
    }

    suspend fun item(id: Int): NewsItem? = dao.byId(id)

    /** The other headlines of the same story, oldest first. */
    suspend fun story(item: NewsItem): List<NewsItem> =
        item.storyKey?.let { dao.story(it, item.id) } ?: emptyList()

    /**
     * Following a headline names its story from the title and attaches the past
     * headlines that share two topic words, so the chain starts with history
     * instead of waiting for the next update.
     */
    suspend fun toggleFollow(item: NewsItem): NewsItem {
        val turnOn = !item.followed
        dao.setFollowed(item.id, turnOn)
        if (turnOn) {
            val key = item.storyKey ?: StoryMatcher.keyFor(item.title)
            dao.setStoryKey(item.id, key)
            val related = dao.allOnce()
                .filter { it.id != item.id && StoryMatcher.matches(key, it.title) }
            if (related.isNotEmpty()) dao.setStoryKeyFor(related.map { it.id }, key)
        }
        return dao.byId(item.id) ?: item
    }

    suspend fun markRead(item: NewsItem) {
        if (!item.read) dao.markRead(item.id)
    }

    private companion object {
        const val KEEP_DAYS = 60L
    }
}

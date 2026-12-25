package com.reminder.app.utils

import com.reminder.app.data.NewsItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsSetupTest {

    private fun item(
        id: Int,
        source: String,
        title: String,
        summary: String = "",
        followed: Boolean = false
    ) = NewsItem(
        id = id,
        guid = "guid-$id",
        title = title,
        link = "https://example.com/$id",
        source = source,
        summary = summary,
        publishedAt = 1_800_000_000_000L + id,
        followed = followed
    )

    @Test
    fun `default setup includes the original feeds plus MarketWatch`() {
        val settings = NewsSettings.fromStored(null, null)
        assertEquals(
            setOf(
                "BBC World",
                "NPR News",
                "Hacker News",
                "MarketWatch Top Stories",
                "MarketWatch Breaking News"
            ),
            settings.feedNames
        )
        assertTrue(settings.isDefault)
        assertEquals(5, settings.feeds.size)
    }

    @Test
    fun `every feed has a unique id, name, url and topic`() {
        val feeds = NewsSources.feeds
        assertEquals(feeds.size, feeds.map { it.id }.toSet().size)
        assertEquals(feeds.size, feeds.map { it.name }.toSet().size)
        assertTrue(feeds.all { it.url.startsWith("https://") })
        assertTrue(feeds.all { it.topic.isNotBlank() })
        assertTrue(NewsSources.defaultFeedIds.all { id -> feeds.any { it.id == id } })
    }

    @Test
    fun `setup groups feeds by kind`() {
        val topics = NewsSources.byTopic()
        assertEquals(
            listOf(
                "World & top stories",
                "UK",
                "Business",
                "Markets & finance",
                "Technology",
                "Science & health",
                "Sports",
                "Entertainment & arts"
            ),
            topics.map { it.first }
        )
        val tech = topics.first { it.first == "Technology" }.second.map { it.name }
        assertEquals(listOf("BBC Technology", "NPR Technology", "Hacker News"), tech)
    }

    @Test
    fun `markets and finance includes MarketWatch and major world finance sources`() {
        val finance = NewsSources.byTopic().first { it.first == "Markets & finance" }.second.map { it.name }
        assertEquals(
            listOf(
                "MarketWatch Top Stories",
                "MarketWatch Breaking News",
                "CNBC Finance",
                "CNBC International",
                "Bloomberg Markets",
                "NYT Business",
                "Investing.com Markets",
                "Economist Finance"
            ),
            finance
        )
    }

    @Test
    fun `stored setup drops unknown feeds and can be empty`() {
        val cleaned = NewsSettings.fromStored(setOf("bbc_world", "old_feed"), "AI")
        assertEquals(setOf("bbc_world"), cleaned.feedIds)
        assertEquals("AI", cleaned.keywordsRaw)
        assertEquals(setOf("BBC World"), cleaned.feedNames)
        assertFalse(cleaned.isDefault)

        val empty = NewsSettings.fromStored(emptySet(), "")
        assertTrue(empty.feeds.isEmpty())
        assertTrue(empty.feedNames.isEmpty())
    }

    @Test
    fun `keywords keep matches by any listed word or phrase, case-insensitively`() {
        assertTrue(NewsFilterRules.matchesKeywords("AI chip rally", "", ""))
        assertTrue(NewsFilterRules.matchesKeywords("AI chip rally", "", "ai"))
        assertTrue(NewsFilterRules.matchesKeywords("Local story", "Climate summit opens", "climate, stocks"))
        assertTrue(NewsFilterRules.matchesKeywords("Stocks fall", "", "climate, stocks"))
        assertTrue(NewsFilterRules.matchesKeywords("New AI rules", "", "  ai  ,, climate "))
        assertTrue(NewsFilterRules.matchesKeywords("The market moved", "stock market today", "stock market"))
        assertFalse(NewsFilterRules.matchesKeywords("Sports final", "Team wins", "climate, stocks"))
        assertTrue("blank-only word list keeps everything", NewsFilterRules.matchesKeywords("AI chip rally", "", " , \n "))
    }

    @Test
    fun `search requires every word somewhere in title, summary or source`() {
        val story = item(1, "BBC World", "Storm closes schools", "Heavy rain hits the coast")
        assertTrue(NewsFilterRules.matchesSearch(story, ""))
        assertTrue(NewsFilterRules.matchesSearch(story, "storm schools"))
        assertTrue(NewsFilterRules.matchesSearch(story, "RAIN coast"))
        assertTrue(NewsFilterRules.matchesSearch(story, "bbc"))
        assertTrue(NewsFilterRules.matchesSearch(story, "storm coast"))
        assertFalse(NewsFilterRules.matchesSearch(story, "storm election"))
        assertFalse(NewsFilterRules.matchesSearch(story, "snow"))
    }

    @Test
    fun `list hides unchecked kinds but keeps followed stories`() {
        val items = listOf(
            item(1, "BBC World", "World news"),
            item(2, "NPR Business", "Business news"),
            item(3, "NPR Business", "Followed business news", followed = true),
            item(4, "Hacker News", "Tech news")
        )
        val settings = NewsSettings(feedIds = setOf("bbc_world", "hn"), keywordsRaw = "", majorOnly = false)
        val visible = NewsFilterRules.visibleItems(items, settings)
        assertEquals(listOf(1, 3, 4), visible.map { it.id })

        val words = NewsSettings(feedIds = setOf("bbc_world", "hn"), keywordsRaw = "tech", majorOnly = false)
        assertEquals(listOf(3, 4), NewsFilterRules.visibleItems(items, words).map { it.id })

        assertEquals(
            listOf(4),
            NewsFilterRules.visibleItems(items, words, query = "tech").map { it.id }
        )
    }

    @Test
    fun `no chosen kinds leaves only followed stories visible`() {
        val items = listOf(
            item(1, "BBC World", "World news"),
            item(2, "BBC World", "Followed world news", followed = true)
        )
        val settings = NewsSettings(feedIds = emptySet(), keywordsRaw = "", majorOnly = false)
        assertEquals(listOf(2), NewsFilterRules.visibleItems(items, settings).map { it.id })
    }
}

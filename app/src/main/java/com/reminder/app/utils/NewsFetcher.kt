package com.reminder.app.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class NewsFeed(val name: String, val url: String)

data class FetchedHeadline(val source: String, val item: FeedItem)

data class FetchOutcome(val headlines: List<FetchedHeadline>, val errors: List<String>)

/** Public feeds that need no key and return plain RSS. */
object NewsSources {
    val feeds = listOf(
        NewsFeed("BBC World", "https://feeds.bbci.co.uk/news/world/rss.xml"),
        NewsFeed("NPR News", "https://feeds.npr.org/1001/rss.xml"),
        NewsFeed("Hacker News", "https://hnrss.org/frontpage")
    )
}

object NewsFetcher {

    suspend fun fetchAll(feeds: List<NewsFeed> = NewsSources.feeds): FetchOutcome =
        withContext(Dispatchers.IO) {
            val headlines = ArrayList<FetchedHeadline>()
            val errors = ArrayList<String>()
            for (feed in feeds) {
                val xml = runCatching { download(feed.url) }.getOrNull()
                if (xml.isNullOrBlank()) {
                    errors.add(feed.name)
                    continue
                }
                val items = runCatching { RssParser.parse(xml, feed.name) }.getOrDefault(emptyList())
                if (items.isEmpty()) {
                    errors.add(feed.name)
                    continue
                }
                items.forEach { headlines.add(FetchedHeadline(feed.name, it)) }
            }
            FetchOutcome(headlines, errors)
        }

    private fun download(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "ReminderApp/2.6 (Android; offline news reader)")
            setRequestProperty(
                "Accept",
                "application/rss+xml, application/atom+xml, application/xml, text/xml, */*"
            )
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

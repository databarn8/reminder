package com.reminder.app.utils

import android.content.Context
import com.reminder.app.data.NewsItem
import java.util.Locale

/** One RSS/Atom feed the app can read; [topic] is the "kind" shown in News setup. */
data class NewsFeed(
    val id: String,
    val name: String,
    val url: String,
    val topic: String
)

/** Public feeds that need no key and return plain RSS. */
object NewsSources {
    val feeds = listOf(
        NewsFeed("bbc_world", "BBC World", "https://feeds.bbci.co.uk/news/world/rss.xml", "World & top stories"),
        NewsFeed("npr_news", "NPR News", "https://feeds.npr.org/1001/rss.xml", "World & top stories"),
        NewsFeed("npr_world", "NPR World", "https://feeds.npr.org/1004/rss.xml", "World & top stories"),
        NewsFeed("bbc_uk", "BBC UK", "https://feeds.bbci.co.uk/news/uk/rss.xml", "UK"),
        NewsFeed("bbc_business", "BBC Business", "https://feeds.bbci.co.uk/news/business/rss.xml", "Business"),
        NewsFeed("npr_business", "NPR Business", "https://feeds.npr.org/1006/rss.xml", "Business"),
        NewsFeed("mw_top", "MarketWatch Top Stories", "https://feeds.content.dowjones.io/public/rss/mw_topstories", "Markets & finance"),
        NewsFeed("mw_bulletins", "MarketWatch Breaking News", "https://feeds.content.dowjones.io/public/rss/mw_bulletins", "Markets & finance"),
        NewsFeed("cnbc_finance", "CNBC Finance", "https://www.cnbc.com/id/10000664/device/rss/rss.html", "Markets & finance"),
        NewsFeed("cnbc_intl", "CNBC International", "https://www.cnbc.com/id/100727362/device/rss/rss.html", "Markets & finance"),
        NewsFeed("bloomberg_markets", "Bloomberg Markets", "https://feeds.bloomberg.com/markets/news.rss", "Markets & finance"),
        NewsFeed("nyt_business", "NYT Business", "https://rss.nytimes.com/services/xml/rss/nyt/Business.xml", "Markets & finance"),
        NewsFeed("investing_markets", "Investing.com Markets", "https://www.investing.com/rss/market_overview.rss", "Markets & finance"),
        NewsFeed("economist_finance", "Economist Finance", "https://www.economist.com/finance-and-economics/rss.xml", "Markets & finance"),
        NewsFeed("bbc_tech", "BBC Technology", "https://feeds.bbci.co.uk/news/technology/rss.xml", "Technology"),
        NewsFeed("npr_tech", "NPR Technology", "https://feeds.npr.org/1019/rss.xml", "Technology"),
        NewsFeed("hn", "Hacker News", "https://hnrss.org/frontpage", "Technology"),
        NewsFeed("bbc_science", "BBC Science", "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml", "Science & health"),
        NewsFeed("bbc_health", "BBC Health", "https://feeds.bbci.co.uk/news/health/rss.xml", "Science & health"),
        NewsFeed("npr_science", "NPR Science", "https://feeds.npr.org/1007/rss.xml", "Science & health"),
        NewsFeed("npr_health", "NPR Health", "https://feeds.npr.org/1128/rss.xml", "Science & health"),
        NewsFeed("bbc_sport", "BBC Sport", "https://feeds.bbci.co.uk/sport/rss.xml", "Sports"),
        NewsFeed("npr_sport", "NPR Sports", "https://feeds.npr.org/1059/rss.xml", "Sports"),
        NewsFeed("bbc_ent", "BBC Entertainment & Arts", "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml", "Entertainment & arts"),
        NewsFeed("npr_arts", "NPR Arts & Culture", "https://feeds.npr.org/1008/rss.xml", "Entertainment & arts")
    )

    /** Feeds enabled on a fresh install (MarketWatch included for finance news). */
    val defaultFeedIds: Set<String> = setOf("bbc_world", "npr_news", "hn", "mw_top", "mw_bulletins")

    /** True when the source is one of the finance feeds where advice columns are common. */
    fun isFinanceSource(source: String?): Boolean {
        if (source == null) return true
        val feed = feeds.firstOrNull { it.name == source } ?: return false
        return feed.topic == "Markets & finance"
    }

    /** Topics in feed order, each with its feeds. */
    fun byTopic(): List<Pair<String, List<NewsFeed>>> =
        feeds.groupBy { it.topic }.toList()

    fun feedsFor(ids: Set<String>): List<NewsFeed> = feeds.filter { it.id in ids }
}

/** The user's News setup: feeds, keep-words, and junk filter rules. */
data class NewsSettings(
    val feedIds: Set<String> = NewsSources.defaultFeedIds,
    val keywordsRaw: String = "",
    val junkEnabled: Boolean = true,
    val junkPhrasesRaw: String = NewsNoiseFilter.DEFAULT_PHRASES_RAW,
    val smartAdviceFilter: Boolean = true,
    val junkSignatures: Set<String> = emptySet(),
    val mlJunkExamples: Set<String> = emptySet(),
    val mlGoodExamples: Set<String> = emptySet(),
    /** Download/show only earth-shaking headlines (default on). */
    val majorOnly: Boolean = true
) {
    val feeds: List<NewsFeed> get() = NewsSources.feedsFor(feedIds)
    val feedNames: Set<String> get() = feeds.mapTo(HashSet()) { it.name }
    val keywords: List<String> get() = NewsFilterRules.parseKeywords(keywordsRaw)
    val isDefault: Boolean get() =
        feedIds == NewsSources.defaultFeedIds &&
            keywordsRaw.isBlank() &&
            junkEnabled &&
            junkPhrasesRaw.trim() == NewsNoiseFilter.DEFAULT_PHRASES_RAW.trim() &&
            smartAdviceFilter &&
            junkSignatures.isEmpty() &&
            majorOnly

    companion object {
        fun fromStored(
            ids: Set<String>?,
            keywords: String?,
            junkEnabled: Boolean? = null,
            junkPhrases: String? = null,
            smartAdvice: Boolean? = null,
            junkSignatures: Set<String>? = null,
            mlJunkExamples: Set<String>? = null,
            mlGoodExamples: Set<String>? = null,
            majorOnly: Boolean? = null
        ): NewsSettings {
            val validIds = NewsSources.feeds.map { it.id }.toSet()
            val selected = if (ids == null) {
                NewsSources.defaultFeedIds
            } else {
                ids.filter { it in validIds }.toSet()
            }
            return NewsSettings(
                feedIds = selected,
                keywordsRaw = keywords.orEmpty(),
                junkEnabled = junkEnabled ?: true,
                junkPhrasesRaw = junkPhrases ?: NewsNoiseFilter.DEFAULT_PHRASES_RAW,
                smartAdviceFilter = smartAdvice ?: true,
                junkSignatures = junkSignatures
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.toSet()
                    ?: emptySet(),
                mlJunkExamples = mlJunkExamples
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.toSet()
                    ?: emptySet(),
                mlGoodExamples = mlGoodExamples
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.toSet()
                    ?: emptySet(),
                majorOnly = majorOnly ?: true
            )
        }
    }
}

/** Saved News setup (SharedPreferences). */
object NewsPrefs {
    private const val PREFS = "news_prefs"
    private const val KEY_FEEDS = "feed_ids"
    private const val KEY_KEYWORDS = "keywords"
    private const val KEY_JUNK_ENABLED = "junk_enabled"
    private const val KEY_JUNK_PHRASES = "junk_phrases"
    private const val KEY_SMART_JUNK = "smart_junk_filter"
    private const val KEY_JUNK_SIGNATURES = "junk_signatures"
    private const val KEY_ML_JUNK = "ml_junk_examples"
    private const val KEY_ML_GOOD = "ml_good_examples"
    private const val KEY_MAJOR_ONLY = "major_only"
    private const val MAX_ML_EXAMPLES = 200

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): NewsSettings {
        val p = prefs(context)
        return NewsSettings.fromStored(
            ids = p.getStringSet(KEY_FEEDS, null),
            keywords = p.getString(KEY_KEYWORDS, null),
            junkEnabled = if (p.contains(KEY_JUNK_ENABLED)) p.getBoolean(KEY_JUNK_ENABLED, true) else null,
            junkPhrases = p.getString(KEY_JUNK_PHRASES, null),
            smartAdvice = if (p.contains(KEY_SMART_JUNK)) p.getBoolean(KEY_SMART_JUNK, true) else null,
            junkSignatures = p.getStringSet(KEY_JUNK_SIGNATURES, null),
            mlJunkExamples = p.getStringSet(KEY_ML_JUNK, null),
            mlGoodExamples = p.getStringSet(KEY_ML_GOOD, null),
            majorOnly = if (p.contains(KEY_MAJOR_ONLY)) p.getBoolean(KEY_MAJOR_ONLY, true) else null
        )
    }

    fun setFeedSelected(context: Context, feedId: String, selected: Boolean) {
        val current = load(context)
        val next = if (selected) current.feedIds + feedId else current.feedIds - feedId
        setSelectedFeedIds(context, next)
    }

    fun setSelectedFeedIds(context: Context, ids: Set<String>) {
        prefs(context).edit().putStringSet(KEY_FEEDS, ids.toSet()).apply()
    }

    fun setKeywords(context: Context, raw: String) {
        prefs(context).edit().putString(KEY_KEYWORDS, raw).apply()
    }

    fun setJunkEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_JUNK_ENABLED, enabled).apply()
    }

    fun setJunkPhrases(context: Context, raw: String) {
        prefs(context).edit().putString(KEY_JUNK_PHRASES, raw).apply()
    }

    fun setSmartAdviceFilter(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SMART_JUNK, enabled).apply()
    }

    fun setMajorOnly(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MAJOR_ONLY, enabled).apply()
    }

    /** Learns a junk pattern from a headline the user put in the Junk bucket. */
    fun addJunkSignature(context: Context, title: String): String? {
        val signature = NewsNoiseFilter.signatureFor(title) ?: return null
        val p = prefs(context)
        val current = p.getStringSet(KEY_JUNK_SIGNATURES, emptySet())
            ?.filter { it.isNotBlank() }
            ?.toMutableSet()
            ?: mutableSetOf()
        if (current.add(signature)) {
            p.edit().putStringSet(KEY_JUNK_SIGNATURES, current.toSet()).apply()
        }
        return signature
    }

    fun removeJunkSignature(context: Context, title: String) {
        val signature = NewsNoiseFilter.signatureFor(title) ?: return
        val p = prefs(context)
        val current = p.getStringSet(KEY_JUNK_SIGNATURES, emptySet())
            ?.filter { it.isNotBlank() }
            ?.toMutableSet()
            ?: return
        if (current.remove(signature)) {
            p.edit().putStringSet(KEY_JUNK_SIGNATURES, current.toSet()).apply()
        }
    }

    fun clearJunkSignatures(context: Context) {
        prefs(context).edit().remove(KEY_JUNK_SIGNATURES).apply()
    }

    private fun updateMlSet(context: Context, key: String, title: String, add: Boolean, removeKey: String? = null) {
        val p = prefs(context)
        val clean = title.trim()
        if (clean.isEmpty()) return
        val current = p.getStringSet(key, emptySet())
            ?.filter { it.isNotBlank() }
            ?.toMutableSet()
            ?: mutableSetOf()
        if (add) {
            if (current.size < MAX_ML_EXAMPLES || clean in current) current.add(clean)
        } else {
            current.remove(clean)
        }
        val editor = p.edit().putStringSet(key, current.toSet())
        if (removeKey != null) {
            val other = p.getStringSet(removeKey, emptySet())
                ?.filter { it.isNotBlank() && it != clean }
                ?.toSet()
                ?: emptySet()
            editor.putStringSet(removeKey, other)
        }
        editor.apply()
    }

    fun addMlJunkExample(context: Context, title: String) {
        // One title is either a junk example or a real-news example.
        updateMlSet(context, KEY_ML_JUNK, title, add = true, removeKey = KEY_ML_GOOD)
    }

    fun addMlGoodExample(context: Context, title: String) {
        updateMlSet(context, KEY_ML_GOOD, title, add = true, removeKey = KEY_ML_JUNK)
    }

    fun removeMlJunkExample(context: Context, title: String) {
        updateMlSet(context, KEY_ML_JUNK, title, add = false)
    }

    fun removeMlGoodExample(context: Context, title: String) {
        updateMlSet(context, KEY_ML_GOOD, title, add = false)
    }

    /** Clears learned signatures and the ML feedback examples (keeps junk words/rules). */
    fun clearLearned(context: Context) {
        prefs(context).edit()
            .remove(KEY_JUNK_SIGNATURES)
            .remove(KEY_ML_JUNK)
            .remove(KEY_ML_GOOD)
            .apply()
    }
}

/** Pure matching rules shared by fetching, the News list and the tests. */
object NewsFilterRules {
    fun parseKeywords(raw: String): List<String> =
        raw.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    /** Keep-words: a headline matches when its title or summary has ANY listed word/phrase. */
    fun matchesKeywords(title: String, summary: String, keywordsRaw: String): Boolean {
        val keywords = parseKeywords(keywordsRaw)
        if (keywords.isEmpty()) return true
        val haystack = "$title\n$summary".lowercase(Locale.ROOT)
        return keywords.any { haystack.contains(it.lowercase(Locale.ROOT)) }
    }

    /** Search box: every whitespace-separated word must appear in title, summary or source. */
    fun matchesSearch(item: NewsItem, query: String): Boolean {
        val tokens = query.trim().lowercase(Locale.ROOT)
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true
        val haystack = "${item.title}\n${item.summary}\n${item.source}".lowercase(Locale.ROOT)
        return tokens.all { haystack.contains(it) }
    }

    /**
     * Saved items that fit the News setup; followed stories stay visible.
     * Junk-bucket items are hidden (managed in News setup), auto-detected junk
     * is hidden unless the user put it in Good/Review or followed it.
     */
    fun visibleItems(items: List<NewsItem>, settings: NewsSettings, query: String = ""): List<NewsItem> {
        val allowedSources = settings.feedNames
        return items.filter { item ->
            if (item.bucket == NewsNoiseFilter.BUCKET_JUNK) return@filter false
            val fitsSource = item.followed || item.source in allowedSources
            val fitsWords = item.followed || matchesKeywords(item.title, item.summary, settings.keywordsRaw)
            val userApproved = item.bucket == NewsNoiseFilter.BUCKET_GOOD ||
                item.bucket == NewsNoiseFilter.BUCKET_REVIEW
            val fitsJunk = item.followed || userApproved ||
                !NewsNoiseFilter.isJunk(item.title, settings, item.source)
            val fitsMajor = !settings.majorOnly || item.followed || userApproved ||
                MajorNewsClassifier.isEarthShaking(item.title)
            fitsSource && fitsWords && fitsJunk && fitsMajor && matchesSearch(item, query)
        }
    }
}

package com.reminder.app.utils

import com.reminder.app.data.NewsItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsNoiseFilterTest {

    private val defaults = NewsSettings(majorOnly = false)

    private fun item(
        id: Int,
        title: String,
        followed: Boolean = false,
        bucket: String = "",
        source: String = "MarketWatch Top Stories"
    ) = NewsItem(
        id = id,
        guid = "guid-$id",
        title = title,
        link = "https://example.com/$id",
        source = source,
        summary = "",
        publishedAt = 1_800_000_000_000L + id,
        followed = followed,
        bucket = bucket
    )

    @Test
    fun `the 14-15 marketwatch advice columns are junk`() {
        val noise = listOf(
            "I\u2019m the Secret Santa for an unpopular co-worker. Do I buy him a \$25 copy of \u2018How to Win Friends and Influence People\u2019?",
            "Is it fair to ask a family member for a loan right before Christmas?",
            "\u2018I\u2019m no Warren Buffett\u2019: I just sold a property for \$2.5 million. How do I replace the \$150,000-a-year rental income?",
            "The most popular Moneyist column of 2026 came from a man in his 70s working at Walmart",
            "I put \$5,000 in a 529 plan for my nephew \u2014 his mother then adopted a \$1,000 dog. Do I retaliate?",
            "My brother is broke. My parents are selling him their \$850,000 house at a discount. Am I selfish to object?",
            "The year\u2019s most popular Moneyist letter came from a Walmart worker in his 70s",
            "Sound smart at your holiday table with these MarketWatch conversation starters"
        )
        noise.forEach { title ->
            assertTrue("expected junk: $title", NewsNoiseFilter.isJunk(title, defaults))
        }
    }

    @Test
    fun `real marketwatch market stories are not junk`() {
        val real = listOf(
            "Dow ends holiday-shortened session up 430 points as 'Santa rally' period begins",
            "Mortgage rates inch higher above 7%, offering no help for home buyers in 2027",
            "Diesel drops below \$5 a gallon for first time since July, easing inflation fears",
            "Stocks up in final hour of holiday-shortened trade as 'Santa rally' window opens",
            "Stock-market \u2018Santa Claus rally\u2019 period kicks off with gains \u2014 live updates",
            "SpaceX stands to be the biggest contributor to the AI buildout \u2014 and these stocks could benefit",
            "AI is getting smarter than people, Sam Altman warns. His pitch: a new regulator.",
            "Economic calendar: Trade-gap data and wholesale and retail inventories up next",
            "An inside look at OpenAI\u2019s viral wedding of AI agents: \u2018These are alien minds\u2019"
        )
        real.forEach { title ->
            assertFalse("expected real news: $title", NewsNoiseFilter.isJunk(title, defaults))
        }
    }

    @Test
    fun `first-person advice filter is scoped to finance feeds`() {
        val bbcFeature = "I asked an AI bot to make my phone calls. Here's what happened"
        assertFalse(
            NewsNoiseFilter.isJunk(bbcFeature, defaults, "BBC Business")
        )
        assertFalse(
            NewsNoiseFilter.isJunk("'I outgrew Canada': Some Africans are moving back home", defaults, "BBC World")
        )
        assertTrue(
            NewsNoiseFilter.isJunk(bbcFeature, defaults, "MarketWatch Top Stories")
        )
    }

    @Test
    fun `first-person advice filter can be turned off separately`() {
        val title = "I bought a boat with my bonus and now I cannot afford the marina"
        assertTrue(NewsNoiseFilter.isJunk(title, defaults))
        assertFalse(NewsNoiseFilter.isJunk(title, defaults.copy(smartAdviceFilter = false)))
        // Explicit phrases keep working even with the advice pattern off.
        assertTrue(
            NewsNoiseFilter.isJunk(
                "The Moneyist: my brother wants a loan",
                defaults.copy(smartAdviceFilter = false)
            )
        )
        // Master switch turns the whole junk filter off.
        assertFalse(
            NewsNoiseFilter.isJunk(
                "Is it fair to ask a family member for a loan right before Christmas?",
                defaults.copy(junkEnabled = false)
            )
        )
    }

    @Test
    fun `user added junk phrases are matched case-insensitively`() {
        val settings = defaults.copy(junkPhrasesRaw = "Crypto giveaway, \u201cBest credit cards\u201d")
        assertTrue(NewsNoiseFilter.isJunk("Bitcoin nears \$50k amid crypto GIVEAWAY rush", settings))
        assertTrue(NewsNoiseFilter.isJunk("Best credit cards for holiday shopping", settings))
        assertFalse(NewsNoiseFilter.isJunk("Bitcoin nears \$50k as crypto extends rebound", settings))
    }

    @Test
    fun `junk marks teach a signature and match similar future titles only`() {
        val source = "Johnny Depp\u2019s property portfolio: From L.A. and the Bahamas to a French estate"
        val signature = NewsNoiseFilter.signatureFor(source)
        assertNotNull(signature)
        val learned = defaults.copy(junkSignatures = setOf(signature!!))
        assertTrue(
            NewsNoiseFilter.isJunk(
                "Johnny Depp\u2019s property portfolio expands with a new French estate",
                learned
            )
        )
        assertFalse(
            NewsNoiseFilter.isJunk(
                "Commercial property portfolio sales rise across Europe",
                learned
            )
        )
        assertNull(NewsNoiseFilter.signatureFor("Short title"))
        assertFalse(NewsNoiseFilter.matchesLearned("Anything", emptySet()))
    }

    @Test
    fun `visible list hides junk and junk bucket but keeps overrides and followed`() {
        val noisy = "Is it fair to ask a family member for a loan right before Christmas?"
        val items = listOf(
            item(1, "Dow ends higher as Santa rally begins"),
            item(2, noisy),
            item(3, noisy, bucket = NewsNoiseFilter.BUCKET_GOOD),
            item(4, noisy, bucket = NewsNoiseFilter.BUCKET_REVIEW),
            item(5, noisy, followed = true),
            item(6, "Dow ends lower", bucket = NewsNoiseFilter.BUCKET_JUNK),
            item(7, noisy, source = "BBC World")
        )
        assertEqualsIds(listOf(1, 3, 4, 5), NewsFilterRules.visibleItems(items, defaults).map { it.id })

        val allKinds = defaults.copy(feedIds = NewsSources.feeds.map { it.id }.toSet())
        // Auto-junk stays hidden even from a fully checked source (only Good/Review/Followed override).
        assertEqualsIds(listOf(1, 3, 4, 5), NewsFilterRules.visibleItems(items, allKinds).map { it.id })
        // Turning the junk filter off brings everything except explicit Junk.
        val off = allKinds.copy(junkEnabled = false)
        assertEqualsIds(listOf(1, 2, 3, 4, 5, 7), NewsFilterRules.visibleItems(items, off).map { it.id })
    }

    private fun assertEqualsIds(expected: List<Int>, actual: List<Int>) {
        assertTrue("expected $expected but was $actual", expected == actual)
    }
}

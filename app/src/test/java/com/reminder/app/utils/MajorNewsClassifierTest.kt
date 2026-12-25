package com.reminder.app.utils

import com.reminder.app.data.NewsItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MajorNewsClassifierTest {

    private fun item(id: Int, title: String, source: String = "MarketWatch Breaking News", followed: Boolean = false, bucket: String = "") =
        NewsItem(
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
    fun `earth-shaking headlines pass the impact filter`() {
        val major = listOf(
            "U.S., China extend trade truce by six months as Trump weighs AI chip export bill",
            "Russian strikes kill at least 14 in Ukraine on eve of Christmas ceasefire",
            "At least 19 people killed in suicide bombing at Pakistan funeral",
            "How the U.S. Blockade Has Crushed Iran\u2019s Oil Exports",
            "China\u2019s Central Bank Flags Bond-Market Risks After Yields Slide",
            "Banks\u2019 record losing streak plunges sector into bear market. Two major worries plague the industry",
            "Core inflation accelerated to a three-year high, Fed\u2019s preferred measure shows",
            "DR Congo floods kill at least 115 in Kinshasa",
            "Dozens killed in second deadly mudslide in Peru in a week"
        )
        major.forEach { title ->
            assertTrue("expected major: $title (score=${MajorNewsClassifier.score(title)})",
                MajorNewsClassifier.isEarthShaking(title))
        }
    }

    @Test
    fun `routine market wraps lifestyle local crime and previews do not pass`() {
        val routine = listOf(
            "Dow ends holiday-shortened session up 430 points as 'Santa rally' period begins",
            "Stocks up in final hour of holiday-shortened trade as 'Santa rally' window opens",
            "Mortgage rates inch higher above 7%, offering no help for home buyers in 2027",
            "Diesel drops below \$5 a gallon for first time since July, easing inflation fears",
            "Stock-market \u2018Santa Claus rally\u2019 period kicks off with gains \u2014 live updates",
            "Economic calendar: Trade-gap data and wholesale and retail inventories up next",
            "\u2018Artificial\u2019 Movie Cast Guide: Who Plays Sam Altman and More",
            "5 Warm Weather Hotels Where You Can Escape the Cold",
            "South African influencer Sbahle Mpisane, 33, found dead in Johannesburg",
            "Singapore bus driver shot dead by police after dramatic expressway chase",
            "Ford Sued Over 2 Deaths Linked to Carbon Monoxide Leak",
            "UAE \u2018Spy Sheikh\u2019 gives up 49% stake in Trump family\u2019s proposed crypto bank, source says",
            "Trump Accounts Offer a Lesson for Investors Riding Out the AI Selloff",
            "Is Bitcoin dead, for real this time?",
            "More teetotallers, more trade wars - the woes facing California's wine industry",
            "What we know about Ukraine's new ballistic missile",
            "US passes bill to ban prediction market bets on death and war",
            "Why TV prices are beating inflation",
            "Stocks extend gains as investors weigh inflation"
        )
        routine.forEach { title ->
            assertFalse("expected routine: $title (score=${MajorNewsClassifier.score(title)})",
                MajorNewsClassifier.isEarthShaking(title))
        }
    }

    @Test
    fun `percent milestones and trillion dollar events alone need a core impact signal`() {
        assertEquals(0, MajorNewsClassifier.score("Nvidia unveils 152% brighter display"))
        assertTrue(MajorNewsClassifier.score("New Home Sales Plunge 11.1% in November to Lowest Level in 4 Years") >= MajorNewsClassifier.MIN_SCORE)
        assertTrue(MajorNewsClassifier.score("Dow Crosses 50,000 as Wall Street Shrugs Off Inflation and Fed Rate Fears") >= MajorNewsClassifier.MIN_SCORE)
    }

    @Test
    fun `major-only list hides routine news but keeps followed and Good Review buckets`() {
        val routine = "Dow ends holiday-shortened session up 430 points as 'Santa rally' period begins"
        val major = "Russian strikes kill at least 14 in Ukraine on eve of Christmas ceasefire"
        val items = listOf(
            item(1, routine),
            item(2, major),
            item(3, routine, followed = true),
            item(4, routine, bucket = NewsNoiseFilter.BUCKET_GOOD),
            item(5, routine, bucket = NewsNoiseFilter.BUCKET_REVIEW),
            item(6, major, bucket = NewsNoiseFilter.BUCKET_JUNK)
        )
        val on = NewsSettings(majorOnly = true)
        assertEquals(listOf(2, 3, 4, 5), NewsFilterRules.visibleItems(items, on).map { it.id })

        val off = NewsSettings(majorOnly = false)
        assertEquals(listOf(1, 2, 3, 4, 5), NewsFilterRules.visibleItems(items, off).map { it.id })
    }
}

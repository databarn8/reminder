package com.reminder.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class NewsParserTest {

    private val rss = """
        <rss version="2.0"><channel>
          <title>BBC</title>
          <item>
            <title>Storm closes schools across the north</title>
            <description>&lt;p&gt;Heavy rain &amp;amp; wind hit the coast.&lt;/p&gt;</description>
            <link>https://example.com/one?utm=1</link>
            <guid>guid-1</guid>
            <pubDate>Mon, 14 Dec 2026 01:18:38 GMT</pubDate>
          </item>
          <item>
            <title>No link here</title>
            <pubDate>Mon, 14 Dec 2026 02:00:00 GMT</pubDate>
          </item>
        </channel></rss>
    """.trimIndent()

    private val atom = """
        <feed xmlns="http://www.w3.org/2005/Atom">
          <entry>
            <title>Atom entry title</title>
            <link href="https://example.com/atom"/>
            <id>atom-1</id>
            <updated>2026-12-13T10:00:00Z</updated>
            <summary>Atom summary text</summary>
          </entry>
        </feed>
    """.trimIndent()

    @Test
    fun `rss item keeps title link guid and a plain summary`() {
        val items = RssParser.parse(rss, "BBC")
        assertEquals("the item without a link is dropped", 1, items.size)
        val item = items.first()
        assertEquals("Storm closes schools across the north", item.title)
        assertEquals("https://example.com/one?utm=1", item.link)
        assertEquals("guid-1", item.guid)
        assertEquals("Heavy rain & wind hit the coast.", item.summary)
        assertEquals(RssParser.parseDate("Mon, 14 Dec 2026 01:18:38 GMT"), item.publishedAt)
    }

    @Test
    fun `atom entry reads href and an iso date`() {
        val items = RssParser.parse(atom, "Atom")
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals("https://example.com/atom", item.link)
        assertEquals("atom-1", item.guid)
        assertEquals("Atom summary text", item.summary)
        assertEquals(Instant.parse("2026-12-13T10:00:00Z").toEpochMilli(), item.publishedAt)
    }

    @Test
    fun `broken xml yields nothing instead of throwing`() {
        assertTrue(RssParser.parse("<rss><channel><item>", "x").isEmpty())
        assertTrue(RssParser.parse("", "x").isEmpty())
    }

    @Test
    fun `html is stripped and entities decoded`() {
        assertEquals("a b c", RssParser.stripHtml("<p>a <b>b</b> c</p>"))
        assertEquals("Tom & Jerry", RssParser.stripHtml("Tom &amp; Jerry"))
        assertEquals("line one line two", RssParser.stripHtml("line one\n   line two"))
    }

    @Test
    fun `dates parse in the shapes feeds actually use`() {
        assertNotNull(RssParser.parseDate("Mon, 14 Dec 2026 01:18:38 GMT"))
        assertNotNull(RssParser.parseDate("Sun, 13 Dec 2026 17:28:54 -0500"))
        assertNotNull(RssParser.parseDate("2026-12-13T10:00:00Z"))
        assertNotNull(RssParser.parseDate("2026-12-13T10:00:00+01:00"))
        assertEquals(
            Instant.parse("2026-12-25T16:16:00Z").toEpochMilli(),
            RssParser.parseDate("Dec 25, 2026 16:16 GMT")
        )
        assertEquals(
            java.time.LocalDateTime.of(2026, 12, 25, 19, 46, 21)
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            RssParser.parseDate("2026-12-25 19:46:21")
        )
        assertEquals(
            Instant.parse("2026-12-25T16:40:00Z").toEpochMilli(),
            RssParser.parseDate("Fri, 25 Dec 2026 16:40 GMT")
        )
        assertNull(RssParser.parseDate("not a date"))
        assertNull(RssParser.parseDate(null))
    }
}

class StoryMatcherTest {

    @Test
    fun `a headline's key is its four longest topic words, sorted`() {
        val key = StoryMatcher.keyFor("Storm closes schools across the north")
        assertEquals("across-closes-schools-storm", key)
    }

    @Test
    fun `a follow-up with two shared words joins the story`() {
        val key = StoryMatcher.keyFor("Storm closes schools across the north")
        assertTrue(StoryMatcher.matches(key, "Storm: schools shut for a third day in the north"))
        assertTrue(StoryMatcher.matches(key, "Schools stay closed as storm moves north"))
    }

    @Test
    fun `one shared word is not the same story`() {
        val key = StoryMatcher.keyFor("Storm closes schools across the north")
        assertFalse(StoryMatcher.matches(key, "Storm warning for the coast"))
        assertFalse(StoryMatcher.matches(key, "Election results announced"))
    }

    @Test
    fun `stop words never become the story`() {
        assertEquals("", StoryMatcher.keyFor("the of and to in"))
        assertFalse(StoryMatcher.matches("", "anything"))
    }
}

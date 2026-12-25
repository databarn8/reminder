package com.reminder.app.utils

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** One entry from a feed, before it is stored. */
data class FeedItem(
    val guid: String,
    val title: String,
    val link: String,
    val summary: String,
    val publishedAt: Long
)

/**
 * Reads RSS 2.0 and Atom feeds with the DOM parser (present on both Android and
 * the JVM, so the tests run without a device). Unknown or missing fields are
 * skipped rather than guessed.
 */
object RssParser {

    private val RFC822 = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, d MMM yyyy HH:mm:ss Z",
        "dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm Z",
        "EEE, dd MMM yyyy HH:mm zzz",
        "MMM d, yyyy HH:mm:ss zzz",
        "MMM d, yyyy HH:mm zzz"
    )

    fun parse(xml: String, fallbackSource: String): List<FeedItem> {
        if (xml.isBlank()) return emptyList()
        val doc = parseDocument(xml) ?: return emptyList()
        var nodes = doc.getElementsByTagName("item")
        if (nodes.length == 0) nodes = doc.getElementsByTagName("entry")

        val out = ArrayList<FeedItem>(nodes.length)
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as? Element ?: continue
            val fields = children(element)
            val title = text(fields["title"])?.let(::stripHtml)?.take(300) ?: continue
            if (title.isBlank()) continue
            val link = linkOf(fields["link"]) ?: continue
            if (link.isBlank()) continue
            val guid = (text(fields["guid"]) ?: text(fields["id"]) ?: link).trim()
            val summary = (text(fields["description"]) ?: text(fields["summary"]) ?: text(fields["content"]) ?: "")
                .let(::stripHtml)
                .take(800)
            val published = parseDate(
                text(fields["pubdate"]) ?: text(fields["published"]) ?: text(fields["updated"])
                ?: text(fields["date"])
            ) ?: System.currentTimeMillis()
            out.add(FeedItem(guid.ifBlank { link }, title, link.trim(), summary, published))
        }
        return out
    }

    private fun parseDocument(xml: String): Document? = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
    }.getOrNull()

    /** Direct child elements by their local name ("dc:creator" -> "creator"). */
    private fun children(element: Element): Map<String, Element> {
        val out = HashMap<String, Element>()
        var node = element.firstChild
        while (node != null) {
            if (node is Element) {
                val name = node.tagName.substringAfter(':').lowercase(Locale.US)
                if (!out.containsKey(name)) out[name] = node
            }
            node = node.nextSibling
        }
        return out
    }

    private fun text(element: Element?): String? =
        element?.textContent?.trim()?.takeIf { it.isNotEmpty() }

    /** Atom puts the URL in href; RSS puts it in the element body. */
    private fun linkOf(element: Element?): String? {
        if (element == null) return null
        val href = element.getAttribute("href")
        if (href.isNotBlank()) return href.trim()
        return text(element)
    }

    fun parseDate(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val value = raw.trim()
        for (pattern in RFC822) {
            runCatching {
                SimpleDateFormat(pattern, Locale.ENGLISH).parse(value)?.time
            }.getOrNull()?.let { return it }
        }
        runCatching { return OffsetDateTime.parse(value).toInstant().toEpochMilli() }
        runCatching { return Instant.parse(value).toEpochMilli() }
        runCatching {
            return LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        for (pattern in listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm")) {
            runCatching {
                return LocalDateTime.parse(value, DateTimeFormatter.ofPattern(pattern))
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
        return null
    }

    fun stripHtml(raw: String): String =
        raw.replace(Regex("<[^>]*>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()
}

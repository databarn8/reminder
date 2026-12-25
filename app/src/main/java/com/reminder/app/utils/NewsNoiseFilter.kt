package com.reminder.app.utils

import java.util.Locale

/**
 * Decides which headlines are junk/noise (financial advice columns, first-person
 * money letters, clickbait) so they are skipped before saving and hidden from
 * News. Rules are transparent and user-tunable in News setup.
 */
object NewsNoiseFilter {
    const val BUCKET_GOOD = "GOOD"
    const val BUCKET_REVIEW = "REVIEW"
    const val BUCKET_JUNK = "JUNK"

    /** Curated phrases that mark typical MarketWatch / personal-finance noise. */
    val DEFAULT_PHRASES: List<String> = listOf(
        "Secret Santa",
        "Is it fair to ask",
        "Moneyist",
        "I'm no Warren Buffett",
        "How do I replace",
        "Sound smart at your holiday table",
        "conversation starters",
        "my husband",
        "my wife",
        "my boyfriend",
        "my girlfriend",
        "my partner",
        "my co-worker",
        "my coworker",
        "my neighbor",
        "my neighbour",
        "my brother",
        "my sister",
        "my nephew",
        "my parents",
        "my mother-in-law",
        "my father-in-law"
    )

    val DEFAULT_PHRASES_RAW: String = DEFAULT_PHRASES.joinToString(", ")

    /**
     * First-person money-advice / question headlines: "I'm ...", "I just ...",
     * "My husband ...", "Should I ...", "Is it fair ...", "How do I ...", "Dear ...".
     */
    private val SMART_ADVICE = Regex(
        "^(i(?:'m|'ve|'d|'ll)?\\s|my\\s|is it fair\\b|should i\\b|should we\\b|" +
            "can i\\b|how do i\\b|what should i\\b|dear\\s|the moneyist\\b|moneyist\\b)"
    )

    /** Lowercase, straight apostrophes/quotes, collapsed spaces, no leading quote marks. */
    fun normalizeTitle(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')
            .replace('\u201C', '"')
            .replace('\u201D', '"')
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimStart('"', '\'', ' ')

    fun parsePhrases(raw: String): List<String> =
        raw.split(',', '\n')
            .map { normalizeTitle(it).trim('"', '\'') }
            .filter { it.isNotEmpty() }

    /**
     * Always check [title] only, never the summary (summaries quote people).
     * [source] scopes the first-person money-advice rule to finance feeds so
     * BBC/NPR features such as "I asked an AI bot..." are not hidden.
     */
    fun isJunk(title: String, settings: NewsSettings, source: String? = null): Boolean {
        if (!settings.junkEnabled) return false
        val normalized = normalizeTitle(title)
        if (normalized.isEmpty()) return false
        val phrases = parsePhrases(settings.junkPhrasesRaw)
        if (phrases.any { normalized.contains(it) }) return true
        if (settings.smartAdviceFilter &&
            NewsSources.isFinanceSource(source) &&
            SMART_ADVICE.containsMatchIn(normalized)
        ) {
            return true
        }
        return matchesLearned(normalized, settings.junkSignatures)
    }

    /**
     * A stable signature for automatic learning from the user's Junk bucket.
     * Only titles with at least three topic words can teach a pattern.
     */
    fun signatureFor(title: String): String? {
        val parts = StoryMatcher.keyFor(title).split('-').filter { it.isNotBlank() }
        return if (parts.size >= 3) parts.sorted().joinToString("-") else null
    }

    /** True when [title] shares at least three topic words with a learned junk pattern. */
    fun matchesLearned(title: String, signatures: Set<String>): Boolean {
        if (signatures.isEmpty()) return false
        val words = StoryMatcher.keywords(title).toSet()
        if (words.isEmpty()) return false
        return signatures.any { signature ->
            val topic = signature.split('-').filter { it.isNotBlank() }.toSet()
            topic.size >= 3 && topic.intersect(words).size >= 3
        }
    }
}

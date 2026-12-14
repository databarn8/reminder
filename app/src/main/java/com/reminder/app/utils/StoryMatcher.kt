package com.reminder.app.utils

/**
 * Groups headlines that belong to the same story without any network or model:
 * the topic words of a title are its key, and two titles belong together when
 * they share at least two of them.
 *
 * "Storm closes schools across the north" and "Storm: schools shut for a third
 * day in the north" share {storm, schools, north} and chain up; "Storm warning
 * for the coast" shares only {storm} and stays separate.
 */
object StoryMatcher {

    private val STOP = setOf(
        "the", "a", "an", "and", "or", "of", "to", "in", "on", "for", "with", "at", "by", "from",
        "as", "is", "are", "was", "were", "be", "been", "being", "says", "said", "say", "after",
        "over", "into", "amid", "new", "how", "why", "what", "who", "whom", "this", "that",
        "these", "those", "its", "it's", "will", "would", "not", "but", "his", "her", "their",
        "our", "your", "you", "we", "they", "he", "she", "i", "up", "down", "out", "off",
        "about", "against", "between", "during", "before", "following", "live", "update",
        "updates", "latest", "today", "yesterday", "tomorrow", "first", "second", "third"
    )

    /** Topic words of a title, lowercase, longest first, duplicates removed. */
    fun keywords(title: String): List<String> =
        title.lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in STOP }
            .distinct()
            .sortedByDescending { it.length }

    /** A stable key for the story a title belongs to. */
    fun keyFor(title: String): String = keywords(title).take(4).sorted().joinToString("-")

    /** How many topic words two keys share. */
    fun shared(a: String, b: String): Int =
        a.split('-').toSet().intersect(b.split('-').toSet()).size

    /** True when [title] reads like a follow-up of [storyKey]. */
    fun matches(storyKey: String, title: String): Boolean {
        if (storyKey.isBlank()) return false
        val story = storyKey.split('-').toSet()
        val words = keywords(title).toSet()
        return story.intersect(words).size >= 2
    }
}

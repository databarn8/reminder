package com.reminder.app.utils

import java.util.Locale
import kotlin.math.ln

/**
 * Lightweight on-device machine-learning classifier for junk headlines.
 *
 * Multinomial Naive Bayes over title words, trained from:
 *  - built-in labeled examples (finance advice / lifestyle noise vs real market news)
 *  - the user's own Good / Junk bucket marks (stored in NewsPrefs)
 *
 * Runs fully offline, takes microseconds, and needs no model download. The
 * rule-based NewsNoiseFilter handles exact phrases, first-person money letters
 * and learned signatures first; this classifier catches paraphrased noise such
 * as "An A.I. Agent Did My Holiday Shopping...".
 */
object NewsMlClassifier {
    /** Log-odds needed before the ML model calls a headline junk (≈ 92.4% junk). */
    const val MIN_JUNK_LOG_ODDS = 2.5
    private const val ALPHA = 1.0

    private val STOP = setOf(
        "the", "a", "an", "and", "or", "of", "to", "in", "on", "for", "with", "at", "by", "from",
        "as", "is", "are", "was", "were", "be", "been", "being", "says", "said", "say", "after",
        "over", "into", "amid", "new", "how", "why", "what", "who", "whom", "this", "that",
        "these", "those", "its", "it's", "will", "would", "not", "but", "his", "her", "their",
        "our", "your", "you", "we", "they", "he", "she", "i", "up", "down", "out", "off",
        "about", "against", "between", "during", "before", "following", "live", "update",
        "updates", "latest", "today", "yesterday", "tomorrow", "first", "second", "third"
    )

    /** Built-in labeled examples: personal-finance advice, lifestyle, promos, clickbait. */
    private val JUNK_SEEDS = listOf(
        "I\u2019m the Secret Santa for an unpopular co-worker. Do I buy him a \$25 copy of \u2018How to Win Friends and Influence People\u2019?",
        "Is it fair to ask a family member for a loan right before Christmas?",
        "The most popular Moneyist column of 2026 came from a man in his 70s working at Walmart",
        "I put \$5,000 in a 529 plan for my nephew \u2014 his mother then adopted a \$1,000 dog. Do I retaliate?",
        "My brother is broke. My parents are selling him their \$850,000 house at a discount. Am I selfish to object?",
        "The year\u2019s most popular Moneyist letter came from a Walmart worker in his 70s",
        "Sound smart at your holiday table with these MarketWatch conversation starters",
        "Is the stock market open on Christmas? Will the post office deliver mail?",
        "\u2018Artificial\u2019 Movie Cast Guide: Who Plays Sam Altman and More",
        "Odd Lots: Danny Meyer on Scaling Up Restaurants (Podcast)",
        "These 9 Stocks Are Flying Under the Radar With Up to 152% Upside Potential",
        "5 Warm Weather Hotels Where You Can Escape the Cold",
        "In 2027, Record Your Customer Service Calls to Avoid Travel Hiccups",
        "Do I Have to Wear an Ugly Holiday Sweater to My Office Party?",
        "An A.I. Agent Did My Holiday Shopping. It (Mostly) Saved Christmas.",
        "Best credit cards for holiday shopping",
        "How to save money on groceries",
        "Should you pay off your mortgage or invest?",
        "What is a 401(k) and how does it work?",
        "I inherited \$200,000 \u2014 what should I do?",
        "My husband wants to retire early. Can we afford it?",
        "The Moneyist: My sister wants a loan",
        "5 mistakes retirees make with Social Security",
        "Why you should never carry a credit card balance",
        "Here are the best high-yield savings accounts this month"
    )

    /** Built-in labeled examples: real market, economy and business reporting. */
    private val GOOD_SEEDS = listOf(
        "Dow ends holiday-shortened session up 430 points as 'Santa rally' period begins",
        "Stocks up in final hour of holiday-shortened trade as 'Santa rally' window opens",
        "Mortgage rates inch higher above 7%, offering no help for home buyers in 2027",
        "Diesel drops below \$5 a gallon for first time since July, easing inflation fears",
        "SpaceX stands to be the biggest contributor to the AI buildout \u2014 and these stocks could benefit",
        "AI is getting smarter than people, Sam Altman warns. His pitch: a new regulator.",
        "Economic calendar: Trade-gap data and wholesale and retail inventories up next",
        "Stock-market \u2018Santa Claus rally\u2019 period kicks off with gains \u2014 live updates",
        "Weaponized AI makes cybersecurity my top play in 2027, says early Airbnb investor Rick Heitzmann",
        "The price of risk: Insurers' 2027 outlook amid hurricanes, war and El Ni\u00f1o",
        "Capital One to buy Cars.com for about \$993 million",
        "New York Fed President Williams says AI-driven inflation likely will require higher interest rates",
        "China's economy shows continued weakness in November as key economic indicators disappoint",
        "Core inflation accelerated to a three-year high, Fed\u2019s preferred measure shows",
        "U.S., China extend trade truce by six months as Trump weighs AI chip export bill",
        "Japan\u2019s megabanks are betting billions on India\u2019s credit boom",
        "China\u2019s Central Bank Flags Bond-Market Risks After Yields Slide",
        "Russia Reopens Crimea Bridge to Cars Under Temporary Plan",
        "China Stocks Erase Rally Sparked by Authorities\u2019 Rare Midday Vow",
        "U.S. and China Extend Trade Truce to July",
        "Price Increases Kept Pressure on U.S. Consumers in November",
        "Singapore to Bring Criminal Charges Against Megaspeed",
        "How the U.S. Blockade Has Crushed Iran\u2019s Oil Exports",
        "Fed\u2019s Inflation Problem Runs Deeper Than the Iran War",
        "Dow Crosses 50,000 as Wall Street Shrugs Off Inflation and Fed Rate Fears",
        "New Home Sales Plunge 11.1% in November to Lowest Level in 4 Years",
        "Copper shows how AI is messing with markets",
        "Bond yields are rising everywhere\u2014except China",
        "Stock markets are tuning out Trump on tariffs",
        "Europe\u2019s banks measure up to America\u2019s better than you might think"
    )

    private data class Model(
        val junkCounts: Map<String, Int>,
        val goodCounts: Map<String, Int>,
        val junkTokens: Int,
        val goodTokens: Int,
        val vocabSize: Int,
        val junkDocs: Int,
        val goodDocs: Int
    )

    private data class Key(val junk: Set<String>, val good: Set<String>)

    private var cacheKey: Key? = null
    private var cacheModel: Model? = null

    fun tokens(title: String): List<String> =
        NewsNoiseFilter.normalizeTitle(title)
            .replace(Regex("[^a-z0-9]+"), " ")
            .split(' ')
            .filter { it.length >= 3 && it !in STOP }

    @Synchronized
    private fun model(junkExamples: Set<String>, goodExamples: Set<String>): Model {
        val key = Key(junkExamples, goodExamples)
        cacheModel?.takeIf { cacheKey == key }?.let { return it }

        val junkDocs = JUNK_SEEDS + junkExamples.filter { it.isNotBlank() }
        val goodDocs = GOOD_SEEDS + goodExamples.filter { it.isNotBlank() }
        val junkCounts = HashMap<String, Int>()
        val goodCounts = HashMap<String, Int>()
        var junkTokens = 0
        var goodTokens = 0
        junkDocs.forEach { doc ->
            tokens(doc).forEach { token ->
                junkCounts[token] = (junkCounts[token] ?: 0) + 1
                junkTokens++
            }
        }
        goodDocs.forEach { doc ->
            tokens(doc).forEach { token ->
                goodCounts[token] = (goodCounts[token] ?: 0) + 1
                goodTokens++
            }
        }
        val vocab = HashSet<String>(junkCounts.keys)
        vocab.addAll(goodCounts.keys)
        val built = Model(
            junkCounts = junkCounts,
            goodCounts = goodCounts,
            junkTokens = junkTokens,
            goodTokens = goodTokens,
            vocabSize = vocab.size,
            junkDocs = junkDocs.size,
            goodDocs = goodDocs.size
        )
        cacheKey = key
        cacheModel = built
        return built
    }

    /** Log-odds that [title] is junk (> 0 means more junk-like). */
    fun junkLogOdds(title: String, junkExamples: Set<String>, goodExamples: Set<String>): Double {
        val tokens = tokens(title)
        if (tokens.isEmpty()) return 0.0
        val m = model(junkExamples, goodExamples)
        if (m.junkDocs == 0 || m.goodDocs == 0 || m.vocabSize == 0) return 0.0
        var score = ln(m.junkDocs.toDouble() / m.goodDocs.toDouble())
        val junkDenom = m.junkTokens + ALPHA * m.vocabSize
        val goodDenom = m.goodTokens + ALPHA * m.vocabSize
        tokens.forEach { token ->
            val cj = m.junkCounts[token] ?: 0
            val cg = m.goodCounts[token] ?: 0
            if (cj == 0 && cg == 0) return@forEach
            score += ln((cj + ALPHA) / junkDenom) - ln((cg + ALPHA) / goodDenom)
        }
        return score
    }

    fun isJunk(title: String, junkExamples: Set<String>, goodExamples: Set<String>): Boolean =
        junkLogOdds(title, junkExamples, goodExamples) >= MIN_JUNK_LOG_ODDS
}

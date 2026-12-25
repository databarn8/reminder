package com.reminder.app.utils

import java.util.Locale

/**
 * On-device "earth-shaking news" filter: keeps only major headlines
 * (wars/ceasefires, disasters with real casualties, central-bank/inflation
 * shocks, trade war / chip-export fights, market extremes, multi-billion/big
 * events). Routine market wraps, previews, personal-finance and lifestyle
 * pieces score below the bar and are not downloaded while this filter is on.
 */
object MajorNewsClassifier {
    /** Minimum impact score to count as earth-shaking. */
    const val MIN_SCORE = 4

    private data class Rule(val label: String, val weight: Int, val regex: Regex, val core: Boolean = true)

    private val RULES = listOf(
        Rule(
            "CRISIS",
            5,
            Regex(
                "\\b(nuclear (?:war|strike|weapons?|deal|test)|invasion|invaded|airstrikes?|air strikes?|" +
                    "missile strikes?|ballistic missiles?|suicide bombings?|bombings?|massacres?|" +
                    "assassinat(?:ion|ed)|coup|martial law|state of emergency|famine|earthquakes?|tsunami|" +
                    "ceasefire|blockade|sovereign default|market crash|stock market crash|circuit breaker|" +
                    "trading halted|world war|declares? war|bear market)\\b",
                RegexOption.IGNORE_CASE
            )
        ),
        Rule(
            "INFLATION_SPIKE",
            5,
            Regex(
                "\\binflation\\b[^.]{0,30}\\b(?:accelerat\\w*|three-year high|record high|surge\\w*|spike\\w*|jump\\w*)\\b|" +
                    "\\b(?:accelerat\\w*|record high|surging|spiking)\\s+inflation\\b",
                RegexOption.IGNORE_CASE
            )
        ),
        Rule(
            "INFLATION_PROBLEM",
            4,
            Regex("\\binflation\\b[^.]{0,25}\\b(?:problem|shock|crisis)\\b", RegexOption.IGNORE_CASE)
        ),
        Rule(
            "MACRO",
            4,
            Regex(
                "\\b(trade war|trade truce|export controls?|chip exports?|export ban|chip ban|" +
                    "rate (?:decision|hike|cut)|recession|bankruptcy|collapse[ds]?|shutdown|bailout|stimulus|" +
                    "tightens? sanctions|sanctions? on|export curbs)\\b",
                RegexOption.IGNORE_CASE
            )
        ),
        Rule(
            "CENTRAL",
            4,
            Regex(
                "\\bcentral banks?\\b[^.]{0,35}\\b(?:cuts?|raises?|hikes?|flags?|must|emergency|bond[- ]market)\\b|" +
                    "\\bfederal reserve\\b[^.]{0,35}\\b(?:cuts?|raises?|hikes?|decision|emergency)\\b|" +
                    "\\b(?:cuts?|raises?|hikes?)\\s+(?:interest\\s+)?rates\\b",
                RegexOption.IGNORE_CASE
            )
        ),
        Rule(
            "CASUALTY",
            4,
            Regex(
                "\\b(?:dozens|tens|hundreds|thousands)\\b[^.]{0,15}\\b(?:killed|dead|deaths|evacuated|displaced)\\b|" +
                    "\\b(?:[5-9]|[1-9]\\d+)\\s+(?:people\\s+)?(?:killed|dead|deaths)\\b|" +
                    "\\b(?:kill|kills|killed)\\s+(?:at least\\s+)?(?:[5-9]|[1-9]\\d+)\\b",
                RegexOption.IGNORE_CASE
            )
        ),
        Rule(
            "MARKET",
            3,
            Regex(
                "\\b(plunge[ds]?|plunging|crashed?|crashes|tumble[ds]?|sell-?offs?|routs?|" +
                    "record (?:high|low|loss|drop|plunge|rally|losing streak)|all-time (?:high|low)|" +
                    "slump(?:s|ed)?|soar(?:s|ed)?|surge[ds]?|dive[ds]?)\\b",
                RegexOption.IGNORE_CASE
            )
        ),
        Rule(
            "TECH",
            2,
            Regex(
                "\\b(nvidia|openai|apple|microsoft|google|alphabet|amazon|tesla|spacex|boeing|tsmc|asml|" +
                    "intel|jpmorgan|goldman sachs|bitcoin)\\b",
                RegexOption.IGNORE_CASE
            ),
            core = false
        ),
        Rule(
            "POL",
            1,
            Regex("\\b(trump|putin|zelensky|biden|xi jinping|elections?|resigns?|resigned)\\b", RegexOption.IGNORE_CASE),
            core = false
        ),
        Rule(
            "GEO",
            1,
            Regex("\\b(ukraine|russia|china|chinese|iran|israel|taiwan|saudi arabia|gaza)\\b", RegexOption.IGNORE_CASE),
            core = false
        )
    )

    private val NEGATIVE = listOf(
        3 to Regex(
            "\\b(what to expect|economic calendar|outlook|preview|what we know|explainer|here are|" +
                "here's|opinion|newsletter|podcast)\\b",
            RegexOption.IGNORE_CASE
        ),
        2 to Regex(
            "\\b(final hour|holiday-shortened|little changed|inch higher|tick higher|santa rally|" +
                "conversation starters)\\b",
            RegexOption.IGNORE_CASE
        ),
        2 to Regex(
            "\\b(offer a lesson|lesson for|what it means for|how to|ten things|things to know)\\b",
            RegexOption.IGNORE_CASE
        )
    )

    private val PERCENT = Regex("\\b(\\d+(?:\\.\\d+)?)\\s*%")
    private val TRILLION = Regex("\\btrillion\\b", RegexOption.IGNORE_CASE)
    private val BILLION = Regex("\\bbillion\\b", RegexOption.IGNORE_CASE)
    private val MILESTONE = Regex("\\b(?:crosses|crossed|tops|hits|reaches)\\s+(\\d[\\d,]*)\\b", RegexOption.IGNORE_CASE)

    fun normalizeTitle(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')
            .replace('\u201C', '"')
            .replace('\u201D', '"')
            .replace(Regex("\\s+"), " ")
            .trim()

    fun score(title: String): Int {
        val n = normalizeTitle(title)
        if (n.isEmpty()) return 0
        var score = 0
        var core = false
        RULES.forEach { rule ->
            val matches = rule.regex.findAll(n).map { it.value }.distinct().take(2).toList()
            if (matches.isNotEmpty()) {
                score += rule.weight * matches.size
                if (rule.core) core = true
            }
        }
        val percent = PERCENT.find(n)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        if (percent != null) {
            score += when {
                percent >= 10 -> 3
                percent >= 5 -> 2
                else -> 0
            }
        }
        if (TRILLION.containsMatchIn(n)) score += 3 else if (BILLION.containsMatchIn(n)) score += 1
        val milestone = MILESTONE.find(n)?.groupValues?.getOrNull(1)
            ?.replace(",", "")?.toLongOrNull()
        if (milestone != null && milestone >= 1_000L) {
            score += 4
            core = true
        }
        NEGATIVE.forEach { (penalty, regex) ->
            if (regex.containsMatchIn(n)) score -= penalty
        }
        if (n.endsWith("?")) score -= 1
        return if (core) score else 0
    }

    fun isEarthShaking(title: String): Boolean = score(title) >= MIN_SCORE
}

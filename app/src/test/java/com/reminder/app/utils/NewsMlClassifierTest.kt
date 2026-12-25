package com.reminder.app.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsMlClassifierTest {

    @Test
    fun `local ML classifier flags paraphrased lifestyle noise but not market news`() {
        val junk = "An A.I. Agent Did My Holiday Shopping. It (Mostly) Saved Christmas."
        val real = "Dow Crosses 50,000 as Wall Street Shrugs Off Inflation and Fed Rate Fears"
        assertTrue(NewsMlClassifier.isJunk(junk, emptySet(), emptySet()))
        assertFalse(NewsMlClassifier.isJunk(real, emptySet(), emptySet()))
        // Same check through the full junk filter, scoped to a finance source.
        assertTrue(NewsNoiseFilter.isJunk(junk, NewsSettings(), "NYT Business"))
        assertFalse(NewsNoiseFilter.isJunk(real, NewsSettings(), "MarketWatch Breaking News"))
    }

    @Test
    fun `junk feedback examples teach the model a new pattern`() {
        val examples = setOf(
            "Acme moon rocket launch thrills crowds",
            "Acme moon rocket launch delayed again",
            "Acme moon rocket test reaches orbit"
        )
        assertTrue(
            NewsMlClassifier.junkLogOdds(
                "Acme moon rocket launch faces weather delay",
                examples,
                emptySet()
            ) >= NewsMlClassifier.MIN_JUNK_LOG_ODDS
        )
        assertFalse(
            NewsMlClassifier.isJunk(
                "Egg prices fall for a third straight month",
                examples,
                emptySet()
            )
        )
    }
}

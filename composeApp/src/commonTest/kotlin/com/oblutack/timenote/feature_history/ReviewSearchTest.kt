package com.oblutack.timenote.feature_history

import com.oblutack.timenote.feature_history.domain.HistoryFilter
import com.oblutack.timenote.feature_history.domain.filterSessions
import com.oblutack.timenote.feature_history.domain.IntentionOutcome
import com.oblutack.timenote.feature_history.domain.nextMinRating
import com.oblutack.timenote.feature_history.domain.nextOutcomeFilter
import com.oblutack.timenote.testutil.testNote
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReviewSearchTest {
    private val all = listOf(
        testNote("plain"),
        testNote("planned").copy(intention = "Outline the quarterly report"),
        testNote("wise").copy(reflection = "Mornings work best for deep thinking", rating = 5),
        testNote("meh").copy(rating = 2),
        testNote("good").copy(rating = 4)
    )

    private fun run(filter: HistoryFilter = HistoryFilter(), query: String = "") =
        filterSessions(all, filter, query, LocalDate(2026, 11, 26), TimeZone.UTC, 0L).map { it.id }

    private val answered = listOf(
        testNote("kept").copy(intention = "Ship it", intentionOutcome = IntentionOutcome.YES),
        testNote("half").copy(intention = "Ship it", intentionOutcome = IntentionOutcome.PARTLY),
        testNote("missed").copy(intention = "Ship it", intentionOutcome = IntentionOutcome.NO),
        testNote("open").copy(intention = "Ship it"),
        testNote("none"),
    )

    private fun runAnswered(filter: HistoryFilter) =
        filterSessions(answered, filter, "", LocalDate(2026, 11, 26), TimeZone.UTC, 0L).map { it.id }

    @Test fun theDidItFilterKeepsOnlyThatAnswer() {
        assertEquals(listOf("kept"), runAnswered(HistoryFilter(outcome = IntentionOutcome.YES)))
        assertEquals(listOf("half"), runAnswered(HistoryFilter(outcome = IntentionOutcome.PARTLY)))
        assertEquals(listOf("missed"), runAnswered(HistoryFilter(outcome = IntentionOutcome.NO)))
        assertEquals(5, runAnswered(HistoryFilter()).size)
        assertTrue(HistoryFilter(outcome = IntentionOutcome.NO).isActive)
    }

    @Test fun theDidItChipCyclesThroughTheAnswersAndBackToAny() {
        assertEquals(IntentionOutcome.YES, nextOutcomeFilter(null))
        assertEquals(IntentionOutcome.PARTLY, nextOutcomeFilter(IntentionOutcome.YES))
        assertEquals(IntentionOutcome.NO, nextOutcomeFilter(IntentionOutcome.PARTLY))
        assertEquals(null, nextOutcomeFilter(IntentionOutcome.NO))
    }

    @Test fun searchFindsTheIntention() = assertEquals(listOf("planned"), run(query = "quarterly"))

    @Test fun searchFindsTheReflectionIgnoringCase() = assertEquals(listOf("wise"), run(query = "DEEP THINKING"))

    @Test fun aRatingFilterKeepsSessionsRatedAtLeastThat() {
        assertEquals(listOf("wise", "good"), run(HistoryFilter(minRating = 4)))
        assertEquals(listOf("wise"), run(HistoryFilter(minRating = 5)))
        assertEquals(listOf("wise", "good"), run(HistoryFilter(minRating = 3)))
    }

    @Test fun unratedSessionsNeverPassARatingFilterAndAllPassWithout() {
        assertFalse("plain" in run(HistoryFilter(minRating = 3)))
        assertEquals(5, run().size)
    }

    @Test fun theRatingFilterCountsAsAnActiveFilterAndCyclesBackToAny() {
        assertTrue(HistoryFilter(minRating = 3).isActive)
        assertFalse(HistoryFilter().isActive)
        var r = 0
        val seen = List(5) { r = nextMinRating(r); r }
        assertEquals(listOf(3, 4, 5, 0, 3), seen)
    }
}

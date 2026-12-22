package com.oblutack.timenote.feature_timer

import com.oblutack.timenote.feature_timer.domain.BREAK_SUGGESTIONS
import com.oblutack.timenote.feature_timer.domain.breakCoachLine
import com.oblutack.timenote.feature_timer.domain.breakEndText
import com.oblutack.timenote.feature_timer.domain.breakIsOver
import com.oblutack.timenote.feature_timer.domain.breakRemainingMillis
import com.oblutack.timenote.feature_timer.domain.breakSuggestion
import com.oblutack.timenote.feature_timer.domain.breakTargetMinutes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BreakCoachTest {
    private fun min(m: Long) = m * 60_000L

    @Test fun theBreakGrowsWithTheWorkBeforeIt() {
        assertEquals(5, breakTargetMinutes(0))
        assertEquals(5, breakTargetMinutes(min(49)))
        assertEquals(10, breakTargetMinutes(min(50)))
        assertEquals(10, breakTargetMinutes(min(89)))
        assertEquals(15, breakTargetMinutes(min(90)))
        assertEquals(15, breakTargetMinutes(min(300)))
    }

    @Test fun theCountdownReadsMinutesAndSeconds() {
        assertEquals("5:00 left", breakCoachLine(5, 0))
        assertEquals("3:41 left", breakCoachLine(5, 79))
        assertEquals("0:01 left", breakCoachLine(5, 299))
    }

    @Test fun whenTheBreakIsOverItAsks() {
        assertEquals("Ready to resume?", breakCoachLine(5, 300))
        assertEquals("Ready to resume?", breakCoachLine(5, 4000))
    }

    @Test fun overIsDecidedBySeconds() {
        assertFalse(breakIsOver(5, 299))
        assertTrue(breakIsOver(5, 300))
        assertEquals(min(5), breakRemainingMillis(5, 0))
        assertEquals(0, breakRemainingMillis(5, min(5)))
    }

    @Test fun suggestionsFollowEachOtherAndWrapAround() {
        assertEquals(BREAK_SUGGESTIONS[0], breakSuggestion(1))
        assertEquals(BREAK_SUGGESTIONS[1], breakSuggestion(2))
        assertEquals(BREAK_SUGGESTIONS[0], breakSuggestion(BREAK_SUGGESTIONS.size + 1))
        assertEquals(BREAK_SUGGESTIONS[0], breakSuggestion(0).let { BREAK_SUGGESTIONS[0] }, "a zero count does not crash")
        breakSuggestion(0)
    }

    @Test fun noSuggestionRepeatsBackToBack() {
        for (n in 1..20) assertTrue(breakSuggestion(n) != breakSuggestion(n + 1))
    }

    @Test fun theNotificationNamesTheBreak() {
        assertEquals("Your 5 min break is over. Ready to resume?", breakEndText(5))
    }
}

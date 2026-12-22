package com.oblutack.timenote.feature_history

import com.oblutack.timenote.core.SessionHeader
import com.oblutack.timenote.feature_history.domain.buildSessionCard
import com.oblutack.timenote.feature_history.domain.cardDuration
import com.oblutack.timenote.testutil.testNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionCardTest {
    private val header = SessionHeader("Wed 25 Nov", "6:40 \u2013 7:28 PM")

    @Test fun durationsAreShortAndReadable() {
        assertEquals("30 s", cardDuration(30))
        assertEquals("42 min", cardDuration(42 * 60 + 59))
        assertEquals("1 h 05 min", cardDuration(3900))
        assertEquals("2 h 00 min", cardDuration(7200))
        assertEquals("0 s", cardDuration(-5))
    }

    @Test fun cardCarriesTheTotalsAndTheHeader() {
        val card = buildSessionCard(testNote("a", title = "Chapter 3", activeSeconds = 2700, pauseSeconds = 600), folderName = "Thesis", header = header)
        assertEquals("Chapter 3", card.title)
        assertEquals("Wed 25 Nov \u00B7 6:40 \u2013 7:28 PM", card.dateLine)
        assertEquals("Thesis", card.placeLine)
        assertEquals("45 min", card.focus)
        assertEquals("10 min", card.breaks)
        assertEquals("55 min", card.total)
        assertEquals(3300, card.strip.totalSeconds)
        assertNull(card.rating)
    }

    @Test fun blankTitleAndNoFolderAreHandled() {
        val card = buildSessionCard(testNote("a", title = "  ", activeSeconds = 60), folderName = null, header = header)
        assertEquals("Untitled session", card.title)
        assertEquals("", card.placeLine)
    }
}

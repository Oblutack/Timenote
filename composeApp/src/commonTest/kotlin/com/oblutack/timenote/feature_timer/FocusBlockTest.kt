package com.oblutack.timenote.feature_timer

import com.oblutack.timenote.feature_timer.domain.blockEndText
import com.oblutack.timenote.feature_timer.domain.blockFraction
import com.oblutack.timenote.feature_timer.domain.blockLabel
import com.oblutack.timenote.feature_timer.domain.blockLength
import com.oblutack.timenote.feature_timer.domain.blockRemainingMillis
import com.oblutack.timenote.feature_timer.domain.cleanFocusBlockMinutes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FocusBlockTest {
    @Test fun aTypedLengthIsKeptOnlyWhenItIsUsable() {
        assertEquals(25, cleanFocusBlockMinutes(25))
        assertEquals(1, cleanFocusBlockMinutes(1))
        assertEquals(720, cleanFocusBlockMinutes(720))
        assertNull(cleanFocusBlockMinutes(0))
        assertNull(cleanFocusBlockMinutes(721))
        assertNull(cleanFocusBlockMinutes(-5))
        assertNull(cleanFocusBlockMinutes(null))
    }

    @Test fun timeLeftCountsDownFromTheTargetAndGoesNegativeInOvertime() {
        assertEquals(25 * 60_000L, blockRemainingMillis(25, 0))
        assertEquals(60_000L, blockRemainingMillis(25, 24 * 60_000L))
        assertEquals(0L, blockRemainingMillis(25, 25 * 60_000L))
        assertEquals(-30_000L, blockRemainingMillis(25, 25 * 60_000L + 30_000L))
    }

    @Test fun theRingFillsTowardTheTargetAndStaysFull() {
        assertEquals(0.004f, blockFraction(25, 0))
        assertEquals(0.5f, blockFraction(50, 25 * 60L))
        assertEquals(1f, blockFraction(25, 25 * 60L))
        assertEquals(1f, blockFraction(25, 99 * 60L))
    }

    @Test fun theLineUnderTheRingSaysHowMuchIsLeftOrHowFarOver() {
        assertEquals("of 25 min", blockLabel(25, 0))
        assertEquals("of 25 min", blockLabel(25, 25 * 60L - 1))
        assertEquals("+0:00 over", blockLabel(25, 25 * 60L))
        assertEquals("+3:12 over", blockLabel(25, 25 * 60L + 192))
        assertEquals("+61:05 over", blockLabel(25, 25 * 60L + 61 * 60 + 5))
    }

    @Test fun lengthsReadNaturally() {
        assertEquals("25 min", blockLength(25))
        assertEquals("1 h", blockLength(60))
        assertEquals("1 h 30 min", blockLength(90))
        assertEquals("2 h", blockLength(120))
        assertEquals("90 min done. Keep going, or end the session when you are ready.".replace("90 min", "1 h 30 min"), blockEndText(90))
    }
}

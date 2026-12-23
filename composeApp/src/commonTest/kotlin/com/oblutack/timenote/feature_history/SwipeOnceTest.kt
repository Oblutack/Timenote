package com.oblutack.timenote.feature_history

import com.oblutack.timenote.feature_history.presentation.SwipeOnce
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwipeOnceTest {
    @Test fun aSwipeActsOnceAndOnlyAfterTheFingerIsLifted() {
        val swipe = SwipeOnce()
        assertFalse(swipe.mayAct(), "nothing was touched yet")
        swipe.fingerDown()
        assertFalse(swipe.mayAct(), "still dragging: it can be dragged back")
        swipe.fingerUp()
        assertTrue(swipe.mayAct())
        assertFalse(swipe.mayAct(), "asked again in the same swipe")
        swipe.fingerDown(); swipe.fingerUp()
        assertTrue(swipe.mayAct(), "the next swipe counts again")
    }
}

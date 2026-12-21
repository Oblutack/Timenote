package com.oblutack.timenote.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import com.oblutack.timenote.ui.components.ScreenMotion
import com.oblutack.timenote.ui.components.isTabRoute
import com.oblutack.timenote.ui.components.sessionTitleKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ScreenMotionTest {
    @Test fun theTimerWithItsArgumentsAndHistoryAreTheTabs() {
        assertTrue(isTabRoute("timer"))
        assertTrue(isTabRoute("timer?parentId={parentId}&waypointId={waypointId}&folderId={folderId}&token={token}"))
        assertTrue(isTabRoute("history"))
        assertFalse(isTabRoute("details/{id}"))
        assertFalse(isTabRoute("settings"))
        assertFalse(isTabRoute("graph"))
        assertFalse(isTabRoute(null))
    }

    @Test fun withAnimationsOffScreensJustChange() {
        val motion = ScreenMotion(animationsOn = false)
        assertEquals(EnterTransition.None, motion.enter("history", "details/{id}"))
        assertEquals(ExitTransition.None, motion.exit("history", "details/{id}"))
        assertEquals(EnterTransition.None, motion.popEnter("details/{id}", "history"))
        assertEquals(ExitTransition.None, motion.popExit("details/{id}", "history"))
        assertEquals(EnterTransition.None, motion.enter("timer", "history"))
    }

    @Test fun withAnimationsOnEveryMoveAnimates() {
        val motion = ScreenMotion(animationsOn = true)
        assertNotEquals(EnterTransition.None, motion.enter("history", "details/{id}"))
        assertNotEquals(ExitTransition.None, motion.popExit("details/{id}", "history"))
        assertNotEquals(EnterTransition.None, motion.enter("timer", "history"))
    }

    @Test fun theTitleOfOneSessionHasOneNameOnBothScreens() {
        assertEquals(sessionTitleKey("a1"), sessionTitleKey("a1"))
        assertNotEquals(sessionTitleKey("a1"), sessionTitleKey("a2"))
    }
}

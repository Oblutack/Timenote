package com.oblutack.timenote.core

import kotlin.test.Test
import kotlin.test.assertEquals

class QuickTileTest {
    @Test fun idleOffersStart() {
        assertEquals(TileView(TileMode.IDLE, "Start"), tileView(running = false, paused = false, title = null))
        assertEquals(TileView(TileMode.IDLE, "Start"), tileView(running = false, paused = false, title = "Old name"))
    }

    @Test fun runningShowsTheSessionName() {
        assertEquals(TileView(TileMode.RUNNING, "Deep work"), tileView(running = true, paused = false, title = "  Deep work "))
    }

    @Test fun runningWithoutAKnownNameStillSaysSo() {
        assertEquals(TileView(TileMode.RUNNING, "Running"), tileView(running = true, paused = false, title = null))
        assertEquals(TileView(TileMode.RUNNING, "Running"), tileView(running = true, paused = false, title = " "))
    }

    @Test fun aBreakSaysSoAndKeepsTheName() {
        assertEquals(TileView(TileMode.ON_BREAK, "On a break · Deep work"), tileView(running = false, paused = true, title = "Deep work"))
        assertEquals(TileView(TileMode.ON_BREAK, "On a break"), tileView(running = true, paused = true, title = null))
    }
}

class ContinueShortcutTest {
    @Test fun theRouteCarriesTheSessionId() {
        assertEquals("abc-123", continuedSessionId(continueSessionRoute("abc-123")))
    }

    @Test fun otherRoutesAreNotContinueRoutes() {
        assertEquals(null, continuedSessionId(null))
        assertEquals(null, continuedSessionId("settings"))
        assertEquals(null, continuedSessionId(START_SESSION_ROUTE))
        assertEquals(null, continuedSessionId("continue_session:"))
    }

    @Test fun shortTitlesKeepTheirWholeLabel() {
        assertEquals("Continue: Thesis", continueShortcutLabel("  Thesis "))
    }

    @Test fun longTitlesAreCut() {
        val label = continueShortcutLabel("A very long session title that goes on")
        assertEquals(25, label.length)
        assertEquals("…", label.takeLast(1))
    }
}

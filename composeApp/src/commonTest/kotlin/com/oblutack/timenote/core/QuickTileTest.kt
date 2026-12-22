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

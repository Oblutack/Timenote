package com.oblutack.timenote.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionWidgetTest {
    @Test fun idleOffersStartAndTheLastSession() {
        val v = widgetView(running = false, paused = false, title = null, lastTitle = "  Thesis intro ")
        assertEquals(WidgetMode.IDLE, v.mode)
        assertEquals("Start", v.primary)
        assertEquals("Last: Thesis intro", v.title)
        assertFalse(v.clockVisible)
        assertFalse(v.noteVisible)
    }

    @Test fun idleWithoutHistoryIsAnInvitation() {
        assertEquals("Start a session", widgetView(false, false, null, null).title)
        assertEquals("Start a session", widgetView(false, false, null, "  ").title)
    }

    @Test fun runningShowsTheTitleClockPauseAndNote() {
        val v = widgetView(running = true, paused = false, title = "Chapter 3", lastTitle = "ignored")
        assertEquals(WidgetMode.RUNNING, v.mode)
        assertEquals("FOCUS", v.label)
        assertEquals("Chapter 3", v.title)
        assertEquals("Pause", v.primary)
        assertTrue(v.clockVisible && v.noteVisible)
    }

    @Test fun pausedIsABreakWithResume() {
        val v = widgetView(running = true, paused = true, title = "Chapter 3", lastTitle = null)
        assertEquals(WidgetMode.ON_BREAK, v.mode)
        assertEquals("ON A BREAK", v.label)
        assertEquals("Resume", v.primary)
        assertTrue(v.clockVisible && v.noteVisible)
    }

    @Test fun aRunningSessionWithoutATitleHasAName() {
        assertEquals("Untitled session", widgetView(true, false, " ", null).title)
        assertEquals("Untitled session", widgetView(true, true, null, null).title)
    }
}

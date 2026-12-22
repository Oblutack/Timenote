package com.oblutack.timenote.feature_timer

import com.oblutack.timenote.feature_timer.domain.buildSessionNotification
import com.oblutack.timenote.feature_timer.domain.noteCountText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SessionNotificationTest {
    private fun build(
        title: String = "Chapter 3",
        folder: String? = "Thesis",
        notes: Int = 2,
        paused: Boolean = false,
        target: Int? = null,
        reached: Boolean = false,
        active: Long = 0,
        lock: Boolean = false,
    ) = buildSessionNotification(title, folder, 0xFF112233.toInt(), notes, paused, 5_000L, target, reached, active, lock)

    @Test fun showsTheTitleFolderAndNotes() {
        val n = build()
        assertEquals("Chapter 3", n.title)
        assertEquals("Thesis · 2 notes", n.details)
        assertEquals(0xFF112233.toInt(), n.accentArgb)
        assertNull(n.blockPercent)
    }

    @Test fun anUntitledSessionHasAName() = assertEquals("Untitled session", build(title = "  ").title)

    @Test fun leavesOutWhatThereIsNone() {
        assertEquals("", build(folder = null, notes = 0).details)
        assertEquals("Thesis", build(notes = 0).details)
        assertEquals("2 notes", build(folder = "").details)
    }

    @Test fun oneNoteIsSingular() {
        assertEquals("1 note", noteCountText(1))
        assertNull(noteCountText(0))
    }

    @Test fun aBreakSaysSoAndKeepsTheTitle() {
        val n = build(paused = true)
        assertEquals("Chapter 3", n.title)
        assertEquals("On break · Thesis · 2 notes", n.details)
        assertEquals(true, n.isPaused)
    }

    @Test fun aFillingBlockShowsWorkedMinutesAndAPercent() {
        val n = build(target = 25, active = 12 * 60 + 30)
        assertEquals("Thesis · 2 notes · 12/25 min", n.details)
        assertEquals(50, n.blockPercent)
    }

    @Test fun aFullBlockSaysItIsDoneAndDropsTheBar() {
        val n = build(target = 90, reached = true, active = 95 * 60)
        assertEquals("Thesis · 2 notes · Block done · 1 h 30 min", n.details)
        assertNull(n.blockPercent)
    }

    @Test fun theClockAloneNeverMakesAnotherPost() {
        val a = build()
        val b = a.copy(clockBaseMillis = 99_999L)
        assertEquals(a.withoutClock(), b.withoutClock())
        assertFalse(a == b)
    }
}

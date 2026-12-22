package com.oblutack.timenote.feature_timer

import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.StripKind
import com.oblutack.timenote.feature_timer.domain.StripSegment
import com.oblutack.timenote.feature_timer.domain.TimelineEvent
import com.oblutack.timenote.feature_timer.domain.buildSessionStrip
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionStripTest {
    private fun ev(type: EventType, at: String) = TimelineEvent(id = at + type, title = type.name, timestamp = at, type = type)

    @Test fun aSessionWithoutBreaksIsOneWorkStretchRoundedToTheMinute() {
        val s = buildSessionStrip(listOf(ev(EventType.START, "00:00:00")), 754)
        assertEquals(listOf(StripSegment(StripKind.WORK, 720)), s.segments)
        assertEquals(720, s.totalSeconds)
    }

    @Test fun breaksCutTheSessionInTheOrderTheyHappened() {
        val events = listOf(
            ev(EventType.START, "00:00:00"), ev(EventType.PAUSE, "00:10:00"),
            ev(EventType.RESUME, "00:15:00"), ev(EventType.NOTE, "00:20:00"),
        )
        val s = buildSessionStrip(events, 25 * 60 + 10)
        assertEquals(
            listOf(StripSegment(StripKind.WORK, 600), StripSegment(StripKind.BREAK, 300), StripSegment(StripKind.WORK, 600)),
            s.segments
        )
        assertEquals(listOf(1200), s.noteAtSeconds)
        assertEquals(1500, s.totalSeconds)
    }

    @Test fun theRunningTimelineListsTheNewestFirstAndTheOrderStillComesOutRight() {
        val newestFirst = listOf(
            ev(EventType.NOTE, "00:20:00"), ev(EventType.RESUME, "00:15:00"),
            ev(EventType.PAUSE, "00:10:00"), ev(EventType.START, "00:00:00"),
        )
        val s = buildSessionStrip(newestFirst, 25 * 60)
        assertEquals(
            listOf(StripSegment(StripKind.WORK, 600), StripSegment(StripKind.BREAK, 300), StripSegment(StripKind.WORK, 600)),
            s.segments
        )
    }

    @Test fun aBreakInProgressIsTheLastStretch() {
        val events = listOf(ev(EventType.START, "00:00:00"), ev(EventType.PAUSE, "00:05:00"))
        val s = buildSessionStrip(events, 8 * 60)
        assertEquals(listOf(StripSegment(StripKind.WORK, 300), StripSegment(StripKind.BREAK, 180)), s.segments)
    }

    @Test fun theFirstMinuteHasNoBarYetAndStaysSafe() {
        val s = buildSessionStrip(listOf(ev(EventType.START, "00:00:00"), ev(EventType.NOTE, "00:00:20")), 45)
        assertEquals(emptyList(), s.segments)
        assertEquals(emptyList(), s.noteAtSeconds)
        assertEquals(0, s.totalSeconds)
    }

    @Test fun segmentsAlwaysAddUpToTheTotalEvenWithUnreadableTimes() {
        val s = buildSessionStrip(listOf(ev(EventType.PAUSE, "garbage"), ev(EventType.RESUME, "00:03:07")), 600)
        assertEquals(600, s.totalSeconds)
    }
}

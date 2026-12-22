package com.oblutack.timenote.feature_history

import com.oblutack.timenote.feature_history.domain.PastSessionDraft
import com.oblutack.timenote.feature_history.domain.buildPastSession
import com.oblutack.timenote.feature_history.domain.clockText
import com.oblutack.timenote.feature_history.domain.defaultPastDraft
import com.oblutack.timenote.feature_history.domain.endMillis
import com.oblutack.timenote.feature_history.domain.overlappingSession
import com.oblutack.timenote.feature_history.domain.pastSessionProblem
import com.oblutack.timenote.feature_history.domain.shiftDays
import com.oblutack.timenote.feature_history.domain.startMillis
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.buildSessionStrip
import com.oblutack.timenote.feature_timer.domain.StripKind
import com.oblutack.timenote.testutil.testNote
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PastSessionTest {
    private val zone = TimeZone.UTC
    private val day = LocalDate(2026, 10, 10)
    private fun millis(h: Int, m: Int, d: LocalDate = day) = LocalDateTime(d.year, d.monthNumber, d.dayOfMonth, h, m).toInstant(zone).toEpochMilliseconds()
    private val now = millis(18, 0, LocalDate(2026, 10, 14))

    @Test fun startAndEndFollowTheDraft() {
        val d = PastSessionDraft(day, 14 * 60 + 30, workMinutes = 80, breakMinutes = 10)
        assertEquals(millis(14, 30), d.startMillis(zone))
        assertEquals(millis(16, 0), d.endMillis(zone))
    }

    @Test fun problemsAreSaidInWords() {
        fun p(d: PastSessionDraft) = pastSessionProblem(d, now, zone)
        assertNull(p(PastSessionDraft(day, 600, 30, 0)))
        assertEquals("Say how long you worked.", p(PastSessionDraft(day, 600, 0, 20)))
        assertEquals("A session can be 24 hours at most.", p(PastSessionDraft(day, 0, 24 * 60, 5)))
        assertEquals("That ends in the future.", p(PastSessionDraft(LocalDate(2026, 10, 14), 17 * 60 + 30, 45, 0)))
        assertNull(p(PastSessionDraft(LocalDate(2026, 10, 14), 17 * 60, 60, 0))) // ends exactly now
    }

    @Test fun theSessionLooksLikeOneFromTheTimer() {
        var n = 0
        val s = buildPastSession("id1", "  Essay  ", "f1", emptyList(), PastSessionDraft(day, 14 * 60, 60, 10), zone) { "e${n++}" }
        assertEquals("Essay", s.title)
        assertEquals("f1", s.folderId)
        assertEquals(3600, s.activeSeconds)
        assertEquals(600, s.pauseSeconds)
        assertEquals("01:10:00", s.duration)
        assertEquals(millis(15, 10), s.createdAt)
        // newest first: end, resume, pause, start
        assertEquals(listOf(EventType.END, EventType.RESUME, EventType.PAUSE, EventType.START), s.timelineEvents.map { it.type })
        assertEquals(listOf("01:10:00", "00:40:00", "00:30:00", "00:00:00"), s.timelineEvents.map { it.timestamp })
        assertEquals("Session Ended: Essay", s.timelineEvents.first().title)
        assertTrue(s.timelineEvents.last().isLastItem && s.timelineEvents.dropLast(1).none { it.isLastItem })
        assertEquals(4, s.timelineEvents.map { it.id }.toSet().size)
        // the strip reads work 30, break 10, work 30
        val strip = buildSessionStrip(s.timelineEvents, 4200, roundToMinute = false)
        assertEquals(listOf(StripKind.WORK to 1800, StripKind.BREAK to 600, StripKind.WORK to 1800), strip.segments.map { it.kind to it.seconds })
    }

    @Test fun withoutBreakThereAreOnlyStartAndEnd() {
        val s = buildPastSession("id", "", null, emptyList(), PastSessionDraft(day, 600, 25, 0), zone) { "x${it()}" }
        assertEquals("Untitled Session", s.title)
        assertEquals(listOf(EventType.END, EventType.START), s.timelineEvents.map { it.type })
    }

    private fun it() = 1

    @Test fun overlapsAreFoundButDeletedAndAdjacentOnesAreNot() {
        val existing = testNote("a", createdAt = millis(15, 0), activeSeconds = 3600, title = "Morning").copy() // 14:00 to 15:00
        val gone = testNote("b", createdAt = millis(15, 0), activeSeconds = 3600, title = "Gone").copy(isDeleted = true)
        val list = listOf(existing, gone)
        assertEquals("Morning", overlappingSession(PastSessionDraft(day, 14 * 60 + 30, 60, 0), list, zone))
        assertNull(overlappingSession(PastSessionDraft(day, 15 * 60, 30, 0), list, zone))  // starts when it ends
        assertNull(overlappingSession(PastSessionDraft(day, 13 * 60, 60, 0), list, zone))  // ends when it starts
        assertNull(overlappingSession(PastSessionDraft(day, 14 * 60 + 30, 10, 0), listOf(gone), zone))
    }

    @Test fun helpersForTheSheet() {
        assertEquals("07:05", clockText(7 * 60 + 5))
        assertEquals(LocalDate(2026, 10, 9), day.shiftDays(-1))
        val d = defaultPastDraft(millis(10, 47, LocalDate(2026, 10, 14)), zone)
        assertEquals(LocalDate(2026, 10, 14), d.date)
        assertEquals(9 * 60 + 45, d.startMinuteOfDay)
        assertEquals(0, defaultPastDraft(millis(0, 20), zone).startMinuteOfDay)
    }
}

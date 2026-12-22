package com.oblutack.timenote.feature_insights

import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_insights.domain.comparedToBefore
import com.oblutack.timenote.feature_insights.domain.hourRange
import com.oblutack.timenote.feature_insights.domain.weekLabel
import com.oblutack.timenote.feature_insights.domain.weekStartOf
import com.oblutack.timenote.feature_insights.domain.weeklyReview
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.NoteLabel
import com.oblutack.timenote.feature_timer.domain.TimelineEvent
import com.oblutack.timenote.testutil.testFolder
import com.oblutack.timenote.testutil.testNote
import com.oblutack.timenote.testutil.testTag
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeeklyReviewTest {
    private val zone = TimeZone.UTC
    private val monday = LocalDate(2026, 10, 12)

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime(2026, 10, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private fun session(
        id: String, day: Int, hour: Int = 10, activeMin: Int = 30, pauseMin: Int = 0, folder: String? = null,
        tags: List<String> = emptyList(), rating: Int? = null, events: List<TimelineEvent> = emptyList(), deleted: Boolean = false
    ): Timenote = testNote(id, createdAt = at(day, hour), activeSeconds = activeMin * 60, pauseSeconds = pauseMin * 60)
        .copy(folderId = folder, tags = tags.map { testTag(it) }, rating = rating, timelineEvents = events, isDeleted = deleted)

    @Test fun theWeekStartsOnMonday() {
        assertEquals(monday, weekStartOf(LocalDate(2026, 10, 12)))
        assertEquals(monday, weekStartOf(LocalDate(2026, 10, 14)))
        assertEquals(monday, weekStartOf(LocalDate(2026, 10, 18)))
        assertEquals(LocalDate(2026, 10, 19), weekStartOf(LocalDate(2026, 10, 19)))
    }

    @Test fun anEmptyWeekIsEmpty() {
        val r = weeklyReview(listOf(session("a", day = 3)), emptyList(), monday, zone)
        assertTrue(r.isEmpty)
        assertEquals(0, r.activeSeconds)
        assertNull(r.longest)
        assertNull(r.busiestHour)
        assertNull(r.focusPercent)
    }

    @Test fun totalsAndDaysAreForTheWeekOnly() {
        val sessions = listOf(
            session("mon", 12, activeMin = 60, pauseMin = 20),
            session("wed", 14, activeMin = 30),
            session("sun", 18, activeMin = 15),
            session("nextMon", 19, activeMin = 99),
            session("lastSun", 11, activeMin = 45)
        )
        val r = weeklyReview(sessions, emptyList(), monday, zone)
        assertEquals(3, r.sessionCount)
        assertEquals(105 * 60, r.activeSeconds)
        assertEquals(20 * 60, r.pauseSeconds)
        assertEquals(listOf(3600, 0, 1800, 0, 0, 0, 900), r.perDay)
        assertEquals(3, r.daysWorked)
        assertEquals(45 * 60, r.previousActiveSeconds)
    }

    @Test fun deletedSessionsDoNotCount() {
        val r = weeklyReview(listOf(session("a", 12), session("b", 13, deleted = true)), emptyList(), monday, zone)
        assertEquals(1, r.sessionCount)
    }

    @Test fun focusShareIsWorkOverWorkPlusBreaks() {
        val r = weeklyReview(listOf(session("a", 12, activeMin = 45, pauseMin = 15)), emptyList(), monday, zone)
        assertEquals(75, r.focusPercent)
    }

    @Test fun timeIsGroupedByFolderBiggestFirstWithAnUnfiledRow() {
        val folders = listOf(testFolder("f1", "Thesis"), testFolder("f2", "Admin"))
        val r = weeklyReview(
            listOf(session("a", 12, activeMin = 30, folder = "f2"), session("b", 13, activeMin = 90, folder = "f1"), session("c", 14, activeMin = 10)),
            folders, monday, zone
        )
        assertEquals(listOf("Thesis", "Admin", "No folder"), r.byFolder.map { it.label })
        assertEquals(listOf(90 * 60, 30 * 60, 10 * 60), r.byFolder.map { it.seconds })
    }

    @Test fun aSessionWithTwoTagsCountsForBothAndUntaggedHasItsOwnRow() {
        val r = weeklyReview(
            listOf(session("a", 12, activeMin = 60, tags = listOf("t1", "t2")), session("b", 13, activeMin = 20, tags = listOf("t1")), session("c", 14, activeMin = 5)),
            emptyList(), monday, zone
        )
        assertEquals(listOf("t1" to 80 * 60, "t2" to 60 * 60, "No tag" to 5 * 60), r.byTag.map { it.label to it.seconds })
    }

    @Test fun workIsSpreadOverTheHoursItHappenedIn() {
        // saved at 10:00 after 90 minutes of work: it ran 08:30 to 10:00
        val r = weeklyReview(listOf(session("a", 12, hour = 10, activeMin = 90)), emptyList(), monday, zone)
        assertEquals(1800, r.perHour[8])
        assertEquals(3600, r.perHour[9])
        assertEquals(0, r.perHour[10])
        assertEquals(9, r.busiestHour)
        assertEquals(5400, r.perHour.sum())
    }

    @Test fun breaksAreLeftOutOfTheHours() {
        // 08:00 start, work 30 min, break 30 min, work 30 min: saved 09:30
        val events = listOf(
            TimelineEvent("1", "Session Started", "00:00:00", EventType.START),
            TimelineEvent("2", "Paused", "00:30:00", EventType.PAUSE),
            TimelineEvent("3", "Resumed", "01:00:00", EventType.RESUME)
        )
        val s = session("a", 12, hour = 9, activeMin = 60, pauseMin = 30, events = events).copy(createdAt = at(12, 9, 30))
        val r = weeklyReview(listOf(s), emptyList(), monday, zone)
        assertEquals(1800, r.perHour[8])
        assertEquals(1800, r.perHour[9])
        assertEquals(0, r.perHour[8] - 1800)
        assertEquals(3600, r.perHour.sum())
    }

    @Test fun theLongestSessionAndTheRatingsAreFound() {
        val r = weeklyReview(
            listOf(
                session("a", 12, activeMin = 20, rating = 5), session("b", 13, activeMin = 75, rating = 3).copy(title = "Deep work"),
                session("c", 14, activeMin = 40, rating = 4), session("d", 15, activeMin = 10)
            ),
            emptyList(), monday, zone
        )
        assertEquals("Deep work", r.longest?.title)
        assertEquals(75 * 60, r.longest?.seconds)
        assertEquals(2, r.highlyRated)
        assertEquals(3, r.rated)
    }

    @Test fun ideasAndBlockersAreCollectedInOrder() {
        val events = listOf(
            TimelineEvent("1", "Try the other index", "00:05:00", EventType.NOTE, label = NoteLabel.IDEA),
            TimelineEvent("2", "Plain note", "00:06:00", EventType.NOTE),
            TimelineEvent("3", "Waiting on data", "00:07:00", EventType.NOTE, label = NoteLabel.BLOCKER),
            TimelineEvent("4", "Finished it", "00:08:00", EventType.NOTE, label = NoteLabel.DONE)
        )
        val r = weeklyReview(listOf(session("a", 12, events = events)), emptyList(), monday, zone)
        assertEquals(listOf("Try the other index", "Waiting on data"), r.markedNotes.map { it.text })
        assertEquals(listOf(NoteLabel.IDEA, NoteLabel.BLOCKER), r.markedNotes.map { it.label })
    }

    @Test fun aColourOnAFolderComesThrough() {
        val folders = listOf(testFolder("f1", "Thesis"))
        val r = weeklyReview(listOf(session("a", 12, folder = "f1")), folders, monday, zone)
        assertEquals(Color(0xFF4CAF50), r.byFolder.single().color)
    }

    @Test fun weeksAreNamedByHowFarBack() {
        assertEquals("This week", weekLabel(monday, monday))
        assertEquals("Last week", weekLabel(LocalDate(2026, 10, 5), monday))
        assertEquals("21 Sep \u2013 27 Sep", weekLabel(LocalDate(2026, 9, 21), monday))
        assertEquals("29 Dec \u2013 4 Jan", weekLabel(LocalDate(2025, 12, 29), monday))
    }

    @Test fun theComparisonSaysMoreLessOrSame() {
        assertEquals("1 h 20 min more than the week before", comparedToBefore(3 * 3600, 3600 + 40 * 60))
        assertEquals("30 min less than last week", comparedToBefore(3600, 5400, "last week"))
        assertEquals("The same as the week before", comparedToBefore(3600, 3600))
        assertNull(comparedToBefore(0, 0))
        assertNull(comparedToBefore(3600, 0), "nothing the week before: nothing to compare")
    }

    @Test fun anHourRangeWrapsAtMidnight() {
        assertEquals("9:00 \u2013 10:00", hourRange(9))
        assertEquals("23:00 \u2013 0:00", hourRange(23))
    }

    @Test fun starredWaypointsOfTheWeekAreListedAndOnlyNotesCount() {
        val events = listOf(
            TimelineEvent("1", "The big idea", "00:05:00", EventType.NOTE, highlighted = true),
            TimelineEvent("2", "Plain note", "00:06:00", EventType.NOTE),
            TimelineEvent("3", "Session Ended", "00:08:00", EventType.END, highlighted = true)
        )
        val r = weeklyReview(listOf(session("a", 12, events = events), session("b", 13, events = events, deleted = true)), emptyList(), monday, zone)
        assertEquals(listOf("The big idea"), r.starred.map { it.text })
        assertEquals("a", r.starred.single().sessionId)
    }
}

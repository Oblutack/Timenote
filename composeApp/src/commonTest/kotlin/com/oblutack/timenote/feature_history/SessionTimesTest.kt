package com.oblutack.timenote.feature_history

import com.oblutack.timenote.data.database.FieldNames
import com.oblutack.timenote.data.database.SyncKind
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.retimeSession
import com.oblutack.timenote.feature_history.domain.sessionStartMillis
import com.oblutack.timenote.feature_history.domain.shiftMillis
import com.oblutack.timenote.feature_history.domain.splitOffsetFor
import com.oblutack.timenote.feature_history.domain.splitSession
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.TimelineEvent
import com.oblutack.timenote.sync.Clock
import com.oblutack.timenote.sync.Replica
import com.oblutack.timenote.testutil.FakeDefaultTagsState
import com.oblutack.timenote.testutil.FakeDeviceId
import com.oblutack.timenote.testutil.FakeRemoteStore
import com.oblutack.timenote.testutil.FakeTimenoteDao
import com.oblutack.timenote.testutil.runAppTest
import com.oblutack.timenote.testutil.testNote
import kotlinx.coroutines.test.TestScope
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionTimesTest {
    private val start = 1_800_000_000_000L
    private fun ev(id: String, text: String, type: EventType, at: String, audio: String? = null) = TimelineEvent(id, text, at, type, audioPath = audio)

    /** One hour: a note at 10 min, a 5 minute break from 20 min, a note at 30 min, ended at 60 min. Newest entry first. */
    private fun hour(): Timenote = testNote("s", createdAt = start + 3_600_000L, activeSeconds = 3300, pauseSeconds = 300).copy(
        title = "Deep work",
        duration = "01:00:00",
        voiceNotes = listOf("a.m4a", "b.m4a"),
        timelineEvents = listOf(
            ev("end", "Session Ended: Deep work", EventType.END, "01:00:00"),
            ev("n2", "Second idea", EventType.NOTE, "00:30:00", audio = "b.m4a"),
            ev("res", "Resumed (Break was 00:05:00)", EventType.RESUME, "00:25:00"),
            ev("pau", "Paused", EventType.PAUSE, "00:20:00"),
            ev("n1", "First idea", EventType.NOTE, "00:10:00", audio = "a.m4a"),
            ev("sta", "Session Started", EventType.START, "00:00:00")
        )
    )

    private fun Timenote.at(id: String) = timelineEvents.first { it.id == id }.timestamp

    @Test fun movingTheWholeSessionMovesItsNotesAlong() {
        val moved = retimeSession(hour(), start + 7_200_000L, start + 10_800_000L)!!
        assertEquals(start + 10_800_000L, moved.createdAt)
        assertEquals("00:10:00", moved.at("n1"))
        assertEquals("00:30:00", moved.at("n2"))
        assertEquals(3300, moved.activeSeconds)
        assertEquals(300, moved.pauseSeconds)
    }

    @Test fun trimmingTheEndHoldsLaterNotesAtTheNewEnd() {
        val trimmed = retimeSession(hour(), start, start + 1_650_000L)!!   // ended 27:30 in, between the break and the second note
        assertEquals("00:27:30", trimmed.at("end"))
        assertEquals("00:27:30", trimmed.at("n2"), "a note after the new end is held at it")
        assertEquals("00:10:00", trimmed.at("n1"))
        assertEquals(300, trimmed.pauseSeconds)
        assertEquals(1650 - 300, trimmed.activeSeconds)
        assertEquals(start + 1_650_000L, trimmed.createdAt)
        assertEquals("01:00:00".let { "00:27:30" }, trimmed.duration)
    }

    @Test fun endingInsideABreakShortensTheBreakAndItsText() {
        val trimmed = retimeSession(hour(), start, start + 1_300_000L)!!   // 21:40: the break had run 100 s
        assertEquals(100, trimmed.pauseSeconds)
        assertEquals(1200, trimmed.activeSeconds)
        assertEquals("Resumed (Break was 00:01:40)", trimmed.timelineEvents.first { it.id == "res" }.title)
    }

    @Test fun startingEarlierAddsWorkAndKeepsNotesAtTheSameTimeOfDay() {
        val earlier = retimeSession(hour(), start - 600_000L, start + 3_600_000L)!!
        assertEquals("00:20:00", earlier.at("n1"), "10 minutes later than the new start, as before in the day")
        assertEquals("00:40:00", earlier.at("n2"))
        assertEquals(3300 + 600, earlier.activeSeconds)
        assertEquals(300, earlier.pauseSeconds)
        assertEquals(start - 600_000L, sessionStartMillis(earlier))
    }

    @Test fun startingLaterCutsOffTheBeginning() {
        val later = retimeSession(hour(), start + 900_000L, start + 3_600_000L)!!   // starts 15 min in: the first note is held at the start
        assertEquals("00:00:00", later.at("n1"))
        assertEquals("00:15:00", later.at("n2"))
        assertEquals(2700, later.activeSeconds + later.pauseSeconds)
        assertEquals(300, later.pauseSeconds)
    }

    @Test fun theTimelineStaysNewestFirstWithTheLastItemFlagged() {
        val t = retimeSession(hour(), start, start + 1_650_000L)!!.timelineEvents
        assertEquals("end", t.first().id)
        assertEquals("sta", t.last().id)
        assertTrue(t.last().isLastItem)
        assertEquals(1, t.count { it.isLastItem })
    }

    @Test fun impossibleTimesAreRefused() {
        assertNull(retimeSession(hour(), start, start))
        assertNull(retimeSession(hour(), start + 1000, start))
        assertNull(retimeSession(hour(), start, start + 25 * 3_600_000L), "longer than 24 hours")
    }

    @Test fun splittingGivesTwoSessionsThatAddUpToTheOriginal() {
        var n = 0
        val r = splitSession(hour(), 1800, "s2") { "new${n++}" }!!
        val (a, b) = r.first to r.second
        assertEquals("s", a.id)
        assertEquals("s2", b.id)
        assertEquals("Deep work (part 2)", b.title)
        assertEquals(1500, a.activeSeconds)
        assertEquals(300, a.pauseSeconds)
        assertEquals(1800, b.activeSeconds)
        assertEquals(0, b.pauseSeconds)
        assertEquals(3300, a.activeSeconds + b.activeSeconds)
        assertEquals(300, a.pauseSeconds + b.pauseSeconds)
        assertEquals(start + 1_800_000L, a.createdAt, "the first part ends at the cut")
        assertEquals(start + 3_600_000L, b.createdAt, "the second part ends when the original ended")
        assertEquals(listOf("First idea"), a.timelineEvents.filter { it.type == EventType.NOTE }.map { it.title })
        assertEquals(listOf("Second idea"), b.timelineEvents.filter { it.type == EventType.NOTE }.map { it.title })
        assertEquals("00:00:00", b.at("n2"), "the note the cut was made at starts the second part")
        assertEquals(setOf(EventType.START, EventType.END), a.timelineEvents.map { it.type }.toSet() - EventType.NOTE - EventType.PAUSE - EventType.RESUME)
    }

    @Test fun everyEntryGoesToExactlyOnePartAndVoiceMemosFollowTheirNote() {
        var n = 0
        val r = splitSession(hour(), 1800, "s2") { "new${n++}" }!!
        val ids = (r.first.timelineEvents + r.second.timelineEvents).map { it.id }
        assertEquals(ids.size, ids.toSet().size, "no entry id is used twice")
        assertEquals(listOf("a.m4a"), r.first.voiceNotes)
        assertEquals(listOf("b.m4a"), r.second.voiceNotes)
    }

    @Test fun theSecondPartKeepsTheFolderAndTagsButNotTheReview() {
        var ids = 0
        val note = hour().copy(folderId = "f", rating = 4, reflection = "good", intention = "write", energy = 3, isPinned = true)
        val r = splitSession(note, 1800, "s2") { "x" + (++ids) }!!
        assertEquals("f", r.second.folderId)
        assertEquals(4, r.first.rating)
        assertNull(r.second.rating)
        assertNull(r.second.reflection)
        assertNull(r.second.energy)
        assertEquals(false, r.second.isPinned)
    }

    @Test fun aCutInsideABreakMovesToTheEndOfTheBreakAndABadCutIsRefused() {
        assertEquals(1500, splitOffsetFor(hour(), 1300))
        assertEquals(1800, splitOffsetFor(hour(), 1800))
        assertNull(splitOffsetFor(hour(), 0))
        assertNull(splitOffsetFor(hour(), 3600))
        assertNull(splitSession(hour(), 3600, "s2") { "x" })
    }

    @Test fun datesShiftByWholeDaysKeepingTheClock() {
        val day = 24 * 3_600_000L
        assertEquals(start + day, shiftMillis(start, TimeZone.UTC, days = 1))
        assertEquals(start - day, shiftMillis(start, TimeZone.UTC, days = -1))
        assertEquals(start + 5 * 60_000L, shiftMillis(start, TimeZone.UTC, minutes = 5))
    }

    // --- saving, and what the other phone sees ---

    private var clock = 10_000L
    private fun TestScope.repo(dao: FakeTimenoteDao) =
        SessionRepository(dao, backgroundScope, FakeDefaultTagsState(seeded = true), FakeDeviceId("dev-1"), now = { clock })

    @Test fun savingNewTimesStampsOnlyTheTimingAndKeepsEverythingElse() = runAppTest {
        val dao = FakeTimenoteDao()
        val repo = repo(dao)
        repo.saveTimenote(hour())
        clock = 20_000L
        repo.retimeTimenote("s", start, start + 1_650_000L)
        val saved = repo.getTimenoteById("s")!!
        assertEquals(start + 1_650_000L, saved.createdAt)
        assertEquals(1350, saved.activeSeconds)
        assertEquals("Deep work", saved.title)
        val timing = dao.getFieldVersions(SyncKind.NOTE, "s").first { it.field == FieldNames.TIMING }
        assertEquals(20_000L, timing.updatedAt)
        assertEquals(10_000L, dao.getFieldVersions(SyncKind.NOTE, "s").first { it.field == FieldNames.TITLE }.updatedAt)
    }

    @Test fun refusedTimesChangeNothing() = runAppTest {
        val dao = FakeTimenoteDao()
        val repo = repo(dao)
        repo.saveTimenote(hour())
        repo.retimeTimenote("s", start, start - 1)
        assertEquals(start + 3_600_000L, repo.getTimenoteById("s")!!.createdAt)
        assertTrue(dao.getFieldVersions(SyncKind.NOTE, "s").none { it.field == FieldNames.TIMING })
    }

    @Test fun splittingSavesTheCutSessionAndANewOne() = runAppTest {
        val dao = FakeTimenoteDao()
        val repo = repo(dao)
        repo.saveTimenote(hour().copy(folderId = "f"))
        clock = 20_000L
        repo.splitTimenote("s", 1800)
        val all = repo.timenotes.value
        assertEquals(2, all.size)
        val second = all.first { it.id != "s" }
        assertEquals("Deep work (part 2)", second.title)
        assertEquals("f", second.folderId)
        assertEquals(1500, repo.getTimenoteById("s")!!.activeSeconds)
        assertEquals(20_000L, dao.getFieldVersions(SyncKind.NOTE, "s").first { it.field == FieldNames.TIMING }.updatedAt)
        assertEquals(20_000L, dao.getFieldVersions(SyncKind.NOTE, second.id).first { it.field == FieldNames.TITLE }.updatedAt)
        assertEquals(listOf("a.m4a"), repo.getTimenoteById("s")!!.voiceNotes)
        assertEquals(false, dao.getFieldVersions(SyncKind.NOTE, "s").first { it.field == FieldNames.voice("b.m4a") }.present, "the memo that moved is removed from the first part")
    }

    @Test fun anotherPhoneReceivesTheCorrectedTimesAndKeepsAnEditFromThere() = runAppTest {
        val cloud = FakeRemoteStore(); val c = Clock()
        val a = Replica("a", backgroundScope, cloud, c); val b = Replica("b", backgroundScope, cloud, c)
        a.repo.saveTimenote(hour())
        a.sync(); b.sync()
        assertEquals(start + 3_600_000L, b.repo.getTimenoteById("s")!!.createdAt)

        c.tick(); a.repo.retimeTimenote("s", start, start + 1_650_000L); a.sync()
        c.tick(); b.sync()
        val onB = b.repo.getTimenoteById("s")!!
        assertEquals(start + 1_650_000L, onB.createdAt)
        assertEquals(1350, onB.activeSeconds)
        assertEquals(300, onB.pauseSeconds)

        // a later correction on the other phone wins over the earlier one
        c.tick(); b.repo.retimeTimenote("s", start, start + 1_200_000L); b.sync()
        c.tick(); a.sync()
        assertEquals(start + 1_200_000L, a.repo.getTimenoteById("s")!!.createdAt)
        assertEquals(a.repo.getTimenoteById("s")!!.timelineEvents, b.repo.getTimenoteById("s")!!.timelineEvents)
        assertNotEquals(0, a.repo.getTimenoteById("s")!!.activeSeconds)
    }

    @Test fun aSplitReachesTheOtherPhoneAsTwoSessions() = runAppTest {
        val cloud = FakeRemoteStore(); val c = Clock()
        val a = Replica("a", backgroundScope, cloud, c); val b = Replica("b", backgroundScope, cloud, c)
        a.repo.saveTimenote(hour())
        a.sync(); b.sync()
        c.tick(); a.repo.splitTimenote("s", 1800); a.sync()
        c.tick(); b.sync()
        assertEquals(2, b.repo.timenotes.value.size)
        assertEquals(1500, b.repo.getTimenoteById("s")!!.activeSeconds)
        assertEquals(a.repo.timenotes.value.map { it.id }.sorted(), b.repo.timenotes.value.map { it.id }.sorted())
    }
}

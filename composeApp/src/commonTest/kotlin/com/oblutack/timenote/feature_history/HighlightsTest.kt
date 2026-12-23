package com.oblutack.timenote.feature_history

import com.oblutack.timenote.core.SessionHeader
import com.oblutack.timenote.data.database.FieldNames
import com.oblutack.timenote.data.database.SyncKind
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.testutil.FakeDefaultTagsState
import com.oblutack.timenote.testutil.FakeDeviceId
import com.oblutack.timenote.testutil.FakeTimenoteDao
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.TimelineEvent
import com.oblutack.timenote.testutil.runAppTest
import com.oblutack.timenote.testutil.testNote
import kotlinx.coroutines.test.TestScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HighlightsTest {
    private var clock = 10_000L
    private val header = SessionHeader("Wed 25 Nov", "6:40 – 7:28 PM")

    private fun TestScope.repo(dao: FakeTimenoteDao) =
        SessionRepository(dao, backgroundScope, FakeDefaultTagsState(seeded = true), FakeDeviceId("dev-1"), now = { clock })

    private fun FakeTimenoteDao.version(id: String, field: String) =
        fieldVersions.singleOrNull { it.entityKind == SyncKind.NOTE && it.entityId == id && it.field == field }

    // --- highlights (starred waypoints) ---

    private fun withNotes() = testNote("a").copy(
        timelineEvents = listOf(
            TimelineEvent("s", "Session Started", "00:00:00", EventType.START),
            TimelineEvent("n1", "The key idea", "00:05:00", EventType.NOTE),
            TimelineEvent("n2", "Small thing", "00:07:00", EventType.NOTE)
        )
    )

    @Test fun aWaypointCanBeStarredAndUnstarredEvenAfterTheSessionEnded() = runAppTest {
        val dao = FakeTimenoteDao()
        val repo = repo(dao)
        repo.saveTimenote(withNotes())
        clock = 20_000L
        repo.setWaypointHighlighted("a", "n1", true)
        val after = repo.getTimenoteById("a")!!
        assertEquals(listOf("n1"), after.timelineEvents.filter { it.highlighted }.map { it.id })
        assertEquals("The key idea", after.timelineEvents[1].title, "the rest of the waypoint is untouched")
        assertEquals(20_000L, dao.version("a", FieldNames.highlight("n1"))!!.updatedAt)
        assertTrue(dao.version("a", FieldNames.highlight("n1"))!!.present)

        clock = 30_000L
        repo.setWaypointHighlighted("a", "n1", false)
        assertFalse(repo.getTimenoteById("a")!!.timelineEvents[1].highlighted)
        assertFalse(dao.version("a", FieldNames.highlight("n1"))!!.present, "an un-star travels as a removal")
    }

    @Test fun starringTheSameWaypointAgainOrAnUnknownOneChangesNothing() = runAppTest {
        val dao = FakeTimenoteDao()
        val repo = repo(dao)
        repo.saveTimenote(withNotes())
        clock = 20_000L
        repo.setWaypointHighlighted("a", "n1", true)
        clock = 30_000L
        repo.setWaypointHighlighted("a", "n1", true)
        repo.setWaypointHighlighted("a", "nope", true)
        repo.setWaypointHighlighted("missing", "n1", true)
        assertEquals(20_000L, dao.version("a", FieldNames.highlight("n1"))!!.updatedAt)
        assertNull(dao.version("a", FieldNames.highlight("nope")))
    }

    @Test fun aSavedSessionStampsItsStarredWaypoints() = runAppTest {
        val dao = FakeTimenoteDao()
        val repo = repo(dao)
        val note = withNotes()
        repo.saveTimenote(note.copy(timelineEvents = note.timelineEvents.map { if (it.id == "n2") it.copy(highlighted = true) else it }))
        assertEquals(10_000L, dao.version("a", FieldNames.highlight("n2"))!!.updatedAt)
        assertNull(dao.version("a", FieldNames.highlight("n1")))
    }
}

package com.oblutack.timenote.feature_history

import com.oblutack.timenote.core.SessionHeader
import com.oblutack.timenote.data.database.FieldNames
import com.oblutack.timenote.data.database.SyncKind
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.feature_history.domain.IntentionOutcome
import com.oblutack.timenote.feature_history.domain.energyWord
import com.oblutack.timenote.feature_history.domain.orNullIfBlank
import com.oblutack.timenote.feature_history.domain.ratingStars
import com.oblutack.timenote.feature_history.domain.reviewLines
import com.oblutack.timenote.feature_history.domain.sessionAsMarkdown
import com.oblutack.timenote.feature_history.domain.sessionAsText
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

class SessionReviewTest {
    private var clock = 10_000L
    private val header = SessionHeader("Wed 25 Nov", "6:40 – 7:28 PM")

    private fun TestScope.repo(dao: FakeTimenoteDao) =
        SessionRepository(dao, backgroundScope, FakeDefaultTagsState(seeded = true), FakeDeviceId("dev-1"), now = { clock })

    private fun FakeTimenoteDao.version(id: String, field: String) =
        fieldVersions.singleOrNull { it.entityKind == SyncKind.NOTE && it.entityId == id && it.field == field }

    @Test fun starsShowTheRatingOutOfFive() {
        assertEquals("\u2605\u2605\u2605\u2606\u2606", ratingStars(3))
        assertEquals("\u2606\u2606\u2606\u2606\u2606", ratingStars(-2))
        assertEquals("\u2605\u2605\u2605\u2605\u2605", ratingStars(9))
    }

    @Test fun blankTextBecomesNothing() {
        assertNull("   ".orNullIfBlank())
        assertNull((null as String?).orNullIfBlank())
        assertEquals("x", "  x ".orNullIfBlank())
    }

    @Test fun theReviewReadsAsLinesForAnExport() {
        val note = testNote("a").copy(intention = "Finish ch 3", intentionOutcome = IntentionOutcome.PARTLY, rating = 4, reflection = "Slow start")
        assertEquals(listOf("Intention: Finish ch 3 \u2014 Partly", "Rating: \u2605\u2605\u2605\u2605\u2606", "Reflection: Slow start"), reviewLines(note))
        assertTrue(reviewLines(testNote("b")).isEmpty())
        assertEquals(listOf("Intention: Only this"), reviewLines(testNote("c").copy(intention = "Only this")))
    }

    @Test fun exportsCarryTheReview() {
        val note = testNote("a", title = "T").copy(intention = "Finish ch 3", intentionOutcome = IntentionOutcome.YES, rating = 5, reflection = "Good")
        val text = sessionAsText(note, null, header)
        assertTrue("Intention: Finish ch 3 \u2014 Yes" in text, text)
        assertTrue("Reflection: Good" in text, text)
        val md = sessionAsMarkdown(note, null, header)
        assertTrue("- **Intention:** Finish ch 3 \u2014 Yes" in md, md)
        assertTrue("- **Rating:** \u2605\u2605\u2605\u2605\u2605" in md, md)
        assertTrue("Intention" !in sessionAsText(testNote("b"), null, header), "nothing is added for a session without a review")
    }

    @Test fun savingAReviewStoresItAndStampsOnlyWhatChanged() = runAppTest {
        val dao = FakeTimenoteDao()
        val repo = repo(dao)
        repo.saveTimenote(testNote("a"))
        clock = 20_000L
        repo.updateTimenoteReview("a", "  Write ch 3 ", IntentionOutcome.YES, 4, "")
        val saved = repo.getTimenoteById("a")!!
        assertEquals("Write ch 3", saved.intention)
        assertEquals(IntentionOutcome.YES, saved.intentionOutcome)
        assertEquals(4, saved.rating)
        assertNull(saved.reflection, "a blank reflection is stored as nothing")
        assertEquals(20_000L, dao.version("a", FieldNames.INTENTION)!!.updatedAt)
        assertEquals(20_000L, dao.version("a", FieldNames.RATING)!!.updatedAt)
        assertEquals(10_000L, dao.version("a", FieldNames.REFLECTION)!!.updatedAt, "the reflection did not change")

        clock = 30_000L
        repo.updateTimenoteReview("a", "Write ch 3", IntentionOutcome.YES, 4, "Went well")
        assertEquals(20_000L, dao.version("a", FieldNames.RATING)!!.updatedAt, "the rating did not change this time")
        assertEquals(30_000L, dao.version("a", FieldNames.REFLECTION)!!.updatedAt)
    }

    @Test fun anOutcomeNeedsAnIntentionAndARatingNeedsToBeInRange() = runAppTest {
        val repo = repo(FakeTimenoteDao())
        repo.saveTimenote(testNote("a"))
        repo.updateTimenoteReview("a", null, IntentionOutcome.NO, 9, null)
        val saved = repo.getTimenoteById("a")!!
        assertNull(saved.intentionOutcome)
        assertNull(saved.rating)
        repo.updateTimenoteReview("a", "x", null, 0, null)
        assertNull(repo.getTimenoteById("a")!!.rating)
    }

    @Test fun aReviewCanBeCleared() = runAppTest {
        val repo = repo(FakeTimenoteDao())
        repo.saveTimenote(testNote("a").copy(intention = "x", intentionOutcome = IntentionOutcome.NO, rating = 2, reflection = "r"))
        repo.updateTimenoteReview("a", "", null, null, " ")
        val saved = repo.getTimenoteById("a")!!
        assertTrue(saved.intention == null && saved.intentionOutcome == null && saved.rating == null && saved.reflection == null)
    }

    // --- energy ---

    @Test fun energyHasAWordAndShowsInTheReviewLines() {
        assertEquals(listOf("Drained", "Low", "Okay", "Good", "Great"), (1..5).map { energyWord(it) })
        assertEquals("Great", energyWord(9), "out of range is held to the ends")
        assertEquals(listOf("Energy: Good (4 of 5)"), reviewLines(testNote("a").copy(energy = 4)))
    }

    @Test fun energyIsSetClearedAndStampedOnlyWhenItChanges() = runAppTest {
        val dao = FakeTimenoteDao()
        val repo = repo(dao)
        repo.saveTimenote(testNote("a"))
        clock = 20_000L
        repo.updateTimenoteEnergy("a", 4)
        assertEquals(4, repo.getTimenoteById("a")!!.energy)
        assertEquals(20_000L, dao.version("a", FieldNames.ENERGY)!!.updatedAt)

        clock = 30_000L
        repo.updateTimenoteEnergy("a", 4)
        assertEquals(20_000L, dao.version("a", FieldNames.ENERGY)!!.updatedAt, "the same level again changes nothing")

        repo.updateTimenoteEnergy("a", 9)
        assertNull(repo.getTimenoteById("a")!!.energy, "a level out of range clears it")
        assertEquals(30_000L, dao.version("a", FieldNames.ENERGY)!!.updatedAt)
    }

    @Test fun aSavedSessionStampsItsEnergyLikeEveryOtherField() = runAppTest {
        val dao = FakeTimenoteDao()
        val repo = repo(dao)
        repo.saveTimenote(testNote("a").copy(energy = 3))
        assertEquals(3, repo.getTimenoteById("a")!!.energy)
        assertEquals(10_000L, dao.version("a", FieldNames.ENERGY)!!.updatedAt)
    }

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

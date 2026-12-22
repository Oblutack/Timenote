package com.oblutack.timenote.feature_history

import com.oblutack.timenote.core.ReminderDue
import com.oblutack.timenote.core.ReminderKind
import com.oblutack.timenote.core.ReminderSettings
import com.oblutack.timenote.core.nextReminder
import com.oblutack.timenote.data.database.DayPageDao
import com.oblutack.timenote.data.database.DayPageEntity
import com.oblutack.timenote.data.repository.DayPageRepository
import com.oblutack.timenote.feature_history.domain.MAX_DAY_NOTE
import com.oblutack.timenote.feature_history.domain.MAX_PLAN_TITLE
import com.oblutack.timenote.feature_history.domain.cleanPlanTitle
import com.oblutack.timenote.feature_history.domain.daySummary
import com.oblutack.timenote.feature_history.domain.openItems
import com.oblutack.timenote.feature_history.domain.shutdownReminderText
import com.oblutack.timenote.testutil.testNote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DayPageTest {
    private val zone = TimeZone.UTC
    private fun at(day: Int, hour: Int, minute: Int = 0) =
        LocalDateTime(2026, 12, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private class FakeDayPageDao : DayPageDao {
        val rows = MutableStateFlow<Map<Int, DayPageEntity>>(emptyMap())
        override fun observe(day: Int) = rows.map { it[day] }
        override suspend fun get(day: Int) = rows.value[day]
        override suspend fun getAll() = rows.value.values.toList()
        override suspend fun upsert(page: DayPageEntity) { rows.value = rows.value + (page.day to page) }
    }

    @Test fun aDayHoldsTheSessionsThatEndedOnItInOrder() {
        val notes = listOf(
            testNote("late", createdAt = at(22, 20)).copy(activeSeconds = 600, pauseSeconds = 60),
            testNote("early", createdAt = at(22, 9)).copy(activeSeconds = 1200),
            testNote("yesterday", createdAt = at(21, 23, 59)).copy(activeSeconds = 5000),
            testNote("gone", createdAt = at(22, 10)).copy(activeSeconds = 99, isDeleted = true)
        )
        val s = daySummary(notes, LocalDate(2026, 12, 22), zone)
        assertEquals(listOf("early", "late"), s.sessions.map { it.id })
        assertEquals(1800, s.workSeconds)
        assertEquals(60, s.breakSeconds)
    }

    @Test fun anEmptyDayHasNothing() {
        val s = daySummary(emptyList(), LocalDate(2026, 12, 22), zone)
        assertTrue(s.sessions.isEmpty())
        assertEquals(0, s.workSeconds)
    }

    @Test fun openItemsAreTheUncheckedLinesWithTheirSession() {
        val notes = listOf(
            testNote("a", title = "Thesis").copy(description = "- [x] intro\n- [ ] chapter 3\nplain text\n- [ ] references"),
            testNote("b", title = "").copy(description = "- [ ] call Sam"),
            testNote("c", title = "Done").copy(description = "- [x] all")
        )
        val items = openItems(notes)
        assertEquals(listOf("chapter 3", "references", "call Sam"), items.map { it.text })
        assertEquals(listOf("Thesis", "Thesis", "Untitled session"), items.map { it.sessionTitle })
        assertEquals("b", items.last().sessionId)
    }

    @Test fun aPlanTitleIsTrimmedAndCut() {
        assertEquals("Chapter 3", cleanPlanTitle("  Chapter 3 "))
        assertNull(cleanPlanTitle("   "))
        assertEquals(MAX_PLAN_TITLE, cleanPlanTitle("x".repeat(MAX_PLAN_TITLE + 30))?.length)
    }

    @Test fun theShutdownTextCountsWhatIsOpenAndStaysQuietWithoutWork() {
        assertNull(shutdownReminderText(3, 0))
        assertEquals("Time to wrap up the day. Nothing is left open. Plan tomorrow's first session.", shutdownReminderText(0, 600))
        assertEquals("Time to wrap up the day. 1 item is still open. Plan tomorrow's first session.", shutdownReminderText(1, 600))
        assertEquals("Time to wrap up the day. 4 items are still open. Plan tomorrow's first session.", shutdownReminderText(4, 600))
    }

    @Test fun theShutdownReminderComesEveryEvening() {
        val s = ReminderSettings(shutdownOn = true, shutdownMinute = 21 * 60)
        val now = at(22, 15)
        assertEquals(ReminderDue(ReminderKind.SHUTDOWN, at(22, 21)), nextReminder(s, now, zone))
        assertEquals(ReminderDue(ReminderKind.SHUTDOWN, at(23, 21)), nextReminder(s, at(22, 22), zone))
        assertNull(nextReminder(ReminderSettings(), now, zone), "off until switched on")
        assertTrue(s.anyOn)
    }

    @Test fun quietHoursSkipTheShutdownReminder() {
        val s = ReminderSettings(shutdownOn = true, shutdownMinute = 22 * 60 + 30, quietOn = true, quietStartMinute = 22 * 60, quietEndMinute = 8 * 60)
        assertNull(nextReminder(s, at(22, 12), zone))
    }

    @Test fun theNoteThePlanAndTheShutdownMarkAreKeptApart() = runTest {
        val repo = DayPageRepository(FakeDayPageDao())
        assertEquals("", repo.page(10).first().note)
        repo.saveNote(10, "good day")
        repo.savePlan(11, "  Chapter 3 ", "thesis")
        repo.markShutdown(10, 123L)
        assertEquals("good day", repo.page(10).first().note)
        assertEquals(123L, repo.page(10).first().shutdownAt)
        assertNull(repo.page(10).first().planTitle)
        assertEquals("Chapter 3", repo.page(11).first().planTitle)
        assertEquals("thesis", repo.page(11).first().planFolderId)
        assertEquals("", repo.page(11).first().note)
        repo.saveNote(10, "better day")
        assertEquals(123L, repo.page(10).first().shutdownAt, "writing the note keeps the mark")
        repo.markShutdown(10, null)
        assertNull(repo.page(10).first().shutdownAt)
    }

    @Test fun aBlankPlanRemovesItAndTheNoteIsCapped() = runTest {
        val repo = DayPageRepository(FakeDayPageDao())
        repo.savePlan(5, "Read", "f")
        repo.savePlan(5, "  ", "f")
        assertNull(repo.page(5).first().planTitle)
        assertNull(repo.page(5).first().planFolderId)
        repo.savePlan(5, "Write", null)
        repo.clearPlan(5)
        assertNull(repo.page(5).first().planTitle)
        repo.saveNote(5, "x".repeat(MAX_DAY_NOTE + 100))
        assertEquals(MAX_DAY_NOTE, repo.page(5).first().note.length)
    }
}

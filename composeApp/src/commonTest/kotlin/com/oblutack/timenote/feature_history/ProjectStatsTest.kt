package com.oblutack.timenote.feature_history

import com.oblutack.timenote.data.database.FieldNames
import com.oblutack.timenote.data.database.SyncKind
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.feature_history.domain.dayNumberLabel
import com.oblutack.timenote.feature_history.domain.deadlineText
import com.oblutack.timenote.feature_history.domain.forPicking
import com.oblutack.timenote.feature_history.domain.lastActivityText
import com.oblutack.timenote.feature_history.domain.projectStats
import com.oblutack.timenote.testutil.FakeDefaultTagsState
import com.oblutack.timenote.testutil.FakeDeviceId
import com.oblutack.timenote.testutil.FakeTimenoteDao
import com.oblutack.timenote.testutil.runAppTest
import com.oblutack.timenote.testutil.testFolder
import com.oblutack.timenote.testutil.testNote
import kotlinx.coroutines.test.TestScope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectStatsTest {
    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 10, 14) // a Wednesday; its week starts on 12 Oct

    private fun at(year: Int, month: Int, day: Int) = LocalDateTime(year, month, day, 10, 0).toInstant(zone).toEpochMilliseconds()
    private fun session(id: String, month: Int, day: Int, minutes: Int, folder: String? = "f", deleted: Boolean = false) =
        testNote(id, createdAt = at(2026, month, day), activeSeconds = minutes * 60).copy(folderId = folder, isDeleted = deleted)

    @Test fun aProjectCountsItsOwnSessionsAndNotDeletedOnes() {
        val s = projectStats(
            testFolder("f"),
            listOf(session("a", 10, 13, 60), session("b", 10, 5, 30), session("c", 10, 13, 99, folder = "other"), session("d", 10, 13, 99, deleted = true)),
            today, zone
        )
        assertEquals(2, s.sessionCount)
        assertEquals(90 * 60, s.totalSeconds)
        assertEquals(60 * 60, s.weekSeconds, "only the session of this week (from Monday 12 Oct)")
        assertEquals(at(2026, 10, 13), s.lastActivity)
    }

    @Test fun theWeeklyBarsEndWithTheCurrentWeekAndLeaveOutOlderOnes() {
        val s = projectStats(
            testFolder("f"),
            listOf(session("a", 10, 13, 10), session("b", 10, 6, 20), session("c", 8, 3, 40) /* far in the past */),
            today, zone
        )
        assertEquals(8, s.perWeek.size)
        assertEquals(10 * 60, s.perWeek.last())
        assertEquals(20 * 60, s.perWeek[6])
        assertEquals(30 * 60, s.perWeek.sum(), "a session older than eight weeks is not in the chart")
        assertEquals(70 * 60, s.totalSeconds, "but it is in the total")
    }

    @Test fun theBudgetIsAFractionOfTheHoursAndCanPassOne() {
        val folder = testFolder("f").copy(budgetHours = 2)
        assertEquals(0.5, projectStats(folder, listOf(session("a", 10, 13, 60)), today, zone).budgetFraction!!, 1e-9)
        assertTrue(projectStats(folder, listOf(session("a", 10, 13, 150)), today, zone).budgetFraction!! > 1.0)
        assertNull(projectStats(testFolder("f"), listOf(session("a", 10, 13, 60)), today, zone).budgetFraction, "no budget set")
        assertNull(projectStats(folder.copy(budgetHours = 0), emptyList(), today, zone).budgetFraction, "a budget of zero means none")
    }

    @Test fun theDeadlineCountsDaysAndGoesNegativeOnceItPassed() {
        val day = today.toEpochDays().toInt()
        assertEquals(5, projectStats(testFolder("f").copy(deadlineDay = day + 5), emptyList(), today, zone).daysLeft)
        assertEquals(-2, projectStats(testFolder("f").copy(deadlineDay = day - 2), emptyList(), today, zone).daysLeft)
        assertNull(projectStats(testFolder("f"), emptyList(), today, zone).daysLeft)
    }

    @Test fun textsReadNaturally() {
        assertEquals("due today", deadlineText(0))
        assertEquals("due tomorrow", deadlineText(1))
        assertEquals("due in 5 days", deadlineText(5))
        assertEquals("1 day overdue", deadlineText(-1))
        assertEquals("3 days overdue", deadlineText(-3))
        assertEquals("Wed 14 Oct", dayNumberLabel(today.toEpochDays().toInt()))
        assertEquals("today", lastActivityText(at(2026, 10, 14), today, zone))
        assertEquals("yesterday", lastActivityText(at(2026, 10, 13), today, zone))
        assertEquals("9 days ago", lastActivityText(at(2026, 10, 5), today, zone))
    }

    @Test fun archivedFoldersAreLeftOutOfPickersExceptTheChosenOne() {
        val folders = listOf(testFolder("a"), testFolder("b").copy(isArchived = true), testFolder("c").copy(isArchived = true))
        assertEquals(listOf("a"), folders.forPicking().map { it.id })
        assertEquals(listOf("a", "b"), folders.forPicking(keep = "b").map { it.id })
    }

    // --- saving ---

    private var clock = 10_000L
    private fun TestScope.repo(dao: FakeTimenoteDao) =
        SessionRepository(dao, backgroundScope, FakeDefaultTagsState(seeded = true), FakeDeviceId("dev-1"), now = { clock })

    @Test fun projectSettingsAreSavedAndOnlyWhatChangedIsStamped() = runAppTest {
        val dao = FakeTimenoteDao()
        val repo = repo(dao)
        repo.saveFolder(testFolder("f"))
        clock = 20_000L
        repo.saveFolder(repo.getFolderById("f")!!.copy(budgetHours = 120, deadlineDay = 20_000))
        val saved = repo.getFolderById("f")!!
        assertEquals(120, saved.budgetHours)
        assertEquals(20_000, saved.deadlineDay)
        assertFalse(saved.isArchived)
        suspend fun stamp(field: String) = dao.getFieldVersions(SyncKind.FOLDER, "f").first { it.field == field }.updatedAt
        assertEquals(20_000L, stamp(FieldNames.BUDGET_HOURS))
        assertEquals(20_000L, stamp(FieldNames.DEADLINE))
        assertEquals(10_000L, stamp(FieldNames.NAME), "the name was not touched")
        assertEquals(10_000L, stamp(FieldNames.ARCHIVED))

        clock = 30_000L
        repo.saveFolder(repo.getFolderById("f")!!.copy(isArchived = true))
        assertTrue(repo.getFolderById("f")!!.isArchived)
        assertEquals(30_000L, stamp(FieldNames.ARCHIVED))
        assertEquals(20_000L, stamp(FieldNames.BUDGET_HOURS))
        assertNotNull(repo.getFolderById("f")!!.budgetHours, "archiving keeps the rest of the settings")
    }
}

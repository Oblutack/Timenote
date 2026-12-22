package com.oblutack.timenote.core

import com.oblutack.timenote.testutil.testFolder
import com.oblutack.timenote.testutil.testNote
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProjectWidgetTest {
    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 12, 22)
    private val noon = today.toEpochDays() * 86_400_000L + 43_200_000L

    @Test fun routeRoundTrips() {
        assertEquals("f-1", startedFolderId(startFolderRoute("f-1")))
        assertNull(startedFolderId("day"))
        assertNull(startedFolderId(startTemplateRoute("t")))
        assertNull(startedFolderId("start_folder:"))
    }

    @Test fun aBudgetShowsTimeOfBudgetAndTheShareUsed() {
        val folder = testFolder("f", "Thesis").copy(budgetHours = 10, deadlineDay = today.toEpochDays().toInt() + 5)
        val notes = listOf(testNote("a", createdAt = noon, activeSeconds = 3 * 3600).copy(folderId = "f"))
        val v = projectWidgetView(folder, notes, today, zone)
        assertEquals("Thesis", v.name)
        assertEquals("3 h of 10 h", v.headline)
        assertEquals(30, v.percent)
        assertEquals("30% \u00B7 due in 5 days", v.detail)
    }

    @Test fun passingTheBudgetKeepsTheBarFullAndSaysSo() {
        val folder = testFolder("f").copy(budgetHours = 1)
        val notes = listOf(testNote("a", createdAt = noon, activeSeconds = 2 * 3600).copy(folderId = "f"))
        val v = projectWidgetView(folder, notes, today, zone)
        assertEquals(100, v.percent)
        assertEquals("Over budget", v.detail)
    }

    @Test fun withoutABudgetThereIsNoBarAndTheWeekIsShown() {
        val folder = testFolder("f")
        val notes = listOf(testNote("a", createdAt = noon, activeSeconds = 3600).copy(folderId = "f"))
        val v = projectWidgetView(folder, notes, today, zone)
        assertNull(v.percent)
        assertEquals("1 h", v.headline)
        assertEquals("1 h this week", v.detail)
    }

    @Test fun otherFoldersAndDeletedSessionsDoNotCount() {
        val folder = testFolder("f").copy(budgetHours = 10)
        val notes = listOf(
            testNote("a", createdAt = noon, activeSeconds = 3600).copy(folderId = "other"),
            testNote("b", createdAt = noon, activeSeconds = 3600).copy(folderId = "f", isDeleted = true)
        )
        assertEquals(0, projectWidgetView(folder, notes, today, zone).percent)
    }

    @Test fun anOverdueDeadlineIsWritten() {
        val folder = testFolder("f").copy(deadlineDay = today.toEpochDays().toInt() - 2)
        assertEquals("2 days overdue", projectWidgetView(folder, emptyList(), today, zone).detail)
    }
}

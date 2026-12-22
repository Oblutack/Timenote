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

    @Test fun theTotalAndTheTimeOfThisWeekAreShown() {
        val folder = testFolder("f", "Thesis")
        val lastMonth = noon - 30 * 86_400_000L
        val notes = listOf(
            testNote("a", createdAt = noon, activeSeconds = 3600).copy(folderId = "f"),
            testNote("b", createdAt = lastMonth, activeSeconds = 2 * 3600).copy(folderId = "f")
        )
        assertEquals(ProjectWidgetView("Thesis", "3 h", "1 h this week"), projectWidgetView(folder, notes, today, zone))
    }

    @Test fun otherFoldersAndDeletedSessionsDoNotCount() {
        val folder = testFolder("f")
        val notes = listOf(
            testNote("a", createdAt = noon, activeSeconds = 3600).copy(folderId = "other"),
            testNote("b", createdAt = noon, activeSeconds = 3600).copy(folderId = "f", isDeleted = true)
        )
        val empty = projectWidgetView(folder, emptyList(), today, zone)
        assertEquals(empty, projectWidgetView(folder, notes, today, zone))
    }
}

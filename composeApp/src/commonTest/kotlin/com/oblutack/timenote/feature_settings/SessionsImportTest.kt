package com.oblutack.timenote.feature_settings

import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.feature_history.domain.sessionsAsCsv
import com.oblutack.timenote.feature_settings.domain.DateOrder
import com.oblutack.timenote.feature_settings.domain.ImportSource
import com.oblutack.timenote.feature_settings.domain.ProjectMapping
import com.oblutack.timenote.feature_settings.domain.isAlreadyImported
import com.oblutack.timenote.feature_settings.domain.parseCsv
import com.oblutack.timenote.feature_settings.domain.parseSessionsCsv
import com.oblutack.timenote.feature_settings.domain.planImport
import com.oblutack.timenote.testutil.testNote
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionsImportTest {
    private val zone = TimeZone.UTC
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) = LocalDateTime(y, mo, d, h, mi, s).toInstant(zone).toEpochMilliseconds()

    private val toggl = """User,Email,Client,Project,Task,Description,Billable,Start date,Start time,End date,End time,Duration,Tags,Amount
Ann,ann@example.com,,Thesis,,"Chapter 3, draft",No,2026-11-24,09:00:00,2026-11-24,10:30:00,01:30:00,"writing, deep work",
Ann,ann@example.com,,,,,No,2026-11-24,23:30:00,2026-11-25,00:15:00,00:45:00,,
Ann,ann@example.com,,Thesis,,No time,No,not a date,09:00:00,2026-11-24,10:30:00,01:30:00,,
"""

    @Test fun csvHandlesQuotesSeparatorsAndBreaks() {
        assertEquals(listOf(listOf("a", "b,c", "d\"e"), listOf("1", "2\nline", "3")), parseCsv("a,\"b,c\",\"d\"\"e\"\n1,\"2\nline\",3\n"))
        assertEquals(listOf(listOf("x", "y"), listOf("1", "2")), parseCsv("\uFEFFx;y\n1;2"))
        assertEquals(listOf(listOf("x", "y")), parseCsv("x\ty\n\n"))
    }

    @Test fun readsATogglReport() {
        val p = parseSessionsCsv(toggl, zone)
        assertEquals(ImportSource.TOGGL, p.source)
        assertEquals(2, p.sessions.size)
        assertEquals(1, p.skippedRows)
        val first = p.sessions[0]
        assertEquals("Chapter 3, draft", first.title)
        assertEquals("Thesis", first.project)
        assertEquals(listOf("writing", "deep work"), first.tags)
        assertEquals(at(2026, 11, 24, 10, 30), first.endMillis)
        assertEquals(5400, first.activeSeconds)
        assertEquals(0, first.pauseSeconds)
        // no description and no project: the session is untitled; a session over midnight ends on the next day
        val second = p.sessions[1]
        assertEquals("Untitled Session", second.title)
        assertEquals(at(2026, 11, 25, 0, 15), second.endMillis)
        assertEquals(2700, second.activeSeconds)
    }

    @Test fun clockifyDatesAreReadMonthFirstUnlessAPartSaysOtherwise() {
        val header = "Project,Client,Description,Task,User,Group,Email,Tags,Billable,Start Date,Start Time,End Date,End Time,Duration (h),Duration (decimal)"
        val ambiguous = parseSessionsCsv("$header\nP,,Read,,A,,a@x,,No,03/04/2026,01:00:00 PM,03/04/2026,02:30:00 PM,01:30:00,1.50", zone)
        assertEquals(ImportSource.CLOCKIFY, ambiguous.source)
        assertEquals(DateOrder.MDY, ambiguous.dateOrder)
        assertTrue(ambiguous.dateOrderIsGuess)
        assertEquals(at(2026, 3, 4, 14, 30), ambiguous.sessions.single().endMillis)
        // the person says day first
        val dayFirst = parseSessionsCsv("$header\nP,,Read,,A,,a@x,,No,03/04/2026,01:00:00 PM,03/04/2026,02:30:00 PM,01:30:00,1.50", zone, DateOrder.DMY)
        assertFalse(dayFirst.dateOrderIsGuess)
        assertEquals(at(2026, 4, 3, 14, 30), dayFirst.sessions.single().endMillis)
        // 25/12/2026 can only be day first
        val certain = parseSessionsCsv("$header\nP,,Read,,A,,a@x,,No,25/12/2026,09:00:00 AM,25/12/2026,10:00:00 AM,01:00:00,1.00", zone)
        assertEquals(DateOrder.DMY, certain.dateOrder)
        assertFalse(certain.dateOrderIsGuess)
    }

    @Test fun anEndMissingFallsBackToTheDuration() {
        val p = parseSessionsCsv("Description,Start date,Start time,Duration\nRead,2026-11-24,09:00:00,00:30:00", zone)
        assertEquals(ImportSource.OTHER, p.source)
        assertEquals(at(2026, 11, 24, 9, 30), p.sessions.single().endMillis)
    }

    @Test fun roundTripsATimenoteExport() {
        val note = testNote("a", createdAt = at(2026, 11, 24, 10, 30), title = "Chapter 3", activeSeconds = 2400, pauseSeconds = 600)
        val csv = sessionsAsCsv(listOf(note), emptyMap(), zone)
        val p = parseSessionsCsv(csv, zone)
        assertEquals(ImportSource.TIMENOTE, p.source)
        val row = p.sessions.single()
        assertEquals("Chapter 3", row.title)
        assertEquals(2400, row.activeSeconds)
        assertEquals(600, row.pauseSeconds)
        assertEquals(note.createdAt, row.endMillis)
        // importing it again changes nothing
        assertTrue(isAlreadyImported(row, listOf(note)))
        assertFalse(isAlreadyImported(row, listOf(note.copy(isDeleted = true))))
        assertFalse(isAlreadyImported(row, listOf(note.copy(title = "Other"))))
    }

    @Test fun unreadableFilesSayWhy() {
        assertNotNull(parseSessionsCsv("", zone).problem)
        assertNotNull(parseSessionsCsv("a,b\n1,2", zone).problem)
        assertNotNull(parseSessionsCsv("Description,Start date,Start time,Duration\nRead,nope,09:00,00:30:00", zone).problem)
        assertNull(parseSessionsCsv(toggl, zone).problem)
    }

    @Test fun sessionsOverADayOrWithoutTimeAreSkipped() {
        val p = parseSessionsCsv("Description,Start date,Start time,End date,End time\nLong,2026-11-24,09:00,2026-11-26,09:00\nOk,2026-11-24,09:00,2026-11-24,09:10\nNone,2026-11-24,09:00,2026-11-24,09:00", zone)
        assertEquals(listOf("Ok"), p.sessions.map { it.title })
        assertEquals(2, p.skippedRows)
    }

    @Test fun planMakesFoldersAndTagsOnceAndMatchesExistingOnes() {
        val rows = parseSessionsCsv(toggl, zone).sessions
        var n = 0
        val newId = { "id${n++}" }
        val colors = listOf(Color.Red, Color.Blue)
        val asFolders = planImport(rows, ProjectMapping.FOLDERS, true, emptyList(), emptyList(), emptyList(), 1L, colors, newId)
        assertEquals(listOf("Thesis"), asFolders.newFolders.map { it.name })
        assertEquals(listOf("writing", "deep work"), asFolders.newTags.map { it.name })
        assertEquals(2, asFolders.sessions.size)
        assertEquals(asFolders.newFolders.single().id, asFolders.sessions[0].folderId)
        assertNull(asFolders.sessions[1].folderId)
        assertEquals(2, asFolders.sessions[0].tags.size)
        assertEquals(5400, asFolders.sessions[0].activeSeconds)

        val asTags = planImport(rows, ProjectMapping.TAGS, false, emptyList(), emptyList(), emptyList(), 1L, colors, newId)
        assertTrue(asTags.newFolders.isEmpty())
        assertEquals(listOf("Thesis"), asTags.newTags.map { it.name })

        val nothing = planImport(rows, ProjectMapping.NOTHING, false, emptyList(), emptyList(), emptyList(), 1L, colors, newId)
        assertTrue(nothing.newFolders.isEmpty() && nothing.newTags.isEmpty())

        // a second import of the same rows adds nothing
        val again = planImport(rows, ProjectMapping.FOLDERS, true, emptyList(), emptyList(), asFolders.sessions, 1L, colors, newId)
        assertEquals(0, again.sessions.size)
        assertEquals(2, again.alreadyThere)
    }
}

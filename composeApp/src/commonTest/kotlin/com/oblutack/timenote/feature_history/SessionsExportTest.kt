package com.oblutack.timenote.feature_history

import com.oblutack.timenote.feature_history.domain.ExportFormat
import com.oblutack.timenote.feature_history.domain.ExportRange
import com.oblutack.timenote.feature_history.domain.ExportScope
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.csvCell
import com.oblutack.timenote.feature_history.domain.exportFileName
import com.oblutack.timenote.feature_history.domain.sessionsAsCsv
import com.oblutack.timenote.feature_history.domain.sessionsAsMarkdown
import com.oblutack.timenote.feature_history.domain.sessionsToExport
import com.oblutack.timenote.testutil.testNote
import com.oblutack.timenote.testutil.testTag
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessionsExportTest {
    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 10, 14)

    private fun s(id: String, y: Int, m: Int, d: Int, minutes: Int, title: String = id, folder: String? = null, tags: List<String> = emptyList()): Timenote =
        testNote(id, createdAt = LocalDateTime(y, m, d, 12, 0).toInstant(zone).toEpochMilliseconds(), activeSeconds = minutes * 60, title = title)
            .copy(folderId = folder, tags = tags.map { testTag(it) })

    @Test fun rangesAndScopesNarrowTheSessions() {
        val all = listOf(
            s("old", 2025, 3, 1, 30), s("thisYear", 2026, 2, 1, 30), s("lastMonth", 2026, 9, 20, 30), s("recent", 2026, 10, 10, 30, folder = "f1", tags = listOf("t1")),
            s("gone", 2026, 10, 11, 30).copy(isDeleted = true), s("empty", 2026, 10, 12, 0)
        )
        fun ids(scope: ExportScope, range: ExportRange) = sessionsToExport(all, scope, range, today, zone).map { it.id }
        assertEquals(listOf("old", "thisYear", "lastMonth", "recent"), ids(ExportScope(), ExportRange.ALL))
        assertEquals(listOf("thisYear", "lastMonth", "recent"), ids(ExportScope(), ExportRange.THIS_YEAR))
        assertEquals(listOf("recent"), ids(ExportScope(), ExportRange.THIS_MONTH))
        assertEquals(listOf("lastMonth", "recent"), ids(ExportScope(), ExportRange.LAST_30_DAYS))
        assertEquals(listOf("recent"), ids(ExportScope(folderId = "f1"), ExportRange.ALL))
        assertEquals(listOf("recent"), ids(ExportScope(tagId = "t1"), ExportRange.ALL))
        assertTrue(ids(ExportScope(folderId = "nope"), ExportRange.ALL).isEmpty())
    }

    @Test fun csvQuotesAndNeutralisesFormulas() {
        assertEquals("plain", csvCell("plain"))
        assertEquals("\"a,b\"", csvCell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", csvCell("say \"hi\""))
        assertEquals("'=SUM(A1)", csvCell("=SUM(A1)"))
        assertEquals("'-5", csvCell("-5"))
        assertEquals("\"line1\nline2\"", csvCell("line1\nline2"))
    }

    @Test fun csvHasAHeaderAndOneRowPerSession() {
        val list = listOf(s("a", 2026, 10, 10, 90, title = "Deep work, part 1", folder = "f1", tags = listOf("t1")).copy(rating = 4))
        val csv = sessionsAsCsv(list, mapOf("f1" to "Thesis"), zone)
        val lines = csv.removePrefix("\uFEFF").trimEnd().lines()
        assertEquals("Date,Start,End,Title,Folder,Tags,Focus minutes,Break minutes,Rating,Notes", lines[0])
        assertEquals("2026-10-10,10:30,12:00,\"Deep work, part 1\",Thesis,t1,90.0,0.0,4,", lines[1])
        assertEquals(2, lines.size)
    }

    @Test fun markdownJoinsSessionsAndFileNamesFollowTheDay() {
        val md = sessionsAsMarkdown(listOf(s("a", 2026, 10, 10, 30, "First"), s("b", 2026, 10, 11, 30, "Second")), emptyMap(), zone, 2026)
        assertTrue(md.contains("First") && md.contains("Second") && md.contains("---"))
        assertEquals("timenote-2026-10-14.csv", exportFileName(today, ExportFormat.CSV))
        assertEquals("timenote-2026-10-14.md", exportFileName(today, ExportFormat.MARKDOWN))
    }
}

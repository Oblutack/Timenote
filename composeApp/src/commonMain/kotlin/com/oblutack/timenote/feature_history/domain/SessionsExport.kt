package com.oblutack.timenote.feature_history.domain

import com.oblutack.timenote.core.sessionHeader
import com.oblutack.timenote.feature_insights.domain.sessionDay
import com.oblutack.timenote.feature_timer.domain.EventType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/** Which sessions an export holds. [folderId] and [tagId] narrow it; a null means no narrowing. */
data class ExportScope(val folderId: String? = null, val tagId: String? = null)

enum class ExportRange(val label: String) {
    ALL("All time"), THIS_MONTH("This month"), LAST_30_DAYS("Last 30 days"), THIS_YEAR("This year")
}

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    CSV("CSV (a spreadsheet)", "csv", "text/csv"),
    MARKDOWN("Markdown (one document)", "md", "text/markdown")
}

private fun inRange(day: LocalDate, range: ExportRange, today: LocalDate): Boolean = when (range) {
    ExportRange.ALL -> true
    ExportRange.THIS_MONTH -> day.year == today.year && day.monthNumber == today.monthNumber && day <= today
    ExportRange.LAST_30_DAYS -> day <= today && day >= today.minus(DatePeriod(days = 29))
    ExportRange.THIS_YEAR -> day.year == today.year && day <= today
}

/** The sessions to export, oldest first. Deleted sessions and sessions without any time are left out. */
fun sessionsToExport(sessions: List<Timenote>, scope: ExportScope, range: ExportRange, today: LocalDate, zone: TimeZone): List<Timenote> =
    sessions.filter { s ->
        !s.isDeleted && (s.activeSeconds > 0 || s.pauseSeconds > 0) &&
            (scope.folderId == null || s.folderId == scope.folderId) &&
            (scope.tagId == null || s.tags.any { it.id == scope.tagId }) &&
            inRange(sessionDay(s, zone), range, today)
    }.sortedBy { it.createdAt }

/** One CSV cell: quoted when needed, and a leading = + - @ made harmless so a spreadsheet does not run it as a formula. */
fun csvCell(value: String): String {
    val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
    return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}

private fun twoDigits(n: Int) = n.toString().padStart(2, '0')

private fun minutesText(seconds: Int): String = "${seconds / 60}.${(seconds % 60) * 10 / 60}"

private fun noteTexts(s: Timenote): List<String> =
    s.timelineEvents.filter { it.type == EventType.NOTE && !it.title.startsWith("Branched from:") }
        .map { if (it.audioPath != null) "Voice memo" else it.title.removePrefix("Note: ") }

/** The sessions as CSV (UTF-8 with a byte-order mark so Excel reads accents right): one row per session. */
fun sessionsAsCsv(sessions: List<Timenote>, folderNames: Map<String, String>, zone: TimeZone): String = buildString {
    append('\uFEFF')
    appendLine("Date,Start,End,Title,Folder,Tags,Focus minutes,Break minutes,Rating,Notes")
    sessions.forEach { s ->
        val end = Instant.fromEpochMilliseconds(s.createdAt).toLocalDateTime(zone)
        val start = Instant.fromEpochMilliseconds(s.createdAt - (s.activeSeconds + s.pauseSeconds).coerceAtLeast(0) * 1000L).toLocalDateTime(zone)
        val day = sessionDay(s, zone)
        val cells = listOf(
            "${day.year}-${twoDigits(day.monthNumber)}-${twoDigits(day.dayOfMonth)}",
            "${twoDigits(start.hour)}:${twoDigits(start.minute)}",
            "${twoDigits(end.hour)}:${twoDigits(end.minute)}",
            s.title.ifBlank { "Untitled session" },
            s.folderId?.let { folderNames[it] }.orEmpty(),
            s.tags.joinToString("; ") { it.name },
            minutesText(s.activeSeconds),
            minutesText(s.pauseSeconds),
            s.rating?.toString().orEmpty(),
            noteTexts(s).joinToString(" | ")
        )
        appendLine(cells.joinToString(",") { csvCell(it) })
    }
}

/** The sessions as one Markdown document, oldest first, each as in "Share as Markdown". */
fun sessionsAsMarkdown(sessions: List<Timenote>, folderNames: Map<String, String>, zone: TimeZone, currentYear: Int): String =
    sessions.joinToString("\n\n---\n\n") { s ->
        val header = sessionHeader(s.createdAt, s.activeSeconds, s.pauseSeconds, zone, currentYear)
        sessionAsMarkdown(s, s.folderId?.let { folderNames[it] }, header).trimEnd()
    } + "\n"

/** "timenote-2026-12-22.csv" */
fun exportFileName(today: LocalDate, format: ExportFormat): String =
    "timenote-${today.year}-${twoDigits(today.monthNumber)}-${twoDigits(today.dayOfMonth)}.${format.extension}"

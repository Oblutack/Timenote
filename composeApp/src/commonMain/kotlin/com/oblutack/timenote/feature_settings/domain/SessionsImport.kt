package com.oblutack.timenote.feature_settings.domain

import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.TimenoteFolder
import com.oblutack.timenote.feature_history.domain.buildSessionOfLength
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** Where a CSV file came from, as far as its columns tell. */
enum class ImportSource(val label: String) {
    TOGGL("Toggl"), CLOCKIFY("Clockify"), TIMENOTE("a Timenote export"), OTHER("a CSV file with start and end times")
}

/** How a date like 03/04/2026 is read. Files with a four-digit year first (2026-04-03) are never in doubt. */
enum class DateOrder(val label: String) { YMD("Year first"), MDY("Month first"), DMY("Day first") }

/** One row of the file as a session: what was done, when it ended and for how long. */
data class ImportedSession(
    val title: String,
    /** The project (Toggl, Clockify) or folder (Timenote export); empty when there is none. */
    val project: String,
    val tags: List<String>,
    val endMillis: Long,
    val activeSeconds: Int,
    val pauseSeconds: Int,
    val rating: Int?
) {
    val startMillis: Long get() = endMillis - (activeSeconds + pauseSeconds) * 1000L
}

data class ImportParse(
    val source: ImportSource?,
    val sessions: List<ImportedSession>,
    /** Rows that could not be read (no times, no duration, longer than a day...). */
    val skippedRows: Int,
    val dateOrder: DateOrder,
    /** True when the dates fit more than one order (03/04/2026) and [dateOrder] is a guess the person can change. */
    val dateOrderIsGuess: Boolean,
    /** Set when the whole file cannot be used, in words for the person. */
    val problem: String? = null
)

/** What the project column becomes in Timenote. */
enum class ProjectMapping(val label: String) { FOLDERS("Folders"), TAGS("Tags"), NOTHING("Nothing") }

private const val MAX_SESSION_SECONDS = 24 * 3600
/** Two sessions are the same when they end within this many seconds, are named alike and last about as long. */
private const val SAME_SESSION_TOLERANCE_SECONDS = 60

/** Cells of a CSV file: quotes with "" inside, line breaks inside quotes, a leading byte order mark, and comma, semicolon or tab as the separator. */
fun parseCsv(input: String): List<List<String>> {
    val text = input.removePrefix("\uFEFF")
    val firstLine = text.lineSequence().firstOrNull().orEmpty()
    val delimiter = listOf(',', ';', '\t').maxByOrNull { d -> firstLine.count { it == d } }?.takeIf { d -> firstLine.contains(d) } ?: ','
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    fun endCell() { row.add(cell.toString()); cell.clear() }
    fun endRow() { endCell(); if (row.any { it.isNotBlank() }) rows.add(row); row = mutableListOf() }
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
            c == '"' -> quoted = !quoted
            quoted -> cell.append(c)
            c == delimiter -> endCell()
            c == '\r' -> { if (text.getOrNull(i + 1) == '\n') i++; endRow() }
            c == '\n' -> endRow()
            else -> cell.append(c)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

private val TIME = Regex("""^(\d{1,2}):(\d{2})(?::(\d{2}))?\s*([AaPp])?\.?[Mm]?\.?$""")
private val CLOCK_DURATION = Regex("""^(\d+):(\d{2})(?::(\d{2}))?$""")

/** Seconds after midnight for "13:05", "13:05:30" or "1:05 PM"; null when it is not a time. */
internal fun parseClock(text: String): Int? {
    val m = TIME.matchEntire(text.trim()) ?: return null
    var hour = m.groupValues[1].toInt()
    val minute = m.groupValues[2].toInt()
    val second = m.groupValues[3].ifEmpty { "0" }.toInt()
    val meridiem = m.groupValues[4].lowercase()
    if (minute > 59 || second > 59) return null
    if (meridiem.isNotEmpty()) {
        if (hour !in 1..12) return null
        hour = hour % 12 + if (meridiem == "p") 12 else 0
    }
    if (hour > 23) return null
    return hour * 3600 + minute * 60 + second
}

/** Seconds for "01:30:00" or "1:30"; for a plain number (1.5, "1,5") [decimalIsHours] says whether it counts hours. */
internal fun parseSpan(text: String, decimalIsHours: Boolean): Int? {
    val t = text.trim()
    CLOCK_DURATION.matchEntire(t)?.let { m ->
        return m.groupValues[1].toInt() * 3600 + m.groupValues[2].toInt() * 60 + m.groupValues[3].ifEmpty { "0" }.toInt()
    }
    if (!decimalIsHours) return null
    val hours = t.replace(',', '.').toDoubleOrNull() ?: return null
    return (hours * 3600).toInt()
}

private fun numbersOf(date: String): List<String>? =
    date.trim().split('-', '/', '.').map { it.trim() }.takeIf { it.size == 3 && it.all { p -> p.isNotEmpty() && p.all(Char::isDigit) } }

internal fun parseDay(text: String, order: DateOrder): LocalDate? {
    val p = numbersOf(text) ?: return null
    val (y, m, d) = when {
        p[0].length == 4 -> Triple(p[0], p[1], p[2])
        order == DateOrder.DMY -> Triple(p[2], p[1], p[0])
        else -> Triple(p[2], p[0], p[1])
    }
    val year = y.toInt().let { if (y.length <= 2) it + 2000 else it }
    return runCatching { LocalDate(year, m.toInt(), d.toInt()) }.getOrNull()
}

/** The order the dates are written in, and whether that is a guess: a part above 12 settles it, otherwise month first is assumed. */
internal fun detectDateOrder(dates: List<String>): Pair<DateOrder, Boolean> {
    val parts = dates.mapNotNull(::numbersOf)
    if (parts.isEmpty()) return DateOrder.YMD to false
    if (parts.any { it[0].length == 4 }) return DateOrder.YMD to false
    val firstAbove12 = parts.any { it[0].toInt() > 12 }
    val secondAbove12 = parts.any { it[1].toInt() > 12 }
    return when {
        firstAbove12 && !secondAbove12 -> DateOrder.DMY to false
        secondAbove12 && !firstAbove12 -> DateOrder.MDY to false
        else -> DateOrder.MDY to true
    }
}

private fun splitList(text: String, vararg separators: Char): List<String> =
    text.split(*separators).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

/**
 * Reads a CSV file of sessions: the detailed reports of Toggl and Clockify (separate start and end date and time columns) and
 * Timenote's own export. [forcedOrder] is the person's answer when the dates could be read in two ways.
 */
fun parseSessionsCsv(text: String, zone: TimeZone, forcedOrder: DateOrder? = null): ImportParse {
    fun fail(problem: String) = ImportParse(null, emptyList(), 0, DateOrder.YMD, false, problem)
    val rows = parseCsv(text)
    if (rows.size < 2) return fail("The file has no sessions in it.")
    val header = rows[0].map { it.trim().lowercase() }
    fun col(vararg names: String): Int = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } } ?: -1
    fun cell(row: List<String>, index: Int): String = if (index in row.indices) row[index].trim() else ""

    val startDate = col("start date")
    val startTime = col("start time")
    val endDate = col("end date")
    val endTime = col("end time")
    val duration = col("duration", "duration (h)")
    val decimal = col("duration (decimal)")
    val description = col("description", "title")
    val project = col("project", "folder")
    val tagsCol = col("tags")
    val ownDate = col("date")
    val ownStart = col("start")
    val ownEnd = col("end")
    val focus = col("focus minutes")
    val breaks = col("break minutes")
    val ratingCol = col("rating")

    val separate = startDate >= 0 && startTime >= 0 && (endTime >= 0 || duration >= 0 || decimal >= 0)
    val own = !separate && ownDate >= 0 && ownStart >= 0 && ownEnd >= 0
    if (!separate && !own) return fail("This file has no start and end columns. Timenote reads exports from Toggl, Clockify and Timenote.")

    val source = when {
        own && focus >= 0 -> ImportSource.TIMENOTE
        header.contains("duration (decimal)") || header.contains("duration (h)") || header.contains("group") -> ImportSource.CLOCKIFY
        header.contains("user") && header.contains("email") -> ImportSource.TOGGL
        else -> ImportSource.OTHER
    }

    val data = rows.drop(1)
    val dateColumn = if (separate) startDate else ownDate
    val (detected, guess) = detectDateOrder(data.map { cell(it, dateColumn) })
    val order = forcedOrder ?: detected
    val isGuess = forcedOrder == null && guess

    var skipped = 0
    val sessions = mutableListOf<ImportedSession>()
    data.forEach { row ->
        val parsed = runCatching {
            val day = parseDay(cell(row, dateColumn), order) ?: return@runCatching null
            val from = parseClock(cell(row, if (separate) startTime else ownStart)) ?: return@runCatching null
            val startAt = LocalDateTime(day.year, day.monthNumber, day.dayOfMonth, from / 3600, from % 3600 / 60, from % 60).toInstant(zone).toEpochMilliseconds()
            val spanSeconds = if (separate) parseSpan(cell(row, duration), decimalIsHours = false) ?: parseSpan(cell(row, decimal), decimalIsHours = true) else null
            val toTime = parseClock(cell(row, if (separate) endTime else ownEnd))
            val endAt = when {
                toTime != null -> {
                    val givenEndDay = if (separate && endDate >= 0) parseDay(cell(row, endDate), order) else null
                    val endDay = givenEndDay ?: day
                    var end = LocalDateTime(endDay.year, endDay.monthNumber, endDay.dayOfMonth, toTime / 3600, toTime % 3600 / 60, toTime % 60).toInstant(zone).toEpochMilliseconds()
                    // an end time earlier than the start with no date of its own is after midnight: the next day
                    if (end < startAt && givenEndDay == null) end += 24 * 3600 * 1000L
                    // an end before the start, or the same moment (unless the file gives the focus time itself), is not a session
                    if (end < startAt || (end == startAt && !(own && focus >= 0))) return@runCatching null
                    end
                }
                spanSeconds != null -> startAt + spanSeconds * 1000L
                else -> return@runCatching null
            }
            val span = ((endAt - startAt) / 1000).toInt()
            var active = span
            var pause = 0
            if (own && focus >= 0) {
                active = ((cell(row, focus).replace(',', '.').toDoubleOrNull() ?: (span / 60.0)) * 60).toInt()
                pause = ((cell(row, breaks).replace(',', '.').toDoubleOrNull() ?: 0.0) * 60).toInt()
            } else if (spanSeconds != null && spanSeconds in 1..span && span - spanSeconds >= SAME_SESSION_TOLERANCE_SECONDS) {
                active = spanSeconds
                pause = span - spanSeconds
            }
            if (active <= 0 || active + pause > MAX_SESSION_SECONDS) return@runCatching null
            val proj = cell(row, project)
            ImportedSession(
                title = cell(row, description).ifBlank { proj }.ifBlank { "Untitled Session" },
                project = proj,
                tags = if (own) splitList(cell(row, tagsCol), ';') else splitList(cell(row, tagsCol), ',', ';', '|'),
                endMillis = endAt,
                activeSeconds = active,
                pauseSeconds = pause,
                rating = cell(row, ratingCol).toIntOrNull()?.takeIf { it in 1..5 }
            )
        }.getOrNull()
        if (parsed == null) skipped++ else sessions += parsed
    }
    if (sessions.isEmpty()) return ImportParse(source, emptyList(), skipped, order, isGuess, "None of the ${data.size} rows could be read as a session.")
    return ImportParse(source, sessions, skipped, order, isGuess)
}

/** Whether a saved session is the one the row describes, so that importing the same file twice adds nothing. */
fun isAlreadyImported(row: ImportedSession, existing: List<Timenote>): Boolean {
    val title = row.title.trim().lowercase()
    return existing.any { s ->
        !s.isDeleted &&
            kotlin.math.abs(s.createdAt - row.endMillis) <= SAME_SESSION_TOLERANCE_SECONDS * 1000L &&
            kotlin.math.abs(s.activeSeconds - row.activeSeconds) <= SAME_SESSION_TOLERANCE_SECONDS &&
            s.title.trim().lowercase() == title
    }
}

/** What an import will do: the folders and tags it makes, the sessions it adds and how many rows it leaves out as already there. */
data class ImportPlan(
    val newFolders: List<ProjectFolder>,
    val newTags: List<TimenoteFolder>,
    val sessions: List<Timenote>,
    val alreadyThere: Int
)

/**
 * Turns the rows into sessions. A project becomes a folder, a tag or nothing as asked; names are matched to the folders and tags
 * there already (capitals do not matter) and only missing ones are made, in [colors] one after the other. Nothing existing is changed.
 */
fun planImport(
    rows: List<ImportedSession>,
    mapping: ProjectMapping,
    importTags: Boolean,
    folders: List<ProjectFolder>,
    tags: List<TimenoteFolder>,
    existing: List<Timenote>,
    nowMillis: Long,
    colors: List<Color>,
    newId: () -> String
): ImportPlan {
    val fresh = rows.filterNot { isAlreadyImported(it, existing) }
    val folderByName = folders.filter { !it.isDeleted }.associateBy { it.name.trim().lowercase() }.toMutableMap()
    val tagByName = tags.associateBy { it.name.trim().lowercase() }.toMutableMap()
    val madeFolders = mutableListOf<ProjectFolder>()
    val madeTags = mutableListOf<TimenoteFolder>()
    var colorIndex = 0
    fun nextColor() = colors[colorIndex++ % colors.size]
    fun folderNamed(name: String): ProjectFolder = folderByName.getOrPut(name.lowercase()) {
        ProjectFolder(id = newId(), name = name, color = nextColor(), createdAt = nowMillis).also { madeFolders += it }
    }
    fun tagNamed(name: String): TimenoteFolder = tagByName.getOrPut(name.lowercase()) {
        TimenoteFolder(id = newId(), name = name, sessionCount = 0, color = nextColor()).also { madeTags += it }
    }

    val sessions = fresh.map { row ->
        val project = row.project.trim()
        val folder = if (mapping == ProjectMapping.FOLDERS && project.isNotEmpty()) folderNamed(project) else null
        val names = buildList {
            if (mapping == ProjectMapping.TAGS && project.isNotEmpty()) add(project)
            if (importTags) addAll(row.tags)
        }.distinctBy { it.lowercase() }
        buildSessionOfLength(
            id = newId(), title = row.title, folderId = folder?.id, tags = names.map(::tagNamed),
            workSeconds = row.activeSeconds, breakSeconds = row.pauseSeconds, endMillis = row.endMillis,
            newEventId = newId, rating = row.rating
        )
    }
    return ImportPlan(madeFolders, madeTags, sessions, rows.size - fresh.size)
}

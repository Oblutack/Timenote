package com.oblutack.timenote.feature_history.domain

import com.oblutack.timenote.feature_timer.domain.uncheckedItems
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** What is kept for one day (on this device only): a free note, the plan for its first session, and when it was shut down. */
data class DayPage(
    /** Days since 1970-01-01 */
    val day: Int,
    val note: String = "",
    /** The first session planned for this day (set the evening before) and its folder */
    val planTitle: String? = null,
    val planFolderId: String? = null,
    /** When the evening review of this day was finished; null if not */
    val shutdownAt: Long? = null
)

const val MAX_DAY_NOTE = 4000
const val MAX_PLAN_TITLE = 80

/** A checklist item still open in a session of the day. */
data class OpenItem(val sessionId: String, val sessionTitle: String, val text: String)

/** The sessions that ended on a day with their totals. */
data class DaySummary(val sessions: List<Timenote>, val workSeconds: Int, val breakSeconds: Int)

/** The live sessions that ended on [day], newest last (the order of the day), with the time worked and paused. */
fun daySummary(sessions: List<Timenote>, day: LocalDate, zone: TimeZone): DaySummary {
    val ofDay = sessions
        .filter { !it.isDeleted && it.deletedAt == null && it.createdAt > 0 && Instant.fromEpochMilliseconds(it.createdAt).toLocalDateTime(zone).date == day }
        .sortedBy { it.createdAt }
    return DaySummary(ofDay, ofDay.sumOf { it.activeSeconds }, ofDay.sumOf { it.pauseSeconds })
}

private val OPEN_MARK = Regex("""^\s*[-*+]\s+\[ \]\s*""")

/** The unchecked checklist items ("- [ ] ...") across a day's sessions, in the order of the day. */
fun openItems(sessions: List<Timenote>): List<OpenItem> =
    sessions.flatMap { s ->
        uncheckedItems(s.description).lineSequence().filter { it.isNotBlank() }
            .map { OpenItem(s.id, s.title.ifBlank { "Untitled session" }, it.replace(OPEN_MARK, "").trim()) }.toList()
    }

/** The title of a planned session as it is stored: trimmed and cut; null when empty. */
fun cleanPlanTitle(raw: String): String? = raw.trim().take(MAX_PLAN_TITLE).trim().takeIf { it.isNotEmpty() }

/** "Time to wrap up the day: 3 open items. Plan tomorrow's first session." Null when no work was recorded today. */
fun shutdownReminderText(openCount: Int, workSeconds: Int): String? {
    if (workSeconds <= 0) return null
    val items = when (openCount) {
        0 -> "Nothing is left open."
        1 -> "1 item is still open."
        else -> "$openCount items are still open."
    }
    return "Time to wrap up the day. $items Plan tomorrow's first session."
}

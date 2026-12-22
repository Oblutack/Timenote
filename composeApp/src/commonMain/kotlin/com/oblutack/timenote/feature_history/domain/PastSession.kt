package com.oblutack.timenote.feature_history.domain

import com.oblutack.timenote.core.formatDuration
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.TimelineEvent
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** A session the person did earlier without the timer: the day, when it began (minutes after midnight), and how long they worked and rested. */
data class PastSessionDraft(val date: LocalDate, val startMinuteOfDay: Int, val workMinutes: Int, val breakMinutes: Int) {
    val totalMinutes: Int get() = workMinutes + breakMinutes
}

const val PAST_MAX_MINUTES = 24 * 60

/** The moment the session began, in the given time zone. */
fun PastSessionDraft.startMillis(zone: TimeZone): Long =
    LocalDateTime(date.year, date.monthNumber, date.dayOfMonth, startMinuteOfDay / 60, startMinuteOfDay % 60)
        .toInstant(zone).toEpochMilliseconds()

/** The moment it ended: the start plus work and breaks (absolute time, so a clock change in between does not matter). */
fun PastSessionDraft.endMillis(zone: TimeZone): Long = startMillis(zone) + totalMinutes * 60_000L

/** Why this cannot be saved, in words for the person, or null when it is fine. */
fun pastSessionProblem(draft: PastSessionDraft, nowMillis: Long, zone: TimeZone): String? = when {
    draft.workMinutes <= 0 -> "Say how long you worked."
    draft.totalMinutes > PAST_MAX_MINUTES -> "A session can be 24 hours at most."
    draft.endMillis(zone) > nowMillis -> "That ends in the future."
    else -> null
}

/** The title of a saved session that shares time with the draft, or null when it overlaps none. Deleted sessions do not count. */
fun overlappingSession(draft: PastSessionDraft, sessions: List<Timenote>, zone: TimeZone): String? {
    val start = draft.startMillis(zone)
    val end = draft.endMillis(zone)
    return sessions.firstOrNull { s ->
        !s.isDeleted && s.createdAt - (s.activeSeconds + s.pauseSeconds) * 1000L < end && s.createdAt > start
    }?.title?.ifBlank { "Untitled Session" }
}

/**
 * The session as the timer would have saved it: start, one break in the middle of the work when there was a break, and the
 * end; newest entry first like every saved timeline. [newEventId] makes the ids of the timeline entries.
 */
fun buildPastSession(
    id: String,
    title: String,
    folderId: String?,
    tags: List<TimenoteFolder>,
    draft: PastSessionDraft,
    zone: TimeZone,
    newEventId: () -> String
): Timenote {
    return buildSessionOfLength(id, title, folderId, tags, draft.workMinutes * 60, draft.breakMinutes * 60, draft.endMillis(zone), newEventId)
}

/** The same with the lengths in seconds and the end as a moment: for sessions that come from a file rather than a sheet. */
fun buildSessionOfLength(
    id: String,
    title: String,
    folderId: String?,
    tags: List<TimenoteFolder>,
    workSeconds: Int,
    breakSeconds: Int,
    endMillis: Long,
    newEventId: () -> String,
    rating: Int? = null
): Timenote {
    val name = title.trim().ifBlank { "Untitled Session" }
    val total = workSeconds + breakSeconds
    val half = workSeconds / 2
    fun event(text: String, type: EventType, at: Int) = TimelineEvent(newEventId(), text, formatDuration(at), type)
    val oldestFirst = buildList {
        add(event("Session Started", EventType.START, 0))
        if (breakSeconds > 0) {
            add(event("Paused", EventType.PAUSE, half))
            add(event("Resumed (Break was ${formatDuration(breakSeconds)})", EventType.RESUME, half + breakSeconds))
        }
        add(event("Session Ended: $name", EventType.END, total))
    }
    val timeline = oldestFirst.reversed().mapIndexed { i, e -> e.copy(isLastItem = i == oldestFirst.lastIndex) }
    return Timenote(
        id = id,
        folderId = folderId,
        title = name,
        description = "",
        duration = formatDuration(total),
        activeSeconds = workSeconds,
        pauseSeconds = breakSeconds,
        createdAt = endMillis,
        rating = rating,
        tags = tags,
        timelineEvents = timeline
    )
}

/** The day before or after, for the day stepper. */
fun LocalDate.shiftDays(days: Int): LocalDate = plus(DatePeriod(days = days))

/** "14:05" for minutes after midnight. */
fun clockText(minuteOfDay: Int): String = "${(minuteOfDay / 60).toString().padStart(2, '0')}:${(minuteOfDay % 60).toString().padStart(2, '0')}"

/** The draft's day and start for "now rounded down to 5 minutes", the default when the sheet opens. */
fun defaultPastDraft(nowMillis: Long, zone: TimeZone): PastSessionDraft {
    val local = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone)
    val minute = (local.hour * 60 + local.minute) / 5 * 5
    val start = (minute - 60).coerceAtLeast(0)
    return PastSessionDraft(local.date, start, workMinutes = 30, breakMinutes = 0)
}

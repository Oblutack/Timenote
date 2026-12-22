package com.oblutack.timenote.feature_history.domain

import com.oblutack.timenote.core.formatDuration
import com.oblutack.timenote.core.parseDurationSeconds
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.StripKind
import com.oblutack.timenote.feature_timer.domain.TimelineEvent
import com.oblutack.timenote.feature_timer.domain.buildSessionStrip
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** When the saved session began, as a moment. A session is saved when it ends, so the start is the end minus its length. */
fun sessionStartMillis(s: Timenote): Long = s.createdAt - (s.activeSeconds + s.pauseSeconds) * 1000L

private const val RESUME_PREFIX = "Resumed (Break was"

private fun TimelineEvent.offsetSeconds(): Int = parseDurationSeconds(timestamp) ?: 0

/** The timeline entries oldest first, with a stable order for entries at the same second. */
private fun Timenote.eventsOldestFirst(): List<TimelineEvent> = timelineEvents.reversed().sortedBy { it.offsetSeconds() }

/** Rebuilds the saved shape: newest entry first, the oldest flagged as the last item. */
private fun List<TimelineEvent>.asSavedTimeline(): List<TimelineEvent> =
    reversed().mapIndexed { i, e -> e.copy(isLastItem = i == lastIndex) }

/** The break text of every "Resumed" entry follows the break it ends, so it stays right when times change. */
private fun List<TimelineEvent>.withBreakTexts(): List<TimelineEvent> {
    var pausedAt: Int? = null
    return map { e ->
        val at = e.offsetSeconds()
        when (e.type) {
            EventType.PAUSE -> { pausedAt = at; e }
            EventType.RESUME -> {
                val started = pausedAt
                pausedAt = null
                if (started != null && e.title.startsWith(RESUME_PREFIX)) e.copy(title = "$RESUME_PREFIX ${formatDuration(at - started)})") else e
            }
            else -> e
        }
    }
}

private data class Measured(val active: Int, val pause: Int)

private fun measure(oldestFirst: List<TimelineEvent>, elapsed: Int): Measured {
    val strip = buildSessionStrip(oldestFirst, elapsed.toLong(), roundToMinute = false)
    val pause = strip.segments.filter { it.kind == StripKind.BREAK }.sumOf { it.seconds }
    return Measured(elapsed - pause, pause)
}

/** The longest a session can be (as when logging past time). */
const val MAX_SESSION_SECONDS = PAST_MAX_MINUTES * 60

/**
 * The same session with another start and end. When the length stays the same the whole session just moves and every note
 * moves with it. When the start or the end changes the length, every note stays at the same time of day (so cutting off the
 * beginning or the end loses no note unless it falls outside: those are held at the new start or end), and work and break
 * time are read again from the timeline. Null when the times make no sense: the end is not after the start, or the
 * session would be longer than 24 hours.
 */
fun retimeSession(session: Timenote, newStartMillis: Long, newEndMillis: Long): Timenote? {
    val elapsed = ((newEndMillis - newStartMillis) / 1000).toInt()
    if (newEndMillis <= newStartMillis || elapsed < 1 || elapsed > MAX_SESSION_SECONDS) return null
    val oldElapsed = session.activeSeconds + session.pauseSeconds
    val shift = if (elapsed == oldElapsed) 0 else ((newStartMillis - sessionStartMillis(session)) / 1000).toInt()
    val inner = session.eventsOldestFirst().filter { it.type != EventType.START && it.type != EventType.END }
        .map { it.copy(timestamp = formatDuration((it.offsetSeconds() - shift).coerceIn(0, elapsed))) }
    val start = session.timelineEvents.firstOrNull { it.type == EventType.START }
        ?.copy(timestamp = formatDuration(0)) ?: TimelineEvent("start-${session.id}", "Session Started", formatDuration(0), EventType.START)
    val end = session.timelineEvents.firstOrNull { it.type == EventType.END }
        ?.copy(timestamp = formatDuration(elapsed)) ?: TimelineEvent("end-${session.id}", "Session Ended: ${session.title}", formatDuration(elapsed), EventType.END)
    val oldestFirst = (listOf(start) + inner.sortedBy { it.offsetSeconds() } + end).withBreakTexts()
    val m = measure(oldestFirst, elapsed)
    return session.copy(
        createdAt = newEndMillis,
        activeSeconds = m.active,
        pauseSeconds = m.pause,
        duration = formatDuration(elapsed),
        timelineEvents = oldestFirst.asSavedTimeline()
    )
}

/** Both halves of a split session. */
data class SplitResult(val first: Timenote, val second: Timenote)

/** The offsets (seconds from the start) a session can be split at: inside it, and not within a break (a break moves the split to its end). */
fun splitOffsetFor(session: Timenote, requestedSeconds: Int): Int? {
    val elapsed = session.activeSeconds + session.pauseSeconds
    var at = requestedSeconds
    val events = session.eventsOldestFirst()
    var pausedAt: Int? = null
    for (e in events) {
        val t = e.offsetSeconds()
        if (e.type == EventType.PAUSE) pausedAt = t
        if (e.type == EventType.RESUME) {
            val p = pausedAt
            if (p != null && at > p && at < t) at = t   // inside a break: after it
            pausedAt = null
        }
    }
    if (pausedAt != null && at > pausedAt) return null   // a break that never ended runs to the end
    return at.takeIf { it in 1 until elapsed }
}

/**
 * Cuts a session in two at [requestedSeconds] after its start. The first part keeps the session (title, folder, tags, rating,
 * reflection, energy, and everything before the cut); the second is a new session [newId] with the same title and "(part 2)",
 * the same folder and tags, and everything from the cut on, ending when the original ended. Notes, voice memos and starred
 * moments go with the part they happened in. Null when the cut is not possible (see [splitOffsetFor]).
 */
fun splitSession(session: Timenote, requestedSeconds: Int, newId: String, newEventId: () -> String): SplitResult? {
    val cut = splitOffsetFor(session, requestedSeconds) ?: return null
    val elapsed = session.activeSeconds + session.pauseSeconds
    val inner = session.eventsOldestFirst().filter { it.type != EventType.START && it.type != EventType.END }
    val before = inner.filter { it.offsetSeconds() < cut }
    val after = inner.filter { it.offsetSeconds() >= cut }
        .map { it.copy(timestamp = formatDuration(it.offsetSeconds() - cut)) }

    val originalStart = session.timelineEvents.firstOrNull { it.type == EventType.START }
        ?: TimelineEvent(newEventId(), "Session Started", formatDuration(0), EventType.START)
    val originalEnd = session.timelineEvents.firstOrNull { it.type == EventType.END }
    val title = session.title.ifBlank { "Untitled session" }
    val secondTitle = "$title (part 2)"

    val firstOldest = (listOf(originalStart.copy(timestamp = formatDuration(0))) + before +
        TimelineEvent(newEventId(), "Session Ended: $title", formatDuration(cut), EventType.END)).withBreakTexts()
    val secondOldest = (listOf(TimelineEvent(newEventId(), "Session Started", formatDuration(0), EventType.START)) + after +
        (originalEnd?.copy(title = "Session Ended: $secondTitle", timestamp = formatDuration(elapsed - cut))
            ?: TimelineEvent(newEventId(), "Session Ended: $secondTitle", formatDuration(elapsed - cut), EventType.END))).withBreakTexts()

    val m1 = measure(firstOldest, cut)
    val m2 = measure(secondOldest, elapsed - cut)
    val movedAudio = after.mapNotNull { it.audioPath }.toSet()
    val startOfOriginal = sessionStartMillis(session)

    val first = session.copy(
        createdAt = startOfOriginal + cut * 1000L,
        activeSeconds = m1.active, pauseSeconds = m1.pause,
        duration = formatDuration(cut),
        voiceNotes = session.voiceNotes.filter { it !in movedAudio },
        timelineEvents = firstOldest.asSavedTimeline()
    )
    val second = Timenote(
        id = newId,
        folderId = session.folderId,
        title = secondTitle,
        description = "",
        duration = formatDuration(elapsed - cut),
        activeSeconds = m2.active, pauseSeconds = m2.pause,
        createdAt = session.createdAt,
        tags = session.tags,
        voiceNotes = session.voiceNotes.filter { it in movedAudio },
        timelineEvents = secondOldest.asSavedTimeline()
    )
    return SplitResult(first, second)
}

/** [millis] moved by whole days (keeping the time of day in [zone]) and minutes. */
fun shiftMillis(millis: Long, zone: TimeZone, days: Int = 0, minutes: Int = 0): Long {
    val local = kotlinx.datetime.Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)
    val movedDays = if (days == 0) millis else local.date.plus(DatePeriod(days = days)).let {
        kotlinx.datetime.LocalDateTime(it.year, it.monthNumber, it.dayOfMonth, local.hour, local.minute, local.second, local.nanosecond)
            .toInstant(zone).toEpochMilliseconds()
    }
    return movedDays + minutes * 60_000L
}

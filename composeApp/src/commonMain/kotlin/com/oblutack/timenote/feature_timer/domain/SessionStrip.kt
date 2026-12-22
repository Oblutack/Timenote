package com.oblutack.timenote.feature_timer.domain

import com.oblutack.timenote.core.parseDurationSeconds

enum class StripKind { WORK, BREAK }

data class StripSegment(val kind: StripKind, val seconds: Int)

/**
 * The session as a bar: work and break stretches in the order they happened, and a point for every note. It is shown in the
 * Android 16 Live Update. Times are rounded down to whole minutes so the notification changes once a minute, not every second.
 */
data class SessionStrip(val segments: List<StripSegment>, val noteAtSeconds: List<Int>) {
    val totalSeconds: Int get() = segments.sumOf { it.seconds }
}

/** The first line says how the strip is cut; [roundToMinute] is for the notification, a saved session shows every second. */
/** Reads the stretches off the timeline: start, pause and resume entries cut the session; "now" closes the last stretch. */
fun buildSessionStrip(events: List<TimelineEvent>, elapsedSeconds: Long, roundToMinute: Boolean = true): SessionStrip {
    val total = (if (roundToMinute) elapsedSeconds / 60 * 60 else elapsedSeconds).toInt().coerceAtLeast(0)
    val cuts = mutableListOf<Pair<Int, StripKind>>() // the moment a stretch of this kind began
    cuts += 0 to StripKind.WORK
    events.forEach { e ->
        val at = parseDurationSeconds(e.timestamp) ?: return@forEach
        when (e.type) {
            EventType.PAUSE -> cuts += at to StripKind.BREAK
            EventType.RESUME -> cuts += at to StripKind.WORK
            else -> Unit
        }
    }
    // the running timeline lists the newest entry first: order the cuts by when they happened (a pause and a resume never share a second)
    cuts.sortBy { it.first }
    val segments = mutableListOf<StripSegment>()
    cuts.forEachIndexed { i, (start, kind) ->
        val end = if (i < cuts.lastIndex) cuts[i + 1].first else total
        val s = start.coerceAtMost(total)
        val len = (end.coerceAtMost(total) - s).coerceAtLeast(0)
        if (len > 0) segments += StripSegment(kind, len)
    }
    // the cuts hold real seconds while the total is rounded down: the segments must add up to the total exactly
    val fixed = fitTo(segments, total)
    val notes = events.filter { it.type == EventType.NOTE }
        .mapNotNull { parseDurationSeconds(it.timestamp) }
        .filter { it in 1 until total }
    return SessionStrip(fixed, notes)
}

private fun fitTo(segments: List<StripSegment>, total: Int): List<StripSegment> {
    if (segments.isEmpty()) return if (total > 0) listOf(StripSegment(StripKind.WORK, total)) else emptyList()
    val sum = segments.sumOf { it.seconds }
    if (sum == total) return segments
    val last = segments.last()
    val adjusted = last.seconds + (total - sum)
    return if (adjusted > 0) segments.dropLast(1) + last.copy(seconds = adjusted) else segments.dropLast(1)
}

/** A note on the strip: where it sits in time and which timeline entry it is, so a tap can jump to it. */
data class StripMarker(val eventId: String, val atSeconds: Int, val isVoice: Boolean)

/** Every written note and voice memo that has a readable time, oldest first. */
fun stripMarkers(events: List<TimelineEvent>): List<StripMarker> =
    events.filter { it.type == EventType.NOTE }
        .mapNotNull { e -> parseDurationSeconds(e.timestamp)?.let { StripMarker(e.id, it, e.audioPath != null) } }
        .sortedBy { it.atSeconds }

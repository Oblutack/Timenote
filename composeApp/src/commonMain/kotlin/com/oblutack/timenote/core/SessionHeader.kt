package com.oblutack.timenote.core

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** The two lines above a session's details: when it was, and from what time to what time. */
data class SessionHeader(val dateText: String, val timeRangeText: String) {
    /** "Wed 25 Nov · 6:40 – 7:28 PM" */
    val oneLine: String get() = "$dateText · $timeRangeText"
}

/**
 * A session is saved when it ends, so [createdAtMillis] is its end and the start is that minus focus and breaks. The time
 * is written the way the phone does ([ClockStyle]); the year is added only when it is not [currentYear].
 */
fun sessionHeader(
    createdAtMillis: Long,
    activeSeconds: Int,
    pauseSeconds: Int,
    zone: TimeZone,
    currentYear: Int,
    is24Hour: Boolean = ClockStyle.is24Hour
): SessionHeader {
    val endMillis = createdAtMillis
    val startMillis = endMillis - (activeSeconds + pauseSeconds).coerceAtLeast(0) * 1000L
    val start = Instant.fromEpochMilliseconds(startMillis).toLocalDateTime(zone)
    val end = Instant.fromEpochMilliseconds(endMillis).toLocalDateTime(zone)

    val weekday = start.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)
    val month = start.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)
    val year = if (start.year != currentYear) " ${start.year}" else ""
    val date = "$weekday ${start.dayOfMonth} $month$year"

    val range = clockRange(start.hour * 60 + start.minute, end.hour * 60 + end.minute, sameDay = start.date == end.date, is24Hour = is24Hour)
    return SessionHeader(date, range)
}

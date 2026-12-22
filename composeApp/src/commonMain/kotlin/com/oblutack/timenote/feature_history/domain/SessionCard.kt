package com.oblutack.timenote.feature_history.domain

import com.oblutack.timenote.core.SessionHeader
import com.oblutack.timenote.feature_timer.domain.SessionStrip
import com.oblutack.timenote.feature_timer.domain.buildSessionStrip

/** What the picture of a session shows. The picture itself is drawn by the platform. */
data class SessionCard(
    val title: String,
    /** "Wed 25 Nov · 6:40 – 7:28 PM" */
    val dateLine: String,
    /** "Thesis · writing, deep work", empty when the session has no folder and no tags. */
    val placeLine: String,
    val focus: String,
    val breaks: String,
    val total: String,
    val strip: SessionStrip,
    val rating: Int?,
    val noteCount: Int
)

/** "1 h 05 min", "42 min" or "30 s": short enough for a big number on a card. */
fun cardDuration(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    return when {
        h > 0 -> "$h h ${m.toString().padStart(2, '0')} min"
        m > 0 -> "$m min"
        else -> "$s s"
    }
}

fun buildSessionCard(note: Timenote, folderName: String?, header: SessionHeader): SessionCard {
    val place = listOfNotNull(
        folderName,
        note.tags.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.name }
    ).joinToString(" \u00B7 ")
    val strip = buildSessionStrip(note.timelineEvents, (note.activeSeconds + note.pauseSeconds).toLong(), roundToMinute = false)
    return SessionCard(
        title = note.title.ifBlank { "Untitled Session" },
        dateLine = header.oneLine,
        placeLine = place,
        focus = cardDuration(note.activeSeconds),
        breaks = cardDuration(note.pauseSeconds),
        total = cardDuration(note.activeSeconds + note.pauseSeconds),
        strip = strip,
        rating = note.rating?.takeIf { it > 0 },
        noteCount = strip.noteAtSeconds.size
    )
}

package com.oblutack.timenote.feature_insights.domain

import com.oblutack.timenote.core.linkWordsOnly
import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.NoteLabel
import com.oblutack.timenote.feature_timer.domain.StripKind
import com.oblutack.timenote.feature_timer.domain.buildSessionStrip
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/** The Monday of the week that holds [date]. */
fun weekStartOf(date: LocalDate): LocalDate = date.minus(DatePeriod(days = date.dayOfWeek.isoDayNumber - 1))

/** The day a session counts for: the day it was saved (as the heatmap does). */
fun sessionDay(session: Timenote, zone: TimeZone): LocalDate =
    Instant.fromEpochMilliseconds(session.createdAt).toLocalDateTime(zone).date

/** One line of "where the time went": a folder or a tag, its colour and its share of the week's work. */
data class ShareRow(val label: String, val color: Color?, val seconds: Int)

/** The longest session of the week. */
data class LongSession(val id: String, val title: String, val seconds: Int)

/** A note marked Idea or Blocker, with the session it came from. */
data class MarkedNote(val sessionId: String, val sessionTitle: String, val label: NoteLabel, val text: String)

/** A waypoint starred as a key moment, with the session it came from. */
data class StarredMoment(val sessionId: String, val sessionTitle: String, val text: String, val timestamp: String, val savedAt: Long)

/** The starred waypoints of [sessions], newest session first and in order within a session; at most [limit] when given. */
fun starredMoments(sessions: List<Timenote>, limit: Int = Int.MAX_VALUE): List<StarredMoment> =
    sessions.filter { !it.isDeleted }.sortedByDescending { it.createdAt }.flatMap { s ->
        s.timelineEvents.filter { it.highlighted && it.type == EventType.NOTE }
            .map { StarredMoment(s.id, s.title.ifBlank { "Untitled session" }, noteWords(it.title), it.timestamp, s.createdAt) }
    }.take(limit)

data class WeeklyReview(
    val weekStart: LocalDate,
    val sessionCount: Int,
    val activeSeconds: Int,
    val pauseSeconds: Int,
    /** Work of the week before, for "more or less than last week". */
    val previousActiveSeconds: Int,
    /** Work per day, Monday first. */
    val perDay: List<Int>,
    val byFolder: List<ShareRow>,
    val byTag: List<ShareRow>,
    /** Seconds of work in each clock hour of the day (24 entries). */
    val perHour: List<Int>,
    val longest: LongSession?,
    /** Sessions rated 4 or 5, and sessions with any rating. */
    val highlyRated: Int,
    val rated: Int,
    val markedNotes: List<MarkedNote>,
    /** The key moments (starred waypoints) of the week. */
    val starred: List<StarredMoment> = emptyList()
) {
    val daysWorked: Int get() = perDay.count { it > 0 }
    val isEmpty: Boolean get() = sessionCount == 0

    /** The share of the session time that was work and not break, 0 to 100; null without any time. */
    val focusPercent: Int? get() {
        val total = activeSeconds + pauseSeconds
        return if (total <= 0) null else (activeSeconds * 100L / total).toInt()
    }

    /** The hour with the most work, or null when there was none. */
    val busiestHour: Int? get() = perHour.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }?.index
}

private const val NOTES_SHOWN = 8

/**
 * Everything the weekly review shows, for the week that starts on [weekStart] (a Monday). Deleted sessions do not count.
 * A session belongs to the day it was saved; its work is spread over the clock hours it happened in.
 */
fun weeklyReview(sessions: List<Timenote>, folders: List<ProjectFolder>, weekStart: LocalDate, zone: TimeZone): WeeklyReview {
    val live = sessions.filter { !it.isDeleted }
    val weekEnd = weekStart.plus(DatePeriod(days = 6))
    val previousStart = weekStart.minus(DatePeriod(days = 7))
    val inWeek = live.filter { sessionDay(it, zone) in weekStart..weekEnd }
    val previous = live.filter { sessionDay(it, zone) in previousStart..weekStart.minus(DatePeriod(days = 1)) }

    val perDay = MutableList(7) { 0 }
    inWeek.forEach { perDay[(sessionDay(it, zone).toEpochDays() - weekStart.toEpochDays()).toInt()] += it.activeSeconds }

    val folderById = folders.associateBy { it.id }
    val byFolder = inWeek.filter { it.activeSeconds > 0 }.groupBy { it.folderId }.map { (id, list) ->
        val folder = id?.let { folderById[it] }
        ShareRow(folder?.name ?: "No folder", folder?.color, list.sumOf { it.activeSeconds })
    }.sortedByDescending { it.seconds }

    // a session with two tags counts its time for both
    val byTag = inWeek.filter { it.activeSeconds > 0 }.flatMap { s -> s.tags.map { it to s.activeSeconds } }
        .groupBy({ it.first.id }, { it })
        .map { (_, list) -> ShareRow(list.first().first.name, list.first().first.color, list.sumOf { it.second }) }
        .sortedByDescending { it.seconds }
    val untaggedSeconds = inWeek.filter { it.tags.isEmpty() }.sumOf { it.activeSeconds }

    val perHour = MutableList(24) { 0 }
    inWeek.forEach { addWorkByHour(it, zone, perHour) }

    val longest = inWeek.maxByOrNull { it.activeSeconds }?.takeIf { it.activeSeconds > 0 }
        ?.let { LongSession(it.id, it.title.ifBlank { "Untitled session" }, it.activeSeconds) }

    val ratings = inWeek.mapNotNull { it.rating }
    val marked = inWeek.sortedBy { it.createdAt }.flatMap { s ->
        s.timelineEvents.filter { it.type == EventType.NOTE && (it.label == NoteLabel.IDEA || it.label == NoteLabel.BLOCKER) }
            .map { MarkedNote(s.id, s.title.ifBlank { "Untitled session" }, it.label!!, noteWords(it.title)) }
    }

    return WeeklyReview(
        weekStart = weekStart,
        sessionCount = inWeek.size,
        activeSeconds = inWeek.sumOf { it.activeSeconds },
        pauseSeconds = inWeek.sumOf { it.pauseSeconds },
        previousActiveSeconds = previous.sumOf { it.activeSeconds },
        perDay = perDay,
        byFolder = byFolder,
        byTag = if (untaggedSeconds > 0) byTag + ShareRow("No tag", null, untaggedSeconds) else byTag,
        perHour = perHour,
        longest = longest,
        highlyRated = ratings.count { it >= 4 },
        rated = ratings.size,
        markedNotes = marked.take(NOTES_SHOWN),
        starred = starredMoments(inWeek, NOTES_SHOWN)
    ).let { r -> r.copy(byTag = r.byTag.sortedByDescending { it.seconds }) }
}

/** Adds the work of [session] to the clock hours it happened in (breaks are left out). */
internal fun addWorkByHour(session: Timenote, zone: TimeZone, perHour: MutableList<Int>) {
    val elapsed = session.activeSeconds + session.pauseSeconds
    if (session.activeSeconds <= 0 || elapsed <= 0) return
    val startMillis = session.createdAt - elapsed * 1000L
    val strip = buildSessionStrip(session.timelineEvents, elapsed.toLong(), roundToMinute = false)
    var offset = 0
    strip.segments.forEach { seg ->
        if (seg.kind == StripKind.WORK) spreadOverHours(startMillis + offset * 1000L, seg.seconds, zone, perHour)
        offset += seg.seconds
    }
}

private fun spreadOverHours(fromMillis: Long, seconds: Int, zone: TimeZone, perHour: MutableList<Int>) {
    var at = fromMillis
    var left = seconds
    while (left > 0) {
        val local = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone)
        val intoHour = local.minute * 60 + local.second
        val take = minOf(left, 3600 - intoHour)
        perHour[local.hour] += take
        at += take * 1000L
        left -= take
    }
}

private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

private fun shortDate(date: LocalDate) = "${date.dayOfMonth} ${MONTH_NAMES[date.monthNumber - 1]}"

/** "This week", "Last week", or the dates: "12 Oct – 18 Oct". */
fun weekLabel(weekStart: LocalDate, thisWeekStart: LocalDate): String {
    val weeksBack = (thisWeekStart.toEpochDays() - weekStart.toEpochDays()) / 7
    return when {
        weeksBack == 0 -> "This week"
        weeksBack == 1 -> "Last week"
        else -> "${shortDate(weekStart)} – ${shortDate(weekStart.plus(DatePeriod(days = 6)))}"
    }
}

/** "1 h 20 min more than last week", "less than", or "the same as". Null when there is nothing to compare with (no work the week before). */
fun comparedToBefore(activeSeconds: Int, previousSeconds: Int, previousName: String = "the week before"): String? {
    if (previousSeconds == 0) return null
    val diffMinutes = (activeSeconds - previousSeconds) / 60
    if (diffMinutes == 0) return "The same as $previousName"
    val amount = com.oblutack.timenote.core.humanDuration(kotlin.math.abs(diffMinutes) * 60)
    return if (diffMinutes > 0) "$amount more than $previousName" else "$amount less than $previousName"
}

/** "09:00 – 10:00" (or "9:00 – 10:00 AM") for the hour [hour]. */
fun hourRange(hour: Int): String = com.oblutack.timenote.core.clockRange(hour * 60, (hour + 1) % 24 * 60)

/** A note as it reads: without the "Note: " it is stored with, and a link as its words. */
private fun noteWords(title: String): String = linkWordsOnly(title.removePrefix("Note: "))

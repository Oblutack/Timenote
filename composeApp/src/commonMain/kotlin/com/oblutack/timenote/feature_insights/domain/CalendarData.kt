package com.oblutack.timenote.feature_insights.domain

import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** What the calendar shows is narrowed by one folder and/or one tag (null means all). */
data class CalendarFilter(val folderId: String? = null, val tagId: String? = null) {
    val isActive: Boolean get() = folderId != null || tagId != null
}

/** The live sessions that pass [filter]. */
fun List<Timenote>.matching(filter: CalendarFilter): List<Timenote> = filter { s ->
    !s.isDeleted &&
        (filter.folderId == null || s.folderId == filter.folderId) &&
        (filter.tagId == null || s.tags.any { it.id == filter.tagId })
}

/** Seconds of work per day (a session counts for the day it was saved, as everywhere in Insights). */
fun dayTotals(sessions: List<Timenote>, zone: TimeZone): Map<LocalDate, Int> {
    val totals = mutableMapOf<LocalDate, Int>()
    sessions.forEach { if (it.activeSeconds > 0) totals.merge(sessionDay(it, zone), it.activeSeconds, Int::plus) }
    return totals
}

/** One colour's share of a day, for the small bar in the month view; a null colour is work without a tag. */
data class ColorPart(val color: Color?, val seconds: Int)

/** Per day: the work split by the colour of each session's first tag, biggest part first. */
fun dayColorParts(sessions: List<Timenote>, zone: TimeZone): Map<LocalDate, List<ColorPart>> =
    sessions.filter { it.activeSeconds > 0 }.groupBy { sessionDay(it, zone) }.mapValues { (_, list) ->
        list.groupBy { it.tags.firstOrNull()?.id }.map { (_, group) ->
            ColorPart(group.first().tags.firstOrNull()?.color, group.sumOf { it.activeSeconds })
        }.sortedByDescending { it.seconds }
    }

/** Per day: the work split by the colour of each session's folder, biggest part first; a null colour is work without a folder. */
fun dayFolderColorParts(sessions: List<Timenote>, folders: List<ProjectFolder>, zone: TimeZone): Map<LocalDate, List<ColorPart>> {
    val colorOf = folders.associate { it.id to it.color }
    return sessions.filter { it.activeSeconds > 0 }.groupBy { sessionDay(it, zone) }.mapValues { (_, list) ->
        list.groupBy { it.folderId?.takeIf { id -> id in colorOf } }.map { (id, group) ->
            ColorPart(id?.let { colorOf[it] }, group.sumOf { it.activeSeconds })
        }.sortedByDescending { it.seconds }
    }
}

/** What colours the days of the Year and Month heatmaps. */
enum class HeatmapColorMode(val label: String) {
    TIME("By time"), TAG("By tag"), FOLDER("By folder"), GOAL("By goal")
}

/**
 * How one day is painted: [level] 0 is no work, 1 to 4 the shade; [hue] is the colour that took most of the day (null = the accent);
 * [neutral] means that colour is "no tag / no folder" and the neutral grey is used.
 */
data class DayPaint(val level: Int, val hue: Color? = null, val neutral: Boolean = false) {
    companion object { val None = DayPaint(0) }
}

/**
 * The paint of one day. By time, the shade is the length against the person's own days. By tag or folder, the colour is the one with
 * most seconds in [parts] and the shade is still the length. By goal, a day that reached every daily goal is full and a day with work
 * that did not is half; without any daily goal ([goalMet] null) it falls back to the length.
 */
fun dayPaint(mode: HeatmapColorMode, seconds: Int, limits: List<Int>, parts: List<ColorPart>, goalMet: Boolean?): DayPaint {
    if (seconds <= 0) return DayPaint.None
    val level = intensityLevel(seconds, limits)
    return when (mode) {
        HeatmapColorMode.TIME -> DayPaint(level)
        HeatmapColorMode.TAG, HeatmapColorMode.FOLDER -> parts.firstOrNull()?.let { DayPaint(level, it.color, neutral = it.color == null) } ?: DayPaint(level)
        HeatmapColorMode.GOAL -> when (goalMet) {
            true -> DayPaint(4)
            false -> DayPaint(2)
            null -> DayPaint(level)
        }
    }
}

/** Whether each day with work reached every daily goal; empty when there is no daily goal. Goals count all work, whatever the filter. */
fun dailyGoalResults(goals: List<Goal>, sessions: List<Timenote>, days: Collection<LocalDate>, zone: TimeZone): Map<LocalDate, Boolean> {
    if (goals.none { it.period == GoalPeriod.DAILY }) return emptyMap()
    val live = sessions.filter { !it.isDeleted }
    return days.associateWith { dailyGoalsMet(goals, live, it, zone) ?: false }
}

/** The sessions of one day, the latest first. */
fun sessionsOnDay(sessions: List<Timenote>, day: LocalDate, zone: TimeZone): List<Timenote> =
    sessions.filter { sessionDay(it, zone) == day }.sortedByDescending { it.createdAt }

/**
 * Where the shades change: the quartiles of the person's own days with work, so a light-working person still sees
 * contrast. Three limits make four levels (1 to 4); level 0 is a day without work.
 */
fun intensityLimits(totals: Collection<Int>): List<Int> {
    val values = totals.filter { it > 0 }.sorted()
    if (values.isEmpty()) return listOf(1, 2, 3)
    fun at(p: Double) = values[((values.size - 1) * p).toInt()]
    return listOf(at(0.25), at(0.5), at(0.75))
}

/** 0 for no work, else 1 to 4 against the [limits] of [intensityLimits]. */
fun intensityLevel(seconds: Int, limits: List<Int>): Int = when {
    seconds <= 0 -> 0
    seconds <= limits[0] -> 1
    seconds <= limits[1] -> 2
    seconds <= limits[2] -> 3
    else -> 4
}

/** The weeks (Monday first, seven days each) from the week of [first] to the week of [last]. */
fun weekColumns(first: LocalDate, last: LocalDate): List<List<LocalDate>> {
    val weeks = mutableListOf<List<LocalDate>>()
    var start = weekStartOf(first)
    val end = weekStartOf(last)
    while (start <= end) {
        weeks += (0..6).map { start.plus(DatePeriod(days = it)) }
        start = start.plus(DatePeriod(days = 7))
    }
    return weeks
}

/** How many weeks the year view shows at least: a full year. */
const val YEAR_WEEKS = 53

/** A calendar month as rows of seven (Monday first); days outside the month are null. */
fun monthGrid(year: Int, month: Int): List<List<LocalDate?>> {
    val first = LocalDate(year, month, 1)
    val next = if (month == 12) LocalDate(year + 1, 1, 1) else LocalDate(year, month + 1, 1)
    val days = next.toEpochDays() - first.toEpochDays()
    val cells = MutableList<LocalDate?>(first.dayOfWeek.isoDayNumber - 1) { null }
    for (i in 0 until days) cells += first.plus(DatePeriod(days = i))
    while (cells.size % 7 != 0) cells += null
    return cells.chunked(7)
}

/** A month's total work, the days it counts (the days of the month up to [today]) and the average per such day. */
data class MonthSummary(val totalSeconds: Int, val daysCounted: Int, val averageSeconds: Int, val daysWorked: Int)

fun monthSummary(totals: Map<LocalDate, Int>, year: Int, month: Int, today: LocalDate): MonthSummary {
    val first = LocalDate(year, month, 1)
    val next = if (month == 12) LocalDate(year + 1, 1, 1) else LocalDate(year, month + 1, 1)
    val lastDay = next.minus(DatePeriod(days = 1))
    val counted = when {
        today < first -> 0
        today > lastDay -> (next.toEpochDays() - first.toEpochDays())
        else -> (today.toEpochDays() - first.toEpochDays() + 1)
    }
    val inMonth = totals.filterKeys { it in first..lastDay }
    val total = inMonth.values.sum()
    return MonthSummary(total, counted, if (counted > 0) total / counted else 0, inMonth.count { it.value > 0 })
}

/** The month before or after (year, month) as a pair. */
fun shiftMonth(year: Int, month: Int, by: Int): Pair<Int, Int> {
    val index = year * 12 + (month - 1) + by
    return index.floorDiv(12) to index.mod(12) + 1
}

private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

fun monthName(month: Int): String = MONTHS[month - 1]

/** The shortest length, for a week column of the year view: whole hours from one hour up ("45m", "5h", "38h"). */
fun wholeHours(seconds: Int): String {
    val minutes = seconds.coerceAtLeast(0) / 60
    return if (minutes < 60) shortHours(seconds) else "${(minutes + 30) / 60}h"
}

/** A short length for a small space: "<1m", "45m", "1.5h", "2h", "12h". */
fun shortHours(seconds: Int): String {
    val minutes = seconds.coerceAtLeast(0) / 60
    if (seconds in 1..59) return "<1m"
    if (minutes < 60) return "${minutes}m"
    val tenths = (minutes * 10 + 30) / 60 // hours with one decimal, rounded
    return if (minutes >= 600 || tenths % 10 == 0) "${(tenths + 5) / 10}h" else "${tenths / 10}.${tenths % 10}h"
}

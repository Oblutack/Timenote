package com.oblutack.timenote.feature_history.domain

import com.oblutack.timenote.feature_insights.domain.sessionDay
import com.oblutack.timenote.feature_insights.domain.weekStartOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** How many weeks the per-week chart of a project shows. */
const val PROJECT_WEEKS_SHOWN = 8

/** Everything the folder screen shows about a folder as a project. Deleted sessions do not count. */
data class ProjectStats(
    val sessionCount: Int,
    val totalSeconds: Int,
    val weekSeconds: Int,
    /** When the last session was saved, or null without sessions. */
    val lastActivity: Long?,
    /** Work per week, oldest first, the last entry being the week of today. */
    val perWeek: List<Int>,
    /** Share of the time budget that is used, 0 or more (it can pass 1); null without a budget. */
    val budgetFraction: Double?,
    /** Days until the deadline: negative once it passed; null without a deadline. */
    val daysLeft: Int?
)

fun projectStats(folder: ProjectFolder, sessions: List<Timenote>, today: LocalDate, zone: TimeZone): ProjectStats {
    val mine = sessions.filter { it.folderId == folder.id && !it.isDeleted }
    val total = mine.sumOf { it.activeSeconds }
    val thisWeek = weekStartOf(today)
    val perWeek = MutableList(PROJECT_WEEKS_SHOWN) { 0 }
    var week = 0
    mine.forEach { s ->
        val start = weekStartOf(sessionDay(s, zone))
        val weeksAgo = ((thisWeek.toEpochDays() - start.toEpochDays()) / 7).toInt()
        if (weeksAgo in 0 until PROJECT_WEEKS_SHOWN) perWeek[PROJECT_WEEKS_SHOWN - 1 - weeksAgo] += s.activeSeconds
        if (weeksAgo == 0) week += s.activeSeconds
    }
    return ProjectStats(
        sessionCount = mine.size,
        totalSeconds = total,
        weekSeconds = week,
        lastActivity = mine.maxOfOrNull { it.createdAt },
        perWeek = perWeek,
        budgetFraction = folder.budgetHours?.takeIf { it > 0 }?.let { total / (it * 3600.0) },
        daysLeft = folder.deadlineDay?.let { it - today.toEpochDays().toInt() }
    )
}

/** A deadline note: "due in 5 days", "due today", "3 days overdue". */
fun deadlineText(daysLeft: Int): String = when {
    daysLeft == 0 -> "due today"
    daysLeft == 1 -> "due tomorrow"
    daysLeft > 1 -> "due in $daysLeft days"
    daysLeft == -1 -> "1 day overdue"
    else -> "${-daysLeft} days overdue"
}

/** The folders to offer when picking one for a session: archived ones are left out, except [keep] (the one already chosen). */
fun List<ProjectFolder>.forPicking(keep: String? = null): List<ProjectFolder> = filter { !it.isArchived || it.id == keep }

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** "Tue 22 Dec" for a day number (days since 1970-01-01). */
fun dayNumberLabel(day: Int): String {
    val date = LocalDate.fromEpochDays(day)
    return "${WEEKDAYS[date.dayOfWeek.ordinal]} ${date.dayOfMonth} ${MONTHS[date.monthNumber - 1]}"
}

/** "today", "yesterday" or "5 days ago" for the day of the last session. */
fun lastActivityText(lastMillis: Long, today: LocalDate, zone: TimeZone): String {
    val day = kotlinx.datetime.Instant.fromEpochMilliseconds(lastMillis).toLocalDateTime(zone).date
    val ago = (today.toEpochDays() - day.toEpochDays()).toInt()
    return when {
        ago <= 0 -> "today"
        ago == 1 -> "yesterday"
        else -> "$ago days ago"
    }
}

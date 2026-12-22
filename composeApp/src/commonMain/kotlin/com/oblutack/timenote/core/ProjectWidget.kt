package com.oblutack.timenote.core

import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.deadlineText
import com.oblutack.timenote.feature_history.domain.projectStats
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

private const val START_FOLDER_PREFIX = "start_folder:"

/** What the app is asked to open when the Start button of a Project widget is tapped: the timer, started in folder [id]. */
fun startFolderRoute(id: String): String = START_FOLDER_PREFIX + id

/** The folder id inside a start-folder route, or null when [route] is something else. */
fun startedFolderId(route: String?): String? =
    route?.takeIf { it.startsWith(START_FOLDER_PREFIX) }?.removePrefix(START_FOLDER_PREFIX)?.takeIf { it.isNotBlank() }

/**
 * What the Project widget shows for one folder: its name, the time put in ("40 h of 120 h" with a budget), a bar (null without a
 * budget) and a line with the share used and the deadline ("33% · due in 5 days").
 */
data class ProjectWidgetView(val name: String, val headline: String, val percent: Int?, val detail: String?)

fun projectWidgetView(folder: ProjectFolder, sessions: List<Timenote>, today: LocalDate, zone: TimeZone): ProjectWidgetView {
    val stats = projectStats(folder, sessions, today, zone)
    val budget = folder.budgetHours?.takeIf { it > 0 }
    val fraction = stats.budgetFraction
    val headline = if (budget != null) "${humanDuration(stats.totalSeconds)} of $budget h" else humanDuration(stats.totalSeconds)
    val parts = buildList {
        if (fraction != null) add(if (fraction > 1.0) "over budget" else "${(fraction * 100).toInt()}%")
        stats.daysLeft?.let { add(deadlineText(it)) }
        if (isEmpty()) add("${humanDuration(stats.weekSeconds)} this week")
    }
    return ProjectWidgetView(
        name = folder.name,
        headline = headline,
        percent = fraction?.let { (it * 100).toInt().coerceIn(0, 100) },
        detail = parts.joinToString(" \u00B7 ").replaceFirstChar { it.uppercase() }
    )
}

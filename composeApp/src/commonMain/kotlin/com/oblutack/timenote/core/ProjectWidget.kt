package com.oblutack.timenote.core

import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.projectStats
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

private const val START_FOLDER_PREFIX = "start_folder:"

/** What the app is asked to open when the Start button of a Project widget is tapped: the timer, started in folder [id]. */
fun startFolderRoute(id: String): String = START_FOLDER_PREFIX + id

/** The folder id inside a start-folder route, or null when [route] is something else. */
fun startedFolderId(route: String?): String? =
    route?.takeIf { it.startsWith(START_FOLDER_PREFIX) }?.removePrefix(START_FOLDER_PREFIX)?.takeIf { it.isNotBlank() }

/** What the Project widget shows for one folder: its name, the time put in, and the time of this week. */
data class ProjectWidgetView(val name: String, val headline: String, val detail: String)

fun projectWidgetView(folder: ProjectFolder, sessions: List<Timenote>, today: LocalDate, zone: TimeZone): ProjectWidgetView {
    val stats = projectStats(folder, sessions, today, zone)
    return ProjectWidgetView(name = folder.name, headline = humanDuration(stats.totalSeconds), detail = "${humanDuration(stats.weekSeconds)} this week")
}

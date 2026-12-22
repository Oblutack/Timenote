package com.oblutack.timenote.core

import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_insights.domain.dayTotals
import com.oblutack.timenote.feature_insights.domain.intensityLevel
import com.oblutack.timenote.feature_insights.domain.intensityLimits
import com.oblutack.timenote.feature_insights.domain.weekStartOf
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** How many weeks the Week widget shows. */
const val WEEK_WIDGET_WEEKS = 8

/** One day of the Week widget's heatmap: [level] 0 (no work) to 4, against the person's own days; [epochDay] opens that day. */
data class WeekCell(val epochDay: Int, val level: Int, val future: Boolean, val today: Boolean)

/**
 * What the home-screen Week widget shows: this week's total, last week's, the best day of the eight weeks, and the heatmap itself
 * ([weeks]: eight columns, oldest first, seven days each, Monday first). Work of a session that is still running is not in until it is saved.
 */
data class WeekWidgetView(
    /** "12 h 30 min". */
    val weekTotal: String,
    /** "Last week: 9 h", or null when there was no work. */
    val lastWeek: String?,
    /** "Best: Tue 14 Oct, 6 h 10 min", or null when there is no work at all in the eight weeks. */
    val bestDay: String?,
    val weeks: List<List<WeekCell>>,
)

private val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

fun weekWidgetView(sessions: List<Timenote>, today: LocalDate, zone: TimeZone): WeekWidgetView {
    val live = sessions.filter { !it.isDeleted && it.deletedAt == null }
    val totals = dayTotals(live, zone)
    val limits = intensityLimits(totals.values)

    val thisMonday = weekStartOf(today)
    val firstMonday = thisMonday.minus(DatePeriod(days = 7 * (WEEK_WIDGET_WEEKS - 1)))
    val weeks = (0 until WEEK_WIDGET_WEEKS).map { w ->
        (0..6).map { d ->
            val date = firstMonday.plus(DatePeriod(days = 7 * w + d))
            WeekCell(date.toEpochDays(), intensityLevel(totals[date] ?: 0, limits), future = date > today, today = date == today)
        }
    }

    fun weekSeconds(monday: LocalDate) = (0..6).sumOf { totals[monday.plus(DatePeriod(days = it))] ?: 0 }
    val thisWeek = weekSeconds(thisMonday)
    val lastWeek = weekSeconds(thisMonday.minus(DatePeriod(days = 7)))

    val best = totals.filterKeys { it >= firstMonday && it <= today }.maxByOrNull { it.value }?.takeIf { it.value > 0 }
    val bestText = best?.let { (date, seconds) ->
        "Best: ${DAY_NAMES[date.dayOfWeek.ordinal]} ${date.dayOfMonth} ${MONTH_NAMES[date.monthNumber - 1]}, ${humanDuration(seconds)}"
    }
    return WeekWidgetView(humanDuration(thisWeek), if (lastWeek > 0) "Last week: ${humanDuration(lastWeek)}" else null, bestText, weeks)
}

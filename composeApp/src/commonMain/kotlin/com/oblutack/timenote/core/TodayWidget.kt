package com.oblutack.timenote.core

import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_insights.domain.Goal
import com.oblutack.timenote.feature_insights.domain.GoalKind
import com.oblutack.timenote.feature_insights.domain.GoalPeriod
import com.oblutack.timenote.feature_insights.domain.goalAmount
import com.oblutack.timenote.feature_insights.domain.goalProgress
import com.oblutack.timenote.feature_insights.domain.sessionDay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/**
 * What the home-screen Today widget shows: the work saved today, how far the daily goal is (when there is one), the streak, and
 * the button that starts or pauses the session. Work of a session that is still running is not in the total until it is saved.
 */
data class TodayWidgetView(
    /** "3 h 22 min". */
    val total: String,
    /** "Goal: 2 h of 4 h", "Goal reached", or null without a daily goal. */
    val goalLine: String?,
    /** 0 to 100 for the goal bar, null without a daily goal. */
    val goalPercent: Int?,
    /** "11-day streak", or null when there is none. */
    val streak: String?,
    /** What the main button does: the same Start / Pause / Resume as the Session widget. */
    val mode: WidgetMode,
    val primary: String,
)

/** The daily goal the widget follows: the one for all work if there is one, otherwise the first daily goal. */
fun widgetGoal(goals: List<Goal>): Goal? {
    val daily = goals.filter { it.period == GoalPeriod.DAILY }
    return daily.firstOrNull { it.kind == GoalKind.ALL } ?: daily.firstOrNull()
}

fun todayWidgetView(
    sessions: List<Timenote>,
    goals: List<Goal>,
    rules: StreakRules,
    today: LocalDate,
    zone: TimeZone,
    running: Boolean,
    paused: Boolean,
): TodayWidgetView {
    val live = sessions.filter { !it.isDeleted && it.deletedAt == null }
    val perDay = live.groupBy { sessionDay(it, zone) }.mapValues { (_, list) -> list.sumOf { it.activeSeconds } }
    val totalSeconds = perDay[today] ?: 0

    val goal = widgetGoal(goals)
    val progress = goal?.let { goalProgress(it, live, today, zone) }
    val goalLine = progress?.let { if (it.reached) "Goal reached" else "Goal: ${humanDuration(it.doneSeconds)} of ${goalAmount(it.goal.targetMinutes)}" }
    val percent = progress?.let { (it.fraction * 100).toInt() }

    val current = streaksWithRules(perDay, rules, today).first
    val streak = if (current >= 1) "$current-day streak" else null

    val button = widgetView(running, paused, null, null)
    return TodayWidgetView(humanDuration(totalSeconds), goalLine, percent, streak, button.mode, button.primary)
}

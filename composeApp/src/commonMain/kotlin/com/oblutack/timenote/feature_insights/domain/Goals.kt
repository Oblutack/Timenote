package com.oblutack.timenote.feature_insights.domain

import com.oblutack.timenote.feature_history.domain.Timenote
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

enum class GoalKind { ALL, FOLDER, TAG }
enum class GoalPeriod { DAILY, WEEKLY }

/** A time goal: [targetMinutes] of work per [period], counting all work, one folder or one tag ([targetId]). */
data class Goal(
    val id: String,
    val kind: GoalKind,
    val targetId: String?,
    val period: GoalPeriod,
    val targetMinutes: Int,
    val createdAt: Long
)

/** How far a goal is: the seconds done in the current day or week against its target. */
data class GoalProgress(val goal: Goal, val doneSeconds: Int) {
    val targetSeconds: Int get() = goal.targetMinutes * 60
    val fraction: Float get() = if (targetSeconds <= 0) 0f else (doneSeconds.toFloat() / targetSeconds).coerceIn(0f, 1f)
    val reached: Boolean get() = targetSeconds > 0 && doneSeconds >= targetSeconds
}

/** Whether work in this folder with these tags counts for [goal]. */
fun goalCounts(goal: Goal, folderId: String?, tagIds: Collection<String>): Boolean = when (goal.kind) {
    GoalKind.ALL -> true
    GoalKind.FOLDER -> goal.targetId != null && goal.targetId == folderId
    GoalKind.TAG -> goal.targetId != null && goal.targetId in tagIds
}

private fun inPeriod(goal: Goal, day: LocalDate, today: LocalDate): Boolean = when (goal.period) {
    GoalPeriod.DAILY -> day == today
    GoalPeriod.WEEKLY -> weekStartOf(day) == weekStartOf(today)
}

/** The progress of [goal] today (daily) or this week (weekly); [extraSeconds] is a session that is still running. */
fun goalProgress(goal: Goal, sessions: List<Timenote>, today: LocalDate, zone: TimeZone, extraSeconds: Int = 0): GoalProgress {
    val done = sessions.asSequence()
        .filter { !it.isDeleted && inPeriod(goal, sessionDay(it, zone), today) && goalCounts(goal, it.folderId, it.tags.map { t -> t.id }) }
        .sumOf { it.activeSeconds }
    return GoalProgress(goal, done + extraSeconds)
}

/** The goals that the running (or about to start) work counts for. */
fun goalsForWork(goals: List<Goal>, folderId: String?, tagIds: Collection<String>): List<Goal> =
    goals.filter { goalCounts(it, folderId, tagIds) }

/**
 * Did [day] reach every daily goal? Null when there is no daily goal at all, so a day is only marked when there was something
 * to reach.
 */
fun dailyGoalsMet(goals: List<Goal>, sessions: List<Timenote>, day: LocalDate, zone: TimeZone): Boolean? {
    val daily = goals.filter { it.period == GoalPeriod.DAILY }
    if (daily.isEmpty()) return null
    return daily.all { goalProgress(it, sessions, day, zone).reached }
}

/** "30 min", "2 h" or "1 h 30 min". */
fun goalAmount(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/** The words for a goal: what it counts and how often, e.g. "Thesis · 10 h a week". [nameOf] resolves a folder or tag id. */
fun goalLabel(goal: Goal, nameOf: (GoalKind, String) -> String?): String {
    val target = when (goal.kind) {
        GoalKind.ALL -> "All work"
        else -> goal.targetId?.let { nameOf(goal.kind, it) } ?: if (goal.kind == GoalKind.FOLDER) "A folder that is gone" else "A tag that is gone"
    }
    return "$target · ${goalAmount(goal.targetMinutes)} a ${if (goal.period == GoalPeriod.DAILY) "day" else "week"}"
}

/** Sensible bounds for the amount in the editor. */
const val GOAL_MIN_MINUTES = 5
const val GOAL_MAX_DAILY_MINUTES = 16 * 60
const val GOAL_MAX_WEEKLY_MINUTES = 100 * 60
fun goalMaxMinutes(period: GoalPeriod): Int = if (period == GoalPeriod.DAILY) GOAL_MAX_DAILY_MINUTES else GOAL_MAX_WEEKLY_MINUTES

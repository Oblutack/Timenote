package com.oblutack.timenote.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * The reminders, all off until the person turns them on. Times are minutes after midnight. The weekly review is on Sunday.
 * Quiet hours silence every reminder: one that falls inside them is skipped, not moved.
 */
data class ReminderSettings(
    val streakOn: Boolean = false,
    val streakMinute: Int = 20 * 60,
    val weeklyOn: Boolean = false,
    val weeklyMinute: Int = 18 * 60,
    val shutdownOn: Boolean = false,
    val shutdownMinute: Int = 21 * 60,
    val nextUpOn: Boolean = false,
    val nextUpMinute: Int = 9 * 60,
    val quietOn: Boolean = false,
    val quietStartMinute: Int = 22 * 60,
    val quietEndMinute: Int = 8 * 60
) {
    val anyOn: Boolean get() = streakOn || weeklyOn || shutdownOn || nextUpOn
}

enum class ReminderKind { STREAK, WEEKLY, SHUTDOWN, NEXT_UP }

/** A reminder that is due at [atMillis]. */
data class ReminderDue(val kind: ReminderKind, val atMillis: Long)

/** A reminder this much later than planned (the phone was off) is dropped: it would no longer be true. */
const val REMINDER_MAX_LATE_MILLIS = 2 * 60 * 60 * 1000L

const val MINUTES_PER_DAY = 24 * 60

/** Whether [minuteOfDay] is inside the quiet hours (which may run over midnight, like 22:00 to 08:00). */
fun inQuietHours(minuteOfDay: Int, settings: ReminderSettings): Boolean {
    if (!settings.quietOn || settings.quietStartMinute == settings.quietEndMinute) return false
    val start = settings.quietStartMinute
    val end = settings.quietEndMinute
    return if (start < end) minuteOfDay in start until end else minuteOfDay >= start || minuteOfDay < end
}

private fun momentOf(date: LocalDate, minute: Int, zone: TimeZone): Long =
    LocalDateTime(date.year, date.monthNumber, date.dayOfMonth, minute / 60, minute % 60).toInstant(zone).toEpochMilliseconds()

/**
 * The next reminder after [nowMillis] among the switched-on ones, skipping times inside quiet hours; null when none is on or
 * none falls in the next two weeks.
 */
fun nextReminder(settings: ReminderSettings, nowMillis: Long, zone: TimeZone): ReminderDue? {
    val today = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone).date
    fun firstOf(kind: ReminderKind, minute: Int): ReminderDue? {
        for (offset in 0..14) {
            val date = today.plus(DatePeriod(days = offset))
            if (kind == ReminderKind.WEEKLY && date.dayOfWeek != DayOfWeek.SUNDAY) continue
            val at = momentOf(date, minute, zone)
            if (at <= nowMillis || inQuietHours(minute, settings)) continue
            return ReminderDue(kind, at)
        }
        return null
    }
    return listOfNotNull(
        if (settings.streakOn) firstOf(ReminderKind.STREAK, settings.streakMinute) else null,
        if (settings.weeklyOn) firstOf(ReminderKind.WEEKLY, settings.weeklyMinute) else null,
        if (settings.shutdownOn) firstOf(ReminderKind.SHUTDOWN, settings.shutdownMinute) else null,
        if (settings.nextUpOn) firstOf(ReminderKind.NEXT_UP, settings.nextUpMinute) else null
    ).minByOrNull { it.atMillis }
}

private fun dayWord(n: Int) = if (n == 1) "day" else "days"

private fun amount(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/**
 * "No session yet today. Your streak is 11 days." when today could still break a streak: it is not a rest day, today's work is
 * short of what counts, and the streak up to yesterday is at least a day. Null otherwise.
 */
fun streakReminderText(secondsPerDay: Map<LocalDate, Int>, rules: StreakRules, today: LocalDate): String? {
    if (today.dayOfWeek in rules.restDays) return null
    val needed = maxOf(1, rules.minMinutes * 60)
    val done = secondsPerDay[today] ?: 0
    if (done >= needed) return null
    val current = streaksWithRules(secondsPerDay, rules, today).first
    if (current < 1) return null
    val streak = "Your streak is $current ${dayWord(current)}."
    return if (done == 0) "No session yet today. $streak"
    else "$streak ${amount((needed - done + 59) / 60)} more today keeps it going."
}

/** The time worked at [createdAt] (the end of the session), for the weekly text. */
data class WorkedSpan(val createdAt: Long, val activeSeconds: Int)

/** "Your week is ready: 9 h 30 min in 12 sessions." for the week (Monday to Sunday) that [today] is in; null when nothing was recorded. */
fun weeklyReminderText(spans: List<WorkedSpan>, today: LocalDate, zone: TimeZone): String? {
    val monday = today.minus(DatePeriod(days = today.dayOfWeek.isoDayNumber - 1))
    val sunday = monday.plus(DatePeriod(days = 6))
    val inWeek = spans.filter {
        val day = Instant.fromEpochMilliseconds(it.createdAt).toLocalDateTime(zone).date
        day in monday..sunday
    }
    if (inWeek.isEmpty()) return null
    val minutes = inWeek.sumOf { it.activeSeconds } / 60
    return "Your week is ready: ${amount(minutes)} in ${inWeek.size} ${if (inWeek.size == 1) "session" else "sessions"}. Open Insights for the review."
}

private const val START_PLAN_PREFIX = "start_plan:"

/** What the app is asked to open when Start is tapped on the "Next up" reminder: the timer, started with the session planned for [day] (days since 1970). */
fun startPlanRoute(day: Int): String = START_PLAN_PREFIX + day

/** The day inside a start-plan route, or null when [route] is something else. */
fun startedPlanDay(route: String?): Int? = route?.takeIf { it.startsWith(START_PLAN_PREFIX) }?.removePrefix(START_PLAN_PREFIX)?.toIntOrNull()

/**
 * The text of the "Next up" reminder: the session planned for today. Null when nothing is planned, or when work was already
 * recorded today (the plan is then no longer "next").
 */
fun nextUpReminderText(planTitle: String?, workedToday: Boolean): String? {
    val title = planTitle?.trim().orEmpty()
    if (title.isEmpty() || workedToday) return null
    return title
}

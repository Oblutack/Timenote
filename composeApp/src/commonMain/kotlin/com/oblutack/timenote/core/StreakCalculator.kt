package com.oblutack.timenote.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Returns (currentStreak, bestStreak) in days for the given set of active dates.
 * The current streak stays alive if the last active day is today or yesterday.
 */
fun calculateStreaks(activeDates: Set<LocalDate>, today: LocalDate): Pair<Int, Int> {
    if (activeDates.isEmpty()) return Pair(0, 0)

    val oneDay = DatePeriod(days = 1)

    var best = 0
    var run = 0
    var previous: LocalDate? = null
    activeDates.sorted().forEach { date ->
        val prev = previous
        run = if (prev != null && prev.plus(oneDay) == date) run + 1 else 1
        if (run > best) best = run
        previous = date
    }

    val yesterday = today.minus(oneDay)
    var cursor = when {
        today in activeDates -> today
        yesterday in activeDates -> yesterday
        else -> return Pair(0, best)
    }
    var current = 0
    while (cursor in activeDates) {
        current++
        cursor = cursor.minus(oneDay)
    }
    return Pair(current, best)
}

/** The least work of a day that counts, until the person chooses: a session of a few seconds by accident is not a day of work. */
const val DEFAULT_STREAK_MINUTES = 5

/** What counts as a streak day: the least work in a day (0 = any session) and the weekdays that never break a streak. */
data class StreakRules(val minMinutes: Int = DEFAULT_STREAK_MINUTES, val restDays: Set<DayOfWeek> = emptySet())

/** Rest days are stored as ISO day numbers (1 = Monday ... 7 = Sunday). */
fun restDaysFromNumbers(numbers: Collection<Int>): Set<DayOfWeek> = numbers.filter { it in 1..7 }.map { DayOfWeek(it) }.toSet()

/**
 * Streaks from the seconds worked per day. A day counts when it reaches the minimum (any work when 0). A rest day without
 * work neither counts nor breaks the streak; a run of nothing but rest days is not a streak.
 */
fun streaksWithRules(secondsPerDay: Map<LocalDate, Int>, rules: StreakRules, today: LocalDate): Pair<Int, Int> {
    val needed = maxOf(1, rules.minMinutes * 60)
    val active = secondsPerDay.filterValues { it >= needed }.keys
    if (active.isEmpty()) return Pair(0, 0)
    if (rules.restDays.isEmpty()) return calculateStreaks(active, today)

    val oneDay = DatePeriod(days = 1)
    val first = active.min()
    val last = active.max()

    var best = 0
    var run = 0
    var day = first
    while (day <= last) {
        when {
            day in active -> { run++; if (run > best) best = run }
            day.dayOfWeek in rules.restDays -> Unit
            else -> run = 0
        }
        day = day.plus(oneDay)
    }

    var cursor = if (today in active) today else today.minus(oneDay)
    var current = 0
    while (cursor >= first) {
        if (cursor in active) current++
        else if (cursor.dayOfWeek !in rules.restDays) break
        cursor = cursor.minus(oneDay)
    }
    return Pair(current, best)
}

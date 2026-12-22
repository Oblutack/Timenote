package com.oblutack.timenote.core

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class StreakCalculatorTest {
    private val today = LocalDate(2026, 3, 10)
    private fun d(day: Int) = LocalDate(2026, 3, day)

    @Test fun noActivity() = assertEquals(Pair(0, 0), calculateStreaks(emptySet(), today))

    @Test fun onlyToday() = assertEquals(Pair(1, 1), calculateStreaks(setOf(d(10)), today))

    @Test fun streakIncludingToday() =
        assertEquals(Pair(3, 3), calculateStreaks(setOf(d(8), d(9), d(10)), today))

    @Test fun streakStaysAliveWhenLastActiveWasYesterday() =
        assertEquals(Pair(2, 2), calculateStreaks(setOf(d(8), d(9)), today))

    @Test fun streakBrokenAfterTwoIdleDaysKeepsBest() =
        assertEquals(Pair(0, 3), calculateStreaks(setOf(d(5), d(6), d(7)), today))

    @Test fun bestStreakCanBeOlderThanCurrent() =
        assertEquals(Pair(2, 4), calculateStreaks(setOf(d(1), d(2), d(3), d(4), d(9), d(10)), today))

    @Test fun streakCrossesMonthBoundary() =
        assertEquals(Pair(3, 3), calculateStreaks(
            setOf(LocalDate(2026, 2, 27), LocalDate(2026, 2, 28), LocalDate(2026, 3, 1)),
            LocalDate(2026, 3, 1)
        ))

    // 2026-03-10 is a Tuesday: 6 Fri, 7 Sat, 8 Sun, 9 Mon
    private val weekend = StreakRules(restDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
    private fun secs(vararg days: Pair<Int, Int>) = days.associate { (day, minutes) -> d(day) to minutes * 60 }

    @Test fun defaultRulesMatchThePlainStreak() =
        assertEquals(Pair(2, 2), streaksWithRules(secs(9 to 5, 10 to 5), StreakRules(), today))

    @Test fun aDayBelowTheMinimumDoesNotCount() {
        val rules = StreakRules(minMinutes = 15)
        assertEquals(Pair(1, 1), streaksWithRules(secs(8 to 20, 9 to 10, 10 to 30), rules, today))
    }

    @Test fun restDaysDoNotBreakAStreakOrCountInIt() {
        val worked = secs(6 to 30, 9 to 30, 10 to 30)
        assertEquals(Pair(2, 2), streaksWithRules(worked, StreakRules(), today))
        assertEquals(Pair(3, 3), streaksWithRules(worked, weekend, today))
    }

    @Test fun aWorkedRestDayStillCounts() {
        assertEquals(Pair(4, 4), streaksWithRules(secs(6 to 30, 7 to 30, 9 to 30, 10 to 30), weekend, today))
    }

    @Test fun aMissedWorkingDayStillBreaksTheStreak() {
        // 5 Thu worked, 6 Fri missed, 9 Mon and 10 Tue worked
        assertEquals(Pair(2, 2), streaksWithRules(secs(5 to 30, 9 to 30, 10 to 30), weekend, today))
    }

    @Test fun todayWithoutWorkKeepsTheStreakAliveYesterdayStartsIt() {
        assertEquals(Pair(2, 2), streaksWithRules(secs(8 to 30, 9 to 30), StreakRules(), today))
        // today is a Sunday (rest day) and nothing was done yet; Friday's work carries on
        assertEquals(Pair(1, 1), streaksWithRules(secs(6 to 30), weekend, d(8)))
    }

    @Test fun twoMissedWorkingDaysEndTheCurrentStreak() {
        assertEquals(Pair(0, 2), streaksWithRules(secs(3 to 30, 4 to 30), weekend, today))
    }

    @Test fun everyDayAsRestDayNeverLoopsForever() {
        val all = StreakRules(restDays = DayOfWeek.entries.toSet())
        assertEquals(Pair(1, 1), streaksWithRules(secs(10 to 30), all, today))
        assertEquals(Pair(0, 0), streaksWithRules(emptyMap(), all, today))
    }

    @Test fun restDaysComeFromIsoNumbers() =
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), restDaysFromNumbers(listOf(1, 7, 9, 0)))

    @Test fun byDefaultAFewSecondsAreNotADayOfWork() {
        val today = LocalDate(2026, 10, 10)
        assertEquals(Pair(0, 0), streaksWithRules(mapOf(today to 15), StreakRules(), today))
        assertEquals(Pair(1, 1), streaksWithRules(mapOf(today to 5 * 60), StreakRules(), today))
        assertEquals(Pair(1, 1), streaksWithRules(mapOf(today to 15), StreakRules(minMinutes = 0), today), "Any session can still be chosen")
    }
}

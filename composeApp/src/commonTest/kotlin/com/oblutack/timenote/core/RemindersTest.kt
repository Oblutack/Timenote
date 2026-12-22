package com.oblutack.timenote.core

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemindersTest {
    private val zone = TimeZone.UTC
    private fun at(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0) = LocalDateTime(y, m, d, h, min).toInstant(zone).toEpochMilliseconds()
    // 2026-11-25 is a Wednesday, 2026-11-29 a Sunday
    private val wed = LocalDate(2026, 11, 25)

    @Test fun nothingIsDueWhenAllAreOff() {
        assertNull(nextReminder(ReminderSettings(), at(2026, 11, 25), zone))
    }

    @Test fun streakIsDueTodayOrTomorrowAtItsTime() {
        val s = ReminderSettings(streakOn = true, streakMinute = 20 * 60)
        assertEquals(ReminderDue(ReminderKind.STREAK, at(2026, 11, 25, 20)), nextReminder(s, at(2026, 11, 25, 9), zone))
        assertEquals(ReminderDue(ReminderKind.STREAK, at(2026, 11, 26, 20)), nextReminder(s, at(2026, 11, 25, 21), zone))
        assertEquals(ReminderDue(ReminderKind.STREAK, at(2026, 11, 26, 20)), nextReminder(s, at(2026, 11, 25, 20), zone)) // exactly now is past
    }

    @Test fun weeklyIsOnSundayAndTheEarlierOfTwoWins() {
        val s = ReminderSettings(weeklyOn = true, weeklyMinute = 18 * 60, streakOn = true, streakMinute = 20 * 60)
        assertEquals(ReminderDue(ReminderKind.STREAK, at(2026, 11, 25, 20)), nextReminder(s, at(2026, 11, 25, 9), zone))
        assertEquals(ReminderDue(ReminderKind.WEEKLY, at(2026, 11, 29, 18)), nextReminder(s.copy(streakOn = false), at(2026, 11, 25, 9), zone))
        assertEquals(ReminderDue(ReminderKind.WEEKLY, at(2026, 11, 29, 18)), nextReminder(s, at(2026, 11, 29, 9), zone))
    }

    @Test fun quietHoursSkipAReminderInsideThem() {
        val overnight = ReminderSettings(quietOn = true, quietStartMinute = 22 * 60, quietEndMinute = 8 * 60)
        assertTrue(inQuietHours(23 * 60, overnight)); assertTrue(inQuietHours(7 * 60 + 59, overnight))
        assertFalse(inQuietHours(8 * 60, overnight)); assertFalse(inQuietHours(21 * 60 + 59, overnight))
        assertFalse(inQuietHours(23 * 60, overnight.copy(quietOn = false)))
        val daytime = overnight.copy(quietStartMinute = 13 * 60, quietEndMinute = 15 * 60)
        assertTrue(inQuietHours(14 * 60, daytime)); assertFalse(inQuietHours(15 * 60, daytime))
        // a reminder at 23:00 never comes while 22:00 to 08:00 is quiet
        assertNull(nextReminder(overnight.copy(streakOn = true, streakMinute = 23 * 60), at(2026, 11, 25, 9), zone))
    }

    private fun day(d: LocalDate, minutes: Int) = d to minutes * 60

    @Test fun streakTextOnlyWhenTodayCouldBreakIt() {
        val yesterday = LocalDate(2026, 11, 24); val before = LocalDate(2026, 11, 23)
        val run = mapOf(day(yesterday, 40), day(before, 40))
        assertEquals("No session yet today. Your streak is 2 days.", streakReminderText(run, StreakRules(), wed))
        assertNull(streakReminderText(run + day(wed, 10), StreakRules(), wed))                 // done today
        assertNull(streakReminderText(emptyMap(), StreakRules(), wed))                          // no streak to lose
        assertNull(streakReminderText(mapOf(day(LocalDate(2026, 11, 20), 40)), StreakRules(), wed)) // already broken
        assertNull(streakReminderText(run, StreakRules(restDays = setOf(DayOfWeek.WEDNESDAY)), wed)) // a rest day
        assertEquals("Your streak is 2 days. 20 min more today keeps it going.", streakReminderText(run + day(wed, 10), StreakRules(minMinutes = 30), wed))
        assertEquals("No session yet today. Your streak is 1 day.", streakReminderText(mapOf(day(yesterday, 5)), StreakRules(), wed))
    }

    @Test fun weeklyTextCountsMondayToSunday() {
        val spans = listOf(
            WorkedSpan(at(2026, 11, 23, 10), 90 * 60),  // Monday
            WorkedSpan(at(2026, 11, 28, 10), 30 * 60),  // Saturday
            WorkedSpan(at(2026, 11, 22, 10), 600 * 60)  // the Sunday before: not this week
        )
        assertEquals("Your week is ready: 2 h in 2 sessions. Open Insights for the review.", weeklyReminderText(spans, LocalDate(2026, 11, 29), zone))
        assertNull(weeklyReminderText(emptyList(), LocalDate(2026, 11, 29), zone))
        assertEquals("Your week is ready: 20 min in 1 session. Open Insights for the review.", weeklyReminderText(listOf(WorkedSpan(at(2026, 11, 24), 20 * 60)), LocalDate(2026, 11, 29), zone))
    }

    @Test fun nextUpIsDueAtItsTimeAndCountsAsOn() {
        val s = ReminderSettings(nextUpOn = true, nextUpMinute = 9 * 60)
        assertTrue(s.anyOn)
        assertEquals(ReminderDue(ReminderKind.NEXT_UP, at(2026, 11, 25, 9)), nextReminder(s, at(2026, 11, 25, 7), zone))
        assertEquals(ReminderDue(ReminderKind.NEXT_UP, at(2026, 11, 26, 9)), nextReminder(s, at(2026, 11, 25, 10), zone))
    }

    @Test fun nextUpTextIsThePlanUnlessThereIsNoneOrWorkWasDone() {
        assertEquals("Chapter 3 draft", nextUpReminderText("  Chapter 3 draft ", workedToday = false))
        assertNull(nextUpReminderText(null, workedToday = false))
        assertNull(nextUpReminderText("   ", workedToday = false))
        assertNull(nextUpReminderText("Chapter 3 draft", workedToday = true))
    }

    @Test fun theStartPlanRouteRoundTripsAndIgnoresOtherRoutes() {
        assertEquals(20_450, startedPlanDay(startPlanRoute(20_450)))
        assertNull(startedPlanDay("timer"))
        assertNull(startedPlanDay("start_plan:abc"))
        assertNull(startedPlanDay(null))
    }
}

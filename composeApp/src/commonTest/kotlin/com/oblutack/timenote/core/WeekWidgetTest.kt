package com.oblutack.timenote.core

import com.oblutack.timenote.testutil.testNote
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeekWidgetTest {
    private val zone = TimeZone.UTC
    // Wednesday 22 Dec 2027: a week with Monday 20, Tuesday 21 and today behind it, Thursday to Sunday still to come
    private val today = LocalDate(2027, 12, 22)

    private fun session(day: LocalDate, seconds: Int, id: String = "s${day}-$seconds", deleted: Boolean = false) =
        testNote(id, createdAt = day.atStartOfDayIn(zone).toEpochMilliseconds() + 12 * 3_600_000L, activeSeconds = seconds).copy(isDeleted = deleted)

    @Test fun theGridIsEightWeeksOfSevenDaysMondayFirst() {
        val view = weekWidgetView(emptyList(), today, zone)
        assertEquals(8, view.weeks.size)
        assertTrue(view.weeks.all { it.size == 7 })
        assertEquals(LocalDate(2027, 12, 20).toEpochDays(), view.weeks.last().first().epochDay)
        assertEquals(LocalDate(2027, 12, 20).minusWeeks(7).toEpochDays(), view.weeks.first().first().epochDay)
        assertEquals(LocalDate(2027, 12, 26).toEpochDays(), view.weeks.last().last().epochDay)
    }

    private fun LocalDate.minusWeeks(n: Int) = LocalDate.fromEpochDays(toEpochDays() - 7 * n)

    @Test fun todayAndTheFutureAreMarked() {
        val last = weekWidgetView(emptyList(), today, zone).weeks.last()
        assertEquals(listOf(false, false, false, true, true, true, true), last.map { it.future })
        assertEquals(listOf(false, false, true, false, false, false, false), last.map { it.today })
        assertTrue(weekWidgetView(emptyList(), today, zone).weeks.dropLast(1).flatten().none { it.future || it.today })
    }

    @Test fun noWorkMeansEmptyCellsAndNoLines() {
        val view = weekWidgetView(emptyList(), today, zone)
        assertEquals("0 min", view.weekTotal)
        assertNull(view.lastWeek)
        assertNull(view.bestDay)
        assertTrue(view.weeks.flatten().all { it.level == 0 })
    }

    @Test fun thisWeekAndLastWeekAreSummedMondayToSunday() {
        val sessions = listOf(
            session(LocalDate(2027, 12, 20), 3600),   // Monday this week
            session(LocalDate(2027, 12, 22), 1800),   // today
            session(LocalDate(2027, 12, 19), 7200),   // Sunday of last week
            session(LocalDate(2027, 12, 14), 3600),   // Tuesday of last week
        )
        val view = weekWidgetView(sessions, today, zone)
        assertEquals("1 h 30 min", view.weekTotal)
        assertEquals("Last week: 3 h", view.lastWeek)
    }

    @Test fun theBestDayIsTheLongestOfTheEightWeeks() {
        val sessions = listOf(
            session(LocalDate(2027, 11, 9), 3600, "a"),
            session(LocalDate(2027, 11, 9), 3600, "b"),            // Tuesday 9 Nov: 2 h in two sessions
            session(LocalDate(2027, 12, 21), 5400),                // 1 h 30 min
        )
        assertEquals("Best: Tue 9 Nov, 2 h", weekWidgetView(sessions, today, zone).bestDay)
    }

    @Test fun shadesFollowThePersonsOwnDays() {
        val sessions = listOf(
            session(LocalDate(2027, 12, 20), 600),
            session(LocalDate(2027, 12, 21), 1800),
            session(LocalDate(2027, 12, 22), 7200),
        )
        val last = weekWidgetView(sessions, today, zone).weeks.last()
        assertEquals(0, last[3].level)
        assertTrue(last[0].level in 1..4)
        assertTrue(last[0].level < last[2].level, "a longer day is darker")
        assertEquals(4, last[2].level)
    }

    @Test fun deletedSessionsAndWorkOlderThanEightWeeksAreLeftOut() {
        val sessions = listOf(
            session(LocalDate(2027, 12, 21), 3600, deleted = true),
            session(LocalDate(2027, 10, 1), 7200),
        )
        val view = weekWidgetView(sessions, today, zone)
        assertEquals("0 min", view.weekTotal)
        assertNull(view.bestDay)
        assertFalse(view.weeks.flatten().any { it.epochDay == LocalDate(2027, 10, 1).toEpochDays() })
    }
}

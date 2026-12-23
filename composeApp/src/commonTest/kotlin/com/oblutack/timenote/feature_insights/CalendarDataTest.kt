package com.oblutack.timenote.feature_insights

import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_insights.domain.CalendarFilter
import com.oblutack.timenote.feature_insights.domain.dayColorParts
import com.oblutack.timenote.feature_insights.domain.dayTotals
import com.oblutack.timenote.feature_insights.domain.intensityLevel
import com.oblutack.timenote.feature_insights.domain.intensityLimits
import com.oblutack.timenote.feature_insights.domain.matching
import com.oblutack.timenote.feature_insights.domain.monthGrid
import com.oblutack.timenote.feature_insights.domain.monthSummary
import com.oblutack.timenote.feature_insights.domain.sessionsOnDay
import com.oblutack.timenote.feature_insights.domain.shiftMonth
import com.oblutack.timenote.feature_insights.domain.shortHours
import com.oblutack.timenote.feature_insights.domain.weekColumns
import com.oblutack.timenote.testutil.testNote
import com.oblutack.timenote.testutil.testTag
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalendarDataTest {
    private val zone = TimeZone.UTC

    private fun s(id: String, month: Int, day: Int, minutes: Int, hour: Int = 10, folder: String? = null, tags: List<String> = emptyList(), deleted: Boolean = false): Timenote =
        testNote(id, createdAt = LocalDateTime(2026, month, day, hour, 0).toInstant(zone).toEpochMilliseconds(), activeSeconds = minutes * 60)
            .copy(folderId = folder, tags = tags.map { testTag(it) }, isDeleted = deleted)

    @Test fun dayTotalsAddUpPerDayAndSkipEmptySessions() {
        val totals = dayTotals(listOf(s("a", 10, 12, 30), s("b", 10, 12, 45, hour = 15), s("c", 10, 13, 0)), zone)
        assertEquals(mapOf(LocalDate(2026, 10, 12) to 75 * 60), totals)
    }

    @Test fun theFilterNarrowsByFolderAndTagAndDropsDeleted() {
        val all = listOf(s("a", 10, 12, 10, folder = "f1", tags = listOf("t1")), s("b", 10, 12, 10, folder = "f2", tags = listOf("t1", "t2")), s("c", 10, 12, 10, deleted = true))
        assertEquals(listOf("a", "b"), all.matching(CalendarFilter()).map { it.id })
        assertEquals(listOf("a"), all.matching(CalendarFilter(folderId = "f1")).map { it.id })
        assertEquals(listOf("b"), all.matching(CalendarFilter(tagId = "t2")).map { it.id })
        assertEquals(emptyList(), all.matching(CalendarFilter(folderId = "f1", tagId = "t2")).map { it.id })
    }

    @Test fun aDaysColoursAreSplitByFirstTagBiggestFirst() {
        val parts = dayColorParts(listOf(s("a", 10, 12, 10, tags = listOf("t1")), s("b", 10, 12, 50, tags = listOf("t2")), s("c", 10, 12, 5)), zone)
        val day = parts.getValue(LocalDate(2026, 10, 12))
        assertEquals(listOf(50 * 60, 10 * 60, 5 * 60), day.map { it.seconds })
        assertNull(day.last().color)
    }

    @Test fun sessionsOfADayComeLatestFirst() {
        val list = listOf(s("early", 10, 12, 5, hour = 8), s("late", 10, 12, 5, hour = 17), s("other", 10, 13, 5))
        assertEquals(listOf("late", "early"), sessionsOnDay(list, LocalDate(2026, 10, 12), zone).map { it.id })
    }

    @Test fun shadesScaleToThePersonsOwnDays() {
        val limits = intensityLimits(listOf(600, 1200, 1800, 2400, 0, 0))
        assertEquals(0, intensityLevel(0, limits))
        assertEquals(1, intensityLevel(600, limits))
        assertEquals(4, intensityLevel(2400, limits))
        assertTrue(intensityLevel(1500, limits) in 2..3)
        assertEquals(listOf(1, 2, 3), intensityLimits(emptyList()))
    }

    @Test fun weekColumnsCoverWholeMondayToSundayWeeks() {
        val weeks = weekColumns(LocalDate(2026, 10, 14), LocalDate(2026, 10, 27))
        assertEquals(3, weeks.size)
        assertEquals(LocalDate(2026, 10, 12), weeks.first().first())
        assertEquals(LocalDate(2026, 11, 1), weeks.last().last())
        assertTrue(weeks.all { it.size == 7 })
    }

    @Test fun aMonthGridStartsOnTheRightWeekdayAndPadsWithNulls() {
        val rows = monthGrid(2026, 10) // 1 October 2026 is a Thursday
        assertEquals(List(3) { null }, rows.first().take(3))
        assertEquals(LocalDate(2026, 10, 1), rows.first()[3])
        assertEquals(LocalDate(2026, 10, 31), rows.flatten().filterNotNull().last())
        assertTrue(rows.all { it.size == 7 })
        assertEquals(31, rows.flatten().filterNotNull().size)
    }

    @Test fun februaryInALeapYearHas29Days() {
        assertEquals(29, monthGrid(2028, 2).flatten().filterNotNull().size)
    }

    @Test fun theMonthSummaryAveragesOverDaysSoFar() {
        val totals = mapOf(LocalDate(2026, 10, 2) to 3600, LocalDate(2026, 10, 5) to 7200, LocalDate(2026, 9, 30) to 9999)
        val running = monthSummary(totals, 2026, 10, today = LocalDate(2026, 10, 10))
        assertEquals(10800, running.totalSeconds)
        assertEquals(10, running.daysCounted)
        assertEquals(1080, running.averageSeconds)
        assertEquals(2, running.daysWorked)
        val past = monthSummary(totals, 2026, 9, today = LocalDate(2026, 10, 10))
        assertEquals(30, past.daysCounted)
        assertEquals(0, monthSummary(totals, 2026, 11, today = LocalDate(2026, 10, 10)).daysCounted)
    }

    @Test fun monthsShiftAcrossYears() {
        assertEquals(2027 to 1, shiftMonth(2026, 12, 1))
        assertEquals(2025 to 12, shiftMonth(2026, 1, -1))
        assertEquals(2026 to 10, shiftMonth(2026, 10, 0))
        assertEquals(2025 to 10, shiftMonth(2026, 10, -12))
    }

    @Test fun shortLengthsFitSmallSpaces() {
        assertEquals(listOf("20m", "1h", "5h", "5h", "38h"), listOf(20, 60, 276, 324, 2_270).map { com.oblutack.timenote.feature_insights.domain.wholeHours(it * 60) })
        assertEquals("0m", shortHours(0))
        assertEquals("<1m", shortHours(20))
        assertEquals("45m", shortHours(45 * 60))
        assertEquals("1h", shortHours(60 * 60))
        assertEquals("1.5h", shortHours(90 * 60))
        assertEquals("2h", shortHours(118 * 60))
        assertEquals("9.5h", shortHours(570 * 60))
        assertEquals("12h", shortHours(12 * 3600 + 20 * 60))
    }
}

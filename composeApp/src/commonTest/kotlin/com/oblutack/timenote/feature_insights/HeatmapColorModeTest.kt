package com.oblutack.timenote.feature_insights

import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_insights.domain.ColorPart
import com.oblutack.timenote.feature_insights.domain.DayPaint
import com.oblutack.timenote.feature_insights.domain.Goal
import com.oblutack.timenote.feature_insights.domain.GoalKind
import com.oblutack.timenote.feature_insights.domain.GoalPeriod
import com.oblutack.timenote.feature_insights.domain.HeatmapColorMode
import com.oblutack.timenote.feature_insights.domain.dailyGoalResults
import com.oblutack.timenote.feature_insights.domain.dayFolderColorParts
import com.oblutack.timenote.feature_insights.domain.dayPaint
import com.oblutack.timenote.testutil.testNote
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HeatmapColorModeTest {
    private val limits = listOf(600, 1800, 3600)
    private val red = Color(0xFFE53935)
    private val blue = Color(0xFF1E88E5)
    private val day = LocalDate(2026, 12, 21)
    private val noon = day.toEpochDays() * 86_400_000L + 43_200_000L

    @Test fun aDayWithoutWorkIsNeverPainted() {
        HeatmapColorMode.entries.forEach { assertEquals(DayPaint.None, dayPaint(it, 0, limits, emptyList(), true)) }
    }

    @Test fun byTimeOnlyUsesTheShade() {
        assertEquals(DayPaint(3), dayPaint(HeatmapColorMode.TIME, 2400, limits, listOf(ColorPart(red, 2400)), null))
    }

    @Test fun byTagOrFolderTakesTheBiggestPartsColourAndKeepsTheShade() {
        val parts = listOf(ColorPart(red, 1500), ColorPart(blue, 900))
        assertEquals(DayPaint(3, red), dayPaint(HeatmapColorMode.TAG, 2400, limits, parts, null))
        assertEquals(DayPaint(3, red), dayPaint(HeatmapColorMode.FOLDER, 2400, limits, parts, null))
    }

    @Test fun workWithoutATagOrFolderIsNeutral() {
        val p = dayPaint(HeatmapColorMode.TAG, 700, limits, listOf(ColorPart(null, 700)), null)
        assertTrue(p.neutral)
        assertEquals(2, p.level)
    }

    @Test fun byGoalIsFullWhenMetHalfWhenNotAndTheShadeWithoutGoals() {
        assertEquals(DayPaint(4), dayPaint(HeatmapColorMode.GOAL, 100, limits, emptyList(), true))
        assertEquals(DayPaint(2), dayPaint(HeatmapColorMode.GOAL, 5000, limits, emptyList(), false))
        assertEquals(DayPaint(4), dayPaint(HeatmapColorMode.GOAL, 5000, limits, emptyList(), null))
    }

    @Test fun folderPartsUseTheFolderColourAndUnfiledWorkHasNone() {
        val folder = ProjectFolder(id = "f", name = "F", color = blue, createdAt = 0L)
        val notes = listOf(
            testNote("a", createdAt = noon, activeSeconds = 1000).copy(folderId = "f"),
            testNote("b", createdAt = noon, activeSeconds = 400),
            testNote("c", createdAt = noon, activeSeconds = 300).copy(folderId = "gone")
        )
        val parts = dayFolderColorParts(notes, listOf(folder), TimeZone.UTC)[day]!!
        assertEquals(listOf(ColorPart(blue, 1000), ColorPart(null, 700)), parts)
    }

    @Test fun goalResultsAreEmptyWithoutADailyGoalAndPerDayWithOne() {
        val notes = listOf(testNote("a", createdAt = noon, activeSeconds = 1800))
        val weekly = Goal("w", GoalKind.ALL, null, GoalPeriod.WEEKLY, 60, 0L)
        val daily = Goal("d", GoalKind.ALL, null, GoalPeriod.DAILY, 30, 0L)
        assertTrue(dailyGoalResults(listOf(weekly), notes, listOf(day), TimeZone.UTC).isEmpty())
        assertEquals(mapOf(day to true), dailyGoalResults(listOf(daily), notes, listOf(day), TimeZone.UTC))
        assertEquals(mapOf(day to false), dailyGoalResults(listOf(daily.copy(targetMinutes = 31)), notes, listOf(day), TimeZone.UTC))
    }
}

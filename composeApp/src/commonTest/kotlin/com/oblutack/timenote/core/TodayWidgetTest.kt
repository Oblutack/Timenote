package com.oblutack.timenote.core

import com.oblutack.timenote.feature_insights.domain.Goal
import com.oblutack.timenote.feature_insights.domain.GoalKind
import com.oblutack.timenote.feature_insights.domain.GoalPeriod
import com.oblutack.timenote.testutil.testNote
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TodayWidgetTest {
    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 12, 22)

    private fun at(day: LocalDate, hour: Int = 12) = day.atStartOfDayIn(zone).toEpochMilliseconds() + hour * 3_600_000L
    private fun note(id: String, day: LocalDate, seconds: Int) = testNote(id, createdAt = at(day), activeSeconds = seconds)
    private fun goal(minutes: Int, kind: GoalKind = GoalKind.ALL, period: GoalPeriod = GoalPeriod.DAILY, target: String? = null) =
        Goal("g$minutes$kind$period", kind, target, period, minutes, 0L)

    private fun view(sessions: List<com.oblutack.timenote.feature_history.domain.Timenote>, goals: List<Goal> = emptyList(), running: Boolean = false, paused: Boolean = false) =
        todayWidgetView(sessions, goals, StreakRules(), today, zone, running, paused)

    @Test fun addsUpOnlyTodaysSavedWork() {
        val v = view(listOf(note("a", today, 3_600), note("b", today, 1_320), note("old", LocalDate(2026, 12, 21), 9_999)))
        assertEquals("1 h 22 min", v.total)
    }

    @Test fun anEmptyDayIsZero() = assertEquals("0 min", view(emptyList()).total)

    @Test fun deletedSessionsDoNotCount() {
        val gone = note("x", today, 3_600).copy(isDeleted = true)
        assertEquals("0 min", view(listOf(gone)).total)
    }

    @Test fun noGoalMeansNoGoalLine() {
        val v = view(listOf(note("a", today, 600)))
        assertNull(v.goalLine)
        assertNull(v.goalPercent)
    }

    @Test fun showsHowFarTheDailyGoalIs() {
        val v = view(listOf(note("a", today, 3_600)), listOf(goal(240)))
        assertEquals("Goal: 1 h of 4 h", v.goalLine)
        assertEquals(25, v.goalPercent)
    }

    @Test fun aReachedGoalSaysSo() {
        val v = view(listOf(note("a", today, 7_200)), listOf(goal(60)))
        assertEquals("Goal reached", v.goalLine)
        assertEquals(100, v.goalPercent)
    }

    @Test fun weeklyGoalsAreIgnoredAndTheAllWorkGoalComesFirst() {
        val goals = listOf(goal(600, period = GoalPeriod.WEEKLY), goal(30, kind = GoalKind.FOLDER, target = "f1"), goal(120))
        assertEquals(120, widgetGoal(goals)?.targetMinutes)
        assertEquals(30, widgetGoal(goals.filter { it.kind != GoalKind.ALL })?.targetMinutes)
        assertNull(widgetGoal(listOf(goal(600, period = GoalPeriod.WEEKLY))))
    }

    @Test fun showsTheStreak() {
        val days = (0..2).map { note("d$it", LocalDate(2026, 12, 22 - it), 600) }
        assertEquals("3-day streak", view(days).streak)
        assertNull(view(emptyList()).streak)
    }

    @Test fun theButtonFollowsTheSession() {
        assertEquals("Start", view(emptyList()).primary)
        assertEquals("Pause", view(emptyList(), running = true).primary)
        assertEquals("Resume", view(emptyList(), running = true, paused = true).primary)
        assertEquals(WidgetMode.ON_BREAK, view(emptyList(), running = true, paused = true).mode)
    }
}

package com.oblutack.timenote.feature_insights

import com.oblutack.timenote.data.database.GoalDao
import com.oblutack.timenote.data.database.GoalEntity
import com.oblutack.timenote.data.repository.GoalRepository
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_insights.domain.Goal
import com.oblutack.timenote.feature_insights.domain.GoalKind
import com.oblutack.timenote.feature_insights.domain.GoalPeriod
import com.oblutack.timenote.feature_insights.domain.dailyGoalsMet
import com.oblutack.timenote.feature_insights.domain.goalAmount
import com.oblutack.timenote.feature_insights.domain.goalLabel
import com.oblutack.timenote.feature_insights.domain.goalProgress
import com.oblutack.timenote.feature_insights.domain.goalsForWork
import com.oblutack.timenote.testutil.testNote
import com.oblutack.timenote.testutil.testTag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoalsTest {
    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 10, 14) // a Wednesday

    private fun s(id: String, day: LocalDate, minutes: Int, folder: String? = null, tags: List<String> = emptyList()): Timenote =
        testNote(id, createdAt = LocalDateTime(day.year, day.monthNumber, day.dayOfMonth, 12, 0).toInstant(zone).toEpochMilliseconds(), activeSeconds = minutes * 60)
            .copy(folderId = folder, tags = tags.map { testTag(it) })

    private fun goal(kind: GoalKind = GoalKind.ALL, target: String? = null, period: GoalPeriod = GoalPeriod.DAILY, minutes: Int = 60) =
        Goal("g-$kind-$period-$target", kind, target, period, minutes, 1L)

    @Test fun dailyGoalCountsOnlyToday() {
        val sessions = listOf(s("a", today, 20), s("b", today, 25), s("c", LocalDate(2026, 10, 13), 90))
        val p = goalProgress(goal(), sessions, today, zone)
        assertEquals(45 * 60, p.doneSeconds)
        assertFalse(p.reached)
        assertEquals(0.75f, p.fraction)
    }

    @Test fun weeklyGoalCountsMondayToSunday() {
        val sessions = listOf(s("mon", LocalDate(2026, 10, 12), 30), s("sun-before", LocalDate(2026, 10, 11), 500), s("wed", today, 30))
        val p = goalProgress(goal(period = GoalPeriod.WEEKLY, minutes = 60), sessions, today, zone)
        assertEquals(60 * 60, p.doneSeconds)
        assertTrue(p.reached)
    }

    @Test fun folderAndTagGoalsCountTheirOwnWorkOnly() {
        val sessions = listOf(s("a", today, 30, folder = "thesis"), s("b", today, 40, folder = "gym", tags = listOf("read")), s("c", today, 10, tags = listOf("read")))
        assertEquals(30 * 60, goalProgress(goal(GoalKind.FOLDER, "thesis"), sessions, today, zone).doneSeconds)
        assertEquals(50 * 60, goalProgress(goal(GoalKind.TAG, "read"), sessions, today, zone).doneSeconds)
        assertEquals(80 * 60, goalProgress(goal(), sessions, today, zone).doneSeconds)
    }

    @Test fun aRunningSessionAddsToTheProgressAndDeletedOnesDoNot() {
        val sessions = listOf(s("a", today, 10), s("gone", today, 100).copy(isDeleted = true))
        assertEquals(15 * 60, goalProgress(goal(), sessions, today, zone, extraSeconds = 5 * 60).doneSeconds)
    }

    @Test fun reachedWhenTheTargetIsMetAndFractionStopsAtOne() {
        val p = goalProgress(goal(minutes = 30), listOf(s("a", today, 90)), today, zone)
        assertTrue(p.reached)
        assertEquals(1f, p.fraction)
    }

    @Test fun goalsForWorkPicksTheOnesThatCount() {
        val all = goal()
        val thesis = goal(GoalKind.FOLDER, "thesis")
        val read = goal(GoalKind.TAG, "read")
        assertEquals(listOf(all), goalsForWork(listOf(all, thesis, read), null, emptyList()))
        assertEquals(listOf(all, thesis, read), goalsForWork(listOf(all, thesis, read), "thesis", listOf("read")))
    }

    @Test fun aDayIsMetWhenEveryDailyGoalIsReached() {
        val goals = listOf(goal(minutes = 30), goal(GoalKind.FOLDER, "thesis", minutes = 20), goal(period = GoalPeriod.WEEKLY, minutes = 9999))
        val ok = listOf(s("a", today, 25, folder = "thesis"), s("b", today, 10))
        val notEnough = listOf(s("a", today, 25))
        assertEquals(true, dailyGoalsMet(goals, ok, today, zone))
        assertEquals(false, dailyGoalsMet(goals, notEnough, today, zone))
        assertNull(dailyGoalsMet(listOf(goal(period = GoalPeriod.WEEKLY)), ok, today, zone))
        assertNull(dailyGoalsMet(emptyList(), ok, today, zone))
    }

    @Test fun amountsAndLabelsReadWell() {
        assertEquals("30 min", goalAmount(30))
        assertEquals("2 h", goalAmount(120))
        assertEquals("1 h 30 min", goalAmount(90))
        val names = { kind: GoalKind, id: String -> if (kind == GoalKind.FOLDER && id == "thesis") "Thesis" else null }
        assertEquals("All work · 2 h a day", goalLabel(goal(minutes = 120), names))
        assertEquals("Thesis · 10 h a week", goalLabel(goal(GoalKind.FOLDER, "thesis", GoalPeriod.WEEKLY, 600), names))
        assertEquals("A folder that is gone · 1 h a day", goalLabel(goal(GoalKind.FOLDER, "removed"), names))
    }

    @Test fun theRepositorySavesReadsAndDeletes() = runTest {
        val dao = object : GoalDao {
            val rows = MutableStateFlow<List<GoalEntity>>(emptyList())
            override fun observeGoals() = rows
            override suspend fun upsert(goal: GoalEntity) { rows.value = rows.value.filter { it.id != goal.id } + goal }
            override suspend fun delete(id: String) { rows.value = rows.value.filter { it.id != id } }
        }
        val repo = GoalRepository(dao)
        val g = goal(GoalKind.TAG, "read", GoalPeriod.WEEKLY, 300)
        repo.save(g)
        assertEquals(listOf(g), repo.goals.first())
        repo.save(g.copy(targetMinutes = 400))
        assertEquals(400, repo.goals.first().single().targetMinutes)
        // a row written by a newer version with a kind this one does not know is skipped, not a crash
        dao.upsert(GoalEntity("future", "STREAK", null, "DAILY", 10, 2L))
        assertEquals(1, repo.goals.first().size)
        repo.delete(g.id)
        assertTrue(repo.goals.first().isEmpty())
    }
}

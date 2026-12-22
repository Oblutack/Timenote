package com.oblutack.timenote.feature_insights

import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_insights.domain.MIN_ENERGY_FOR_TRENDS
import com.oblutack.timenote.feature_insights.domain.MIN_RATED_FOR_TRENDS
import com.oblutack.timenote.feature_insights.domain.energyTrends
import com.oblutack.timenote.feature_insights.domain.milestones
import com.oblutack.timenote.feature_insights.domain.onThisDay
import com.oblutack.timenote.feature_insights.domain.ratingTrends
import com.oblutack.timenote.testutil.testFolder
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

class TrendsTest {
    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 10, 14)

    private fun s(id: String, year: Int, month: Int, day: Int, minutes: Int, hour: Int = 12, rating: Int? = null, folder: String? = null, tags: List<String> = emptyList(), title: String = id): Timenote =
        testNote(id, createdAt = LocalDateTime(year, month, day, hour, 0).toInstant(zone).toEpochMilliseconds(), activeSeconds = minutes * 60, title = title)
            .copy(rating = rating, folderId = folder, tags = tags.map { testTag(it) })

    @Test fun onThisDayFindsEarlierYearsOnTheSameDateOnly() {
        val list = listOf(s("a", 2025, 10, 14, 60), s("b", 2024, 10, 14, 30), s("c", 2025, 10, 15, 60), s("d", 2026, 10, 14, 90), s("e", 2025, 10, 14, 0))
        assertEquals(listOf("a" to 1, "b" to 2), onThisDay(list, today, zone).map { it.session.id to it.yearsAgo })
        assertTrue(onThisDay(list, LocalDate(2026, 3, 3), zone).isEmpty())
    }

    @Test fun noMilestonesWithoutSessions() {
        assertTrue(milestones(emptyList(), emptyList(), today, zone).isEmpty())
    }

    @Test fun milestonesShowOnlyTheHighestStepOfEachKind() {
        val folders = listOf(testFolder("f1", "Thesis"))
        val sessions = (1..60).map { s("n$it", 2026, 9, 1, 120, folder = "f1").copy(createdAt = LocalDateTime(2026, 8, 1, 12, 0).toInstant(zone).toEpochMilliseconds() + it * 86_400_000L) }
        val titles = milestones(sessions, folders, today, zone).map { it.title }
        assertTrue("100 hours in Thesis" in titles, titles.toString())
        assertTrue("100 hours in total" in titles)
        assertTrue("50 sessions" in titles)
        assertTrue("60-day streak" in titles)
        assertTrue("30-day streak" !in titles)
        assertTrue(titles.none { it == "50 hours in Thesis" || it == "25 sessions" })
        assertTrue(titles.first().startsWith("Longest session: 2 h"))
    }

    @Test fun anAbsentOrShortLongestSessionIsNotCelebrated() {
        val titles = milestones(listOf(s("a", 2026, 10, 1, 20)), emptyList(), today, zone).map { it.title }
        assertTrue(titles.none { it.startsWith("Longest") })
    }

    @Test fun ratingTrendsNeedEnoughRatedSessions() {
        val few = (1 until MIN_RATED_FOR_TRENDS).map { s("r$it", 2026, 10, it, 30, rating = 4) }
        assertNull(ratingTrends(few, zone))
        assertNull(ratingTrends(listOf(s("x", 2026, 10, 1, 30)), zone))
    }

    @Test fun ratingTrendsRankBucketsByAverageAndNeedTwoPerBucket() {
        val list = listOf(
            // mornings: started 08:00 (saved 09:00 after 60 min) rated 5, 5; evenings rated 2, 3; afternoon only one session
            s("m1", 2026, 10, 1, 60, hour = 9, rating = 5, tags = listOf("deep")),
            s("m2", 2026, 10, 2, 60, hour = 9, rating = 5, tags = listOf("deep")),
            s("e1", 2026, 10, 3, 20, hour = 20, rating = 2, tags = listOf("admin")),
            s("e2", 2026, 10, 4, 20, hour = 20, rating = 3, tags = listOf("admin")),
            s("a1", 2026, 10, 5, 45, hour = 15, rating = 4)
        )
        val t = ratingTrends(list, zone)!!
        assertEquals(5, t.ratedCount)
        assertEquals(listOf("Mornings", "Evenings"), t.byTimeOfDay.map { it.label })
        assertEquals(5.0, t.byTimeOfDay.first().average)
        assertEquals(listOf("deep", "admin"), t.byTag.map { it.label })
        assertEquals("1 to 2 hours", t.byLength.first().label)
        assertTrue(t.byLength.none { it.label == "30 to 60 min" }, "a single session is not a bucket")
    }

    private fun e(id: String, day: Int, hour: Int, energy: Int?, rating: Int? = null) = s(id, 2026, 10, day, 30, hour = hour, rating = rating).copy(energy = energy)

    @Test fun energyTrendsNeedEnoughSessionsWithAnEnergyLevel() {
        assertNull(energyTrends((1 until MIN_ENERGY_FOR_TRENDS).map { e("x$it", it, 9, 4) }, zone))
        assertNull(energyTrends((1..10).map { e("n$it", it, 9, null) }, zone))
    }

    @Test fun energyTrendsAverageByTimeOfDayAndRelateItToRatings() {
        val list = listOf(
            e("m1", 1, 9, 5, rating = 5), e("m2", 2, 9, 4, rating = 4),     // started 08:30: mornings
            e("n1", 3, 23, 1, rating = 2), e("n2", 4, 23, 2, rating = 3),   // started 22:30: nights
            e("a1", 5, 15, 3, rating = 4)
        )
        val t = energyTrends(list, zone)!!
        assertEquals(5, t.count)
        assertEquals(listOf("Mornings", "Nights"), t.byTimeOfDay.map { it.label }, "best average first, a bucket needs two sessions")
        assertEquals(4.5, t.byTimeOfDay.first().average)
        assertEquals(listOf("Low energy", "High energy"), t.ratingByEnergy.map { it.label }, "low to high; one session is not a bucket")
        assertEquals(2.5, t.ratingByEnergy.first().average)
    }
}

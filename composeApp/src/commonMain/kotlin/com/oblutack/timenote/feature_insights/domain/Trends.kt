package com.oblutack.timenote.feature_insights.domain

import com.oblutack.timenote.core.StreakRules
import com.oblutack.timenote.core.streaksWithRules
import com.oblutack.timenote.core.humanDuration
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

// ---------- On this day (I13) ----------

/** A session saved on this date in an earlier year. */
data class OnThisDay(val yearsAgo: Int, val session: Timenote)

/** The sessions saved on [today]'s month and day in earlier years, the most recent year first. Empty most days. */
fun onThisDay(sessions: List<Timenote>, today: LocalDate, zone: TimeZone): List<OnThisDay> =
    sessions.filter { !it.isDeleted && it.activeSeconds > 0 }.mapNotNull { s ->
        val day = sessionDay(s, zone)
        if (day.year < today.year && day.monthNumber == today.monthNumber && day.dayOfMonth == today.dayOfMonth) OnThisDay(today.year - day.year, s) else null
    }.sortedWith(compareBy<OnThisDay> { it.yearsAgo }.thenByDescending { it.session.activeSeconds })

// ---------- Milestones (I8) ----------

/** A quiet moment worth a line: what it is, and the figure behind it. */
data class Milestone(val title: String, val detail: String? = null)

private val HOUR_STEPS = listOf(10, 25, 50, 100, 250, 500, 1000, 2500, 5000)
private val STREAK_STEPS = listOf(3, 7, 14, 30, 60, 100, 200, 365)
private val SESSION_STEPS = listOf(10, 25, 50, 100, 250, 500, 1000)

/** The highest step in [steps] that [value] has reached, or null. */
internal fun reachedStep(value: Long, steps: List<Int>): Int? = steps.lastOrNull { value >= it }

/**
 * What the person has reached so far: the longest session, the best streak, hours in total and per folder, and the number
 * of sessions. Each family shows only its highest step, so the list stays short.
 */
fun milestones(sessions: List<Timenote>, folders: List<ProjectFolder>, today: LocalDate, zone: TimeZone, rules: StreakRules = StreakRules()): List<Milestone> {
    val live = sessions.filter { !it.isDeleted && it.activeSeconds > 0 }
    if (live.isEmpty()) return emptyList()
    val result = mutableListOf<Milestone>()

    live.maxByOrNull { it.activeSeconds }?.takeIf { it.activeSeconds >= 3600 }?.let {
        result += Milestone("Longest session: ${humanDuration(it.activeSeconds)}", it.title.ifBlank { "Untitled Session" })
    }
    val best = streaksWithRules(live.groupBy { sessionDay(it, zone) }.mapValues { (_, list) -> list.sumOf { it.activeSeconds } }, rules, today).second
    reachedStep(best.toLong(), STREAK_STEPS)?.let { result += Milestone("$it-day streak", "Your best run is $best days") }

    val totalHours = live.sumOf { it.activeSeconds.toLong() } / 3600
    reachedStep(totalHours, HOUR_STEPS)?.let { result += Milestone("$it hours in total", "${humanDuration(live.sumOf { s -> s.activeSeconds })} so far") }
    reachedStep(live.size.toLong(), SESSION_STEPS)?.let { result += Milestone("$it sessions", null) }

    val folderById = folders.filter { !it.isDeleted }.associateBy { it.id }
    live.filter { it.folderId in folderById }.groupBy { it.folderId }.map { (id, list) -> folderById.getValue(id!!) to list.sumOf { it.activeSeconds.toLong() } / 3600 }
        .sortedByDescending { it.second }
        .forEach { (folder, hours) -> reachedStep(hours, HOUR_STEPS)?.let { result += Milestone("$it hours in ${folder.name}", null) } }
    return result
}

// ---------- Focus rating trends (I9) ----------

/** How the sessions in one bucket were rated, 1 to 5 on average. */
data class RatingBucket(val label: String, val average: Double, val count: Int)

/** For each way of looking at the sessions: the buckets, best first. */
data class RatingTrends(val byTimeOfDay: List<RatingBucket>, val byLength: List<RatingBucket>, val byTag: List<RatingBucket>, val ratedCount: Int)

/** Fewest rated sessions before trends are shown, and fewest per bucket. */
const val MIN_RATED_FOR_TRENDS = 5
const val MIN_PER_BUCKET = 2

internal fun timeOfDay(hour: Int): String = when (hour) {
    in 5..11 -> "Mornings"
    in 12..16 -> "Afternoons"
    in 17..21 -> "Evenings"
    else -> "Nights"
}

internal fun lengthBucket(activeSeconds: Int): String = when {
    activeSeconds < 30 * 60 -> "Under 30 min"
    activeSeconds < 60 * 60 -> "30 to 60 min"
    activeSeconds < 120 * 60 -> "1 to 2 hours"
    else -> "Over 2 hours"
}

private fun List<Pair<String, Int>>.toBuckets(): List<RatingBucket> =
    groupBy({ it.first }, { it.second }).map { (label, ratings) -> RatingBucket(label, ratings.average(), ratings.size) }
        .filter { it.count >= MIN_PER_BUCKET }
        .sortedWith(compareByDescending<RatingBucket> { it.average }.thenByDescending { it.count })

/** Which times of day, lengths and tags go with the best-rated sessions; null until enough sessions were rated. */
fun ratingTrends(sessions: List<Timenote>, zone: TimeZone): RatingTrends? {
    val rated = sessions.filter { !it.isDeleted && it.rating != null && it.activeSeconds > 0 }
    if (rated.size < MIN_RATED_FOR_TRENDS) return null
    val byTime = rated.map { s ->
        val startMillis = s.createdAt - (s.activeSeconds + s.pauseSeconds) * 1000L
        timeOfDay(Instant.fromEpochMilliseconds(startMillis).toLocalDateTime(zone).hour) to s.rating!!
    }.toBuckets()
    val byLength = rated.map { lengthBucket(it.activeSeconds) to it.rating!! }.toBuckets()
    val byTag = rated.flatMap { s -> s.tags.map { it.name to s.rating!! } }.toBuckets()
    return RatingTrends(byTime, byLength, byTag, rated.size)
}

// ---------- Energy (I11) ----------

/** Energy at the start by time of day, and how the sessions started at each energy level were rated. */
data class EnergyTrends(val byTimeOfDay: List<RatingBucket>, val ratingByEnergy: List<RatingBucket>, val count: Int)

/** Fewest sessions with an energy level before the energy card shows anything. */
const val MIN_ENERGY_FOR_TRENDS = 5

internal fun energyGroup(level: Int): String = when {
    level <= 2 -> "Low energy"
    level == 3 -> "Okay energy"
    else -> "High energy"
}

/** When the person starts with the most energy, and whether more energy goes with better sessions; null until enough sessions have an energy level. */
fun energyTrends(sessions: List<Timenote>, zone: TimeZone): EnergyTrends? {
    val withEnergy = sessions.filter { !it.isDeleted && it.energy != null && it.activeSeconds > 0 }
    if (withEnergy.size < MIN_ENERGY_FOR_TRENDS) return null
    val byTime = withEnergy.map { s ->
        val startMillis = s.createdAt - (s.activeSeconds + s.pauseSeconds) * 1000L
        timeOfDay(Instant.fromEpochMilliseconds(startMillis).toLocalDateTime(zone).hour) to s.energy!!
    }.toBuckets()
    val byLevel = withEnergy.filter { it.rating != null }.map { energyGroup(it.energy!!) to it.rating!! }.toBuckets()
        .sortedBy { listOf("Low energy", "Okay energy", "High energy").indexOf(it.label) }
    return EnergyTrends(byTime, byLevel, withEnergy.size)
}

package com.oblutack.timenote.feature_history.domain

import com.oblutack.timenote.feature_timer.domain.EventType
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Which days the list shows. */
sealed interface DateFilter {
    data object Any : DateFilter
    data object Today : DateFilter
    data object Last7Days : DateFilter
    data object Last30Days : DateFilter
    data object ThisMonth : DateFilter
    /** One day picked on the heatmap. */
    data class Day(val date: LocalDate) : DateFilter
}

/** Everything the filter bar can narrow the list by (the search words are kept apart). */
data class HistoryFilter(
    val date: DateFilter = DateFilter.Any,
    val folderId: String? = null,
    val tagIds: Set<String> = emptySet(),
    val hasNotes: Boolean = false,
    val hasVoice: Boolean = false,
    val hasBranches: Boolean = false,
    val pinnedOnly: Boolean = false,
    /** Only sessions rated at least this (1 to 5); 0 means any. */
    val minRating: Int = 0,
    /** Only sessions whose intention was kept this way ("Did it?"); null means any. Sessions without an answer never pass. */
    val outcome: IntentionOutcome? = null
) {
    /** True when any filter is on (the search words do not count here). */
    val isActive: Boolean
        get() = date != DateFilter.Any || folderId != null || tagIds.isNotEmpty() || hasNotes || hasVoice || hasBranches || pinnedOnly || minRating > 0 || outcome != null
}

/** The next step of the rating chip: any, then 3 or more stars, 4 or more, 5, and back to any. */
fun nextMinRating(current: Int): Int = when (current) { 0 -> 3; 3 -> 4; 4 -> 5; else -> 0 }

/** The next step of the "Did it" chip: any, then Yes, Partly, No, and back to any. */
fun nextOutcomeFilter(current: IntentionOutcome?): IntentionOutcome? = when (current) {
    null -> IntentionOutcome.YES
    IntentionOutcome.YES -> IntentionOutcome.PARTLY
    IntentionOutcome.PARTLY -> IntentionOutcome.NO
    IntentionOutcome.NO -> null
}

/** The notes a person wrote: not the clock's entries and not the line that says where a branch came from. */
fun noteCountOf(session: Timenote): Int =
    session.timelineEvents.count { it.type == EventType.NOTE && !it.title.startsWith("Branched from:") }

/** A session has a voice memo when one is attached to it or recorded during it. */
fun hasVoice(session: Timenote): Boolean = session.voiceNotes.isNotEmpty() || session.timelineEvents.any { it.audioPath != null }

/**
 * What the person wrote in the session's notes: the text without the "Note: " prefix, and not the clock's entries, the line
 * that says where a branch came from, or voice memos. (Searching "note" must not find every note.)
 */
fun writtenNoteTexts(session: Timenote): List<String> =
    session.timelineEvents
        .filter { it.type == EventType.NOTE && it.audioPath == null && !it.title.startsWith("Branched from:") }
        .map { it.title.removePrefix("Note: ") }

private fun matchesQuery(session: Timenote, query: String): Boolean =
    session.title.contains(query, ignoreCase = true) ||
        session.description.contains(query, ignoreCase = true) ||
        session.tags.any { it.name.contains(query, ignoreCase = true) } ||
        (session.intention?.contains(query, ignoreCase = true) ?: false) ||
        (session.reflection?.contains(query, ignoreCase = true) ?: false) ||
        writtenNoteTexts(session).any { it.contains(query, ignoreCase = true) }

private fun matchesDate(filter: DateFilter, date: LocalDate, today: LocalDate): Boolean = when (filter) {
    DateFilter.Any -> true
    DateFilter.Today -> date == today
    DateFilter.Last7Days -> date.toEpochDays() in (today.toEpochDays() - 6)..today.toEpochDays()
    DateFilter.Last30Days -> date.toEpochDays() in (today.toEpochDays() - 29)..today.toEpochDays()
    DateFilter.ThisMonth -> date.year == today.year && date.month == today.month
    is DateFilter.Day -> date == filter.date
}

/**
 * The sessions that pass every filter and contain the [query] words (in the title, the description, a tag name, a note, the intention or the reflection). A
 * session passes the tag filter when it has any of the chosen tags. The order of [all] is kept.
 */
fun filterSessions(
    all: List<Timenote>,
    filter: HistoryFilter,
    query: String,
    today: LocalDate,
    zone: TimeZone,
    fallbackMillis: Long,
    /** Folder id to name, for the `folder:` operator. */
    folderNames: Map<String, String> = emptyMap()
): List<Timenote> {
    val search = parseSearch(query)
    val needsParents = filter.hasBranches || search.clauses.any { it.operator == "has" && it.value == "branches" }
    val parentIds = if (needsParents) all.mapNotNull { it.parentTimenoteId }.toSet() else emptySet()
    return all.filter { session ->
        val date = Instant.fromEpochMilliseconds(if (session.createdAt > 0L) session.createdAt else fallbackMillis).toLocalDateTime(zone).date
        matchesDate(filter.date, date, today) &&
            (filter.folderId == null || session.folderId == filter.folderId) &&
            (filter.tagIds.isEmpty() || session.tags.any { it.id in filter.tagIds }) &&
            (!filter.hasNotes || noteCountOf(session) > 0) &&
            (!filter.hasVoice || hasVoice(session)) &&
            (!filter.hasBranches || session.id in parentIds) &&
            (!filter.pinnedOnly || session.isPinned) &&
            (filter.minRating == 0 || (session.rating ?: 0) >= filter.minRating) &&
            (filter.outcome == null || session.intentionOutcome == filter.outcome) &&
            (search.words.isBlank() || matchesQuery(session, search.words)) &&
            search.clauses.all { clause ->
                if (clause.operator == "has" && clause.value == "branches") (session.id in parentIds) != clause.negated
                else clauseMatches(clause, session, folderNames, today, zone, fallbackMillis)
            }
    }
}

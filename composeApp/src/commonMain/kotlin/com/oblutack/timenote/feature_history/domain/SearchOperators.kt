package com.oblutack.timenote.feature_history.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Search operators: words like `tag:writing`, `folder:thesis`, `has:voice`, `before:2026-10-01`, `longer:1h`, `rating:4` typed in the
 * search field narrow the list; the other words are searched as before. A leading minus turns an operator around (`-tag:work`),
 * and a value with spaces goes in quotes (`tag:"deep work"`).
 */
val SEARCH_OPERATORS = listOf("tag", "folder", "has", "before", "after", "on", "rating", "longer", "shorter", "is", "outcome")

/** The operators shown first, when someone starts a new word. */
private val STARTER_OPERATORS = listOf("tag", "folder", "has", "before", "after", "rating", "longer")

val HAS_VALUES = listOf("voice", "notes", "branches", "intention", "rating", "description", "tags", "folder")
private val OUTCOME_VALUES = listOf("yes", "partly", "no")
private val IS_VALUES = listOf("pinned")
private val DAY_VALUES = listOf("today", "yesterday", "7d", "30d")
private val LENGTH_VALUES = listOf("15m", "30m", "1h", "2h")
private val RATING_VALUES = listOf("3", "4", "5")

data class SearchClause(val operator: String, val value: String, val negated: Boolean)

/** The search field split into operators and the plain words left over (joined by single spaces). */
data class ParsedSearch(val words: String, val clauses: List<SearchClause>) {
    val hasOperators: Boolean get() = clauses.isNotEmpty()
}

/** One piece of the search text and where it began; a quoted value with spaces stays one piece. */
private fun splitTokens(query: String): List<Pair<Int, String>> {
    val tokens = mutableListOf<Pair<Int, String>>()
    var i = 0
    while (i < query.length) {
        while (i < query.length && query[i].isWhitespace()) i++
        if (i >= query.length) break
        val start = i
        var inQuote = false
        while (i < query.length && (inQuote || !query[i].isWhitespace())) {
            if (query[i] == '"') inQuote = !inQuote
            i++
        }
        tokens += start to query.substring(start, i)
    }
    return tokens
}

private fun unquote(value: String): String = value.replace("\"", "").trim()

fun parseSearch(query: String): ParsedSearch {
    val words = mutableListOf<String>()
    val clauses = mutableListOf<SearchClause>()
    splitTokens(query).forEach { (_, token) ->
        val negated = token.startsWith("-") && token.length > 1
        val body = if (negated) token.drop(1) else token
        val colon = body.indexOf(':')
        val operator = if (colon > 0) body.substring(0, colon).lowercase() else ""
        val value = if (colon > 0) unquote(body.substring(colon + 1)) else ""
        if (operator in SEARCH_OPERATORS && value.isNotEmpty()) clauses += SearchClause(operator, value.lowercase(), negated)
        else words += token
    }
    return ParsedSearch(words.joinToString(" "), clauses)
}

/** "1h", "45m", "1h30m", "1.5h" or plain minutes ("90") as minutes; null when it is not a length. */
fun parseLengthMinutes(text: String): Int? {
    val t = text.trim().lowercase().replace(" ", "")
    if (t.isEmpty()) return null
    t.toIntOrNull()?.let { return it.takeIf { m -> m >= 0 } }
    Regex("^(\\d+)h(?:(\\d+)m?)?$").matchEntire(t)?.let { m -> return m.groupValues[1].toInt() * 60 + (m.groupValues[2].toIntOrNull() ?: 0) }
    Regex("^(\\d+)m(?:in)?$").matchEntire(t)?.let { m -> return m.groupValues[1].toInt() }
    Regex("^(\\d+(?:\\.\\d+)?)h$").matchEntire(t)?.let { m -> return (m.groupValues[1].toDouble() * 60).toInt() }
    return null
}

/** A day written as 2026-10-01, today, yesterday or 7d (seven days ago); null when it is none of those. */
fun parseSearchDay(text: String, today: LocalDate): LocalDate? {
    val t = text.trim().lowercase()
    return when {
        t == "today" -> today
        t == "yesterday" -> today.minus(DatePeriod(days = 1))
        Regex("^\\d+d$").matches(t) -> today.minus(DatePeriod(days = t.dropLast(1).toInt()))
        else -> runCatching { LocalDate.parse(t) }.getOrNull()
    }
}

/**
 * Whether [session] passes one operator. An operator with a value that makes no sense (a date that is not a date, an unknown "has:")
 * matches nothing, so a typo shows an empty list instead of everything.
 */
fun clauseMatches(
    clause: SearchClause,
    session: Timenote,
    folderNames: Map<String, String>,
    today: LocalDate,
    zone: TimeZone,
    fallbackMillis: Long
): Boolean {
    val v = clause.value
    val day = Instant.fromEpochMilliseconds(if (session.createdAt > 0L) session.createdAt else fallbackMillis).toLocalDateTime(zone).date
    val result: Boolean = when (clause.operator) {
        "tag" -> if (v == "none") session.tags.isEmpty() else session.tags.any { it.name.contains(v, ignoreCase = true) }
        "folder" -> {
            val name = session.folderId?.let { folderNames[it] }
            if (v == "none") session.folderId == null else name != null && name.contains(v, ignoreCase = true)
        }
        "has" -> when (v) {
            "voice" -> hasVoice(session)
            "notes" -> noteCountOf(session) > 0
            "branches" -> false // needs the whole list; handled by filterSessions
            "intention" -> session.intention != null
            "rating" -> session.rating != null
            "description" -> session.description.isNotBlank()
            "tags" -> session.tags.isNotEmpty()
            "folder" -> session.folderId != null
            else -> false
        }
        "before" -> parseSearchDay(v, today)?.let { day < it } ?: false
        "after" -> parseSearchDay(v, today)?.let { day >= it } ?: false
        "on" -> parseSearchDay(v, today)?.let { day == it } ?: false
        "rating" -> v.toIntOrNull()?.let { (session.rating ?: 0) >= it } ?: false
        "longer" -> parseLengthMinutes(v)?.let { session.activeSeconds > it * 60 } ?: false
        "shorter" -> parseLengthMinutes(v)?.let { session.activeSeconds < it * 60 } ?: false
        "is" -> v == "pinned" && session.isPinned
        "outcome" -> session.intentionOutcome?.name?.equals(v, ignoreCase = true) == true
        else -> false
    }
    // a turned-around operator with a value that makes no sense still matches nothing
    return if (clause.negated && operatorValueMakesSense(clause)) !result else result
}

private fun operatorValueMakesSense(clause: SearchClause): Boolean = when (clause.operator) {
    "has" -> clause.value in HAS_VALUES
    "tag", "folder" -> true
    "before", "after", "on" -> parseSearchDay(clause.value, LocalDate(2000, 1, 1)) != null
    "rating" -> clause.value.toIntOrNull() != null
    "longer", "shorter" -> parseLengthMinutes(clause.value) != null
    "is" -> clause.value in IS_VALUES
    "outcome" -> clause.value in OUTCOME_VALUES
    else -> false
}

/** A chip under the search field: [label] is what it says, [newQuery] is the search text when it is tapped. */
data class SearchSuggestion(val label: String, val newQuery: String)

private fun quoteIfNeeded(value: String) = if (value.any { it.isWhitespace() }) "\"$value\"" else value

/**
 * What to offer while typing: the operators when a new word starts or the word looks like the start of one, and the values for an
 * operator already typed (tag and folder names, "voice" after "has:", and so on). At most 8.
 */
fun searchSuggestions(query: String, tagNames: List<String>, folderNames: List<String>): List<SearchSuggestion> {
    if (query.isBlank()) return emptyList()
    val tokens = splitTokens(query)
    val endsOpen = query.last().isWhitespace()
    val (start, token) = if (endsOpen) query.length to "" else tokens.last()
    val head = query.substring(0, start)
    val negation = if (token.startsWith("-")) "-" else ""
    val body = token.removePrefix("-")
    val colon = body.indexOf(':')
    if (token.isEmpty()) return STARTER_OPERATORS.map { SearchSuggestion("$it:", "$head$it:") }
    if (colon < 0) {
        if (body.isEmpty()) return emptyList()
        return SEARCH_OPERATORS.filter { it.startsWith(body, ignoreCase = true) && !it.equals(body, ignoreCase = true) || it.equals(body, ignoreCase = true) }
            .take(8).map { SearchSuggestion("$negation$it:", "$head$negation$it:") }
    }
    val operator = body.substring(0, colon).lowercase()
    if (operator !in SEARCH_OPERATORS) return emptyList()
    val typed = unquote(body.substring(colon + 1))
    val candidates = when (operator) {
        "tag" -> tagNames.distinct().sorted() + "none"
        "folder" -> folderNames.distinct().sorted() + "none"
        "has" -> HAS_VALUES
        "before", "after", "on" -> DAY_VALUES
        "rating" -> RATING_VALUES
        "longer", "shorter" -> LENGTH_VALUES
        "is" -> IS_VALUES
        "outcome" -> OUTCOME_VALUES
        else -> emptyList()
    }
    return candidates
        .filter { it.startsWith(typed, ignoreCase = true) && !it.equals(typed, ignoreCase = true) }
        .take(8)
        .map { SearchSuggestion("$operator:$it", "$head$negation$operator:${quoteIfNeeded(it)} ") }
}

/** A search kept under a name, shown next to the folders. The search text is stored as typed. */
@Serializable
data class SavedSearch(val id: String, val name: String, val query: String)

const val MAX_SAVED_SEARCHES = 20

private val savedJson = Json { ignoreUnknownKeys = true }

fun encodeSavedSearches(list: List<SavedSearch>): String = savedJson.encodeToString(list)

/** A damaged or empty value reads as no saved searches. */
fun decodeSavedSearches(text: String?): List<SavedSearch> =
    if (text.isNullOrBlank()) emptyList() else runCatching { savedJson.decodeFromString<List<SavedSearch>>(text) }.getOrDefault(emptyList())

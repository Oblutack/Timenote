package com.oblutack.timenote.feature_history

import com.oblutack.timenote.feature_history.domain.HistoryFilter
import com.oblutack.timenote.feature_history.domain.SavedSearch
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.decodeSavedSearches
import com.oblutack.timenote.feature_history.domain.encodeSavedSearches
import com.oblutack.timenote.feature_history.domain.filterSessions
import com.oblutack.timenote.feature_history.domain.parseLengthMinutes
import com.oblutack.timenote.feature_history.domain.parseSearch
import com.oblutack.timenote.feature_history.domain.parseSearchDay
import com.oblutack.timenote.feature_history.domain.searchSuggestions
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

class SearchOperatorsTest {
    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 11, 26)
    private fun at(y: Int, m: Int, d: Int) = LocalDateTime(y, m, d, 12, 0).toInstant(zone).toEpochMilliseconds()

    private fun note(id: String, y: Int, m: Int, d: Int, minutes: Int, title: String = id, folder: String? = null, tags: List<String> = emptyList()): Timenote =
        testNote(id, createdAt = at(y, m, d), activeSeconds = minutes * 60, title = title).copy(folderId = folder, tags = tags.map { testTag(it) })

    private val all = listOf(
        note("essay", 2026, 11, 20, 90, "Essay draft", folder = "f1", tags = listOf("writing")).copy(rating = 5, isPinned = true),
        note("email", 2026, 11, 25, 20, "Email catch-up", tags = listOf("admin")).copy(rating = 2),
        note("deep", 2026, 9, 3, 150, "Deep work", folder = "f2", tags = listOf("deep work", "writing"))
    )
    private val folderNames = mapOf("f1" to "Thesis", "f2" to "Client Project")
    private fun ids(q: String) = filterSessions(all, HistoryFilter(), q, today, zone, 0L, folderNames).map { it.id }

    @Test fun operatorsAreSplitFromWords() {
        val p = parseSearch("essay tag:writing  -folder:\"client project\" has:voice 10:30")
        assertEquals("essay 10:30", p.words)
        assertEquals(3, p.clauses.size)
        assertTrue(p.clauses[1].negated && p.clauses[1].value == "client project")
        assertEquals("foo:bar", parseSearch("foo:bar").words)   // not an operator: plain words
        assertEquals("tag:", parseSearch("tag:").words)          // no value yet: plain words
    }

    @Test fun tagFolderAndNoneWork() {
        assertEquals(listOf("essay", "deep"), ids("tag:writ"))
        assertEquals(listOf("deep"), ids("tag:\"deep work\""))
        assertEquals(listOf("email"), ids("-tag:writing"))
        assertEquals(listOf("essay"), ids("folder:thesis"))
        assertEquals(listOf("email"), ids("folder:none"))
        assertEquals(listOf("essay", "deep"), ids("-folder:none"))
        assertEquals(emptyList(), ids("tag:none"))                     // every session here has a tag
        assertEquals(listOf("essay", "email", "deep"), ids("-tag:none"))
    }

    @Test fun datesRatingsAndLengths() {
        assertEquals(listOf("essay", "email"), ids("after:2026-11-01"))
        assertEquals(listOf("deep"), ids("before:2026-11-01"))
        assertEquals(listOf("email"), ids("on:yesterday"))
        assertEquals(listOf("essay", "email"), ids("after:7d"))
        assertEquals(listOf("essay"), ids("rating:4"))
        assertEquals(listOf("essay", "deep"), ids("longer:1h"))
        assertEquals(listOf("email"), ids("shorter:30m"))
        assertEquals(listOf("essay"), ids("is:pinned"))
        assertEquals(emptyList(), ids("before:notadate"))
        assertEquals(emptyList(), ids("has:nonsense"))
        assertEquals(emptyList(), ids("-has:nonsense"))
    }

    @Test fun hasAndWordsCombine() {
        assertEquals(listOf("essay"), ids("has:rating longer:1h tag:writing essay"))
        assertEquals(listOf("essay", "email"), ids("has:rating"))
        assertEquals(listOf("essay"), ids("draft tag:writing after:2026-11-01"))
        assertEquals(emptyList(), ids("draft tag:admin"))
    }

    @Test fun lengthsAndDaysParse() {
        assertEquals(90, parseLengthMinutes("1h30m")); assertEquals(90, parseLengthMinutes("1.5h")); assertEquals(45, parseLengthMinutes("45m"))
        assertEquals(30, parseLengthMinutes("30")); assertNull(parseLengthMinutes("soon"))
        assertEquals(LocalDate(2026, 11, 19), parseSearchDay("7d", today)); assertNull(parseSearchDay("2026-13-40", today))
    }

    @Test fun suggestionsFollowTheLastWord() {
        val tags = listOf("writing", "admin", "deep work"); val folders = listOf("Thesis")
        fun s(q: String) = searchSuggestions(q, tags, folders)
        assertTrue(s("").isEmpty())
        assertEquals(listOf("tag:", "folder:", "has:", "before:", "after:", "rating:", "longer:"), s("essay ").map { it.label })
        assertEquals(listOf("tag:"), s("essay ta").map { it.label })
        assertEquals("essay tag:", s("essay ta").single().newQuery)
        assertEquals(listOf("tag:admin", "tag:deep work", "tag:writing", "tag:none"), s("tag:").map { it.label })
        assertEquals("tag:\"deep work\" ", s("tag:de").single().newQuery)
        assertEquals("x -folder:Thesis ", s("x -folder:th").single().newQuery)
        assertEquals(listOf("has:voice"), s("has:vo").map { it.label })
        assertTrue(s("tag:writing").isEmpty())           // already complete
        assertTrue(s("nothing:").isEmpty())              // not an operator
    }

    @Test fun savedSearchesRoundTripAndSurviveDamage() {
        val list = listOf(SavedSearch("1", "Good writing", "tag:writing rating:4"), SavedSearch("2", "Long \"ones\"", "longer:2h"))
        assertEquals(list, decodeSavedSearches(encodeSavedSearches(list)))
        assertEquals(emptyList(), decodeSavedSearches("{not json"))
        assertEquals(emptyList(), decodeSavedSearches(null))
    }
}

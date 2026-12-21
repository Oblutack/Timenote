package com.oblutack.timenote.feature_timer

import com.oblutack.timenote.feature_timer.presentation.sessionSummaryText
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionSummaryTextTest {
    @Test fun aNamedSessionShowsItsTitleFolderAndTags() {
        val text = sessionSummaryText("Deep Work", "Thesis", listOf("Work", "Focus"))
        assertEquals("Deep Work", text.title)
        assertEquals("Thesis \u00b7 Work, Focus", text.details)
    }

    @Test fun anEmptyTitleIsAPlaceholderNotABlankLine() {
        assertEquals("Untitled session", sessionSummaryText("", null, emptyList()).title)
        assertEquals("Untitled session", sessionSummaryText("   ", null, emptyList()).title)
    }

    @Test fun noFolderAndNoTagsSaySoInsteadOfLeavingGaps() {
        assertEquals("No folder \u00b7 No tags", sessionSummaryText("x", null, emptyList()).details)
        assertEquals("No folder \u00b7 Work", sessionSummaryText("x", null, listOf("Work")).details)
        assertEquals("Thesis \u00b7 No tags", sessionSummaryText("x", "Thesis", emptyList()).details)
    }

    @Test fun manyTagsAreCountedInsteadOfListed() {
        val text = sessionSummaryText("x", null, listOf("A", "B", "C", "D", "E"))
        assertEquals("No folder \u00b7 A, B, C +2", text.details)
        assertEquals("No folder \u00b7 A, B, C", sessionSummaryText("x", null, listOf("A", "B", "C")).details)
    }
}

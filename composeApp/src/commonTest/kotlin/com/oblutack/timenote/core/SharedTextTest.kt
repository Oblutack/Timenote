package com.oblutack.timenote.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedTextTest {
    @Test fun plainTextIsTheNoteAsItIs() {
        assertEquals("buy milk", sharedNoteText(null, "buy milk"))
        assertEquals("buy milk", sharedNoteText("", "  buy milk \n"))
    }

    @Test fun nothingReadableIsNull() {
        assertNull(sharedNoteText("Title", null))
        assertNull(sharedNoteText("Title", "   "))
        assertNull(sharedNoteText(null, ""))
    }

    @Test fun aPageFromABrowserBecomesAPressableLinkWithItsTitle() {
        assertEquals(
            "[How sleep works](https://example.com/sleep)",
            sharedNoteText("How sleep works", "https://example.com/sleep")
        )
    }

    @Test fun squareBracketsInATitleDoNotBreakTheLink() {
        assertEquals("[Sale (50%) now](https://example.com)", sharedNoteText("Sale [50%] now", "https://example.com"))
    }

    @Test fun aLinkAloneStaysALink() {
        assertEquals("https://example.com/a", sharedNoteText(null, "https://example.com/a"))
        assertEquals("https://example.com/a", sharedNoteText("https://example.com/a", "https://example.com/a"))
    }

    @Test fun aSubjectIsKeptAboveTheText() {
        assertEquals("Meeting\nroom 4 at ten", sharedNoteText("Meeting", "room 4 at ten"))
    }

    @Test fun aSubjectThatTheTextAlreadyContainsIsNotRepeated() {
        assertEquals("Meeting room 4 at ten", sharedNoteText("Meeting", "Meeting room 4 at ten"))
    }

    @Test fun aTextWithALinkAndWordsIsNotTurnedIntoAMarkdownLink() {
        assertEquals("Title\nsee https://example.com now", sharedNoteText("Title", "see https://example.com now"))
    }

    @Test fun aVeryLongTextIsCut() {
        val note = sharedNoteText(null, "a".repeat(MAX_SHARED_NOTE_LENGTH + 500))!!
        assertTrue(note.length <= MAX_SHARED_NOTE_LENGTH + 1)
        assertTrue(note.endsWith("…"))
        assertEquals("a".repeat(MAX_SHARED_NOTE_LENGTH), sharedNoteText(null, "a".repeat(MAX_SHARED_NOTE_LENGTH)))
    }
}

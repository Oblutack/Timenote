package com.oblutack.timenote.core

import com.oblutack.timenote.feature_history.presentation.sessionFactsLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShownItemsTest {
    @Test fun everythingIsShownUntilHidden() {
        val none = HiddenItems()
        assertTrue(ShownItem.entries.all { none.shows(it) })
        val some = HiddenItems(setOf(ShownItem.HistoryStrip))
        assertFalse(some.shows(ShownItem.HistoryStrip))
        assertTrue(some.shows(ShownItem.TimerTimeline))
    }

    @Test fun storedKeysAreUniqueAndNeverChange() {
        val keys = ShownItem.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        // keys already shipped must not be renamed: they are what the settings file holds
        assertEquals("history_strip", ShownItem.HistoryStrip.key)
        assertEquals("timer_timeline", ShownItem.TimerTimeline.key)
    }

    @Test fun unknownKeysFromANewerVersionAreIgnored() {
        assertEquals(setOf(ShownItem.HistoryStrip), hiddenItemsFromKeys(listOf("history_strip", "something_from_the_future")))
        assertTrue(hiddenItemsFromKeys(emptyList()).isEmpty())
    }

    @Test fun everyGroupHasItems() {
        assertTrue(ShownGroup.entries.all { group -> ShownItem.entries.any { it.group == group } })
    }

    @Test fun aRowWithEverythingHiddenHasAnEmptyFactsLine() {
        assertEquals("", sessionFactsLine("", null, 0, null, false, false, 0))
        assertEquals("Thesis · Voice", sessionFactsLine("", "Thesis", 0, null, true, false, 0))
    }
}

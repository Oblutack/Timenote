package com.oblutack.timenote.feature_timer

import com.oblutack.timenote.feature_timer.domain.continueChips
import com.oblutack.timenote.feature_timer.domain.uncheckedItems
import com.oblutack.timenote.testutil.testNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContinuationTest {
    @Test fun onlyTheOpenChecklistItemsAreCarriedOver() {
        val text = "# Plan\n- [x] done thing\n- [ ] open one\nsome prose\n  - [ ] nested open  \n* [ ] star open\n- [X] shouted done"
        assertEquals("- [ ] open one\n  - [ ] nested open\n* [ ] star open", uncheckedItems(text))
    }

    @Test fun nothingOpenGivesAnEmptyDescription() {
        assertEquals("", uncheckedItems(""))
        assertEquals("", uncheckedItems("- [x] all done\njust words"))
        assertEquals("", uncheckedItems("- [ ]"), "an empty item is not an item")
    }

    @Test fun theChipsAreTheNewestSessionsOnePerTitle() {
        val sessions = listOf(
            testNote("a", title = "Thesis", createdAt = 1_000),
            testNote("b", title = "Emails", createdAt = 3_000),
            testNote("c", title = "thesis ", createdAt = 2_000),
            testNote("d", title = "Gym", createdAt = 500)
        )
        val chips = continueChips(sessions)
        assertEquals(listOf("b", "c"), chips.map { it.id }, "newest first, the older Thesis is the same work as the newer one")
        assertEquals(listOf("Emails", "thesis"), chips.map { it.title })
        assertEquals(3, continueChips(sessions, limit = 3).size)
    }

    @Test fun untitledAndTrashedSessionsAreNotOffered() {
        val sessions = listOf(
            testNote("a", title = "Untitled session", createdAt = 5_000),
            testNote("b", title = "", createdAt = 4_000),
            testNote("c", title = "Gone", createdAt = 3_000).copy(isDeleted = true, deletedAt = 9),
            testNote("d", title = "Kept", createdAt = 2_000)
        )
        assertEquals(listOf("d"), continueChips(sessions).map { it.id })
        assertTrue(continueChips(emptyList()).isEmpty())
    }
}

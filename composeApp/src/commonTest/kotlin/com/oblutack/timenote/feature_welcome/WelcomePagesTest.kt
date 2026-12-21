package com.oblutack.timenote.feature_welcome

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WelcomePagesTest {
    @Test fun threeShortPagesRecordNotesLookBack() {
        assertEquals(listOf("Record", "Add notes", "Look back"), WelcomePages.map { it.title })
    }

    @Test fun everyPageIsShortEnoughToReadAtAGlance() {
        WelcomePages.forEach { assertTrue(it.line.length <= 200, "${it.title} is too long: ${it.line.length}") }
    }

    @Test fun tipIdsAreDistinctAndOnlyOldFeaturesAreKnownToExistingUsers() {
        val ids = listOf(TipIds.BRANCH, TipIds.SELECT)
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.none { it.contains(',') }, "ids are stored comma separated")
        assertEquals(listOf(TipIds.BRANCH), TipIds.knownToExistingUsers)
    }
}

package com.oblutack.timenote.feature_timer

import com.oblutack.timenote.data.database.InboxDao
import com.oblutack.timenote.data.database.InboxItemEntity
import com.oblutack.timenote.data.repository.InboxRepository
import com.oblutack.timenote.feature_timer.domain.MAX_INBOX_ITEMS
import com.oblutack.timenote.feature_timer.domain.MAX_INBOX_TEXT
import com.oblutack.timenote.feature_timer.domain.attachTargets
import com.oblutack.timenote.feature_timer.domain.cleanInboxText
import com.oblutack.timenote.feature_timer.domain.descriptionWithNote
import com.oblutack.timenote.testutil.testNote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InboxTest {
    private class FakeInboxDao : InboxDao {
        val rows = MutableStateFlow<List<InboxItemEntity>>(emptyList())
        override fun observeItems() = rows
        override suspend fun upsert(item: InboxItemEntity) { rows.value = (rows.value.filter { it.id != item.id } + item).sortedByDescending { it.createdAt } }
        override suspend fun delete(id: String) { rows.value = rows.value.filter { it.id != id } }
    }

    @Test fun textIsTrimmedAndCut() {
        assertEquals("call Sam", cleanInboxText("  call Sam \n"))
        assertNull(cleanInboxText("   \n "))
        assertEquals(MAX_INBOX_TEXT, cleanInboxText("x".repeat(MAX_INBOX_TEXT + 500))?.length)
    }

    @Test fun aNoteIsAddedBelowTheExistingText() {
        assertEquals("idea", descriptionWithNote("", "idea"))
        assertEquals("- [ ] a\n\nidea", descriptionWithNote("- [ ] a\n", "idea"))
    }

    @Test fun onlyTheNewestLiveSessionsAreOffered() {
        val sessions = (1..8).map { testNote("s$it", createdAt = it * 1000L) } + testNote("gone", createdAt = 99_000L).copy(isDeleted = true)
        assertEquals(listOf("s8", "s7", "s6", "s5", "s4", "s3"), attachTargets(sessions).map { it.id })
    }

    @Test fun theRepositoryAddsNewestFirstAndDeletes() = runTest {
        var clock = 100L
        val repo = InboxRepository(FakeInboxDao()) { clock++ }
        assertTrue(repo.add(" first "))
        assertTrue(repo.add("second"))
        assertEquals(listOf("second", "first"), repo.items.first().map { it.text })
        repo.delete(repo.items.first().first().id)
        assertEquals(listOf("first"), repo.items.first().map { it.text })
    }

    @Test fun emptyNotesAndAFullInboxAreRefused() = runTest {
        val repo = InboxRepository(FakeInboxDao()) { 1L }
        assertFalse(repo.add("  "))
        repeat(MAX_INBOX_ITEMS) { assertTrue(repo.add("note $it")) }
        assertFalse(repo.add("one too many"))
        assertEquals(MAX_INBOX_ITEMS, repo.items.first().size)
    }
}

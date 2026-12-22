package com.oblutack.timenote.feature_timer

import com.oblutack.timenote.data.database.TemplateDao
import com.oblutack.timenote.data.database.TemplateEntity
import com.oblutack.timenote.data.repository.TemplateRepository
import com.oblutack.timenote.feature_timer.domain.MAX_CHECKLIST_ITEMS
import com.oblutack.timenote.feature_timer.domain.MAX_TEMPLATES
import com.oblutack.timenote.feature_timer.domain.SessionTemplate
import com.oblutack.timenote.feature_timer.domain.checklistCount
import com.oblutack.timenote.feature_timer.domain.checklistFromLines
import com.oblutack.timenote.feature_timer.domain.checklistToLines
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TemplateTest {
    private fun template(id: String = "t1", name: String = "Gym: legs") =
        SessionTemplate(id, name, "Legs", "gym", listOf("body", "strength"), 50, "- [ ] warm up\n- [ ] squats", 1L)

    private class FakeTemplateDao : TemplateDao {
        val rows = MutableStateFlow<List<TemplateEntity>>(emptyList())
        override fun observeTemplates() = rows
        override suspend fun upsert(template: TemplateEntity) { rows.value = rows.value.filter { it.id != template.id } + template }
        override suspend fun delete(id: String) { rows.value = rows.value.filter { it.id != id } }
    }

    @Test fun linesBecomeMarkdownTasks() {
        assertEquals("- [ ] warm up\n- [ ] squats", checklistFromLines("warm up\n\n  squats  \n"))
    }

    @Test fun existingMarkersAreNotDoubled() {
        assertEquals("- [ ] a\n- [ ] b\n- [ ] c", checklistFromLines("- [ ] a\n* [x] b\n- c"))
    }

    @Test fun theChecklistIsCappedAndItemsAreShortened() {
        val many = (1..50).joinToString("\n") { "item $it" }
        assertEquals(MAX_CHECKLIST_ITEMS, checklistCount(checklistFromLines(many)))
        assertEquals("- [ ] " + "x".repeat(120), checklistFromLines("x".repeat(500)))
    }

    @Test fun editingRoundTripsTheChecklist() {
        val markdown = checklistFromLines("one\ntwo")
        assertEquals("one\ntwo", checklistToLines(markdown))
        assertEquals(markdown, checklistFromLines(checklistToLines(markdown)))
        assertEquals(0, checklistCount(""))
    }

    @Test fun theRepositorySavesReadsAndDeletes() = runTest {
        val repo = TemplateRepository(FakeTemplateDao())
        assertTrue(repo.save(template()))
        assertEquals(listOf(template()), repo.templates.first())
        assertTrue(repo.save(template().copy(name = "Gym: arms")))
        assertEquals("Gym: arms", repo.templates.first().single().name)
        repo.delete("t1")
        assertTrue(repo.templates.first().isEmpty())
    }

    @Test fun aNewTemplateIsRefusedWhenFullButAnEditIsNot() = runTest {
        val repo = TemplateRepository(FakeTemplateDao())
        repeat(MAX_TEMPLATES) { assertTrue(repo.save(template("t$it"))) }
        assertFalse(repo.save(template("one-too-many")))
        assertTrue(repo.save(template("t0", name = "renamed")))
        assertEquals(MAX_TEMPLATES, repo.templates.first().size)
    }

    @Test fun aDamagedTagListDoesNotCrash() = runTest {
        val dao = FakeTemplateDao()
        dao.upsert(TemplateEntity("bad", "Odd", "", null, "not json", null, "", 1L))
        assertEquals(emptyList(), TemplateRepository(dao).templates.first().single().tagIds)
    }
}

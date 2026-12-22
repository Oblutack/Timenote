package com.oblutack.timenote.core

import com.oblutack.timenote.feature_timer.domain.SessionTemplate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TemplatesWidgetTest {
    private fun template(id: String, name: String, title: String = "") =
        SessionTemplate(id, name, title, folderId = null, tagIds = emptyList(), focusMinutes = null, checklist = "", createdAt = 0L)

    @Test fun routeRoundTrips() {
        assertEquals("abc-1", startedTemplateId(startTemplateRoute("abc-1")))
    }

    @Test fun otherRoutesAreNotTemplateRoutes() {
        assertNull(startedTemplateId(null))
        assertNull(startedTemplateId("day"))
        assertNull(startedTemplateId(continueSessionRoute("x")))
        assertNull(startedTemplateId("start_template:"))
    }

    @Test fun buttonsKeepTheOrderAndStopAtTheLimit() {
        val all = (1..8).map { template("t$it", "Name $it") }
        assertEquals(listOf("t1", "t2", "t3", "t4"), templateButtons(all, 4).map { it.id })
        assertEquals(6, templateButtons(all, 6).size)
        assertEquals(emptyList(), templateButtons(emptyList(), 6))
    }

    @Test fun aBlankNameFallsBackToTheTitleThenToTemplate() {
        val buttons = templateButtons(listOf(template("a", "  Deep Work "), template("b", " ", "Gym: legs"), template("c", "", "")), 6)
        assertEquals(listOf("Deep Work", "Gym: legs", "Template"), buttons.map { it.label })
    }
}

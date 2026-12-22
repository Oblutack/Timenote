package com.oblutack.timenote.feature_history

import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.feature_history.domain.GraphView
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.TIMELINE_DAY_WIDTH
import com.oblutack.timenote.feature_history.domain.TIMELINE_ROW_HEIGHT
import com.oblutack.timenote.feature_history.domain.buildFamilies
import com.oblutack.timenote.feature_history.domain.layoutTimeline
import com.oblutack.timenote.testutil.testNote
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TimelineLayoutTest {
    private val zone = TimeZone.UTC
    private fun at(day: Int, hour: Int = 12) = (LocalDate(2026, 12, 1).toEpochDays() + day) * 86_400_000L + hour * 3_600_000L
    private fun folder(id: String, name: String) = ProjectFolder(id = id, name = name, color = Color.Red, createdAt = 0L)

    @Test fun emptyInputGivesAnEmptyLayout() {
        val l = layoutTimeline(emptyList(), emptyList(), zone)
        assertTrue(l.map.nodes.isEmpty())
        assertTrue(l.lanes.isEmpty())
    }

    @Test fun datesRunAlongTheAxisFromTheFirstDay() {
        val a = testNote("a", createdAt = at(0))
        val b = testNote("b", createdAt = at(3)).copy(parentTimenoteId = "a")
        val l = layoutTimeline(buildFamilies(listOf(a, b)), emptyList(), zone)
        assertEquals(0f, l.map.node("a")!!.x)
        assertEquals(3 * TIMELINE_DAY_WIDTH, l.map.node("b")!!.x)
        assertEquals(l.firstDay + 3, l.lastDay)
        assertEquals(3 * TIMELINE_DAY_WIDTH, l.dayX(l.firstDay + 3))
    }

    @Test fun eachFolderGetsALaneByNameAndNoFolderIsLast() {
        val notes = listOf(
            testNote("a", createdAt = at(0)).copy(folderId = "z"),
            testNote("b", createdAt = at(1)).copy(folderId = "m"),
            testNote("c", createdAt = at(2)),
            testNote("d", createdAt = at(3)).copy(folderId = "gone")
        )
        val l = layoutTimeline(notes.map { buildFamilies(listOf(it)).first() }, listOf(folder("z", "Zeta"), folder("m", "Alpha")), zone)
        assertEquals(listOf("Alpha", "Zeta", "No folder"), l.lanes.map { it.label })
        // a folder that no longer exists counts as no folder
        assertTrue(l.lanes.zipWithNext().all { (x, y) -> x.bottom == y.top })
        val lane = { id: String -> l.lanes.first { it.top <= l.map.node(id)!!.y && l.map.node(id)!!.y <= it.bottom }.label }
        assertEquals("Zeta", lane("a"))
        assertEquals("Alpha", lane("b"))
        assertEquals("No folder", lane("c"))
        assertEquals("No folder", lane("d"))
    }

    @Test fun sessionsOfOneLaneAndDayStackInRows() {
        val a = testNote("a", createdAt = at(0, 9))
        val b = testNote("b", createdAt = at(0, 15)).copy(parentTimenoteId = "a")
        val l = layoutTimeline(buildFamilies(listOf(a, b)), emptyList(), zone)
        val ya = l.map.node("a")!!.y
        val yb = l.map.node("b")!!.y
        assertEquals(TIMELINE_ROW_HEIGHT, yb - ya)
        assertEquals(l.map.node("a")!!.x, l.map.node("b")!!.x)
        assertNotEquals(ya, yb)
    }

    @Test fun theViewKeyRoundTrips() {
        assertEquals(GraphView.Timeline, GraphView.fromKey(GraphView.Timeline.key))
        assertEquals(GraphView.Families, GraphView.fromKey("nonsense"))
    }
}

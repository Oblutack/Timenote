package com.oblutack.timenote.feature_history

import com.oblutack.timenote.feature_history.domain.GraphFilter
import com.oblutack.timenote.feature_history.domain.GraphRange
import com.oblutack.timenote.feature_history.domain.GraphView
import com.oblutack.timenote.feature_history.domain.MAP_ROW_WIDTH
import com.oblutack.timenote.feature_history.domain.MAP_STEP_X
import com.oblutack.timenote.feature_history.domain.MAP_STEP_Y
import com.oblutack.timenote.feature_history.domain.MapView
import com.oblutack.timenote.feature_history.domain.buildFamilies
import com.oblutack.timenote.feature_history.domain.centerOnNode
import com.oblutack.timenote.feature_history.domain.doubleTapZoom
import com.oblutack.timenote.feature_history.domain.familiesMatching
import com.oblutack.timenote.feature_history.domain.fitMap
import com.oblutack.timenote.feature_history.domain.graphSessions
import com.oblutack.timenote.feature_history.domain.layoutMap
import com.oblutack.timenote.feature_history.domain.mentionLinks
import com.oblutack.timenote.feature_history.domain.visibleFamilies
import com.oblutack.timenote.feature_history.domain.visibleNodeIds
import com.oblutack.timenote.testutil.testNote
import com.oblutack.timenote.testutil.testTag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GraphModelTest {
    private fun tree() = listOf(
        testNote("root", createdAt = 1_000, activeSeconds = 600),
        testNote("b2", parent = "root", createdAt = 3_000, activeSeconds = 300),
        testNote("b1", parent = "root", createdAt = 2_000, activeSeconds = 120),
        testNote("leaf", parent = "b1", createdAt = 4_000, activeSeconds = 60),
        testNote("alone", createdAt = 9_000, activeSeconds = 30)
    )

    @Test fun familiesFollowTheBranchesInReadingOrder() {
        val families = buildFamilies(tree())
        val f = families.first()
        assertEquals(listOf("root", "b1", "leaf", "b2"), f.members.map { it.note.id }, "older branch first, each branch right after its parent")
        assertEquals(listOf(0, 1, 2, 1), f.members.map { it.depth })
        assertEquals(1080, f.totalSeconds)
        assertEquals(3, f.branchCount)
        assertEquals(4_000L, f.lastActivity)
        assertTrue(f.isConnected)
    }

    @Test fun theTimeOfASessionWithItsBranchesIsItsOwnPlusEverythingUnderIt() {
        val f = buildFamilies(listOf(
            testNote("root", activeSeconds = 3_600, createdAt = 1), testNote("child", "root", createdAt = 2, activeSeconds = 1_800),
            testNote("grandchild", "child", createdAt = 3, activeSeconds = 60), testNote("other", "root", createdAt = 4, activeSeconds = 9)
        )).single()
        assertEquals(listOf("child", "grandchild", "other"), f.branchesUnder("root").map { it.note.id })
        assertEquals(listOf("grandchild"), f.branchesUnder("child").map { it.note.id })
        assertTrue(f.branchesUnder("grandchild").isEmpty())
        assertTrue(f.branchesUnder("missing").isEmpty())
        assertEquals(3_600 + 1_800 + 60 + 9, f.totalSeconds)
    }

    @Test fun singleSessionsFollowTheConnectedFamiliesAndCanBeHidden() {
        val families = buildFamilies(tree())
        assertEquals(listOf("root", "alone"), families.map { it.root.id })
        assertFalse(families.last().isConnected)
        assertEquals(listOf("root"), visibleFamilies(families, GraphFilter()).map { it.root.id })
        assertEquals(2, visibleFamilies(families, GraphFilter(showSingles = true)).size)
    }

    @Test fun aMentionConnectsTwoSessionsWithoutBranches() {
        val a = testNote("a", createdAt = 1).copy(description = "see @[B](b) and @[Gone](nope) and @[Me](a)")
        val b = testNote("b", createdAt = 2)
        val c = testNote("c", createdAt = 3)
        assertEquals(listOf("a" to "b"), mentionLinks(listOf(a, b, c)).map { it.fromId to it.toId })
        val families = buildFamilies(listOf(a, b, c))
        assertEquals(setOf("a", "b"), families.filter { it.isConnected }.map { it.root.id }.toSet())
        assertEquals(listOf("c"), families.filter { !it.isConnected }.map { it.root.id })
    }

    @Test fun aSessionWhoseParentIsGoneStartsItsOwnFamily() {
        val families = buildFamilies(listOf(testNote("kid", parent = "deleted", createdAt = 5)))
        assertEquals(1, families.size)
        assertEquals("kid", families.single().root.id)
    }

    @Test fun aLoopOfParentsDoesNotRepeatOrHang() {
        val families = buildFamilies(listOf(testNote("x", parent = "y", createdAt = 1), testNote("y", parent = "x", createdAt = 2)))
        assertEquals(2, families.sumOf { it.size })
        assertEquals(listOf("x", "y"), families.flatMap { it.members }.map { it.note.id }.sorted())
        assertEquals(1, buildFamilies(listOf(testNote("self", parent = "self"))).single().size)
    }

    @Test fun filtersNarrowTheSessions() {
        val sessions = listOf(
            testNote("a", title = "Thesis intro").copy(folderId = "f1", tags = listOf(testTag("t1"))),
            testNote("b", title = "Gym").copy(folderId = "f2"),
            testNote("c", title = "Other").copy(folderId = "f1").copy(description = "mentions thesis"),
            testNote("gone", title = "Thesis old").copy(isDeleted = true)
        )
        assertEquals(listOf("a", "b", "c"), graphSessions(sessions, GraphFilter()).map { it.id })
        assertEquals(listOf("a", "c"), graphSessions(sessions, GraphFilter(folderId = "f1")).map { it.id })
        assertEquals(listOf("a"), graphSessions(sessions, GraphFilter(tagId = "t1")).map { it.id })
        assertEquals(listOf("a", "c"), graphSessions(sessions, GraphFilter(query = " THESIS ")).map { it.id })
        assertTrue(GraphFilter(query = "x").isNarrowed)
        assertFalse(GraphFilter(showSingles = true).isNarrowed)
    }

    @Test fun aMatchIsShownWithItsWholeFamily() {
        val all = tree() + testNote("gone", createdAt = 5, title = "figures old").copy(isDeleted = true)
        assertEquals(setOf("root", "alone"), familiesMatching(all, GraphFilter()).map { it.root.id }.toSet())
        val hit = familiesMatching(all, GraphFilter(query = "leaf"))
        assertEquals(1, hit.size)
        assertEquals(listOf("root", "b1", "leaf", "b2"), hit.single().members.map { it.note.id }, "the matching session keeps the family it belongs to")
        assertTrue(hit.single().isConnected)
        assertTrue(familiesMatching(all, GraphFilter(query = "figures")).isEmpty(), "a deleted session does not match")
    }

    @Test fun theViewIsRememberedByKey() {
        assertEquals(GraphView.Families, GraphView.fromKey(null))
        assertEquals(GraphView.Families, GraphView.fromKey("nonsense"))
        assertEquals(GraphView.Map, GraphView.fromKey(GraphView.Map.key))
    }

    @Test fun aFamilyIsLaidOutAsATreeWithTheParentCentred() {
        val layout = layoutMap(buildFamilies(tree()).take(1))
        val y = { id: String -> layout.node(id)!!.y }
        val x = { id: String -> layout.node(id)!!.x }
        assertEquals(0f, x("root"))
        assertEquals(MAP_STEP_X, x("b1"))
        assertEquals(2 * MAP_STEP_X, x("leaf"))
        assertEquals(y("b1"), y("leaf"), "an only child sits level with its parent")
        assertEquals((y("b1") + y("b2")) / 2f, y("root"), "the root is centred over its branches")
        assertTrue(y("b2") - y("b1") >= MAP_STEP_Y)
    }

    @Test fun familiesAreSideBySideAndWrapIntoRows() {
        val many = (1..12).map { i -> testNote("p$i", createdAt = i * 10L) to testNote("c$i", parent = "p$i", createdAt = i * 10L + 1) }.flatMap { it.toList() }
        val layout = layoutMap(buildFamilies(many))
        assertEquals(24, layout.nodes.size)
        assertEquals(24, layout.nodes.map { it.id }.toSet().size)
        assertTrue(layout.width > MAP_STEP_X * 2, "more than one column of families")
        assertTrue(layout.width <= MAP_ROW_WIDTH, "a row never runs past the row width")
        assertTrue(layout.height > MAP_STEP_Y * 2, "and it wraps to more rows")
        // no two nodes on the same spot
        assertEquals(24, layout.nodes.map { it.x to it.y }.toSet().size)
    }

    @Test fun anEmptyMapHasNothing() {
        val layout = layoutMap(emptyList())
        assertTrue(layout.nodes.isEmpty())
        assertEquals(MapView(1f, 48f, 48f), fitMap(layout, 1000f, 1000f))
    }

    @Test fun theMapFitsTheScreen() {
        val layout = layoutMap(buildFamilies(tree()).take(1))
        val v = fitMap(layout, 1080f, 1800f)
        layout.nodes.forEach {
            val sx = it.x * v.scale + v.panX
            val sy = it.y * v.scale + v.panY
            assertTrue(sx in 0f..1080f && sy in 0f..1800f, "${it.id} is on screen")
        }
        assertTrue(v.scale <= 1.2f)
    }

    @Test fun aSelectedNodeCanBeCentred() {
        val layout = layoutMap(buildFamilies(tree()).take(1))
        val n = layout.node("leaf")!!
        val v = centerOnNode(n, 1f, 1000f, 2000f)
        assertEquals(500f, n.x * v.scale + v.panX)
        assertEquals(1000f, n.y * v.scale + v.panY)
    }

    @Test fun doubleTapZoomsInThenBackOut() {
        val fit = MapView(0.3f, 100f, 200f)
        val zoomed = doubleTapZoom(fit, 500f, 600f, fit)
        assertTrue(zoomed.scale > fit.scale * 2)
        // the point that was tapped stays under the finger
        val before = (500f - fit.panX) / fit.scale
        assertEquals(before, (500f - zoomed.panX) / zoomed.scale, 0.01f)
        assertEquals(fit, doubleTapZoom(zoomed, 10f, 10f, fit))
        assertNotNull(zoomed)
    }

    @Test fun onlyNodesInViewAreDrawn() {
        val layout = layoutMap(buildFamilies(tree()).take(1))
        val all = visibleNodeIds(layout, fitMap(layout, 1080f, 1800f), 1080f, 1800f)
        assertEquals(4, all.size)
        val far = visibleNodeIds(layout, MapView(1f, -50_000f, -50_000f), 1080f, 1800f)
        assertTrue(far.isEmpty())
    }

    @Test fun theDateRangeKeepsOnlyRecentSessionsAndTheirFamilies() {
        val zone = kotlinx.datetime.TimeZone.UTC
        val day = 86_400_000L
        val now = 100 * day + 5 * 3_600_000L // 5 a.m. on day 100
        // "Last 7 days" counts today and the six days before it: from the start of day 94
        assertEquals(94 * day, GraphRange.Week.sinceMillis(now, zone))
        assertEquals(null, GraphRange.All.sinceMillis(now, zone))
        val sessions = listOf(
            testNote("old", createdAt = 90 * day),
            testNote("edge", createdAt = 94 * day),
            testNote("new", "old", createdAt = 99 * day)
        )
        val filter = GraphFilter(sinceMillis = GraphRange.Week.sinceMillis(now, zone))
        assertTrue(filter.isNarrowed)
        assertEquals(listOf("edge", "new"), graphSessions(sessions, filter).map { it.id })
        // the family of "old" stays whole because one of its sessions is inside the range
        val families = familiesMatching(sessions, filter)
        assertEquals(2, families.size)
        assertTrue(families.any { f -> f.contains("old") && f.contains("new") })
    }
}

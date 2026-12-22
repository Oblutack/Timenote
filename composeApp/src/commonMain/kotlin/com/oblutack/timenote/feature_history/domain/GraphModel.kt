package com.oblutack.timenote.feature_history.domain

/** The two views of the graph screen. The last one chosen is remembered. */
enum class GraphView(val key: String) {
    Families("families"), Map("map");

    companion object {
        fun fromKey(key: String?): GraphView = entries.firstOrNull { it.key == key } ?: Families
    }
}

/** What the graph shows: one folder and/or tag, words in the title or text, and whether single (unconnected) sessions are included. */
data class GraphFilter(
    val folderId: String? = null,
    val tagId: String? = null,
    val query: String = "",
    val showSingles: Boolean = false
) {
    /** True when a folder, tag or words narrow the sessions (showing singles is a display choice, not a filter). */
    val isNarrowed: Boolean get() = folderId != null || tagId != null || query.isNotBlank()
}

/** A session in a family and how deep it sits under the first one. */
data class FamilyMember(val note: Timenote, val depth: Int)

/**
 * A root session with everything branched from it, in reading order (a branch comes right after the session it left, the older
 * branch first). A session with no branches and no links is a family of one.
 */
data class Family(val members: List<FamilyMember>, val totalSeconds: Int, val lastActivity: Long, val isConnected: Boolean) {
    val root: Timenote get() = members.first().note
    val size: Int get() = members.size
    val branchCount: Int get() = members.size - 1
    fun contains(id: String): Boolean = members.any { it.note.id == id }

    /** Everything branched from [id], at any depth, in reading order (empty for a session with no branches or one not in the family). */
    fun branchesUnder(id: String): List<FamilyMember> {
        val i = members.indexOfFirst { it.note.id == id }
        if (i < 0) return emptyList()
        return members.drop(i + 1).takeWhile { it.depth > members[i].depth }
    }
}

/** A session that mentions another one (`@[Title](id)` in its text). */
data class MentionLink(val fromId: String, val toId: String)

private val MENTION_ID = Regex("""@\[.*?]\((.*?)\)""")

/** The live sessions that pass [filter]. */
fun graphSessions(all: List<Timenote>, filter: GraphFilter): List<Timenote> {
    val words = filter.query.trim()
    return all.filter { s ->
        !s.isDeleted && s.deletedAt == null &&
            (filter.folderId == null || s.folderId == filter.folderId) &&
            (filter.tagId == null || s.tags.any { it.id == filter.tagId }) &&
            (words.isEmpty() || s.title.contains(words, ignoreCase = true) || s.description.contains(words, ignoreCase = true))
    }
}

/** The mentions between the given sessions (a mention of a session that is not among them is left out). */
fun mentionLinks(sessions: List<Timenote>): List<MentionLink> {
    val ids = sessions.map { it.id }.toSet()
    return sessions.flatMap { s ->
        MENTION_ID.findAll(s.description).map { it.groupValues[1] }.filter { it in ids && it != s.id }.distinct().map { MentionLink(s.id, it) }.toList()
    }
}

/**
 * Groups [sessions] into families. A session whose parent is not among them (deleted, or filtered away) starts a family of its own.
 * Connected families (a branch or a mention) come first, newest activity first; single sessions follow, also newest first.
 */
fun buildFamilies(sessions: List<Timenote>): List<Family> {
    val byId = sessions.associateBy { it.id }
    val children = sessions.filter { it.parentTimenoteId != null && it.parentTimenoteId in byId && it.parentTimenoteId != it.id }
        .groupBy { it.parentTimenoteId!! }.mapValues { (_, list) -> list.sortedBy { it.createdAt } }
    val linked = mentionLinks(sessions).flatMap { listOf(it.fromId, it.toId) }.toSet()

    val seen = HashSet<String>()
    fun walk(root: Timenote): List<FamilyMember> {
        val out = ArrayList<FamilyMember>()
        fun visit(n: Timenote, depth: Int) {
            if (!seen.add(n.id)) return // a loop in the parent links must not repeat a session
            out.add(FamilyMember(n, depth))
            children[n.id].orEmpty().forEach { visit(it, depth + 1) }
        }
        visit(root, 0)
        return out
    }

    val roots = sessions.filter { it.parentTimenoteId == null || it.parentTimenoteId !in byId || it.parentTimenoteId == it.id }.sortedBy { it.createdAt }
    val families = ArrayList<Family>()
    fun add(members: List<FamilyMember>) {
        if (members.isEmpty()) return
        families.add(Family(members, members.sumOf { it.note.activeSeconds }, members.maxOf { it.note.createdAt }, members.size > 1 || members.any { it.note.id in linked }))
    }
    roots.forEach { add(walk(it)) }
    // sessions only reachable through a loop of parents: the oldest of each loop starts a family
    sessions.sortedBy { it.createdAt }.forEach { if (it.id !in seen) add(walk(it)) }
    return families.sortedWith(compareByDescending<Family> { it.isConnected }.thenByDescending { it.lastActivity })
}

/**
 * The families that contain at least one session passing [filter], each shown whole (a match is seen with the sessions it branched
 * from and the ones branched from it, not cut loose from them). With no filter that is every family.
 */
fun familiesMatching(all: List<Timenote>, filter: GraphFilter): List<Family> {
    val live = all.filter { !it.isDeleted && it.deletedAt == null }
    val families = buildFamilies(live)
    if (!filter.isNarrowed) return families
    val hits = graphSessions(live, filter).map { it.id }.toSet()
    return families.filter { f -> f.members.any { it.note.id in hits } }
}

/** The families a view shows: single sessions only when asked for. */
fun visibleFamilies(families: List<Family>, filter: GraphFilter): List<Family> =
    if (filter.showSingles) families else families.filter { it.isConnected }

// ---------------------------------------------------------------------------------------------------------------------
// The map
// ---------------------------------------------------------------------------------------------------------------------

const val MAP_STEP_X = 500f
const val MAP_STEP_Y = 250f
const val MAP_FAMILY_GAP = 300f
const val MAP_ROW_WIDTH = 3600f
private const val MAP_NODE_LABEL_WIDTH = 360f

data class MapNode(val id: String, val x: Float, val y: Float)

data class MapLayout(val nodes: List<MapNode>, val minX: Float, val minY: Float, val maxX: Float, val maxY: Float) {
    val width: Float get() = maxX - minX
    val height: Float get() = maxY - minY
    fun node(id: String): MapNode? = nodes.firstOrNull { it.id == id }
}

private class FamilyBox(val nodes: List<MapNode>, val width: Float, val height: Float)

/** One family as a tree: depth across, leaves down, every parent centred over its branches. Starts at 0,0. */
private fun layoutFamily(family: Family): FamilyBox {
    val m = family.members
    val ys = FloatArray(m.size)
    var leafY = 0f
    // preorder list with depths: the children of i are the following items one level deeper, until the depth falls back
    fun place(i: Int): Int {
        var next = i + 1
        val childYs = ArrayList<Float>()
        while (next < m.size && m[next].depth > m[i].depth) {
            val child = next
            next = place(child)
            childYs.add(ys[child])
        }
        if (childYs.isEmpty()) { ys[i] = leafY; leafY += MAP_STEP_Y } else ys[i] = childYs.average().toFloat()
        return next
    }
    place(0)
    val nodes = m.mapIndexed { i, mem -> MapNode(mem.note.id, mem.depth * MAP_STEP_X, ys[i]) }
    val deepest = m.maxOf { it.depth }
    return FamilyBox(nodes, deepest * MAP_STEP_X + MAP_NODE_LABEL_WIDTH, maxOf(ys.max(), 0f) + MAP_STEP_Y / 2)
}

/** Lays the families out side by side, wrapping to a new row when a row is full, instead of stacking them in one column. */
fun layoutMap(families: List<Family>, rowWidth: Float = MAP_ROW_WIDTH): MapLayout {
    if (families.isEmpty()) return MapLayout(emptyList(), 0f, 0f, 0f, 0f)
    val out = ArrayList<MapNode>()
    var cursorX = 0f
    var cursorY = 0f
    var rowHeight = 0f
    families.forEach { f ->
        val box = layoutFamily(f)
        if (cursorX > 0f && cursorX + box.width > rowWidth) {
            cursorX = 0f
            cursorY += rowHeight + MAP_FAMILY_GAP
            rowHeight = 0f
        }
        box.nodes.forEach { out.add(MapNode(it.id, it.x + cursorX, it.y + cursorY)) }
        cursorX += box.width + MAP_FAMILY_GAP
        rowHeight = maxOf(rowHeight, box.height)
    }
    return MapLayout(out, out.minOf { it.x }, out.minOf { it.y }, out.maxOf { it.x }, out.maxOf { it.y })
}

/** Zoom and pan that make the whole layout fit a view of [viewW] x [viewH] pixels, centred. */
data class MapView(val scale: Float, val panX: Float, val panY: Float)

const val MAP_MIN_SCALE = 0.1f
const val MAP_MAX_SCALE = 4f
private const val MAP_NODE_PAD = 140f

fun fitMap(layout: MapLayout, viewW: Float, viewH: Float, margin: Float = 48f): MapView {
    if (layout.nodes.isEmpty() || viewW <= 0f || viewH <= 0f) return MapView(1f, margin, margin)
    val w = layout.width + 2 * MAP_NODE_PAD
    val h = layout.height + 2 * MAP_NODE_PAD
    val scale = minOf((viewW - 2 * margin) / w, (viewH - 2 * margin) / h).coerceIn(MAP_MIN_SCALE, 1.2f)
    val cx = (layout.minX + layout.maxX) / 2f
    val cy = (layout.minY + layout.maxY) / 2f
    return MapView(scale, viewW / 2f - cx * scale, viewH / 2f - cy * scale)
}

/** The same zoom, moved so that [node] is in the middle of the view. */
fun centerOnNode(node: MapNode, scale: Float, viewW: Float, viewH: Float): MapView =
    MapView(scale, viewW / 2f - node.x * scale, viewH / 2f - node.y * scale)

/** A double tap: zoom in towards the tapped point, or back out to the whole map when already zoomed in. */
fun doubleTapZoom(current: MapView, tapX: Float, tapY: Float, fit: MapView): MapView {
    val zoomedIn = current.scale > fit.scale * 1.5f
    if (zoomedIn) return fit
    val target = (maxOf(fit.scale * 2.5f, 0.8f)).coerceAtMost(MAP_MAX_SCALE)
    val k = target / current.scale
    return MapView(target, tapX - (tapX - current.panX) * k, tapY - (tapY - current.panY) * k)
}

/** The ids of the nodes whose circle can be seen in a view, so the rest are not drawn. */
fun visibleNodeIds(layout: MapLayout, view: MapView, viewW: Float, viewH: Float, pad: Float = 260f): Set<String> {
    val out = HashSet<String>()
    layout.nodes.forEach {
        val sx = it.x * view.scale + view.panX
        val sy = it.y * view.scale + view.panY
        val p = pad * view.scale
        if (sx >= -p && sx <= viewW + p && sy >= -p && sy <= viewH + p) out.add(it.id)
    }
    return out
}

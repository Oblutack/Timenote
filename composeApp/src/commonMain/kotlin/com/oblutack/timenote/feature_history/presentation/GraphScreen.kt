package com.oblutack.timenote.feature_history.presentation

import androidx.compose.material3.rememberModalBottomSheetState
import kotlinx.datetime.toLocalDateTime
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.humanDuration
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.feature_history.domain.Family
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.TIMELINE_DAY_WIDTH
import com.oblutack.timenote.feature_history.domain.layoutTimeline
import com.oblutack.timenote.feature_history.domain.GraphFilter
import com.oblutack.timenote.feature_history.domain.GraphRange
import com.oblutack.timenote.feature_history.domain.GraphView
import com.oblutack.timenote.feature_history.domain.MAP_MAX_SCALE
import com.oblutack.timenote.feature_history.domain.MAP_MIN_SCALE
import com.oblutack.timenote.feature_history.domain.MapView
import com.oblutack.timenote.feature_history.domain.centerOnNode
import com.oblutack.timenote.feature_history.domain.dayNumberLabel
import com.oblutack.timenote.feature_history.domain.doubleTapZoom
import com.oblutack.timenote.feature_history.domain.familiesMatching
import com.oblutack.timenote.feature_history.domain.fitMap
import com.oblutack.timenote.feature_history.domain.identityColor
import com.oblutack.timenote.feature_history.domain.layoutMap
import com.oblutack.timenote.feature_history.domain.mentionLinks
import com.oblutack.timenote.feature_history.domain.visibleFamilies
import com.oblutack.timenote.feature_history.domain.visibleNodeIds
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.ui.components.EmptyState
import com.oblutack.timenote.ui.components.TnDropdownMenu
import com.oblutack.timenote.ui.components.TnMenuItem
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * The graph: every session that is connected to another (a branch, or a mention) as Families (a list of trees), on the Map or on
 * the Timeline. One filter bar and one selection are shared by the views; [focusId] starts with that session selected.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(
    onBackClick: () -> Unit,
    onTimenoteClick: (String) -> Unit,
    onContinueClick: (String) -> Unit,
    focusId: String? = null
) {
    val container = LocalAppContainer.current
    val repository = container.sessionRepository
    val settings = container.settingsRepository
    val sessions by repository.timenotes.collectAsState()
    val folders by repository.folders.collectAsState()
    val tags by repository.tags.collectAsState()
    val scope = rememberCoroutineScope()

    val savedView by settings.graphViewFlow.collectAsState(initial = GraphView.Families)
    var chosenView by remember { mutableStateOf<GraphView?>(null) }
    val view = chosenView ?: savedView
    fun showView(v: GraphView) { chosenView = v; scope.launch { settings.setGraphView(v) } }

    var folderId by rememberSaveable { mutableStateOf<String?>(null) }
    var tagId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var showSingles by rememberSaveable { mutableStateOf(false) }
    var range by rememberSaveable { mutableStateOf(GraphRange.All) }
    val rangeZone = remember { kotlinx.datetime.TimeZone.currentSystemDefault() }
    val since = remember(range) { range.sinceMillis(com.oblutack.timenote.getCurrentTimeMillis(), rangeZone) }
    val filter = GraphFilter(folderId, tagId, query, showSingles, since)

    var selectedId by rememberSaveable { mutableStateOf(focusId) }
    var cardId by rememberSaveable { mutableStateOf<String?>(null) }

    val families = remember(sessions, folderId, tagId, query, since) { familiesMatching(sessions, GraphFilter(folderId, tagId, query, sinceMillis = since)) }
    val shown = remember(families, showSingles) { visibleFamilies(families, filter) }
    val singleCount = families.count { !it.isConnected }
    val anySessions = remember(sessions) { sessions.any { !it.isDeleted && it.deletedAt == null } }

    // Opened for one session that is not connected to anything: singles must be shown for it to be on the graph
    LaunchedEffect(focusId, families) {
        if (focusId != null && families.none { it.isConnected && it.contains(focusId) } && families.any { it.contains(focusId) }) showSingles = true
    }

    Column(modifier = Modifier.fillMaxSize().background(BackgroundDark)) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary) }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Graph", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
        }

        Row(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(TnShape.Pill).background(SurfaceDark).padding(4.dp)) {
            listOf(GraphView.Families to "Families", GraphView.Map to "Map", GraphView.Timeline to "Timeline").forEach { (v, label) ->
                Box(
                    modifier = Modifier.weight(1f).height(40.dp).clip(TnShape.Pill)
                        .background(if (view == v) TnTheme.colors.surfaceRaised else Color.Transparent)
                        .clickable(role = Role.Tab) { showView(v) },
                    contentAlignment = Alignment.Center
                ) { com.oblutack.timenote.ui.components.LimitFontScale { Text(label, color = if (view == v) TextPrimary else TextSecondary, fontWeight = FontWeight.Bold, fontSize = TnType.Body, maxLines = 1) } }
            }
        }

        GraphFilterBar(
            folders = folders.map { it.id to it.name }, tags = tags.map { it.id to it.name },
            folderId = folderId, tagId = tagId, range = range, onRange = { range = it }, searchOpen = searchOpen, query = query,
            singleCount = singleCount, showSingles = showSingles,
            onFolder = { folderId = it }, onTag = { tagId = it }, onSearchOpen = { searchOpen = it; if (!it) query = "" },
            onQuery = { query = it }, onToggleSingles = { showSingles = !showSingles }
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (shown.isEmpty()) {
                val narrowed = filter.isNarrowed
                when {
                    !anySessions -> EmptyState(
                        modifier = Modifier.align(Alignment.Center), icon = Icons.Default.AccountTree, title = "Nothing to draw yet",
                        hint = "Sessions that branch from each other or mention each other form families here."
                    )
                    narrowed && families.isEmpty() -> EmptyState(
                        modifier = Modifier.align(Alignment.Center), icon = Icons.Default.Search, title = "No sessions match",
                        hint = "Try other words, a different folder or tag, or a longer time range.", actionLabel = "Clear the filters",
                        onAction = { folderId = null; tagId = null; query = ""; searchOpen = false; range = GraphRange.All }
                    )
                    else -> EmptyState(
                        modifier = Modifier.align(Alignment.Center), icon = Icons.Default.AccountTree, title = if (narrowed) "No connected sessions match" else "No connected sessions yet",
                        hint = "Continue a session as a branch from its details, or mention one with @ in the text of another.",
                        actionLabel = if (singleCount > 0) if (singleCount == 1) "Show the 1 single session" else "Show the $singleCount single sessions" else null,
                        onAction = { showSingles = true }
                    )
                }
            } else if (view == GraphView.Families) {
                FamiliesList(
                    families = shown, selectedId = selectedId,
                    onOpen = onTimenoteClick,
                    onShowOnMap = { id -> selectedId = id; showView(GraphView.Map) }
                )
            } else {
                GraphMap(
                    families = shown, folders = folders, timeline = view == GraphView.Timeline, selectedId = selectedId,
                    onTapNode = { id -> selectedId = id; cardId = id }
                )
            }
        }
    }

    val card = cardId?.let { id -> sessions.find { it.id == id } }
    if (card != null) {
        val family = shown.firstOrNull { it.contains(card.id) } ?: families.firstOrNull { it.contains(card.id) }
        GraphCard(
            note = card, family = family, otherViewLabel = if (view == GraphView.Map) "Show in Families" else "Show on the Map",
            onOpen = { cardId = null; onTimenoteClick(card.id) },
            onContinue = { cardId = null; onContinueClick(card.id) },
            onOtherView = { cardId = null; selectedId = card.id; showView(if (view == GraphView.Map) GraphView.Families else GraphView.Map) }, // from Families or Timeline: the Map
            onDismiss = { cardId = null }
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Filter bar
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun GraphFilterBar(
    folders: List<Pair<String, String>>, tags: List<Pair<String, String>>,
    folderId: String?, tagId: String?, range: GraphRange, onRange: (GraphRange) -> Unit, searchOpen: Boolean, query: String, singleCount: Int, showSingles: Boolean,
    onFolder: (String?) -> Unit, onTag: (String?) -> Unit, onSearchOpen: (Boolean) -> Unit, onQuery: (String) -> Unit, onToggleSingles: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            PickChip("Folder", folders.firstOrNull { it.first == folderId }?.second, folders, onFolder)
            PickChip("Tag", tags.firstOrNull { it.first == tagId }?.second, tags, onTag)
            PickChip(
                "When", range.takeIf { it != GraphRange.All }?.label,
                GraphRange.entries.filter { it != GraphRange.All }.map { it.name to it.label },
                onPick = { name -> onRange(GraphRange.entries.firstOrNull { it.name == name } ?: GraphRange.All) }
            )
            FilterChipBox(selected = searchOpen || query.isNotBlank(), onClick = { onSearchOpen(!searchOpen) }) {
                Icon(if (searchOpen) Icons.Default.Close else Icons.Default.Search, contentDescription = if (searchOpen) "Close search" else "Search", tint = TextPrimary, modifier = Modifier.size(18.dp))
            }
            if (singleCount > 0) {
                FilterChipBox(selected = showSingles, onClick = onToggleSingles) {
                    Text(if (showSingles) "Single sessions \u00B7 $singleCount shown" else "Single sessions \u00B7 $singleCount hidden", color = TextPrimary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
        if (searchOpen) {
            val focus = remember { androidx.compose.ui.focus.FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                value = query, onValueChange = { onQuery(it.take(60)) },
                placeholder = { Text("Title or text", color = TextSecondary) },
                singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), shape = TnShape.Medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceDark, unfocusedContainerColor = SurfaceDark,
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus)
            )
        }
    }
}

@Composable
private fun PickChip(label: String, chosen: String?, options: List<Pair<String, String>>, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChipBox(selected = chosen != null, onClick = { open = true }) {
            Text(if (chosen != null) "$label: $chosen" else label, color = TextPrimary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 2.dp))
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
        }
        TnDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            TnMenuItem("All", onClick = { open = false; onPick(null) })
            options.forEach { (id, name) -> TnMenuItem(name, onClick = { open = false; onPick(id) }) }
        }
    }
}

@Composable
private fun FilterChipBox(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(40.dp).clip(TnShape.Pill)
            .background(if (selected) TnTheme.colors.surfaceRaised else SurfaceDark)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp)
    ) { content() }
}

// ---------------------------------------------------------------------------------------------------------------------
// Families
// ---------------------------------------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FamiliesList(families: List<Family>, selectedId: String?, onOpen: (String) -> Unit, onShowOnMap: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    val listState = rememberLazyListState()
    val selectedIndex = families.indexOfFirst { selectedId != null && it.contains(selectedId) }
    // the family of the selected session is opened and brought into view
    LaunchedEffect(selectedId, families.size) {
        if (selectedIndex >= 0) {
            expanded = expanded + families[selectedIndex].root.id
            listState.scrollToItem(selectedIndex)
        }
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(families, key = { _, f -> f.root.id }) { _, family ->
            val isOpen = family.root.id in expanded
            Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(role = Role.Button, onClickLabel = if (family.size > 1) (if (isOpen) "Collapse" else "Expand") else "Open") {
                            if (family.size > 1) expanded = if (isOpen) expanded - family.root.id else expanded + family.root.id else onOpen(family.root.id)
                        }
                        .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(family.root.title.ifBlank { "Untitled session" }, color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sessionsText = if (family.size == 1) "1 session" else "${family.size} sessions"
                        Text("$sessionsText \u00B7 ${humanDuration(family.totalSeconds)} \u00B7 ${dayNumberLabel(dayOf(family.lastActivity))}", color = TextSecondary, fontSize = TnType.Caption, maxLines = 1)
                    }
                    IconButton(onClick = { onShowOnMap(family.root.id) }) { Icon(Icons.Default.Map, contentDescription = "Show on the map", tint = TextSecondary) }
                    if (family.size > 1) Icon(if (isOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null, tint = TextSecondary, modifier = Modifier.padding(end = 12.dp))
                }
                if (isOpen) {
                    family.members.forEach { m ->
                        val selected = m.note.id == selectedId
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                                .background(if (selected) TnTheme.colors.surfaceRaised else Color.Transparent)
                                .combinedClickable(role = Role.Button, onLongClickLabel = "Show on the map", onLongClick = { onShowOnMap(m.note.id) }, onClick = { onOpen(m.note.id) })
                                .padding(start = 16.dp + (minOf(m.depth, 6) * 16).dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
                        ) {
                            if (m.depth > 0) Icon(Icons.Default.SubdirectoryArrowRight, contentDescription = "Branch", tint = TnTheme.colors.branch, modifier = Modifier.size(18.dp).padding(end = 4.dp))
                            Text(m.note.title.ifBlank { "Untitled session" }, color = TextPrimary, fontSize = TnType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(humanDuration(m.note.activeSeconds), color = TextSecondary, fontSize = TnType.Caption, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun dayOf(millis: Long): Int =
    kotlinx.datetime.Instant.fromEpochMilliseconds(millis).toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault()).date.toEpochDays().toInt()

// ---------------------------------------------------------------------------------------------------------------------
// Map
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun GraphMap(families: List<Family>, folders: List<ProjectFolder>, timeline: Boolean, selectedId: String?, onTapNode: (String) -> Unit) {
    val zone = remember { kotlinx.datetime.TimeZone.currentSystemDefault() }
    // the timeline is the same canvas with another layout: dates along the axis, one lane per folder
    val timelineLayout = remember(families, folders, timeline) { if (timeline) layoutTimeline(families, folders, zone) else null }
    val layout = remember(families, timelineLayout) { timelineLayout?.map ?: layoutMap(families) }
    val byId = remember(families) { families.flatMap { it.members }.associate { it.note.id to it.note } }
    val links = remember(families) { mentionLinks(byId.values.toList()).filter { layout.node(it.fromId) != null && layout.node(it.toId) != null } }
    val textMeasurer = rememberTextMeasurer()
    // the timeline's dates stand in a strip along the top: one label's size, so it grows with the phone's font
    val dateSize = textMeasurer.measure(text = "28 Aug", maxLines = 1, style = TextStyle(fontSize = TnType.Caption, fontWeight = FontWeight.Bold)).size
    val dateBar = dateSize.height + 20f

    var size by remember { mutableStateOf(IntSize.Zero) }
    var mapView by remember { mutableStateOf(MapView(1f, 0f, 0f)) }
    val fit = remember(layout, size, dateBar) {
        val whole = fitMap(layout, size.width.toFloat(), size.height.toFloat())
        // the timeline's lanes start under the dates instead of floating in the middle of an empty screen
        val top = timelineLayout?.lanes?.firstOrNull()?.top
        if (top != null && layout.nodes.isNotEmpty()) whole.copy(panY = dateBar + 20f - top * whole.scale) else whole
    }

    // Fits the whole map on open and whenever the set of sessions changes; with a selection the map opens centred on it
    LaunchedEffect(layout, size) {
        if (size != IntSize.Zero) {
            val sel = selectedId?.let { layout.node(it) }
            // a long timeline opens at its newest end, where the recent work is, not as an unreadable strip of the whole history
            val newest = if (timelineLayout != null) layout.nodes.maxByOrNull { it.x } else null
            mapView = when {
                sel != null -> centerOnNode(sel, maxOf(fit.scale, 0.6f).coerceAtMost(1f), size.width.toFloat(), size.height.toFloat())
                newest != null && fit.scale < 0.5f -> {
                    // the lanes start under the dates and the newest session sits towards the right edge, where the recent days are
                    val first = timelineLayout?.lanes?.firstOrNull()?.top ?: 0f
                    MapView(0.5f, size.width * 0.78f - newest.x * 0.5f, dateBar + 20f - first * 0.5f)
                }
                else -> fit
            }
        }
    }

    // The flowing dots along the branches move only while a finger is on the map
    var touching by remember { mutableStateOf(false) }
    var flow by remember { mutableStateOf(0f) }
    LaunchedEffect(touching) {
        while (touching) androidx.compose.runtime.withFrameNanos { t -> flow = ((t / 1_000_000L) % 3000L) / 3000f }
    }

    val gridColor = TextSecondary
    val untaggedColor = TnTheme.colors.untagged
    val branchColor = TnTheme.colors.branch
    val backgroundColor = BackgroundDark
    val labelColor = TextPrimary
    val ringColor = DefaultAccentColor

    Box(
        modifier = Modifier.fillMaxSize().onSizeChanged { size = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val e = awaitPointerEventOrNull() ?: break
                        touching = e.changes.any { it.pressed }
                        if (!touching) break
                    }
                    touching = false
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, panChange, zoomChange, _ ->
                    val old = mapView
                    val newScale = (old.scale * zoomChange).coerceIn(MAP_MIN_SCALE, MAP_MAX_SCALE)
                    val k = newScale / old.scale - 1f
                    mapView = MapView(newScale, old.panX + panChange.x - (centroid.x - old.panX) * k, old.panY + panChange.y - (centroid.y - old.panY) * k)
                }
            }
            .pointerInput(layout) {
                detectTapGestures(
                    onDoubleTap = { p -> mapView = doubleTapZoom(mapView, p.x, p.y, fit) },
                    onTap = { p ->
                        val v = mapView
                        val wx = (p.x - v.panX) / v.scale
                        val wy = (p.y - v.panY) / v.scale
                        val reach = maxOf(70f, 36f / v.scale) // a finger needs a bigger target when zoomed out
                        layout.nodes.minByOrNull { (it.x - wx) * (it.x - wx) + (it.y - wy) * (it.y - wy) }?.let { n ->
                            val d = sqrt(((n.x - wx) * (n.x - wx) + (n.y - wy) * (n.y - wy)).toDouble())
                            if (d < reach) onTapNode(n.id)
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val v = mapView
            val w = this.size.width
            val h = this.size.height
            val visible = visibleNodeIds(layout, v, w, h)
            withTransform({
                translate(v.panX, v.panY)
                scale(v.scale, v.scale, Offset.Zero)
            }) {
                // 1. Timeline: a faint band behind every other lane, and a line at the start of each week
                if (timelineLayout != null) {
                    val left = -v.panX / v.scale
                    val right = (w - v.panX) / v.scale
                    timelineLayout.lanes.forEachIndexed { i, lane ->
                        if (i % 2 == 0) drawRect(color = gridColor.copy(alpha = 0.06f), topLeft = Offset(left, lane.top), size = androidx.compose.ui.geometry.Size(right - left, lane.bottom - lane.top))
                    }
                    val top = timelineLayout.lanes.first().top
                    val bottom = timelineLayout.lanes.last().bottom
                    for (day in timelineLayout.firstDay..timelineLayout.lastDay) {
                        val date = kotlinx.datetime.LocalDate.fromEpochDays(day)
                        val x = timelineLayout.dayX(day) - TIMELINE_DAY_WIDTH / 2f
                        val monthStart = date.dayOfMonth == 1
                        if (x < left - TIMELINE_DAY_WIDTH || x > right + TIMELINE_DAY_WIDTH) continue
                        if (monthStart || date.dayOfWeek == kotlinx.datetime.DayOfWeek.MONDAY) {
                            drawLine(color = gridColor.copy(alpha = if (monthStart) 0.35f else 0.14f), start = Offset(x, top), end = Offset(x, bottom), strokeWidth = if (monthStart) 4f else 2f)
                        }
                    }
                }
                // 1b. Dot grid: only the dots in view, and fewer of them when zoomed out
                var spacing = 100f
                while (spacing * v.scale < 40f) spacing *= 2f
                val left = -v.panX / v.scale
                val top = -v.panY / v.scale
                val right = (w - v.panX) / v.scale
                val bottom = (h - v.panY) / v.scale
                var gx = floor(left / spacing) * spacing
                while (timelineLayout == null && gx <= right) {
                    var gy = floor(top / spacing) * spacing
                    while (gy <= bottom) {
                        drawCircle(color = gridColor.copy(alpha = 0.1f), radius = 2f / v.scale.coerceAtMost(1f), center = Offset(gx, gy))
                        gy += spacing
                    }
                    gx += spacing
                }

                // 2. Branches: curves from a session to the ones branched from it
                layout.nodes.forEach { n ->
                    val note = byId[n.id] ?: return@forEach
                    val parent = note.parentTimenoteId?.let { layout.node(it) } ?: return@forEach
                    if (n.id !in visible && parent.id !in visible) return@forEach
                    val path = Path().apply {
                        moveTo(parent.x, parent.y)
                        cubicTo(parent.x + 200f, parent.y, n.x - 200f, n.y, n.x, n.y)
                    }
                    drawPath(path = path, color = untaggedColor.copy(alpha = 0.3f), style = Stroke(width = 4f))
                    if (touching && v.scale > 0.3f) {
                        val t = (flow + kotlin.math.abs(n.id.hashCode() % 1000) / 1000f) % 1f
                        val u = 1f - t
                        val px = u * u * u * parent.x + 3 * u * u * t * (parent.x + 200f) + 3 * u * t * t * (n.x - 200f) + t * t * t * n.x
                        val py = u * u * u * parent.y + 3 * u * u * t * parent.y + 3 * u * t * t * n.y + t * t * t * n.y
                        drawCircle(color = note.tags.identityColor(untaggedColor).copy(alpha = 0.5f), radius = 8f, center = Offset(px, py))
                        drawCircle(color = Color.White, radius = 3f, center = Offset(px, py))
                    }
                }

                // 3. Mentions: dashed lines
                links.forEach { l ->
                    val a = layout.node(l.fromId) ?: return@forEach
                    val b = layout.node(l.toId) ?: return@forEach
                    if (a.id !in visible && b.id !in visible) return@forEach
                    drawLine(color = branchColor.copy(alpha = 0.5f), start = Offset(a.x, a.y), end = Offset(b.x, b.y), strokeWidth = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(15f, 15f)))
                }

                // 4. Sessions in view
                layout.nodes.forEach { n ->
                    if (n.id !in visible) return@forEach
                    val note = byId[n.id] ?: return@forEach
                    val color = note.tags.identityColor(untaggedColor)
                    drawCircle(color = color.copy(alpha = 0.18f), radius = 44f, center = Offset(n.x, n.y))
                    drawCircle(color = color, radius = 18f, center = Offset(n.x, n.y))
                    drawCircle(color = backgroundColor, radius = 8f, center = Offset(n.x, n.y))
                    if (n.id == selectedId) drawCircle(color = ringColor, radius = 34f, center = Offset(n.x, n.y), style = Stroke(width = 5f))
                    if (v.scale >= 0.35f) { // smaller than this the titles cannot be read anyway
                        val layoutText = textMeasurer.measure(
                            text = note.title.ifBlank { "Untitled session" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            constraints = androidx.compose.ui.unit.Constraints(maxWidth = 360),
                            style = TextStyle(color = labelColor, fontSize = TnType.Body, fontWeight = FontWeight.Medium)
                        )
                        drawText(textLayoutResult = layoutText, topLeft = Offset(n.x - layoutText.size.width / 2f, n.y + 35f))
                    }
                }
            }
            // 5. Timeline labels stay at the edges while the picture moves: the dates along the top, the folder names on the left
            if (timelineLayout != null) {
                val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                val labelStyle = TextStyle(color = labelColor, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
                val mutedStyle = TextStyle(color = gridColor, fontSize = TnType.Caption)
                timelineLayout.lanes.forEach { lane ->
                    val y = lane.top * v.scale + v.panY + 8f
                    if (y > h || lane.bottom * v.scale + v.panY < 0f) return@forEach
                    val t = textMeasurer.measure(
                        text = lane.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        constraints = androidx.compose.ui.unit.Constraints(maxWidth = (w * 0.45f).toInt().coerceAtLeast(1)), style = labelStyle
                    )
                    val ty = y.coerceIn(dateBar + 12f, (lane.bottom * v.scale + v.panY - t.size.height - 8f).coerceAtLeast(dateBar + 12f))
                    drawRect(color = backgroundColor.copy(alpha = 0.78f), topLeft = Offset(4f, ty - 3f), size = androidx.compose.ui.geometry.Size(t.size.width + 16f, t.size.height + 6f))
                    drawText(textLayoutResult = t, topLeft = Offset(12f, ty))
                }
                // one date label for every whole day, or for as many days as one label is wide
                val pixelsPerDay = TIMELINE_DAY_WIDTH * v.scale
                val step = kotlin.math.ceil((dateSize.width + 16.dp.toPx()) / pixelsPerDay).toInt().coerceAtLeast(1)
                drawRect(color = backgroundColor.copy(alpha = 0.85f), topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(w, dateBar))
                val firstVisible = floor((-v.panX / v.scale) / TIMELINE_DAY_WIDTH).toInt() + timelineLayout.firstDay
                val lastVisible = floor(((w - v.panX) / v.scale) / TIMELINE_DAY_WIDTH).toInt() + timelineLayout.firstDay
                var day = firstVisible - (firstVisible - timelineLayout.firstDay).mod(step)
                while (day <= lastVisible) {
                    if (day in timelineLayout.firstDay..timelineLayout.lastDay) {
                        val date = kotlinx.datetime.LocalDate.fromEpochDays(day)
                        val text = if (date.dayOfMonth == 1 || day == timelineLayout.firstDay) "${monthNames[date.monthNumber - 1]} ${date.year}" else "${date.dayOfMonth} ${monthNames[date.monthNumber - 1]}"
                        val t = textMeasurer.measure(text = text, maxLines = 1, style = if (date.dayOfMonth == 1) labelStyle else mutedStyle)
                        drawText(textLayoutResult = t, topLeft = Offset(timelineLayout.dayX(day) * v.scale + v.panX - t.size.width / 2f, 10f))
                    }
                    day += step
                }
            }
        }
    }
}

/** Waits for the next pointer event in the initial pass (so the map's own gestures are not disturbed); null when the scope ends. */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.awaitPointerEventOrNull(): androidx.compose.ui.input.pointer.PointerEvent? =
    awaitPointerEvent(PointerEventPass.Initial)

// ---------------------------------------------------------------------------------------------------------------------
// The card shown when a session is tapped on the map
// ---------------------------------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GraphCard(
    note: Timenote, family: Family?, otherViewLabel: String,
    onOpen: () -> Unit, onContinue: () -> Unit, onOtherView: () -> Unit, onDismiss: () -> Unit
) {
    val under = family?.branchesUnder(note.id).orEmpty()
    val withBranches = note.activeSeconds + under.sumOf { it.note.activeSeconds }
    ModalBottomSheet(sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), onDismissRequest = onDismiss, containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            Text(note.title.ifBlank { "Untitled session" }, color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            note.tags.firstOrNull()?.let { tag ->
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.background(tag.color.copy(alpha = 0.2f), shape = TnShape.Pill).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(tag.name, color = tag.color, fontSize = TnType.Caption)
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Medium).background(TnTheme.colors.surfaceRaised).padding(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Focus time", color = TextSecondary, fontSize = TnType.Caption)
                        Text(com.oblutack.timenote.core.formatDuration(note.activeSeconds), color = TextPrimary, fontFamily = TnTheme.mono, fontSize = TnType.Subtitle, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(when (under.size) { 0 -> "With branches"; 1 -> "With 1 branch"; else -> "With ${under.size} branches" }, color = TextSecondary, fontSize = TnType.Caption)
                        Text(com.oblutack.timenote.core.formatDuration(withBranches), color = TextPrimary, fontFamily = TnTheme.mono, fontSize = TnType.Subtitle, fontWeight = FontWeight.Bold)
                    }
                }
                val total = note.activeSeconds + note.pauseSeconds
                val workRatio = if (total > 0) note.activeSeconds.toFloat() / total else 1f
                val tagColor = note.tags.identityColor(TnTheme.colors.untagged)
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth().height(4.dp).clip(TnShape.Pill)) {
                    Box(modifier = Modifier.weight(workRatio.coerceAtLeast(0.01f)).fillMaxHeight().background(tagColor))
                    if (workRatio < 1f) Box(modifier = Modifier.weight((1f - workRatio).coerceAtLeast(0.01f)).fillMaxHeight().background(TnTheme.colors.pause))
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = DefaultAccentColor)) {
                Text("Open", color = TnTheme.colors.onAccent, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onContinue, modifier = Modifier.fillMaxWidth().height(48.dp), border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f))) {
                Text("Continue this session", color = TextPrimary)
            }
            Spacer(modifier = Modifier.height(4.dp))
            androidx.compose.material3.TextButton(onClick = onOtherView, modifier = Modifier.fillMaxWidth()) { Text(otherViewLabel, color = TnTheme.colors.accent) }
        }
    }
}

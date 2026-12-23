package com.oblutack.timenote.feature_history.presentation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.remember
import com.oblutack.timenote.ui.components.SymbolText
import com.oblutack.timenote.core.ShownItem
import com.oblutack.timenote.core.shown

import com.oblutack.timenote.ui.components.sharedAcrossScreens
import com.oblutack.timenote.ui.components.sessionTitleKey
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import com.oblutack.timenote.feature_history.domain.searchSnippet
import com.oblutack.timenote.feature_history.domain.findMatchRanges
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.sessionHeader
import com.oblutack.timenote.feature_history.domain.DayGroup
import com.oblutack.timenote.feature_history.domain.HistoryDensity
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.checklistProgress
import com.oblutack.timenote.feature_history.domain.hasVoice
import com.oblutack.timenote.feature_history.domain.identityColor
import com.oblutack.timenote.feature_history.domain.noteCountOf
import com.oblutack.timenote.getCurrentTimeMillis
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * The line of facts under the title of a compact row: when, where, and what is in it. Pure so it can be tested.
 * Example: "6:40 – 7:28 PM · Thesis · 3 notes · ☑ 2/4 · Voice · ↳ Branch".
 */
fun sessionFactsLine(
    timeRange: String,
    folderName: String?,
    noteCount: Int,
    checklist: Pair<Int, Int>?,
    hasVoice: Boolean,
    isBranch: Boolean,
    branchCount: Int
): String = listOfNotNull(
    timeRange.ifBlank { null },
    folderName,
    when (noteCount) { 0 -> null; 1 -> "1 note"; else -> "$noteCount notes" },
    checklist?.let { "☑ ${it.first}/${it.second}" },
    if (hasVoice) "Voice" else null,
    if (isBranch) "↳ Branch" else null,
    when (branchCount) { 0 -> null; 1 -> "1 branch"; else -> "$branchCount branches" }
).joinToString(" · ")

/** [text] with the matched parts of a search in the accent colour and bold. */
fun highlighted(text: String, ranges: List<IntRange>, color: androidx.compose.ui.graphics.Color): AnnotatedString =
    buildAnnotatedString {
        append(text)
        ranges.forEach { addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold), it.first, it.last + 1) }
    }

/** Compact row: a dot in the session's colour, the title and facts, the duration. */
@Composable
fun SessionRow(
    session: Timenote,
    allSessions: List<Timenote>,
    folderName: String?,
    onClick: () -> Unit,
    query: String = "",
    onLongClick: (() -> Unit)? = null
) {
    val title = session.title.ifBlank { "Untitled session" }
    val accent = TnTheme.colors.accent
    // while searching: the matching words in the title, and the line of the description or notes that matched
    val titleMatches = findMatchRanges(title, query)
    val snippet = searchSnippet(session, query)
    val header = sessionHeader(
        createdAtMillis = if (session.createdAt > 0L) session.createdAt else getCurrentTimeMillis(),
        activeSeconds = session.activeSeconds,
        pauseSeconds = session.pauseSeconds,
        zone = TimeZone.currentSystemDefault(),
        currentYear = Instant.fromEpochMilliseconds(getCurrentTimeMillis()).toLocalDateTime(TimeZone.currentSystemDefault()).year
    )
    val showBranches = shown(ShownItem.HistoryRowBranches)
    val facts = sessionFactsLine(
        timeRange = if (shown(ShownItem.HistoryRowTime)) header.timeRangeText else "",
        folderName = if (shown(ShownItem.HistoryRowFolder)) folderName else null,
        noteCount = if (shown(ShownItem.HistoryRowNotes)) noteCountOf(session) else 0,
        checklist = if (shown(ShownItem.HistoryRowChecklist)) checklistProgress(session.description) else null,
        hasVoice = shown(ShownItem.HistoryRowVoice) && hasVoice(session),
        isBranch = showBranches && session.parentTimenoteId != null,
        branchCount = if (showBranches) allSessions.count { it.parentTimenoteId == session.id } else 0
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TnShape.Medium)
            .background(SurfaceDark)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(session.tags.identityColor(TnTheme.colors.untagged)))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = highlighted(title, titleMatches, accent),
                color = TextPrimary,
                fontSize = TnType.BodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.sharedAcrossScreens(sessionTitleKey(session.id))
            )
            if (snippet != null) {
                SymbolText(text = highlighted(snippet.text, snippet.ranges, accent), color = TextSecondary, fontSize = TnType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (facts.isNotBlank()) SymbolText(text = facts, color = TextSecondary, fontSize = TnType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(text = session.duration, color = TextSecondary, fontFamily = TnTheme.mono, fontSize = TnType.Body)
    }
}

/** "Today · 3h 22m" over a thin bar showing which tags the day's focus time went to. */
@Composable
fun DayHeader(group: DayGroup) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp, start = 4.dp, end = 4.dp)) {
        val showTotals = shown(ShownItem.HistoryDayTotals)
        Text(if (showTotals) group.headerText else group.title, color = TextPrimary, fontSize = TnType.Body, fontWeight = FontWeight.SemiBold)
        val total = group.colorBar.sumOf { it.seconds }
        if (showTotals && group.date != null && total > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth().height(4.dp).clip(TnShape.Pill)) {
                group.colorBar.forEach { segment ->
                    Box(modifier = Modifier.weight(segment.seconds.toFloat()).fillMaxSize().background(segment.color))
                }
            }
        }
    }
}

/** Lets one swipe do one thing: not while the finger is down, and once after it was lifted. */
internal class SwipeOnce {
    private var down = false
    private var used = true

    fun fingerDown() { down = true; used = false }
    fun fingerUp() { down = false }

    fun mayAct(): Boolean {
        if (down || used) return false
        used = true
        return true
    }
}

/**
 * One session of the list in either density. Swipe left deletes (the delete itself asks about branches), swipe right pins or
 * unpins, long-press starts selecting several. While selecting, a tap selects, and the swipes are off.
 */
@Composable
fun HistorySessionItem(
    session: Timenote,
    allSessions: List<Timenote>,
    folderName: String?,
    density: HistoryDensity,
    enableHaptics: Boolean,
    onDelete: (Timenote) -> Unit,
    onTogglePin: (Timenote) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    selecting: Boolean = false,
    selected: Boolean = false,
    query: String = ""
) {
    val haptic = LocalHapticFeedback.current
    // The swipe box asks while the finger is still moving and may ask more than once: the row acts one time, when the finger is up,
    // so a pin is not undone in the same swipe and a row that is dragged back stays as it was
    val swipe = remember { SwipeOnce() }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled && swipe.mayAct()) when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    if (enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDelete(session)
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onTogglePin(session)
                }
                else -> Unit
            }
            false // Bounce back
        }
    )
    val shape = if (density == HistoryDensity.Compact) TnShape.Medium else TnShape.Card
    val accent = TnTheme.colors.accent
    val rowModifier = if (selected) Modifier.border(2.dp, accent, shape) else Modifier
    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.pointerInput(swipe) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                swipe.fingerDown()
                do { val event = awaitPointerEvent(PointerEventPass.Initial) } while (event.changes.any { it.pressed })
                swipe.fingerUp()
            }
        },
        enableDismissFromStartToEnd = !selecting,
        enableDismissFromEndToStart = !selecting,
        backgroundContent = {
            if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                Row(
                    modifier = Modifier.fillMaxSize().clip(shape).background(accent).padding(start = 24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = Icons.Default.PushPin, contentDescription = null, tint = TnTheme.colors.onAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (session.isPinned) "Unpin" else "Pin", color = TnTheme.colors.onAccent, fontWeight = FontWeight.SemiBold)
                }
            } else if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                // Only while swiping: at rest the red would shine through at the row's rounded corners
                Box(
                    modifier = Modifier.fillMaxSize().clip(shape).background(TnTheme.colors.danger).padding(end = 24.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = androidx.compose.ui.graphics.Color.White)
                }
            }
        },
        content = {
            Box(modifier = rowModifier) {
                if (density == HistoryDensity.Compact) {
                    SessionRow(session = session, allSessions = allSessions, folderName = folderName, onClick = onClick, query = query, onLongClick = onLongClick)
                } else {
                    SessionCard(session = session, allSessions = allSessions, onClick = onClick, query = query, onLongClick = onLongClick)
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Selected",
                        tint = accent,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).background(TnTheme.colors.surface, CircleShape)
                    )
                }
            }
        }
    )
}

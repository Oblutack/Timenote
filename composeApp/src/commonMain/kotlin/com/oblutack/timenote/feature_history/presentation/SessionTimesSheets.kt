package com.oblutack.timenote.feature_history.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.humanDuration
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.clockText
import com.oblutack.timenote.feature_history.domain.dayNumberLabel
import com.oblutack.timenote.feature_history.domain.retimeSession
import com.oblutack.timenote.feature_history.domain.sessionStartMillis
import com.oblutack.timenote.feature_history.domain.shiftMillis
import com.oblutack.timenote.feature_history.domain.splitOffsetFor
import com.oblutack.timenote.feature_history.domain.splitSession
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private fun momentText(millis: Long, zone: TimeZone): String {
    val local = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)
    return dayNumberLabel(local.date.toEpochDays().toInt()) + " \u00B7 " + clockText(local.hour * 60 + local.minute)
}

/** Corrects when a saved session began and ended, e.g. after forgetting to stop the timer. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdjustTimesSheet(session: Timenote, zone: TimeZone, nowMillis: Long, onSave: (startMillis: Long, endMillis: Long) -> Unit, onDismiss: () -> Unit) {
    val originalStart = remember(session.id) { sessionStartMillis(session) }
    var start by remember(session.id) { mutableLongStateOf(originalStart) }
    var end by remember(session.id) { mutableLongStateOf(session.createdAt) }
    val result = retimeSession(session, start, end)
    val changed = start != originalStart || end != session.createdAt
    val problem = when {
        end > nowMillis -> "That ends in the future."
        result == null -> "The end must be after the start, and a session is 24 hours at most."
        else -> null
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text("Adjust times", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text("Fix when it began or ended. Breaks and notes stay where they were in the day.", color = TextSecondary, fontSize = TnType.Caption)

            TimesLabel("STARTED")
            Text(momentText(start, zone), color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            NudgeChips { days, minutes -> start = shiftMillis(start, zone, days, minutes) }

            TimesLabel("ENDED")
            Text(momentText(end, zone), color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            NudgeChips { days, minutes -> end = shiftMillis(end, zone, days, minutes) }

            Spacer(modifier = Modifier.height(20.dp))
            if (problem != null) {
                Text(problem, color = TnTheme.colors.danger, fontSize = TnType.Body)
            } else if (result != null) {
                Text(
                    "Work ${humanDuration(result.activeSeconds)} \u00B7 Breaks ${humanDuration(result.pauseSeconds)} \u00B7 Total ${humanDuration(result.activeSeconds + result.pauseSeconds)}",
                    color = TextPrimary, fontSize = TnType.Body
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = { onSave(start, end) },
                enabled = changed && problem == null,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
            ) { Text("Save") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NudgeChips(onNudge: (days: Int, minutes: Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TimeChip("\u2212 1 day") { onNudge(-1, 0) }
        TimeChip("\u2212 1 h") { onNudge(0, -60) }
        TimeChip("\u2212 5 min") { onNudge(0, -5) }
        TimeChip("\u2212 1 min") { onNudge(0, -1) }
        TimeChip("+ 1 min") { onNudge(0, 1) }
        TimeChip("+ 5 min") { onNudge(0, 5) }
        TimeChip("+ 1 h") { onNudge(0, 60) }
        TimeChip("+ 1 day") { onNudge(1, 0) }
    }
}

/** Cuts a saved session in two: pick the moment, or jump to one of its notes. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SplitSessionSheet(session: Timenote, onSplit: (atSeconds: Int) -> Unit, onDismiss: () -> Unit) {
    val elapsed = session.activeSeconds + session.pauseSeconds
    val latest = (elapsed - 1).coerceAtLeast(1) // also for a session of a second or none
    var cut by remember(session.id) { mutableStateOf((elapsed / 2 / 60 * 60).coerceIn(1, latest)) }
    val actual = splitOffsetFor(session, cut)
    val parts = if (actual != null) splitSession(session, cut, "preview", { "preview" }) else null
    val notes = session.timelineEvents.reversed().filter { it.type == EventType.NOTE && it.audioPath == null }.take(8)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text("Split session", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text("Cut it in two where you switched to something else. Notes go with the part they were written in.", color = TextSecondary, fontSize = TnType.Caption)

            TimesLabel("SPLIT AFTER")
            Text(humanDuration(cut), color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeChip("\u2212 5 min") { cut = (cut - 300).coerceAtLeast(1) }
                TimeChip("\u2212 1 min") { cut = (cut - 60).coerceAtLeast(1) }
                TimeChip("+ 1 min") { cut = (cut + 60).coerceAtMost(latest) }
                TimeChip("+ 5 min") { cut = (cut + 300).coerceAtMost(latest) }
            }
            if (notes.isNotEmpty()) {
                TimesLabel("OR AT A NOTE")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    notes.forEach { e ->
                        val at = com.oblutack.timenote.core.parseDurationSeconds(e.timestamp) ?: return@forEach
                        TimeChip(e.title.removePrefix("Note: ").take(24) + " \u00B7 " + humanDuration(at)) { cut = at.coerceIn(1, latest) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            if (parts == null) {
                Text("It can't be cut there.", color = TnTheme.colors.danger, fontSize = TnType.Body)
            } else {
                Text("Part 1: ${humanDuration(parts.first.activeSeconds)} of work, ends at ${humanDuration(actual ?: cut)}", color = TextPrimary, fontSize = TnType.Body)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Part 2: ${humanDuration(parts.second.activeSeconds)} of work, as a new session", color = TextPrimary, fontSize = TnType.Body)
                if (actual != null && actual != cut) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("The cut was in a break, so it moves to the end of the break.", color = TextSecondary, fontSize = TnType.Caption)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = { onSplit(cut) },
                enabled = parts != null,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
            ) { Text("Split into two sessions") }
        }
    }
}

@Composable
private fun TimesLabel(text: String) {
    Spacer(modifier = Modifier.height(20.dp))
    Text(text, color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium)
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun TimeChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(TnShape.Pill)
            .background(TnTheme.colors.surfaceRaised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = TextPrimary, fontSize = TnType.Body, maxLines = 1)
    }
}

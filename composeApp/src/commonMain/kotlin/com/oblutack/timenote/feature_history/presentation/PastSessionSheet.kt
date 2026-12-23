package com.oblutack.timenote.feature_history.presentation

import androidx.compose.ui.text.style.TextOverflow
import com.oblutack.timenote.core.hourText
import com.oblutack.timenote.core.clockRange
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.newId
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.feature_history.domain.PAST_MAX_MINUTES
import com.oblutack.timenote.feature_history.domain.buildPastSession
import com.oblutack.timenote.feature_history.domain.defaultPastDraft
import com.oblutack.timenote.feature_history.domain.forPicking
import com.oblutack.timenote.feature_history.domain.endMillis
import com.oblutack.timenote.feature_history.domain.overlappingSession
import com.oblutack.timenote.feature_history.domain.pastSessionProblem
import com.oblutack.timenote.feature_history.domain.shiftDays
import com.oblutack.timenote.feature_insights.domain.goalAmount
import com.oblutack.timenote.getCurrentTimeMillis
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

/** History > More > Log past time: adds a session that was done without the timer. It is saved like any other session. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PastSessionSheet(onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val repository = container.sessionRepository
    val sessions by repository.timenotes.collectAsState()
    val folders by repository.folders.collectAsState()
    val zone = TimeZone.currentSystemDefault()
    val now = getCurrentTimeMillis()
    val today = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date

    var draft by remember { mutableStateOf(defaultPastDraft(now, zone)) }
    var title by remember { mutableStateOf("") }
    var folderId by remember { mutableStateOf<String?>(null) }

    val problem = pastSessionProblem(draft, now, zone)
    val overlap = if (problem == null) overlappingSession(draft, sessions, zone) else null
    val endMinute = Instant.fromEpochMilliseconds(draft.endMillis(zone)).toLocalDateTime(zone).let { it.hour * 60 + it.minute }
    val dayLabel = when (draft.date) {
        today -> "Today"
        today.shiftDays(-1) -> "Yesterday"
        else -> "${draft.date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)} ${draft.date.dayOfMonth} ${draft.date.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)}"
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text("Log past time", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text("Add a session you did without the timer.", color = TextSecondary, fontSize = TnType.Caption)

            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                placeholder = { Text("What was it? (optional)", color = TextSecondary) },
                modifier = Modifier.fillMaxWidth(),
                shape = TnShape.Pill,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = TnTheme.colors.surfaceRaised, unfocusedContainerColor = TnTheme.colors.surfaceRaised,
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
                ),
                singleLine = true
            )

            PastLabel("DAY")
            Stepper(
                text = dayLabel,
                onMinus = { draft = draft.copy(date = draft.date.shiftDays(-1)) },
                onPlus = { draft = draft.copy(date = draft.date.shiftDays(1)) },
                plusEnabled = draft.date < today
            )

            PastLabel("STARTED AT")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Stepper(
                    text = hourText(draft.startMinuteOfDay / 60),
                    onMinus = { draft = draft.copy(startMinuteOfDay = (draft.startMinuteOfDay - 60 + 1440) % 1440) },
                    onPlus = { draft = draft.copy(startMinuteOfDay = (draft.startMinuteOfDay + 60) % 1440) },
                    modifier = Modifier.weight(1f), textWidth = 84
                )
                Spacer(modifier = Modifier.width(12.dp))
                Stepper(
                    text = (draft.startMinuteOfDay % 60).toString().padStart(2, '0') + " m",
                    onMinus = { draft = draft.copy(startMinuteOfDay = draft.startMinuteOfDay / 60 * 60 + (draft.startMinuteOfDay % 60 - 5 + 60) % 60) },
                    onPlus = { draft = draft.copy(startMinuteOfDay = draft.startMinuteOfDay / 60 * 60 + (draft.startMinuteOfDay % 60 + 5) % 60) },
                    modifier = Modifier.weight(1f), textWidth = 84
                )
            }

            PastLabel("WORKED")
            Stepper(
                text = goalAmount(draft.workMinutes),
                onMinus = { draft = draft.copy(workMinutes = (draft.workMinutes - stepFor(draft.workMinutes - 1)).coerceAtLeast(0)) },
                onPlus = { draft = draft.copy(workMinutes = (draft.workMinutes + stepFor(draft.workMinutes)).coerceAtMost(PAST_MAX_MINUTES)) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 45, 60, 90, 120).forEach { m -> PastChip(goalAmount(m), draft.workMinutes == m) { draft = draft.copy(workMinutes = m) } }
            }

            PastLabel("BREAKS")
            Stepper(
                text = if (draft.breakMinutes == 0) "None" else goalAmount(draft.breakMinutes),
                onMinus = { draft = draft.copy(breakMinutes = (draft.breakMinutes - stepFor(draft.breakMinutes - 1)).coerceAtLeast(0)) },
                onPlus = { draft = draft.copy(breakMinutes = (draft.breakMinutes + stepFor(draft.breakMinutes)).coerceAtMost(PAST_MAX_MINUTES)) }
            )

            val activeFolders = folders.filter { !it.isDeleted }.forPicking(folderId)
            if (activeFolders.isNotEmpty()) {
                PastLabel("FOLDER")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PastChip("None", folderId == null) { folderId = null }
                    activeFolders.forEach { f -> PastChip(f.name, folderId == f.id) { folderId = f.id } }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            val summary = clockRange(draft.startMinuteOfDay, endMinute, sameDay = draft.startMinuteOfDay + draft.totalMinutes < 1440) +
                if (draft.totalMinutes > 0) " \u00B7 ${goalAmount(draft.totalMinutes)} in all" else ""
            Text(summary, color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.Bold)
            if (problem != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(problem, color = TnTheme.colors.danger, fontSize = TnType.Body)
            } else if (overlap != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text("This overlaps \"$overlap\". You can still save it.", color = TnTheme.colors.pause, fontSize = TnType.Body)
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    val tags = emptyList<com.oblutack.timenote.feature_history.domain.TimenoteFolder>()
                    repository.saveTimenote(buildPastSession(newId(), title, folderId, tags, draft, zone, ::newId))
                    onDismiss()
                },
                enabled = problem == null,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
            ) { Text("Add session") }
        }
    }
}

/** 5 minutes up to half an hour, then 15. */
private fun stepFor(minutes: Int) = if (minutes < 30) 5 else 15

@Composable
private fun PastLabel(text: String) {
    Spacer(modifier = Modifier.height(20.dp))
    Text(text, color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun Stepper(text: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, plusEnabled: Boolean = true, textWidth: Int = 150) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        PastChip("\u2212", false, onClick = onMinus)
        Text(text, color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.width(textWidth.dp).padding(horizontal = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        PastChip("+", false, enabled = plusEnabled, onClick = onPlus)
    }
}

@Composable
private fun PastChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(TnShape.Pill)
            .semantics { this.selected = selected }
            .background(if (selected) DefaultAccentColor else TnTheme.colors.surfaceRaised)
            .clickable(role = Role.Button, enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) TnTheme.colors.onAccent else if (enabled) TextPrimary else TextSecondary.copy(alpha = 0.4f), fontSize = TnType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
